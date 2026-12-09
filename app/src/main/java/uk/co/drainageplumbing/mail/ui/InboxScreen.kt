package uk.co.drainageplumbing.mail.ui

import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import uk.co.drainageplumbing.mail.data.Category
import uk.co.drainageplumbing.mail.data.FolderRole
import uk.co.drainageplumbing.mail.data.MailSummary
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(vm: MainViewModel) {
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    ModalNavigationDrawer(
        drawerState = drawer,
        drawerContent = { FolderDrawer(vm) { scope.launch { drawer.close() } } }
    ) {
        Scaffold(
            topBar = { InboxTopBar(vm) { scope.launch { drawer.open() } } },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = { vm.push(Screen.Compose(Draft())) },
                    containerColor = DP.Blue, contentColor = Color.White,
                    shape = RoundedCornerShape(16.dp),
                    icon = { Icon(Icons.Filled.Edit, null) }, text = { Text("Compose") }
                )
            },
            containerColor = MaterialTheme.colorScheme.background,
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                if (vm.folder == "INBOX" && vm.searchResults == null) TabsRow(vm)
                vm.error?.let { ErrorBanner(it) { vm.refresh() } }
                PullToRefreshBox(
                    isRefreshing = vm.loading,
                    onRefresh = { vm.refresh(); vm.loadFolders() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    val list = vm.visibleMails()
                    val listState = rememberLazyListState()
                    // New tab/folder: start at the top. New mail on top: follow it if the user was near the top.
                    LaunchedEffect(vm.tab, vm.folder) { listState.scrollToItem(0) }
                    val topKey = list.firstOrNull()?.let { it.folder + it.uid }
                    LaunchedEffect(topKey) { if (listState.firstVisibleItemIndex <= 3) listState.scrollToItem(0) }
                    if (list.isEmpty() && !vm.loading) EmptyState(vm)
                    else LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 96.dp)) {
                        items(list, key = { it.folder + it.uid }) { m ->
                            SwipeRow(vm, m)
                            HorizontalDivider(Modifier.padding(start = 76.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InboxTopBar(vm: MainViewModel, openDrawer: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Surface(color = DP.Navy, contentColor = Color.White) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (vm.searching) {
                val fr = remember { FocusRequester() }
                IconButton(onClick = { vm.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                BasicTextField(
                    value = vm.query, onValueChange = { vm.query = it },
                    singleLine = true,
                    textStyle = TextStyle(color = Color.White, fontSize = 17.sp),
                    cursorBrush = SolidColor(Color.White),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { vm.runSearch() }),
                    decorationBox = { inner ->
                        if (vm.query.isEmpty()) Text("Search mail", color = Color(0xFF9DA2B3), fontSize = 17.sp)
                        inner()
                    },
                    modifier = Modifier.weight(1f).focusRequester(fr)
                )
                if (vm.query.isNotEmpty()) IconButton(onClick = { vm.query = ""; vm.searchResults = null }) { Icon(Icons.Filled.Close, "Clear") }
                LaunchedEffect(Unit) { fr.requestFocus() }
            } else {
                IconButton(onClick = openDrawer) { Icon(Icons.Filled.Menu, "Folders") }
                Text(
                    vm.folderTitle(), fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).padding(start = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                IconButton(onClick = { vm.searching = true }) { Icon(Icons.Filled.Search, "Search") }
                Box {
                    IconButton(onClick = { menu = true }) {
                        val letter = (vm.account?.email?.firstOrNull() ?: 'D').uppercaseChar()
                        Box(Modifier.size(32.dp).clip(CircleShape).background(DP.Orange), contentAlignment = Alignment.Center) {
                            Text(letter.toString(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                    AccountMenu(vm, menu) { menu = false }
                }
            }
        }
    }
}

@Composable
private fun AccountMenu(vm: MainViewModel, open: Boolean, dismiss: () -> Unit) {
    DropdownMenu(expanded = open, onDismissRequest = dismiss, modifier = Modifier.widthIn(min = 260.dp)) {
        Text("My accounts", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
        DropdownMenuItem(
            leadingIcon = {
                Box(Modifier.size(30.dp).clip(CircleShape).background(DP.Orange), contentAlignment = Alignment.Center) {
                    Text((vm.account?.email?.firstOrNull() ?: 'D').uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(vm.account?.name ?: "", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(vm.account?.email ?: "", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            trailingIcon = { Icon(Icons.Filled.Check, null, tint = DP.Blue) },
            onClick = dismiss
        )
        HorizontalDivider()
        DropdownMenuItem(leadingIcon = { Icon(Icons.Outlined.Settings, null) }, text = { Text("Manage account") },
            onClick = { dismiss(); vm.push(Screen.Settings) })
        DropdownMenuItem(leadingIcon = { Icon(Icons.Outlined.NotificationsActive, null) }, text = { Text("Send test notification") },
            onClick = { dismiss(); uk.co.drainageplumbing.mail.notify.Notifier.test(vm.getApplication()) })
    }
}

@Composable
private fun TabsRow(vm: MainViewModel) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(Modifier.clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp)) {
            Pill("Priority", vm.tab == Tab.PRIORITY) { vm.tab = Tab.PRIORITY }
            Pill("Other", vm.tab == Tab.OTHER) { vm.tab = Tab.OTHER }
        }
        Spacer(Modifier.weight(1f))
        Text(
            "All Mails", color = if (vm.tab == Tab.ALL) DP.Blue else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (vm.tab == Tab.ALL) FontWeight.SemiBold else FontWeight.Normal, fontSize = 14.sp,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.tab = Tab.ALL }.padding(8.dp)
        )
    }
}

@Composable
private fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) DP.Blue else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 7.dp)
    ) {
        Text(text, color = if (selected) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(vm: MainViewModel, m: MailSummary) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { v ->
            when (v) {
                SwipeToDismissBoxValue.StartToEnd -> { vm.toggleSeen(m); false }
                SwipeToDismissBoxValue.EndToStart -> { vm.archive(m); true }
                else -> false
            }
        },
        positionalThreshold = { it * 0.3f }
    )
    SwipeToDismissBox(
        state = state,
        backgroundContent = {
            val dir = state.dismissDirection
            val (color, icon, label, align) = when (dir) {
                SwipeToDismissBoxValue.StartToEnd -> Quad(DP.SwipeBlue, if (m.seen) Icons.Filled.MarkEmailUnread else Icons.Filled.MarkEmailRead, if (m.seen) "Unread" else "Read", Alignment.CenterStart)
                SwipeToDismissBoxValue.EndToStart -> Quad(DP.SwipeGreen, Icons.Filled.Archive, "Archive", Alignment.CenterEnd)
                else -> Quad(Color.Transparent, Icons.Filled.Archive, "", Alignment.Center)
            }
            Box(Modifier.fillMaxSize().background(color).padding(horizontal = 24.dp), contentAlignment = align) {
                if (label.isNotEmpty()) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(icon, null, tint = Color.White)
                    Text(label, color = Color.White, fontSize = 11.sp)
                }
            }
        }
    ) {
        MailRow(m, onClick = { vm.open(m.folder, m.uid) }, onStar = { vm.toggleStar(m) })
    }
}

private data class Quad(val a: Color, val b: ImageVector, val c: String, val d: Alignment)

@Composable
fun MailRow(m: MailSummary, onClick: () -> Unit, onStar: () -> Unit) {
    val bold = if (m.seen) FontWeight.Normal else FontWeight.Bold
    val strong = MaterialTheme.colorScheme.onSurface
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).clickable(onClick = onClick)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp)
    ) {
        Avatar(m.sender, m.fromEmail, 44)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!m.seen) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(DP.Blue))
                    Spacer(Modifier.width(6.dp))
                }
                Text(m.sender, fontWeight = bold, fontSize = 15.sp, color = strong, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (m.hasAttachment) Icon(Icons.Filled.AttachFile, null, Modifier.size(16.dp), tint = soft)
                Spacer(Modifier.width(4.dp))
                Text(shortTime(m.dateMillis), fontSize = 12.sp, color = if (m.seen) soft else DP.Blue, fontWeight = if (m.seen) FontWeight.Normal else FontWeight.SemiBold)
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (m.category != Category.NORMAL) {
                    CategoryChip(m.category)
                    Spacer(Modifier.width(6.dp))
                }
                Text(m.subject, fontWeight = bold, fontSize = 14.sp, color = strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    m.preview.ifBlank { " " }, fontSize = 13.sp, color = soft, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp, modifier = Modifier.weight(1f)
                )
                Icon(
                    if (m.flagged) Icons.Filled.Star else Icons.Outlined.StarOutline, "Star",
                    tint = if (m.flagged) DP.Star else soft.copy(alpha = 0.7f),
                    modifier = Modifier.size(34.dp).clip(CircleShape).clickable(onClick = onStar).padding(7.dp)
                )
            }
        }
    }
}

