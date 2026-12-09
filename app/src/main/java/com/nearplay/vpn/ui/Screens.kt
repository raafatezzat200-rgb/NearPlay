package com.nearplay.vpn.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nearplay.vpn.model.LiveStats
import com.nearplay.vpn.model.Protocol
import com.nearplay.vpn.model.Proximity
import com.nearplay.vpn.model.Region
import com.nearplay.vpn.model.ServerWithPing
import com.nearplay.vpn.model.Stability
import com.nearplay.vpn.model.VpnState

// ============================================================== هيكل الشاشة

@Composable
fun MainScreen(vm: MainViewModel, onToggleConnection: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(0) }
    val snackbar = remember { SnackbarHostState() }
    val message by vm.message.collectAsState()
    val alert by vm.alert.collectAsState()

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.message.value = null }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = Surface1) {
                NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Default.Home, null) }, label = { Text("الرئيسية") })
                NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Default.List, null) }, label = { Text("السيرفرات") })
                NavigationBarItem(tab == 2, { tab = 2 }, { Icon(Icons.Default.Settings, null) }, label = { Text("الإعدادات") })
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> HomeScreen(vm, onToggleConnection)
                1 -> ServersScreen(vm)
                else -> SettingsScreen(vm)
            }
        }
    }

    alert?.let { text ->
        AlertDialog(
            onDismissRequest = vm::clearAlert,
            confirmButton = { TextButton(onClick = vm::clearAlert) { Text("تمام") } },
            title = { Text("تنبيه") },
            text = { Text(text) },
        )
    }
}

// ============================================================== الرئيسية

