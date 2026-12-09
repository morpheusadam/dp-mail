package uk.co.drainageplumbing.mail.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import uk.co.drainageplumbing.mail.data.AccountStore
import uk.co.drainageplumbing.mail.data.MailClient

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            MailCheckWorker.schedule(ctx)
            PushService.startIfEnabled(ctx)
        }
    }
}

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != ACTION_MARK_READ) return
        val folder = intent.getStringExtra(Notifier.EXTRA_FOLDER) ?: return
        val uid = intent.getLongExtra(Notifier.EXTRA_UID, -1L)
        if (uid < 0) return
        Notifier.cancel(ctx, uid)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val st = AccountStore(ctx)
                val acc = st.account() ?: return@launch
                val c = MailClient(acc, { st.keywords }, { st.vipSenders })
                runCatching { c.setSeen(folder, uid, true) }
                c.close()
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_MARK_READ = "uk.co.drainageplumbing.mail.MARK_READ"
    }
}
