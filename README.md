# D&P Mail

Lightweight Android mail client (Kotlin) for one self-hosted business mailbox (IMAP/SMTP), with in-app updates from GitHub Releases.

- Sign in with the mailbox account (IMAP 993 / SMTP 465, SSL)
- Instant notifications (IMAP IDLE foreground service) + 15-minute background check as a safety net
- High-priority alerts for **Checkatrade** emails and **important** emails (keywords + VIP senders, editable in Settings)
- Priority / Other tabs, Checkatrade view, folders, search, swipe to read/archive, star
- Read HTML mail (remote images optional), attachments, reply / reply all / forward, compose

## Build

```
export ANDROID_HOME=<sdk> JAVA_HOME=<jdk17+>
./gradlew assembleDebug
# signed release: DPMAIL_KS_PASS=... DPMAIL_KEYSTORE=/path/dpmail.jks ./gradlew assembleRelease
```

Kotlin, Jetpack Compose (Material 3), Jakarta Mail, WorkManager. minSdk 26, targetSdk 35.

<!-- jala:footer:start -->
---

### Connect & support

- Website: [bineret.com](https://bineret.com)
- Telegram: [@Bineretweb](https://t.me/Bineretweb)
- GitHub: [@morpheusadam](https://github.com/morpheusadam)
- Donate (crypto: USDT, BTC, ETH): https://github.com/morpheusadam/.github/blob/main/DONATE.md

If this project is useful to you, a star helps other people find it.
<!-- jala:footer:end -->
