package uk.co.drainageplumbing.mail.ui

import android.app.Application
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import uk.co.drainageplumbing.mail.data.Account
import uk.co.drainageplumbing.mail.data.AccountStore
import uk.co.drainageplumbing.mail.data.Attachment
import uk.co.drainageplumbing.mail.data.Category
import uk.co.drainageplumbing.mail.data.FolderInfo
import uk.co.drainageplumbing.mail.data.FolderRole
import uk.co.drainageplumbing.mail.data.MailClient
import uk.co.drainageplumbing.mail.data.MailDetail
import uk.co.drainageplumbing.mail.data.MailSummary
import uk.co.drainageplumbing.mail.notify.MailCheckWorker
import uk.co.drainageplumbing.mail.notify.Notifier
import uk.co.drainageplumbing.mail.notify.PushService
import java.io.File

sealed interface Screen {
    data object Inbox : Screen
    data class Read(val folder: String, val uid: Long) : Screen
    data class Compose(val draft: Draft) : Screen
    data object Settings : Screen
}

data class Draft(
    val to: String = "", val cc: String = "", val subject: String = "", val body: String = "",
    val inReplyTo: String? = null, val references: String? = null,
)

enum class Tab { PRIORITY, OTHER, ALL }

const val CHECKATRADE_VIEW = "::checkatrade"

class MainViewModel(app: Application) : AndroidViewModel(app) {
    val store = AccountStore(app)
    private var client: MailClient? = store.account()?.let { newClient(it) }

    var account by mutableStateOf(store.account())
        private set
    val stack = mutableStateListOf<Screen>(Screen.Inbox)
    val screen get() = stack.last()

    var folders by mutableStateOf<List<FolderInfo>>(emptyList())
    var folder by mutableStateOf("INBOX")
    var tab by mutableStateOf(Tab.PRIORITY)
    var mails by mutableStateOf<List<MailSummary>>(emptyList())
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var toast by mutableStateOf<String?>(null)

    var searching by mutableStateOf(false)
    var query by mutableStateOf("")
    var searchResults by mutableStateOf<List<MailSummary>?>(null)

    var detail by mutableStateOf<MailDetail?>(null)
    var detailLoading by mutableStateOf(false)
    var sending by mutableStateOf(false)

    private var loadJob: Job? = null

    init {
        if (account != null) { refresh(); loadFolders() }
    }

    private fun newClient(a: Account) = MailClient(a, { store.keywords }, { store.vipSenders })

    // ---------- login ----------
    var loginBusy by mutableStateOf(false)
    var loginError by mutableStateOf<String?>(null)

    fun login(a: Account, onDone: () -> Unit) {
        loginBusy = true; loginError = null
        viewModelScope.launch {
            val c = newClient(a)
            try {
                c.testLogin()
                store.save(a)
                client?.close()
                client = c
                account = a
                stack.clear(); stack.add(Screen.Inbox)
                refresh(); loadFolders()
                // set the new-mail baseline right away so old mail never notifies
                runCatching { uk.co.drainageplumbing.mail.notify.MailChecker.check(getApplication()) }
                MailCheckWorker.schedule(getApplication())
                PushService.startIfEnabled(getApplication())
                onDone()
            } catch (e: Exception) {
                c.close()
                loginError = friendly(e, login = true)
            } finally {
                loginBusy = false
            }
        }
    }

    fun signOut() {
        PushService.stop(getApplication())
        MailCheckWorker.cancel(getApplication())
        client?.close(); client = null
        store.clear()
        account = null
        mails = emptyList(); folders = emptyList(); detail = null
        stack.clear(); stack.add(Screen.Inbox)
    }

