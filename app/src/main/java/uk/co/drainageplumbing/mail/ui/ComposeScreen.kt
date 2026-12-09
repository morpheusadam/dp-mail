package uk.co.drainageplumbing.mail.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun ComposeScreen(vm: MainViewModel, initial: Draft) {
    var to by remember(initial) { mutableStateOf(initial.to) }
    var cc by remember(initial) { mutableStateOf(initial.cc) }
    var subject by remember(initial) { mutableStateOf(initial.subject) }
    var body by remember(initial) { mutableStateOf(initial.body) }
    var showCc by remember(initial) { mutableStateOf(initial.cc.isNotBlank()) }
    Scaffold(
        topBar = {
            Surface(color = DP.Navy, contentColor = Color.White) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.Filled.Close, "Discard") }
                    Text(if (initial.inReplyTo != null) "Reply" else if (initial.subject.startsWith("Fwd:")) "Forward" else "New email",
                        fontSize = 18.sp, modifier = Modifier.weight(1f))
                    if (vm.sending) CircularProgressIndicator(Modifier.size(22.dp).padding(end = 4.dp), color = Color.White, strokeWidth = 2.dp)
                    else IconButton(onClick = {
                        vm.send(initial.copy(to = to, cc = cc, subject = subject, body = body)) { vm.back() }
                    }, modifier = Modifier.testTag("send")) { Icon(Icons.AutoMirrored.Filled.Send, "Send") }
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
            Field("From", vm.account?.email ?: "", {}, readOnly = true)
            Field("To", to, { to = it }, keyboard = KeyboardType.Email, trailing = {
                if (!showCc) TextButton(onClick = { showCc = true }) { Text("Cc", color = DP.Blue) }
            })
            if (showCc) Field("Cc", cc, { cc = it }, keyboard = KeyboardType.Email)
            Field("Subject", subject, { subject = it })
            TextField(
                value = body, onValueChange = { body = it },
                placeholder = { Text("Write your message") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp).testTag("body"),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, readOnly: Boolean = false,
                  keyboard: KeyboardType = KeyboardType.Text, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.width(64.dp))
        TextField(
            value = value, onValueChange = onChange, readOnly = readOnly, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.weight(1f).testTag(label.lowercase()),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            ),
        )
        trailing()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}