@Composable
fun HomeScreen(vm: MainViewModel, onToggle: () -> Unit) {
    val state by vm.vpnState.collectAsState()
    val stats by vm.stats.collectAsState()
    val s by vm.settings.collectAsState()
    val outcome by vm.outcome.collectAsState()

    val (statusText, color) = when (state) {
        is VpnState.Connected -> "متصل" to Accent
        is VpnState.Connecting -> "جاري الاتصال…" to Warn
        is VpnState.Reconnecting -> "إعادة الاتصال…" to Warn
        VpnState.Measuring -> "بنقيس البينج…" to Warn
        is VpnState.Error -> "فشل الاتصال" to Danger
        VpnState.Disconnected -> "غير متصل" to TextDim
    }
    val ringColor by animateColorAsState(color, label = "ring")
    val busy = state is VpnState.Connecting || state is VpnState.Reconnecting || state == VpnState.Measuring
    val connectedServer = when (val st = state) {
        is VpnState.Connected -> st.server
        is VpnState.Connecting -> st.server
        is VpnState.Reconnecting -> st.server
        else -> null
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("NearPlay", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = Accent)
        Spacer(Modifier.height(24.dp))

        // زرار الاتصال الكبير
        Box(
            Modifier.size(190.dp).clip(CircleShape)
                .border(6.dp, ringColor, CircleShape)
                .background(Surface1)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (busy) CircularProgressIndicator(color = ringColor, modifier = Modifier.size(36.dp))
                Text(
                    if (state is VpnState.Connected || busy) "قطع" else "اتصال",
                    fontSize = 28.sp, fontWeight = FontWeight.Bold, color = ringColor,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(statusText, color = ringColor, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        connectedServer?.let {
            Text("${flag(it.country)} ${it.name} • ${it.protocol.label()}", color = TextDim, fontSize = 14.sp)
        }
        if (state is VpnState.Error) {
            Text((state as VpnState.Error).message, color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(20.dp))
        LiveStatsRow(stats, state is VpnState.Connected || state is VpnState.Reconnecting)

        Spacer(Modifier.height(16.dp))
        // مفاتيح سريعة
        Card(colors = CardDefaults.cardColors(containerColor = Surface1), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                QuickSwitch(
                    "السيرفرات القريبة فقط",
                    "حد البينج ${s.maxPingMs}ms • ممنوع التحويل لسيرفر بعيد",
                    s.strictProximity,
                ) { v -> vm.update { it.copy(strictProximity = v) } }
                HorizontalDivider(color = Surface2)
                QuickSwitch(
                    "قفل السيرفر أثناء اللعب",
                    "مفيش أي تبديل تلقائي لحد ما تقطع بنفسك",
                    s.matchLock,
                ) { v -> vm.update { it.copy(matchLock = v) } }
                HorizontalDivider(color = Surface2)
                QuickSwitch(
                    "اختيار تلقائي لأقرب سيرفر",
                    if (s.autoSelect) "هيتختار الأقل بينج والأكثر ثباتاً وقت الاتصال" else "مختار يدوياً من قائمة السيرفرات",
                    s.autoSelect,
                ) { v -> vm.update { it.copy(autoSelect = v) } }
            }
        }
        Spacer(Modifier.height(10.dp))
        val best = outcome.visible.firstOrNull { it.ping?.ok == true }
        Text(
            if (best != null) "أقرب سيرفر حالياً: ${flag(best.server.country)} ${best.server.name} (${best.ping?.medianMs}ms)"
            else "مفيش سيرفر قريب ظاهر حالياً — راجع قائمة السيرفرات",
            color = TextDim, fontSize = 13.sp,
        )
    }
}

@Composable
private fun LiveStatsRow(stats: LiveStats, active: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBox("البينج", if (active) stats.pingMs?.let { "${it}ms" } ?: "—" else "—", pingColor(stats.pingMs), Modifier.weight(1f))
        StatBox(
            "الثبات",
            if (active) stats.stability.label else "—",
            when (stats.stability) {
                Stability.STABLE -> Accent
                Stability.UNSTABLE, Stability.LOSSY -> Warn
                Stability.DOWN -> Danger
                Stability.UNKNOWN -> TextDim
            },
            Modifier.weight(1f),
            sub = if (active && stats.jitterMs != null) "تذبذب ${stats.jitterMs}ms • فقد ${stats.lossPct}%" else null,
        )
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBox("تحميل ↓", if (active) fmtSpeed(stats.downBps) else "—", Color.White, Modifier.weight(1f))
        StatBox("رفع ↑", if (active) fmtSpeed(stats.upBps) else "—", Color.White, Modifier.weight(1f))
    }
}

@Composable
private fun StatBox(title: String, value: String, valueColor: Color, modifier: Modifier, sub: String? = null) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Surface1)) {
        Column(Modifier.padding(12.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = TextDim, fontSize = 12.sp)
            Text(value, color = valueColor, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            sub?.let { Text(it, color = TextDim, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun QuickSwitch(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextDim, fontSize = 12.sp)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

// ============================================================== السيرفرات

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServersScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsState()
    val outcome by vm.outcome.collectAsState()
    val total by vm.totalServers.collectAsState()
    val loading by vm.loading.collectAsState()
    var showAdd by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("السيرفرات", fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                IconButton(onClick = { vm.refresh() }) { Icon(Icons.Default.Refresh, "إعادة القياس") }
                IconButton(onClick = { showAdd = true }) { Icon(Icons.Default.Add, "إضافة سيرفر") }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = Surface1)) {
                Column(Modifier.padding(14.dp)) {
                    Text("حد البينج الأقصى", fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(40, 60, 80, 100, 150).forEach { v ->
                            FilterChip(
                                selected = s.maxPingMs == v,
                                onClick = { vm.update { it.copy(maxPingMs = v) } },
                                label = { Text("${v}ms") },
                            )
                        }
                    }
                    Text("البروتوكول", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(s.protocolFilter == null, { vm.update { it.copy(protocolFilter = null) } }, { Text("الكل") })
                        FilterChip(s.protocolFilter == Protocol.WIREGUARD, { vm.update { it.copy(protocolFilter = Protocol.WIREGUARD) } }, { Text("WireGuard") })
                        FilterChip(s.protocolFilter == Protocol.XRAY, { vm.update { it.copy(protocolFilter = Protocol.XRAY) } }, { Text("Xray") })
                    }
                    Text(
                        "ظاهر ${outcome.visible.size} من $total" +
                            (if (outcome.hiddenByPing > 0) " • ${outcome.hiddenByPing} بعيد اتحجب" else "") +
                            (if (outcome.hiddenByRegion > 0) " • ${outcome.hiddenByRegion} محجوب بالمنطقة" else ""),
                        color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                    )
                    if (!s.strictProximity) {
                        Text("وضع \"القريب فقط\" مقفول: السيرفرات البعيدة ظاهرة ومسموحة.", color = Warn, fontSize = 12.sp)
                    }
                }
            }
        }
        if (outcome.visible.isEmpty() && !loading) {
            item {
                Text(
                    if (total == 0) "مفيش سيرفرات. اضغط + وضيف سيرفر (إعدادات WireGuard أو رابط vless) أو حط رابط قائمة من الإعدادات."
                    else "كل السيرفرات اتحجبت بالفلاتر الحالية.",
                    color = TextDim, modifier = Modifier.padding(16.dp),
                )
            }
        }
        items(outcome.visible, key = { it.server.id }) { sp ->
            ServerRow(
                sp = sp,
                selected = !s.autoSelect && s.selectedServerId == sp.server.id,
                onClick = { vm.selectServer(sp.server.id) },
                onDelete = if (sp.server.manual) ({ vm.removeManualServer(sp.server.id) }) else null,
            )
        }
    }

    if (showAdd) AddServerDialog(onDismiss = { showAdd = false }) { input, cc, cn, city, region ->
        if (vm.addManualServer(input, cc, cn, city, region)) showAdd = false
    }
}

@Composable
private fun ServerRow(sp: ServerWithPing, selected: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)?) {
    val prox = sp.proximity
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = if (selected) Surface2 else Surface1),
        shape = RoundedCornerShape(14.dp),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(flag(sp.server.country), fontSize = 26.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(sp.server.name, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(
                        sp.server.countryName.ifBlank { null },
                        sp.server.region?.label,
                        sp.server.protocol.label(),
                        if (sp.server.manual) "يدوي" else null,
                    ).joinToString(" • "),
                    color = TextDim, fontSize = 12.sp,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                SignalBars(prox)
                val p = sp.ping
                Text(
                    when {
                        p == null -> "جاري القياس"
                        !p.ok -> "لا يستجيب"
                        else -> "${p.medianMs}ms"
                    },
                    color = proxColor(prox), fontWeight = FontWeight.Bold, fontSize = 14.sp,
                )
                Text(prox.label, color = TextDim, fontSize = 11.sp)
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "حذف", tint = TextDim) }
            }
        }
    }
}

