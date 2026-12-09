package uk.co.drainageplumbing.mail.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Forward
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.ReplyAll
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import uk.co.drainageplumbing.mail.data.MailDetail
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ReadScreen(vm: MainViewModel, folder: String, uid: Long) {
    val d = vm.detail
    val ctx = LocalContext.current
    var more by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            Surface(color = DP.Navy, contentColor = Color.White) {
                Row(Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    Spacer(Modifier.weight(1f))
                    if (d != null) {
                        IconButton(onClick = { vm.archive(d.summary); vm.back() }) { Icon(Icons.Outlined.Archive, "Archive") }
                        IconButton(onClick = { vm.delete(d.summary); vm.back() }) { Icon(Icons.Outlined.Delete, "Delete") }
                        IconButton(onClick = { vm.toggleSeen(d.summary.copy(seen = true)); vm.back() }) { Icon(Icons.Outlined.MarkEmailUnread, "Mark unread") }
                        Box {
                            IconButton(onClick = { more = true }) { Icon(Icons.Filled.MoreVert, "More") }
                            DropdownMenu(more, { more = false }) {
                                DropdownMenuItem(text = { Text("Report spam") }, leadingIcon = { Icon(Icons.Outlined.Report, null) },
                                    onClick = { more = false; vm.spam(d.summary); vm.back() })
                                if (folder != "INBOX") DropdownMenuItem(text = { Text("Move to Inbox") }, leadingIcon = { Icon(Icons.Outlined.MoveToInbox, null) },
                                    onClick = { more = false; vm.moveToInbox(d.summary); vm.back() })
                            }
                        }
                    }
                }
            }
        },
        bottomBar = { if (d != null) ReplyBar(vm, d) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { pad ->
        when {
            d == null && vm.detailLoading -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = DP.Blue) }
            d == null -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                TextButton(onClick = { vm.loadDetail(folder, uid) }) { Text("Couldn't load this email. Tap to retry") }
            }
            else -> Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState())) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 18.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(d.summary.subject, fontSize = 21.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp)
                        if (d.summary.category != uk.co.drainageplumbing.mail.data.Category.NORMAL) {
                            Spacer(Modifier.height(6.dp)); CategoryChip(d.summary.category)
                        }
                    }
                    IconButton(onClick = { vm.toggleStar(d.summary) }) {
                        Icon(if (d.summary.flagged) Icons.Filled.Star else Icons.Outlined.StarOutline, "Star",
                            tint = if (d.summary.flagged) DP.Star else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                SenderRow(d)
                if (d.attachments.isNotEmpty()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp)) {
                        d.attachments.forEach { a ->
                            Row(
                                Modifier.padding(end = 8.dp).clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                    .clickable { vm.openAttachment(a) { ctx.startActivity(it) } }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(if (a.mime.startsWith("image")) Icons.Outlined.Image else if (a.mime.contains("pdf")) Icons.Outlined.PictureAsPdf else Icons.Outlined.Description,
                                    null, tint = DP.Blue, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(a.name, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                                    if (a.size > 0) Text(size(a.size), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                MailBody(d, vm.store.remoteImages)
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun SenderRow(d: MailDetail) {
    var expanded by remember { mutableStateOf(false) }
    val s = d.summary
    Row(Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Top) {
        Avatar(s.sender, s.fromEmail, 40)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(s.sender, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Text(shortTime(s.dateMillis), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (expanded) s.fromEmail else "to ${d.to.substringBefore('<').substringBefore(',').trim().ifBlank { "me" }}",
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (expanded) {
                Spacer(Modifier.height(6.dp))
                Detail("From", "${s.sender} <${s.fromEmail}>")
                if (s.replyTo.isNotBlank() && s.replyTo != s.fromEmail) Detail("Reply-to", s.replyTo)
                Detail("To", d.to)
                if (d.cc.isNotBlank()) Detail("Cc", d.cc)
                Detail("Date", SimpleDateFormat("EEE, d MMM yyyy, HH:mm", Locale.UK).format(s.dateMillis))
            }
        }
    }
}

@Composable
private fun Detail(k: String, v: String) {
    Row(Modifier.padding(vertical = 1.dp)) {
        Text(k, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(64.dp))
        Text(v, fontSize = 12.sp)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun MailBody(d: MailDetail, remoteImages: Boolean) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val html = remember(d) {
        val body = d.html.ifBlank {
            "<pre style=\"white-space:pre-wrap;font-family:inherit\">" +
                d.plain.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                    .replace(Regex("(https?://[^\\s<]+)"), "<a href=\"$1\">$1</a>") + "</pre>"
        }
        """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width, initial-scale=1">
           <style>body{margin:14px 16px;font-family:-apple-system,Roboto,sans-serif;font-size:15px;line-height:1.5;
           color:${if (dark) "#E6E7EB" else "#1B1D24"};background:${if (dark) "#15171F" else "#FFFFFF"};word-wrap:break-word}
           img{max-width:100%!important;height:auto!important}table{max-width:100%!important}a{color:#2F7BF5}
           blockquote{border-left:3px solid #ccc;margin:0;padding-left:10px;color:#666}</style></head><body>$body</body></html>"""
    }
    AndroidView(
        factory = { c ->
            WebView(c).apply {
                settings.javaScriptEnabled = false
                settings.loadsImagesAutomatically = true
                settings.blockNetworkImage = !remoteImages
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                isVerticalScrollBarEnabled = false
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        return true
                    }
                }
                setBackgroundColor(if (dark) android.graphics.Color.rgb(21, 23, 31) else android.graphics.Color.WHITE)
            }
        },
        update = { it.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null) },
        modifier = Modifier.fillMaxWidth().wrapContentHeight()
    )
}

@Composable
private fun ReplyBar(vm: MainViewModel, d: MailDetail) {
    Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.background) {
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReplyButton(Icons.AutoMirrored.Filled.Reply, "Reply", Modifier.weight(1f)) { vm.reply(d, false) }
            ReplyButton(Icons.AutoMirrored.Filled.ReplyAll, "Reply all", Modifier.weight(1f)) { vm.reply(d, true) }
            ReplyButton(Icons.AutoMirrored.Filled.Forward, "Forward", Modifier.weight(1f)) { vm.forward(d) }
        }
    }
}

@Composable
private fun ReplyButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, shape = RoundedCornerShape(50), modifier = modifier.height(44.dp), contentPadding = PaddingValues(horizontal = 8.dp)) {
        Icon(icon, null, Modifier.size(18.dp), tint = DP.Blue)
        Spacer(Modifier.width(6.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, maxLines = 1)
    }
}

private fun size(b: Int): String = when {
    b > 1_048_576 -> "%.1f MB".format(b / 1_048_576.0)
    b > 1024 -> "${b / 1024} KB"
    else -> "$b B"
}
