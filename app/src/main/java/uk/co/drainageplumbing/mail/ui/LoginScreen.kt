package uk.co.drainageplumbing.mail.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import uk.co.drainageplumbing.mail.R
import uk.co.drainageplumbing.mail.data.Account
import uk.co.drainageplumbing.mail.data.Defaults

@Composable
fun LoginScreen(vm: MainViewModel) {
    var email by remember { mutableStateOf(Defaults.EMAIL_HINT) }
    var password by remember { mutableStateOf("") }
    var showPw by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var imapHost by remember { mutableStateOf(Defaults.HOST) }
    var imapPort by remember { mutableStateOf(Defaults.IMAP_PORT.toString()) }
    var smtpHost by remember { mutableStateOf(Defaults.HOST) }
    var smtpPort by remember { mutableStateOf(Defaults.SMTP_PORT.toString()) }

    fun submit() {
        if (email.isBlank() || password.isBlank() || vm.loginBusy) return
        vm.login(
            Account(
                email = email.trim(), password = password, name = "Drainage & Plumbing",
                imapHost = imapHost.trim(), imapPort = imapPort.toIntOrNull() ?: 993,
                smtpHost = smtpHost.trim(), smtpPort = smtpPort.toIntOrNull() ?: 465,
            )
        ) {}
    }

    Column(
        Modifier.fillMaxSize().background(DP.Navy).systemBarsPadding().imePadding()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(top = 48.dp, bottom = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(84.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFF2A2F45)),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(R.drawable.ic_launcher_fg), null, tint = Color.Unspecified, modifier = Modifier.size(120.dp))
            }
            Spacer(Modifier.height(18.dp))
            Text("D&P Mail", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Drainage & Plumbing business email", color = Color(0xFFB4B8C7), fontSize = 14.sp)
        }
        Surface(
            Modifier.fillMaxSize(),
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp)
            ) {
                Text("Sign in", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text("Use your business email and password", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                Spacer(Modifier.height(22.dp))
                OutlinedTextField(
                    value = email, onValueChange = { email = it },
                    label = { Text("Email address") },
                    leadingIcon = { Icon(Icons.Filled.Email, null) },
                    singleLine = true, shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().testTag("email")
                )
                Spacer(Modifier.height(14.dp))
                OutlinedTextField(
                    value = password, onValueChange = { password = it },
                    label = { Text("Password") },
                    leadingIcon = { Icon(Icons.Filled.Lock, null) },
                    trailingIcon = {
                        IconButton(onClick = { showPw = !showPw }) {
                            Icon(if (showPw) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, "Show password")
                        }
                    },
                    visualTransformation = if (showPw) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true, shape = RoundedCornerShape(12.dp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.fillMaxWidth().testTag("password")
                )
                vm.loginError?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                }
                Spacer(Modifier.height(22.dp))
                Button(
                    onClick = { submit() },
                    enabled = !vm.loginBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = DP.Blue),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("signin")
                ) {
                    if (vm.loginBusy) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                    else Text("Sign in", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(18.dp))
                TextButton(onClick = { advanced = !advanced }, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Advanced settings", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Icon(if (advanced) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                AnimatedVisibility(advanced) {
                    Column {
                        Row {
                            OutlinedTextField(imapHost, { imapHost = it }, label = { Text("IMAP server") }, singleLine = true, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(imapPort, { imapPort = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(90.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        }
                        Spacer(Modifier.height(8.dp))
                        Row {
                            OutlinedTextField(smtpHost, { smtpHost = it }, label = { Text("SMTP server") }, singleLine = true, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(8.dp))
                            OutlinedTextField(smtpPort, { smtpPort = it }, label = { Text("Port") }, singleLine = true, modifier = Modifier.width(90.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("IMAP 993 (SSL) · SMTP 465 (SSL) or 587 (STARTTLS)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(DP.SwipeGreen))
                    Spacer(Modifier.width(6.dp))
                    Text("Encrypted connection · password stored securely on this phone", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
