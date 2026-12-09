package uk.co.drainageplumbing.mail.data

import android.util.Base64
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPMessage
import com.sun.mail.imap.IMAPStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Date
import java.util.Properties
import javax.mail.Address
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.FolderClosedException
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.StoreClosedException
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeUtility
import javax.mail.search.BodyTerm
import javax.mail.search.FromStringTerm
import javax.mail.search.OrTerm
import javax.mail.search.SubjectTerm

class MailClient(val account: Account, private val keywords: () -> String, private val vips: () -> String) {

    private val lock = Mutex()
    private var store: IMAPStore? = null

    private val session: Session by lazy { Session.getInstance(props(account, readTimeoutMs = 45_000)) }

    private fun ensure(): IMAPStore {
        store?.let { if (it.isConnected) return it }
        val s = session.getStore("imaps") as IMAPStore
        s.connect(account.imapHost, account.imapPort, account.email, account.password)
        store = s
        return s
    }

    private suspend fun <T> io(block: (IMAPStore) -> T): T = lock.withLock {
        withContext(Dispatchers.IO) {
            try {
                block(ensure())
            } catch (e: StoreClosedException) {
                runCatching { store?.close() }; store = null
                block(ensure())
            } catch (e: FolderClosedException) {
                runCatching { store?.close() }; store = null
                block(ensure())
            }
        }
    }

    suspend fun testLogin() = io { it.isConnected }

    fun close() {
        runCatching { store?.close() }
        store = null
    }

    // ---------- folders ----------

    suspend fun folders(): List<FolderInfo> = io { s ->
        val all = s.defaultFolder.list("*").filterIsInstance<IMAPFolder>()
            .filter { (it.type and Folder.HOLDS_MESSAGES) != 0 }
        all.map { f ->
            val attrs = runCatching { f.attributes.map { a -> a.lowercase() } }.getOrDefault(emptyList())
            val n = f.fullName
            val ln = n.lowercase()
            val role = when {
                n.equals("INBOX", true) -> FolderRole.INBOX
                "\\sent" in attrs || ln == "sent" || ln.endsWith("sent items") || ln == "sent messages" -> FolderRole.SENT
                "\\drafts" in attrs || ln == "drafts" -> FolderRole.DRAFTS
                "\\archive" in attrs || ln == "archive" -> FolderRole.ARCHIVE
                "\\junk" in attrs || ln == "junk" || ln == "spam" -> FolderRole.JUNK
                "\\trash" in attrs || ln == "trash" || ln == "deleted items" -> FolderRole.TRASH
                else -> FolderRole.OTHER
            }
            val unread = if (role == FolderRole.INBOX || role == FolderRole.JUNK) runCatching { f.unreadMessageCount }.getOrDefault(0) else 0
            val display = when (role) {
                FolderRole.INBOX -> "Inbox"
                FolderRole.JUNK -> "Spam"
                else -> n.substringAfterLast('/').substringAfterLast('.')
            }
            FolderInfo(n, display, role, unread)
        }.sortedBy { it.role.ordinal }
    }

    private fun roleFolder(s: IMAPStore, role: FolderRole, fallback: String): IMAPFolder {
        val match = s.defaultFolder.list("*").filterIsInstance<IMAPFolder>().firstOrNull { f ->
            val attrs = runCatching { f.attributes.map { it.lowercase() } }.getOrDefault(emptyList())
            val ln = f.fullName.lowercase()
            when (role) {
                FolderRole.SENT -> "\\sent" in attrs || ln == "sent"
                FolderRole.ARCHIVE -> "\\archive" in attrs || ln == "archive"
                FolderRole.TRASH -> "\\trash" in attrs || ln == "trash"
                FolderRole.JUNK -> "\\junk" in attrs || ln == "junk" || ln == "spam"
                FolderRole.DRAFTS -> "\\drafts" in attrs || ln == "drafts"
                else -> false
            }
        }
        if (match != null) return match
        val f = s.getFolder(fallback) as IMAPFolder
        if (!f.exists()) f.create(Folder.HOLDS_MESSAGES)
        return f
    }