@Composable
fun CategoryChip(c: Category) {
    val (label, color) = when (c) {
        Category.CHECKATRADE -> "Checkatrade" to DP.Checkatrade
        Category.IMPORTANT -> "Important" to DP.Important
        Category.NORMAL -> return
    }
    Box(Modifier.clip(RoundedCornerShape(4.dp)).background(color.copy(alpha = 0.12f)).padding(horizontal = 6.dp, vertical = 1.dp)) {
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Avatar(name: String, email: String, size: Int) {
    val letter = (name.firstOrNull { it.isLetterOrDigit() } ?: '?').uppercaseChar()
    val isCat = email.contains("checkatrade", true) || name.contains("checkatrade", true)
    Box(
        Modifier.size(size.dp).clip(CircleShape).background(if (isCat) DP.Checkatrade else DP.avatarColor(email.ifBlank { name })),
        contentAlignment = Alignment.Center
    ) {
        Text(letter.toString(), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = (size * 0.42f).sp)
    }
}

@Composable
private fun ErrorBanner(msg: String, retry: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Color(0xFFFFF1F0)).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Filled.CloudOff, null, tint = Color(0xFFC62828), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(msg, color = Color(0xFF8E1B1B), fontSize = 13.sp, modifier = Modifier.weight(1f))
        TextButton(onClick = retry) { Text("Retry") }
    }
}

