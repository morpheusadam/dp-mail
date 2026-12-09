package uk.co.drainageplumbing.mail.data

enum class Category { CHECKATRADE, IMPORTANT, NORMAL }

enum class FolderRole { INBOX, SENT, DRAFTS, ARCHIVE, JUNK, TRASH, OTHER }

data class FolderInfo(val fullName: String, val display: String, val role: FolderRole, val unread: Int = 0)

data class MailSummary(
    val uid: Long,
    val folder: String,
    val fromName: String,
    val fromEmail: String,
    val replyTo: String,
    val subject: String,
    val preview: String,
    val dateMillis: Long,
    val seen: Boolean,
    val flagged: Boolean,
    val hasAttachment: Boolean,
    val category: Category,
) {
    val sender: String get() = fromName.ifBlank { fromEmail.ifBlank { "(unknown)" } }
}

data class Attachment(val index: Int, val name: String, val mime: String, val size: Int)

data class MailDetail(
    val summary: MailSummary,
    val to: String,
    val cc: String,
    val html: String,
    val plain: String,
    val messageId: String?,
    val references: String?,
    val attachments: List<Attachment>,
)

/** Decides which mails are Checkatrade leads, which are important. */
object Classifier {
    fun classify(fromEmail: String, fromName: String, replyTo: String, subject: String, keywords: String, vips: String): Category {
        val hay = "$fromEmail $fromName $replyTo $subject".lowercase()
        if ("checkatrade" in hay) return Category.CHECKATRADE
        val sender = "$fromEmail $replyTo".lowercase()
        val vipHit = vips.split(',', '\n', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.any { it in sender }
        if (vipHit) return Category.IMPORTANT
        val subj = subject.lowercase()
        val kwHit = keywords.split(',', '\n', ';').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            .any { Regex("\\b" + Regex.escape(it) + "\\b").containsMatchIn(subj) }
        return if (kwHit) Category.IMPORTANT else Category.NORMAL
    }
}