    // ---------- lists ----------

    suspend fun list(folder: String, limit: Int = 60): List<MailSummary> = io { s ->
        val f = s.getFolder(folder) as IMAPFolder
        f.open(Folder.READ_ONLY)
        try {
            val total = f.messageCount
            if (total <= 0) return@io emptyList()
            val msgs = f.getMessages(maxOf(1, total - limit + 1), total)
            summaries(f, msgs.toList())
        } finally {
            runCatching { f.close(false) }
        }
    }

    suspend fun search(folder: String, query: String): List<MailSummary> = io { s ->
        val f = s.getFolder(folder) as IMAPFolder
        f.open(Folder.READ_ONLY)
        try {
            val term = OrTerm(arrayOf(SubjectTerm(query), FromStringTerm(query), BodyTerm(query)))
            val found = f.search(term).takeLast(60)
            summaries(f, found)
        } finally {
            runCatching { f.close(false) }
        }
    }

    private fun summaries(f: IMAPFolder, msgs: List<Message>): List<MailSummary> {
        if (msgs.isEmpty()) return emptyList()
        val fp = FetchProfile().apply {
            add(FetchProfile.Item.ENVELOPE)
            add(FetchProfile.Item.FLAGS)
            add(FetchProfile.Item.CONTENT_INFO)
            add(UIDFolder.FetchProfileItem.UID)
        }
        val arr = msgs.toTypedArray()
        f.fetch(arr, fp)
        return arr.map { m -> summaryOf(f, m, preview = "") }
            .sortedByDescending { it.dateMillis }
    }

    private fun summaryOf(f: IMAPFolder, m: Message, preview: String): MailSummary {
        val from = m.from?.firstOrNull() as? InternetAddress
        val reply = (m.replyTo?.firstOrNull() as? InternetAddress)?.address ?: ""
        val subject = m.subject ?: "(no subject)"
        val fromEmail = from?.address ?: ""
        val fromName = from?.personal ?: ""
        val ct = runCatching { m.contentType?.lowercase() ?: "" }.getOrDefault("")
        return MailSummary(
            uid = f.getUID(m),
            folder = f.fullName,
            fromName = fromName,
            fromEmail = fromEmail,
            replyTo = reply,
            subject = subject,
            preview = preview,
            dateMillis = (m.receivedDate ?: m.sentDate ?: Date()).time,
            seen = m.isSet(Flags.Flag.SEEN),
            flagged = m.isSet(Flags.Flag.FLAGGED),
            hasAttachment = ct.startsWith("multipart/mixed"),
            category = Classifier.classify(fromEmail, fromName, reply, subject, keywords(), vips()),
        )
    }

    /** Short text previews for the given uids (fetches only the text part). */
    suspend fun previews(folder: String, uids: List<Long>): Map<Long, String> = io { s ->
        val f = s.getFolder(folder) as IMAPFolder
        f.open(Folder.READ_ONLY)
        try {
            val out = HashMap<Long, String>()
            for (uid in uids) {
                val m = f.getMessageByUID(uid) ?: continue
                val text = runCatching { previewText(m) }.getOrDefault("")
                out[uid] = text
            }
            out
        } finally {
            runCatching { f.close(false) }
        }
    }

    private fun previewText(p: Part): String {
        val (html, plain) = bodies(p, maxSize = 300_000)
        val t = plain ?: html?.let { htmlToText(it) } ?: ""
        return t.replace(Regex("\\s+"), " ").trim().take(180)
    }

    // ---------- single message ----------