@Composable
private fun EmptyState(vm: MainViewModel) {
    Column(
        Modifier.fillMaxSize().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Outlined.Inbox, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(14.dp))
        val t = when {
            vm.searchResults != null -> "No results"
            vm.folder == CHECKATRADE_VIEW -> "No Checkatrade emails yet"
            vm.folder == "INBOX" && vm.tab == Tab.PRIORITY -> "No priority emails"
            else -> "Nothing here"
        }
        Text(t, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            if (vm.folder == "INBOX" && vm.tab == Tab.PRIORITY) "Checkatrade and important emails show up here" else "You're all caught up",
            color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp
        )
    }
}

@Composable
private fun FolderDrawer(vm: MainViewModel, close: () -> Unit) {
    ModalDrawerSheet(drawerContainerColor = MaterialTheme.colorScheme.background, modifier = Modifier.width(300.dp)) {
        Column(Modifier.fillMaxWidth().background(DP.Navy).statusBarsPadding().padding(20.dp)) {
            Box(Modifier.size(52.dp).clip(CircleShape).background(DP.Orange), contentAlignment = Alignment.Center) {
                Text((vm.account?.email?.firstOrNull() ?: 'D').uppercase(), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
            Text(vm.account?.name ?: "", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text(vm.account?.email ?: "", color = Color(0xFFB4B8C7), fontSize = 13.sp)
        }
        Spacer(Modifier.height(8.dp))
        val inboxUnread = vm.folders.firstOrNull { it.role == FolderRole.INBOX }?.unread ?: 0
        DrawerItem(Icons.Outlined.Inbox, "Inbox", inboxUnread, vm.folder == "INBOX") { vm.selectFolder("INBOX"); close() }
        DrawerItem(Icons.Outlined.Handyman, "Checkatrade", 0, vm.folder == CHECKATRADE_VIEW, tint = DP.Checkatrade) { vm.selectFolder(CHECKATRADE_VIEW); close() }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        for (f in vm.folders.filter { it.role != FolderRole.INBOX }) {
            val icon = when (f.role) {
                FolderRole.SENT -> Icons.AutoMirrored.Filled.Send
                FolderRole.DRAFTS -> Icons.Outlined.Drafts
                FolderRole.ARCHIVE -> Icons.Outlined.Archive
                FolderRole.JUNK -> Icons.Outlined.Report
                FolderRole.TRASH -> Icons.Outlined.Delete
                else -> Icons.Outlined.Folder
            }
            DrawerItem(icon, f.display, f.unread, vm.folder == f.fullName) { vm.selectFolder(f.fullName); close() }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        DrawerItem(Icons.Outlined.Settings, "Settings", 0, false) { close(); vm.push(Screen.Settings) }
    }
}

@Composable
private fun DrawerItem(icon: ImageVector, label: String, count: Int, selected: Boolean, tint: Color? = null, onClick: () -> Unit) {
    NavigationDrawerItem(
        icon = { Icon(icon, null, tint = tint ?: LocalContentColor.current) },
        label = { Text(label, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal) },
        badge = { if (count > 0) Text(count.toString(), fontWeight = FontWeight.SemiBold, color = DP.Blue) },
        selected = selected, onClick = onClick,
        colors = NavigationDrawerItemDefaults.colors(selectedContainerColor = DP.Blue.copy(alpha = 0.12f), selectedTextColor = DP.Blue, selectedIconColor = DP.Blue),
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 1.dp)
    )
}

fun shortTime(ms: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = ms }
    return when {
        DateUtils.isToday(ms) -> SimpleDateFormat("HH:mm", Locale.UK).format(ms)
        now.get(Calendar.YEAR) == then.get(Calendar.YEAR) -> SimpleDateFormat("d MMM", Locale.UK).format(ms)
        else -> SimpleDateFormat("dd/MM/yy", Locale.UK).format(ms)
    }
}
