package uk.co.drainageplumbing.mail.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioAttributes
import android.media.RingtoneManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import uk.co.drainageplumbing.mail.R
import uk.co.drainageplumbing.mail.data.Category
import uk.co.drainageplumbing.mail.data.MailSummary
import uk.co.drainageplumbing.mail.ui.MainActivity

object Notifier {
    const val CH_CHECKATRADE = "checkatrade"
    const val CH_IMPORTANT = "important"
    const val CH_MAIL = "mail"
    const val CH_SERVICE = "push_service"
    private const val GROUP = "dp_mail_group"
    const val SERVICE_ID = 1001
    private const val SUMMARY_ID = 1002

    const val EXTRA_FOLDER = "folder"
    const val EXTRA_UID = "uid"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CH_CHECKATRADE, "Checkatrade leads", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Emails from Checkatrade (new jobs, messages, reviews)"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 400, 200, 400, 200, 600)
                    enableLights(true); lightColor = Color.rgb(232, 89, 12)
                    setSound(sound, attrs)
                },
                NotificationChannel(CH_IMPORTANT, "Important emails", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Emails matching your keywords or VIP senders"
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 300, 150, 300)
                    setSound(sound, attrs)
                },
                NotificationChannel(CH_MAIL, "Other emails", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "All other new emails (only when enabled in Settings)"
                },
                NotificationChannel(CH_SERVICE, "Live connection", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Keeps the instant mail connection running"
                    setShowBadge(false)
                },
            )
        )
    }

    fun canPost(ctx: Context): Boolean =
        android.os.Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openIntent(ctx: Context, folder: String?, uid: Long?): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (folder != null && uid != null) {
                putExtra(EXTRA_FOLDER, folder); putExtra(EXTRA_UID, uid)
                action = "open_$uid"
            }
        }
        return PendingIntent.getActivity(ctx, (uid ?: 0L).toInt(), i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun notifyMails(ctx: Context, mails: List<MailSummary>, mode: String) {
        if (!canPost(ctx)) return
        val nmc = NotificationManagerCompat.from(ctx)
        val shown = mails.filter {
            when (mode) {
                "all" -> true
                "checkatrade" -> it.category == Category.CHECKATRADE
                else -> it.category != Category.NORMAL
            }
        }
        for (m in shown.take(8)) {
            val ch = when (m.category) {
                Category.CHECKATRADE -> CH_CHECKATRADE
                Category.IMPORTANT -> CH_IMPORTANT
                Category.NORMAL -> CH_MAIL
            }
            val title = when (m.category) {
                Category.CHECKATRADE -> "Checkatrade · ${m.sender}"
                Category.IMPORTANT -> "Important · ${m.sender}"
                Category.NORMAL -> m.sender
            }
            val text = buildString {
                append(m.subject)
                if (m.preview.isNotBlank()) append("\n").append(m.preview)
            }
            val markRead = PendingIntent.getBroadcast(
                ctx, (m.uid % Int.MAX_VALUE).toInt(),
                Intent(ctx, ActionReceiver::class.java).apply {
                    action = ActionReceiver.ACTION_MARK_READ
                    putExtra(EXTRA_FOLDER, m.folder); putExtra(EXTRA_UID, m.uid)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(ctx, ch)
                .setSmallIcon(R.drawable.ic_stat_mail)
                .setColor(if (m.category == Category.CHECKATRADE) Color.rgb(232, 89, 12) else Color.rgb(47, 123, 245))
                .setContentTitle(title)
                .setContentText(m.subject)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setWhen(m.dateMillis).setShowWhen(true)
                .setCategory(NotificationCompat.CATEGORY_EMAIL)
                .setPriority(if (m.category == Category.NORMAL) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setGroup(GROUP)
                .setContentIntent(openIntent(ctx, m.folder, m.uid))
                .addAction(0, "Mark read", markRead)
                .build()
            nmc.notify(idFor(m.uid), n)
        }
        if (shown.isNotEmpty()) {
            val summary = NotificationCompat.Builder(ctx, CH_MAIL)
                .setSmallIcon(R.drawable.ic_stat_mail)
                .setContentTitle("New mail")
                .setGroup(GROUP).setGroupSummary(true)
                .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                .setAutoCancel(true)
                .setContentIntent(openIntent(ctx, null, null))
                .build()
            nmc.notify(SUMMARY_ID, summary)
        }
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun test(ctx: Context) {
        val sample = MailSummary(
            uid = System.currentTimeMillis() % 100000, folder = "INBOX", fromName = "Checkatrade",
            fromEmail = "noreply@checkatrade.com", replyTo = "", subject = "Test: you have a new job request",
            preview = "This is a test notification from D&P Mail.", dateMillis = System.currentTimeMillis(),
            seen = false, flagged = false, hasAttachment = false, category = Category.CHECKATRADE,
        )
        notifyMails(ctx, listOf(sample), "all")
    }

    fun cancel(ctx: Context, uid: Long) = NotificationManagerCompat.from(ctx).cancel(idFor(uid))

    fun serviceNotification(ctx: Context, text: String) =
        NotificationCompat.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_mail)
            .setContentTitle("D&P Mail is connected")
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent(ctx, null, null))
            .build()

    private fun idFor(uid: Long) = 5000 + (uid % 1_000_000).toInt()
}
