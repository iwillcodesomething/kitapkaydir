package com.kitapkaydir.app.ui.screens

import com.kitapkaydir.app.ui.theme.Bosluk

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kitapkaydir.app.cloud.Groups
import com.kitapkaydir.app.ui.AppViewModel
import com.kitapkaydir.app.ui.L
import com.kitapkaydir.app.ui.components.EmptyState
import kotlinx.coroutines.launch

private fun groupError(e: Throwable?): String = when ((e as? Groups.GroupException)?.reason) {
    Groups.Reason.NOT_FOUND -> L.t("Bu kodla bir grup bulunamadı.", "No group found with this code.")
    Groups.Reason.FULL -> L.t("Bu grup dolu (en fazla ${Groups.MAX_MEMBERS} kişi).", "This group is full (max ${Groups.MAX_MEMBERS} people).")
    Groups.Reason.TOO_MANY_GROUPS -> L.t("En fazla ${Groups.MAX_GROUPS} gruba katılabilirsin.", "You can be in at most ${Groups.MAX_GROUPS} groups.")
    Groups.Reason.ALREADY_MEMBER -> L.t("Zaten bu gruptasın.", "You're already in this group.")
    null -> L.t("Bağlantı kurulamadı. Biraz sonra yeniden dene.", "Couldn't connect. Try again in a moment.")
}

private fun cheerText(c: Groups.Cheer) = L.t(c.tr, c.en)

