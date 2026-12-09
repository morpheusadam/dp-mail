package uk.co.drainageplumbing.mail

import android.app.Application
import uk.co.drainageplumbing.mail.notify.MailCheckWorker
import uk.co.drainageplumbing.mail.notify.Notifier

class MailApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        MailCheckWorker.schedule(this)
    }
}
