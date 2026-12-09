package uk.co.drainageplumbing.mail.notify

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uk.co.drainageplumbing.mail.data.AccountStore
import uk.co.drainageplumbing.mail.data.MailClient

/** One shared "check INBOX for new mail and notify" routine, used by the worker and the push service. */
object MailChecker {
    private val lock = Mutex()

    suspend fun check(ctx: Context, client: MailClient? = null): Int = lock.withLock {
        val store = AccountStore(ctx)
        val acc = store.account() ?: return@withLock 0
        val c = client ?: MailClient(acc, { store.keywords }, { store.vipSenders })
        try {
            val r = c.newSince(store.lastUid, store.uidValidity)
            store.uidValidity = r.uidValidity
            store.lastUid = r.maxUid
            if (!r.baseline && r.mails.isNotEmpty()) Notifier.notifyMails(ctx, r.mails, store.notifyMode)
            r.mails.size
        } finally {
            if (client == null) c.close()
        }
    }
}