/** Okuma grupları listesi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupsScreen(vm: AppViewModel, onBack: () -> Unit, onOpenGroup: (String) -> Unit) {
    val groupsFlow = remember { vm.groups() }
    val groups by groupsFlow.collectAsState(initial = null)
    var dialog by remember { mutableStateOf<String?>(null) } // "create" | "join"
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) { vm.publishGroupProgress() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(L.t("Okuma grupları", "Reading groups")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                !vm.cloudAvailable -> EmptyState(
                    icon = Icons.Filled.CloudOff,
                    title = L.t("Okuma grupları bu sürümde kapalı", "Reading groups are off in this version"),
                    body = L.t("Gruplar sunucu bağlantısı gerektirir. Uygulamanın geri kalanı her zamanki gibi çalışır.", "Groups need a server connection. The rest of the app works as usual."),
                    modifier = Modifier.align(Alignment.Center),
                )
                groups == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> LazyColumn(contentPadding = PaddingValues(bottom = Bosluk.xxl)) {
                    item {
                        Text(
                            L.t(
                                "Birkaç arkadaşınla küçük bir grup kur. Herkes yalnızca bu haftaki okuma günlerini görür; kitapların ve notların sende kalır.",
                                "Start a small group with a few friends. Everyone sees only this week's reading days; your books and notes stay with you.",
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
                        )
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
                            horizontalArrangement = Arrangement.spacedBy(Bosluk.s),
                        ) {
                            Button(onClick = { dialog = "create" }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Filled.Add, null)
                                Spacer(Modifier.width(Bosluk.s))
                                Text(L.t("Grup kur", "New group"))
                            }
                            OutlinedButton(onClick = { dialog = "join" }, modifier = Modifier.weight(1f)) {
                                Text(L.t("Koda katıl", "Join with code"))
                            }
                        }
                    }
                    if (groups.orEmpty().isEmpty()) {
                        item {
                            EmptyState(
                                icon = Icons.Filled.Groups,
                                title = L.t("Henüz bir grubun yok", "No groups yet"),
                                body = L.t("Birlikte okumak, tek başına başlamaktan daha kolaydır.", "Reading together is easier than starting alone."),
                                modifier = Modifier.padding(top = Bosluk.xxl),
                            )
                        }
                    }
                    items(groups.orEmpty(), key = { it.id }) { g ->
                        GroupCard(vm, g) { onOpenGroup(g.id) }
                    }
                }
            }
        }
    }

    when (dialog) {
        "create" -> CreateGroupDialog(vm, onDismiss = { dialog = null }) { name, nick, goal ->
            vm.createGroup(name, nick, goal) { r ->
                r.onSuccess { dialog = null; onOpenGroup(it) }
                    .onFailure { e -> dialog = null; scope.launch { snackbar.showSnackbar(groupError(e)) } }
            }
        }
        "join" -> JoinGroupDialog(vm, onDismiss = { dialog = null }) { code, nick ->
            vm.joinGroup(code, nick) { r ->
                r.onSuccess { dialog = null; onOpenGroup(it) }
                    .onFailure { e -> dialog = null; scope.launch { snackbar.showSnackbar(groupError(e)) } }
            }
        }
    }
}

@Composable
private fun GroupCard(vm: AppViewModel, g: Groups.Group, onClick: () -> Unit) {
    val membersFlow = remember(g.id) { vm.groupMembers(g.id) }
    val members by membersFlow.collectAsState(initial = emptyList())
    val total = members.sumOf { it.weekDays }
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(Bosluk.l)) {
            Text(g.name, style = MaterialTheme.typography.titleLarge)
            Text(
                L.t("${g.memberUids.size} kişi", "${g.memberUids.size} people"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Bosluk.m))
            GoalBar(total, g.goalDays)
        }
    }
}

@Composable
private fun GoalBar(total: Int, goal: Int) {
    val reached = total >= goal
    Text(
        if (reached) L.t("Haftalık ortak hedefe ulaştınız! 🎉", "You reached this week's shared goal! 🎉")
        else L.t("Bu hafta birlikte $total / $goal okuma günü", "Together this week: $total / $goal reading days"),
        style = MaterialTheme.typography.labelLarge,
        color = if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(Bosluk.s))
    LinearProgressIndicator(
        progress = { (total.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(8.dp),
        drawStopIndicator = {},
    )
}

private fun validNick(s: String) = s.trim().length in 2..20

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateGroupDialog(vm: AppViewModel, onDismiss: () -> Unit, onCreate: (String, String, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var nick by remember { mutableStateOf(vm.groupNickname) }
    var goal by remember { mutableIntStateOf(10) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Grup kur", "New group")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Bosluk.m)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text(L.t("Grup adı", "Group name")) }, singleLine = true)
                OutlinedTextField(nick, { nick = it.take(20) }, label = { Text(L.t("Takma adın", "Your nickname")) }, singleLine = true)
                Text(L.t("Haftalık ortak hedef (toplam okuma günü)", "Weekly shared goal (total reading days)"), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Bosluk.s)) {
                    listOf(5, 10, 15, 20, 30).forEach { n ->
                        FilterChip(selected = goal == n, onClick = { goal = n }, label = { Text("$n") })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && name.trim().length >= 2 && validNick(nick),
                onClick = { busy = true; onCreate(name.trim(), nick.trim(), goal) },
            ) { Text(L.t("Kur", "Create")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}

@Composable
private fun JoinGroupDialog(vm: AppViewModel, onDismiss: () -> Unit, onJoin: (String, String) -> Unit) {
    var code by remember { mutableStateOf("") }
    var nick by remember { mutableStateOf(vm.groupNickname) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L.t("Koda katıl", "Join with code")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Bosluk.m)) {
                OutlinedTextField(
                    code,
                    { code = Groups.normalizeCode(it) },
                    label = { Text(L.t("6 haneli davet kodu", "6-character invite code")) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                )
                OutlinedTextField(nick, { nick = it.take(20) }, label = { Text(L.t("Takma adın", "Your nickname")) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && code.length == 6 && validNick(nick),
                onClick = { busy = true; onJoin(code, nick.trim()) },
            ) { Text(L.t("Katıl", "Join")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(L.t("Vazgeç", "Cancel")) } },
    )
}

/** Grup ayrıntısı: ortak hedef, üyelerin haftası, hazır cesaret mesajları. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupDetailScreen(vm: AppViewModel, groupId: String, onBack: () -> Unit) {
    val groupsFlow = remember { vm.groups() }
    val groups by groupsFlow.collectAsState(initial = null)
    val group = groups?.firstOrNull { it.id == groupId }
    val membersFlow = remember(groupId) { vm.groupMembers(groupId) }
    val members by membersFlow.collectAsState(initial = emptyList())
    val cheersFlow = remember(groupId) { vm.groupCheers(groupId) }
    val cheers by cheersFlow.collectAsState(initial = emptyList())
    val me = vm.myUid()
    var cheerTo by remember { mutableStateOf<Groups.Member?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // V8: 13 yaş altında paylaşım sayfası açılmaz; davet kodu ekranda gösterilir, aile yüz yüze paylaşır.
    val child = com.kitapkaydir.app.domain.Ages.isChild(vm.settings.collectAsState().value.ageRange)
    var showCode by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(group?.name ?: L.t("Grup", "Group")) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, L.t("Geri", "Back")) } },
                actions = {
                    if (group != null) {
                        IconButton(onClick = {
                            if (child) { showCode = true; return@IconButton }
                            val text = L.t(
                                "KitapKaydır'da \"${group.name}\" okuma grubuma katıl! Davet kodu: ${group.code}",
                                "Join my \"${group.name}\" reading group on KitapKaydır! Invite code: ${group.code}",
                            )
                            context.startActivity(
                                Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null),
                            )
                        }) { Icon(Icons.Filled.Share, L.t("Davet et", "Invite")) }
                        IconButton(onClick = { confirmLeave = true }) { Icon(Icons.AutoMirrored.Filled.Logout, L.t("Gruptan ayrıl", "Leave group")) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        if (group == null) {
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (groups == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
                else Text(L.t("Bu grupta değilsin.", "You're not in this group."), Modifier.align(Alignment.Center))
            }
            return@Scaffold
        }
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = Bosluk.xxl)) {
            item {
                Column(Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s)) {
                    GoalBar(members.sumOf { it.weekDays }, group.goalDays)
                    Spacer(Modifier.height(Bosluk.s))
                    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
                        Text(
                            L.t("Davet kodu: ${group.code}", "Invite code: ${group.code}"),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(horizontal = Bosluk.m, vertical = Bosluk.s),
                        )
                    }
                }
                Text(
                    L.t("Bu hafta", "This week"),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = Bosluk.kenar, top = Bosluk.l, bottom = Bosluk.xs),
                )
            }
            items(members, key = { it.uid }) { m ->
                MemberRow(m, isMe = m.uid == me, onCheer = { cheerTo = m })
                HorizontalDivider(Modifier.padding(start = 76.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
            if (cheers.isNotEmpty()) {
                item {
                    Text(
                        L.t("Son mesajlar", "Recent cheers"),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = Bosluk.kenar, top = Bosluk.kenar, bottom = Bosluk.xs),
                    )
                }
                items(cheers, key = { it.id }) { c ->
                    val toName = when (c.toUid) {
                        me -> L.t("sana", "to you")
                        else -> members.firstOrNull { it.uid == c.toUid }?.nickname?.let { L.t("$it için", "to $it") } ?: ""
                    }
                    Text(
                        "${c.fromName} $toName: ${cheerText(c.kind)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (c.toUid == me) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
                    )
                }
            }
        }
    }

    cheerTo?.let { m ->
        AlertDialog(
            onDismissRequest = { cheerTo = null },
            title = { Text(L.t("${m.nickname} için bir mesaj seç", "Pick a message for ${m.nickname}")) },
            text = {
                Column {
                    Groups.Cheer.entries.forEach { c ->
                        Text(
                            cheerText(c),
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    cheerTo = null
                                    vm.cheer(groupId, m.uid, c) { ok ->
                                        scope.launch {
                                            snackbar.showSnackbar(if (ok) L.t("Gönderildi.", "Sent.") else groupError(null))
                                        }
                                    }
                                }
                                .padding(vertical = Bosluk.m),
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { cheerTo = null }) { Text(L.t("Vazgeç", "Cancel")) } },
        )
    }

    if (showCode && group != null) {
        AlertDialog(
            onDismissRequest = { showCode = false },
            title = { Text(L.t("Davet kodu", "Invite code")) },
            text = { Text(L.t("Kod: ${group.code}\nBu kodu ailene yüz yüze söyle; uygulamada \"Koda katıl\" ile katılırlar.", "Code: ${group.code}\nTell your family this code in person; they join with \"Join with code\".")) },
            confirmButton = { TextButton(onClick = { showCode = false }) { Text(L.t("Tamam", "OK")) } },
        )
    }
    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(L.t("Gruptan ayrılmak istiyor musun?", "Leave this group?")) },
            text = { Text(L.t("Davet koduyla istediğin zaman geri katılabilirsin.", "You can rejoin any time with the invite code.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    vm.leaveGroup(groupId) { onBack() }
                }) { Text(L.t("Ayrıl", "Leave")) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(L.t("Vazgeç", "Cancel")) } },
        )
    }
}

@Composable
private fun MemberRow(m: Groups.Member, isMe: Boolean, onCheer: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = Bosluk.kenar, vertical = Bosluk.s),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(40.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    m.nickname.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.width(Bosluk.l))
        Column(Modifier.weight(1f)) {
            Text(if (isMe) L.t("${m.nickname} (sen)", "${m.nickname} (you)") else m.nickname, style = MaterialTheme.typography.titleMedium)
            Text(
                // Kimse "geride" diye işaretlenmez; sıfır gün de nötr yazılır.
                if (m.weekDays == 0) L.t("Bu hafta henüz başlamadı", "Hasn't started this week yet")
                else L.t("${m.weekDays} gün · ${m.weekMinutes} dk", "${m.weekDays} days · ${m.weekMinutes} min"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!isMe) TextButton(onClick = onCheer) { Text(L.t("Cesaret ver", "Cheer")) }
    }
}