/** مؤشر القرب: 4 أعمدة زي إشارة الشبكة */
@Composable
private fun SignalBars(p: Proximity) {
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..4) {
            Box(
                Modifier.width(5.dp).height((5 + i * 4).dp).clip(RoundedCornerShape(1.dp))
                    .background(if (i <= p.bars) proxColor(p) else Surface2)
            )
        }
    }
}

@Composable
private fun AddServerDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String, String, Region?) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var cc by remember { mutableStateOf("") }
    var cn by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var region by remember { mutableStateOf<Region?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("إضافة سيرفر") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(input, { input = it }, label = { Text("إعدادات WireGuard أو رابط vless://") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp))
                OutlinedTextField(cc, { cc = it.take(2) }, label = { Text("كود الدولة (PL, DE, EG)") }, singleLine = true)
                OutlinedTextField(cn, { cn = it }, label = { Text("اسم الدولة") }, singleLine = true)
                OutlinedTextField(city, { city = it }, label = { Text("المدينة") }, singleLine = true)
                Text("المنطقة", modifier = Modifier.padding(top = 6.dp))
                RegionChips(selected = setOfNotNull(region?.code)) { code ->
                    region = Region.parse(code).takeIf { it != region }
                }
            }
        },
        confirmButton = { Button(onClick = { onAdd(input, cc, cn, city, region) }, enabled = input.isNotBlank()) { Text("إضافة") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegionChips(selected: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Region.values().forEach { r ->
            FilterChip(selected = r.code in selected, onClick = { onToggle(r.code) }, label = { Text(r.label) })
        }
    }
}

// ============================================================== الإعدادات

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val s by vm.settings.collectAsState()
    val ctx = LocalContext.current
    var picker by remember { mutableStateOf<String?>(null) } // "games" | "excluded"
    var url by remember(s.serverUrl) { mutableStateOf(s.serverUrl) }
    var blocked by remember(s.blockedCountries) { mutableStateOf(s.blockedCountries.joinToString(", ")) }
    var gameCountries by remember(s.gameGeoCountries) { mutableStateOf(s.gameGeoCountries.joinToString(", ")) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("الإعدادات", fontSize = 20.sp, fontWeight = FontWeight.Bold)

        Section("القرب الجغرافي") {
            Text("المناطق المسموحة (لو مفيش اختيار = كل المناطق)", color = TextDim, fontSize = 12.sp)
            RegionChips(selected = s.allowedRegions) { code ->
                vm.update { st -> st.copy(allowedRegions = if (code in st.allowedRegions) st.allowedRegions - code else st.allowedRegions + code) }
            }
            OutlinedTextField(
                blocked, { blocked = it },
                label = { Text("دول محجوبة بالكامل (مثال: US, BR, JP)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedButton(onClick = { vm.update { it.copy(blockedCountries = parseCodes(blocked, upper = true)) } }) { Text("حفظ الدول المحجوبة") }
        }

        Section("تطبيقات اللعب و Split Tunneling") {
            SettingSwitch("وضع الألعاب", "الـ VPN يشتغل للألعاب المختارة بس، وباقي التطبيقات تطلع مباشرة", s.gameMode) { v ->
                vm.update { it.copy(gameMode = v) }
            }
            OutlinedButton(onClick = { picker = "games" }, enabled = s.gameMode) { Text("اختيار الألعاب (${s.gameApps.size})") }
            Text("استثناء تطبيقات من الـ VPN (لما وضع الألعاب مقفول)", color = TextDim, fontSize = 12.sp)
            OutlinedButton(onClick = { picker = "excluded" }, enabled = !s.gameMode) { Text("التطبيقات المستثناة (${s.excludedApps.size})") }
        }

        Section("فلتر اتصالات اللعبة (Xray فقط)") {
            Text(
                "بيحجب أي اتصال من اللعبة لدول بره القائمة (زي Geo-Filter في الراوترات). " +
                    "محتاج وضع الألعاب. ممكن يطوّل وقت البحث عن ماتش.",
                color = TextDim, fontSize = 12.sp,
            )
            SettingSwitch("تفعيل الفلتر", null, s.gameGeoFilter) { v -> vm.update { it.copy(gameGeoFilter = v) } }
            OutlinedTextField(
                gameCountries, { gameCountries = it },
                label = { Text("الدول المسموحة (eg, sa, ae ...)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            OutlinedButton(onClick = { vm.update { it.copy(gameGeoCountries = parseCodes(gameCountries, upper = false)) } }) { Text("حفظ الدول") }
        }

        Section("الاتصال و Kill Switch") {
            SettingSwitch("إعادة الاتصال التلقائي", "عند انقطاع الشبكة أو توقف السيرفر", s.autoReconnect) { v ->
                vm.update { it.copy(autoReconnect = v) }
            }
            Text(
                "الـ Kill Switch الكامل في أندرويد بيتفعّل من النظام: افتح إعدادات الـ VPN ← NearPlay ← فعّل " +
                    "\"VPN دائم التشغيل\" و\"حظر الاتصالات بدون VPN\". كده أي حركة بتتمنع لو النفق وقع.",
                color = TextDim, fontSize = 12.sp,
            )
            Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) {
                Text("فتح إعدادات الـ VPN في النظام")
            }
        }

        Section("مصدر السيرفرات") {
            Text("رابط ملف servers.json (اختياري). السيرفرات اليدوية بتفضل موجودة دايماً.", color = TextDim, fontSize = 12.sp)
            OutlinedTextField(url, { url = it }, label = { Text("https://...") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedButton(onClick = { vm.update { it.copy(serverUrl = url.trim()) }; vm.refresh() }) { Text("حفظ وتحديث") }
        }
    }

    picker?.let { kind ->
        AppPickerDialog(
            vm = vm,
            title = if (kind == "games") "اختار الألعاب" else "التطبيقات المستثناة",
            initial = if (kind == "games") s.gameApps else s.excludedApps,
            onDismiss = { picker = null },
        ) { chosen ->
            vm.update { if (kind == "games") it.copy(gameApps = chosen) else it.copy(excludedApps = chosen) }
            picker = null
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Surface1), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = Accent)
            content()
        }
    }
}

@Composable
private fun SettingSwitch(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            sub?.let { Text(it, color = TextDim, fontSize = 12.sp) }
        }
        Switch(checked, onChange)
    }
}

@Composable
private fun AppPickerDialog(
    vm: MainViewModel,
    title: String,
    initial: Set<String>,
    onDismiss: () -> Unit,
    onDone: (Set<String>) -> Unit,
) {
    var apps by remember { mutableStateOf<List<AppEntry>?>(null) }
    var chosen by remember { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = vm.installedApps() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("بحث") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val list = apps
                if (list == null) {
                    CircularProgressIndicator(Modifier.padding(16.dp))
                } else {
                    val filtered = list.filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
                    LazyColumn(Modifier.heightIn(max = 380.dp)) {
                        items(filtered, key = { it.pkg }) { a ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    chosen = if (a.pkg in chosen) chosen - a.pkg else chosen + a.pkg
                                }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(a.pkg in chosen, onCheckedChange = null)
                                Column {
                                    Text(a.label)
                                    Text(a.pkg, color = TextDim, fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { Button(onClick = { onDone(chosen) }) { Text("حفظ") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

// ============================================================== أدوات

fun flag(cc: String): String {
    if (cc.length != 2 || !cc.all { it.isLetter() }) return "🌐"
    return cc.uppercase().map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
}

fun fmtSpeed(bps: Long): String = when {
    bps < 1024 -> "$bps B/s"
    bps < 1024 * 1024 -> String.format("%.1f KB/s", bps / 1024.0)
    else -> String.format("%.2f MB/s", bps / 1024.0 / 1024.0)
}

fun pingColor(ms: Int?): Color = when {
    ms == null -> TextDim
    ms <= 60 -> Accent
    ms <= 120 -> Warn
    else -> Danger
}

fun proxColor(p: Proximity): Color = when (p) {
    Proximity.VERY_NEAR, Proximity.NEAR -> Accent
    Proximity.MEDIUM -> Warn
    Proximity.FAR, Proximity.DOWN -> Danger
}

fun Protocol.label(): String = if (this == Protocol.WIREGUARD) "WireGuard" else "Xray"

private fun parseCodes(text: String, upper: Boolean): Set<String> =
    text.split(',', ' ', '،').map { it.trim() }.filter { it.length == 2 }
        .map { if (upper) it.uppercase() else it.lowercase() }.toSet()