    suspend fun detail(folder: String, uid: Long): MailDetail? = io { s ->
        val f = s.getFolder(folder) as IMAPFolder
        f.open(Folder.READ_WRITE)
        try {
            val m = f.getMessageByUID(uid) as? IMAPMessage ?: return@io null
            val (html, plain) = bodies(m, maxSize = 8_000_000)
            val inline = HashMap<String, String>()
            val atts = ArrayList<Attachment>()
            collectParts(m, atts, inline, intArrayOf(0))
            var body = html ?: ""
            for ((cid, data) in inline) body = body.replace("cid:$cid", data)
            if (!m.isSet(Flags.Flag.SEEN)) m.setFlag(Flags.Flag.SEEN, true)
            val sum = summaryOf(f, m, preview = (plain ?: "").take(180)).copy(seen = true)
            MailDetail(
                summary = sum,
                to = addrs(m.getRecipients(Message.RecipientType.TO)),
                cc = addrs(m.getRecipients(Message.RecipientType.CC)),
                html = body,
                plain = plain ?: html?.let { htmlToText(it) } ?: "",
                messageId = m.messageID,
                references = m.getHeader("References")?.firstOrNull(),
                attachments = atts,
            )
        } finally {
            runCatching { f.close(false) }
        }
    }

    suspend fun saveAttachment(folder: String, uid: Long, index: Int, dir: File): File? = io { s ->
        val f = s.getFolder(folder) as IMAPFolder
        f.open(Folder.READ_ONLY)
        try {
            val m = f.getMessageByUID(uid) ?: return@io null
            val parts = ArrayList<Part>()
            flatten(m, parts)
            val p = parts.filter { isAttachment(it) }.getOrNull(index) ?: return@io null
            dir.mkdirs()
            val name = (decode(p.fileName) ?: "attachment").replace(Regex("[\\\\/:*?\"<>|]"), "_")
            val out = File(dir, name)
            p.inputStream.use { inp -> out.outputStream().use { inp.copyTo(it) } }
            out
        } finally {
            runCatching { f.close(false) }
        }
    }

    // ---------- actions ----------

    suspend fun setSeen(folder: String, uid: Long, seen: Boolean) = flag(folder, uid, Flags.Flag.SEEN, seen)
    suspend fun setFlagged(folder: String, uid: Long, on: Boolean) = flag(folder, uid, Flags.Flag.FLAGGED, on)

    private suspend fun flag(folder: String, uid: Long, flag: Flags.Flag, on: Boolean) = io { s ->
        val f = s.getFolder(folder) as IMAPFolder
        f.open(Folder.READ_WRITE)
        try {
            f.getMessageByUID(uid)?.setFlag(flag, on)
        } finally {
            runCatching { f.close(false) }
        }
        Unit
    }

    suspend fun archive(folder: String, uid: Long) = moveTo(folder, uid, FolderRole.ARCHIVE, "Archive")
    suspend fun spam(folder: String, uid: Long) = moveTo(folder, uid, FolderRole.JUNK, "Junk")
    suspend fun moveToInbox(folder: String, uid: Long) = io { s -> move(s, folder, uid, s.getFolder("INBOX") as IMAPFolder) }

    suspend fun delete(folder: String, uid: Long) = io { s ->
        val trash = roleFolder(s, FolderRole.TRASH, "Trash")
        if (trash.fullName == folder) {
            val f = s.getFolder(folder) as IMAPFolder
            f.open(Folder.READ_WRITE)
            try {
                f.getMessageByUID(uid)?.setFlag(Flags.Flag.DELETED, true)
            } finally {
                runCatching { f.close(true) }
            }
        } else move(s, folder, uid, trash)
    }

    private suspend fun moveTo(folder: String, uid: Long, role: FolderRole, fallback: String) = io { s ->
        move(s, folder, uid, roleFolder(s, role, fallback))
    }

