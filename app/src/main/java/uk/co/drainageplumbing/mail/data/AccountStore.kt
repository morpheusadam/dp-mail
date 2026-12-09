package uk.co.drainageplumbing.mail.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

data class Account(
    val email: String,
    val password: String,
    val name: String,
    val imapHost: String,
    val imapPort: Int,
    val smtpHost: String,
    val smtpPort: Int,
)

object Defaults {
    const val HOST = "srv1778906.hstgr.cloud"
    const val IMAP_PORT = 993
    const val SMTP_PORT = 465
    const val EMAIL_HINT = "info@drainage-plumbing.co.uk"
    const val KEYWORDS = "urgent, emergency, quote, enquiry, inquiry, booking, job request, new job, lead, call out, callout, complaint, invoice, payment, blocked, leak, flood, local services"
}

/** Encrypted on-device storage for the account and app settings. */
class AccountStore(ctx: Context) {
    private val app = ctx.applicationContext
    private val prefs: SharedPreferences = open()

    private fun open(): SharedPreferences {
        fun create(): SharedPreferences {
            val key = MasterKey.Builder(app).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
            return EncryptedSharedPreferences.create(
                app, FILE, key,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
        return try {
            create()
        } catch (e: Exception) {
            // Keystore key lost (e.g. reinstall): wipe and start clean.
            app.deleteSharedPreferences(FILE)
            create()
        }
    }

    fun account(): Account? {
        val email = prefs.getString("email", null) ?: return null
        val pass = prefs.getString("password", null) ?: return null
        return Account(
            email = email,
            password = pass,
            name = prefs.getString("name", null) ?: "",
            imapHost = prefs.getString("imapHost", null) ?: Defaults.HOST,
            imapPort = prefs.getInt("imapPort", Defaults.IMAP_PORT),
            smtpHost = prefs.getString("smtpHost", null) ?: Defaults.HOST,
            smtpPort = prefs.getInt("smtpPort", Defaults.SMTP_PORT),
        )
    }

    fun save(a: Account) {
        prefs.edit()
            .putString("email", a.email).putString("password", a.password).putString("name", a.name)
            .putString("imapHost", a.imapHost).putInt("imapPort", a.imapPort)
            .putString("smtpHost", a.smtpHost).putInt("smtpPort", a.smtpPort)
            .remove("lastUid").remove("uidValidity")
            .apply()
    }

    fun clear() = prefs.edit().clear().apply()

    var livePush: Boolean
        get() = prefs.getBoolean("livePush", true)
        set(v) = prefs.edit().putBoolean("livePush", v).apply()

    /** "all", "important" (Checkatrade + personal/important) or "checkatrade". */
    var notifyMode: String
        get() = prefs.getString("notifyMode", null) ?: if (prefs.getBoolean("notifyAll", false)) "all" else "important"
        set(v) = prefs.edit().putString("notifyMode", v).apply()

    var keywords: String
        get() = prefs.getString("keywords", null) ?: Defaults.KEYWORDS
        set(v) = prefs.edit().putString("keywords", v).apply()

    var vipSenders: String
        get() = prefs.getString("vips", null) ?: "support@drainage-plumbing.co.uk"
        set(v) = prefs.edit().putString("vips", v).apply()

    var remoteImages: Boolean
        get() = prefs.getBoolean("remoteImages", true)
        set(v) = prefs.edit().putBoolean("remoteImages", v).apply()

    var batteryAsked: Boolean
        get() = prefs.getBoolean("batteryAsked", false)
        set(v) = prefs.edit().putBoolean("batteryAsked", v).apply()

    var lastUid: Long
        get() = prefs.getLong("lastUid", 0L)
        set(v) = prefs.edit().putLong("lastUid", v).apply()

    var uidValidity: Long
        get() = prefs.getLong("uidValidity", 0L)
        set(v) = prefs.edit().putLong("uidValidity", v).apply()

    companion object {
        private const val FILE = "dp_secure"
    }
}
