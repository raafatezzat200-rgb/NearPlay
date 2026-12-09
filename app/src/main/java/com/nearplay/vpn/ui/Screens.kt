package com.nearplay.vpn.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.List
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nearplay.vpn.model.Countries
import com.nearplay.vpn.model.Country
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

    Box(Modifier.fillMaxSize().background(BackgroundGradient)) {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { SnackbarHost(snackbar) },
            bottomBar = {
                NavigationBar(containerColor = Surface1.copy(alpha = 0.92f)) {
                    NavTab(tab == 0, "الرئيسية", Icons.Outlined.Home) { tab = 0 }
                    NavTab(tab == 1, "السيرفرات", Icons.Outlined.List) { tab = 1 }
                    NavTab(tab == 2, "الإعدادات", Icons.Outlined.Settings) { tab = 2 }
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
    }

    val settings by vm.settings.collectAsState()
    val all by vm.allServersState.collectAsState()
    alert?.let { text ->
        // لو الدولة المختارة مفيهاش سيرفرات: نعرض حل بضغطة واحدة بدل رسالة بس
        val chosen = settings.preferredCountry
        val countryEmpty = chosen != null && all.none { it.server.country.equals(chosen, true) }
        AlertDialog(
            onDismissRequest = vm::clearAlert,
            containerColor = Surface1,
            confirmButton = {
                if (countryEmpty) {
                    Button(
                        onClick = { vm.useFreeServerInstead() },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentAlt),
                    ) { Text("⚡ استخدم السيرفر المجاني") }
                } else {
                    TextButton(onClick = vm::clearAlert) { Text("تمام", color = Accent) }
                }
            },
            dismissButton = if (countryEmpty) {
                { TextButton(onClick = vm::clearAlert) { Text("إلغاء", color = TextDim) } }
            } else null,
            title = { Text("تنبيه", style = neonText(Accent, 12f)) },
            text = { Text(text) },
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavTab(
    selected: Boolean, label: String, icon: ImageVector, onClick: () -> Unit,
) {
    NavigationBarItem(
        selected = selected,
        onClick = onClick,
        icon = { NeonIcon(icon, label, if (selected) Accent else TextDim, glow = selected) },
        label = { Text(label, style = if (selected) neonText(Accent, 10f) else neonText(TextDim, 0f)) },
        colors = NavigationBarItemDefaults.colors(indicatorColor = AccentAlt.copy(alpha = 0.16f)),
    )
}

// ============================================================== الرئيسية

@Composable
fun HomeScreen(vm: MainViewModel, onToggle: () -> Unit) {
    val state by vm.vpnState.collectAsState()
    val stats by vm.stats.collectAsState()
    val s by vm.settings.collectAsState()
    val outcome by vm.outcome.collectAsState()
    val all by vm.allServersState.collectAsState()
    var pickCountry by remember { mutableStateOf(false) }

    val (statusText, color) = when (state) {
        is VpnState.Connected -> "متصل" to Accent
        is VpnState.Connecting -> "جاري الاتصال…" to AccentAlt
        is VpnState.Reconnecting -> "إعادة الاتصال…" to AccentAlt
        VpnState.Measuring -> "بنقيس البينج…" to AccentAlt
        is VpnState.Error -> "فشل الاتصال" to Danger
        VpnState.Disconnected -> "غير متصل" to TextDim
    }
    val statusColor by animateColorAsState(color, label = "status")
    val busy = state is VpnState.Connecting || state is VpnState.Reconnecting || state == VpnState.Measuring
    val connected = state is VpnState.Connected
    val intensity by animateFloatAsState(if (connected) 1f else if (busy) 0.6f else 0.25f, label = "glow")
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
        Text("Top10", fontSize = 30.sp, fontWeight = FontWeight.Black, style = neonText(Accent, 28f))
        Text("Gaming VPN", fontSize = 12.sp, letterSpacing = 4.sp, style = neonText(AccentAlt, 14f))
        Spacer(Modifier.height(22.dp))

        // زرار الاتصال الكبير بحلقة نيون
        Box(
            Modifier.size(230.dp).neonRing(listOf(Accent, AccentAlt), intensity),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier.size(170.dp).clip(CircleShape).background(Surface1).clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (busy) CircularProgressIndicator(color = AccentAlt, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                    else PowerGlyph(if (connected) Accent else TextDim.copy(alpha = 0.9f), 64.dp)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (connected || busy) "قطع" else "اتصال",
                        fontSize = 20.sp, fontWeight = FontWeight.Bold,
                        style = neonText(if (connected) Accent else Color.White, if (connected) 16f else 0f),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(statusText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, style = neonText(statusColor, 14f))
        connectedServer?.let {
            Text("${flag(it.country)} ${Countries.label(it)} • ${it.name} • ${it.protocol.label()}", color = TextDim, fontSize = 13.sp)
        }
        if (state is VpnState.Error) {
            Text((state as VpnState.Error).message, color = Danger, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }

        Spacer(Modifier.height(18.dp))
        if (all.none { it.server.id.startsWith("warp-") }) {
            FreeServerCard(vm)
            Spacer(Modifier.height(10.dp))
        }
        CountryCard(s.preferredCountry, all) { pickCountry = true }

        Spacer(Modifier.height(12.dp))
        LiveStatsRow(stats, connected || state is VpnState.Reconnecting)

        Spacer(Modifier.height(12.dp))
        NeonCard {
            QuickSwitch(Icons.Outlined.LocationOn, "السيرفرات القريبة فقط", "حد البينج ${s.maxPingMs}ms • ممنوع التحويل لسيرفر بعيد", s.strictProximity) { v ->
                vm.update { it.copy(strictProximity = v) }
            }
            HorizontalDivider(color = Surface2)
            QuickSwitch(Icons.Outlined.Lock, "قفل السيرفر أثناء اللعب", "مفيش أي تبديل تلقائي لحد ما تقطع بنفسك", s.matchLock) { v ->
                vm.update { it.copy(matchLock = v) }
            }
            HorizontalDivider(color = Surface2)
            QuickSwitch(
                Icons.Outlined.Star, "اختيار تلقائي لأقرب سيرفر",
                if (s.autoSelect) "الأقل بينج والأكثر ثباتاً وقت الاتصال" else "مختار يدوياً من قائمة السيرفرات",
                s.autoSelect,
            ) { v -> vm.update { it.copy(autoSelect = v) } }
        }
        Spacer(Modifier.height(10.dp))
        val best = outcome.visible.firstOrNull { it.ping?.ok == true }
        Text(
            if (best != null) "أقرب سيرفر حالياً: ${flag(best.server.country)} ${Countries.label(best.server)} — ${best.server.name} (${best.ping?.medianMs}ms)"
            else "مفيش سيرفر ظاهر حالياً — راجع الدولة أو قائمة السيرفرات",
            color = TextDim, fontSize = 12.sp,
        )
    }

    if (pickCountry) {
        CountryPickerDialog(
            servers = all,
            selected = s.preferredCountry,
            allowAuto = true,
            onDismiss = { pickCountry = false },
        ) { code ->
            vm.update { it.copy(preferredCountry = code) }
            pickCountry = false
        }
    }
}

@Composable
private fun CountryCard(selected: String?, servers: List<ServerWithPing>, onClick: () -> Unit) {
    val country = Countries.find(selected)
    val inCountry = if (selected == null) servers else servers.filter { it.server.country.equals(selected, true) }
    val best = inCountry.mapNotNull { it.ping?.takeIf { p -> p.ok }?.medianMs }.minOrNull()
    NeonCard(Modifier.clickable(onClick = onClick)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (country != null) flag(country.code) else "🌐", fontSize = 30.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("الدولة", color = TextDim, fontSize = 12.sp)
                Text(country?.nameAr ?: "تلقائي — أقرب دولة", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    when {
                        inCountry.isEmpty() -> "مفيش سيرفرات هنا لسه"
                        best != null -> "${inCountry.size} سيرفر • أحسن بينج ${best}ms"
                        else -> "${inCountry.size} سيرفر"
                    },
                    color = if (inCountry.isEmpty()) Warn else TextDim, fontSize = 12.sp,
                )
            }
            Text("تغيير", style = neonText(Accent, 10f), fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun LiveStatsRow(stats: LiveStats, active: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatBox("البينج", if (active) stats.pingMs?.let { "${it}ms" } ?: "—" else "—", pingColor(if (active) stats.pingMs else null), Modifier.weight(1f))
        StatBox(
            "الثبات",
            if (active) stats.stability.label else "—",
            if (!active) TextDim else when (stats.stability) {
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
        StatBox("تحميل ↓", if (active) fmtSpeed(stats.downBps) else "—", if (active) AccentAlt else TextDim, Modifier.weight(1f))
        StatBox("رفع ↑", if (active) fmtSpeed(stats.upBps) else "—", if (active) AccentAlt else TextDim, Modifier.weight(1f))
    }
}

@Composable
private fun StatBox(title: String, value: String, valueColor: Color, modifier: Modifier, sub: String? = null) {
    NeonCard(modifier, padding = 12) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = TextDim, fontSize = 12.sp)
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, style = neonText(valueColor, if (valueColor == TextDim) 0f else 14f))
            sub?.let { Text(it, color = TextDim, fontSize = 11.sp) }
        }
    }
}

@Composable
private fun QuickSwitch(icon: ImageVector, title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        NeonIcon(icon, null, if (checked) Accent else TextDim, size = 22.dp, glow = checked)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(sub, color = TextDim, fontSize = 12.sp)
        }
        NeonSwitch(checked, onChange)
    }
}

@Composable
private fun NeonSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = AccentAlt,
            checkedBorderColor = Accent,
            uncheckedThumbColor = TextDim,
            uncheckedTrackColor = Surface2,
            uncheckedBorderColor = Surface2,
        ),
    )
}