    private fun move(s: IMAPStore, folder: String, uid: Long, dest: IMAPFolder) {
        val f = s.getFolder(folder) as IMAPFolder
        f.open(Folder.READ_WRITE)
        try {
            val m = f.getMessageByUID(uid) ?: return
            try {
                f.moveMessages(arrayOf(m), dest)
            } catch (e: MessagingException) {
                f.copyMessages(arrayOf(m), dest)
                m.setFlag(Flags.Flag.DELETED, true)
                f.expunge()
            }
        } finally {
            runCatching { f.close(false) }
        }
    }

    // ---------- new mail check (used by notifications) ----------

    data class NewMail(val uidValidity: Long, val maxUid: Long, val mails: List<MailSummary>, val baseline: Boolean)

    suspend fun newSince(lastUid: Long, uidValidity: Long): NewMail = io { s ->
        val f = s.getFolder("INBOX") as IMAPFolder
        f.open(Folder.READ_ONLY)
        try {
            val v = f.uidValidity
            val next = f.uidNext
            if (lastUid <= 0 || v != uidValidity) return@io NewMail(v, next - 1, emptyList(), baseline = true)
            if (next - 1 <= lastUid) return@io NewMail(v, lastUid, emptyList(), baseline = false)
            val msgs = f.getMessagesByUID(lastUid + 1, UIDFolder.LASTUID).filterNotNull()
            val sums = summaries(f, msgs).filter { it.uid > lastUid && !it.seen }
            val withPreview = sums.take(10).map { sm ->
                val m = f.getMessageByUID(sm.uid)
                sm.copy(preview = runCatching { previewText(m) }.getOrDefault(""))
            } + sums.drop(10)
            NewMail(v, maxOf(lastUid, msgs.maxOfOrNull { f.getUID(it) } ?: lastUid), withPreview, baseline = false)
        } finally {
            runCatching { f.close(false) }
        }
    }

    // ---------- send ----------

