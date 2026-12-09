package uk.co.drainageplumbing.mail.ui

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import android.graphics.Color as AColor
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import uk.co.drainageplumbing.mail.notify.Notifier
import uk.co.drainageplumbing.mail.notify.PushService

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()
    private val notifPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(AColor.TRANSPARENT))
        handle(intent)
        setContent {
            DPTheme {
                val acc = vm.account
                LaunchedEffect(acc) {
                    if (acc != null) {
                        askNotifications()
                        PushService.startIfEnabled(this@MainActivity)
                        if (!ignoringBattery(this@MainActivity) && !vm.store.batteryAsked) {
                            vm.store.batteryAsked = true
                            requestBattery(this@MainActivity)
                        }
                    }
                }
                LaunchedEffect(vm.toast) {
                    vm.toast?.let { Toast.makeText(this@MainActivity, it, Toast.LENGTH_SHORT).show(); vm.toast = null }
                }
                if (acc == null) {
                    LoginScreen(vm)
                } else {
                    BackHandler(enabled = vm.stack.size > 1) { vm.back() }
                    when (val s = vm.screen) {
                        Screen.Inbox -> InboxScreen(vm)
                        is Screen.Read -> ReadScreen(vm, s.folder, s.uid)
                        is Screen.Compose -> ComposeScreen(vm, s.draft)
                        Screen.Settings -> SettingsScreen(vm)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(i: Intent?) {
        val uid = i?.getLongExtra(Notifier.EXTRA_UID, -1L) ?: -1L
        val folder = i?.getStringExtra(Notifier.EXTRA_FOLDER)
        if (uid > 0 && folder != null && vm.account != null) {
            vm.open(folder, uid)
            i.removeExtra(Notifier.EXTRA_UID)
        }
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !Notifier.canPost(this)) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