@Composable
private fun NeonCard(modifier: Modifier = Modifier, padding: Int = 14, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Surface1.copy(alpha = 0.85f))
            .neonBorder()
            .padding(padding.dp)
    ) {
        Column { content() }
    }
}

@Composable
private fun FreeServerCard(vm: MainViewModel) {
    val creating by vm.creatingWarp.collectAsState()
    val all by vm.allServersState.collectAsState()
    val hasWarp = all.any { it.server.id.startsWith("warp-") }
    NeonCard(Modifier.clickable(enabled = !creating && !hasWarp) { vm.addFreeWarpServer() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("⚡", fontSize = 28.sp, style = neonText(Accent, 18f))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (hasWarp) "السيرفر المجاني جاهز" else "سيرفر مجاني بضغطة واحدة",
                    fontWeight = FontWeight.Bold, style = neonText(Accent, 10f),
                )
                Text(
                    if (hasWarp) "WARP • بيوصّلك بأقرب مركز بيانات تلقائياً"
                    else "WARP من Cloudflare • من غير تسجيل ولا كارت • أقرب مركز تلقائياً",
                    color = TextDim, fontSize = 12.sp,
                )
            }
            when {
                creating -> CircularProgressIndicator(Modifier.size(22.dp), color = AccentAlt, strokeWidth = 2.dp)
                hasWarp -> Text("✓", fontSize = 20.sp, style = neonText(Accent, 12f))
                else -> Text("إنشاء", fontWeight = FontWeight.SemiBold, style = neonText(AccentAlt, 10f))
            }
        }
    }
}