    // ---------- navigation ----------
    fun push(s: Screen) { stack.add(s) }
    fun back(): Boolean {
        if (searching) { searching = false; query = ""; searchResults = null; return true }
        if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }
        return false
    }

    // ---------- lists ----------
    fun selectFolder(f: String) {
        folder = f
        tab = if (f == "INBOX") Tab.PRIORITY else Tab.ALL
        mails = emptyList()
        refresh()
    }

    fun refresh() {
        val c = client ?: return
        loadJob?.cancel()
        loading = true; error = null
        val target = folder
        loadJob = viewModelScope.launch {
            try {
                val real = if (target == CHECKATRADE_VIEW) "INBOX" else target
                val list = c.list(real, 60)
                if (folder != target) return@launch
                mails = list
                loading = false
                val previews = c.previews(real, list.take(30).map { it.uid })
                if (folder == target) mails = mails.map { m -> previews[m.uid]?.let { m.copy(preview = it) } ?: m }
                val more = list.drop(30).map { it.uid }
                if (more.isNotEmpty()) {
                    val p2 = c.previews(real, more)
                    if (folder == target) mails = mails.map { m -> p2[m.uid]?.let { m.copy(preview = it) } ?: m }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                error = friendly(e)
            } finally {
                if (folder == target) loading = false
            }
        }
    }

    fun loadFolders() {
        val c = client ?: return
        viewModelScope.launch { runCatching { folders = c.folders() } }
    }

    fun visibleMails(): List<MailSummary> {
        searchResults?.let { return it }
        return when {
            folder == CHECKATRADE_VIEW -> mails.filter { it.category == Category.CHECKATRADE }
            folder != "INBOX" -> mails
            tab == Tab.PRIORITY -> mails.filter { it.category != Category.NORMAL || it.flagged }
            tab == Tab.OTHER -> mails.filter { it.category == Category.NORMAL && !it.flagged }
            else -> mails
        }
    }

    fun folderTitle(): String = when (folder) {
        CHECKATRADE_VIEW -> "Checkatrade"
        else -> folders.firstOrNull { it.fullName == folder }?.display ?: if (folder == "INBOX") "Inbox" else folder
    }

    fun runSearch() {
        val c = client ?: return
        val q = query.trim()
        if (q.isEmpty()) return
        loading = true
        viewModelScope.launch {
            try {
                searchResults = c.search(if (folder == CHECKATRADE_VIEW) "INBOX" else folder, q)
            } catch (e: Exception) {
                error = friendly(e)
            } finally {
                loading = false
            }
        }
    }

    // ---------- actions ----------
    private fun update(uid: Long, f: (MailSummary) -> MailSummary) {
        mails = mails.map { if (it.uid == uid) f(it) else it }
        searchResults = searchResults?.map { if (it.uid == uid) f(it) else it }
        detail?.let { d -> if (d.summary.uid == uid) detail = d.copy(summary = f(d.summary)) }
    }

    private fun removeLocal(uid: Long) {
        mails = mails.filterNot { it.uid == uid }
        searchResults = searchResults?.filterNot { it.uid == uid }
    }

    private fun act(msg: String?, block: suspend (MailClient) -> Unit) {
        val c = client ?: return
        viewModelScope.launch {
            try {
                block(c); if (msg != null) toast = msg
            } catch (e: Exception) {
                toast = friendly(e); refresh()
            }
        }
    }

    fun toggleSeen(m: MailSummary) {
        update(m.uid) { it.copy(seen = !m.seen) }
        act(null) { it.setSeen(m.folder, m.uid, !m.seen) }
    }

    fun toggleStar(m: MailSummary) {
        update(m.uid) { it.copy(flagged = !m.flagged) }
        act(null) { it.setFlagged(m.folder, m.uid, !m.flagged) }
    }

    fun archive(m: MailSummary) {
        removeLocal(m.uid)
        act("Archived") { it.archive(m.folder, m.uid) }
    }

    fun delete(m: MailSummary) {
        removeLocal(m.uid)
        act("Moved to Trash") { it.delete(m.folder, m.uid) }
    }

    fun moveToInbox(m: MailSummary) {
        removeLocal(m.uid)
        act("Moved to Inbox") { it.moveToInbox(m.folder, m.uid) }
    }

    fun spam(m: MailSummary) {
        removeLocal(m.uid)
        act("Marked as spam") { it.spam(m.folder, m.uid) }
    }

    // ---------- reading ----------
    fun open(folder: String, uid: Long) {
        push(Screen.Read(folder, uid))
        loadDetail(folder, uid)
    }

    fun loadDetail(folder: String, uid: Long) {
        val c = client ?: return
        detail = null; detailLoading = true
        Notifier.cancel(getApplication(), uid)
        viewModelScope.launch {
            try {
                detail = c.detail(folder, uid)
                update(uid) { it.copy(seen = true) }
                if (detail == null) toast = "This email no longer exists"
            } catch (e: Exception) {
                toast = friendly(e)
            } finally {
                detailLoading = false
            }
        }
    }

    fun openAttachment(a: Attachment, onIntent: (Intent) -> Unit) {
        val c = client ?: return
        val d = detail ?: return
        toast = "Downloading ${a.name}…"
        viewModelScope.launch {
            try {
                val dir = File(getApplication<Application>().cacheDir, "att")
                val f = c.saveAttachment(d.summary.folder, d.summary.uid, a.index, dir) ?: return@launch
                val uri = FileProvider.getUriForFile(getApplication(), getApplication<Application>().packageName + ".files", f)
                val i = Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mime.ifBlank { "*/*" })
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                onIntent(Intent.createChooser(i, a.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                toast = friendly(e)
            }
        }
    }

    // ---------- compose ----------
    fun reply(d: MailDetail, all: Boolean) {
        val s = d.summary
        val to = s.replyTo.ifBlank { s.fromEmail }
        val me = account?.email ?: ""
        val cc = if (all) (d.to.split(",") + d.cc.split(",")).map { it.trim() }
            .filter { it.isNotBlank() && !it.contains(me, true) && !it.contains(to, true) }.joinToString(", ") else ""
        push(Screen.Compose(Draft(
            to = to, cc = cc,
            subject = if (s.subject.startsWith("Re:", true)) s.subject else "Re: ${s.subject}",
            body = "\n\n" + quote(d),
            inReplyTo = d.messageId, references = d.references,
        )))
    }

    fun forward(d: MailDetail) {
        val s = d.summary
        push(Screen.Compose(Draft(
            subject = if (s.subject.startsWith("Fwd:", true)) s.subject else "Fwd: ${s.subject}",
            body = "\n\n---------- Forwarded message ----------\nFrom: ${s.sender} <${s.fromEmail}>\nSubject: ${s.subject}\nTo: ${d.to}\n\n${d.plain}",
        )))
    }

    private fun quote(d: MailDetail): String {
        val date = java.text.SimpleDateFormat("EEE, d MMM yyyy 'at' HH:mm", java.util.Locale.UK).format(java.util.Date(d.summary.dateMillis))
        return "On $date, ${d.summary.sender} <${d.summary.fromEmail}> wrote:\n" +
            d.plain.lines().take(200).joinToString("\n") { "> $it" }
    }

    fun send(d: Draft, onDone: () -> Unit) {
        val c = client ?: return
        if (d.to.isBlank()) { toast = "Add at least one recipient"; return }
        sending = true
        viewModelScope.launch {
            try {
                c.send(d.to, d.cc, d.subject, d.body, d.inReplyTo, d.references)
                toast = "Sent"
                onDone()
            } catch (e: Exception) {
                toast = friendly(e)
            } finally {
                sending = false
            }
        }
    }

    // ---------- settings ----------
    fun setLivePush(on: Boolean) {
        store.livePush = on
        if (on) PushService.startIfEnabled(getApplication()) else PushService.stop(getApplication())
    }

    fun reclassify() {
        mails = mails.map { it.copy(category = uk.co.drainageplumbing.mail.data.Classifier.classify(it.fromEmail, it.fromName, it.replyTo, it.subject, store.keywords, store.vipSenders)) }
    }

    override fun onCleared() {
        client?.close()
        super.onCleared()
    }

    companion object {
        fun friendly(e: Exception, login: Boolean = false): String {
            val m = (e.message ?: e.javaClass.simpleName)
            return when {
                e is javax.mail.AuthenticationFailedException || m.contains("AUTHENTICATIONFAILED", true) || m.contains("authentication failed", true) ->
                    "Wrong email or password"
                e is java.net.UnknownHostException || m.contains("UnknownHost", true) -> "No internet connection"
                e is java.net.SocketTimeoutException || m.contains("timed out", true) -> "The mail server did not answer. Try again."
                m.contains("Couldn't connect", true) || m.contains("ConnectException", true) -> "Can't reach the mail server"
                login -> "Sign in failed: $m"
                else -> m.take(140)
            }
        }
    }
}

fun FolderRole.isMain() = this == FolderRole.INBOX
