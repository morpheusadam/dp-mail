package uk.co.drainageplumbing.mail.notify

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.sun.mail.imap.IMAPFolder
import com.sun.mail.imap.IMAPStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import javax.mail.Folder
import javax.mail.Session
import javax.mail.event.MessageCountAdapter
import javax.mail.event.MessageCountEvent
import uk.co.drainageplumbing.mail.data.AccountStore
import uk.co.drainageplumbing.mail.data.MailClient

/**
 * Keeps one IMAP connection open on INBOX using IDLE, so new mail is noticed within seconds.
 * The 15-minute WorkManager job is the safety net when this is not running.
 */
class PushService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loop: Job? = null
    @Volatile private var store: IMAPStore? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notif = Notifier.serviceNotification(this, "Watching info@ for new mail")
        try {
            ServiceCompat.startForeground(
                this, Notifier.SERVICE_ID, notif,
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
            )
        } catch (e: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        if (loop?.isActive != true) loop = scope.launch { run() }
        return START_STICKY
    }

    private suspend fun run() {
        var backoff = 15_000L
        while (scope.isActive) {
            val st = AccountStore(this)
            val acc = st.account()
            if (acc == null || !st.livePush) { stopSelf(); return }
            try {
                val session = Session.getInstance(MailClient.props(acc, readTimeoutMs = 660_000))
                val s = session.getStore("imaps") as IMAPStore
                s.connect(acc.imapHost, acc.imapPort, acc.email, acc.password)
                store = s
                val inbox = s.getFolder("INBOX") as IMAPFolder
                inbox.open(Folder.READ_ONLY)
                inbox.addMessageCountListener(object : MessageCountAdapter() {
                    override fun messagesAdded(e: MessageCountEvent) {
                        scope.launch { runCatching { checkWithWakeLock() } }
                    }
                })
                // catch up on anything that arrived while disconnected
                checkWithWakeLock()
                backoff = 15_000L
                val keepAlive = scope.launch {
                    while (isActive) {
                        delay(9 * 60_000L)
                        runCatching { inbox.messageCount } // breaks IDLE; loop re-enters it
                    }
                }
                try {
                    if (!s.hasCapability("IDLE")) {
                        while (scope.isActive && inbox.isOpen) { delay(5 * 60_000L); checkWithWakeLock() }
                    } else {
                        while (scope.isActive && inbox.isOpen) inbox.idle()
                    }
                } finally {
                    keepAlive.cancel()
                    runCatching { inbox.close(false) }
                    runCatching { s.close() }
                    store = null
                }
            } catch (e: Exception) {
                runCatching { store?.close() }
                store = null
            }
            delay(backoff)
            backoff = (backoff * 2).coerceAtMost(4 * 60_000L)
        }
    }

    private suspend fun checkWithWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        val wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dpmail:check")
        wl.acquire(60_000L)
        try {
            MailChecker.check(this)
        } finally {
            if (wl.isHeld) wl.release()
        }
    }

    override fun onDestroy() {
        val s = store
        store = null
        Thread { runCatching { s?.close() } }.start()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        fun startIfEnabled(ctx: Context) {
            val st = AccountStore(ctx)
            if (st.account() == null || !st.livePush) return
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, PushService::class.java)) }
        }
        fun stop(ctx: Context) {
            ctx.stopService(Intent(ctx, PushService::class.java))
        }
    }
}