    suspend fun send(to: String, cc: String, subject: String, body: String, inReplyTo: String?, references: String?) =
        lock.withLock {
            withContext(Dispatchers.IO) {
                val msg = MimeMessage(session)
                msg.setFrom(InternetAddress(account.email, account.name.ifBlank { null }, "UTF-8"))
                msg.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to.replace(';', ','), false))
                if (cc.isNotBlank()) msg.setRecipients(Message.RecipientType.CC, InternetAddress.parse(cc.replace(';', ','), false))
                msg.setSubject(subject, "UTF-8")
                msg.setText(body, "UTF-8")
                msg.sentDate = Date()
                if (inReplyTo != null) {
                    msg.setHeader("In-Reply-To", inReplyTo)
                    msg.setHeader("References", listOfNotNull(references, inReplyTo).joinToString(" "))
                }
                msg.saveChanges()
                val t = session.getTransport(if (account.smtpPort == 465) "smtps" else "smtp")
                try {
                    t.connect(account.smtpHost, account.smtpPort, account.email, account.password)
                    t.sendMessage(msg, msg.allRecipients)
                } finally {
                    runCatching { t.close() }
                }
                // keep a copy in Sent
                runCatching {
                    val s = ensure()
                    val sent = roleFolder(s, FolderRole.SENT, "Sent")
                    msg.setFlag(Flags.Flag.SEEN, true)
                    sent.appendMessages(arrayOf(msg))
                }
                Unit
            }
        }

    // ---------- helpers ----------

    private fun addrs(a: Array<Address>?): String =
        a?.joinToString(", ") { (it as? InternetAddress)?.let { ia -> ia.personal?.let { p -> "$p <${ia.address}>" } ?: ia.address } ?: it.toString() } ?: ""

    private fun decode(s: String?): String? = s?.let { runCatching { MimeUtility.decodeText(it) }.getOrDefault(it) }

    private fun isAttachment(p: Part): Boolean {
        if (p.isMimeType("multipart/*")) return false
        val disp = runCatching { p.disposition }.getOrNull()
        val name = runCatching { p.fileName }.getOrNull()
        return Part.ATTACHMENT.equals(disp, true) || (name != null && !p.isMimeType("text/*") && runCatching { (p as? javax.mail.internet.MimePart)?.contentID }.getOrNull() == null)
    }

    private fun flatten(p: Part, out: MutableList<Part>) {
        if (p.isMimeType("multipart/*")) {
            val mp = p.content as Multipart
            for (i in 0 until mp.count) flatten(mp.getBodyPart(i), out)
        } else out.add(p)
    }

    private fun collectParts(p: Part, atts: MutableList<Attachment>, inline: MutableMap<String, String>, counter: IntArray) {
        val parts = ArrayList<Part>()
        flatten(p, parts)
        for (part in parts) {
            val cid = runCatching { (part as? javax.mail.internet.MimePart)?.contentID }.getOrNull()
            if (cid != null && part.isMimeType("image/*") && part.size in 0..1_500_000) {
                val bytes = runCatching { part.inputStream.use { it.readBytes() } }.getOrNull() ?: continue
                val mime = part.contentType.substringBefore(';').trim()
                inline[cid.trim('<', '>')] = "data:$mime;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
            } else if (isAttachment(part)) {
                atts.add(Attachment(counter[0]++, decode(part.fileName) ?: "attachment", part.contentType.substringBefore(';'), part.size))
            }
        }
    }

    /** Returns (html, plain) bodies of a message, skipping attachments. */
    private fun bodies(p: Part, maxSize: Int): Pair<String?, String?> {
        var html: String? = null
        var plain: String? = null
        fun walk(part: Part) {
            if (part.isMimeType("multipart/*")) {
                val mp = part.content as Multipart
                for (i in 0 until mp.count) walk(mp.getBodyPart(i))
                return
            }
            if (Part.ATTACHMENT.equals(runCatching { part.disposition }.getOrNull(), true)) return
            if (part.size > maxSize) return
            if (html == null && part.isMimeType("text/html")) html = part.content?.toString()
            else if (plain == null && part.isMimeType("text/plain")) plain = part.content?.toString()
        }
        walk(p)
        return html to plain
    }

    companion object {
        fun props(a: Account, readTimeoutMs: Int): Properties = Properties().apply {
            put("mail.imaps.host", a.imapHost)
            put("mail.imaps.port", a.imapPort.toString())
            put("mail.imaps.ssl.checkserveridentity", "true")
            put("mail.imaps.connectiontimeout", "20000")
            put("mail.imaps.timeout", readTimeoutMs.toString())
            put("mail.imaps.writetimeout", "30000")
            put("mail.imaps.connectionpoolsize", "2")
            put("mail.mime.decodetext.strict", "false")
            put("mail.mime.address.strict", "false")
            // SMTP (465 = SSL, otherwise STARTTLS)
            put("mail.smtps.host", a.smtpHost)
            put("mail.smtps.port", a.smtpPort.toString())
            put("mail.smtps.auth", "true")
            put("mail.smtps.ssl.checkserveridentity", "true")
            put("mail.smtps.connectiontimeout", "20000")
            put("mail.smtps.timeout", "60000")
            put("mail.smtp.host", a.smtpHost)
            put("mail.smtp.port", a.smtpPort.toString())
            put("mail.smtp.auth", "true")
            put("mail.smtp.starttls.enable", "true")
            put("mail.smtp.starttls.required", "true")
            put("mail.smtp.ssl.checkserveridentity", "true")
            put("mail.smtp.connectiontimeout", "20000")
            put("mail.smtp.timeout", "60000")
        }

        fun htmlToText(html: String): String = html
            .replace(Regex("(?is)<(style|script|head)[^>]*>.*?</\\1>"), " ")
            .replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</tr>"), "\n")
            .replace(Regex("<[^>]+>"), " ")
            .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .replace("&quot;", "\"").replace("&#39;", "'")
            .replace(Regex("[ \\t]+"), " ")
            .replace(Regex("\\n\\s*\\n+"), "\n\n")
            .trim()
    }
}
