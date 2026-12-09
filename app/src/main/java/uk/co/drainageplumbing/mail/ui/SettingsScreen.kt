package uk.co.drainageplumbing.mail.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.co.drainageplumbing.mail.BuildConfig
import uk.co.drainageplumbing.mail.notify.Notifier

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val s = vm.store
    var livePush by remember { mutableStateOf(s.livePush) }
    var notifyMode by remember { mutableStateOf(s.notifyMode) }
    var remote by remember { mutableStateOf(s.remoteImages) }
    var keywords by remember { mutableStateOf(s.keywords) }
    var vips by remember { mutableStateOf(s.vipSenders) }
    var confirmOut by remember { mutableStateOf(false) }
    var batteryOk by remember { mutableStateOf(ignoringBattery(ctx)) }

    Scaffold(
        topBar = {
            Surface(color = DP.Navy, contentColor = Color.White) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        s.keywords = keywords; s.vipSenders = vips; vm.reclassify(); vm.back()
                    }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Text("Settings", fontSize = 18.sp)
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(vm.account?.email ?: "", vm.account?.email ?: "", 48)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(vm.account?.email ?: "", fontWeight = FontWeight.SemiBold)
                    Text("D&P Mail account", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Section("Notifications")
            Toggle(Icons.Outlined.Bolt, "Instant notifications", "Keeps a live connection so new mail arrives in seconds", livePush) {
                livePush = it; vm.setLivePush(it)
            }
            Text("Notify me for", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp))
            listOf(
                Triple("all", "All emails", "Every new email in the inbox"),
                Triple("important", "Checkatrade + personal & important", "Checkatrade jobs, VIP senders and important keywords"),
                Triple("checkatrade", "Checkatrade only", "Only Checkatrade job emails"),
            ).forEach { (key, title, sub) ->
                Row(Modifier.fillMaxWidth().clickable { notifyMode = key; s.notifyMode = key }.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = notifyMode == key, onClick = { notifyMode = key; s.notifyMode = key })
                    Column(Modifier.padding(start = 4.dp)) {
                        Text(title, fontSize = 15.sp)
                        Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (!batteryOk) Item(Icons.Outlined.BatteryAlert, "Allow running in background", "Recommended so notifications are never delayed") {
                requestBattery(ctx); batteryOk = ignoringBattery(ctx)
            }
            Item(Icons.Outlined.NotificationAdd, "Send test notification", "Shows a sample Checkatrade alert") { Notifier.test(ctx) }

            Section("Important emails")
            Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                OutlinedTextField(keywords, { keywords = it }, label = { Text("Keywords (comma separated)") },
                    supportingText = { Text("Emails with these words in the subject or sender are marked important") },
                    modifier = Modifier.fillMaxWidth(), minLines = 2)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(vips, { vips = it }, label = { Text("VIP senders (emails or domains)") },
                    supportingText = { Text("e.g. boss@company.com, insurer.co.uk") },
                    modifier = Modifier.fillMaxWidth(), minLines = 2)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    s.keywords = keywords; s.vipSenders = vips; vm.reclassify(); vm.toast = "Saved"
                }, colors = ButtonDefaults.buttonColors(containerColor = DP.Blue)) { Text("Save") }
            }

            Section("Reading")
            Toggle(Icons.Outlined.Image, "Load remote images", "Off protects privacy and blocks tracking pixels", remote) {
                remote = it; s.remoteImages = it
            }

            Section("Account")
            Item(Icons.AutoMirrored.Filled.Logout, "Sign out", null, tint = DP.Important) { confirmOut = true }
            Text("D&P Mail ${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp))
        }
    }
    if (confirmOut) AlertDialog(
        onDismissRequest = { confirmOut = false },
        title = { Text("Sign out?") },
        text = { Text("You will stop receiving notifications on this phone.") },
        confirmButton = { TextButton(onClick = { confirmOut = false; vm.signOut() }) { Text("Sign out", color = DP.Important) } },
        dismissButton = { TextButton(onClick = { confirmOut = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Section(t: String) {
    Text(t.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = DP.Blue,
        modifier = Modifier.padding(start = 16.dp, top = 20.dp, bottom = 4.dp))
}

@Composable
private fun Toggle(icon: ImageVector, title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp)
            Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = DP.Blue))
    }
}

@Composable
private fun Item(icon: ImageVector, title: String, sub: String?, tint: Color = Color.Unspecified, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else tint)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = if (tint == Color.Unspecified) MaterialTheme.colorScheme.onSurface else tint)
            if (sub != null) Text(sub, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun ignoringBattery(ctx: Context): Boolean =
    (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

@SuppressLint("BatteryLife")
fun requestBattery(ctx: Context) {
    runCatching {
        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
    }
}