// ============================================================== اختيار الدولة

@Composable
fun CountryPickerDialog(
    servers: List<ServerWithPing>,
    selected: String?,
    allowAuto: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    // الدول اللي فيها سيرفرات تظهر الأول (مترتبة بالبينج)، وبعدها باقي الدول
    val stats = remember(servers) {
        servers.groupBy { it.server.country.uppercase() }.mapValues { (_, list) ->
            list.size to list.mapNotNull { it.ping?.takeIf { p -> p.ok }?.medianMs }.minOrNull()
        }
    }
    val extra = stats.keys.filter { Countries.find(it) == null }
        .map { code -> Country(code, servers.first { it.server.country.equals(code, true) }.server.countryName.ifBlank { code }, Region.EU) }
    val list = (Countries.all + extra)
        .filter { query.isBlank() || it.nameAr.contains(query) || it.code.contains(query, true) }
        .sortedWith(compareBy<Country>({ if (stats.containsKey(it.code)) 0 else 1 }, { stats[it.code]?.second ?: Int.MAX_VALUE }))

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface1,
        title = { Text("اختار الدولة", style = neonText(Accent, 12f)) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("بحث (هولندا، NL ...)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    if (allowAuto && query.isBlank()) {
                        item {
                            CountryRow("🌐", "تلقائي — أقرب دولة", "${servers.size} سيرفر", selected == null, true) { onSelect(null) }
                        }
                    }
                    items(list, key = { it.code }) { c ->
                        val st = stats[c.code]
                        CountryRow(
                            flag(c.code), c.nameAr,
                            when {
                                st == null -> "${c.region.label} • مفيش سيرفر"
                                st.second != null -> "${c.region.label} • ${st.first} سيرفر • ${st.second}ms"
                                else -> "${c.region.label} • ${st.first} سيرفر"
                            },
                            selected.equals(c.code, true), st != null,
                        ) { onSelect(c.code) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", color = Accent) } },
    )
}

@Composable
private fun CountryRow(flagText: String, name: String, sub: String, selected: Boolean, available: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) AccentAlt.copy(alpha = 0.18f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(flagText, fontSize = 24.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.SemiBold, color = if (available) Color.White else TextDim)
            Text(sub, color = if (available) Accent.copy(alpha = 0.85f) else TextDim, fontSize = 11.sp)
        }
        if (selected) Text("✓", style = neonText(Accent, 12f), fontSize = 18.sp)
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
    val all by vm.allServersState.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var pickCountry by remember { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("السيرفرات", fontSize = 22.sp, fontWeight = FontWeight.Bold, style = neonText(Accent, 16f), modifier = Modifier.weight(1f))
                if (loading) CircularProgressIndicator(Modifier.size(22.dp), color = AccentAlt, strokeWidth = 2.dp)
                IconButton(onClick = { vm.refresh() }) { NeonIcon(Icons.Outlined.Refresh, "إعادة القياس", Accent) }
                IconButton(onClick = { showAdd = true }) { NeonIcon(Icons.Outlined.Add, "إضافة سيرفر", AccentAlt) }
            }
        }
        item { FreeServerCard(vm) }
        item { CountryCard(s.preferredCountry, all) { pickCountry = true } }
        item {
            NeonCard {
                Text("حد البينج الأقصى", fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(40, 60, 80, 100, 150).forEach { v ->
                        NeonChip(s.maxPingMs == v, "${v}ms") { vm.update { it.copy(maxPingMs = v) } }
                    }
                }
                Text("البروتوكول", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    NeonChip(s.protocolFilter == null, "الكل") { vm.update { it.copy(protocolFilter = null) } }
                    NeonChip(s.protocolFilter == Protocol.WIREGUARD, "WireGuard") { vm.update { it.copy(protocolFilter = Protocol.WIREGUARD) } }
                    NeonChip(s.protocolFilter == Protocol.XRAY, "Xray") { vm.update { it.copy(protocolFilter = Protocol.XRAY) } }
                }
                Text(
                    "ظاهر ${outcome.visible.size} من $total" +
                        (if (outcome.hiddenByPing > 0) " • ${outcome.hiddenByPing} بعيد اتحجب" else "") +
                        (if (outcome.hiddenByRegion > 0) " • ${outcome.hiddenByRegion} بره الدولة/المنطقة" else ""),
                    color = TextDim, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
                )
                if (!s.strictProximity) {
                    Text("وضع \"القريب فقط\" مقفول: السيرفرات البعيدة ظاهرة ومسموحة.", color = Warn, fontSize = 12.sp)
                }
            }
        }
        if (outcome.visible.isEmpty() && !loading) {
            item {
                Text(
                    if (total == 0) "مفيش سيرفرات. دوس على السيرفر المجاني فوق، أو + لإضافة سيرفرك."
                    else "مفيش سيرفرات ظاهرة بالدولة/الفلاتر الحالية.",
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

    if (showAdd) AddServerDialog(all, onDismiss = { showAdd = false }) { input, country, city ->
        vm.addManualServer(input, country.code, country.nameAr, city, country.region) { ok -> if (ok) showAdd = false }
    }
    if (pickCountry) {
        CountryPickerDialog(all, s.preferredCountry, allowAuto = true, onDismiss = { pickCountry = false }) { code ->
            vm.update { it.copy(preferredCountry = code) }
            pickCountry = false
        }
    }
}

@Composable
private fun NeonChip(selected: Boolean, label: String, onClick: () -> Unit) {
    FilterChip(
        selected = selected, onClick = onClick,
        label = { Text(label, style = if (selected) neonText(Accent, 10f) else neonText(TextDim, 0f)) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Surface2,
            selectedContainerColor = AccentAlt.copy(alpha = 0.22f),
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true, selected = selected,
            borderColor = Surface2, selectedBorderColor = Accent,
        ),
    )
}

@Composable
private fun ServerRow(sp: ServerWithPing, selected: Boolean, onClick: () -> Unit, onDelete: (() -> Unit)?) {
    val prox = sp.proximity
    NeonCard(
        Modifier.clickable(onClick = onClick).then(if (selected) Modifier.neonBorder(alpha = 1f) else Modifier),
        padding = 12,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(flag(sp.server.country), fontSize = 26.sp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(sp.server.name, fontWeight = FontWeight.SemiBold)
                Text(
                    listOfNotNull(
                        Countries.label(sp.server),
                        sp.server.city.ifBlank { null },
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
                    fontWeight = FontWeight.Bold, fontSize = 14.sp, style = neonText(proxColor(prox), 12f),
                )
                Text(prox.label, color = TextDim, fontSize = 11.sp)
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete) { NeonIcon(Icons.Outlined.Delete, "حذف", Danger, size = 20.dp, glow = false) }
            }
        }
    }
}

/** مؤشر القرب: 4 أعمدة نيون زي إشارة الشبكة */
@Composable
private fun SignalBars(p: Proximity) {
    val c = proxColor(p)
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        for (i in 1..4) {
            Box(
                Modifier.width(5.dp).height((5 + i * 4).dp).clip(RoundedCornerShape(2.dp))
                    .background(if (i <= p.bars) c else Surface2)
            )
        }
    }
}

@Composable
private fun AddServerDialog(
    servers: List<ServerWithPing>,
    onDismiss: () -> Unit,
    onAdd: (String, Country, String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var country by remember { mutableStateOf<Country?>(null) }
    var pick by remember { mutableStateOf(false) }
    var fileError by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // استيراد ملف WireGuard (.conf) من الموبايل: القراءة في الخلفية، وبحد أقصى للحجم
    val filePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) scope.launch {
            val result = ConfFileReader.read(ctx, uri)
            result.onSuccess { (name, text) ->
                input = text
                fileError = null
                ConfFileReader.guessCountry(name, text)?.let { country = it }
            }.onFailure { fileError = it.message }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface1,
        title = { Text("إضافة سيرفر", style = neonText(Accent, 12f)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("📂 استيراد ملف WireGuard (.conf)") { filePicker.launch(arrayOf("*/*")) }
                fileError?.let { Text(it, color = Danger, fontSize = 12.sp) }
                OutlinedTextField(
                    input, { input = it }, label = { Text("أو الصق إعدادات WireGuard / رابط vless://") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 220.dp),
                )
                OutlinedButton(onClick = { pick = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(country?.let { "${flag(it.code)}  ${it.nameAr}" } ?: "اختار دولة السيرفر", color = if (country != null) Color.White else Accent)
                }
                OutlinedTextField(city, { city = it }, label = { Text("المدينة (اختياري)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { country?.let { onAdd(input, it, city) } },
                enabled = input.isNotBlank() && country != null,
                colors = ButtonDefaults.buttonColors(containerColor = AccentAlt),
            ) { Text("إضافة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = TextDim) } },
    )
    if (pick) {
        CountryPickerDialog(servers, country?.code, allowAuto = false, onDismiss = { pick = false }) { code ->
            country = Countries.find(code)
            pick = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegionChips(selected: Set<String>, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Region.values().forEach { r -> NeonChip(r.code in selected, r.label) { onToggle(r.code) } }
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
        Text("الإعدادات", fontSize = 22.sp, fontWeight = FontWeight.Bold, style = neonText(Accent, 16f))

        Section("القرب الجغرافي") {
            Text("المناطق المسموحة لما الدولة على \"تلقائي\" (من غير اختيار = كل المناطق)", color = TextDim, fontSize = 12.sp)
            RegionChips(selected = s.allowedRegions) { code ->
                vm.update { st -> st.copy(allowedRegions = if (code in st.allowedRegions) st.allowedRegions - code else st.allowedRegions + code) }
            }
            OutlinedTextField(
                blocked, { blocked = it },
                label = { Text("دول محجوبة بالكامل (مثال: US, BR, JP)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
            )
            NeonButton("حفظ الدول المحجوبة") { vm.update { it.copy(blockedCountries = parseCodes(blocked, upper = true)) } }
        }

        Section("تطبيقات اللعب و Split Tunneling") {
            SettingSwitch("وضع الألعاب", "الـ VPN يشتغل للألعاب المختارة بس، وباقي التطبيقات تطلع مباشرة", s.gameMode) { v ->
                vm.update { it.copy(gameMode = v) }
            }
            NeonButton("اختيار الألعاب (${s.gameApps.size})", enabled = s.gameMode) { picker = "games" }
            Text("استثناء تطبيقات من الـ VPN (لما وضع الألعاب مقفول)", color = TextDim, fontSize = 12.sp)
            NeonButton("التطبيقات المستثناة (${s.excludedApps.size})", enabled = !s.gameMode) { picker = "excluded" }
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
            NeonButton("حفظ الدول") { vm.update { it.copy(gameGeoCountries = parseCodes(gameCountries, upper = false)) } }
        }

        Section("الاتصال و Kill Switch") {
            SettingSwitch("إعادة الاتصال التلقائي", "عند انقطاع الشبكة أو توقف السيرفر", s.autoReconnect) { v ->
                vm.update { it.copy(autoReconnect = v) }
            }
            Text(
                "الـ Kill Switch الكامل في أندرويد بيتفعّل من النظام: افتح إعدادات الـ VPN ← Top10 ← فعّل " +
                    "\"VPN دائم التشغيل\" و\"حظر الاتصالات بدون VPN\". كده أي حركة بتتمنع لو النفق وقع.",
                color = TextDim, fontSize = 12.sp,
            )
            NeonButton("فتح إعدادات الـ VPN في النظام") {
                ctx.startActivity(Intent(Settings.ACTION_VPN_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }

        CrashSection(vm)

        Section("مصدر السيرفرات") {
            Text("رابط ملف servers.json (اختياري). السيرفرات اليدوية بتفضل موجودة دايماً.", color = TextDim, fontSize = 12.sp)
            OutlinedTextField(url, { url = it }, label = { Text("https://...") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            NeonButton("حفظ وتحديث") { vm.update { it.copy(serverUrl = url.trim()) }; vm.refresh() }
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
private fun CrashSection(vm: MainViewModel) {
    val report by vm.crashReport.collectAsState()
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    LaunchedEffect(Unit) { vm.loadCrashReport() }
    Section("تقرير الأعطال") {
        if (report == null) {
            Text("مفيش أعطال متسجّلة ✅", color = TextDim, fontSize = 12.sp)
        } else {
            Text("التطبيق وقع قبل كده. انسخ التقرير وابعتهولي عشان أصلّح السبب.", color = Warn, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NeonButton("نسخ التقرير") {
                    clipboard.setText(androidx.compose.ui.text.AnnotatedString(report.orEmpty()))
                    vm.message.value = "اتنسخ التقرير ✅"
                }
                NeonButton("مسح") { vm.clearCrashReport() }
            }
        }
    }
}

@Composable
private fun NeonButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick, enabled = enabled,
        border = androidx.compose.foundation.BorderStroke(1.dp, if (enabled) NeonGradient else androidx.compose.ui.graphics.SolidColor(Surface2)),
    ) {
        Text(text, style = if (enabled) neonText(Accent, 8f) else neonText(TextDim, 0f))
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    NeonCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, fontWeight = FontWeight.Bold, style = neonText(AccentAlt, 12f))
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
        NeonSwitch(checked, onChange)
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
        containerColor = Surface1,
        title = { Text(title, style = neonText(Accent, 12f)) },
        text = {
            Column {
                OutlinedTextField(query, { query = it }, label = { Text("بحث") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                val list = apps
                if (list == null) {
                    CircularProgressIndicator(Modifier.padding(16.dp), color = AccentAlt)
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
                                Checkbox(
                                    a.pkg in chosen, onCheckedChange = null,
                                    colors = CheckboxDefaults.colors(checkedColor = AccentAlt, checkmarkColor = Color.White),
                                )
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
        confirmButton = {
            Button(onClick = { onDone(chosen) }, colors = ButtonDefaults.buttonColors(containerColor = AccentAlt)) { Text("حفظ") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = TextDim) } },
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
