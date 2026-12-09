package com.qalam.mihrab

import android.content.Context
import android.content.Intent
import android.os.BatteryManager
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qalam.core.eink.astro.HijriCalendar
import com.qalam.core.eink.astro.LocationResolver
import com.qalam.core.eink.astro.PrayerAndAstroEngine
import com.qalam.core.eink.components.AstrolbEmblem
import com.qalam.core.eink.components.BayanEmblem
import com.qalam.core.eink.components.CleanInkFlashOverlay
import com.qalam.core.eink.components.EInkButton
import com.qalam.core.eink.components.EInkDivider
import com.qalam.core.eink.components.EInkInputRow
import com.qalam.core.eink.components.EInkPaginationBar
import com.qalam.core.eink.components.EInkTag
import com.qalam.core.eink.components.HudBracketCard
import com.qalam.core.eink.components.KitabEmblem
import com.qalam.core.eink.components.MihrabEmblem
import com.qalam.core.eink.components.QalamEmblem
import com.qalam.core.eink.components.SegmentedProgressBar
import com.qalam.core.eink.components.WaraqEmblem
import com.qalam.core.eink.hardware.BooxKeyDispatcher
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.theme.LocalEInkColors
import com.qalam.core.eink.theme.QalamEInkTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class InstalledApp(
    val label: String,
    val packageName: String
)

data class SuiteTileSpec(
    val key: String,
    val name: String,
    val subtitle: String,
    val packageName: String
)

class MainActivity : ComponentActivity() {

    private val suiteTiles = listOf(
        SuiteTileSpec("qalam", "QALAM", "Daily Brief & OPDS", "com.qalam.einkreader"),
        SuiteTileSpec("astrolb", "ASTROLB", "Astrolabe & Ayah/Hadith", "com.qalam.astrolb"),
        SuiteTileSpec("bayan", "BAYAN", "Qur'an & Root-Weave", "com.qalam.bayan"),
        SuiteTileSpec("waraq", "WARAQ", "HF Papers & Diagrams", "com.qalam.waraq"),
        SuiteTileSpec("kitab", "KITAB", "EPUB · MOBI · PDF Books", "com.qalam.kitab")
    )

    private val hardwareEvents = MutableSharedFlow<HardwarePageAction>(extraBufferCapacity = 4)
    private var isTextInputFocused = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("mihrab_launcher_prefs", Context.MODE_PRIVATE)
        val locationResolver = LocationResolver(this)

        setContent {
            val scope = rememberCoroutineScope()
            var darkInk by remember { mutableStateOf(prefs.getBoolean("dark_ink", false)) }
            var cleanInkPhase by remember { mutableIntStateOf(0) }
            var showAllApps by remember { mutableStateOf(false) }
            var searchQuery by remember { mutableStateOf("") }
            var drawerPage by remember { mutableIntStateOf(0) }
            var banner by remember { mutableStateOf("") }

            var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
            var location by remember { mutableStateOf(locationResolver.loadCached()) }
            var batteryPct by remember { mutableIntStateOf(readBatteryPercent()) }
            var installedApps by remember { mutableStateOf(queryInstalledLaunchableApps()) }
            var pinnedPackages by remember {
                mutableStateOf(
                    prefs.getStringSet("pinned_pkgs", null)?.toSet()
                        ?: autoDetectDefaultPins(installedApps)
                )
            }

            // Refresh location once + calm 30s E-Ink heartbeat
            LaunchedEffect(Unit) {
                location = locationResolver.detectNow(forceRefresh = false)
                while (isActive) {
                    nowMillis = System.currentTimeMillis()
                    batteryPct = readBatteryPercent()
                    delay(30_000L)
                }
            }

            fun cleanInk() {
                scope.launch {
                    cleanInkPhase = 1
                    delay(130)
                    cleanInkPhase = 2
                    delay(80)
                    cleanInkPhase = 0
                }
            }

            fun togglePin(pkg: String) {
                val updated = if (pkg in pinnedPackages) pinnedPackages - pkg else pinnedPackages + pkg
                pinnedPackages = updated
                prefs.edit().putStringSet("pinned_pkgs", updated).apply()
            }

            fun launchPkg(pkg: String, fallbackName: String) {
                val launchIntent = packageManager.getLaunchIntentForPackage(pkg)
                if (launchIntent != null) {
                    startActivity(launchIntent)
                } else {
                    banner = "$fallbackName NOT INSTALLED YET"
                }
            }

            val schedule = remember(location, nowMillis / 600_000L) {
                PrayerAndAstroEngine.calculateForNow(location.latitude, location.longitude, location.method, nowMillis = nowMillis)
            }
            val nextPrayer = remember(schedule, nowMillis) {
                PrayerAndAstroEngine.nextPrayer(schedule, nowMillis)
            }

            val suitePkgSet = remember { suiteTiles.map { it.packageName }.toSet() + packageName }
            val installedMap = remember(installedApps) { installedApps.associateBy { it.packageName } }
            val filteredDrawerApps = remember(installedApps, searchQuery) {
                val q = searchQuery.trim().lowercase()
                installedApps
                    .filterNot { it.packageName == packageName }
                    .filter { q.isEmpty() || it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
            }

            val pageSize = 9
            val totalPages = ((filteredDrawerApps.size + pageSize - 1) / pageSize).coerceAtLeast(1)
            if (drawerPage >= totalPages) drawerPage = (totalPages - 1).coerceAtLeast(0)

            LaunchedEffect(totalPages, showAllApps) {
                hardwareEvents.collect { action ->
                    if (showAllApps) {
                        when (action) {
                            HardwarePageAction.NEXT -> if (drawerPage < totalPages - 1) drawerPage++
                            HardwarePageAction.PREV -> if (drawerPage > 0) drawerPage--
                        }
                    } else if (action == HardwarePageAction.NEXT) {
                        showAllApps = true
                    }
                }
            }

            QalamEInkTheme(darkInk = darkInk) {
                val c = LocalEInkColors.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(c.paper)
                        .systemBarsPadding()
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // ---- TOP CELESTIAL & STATUS HEADER ----
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                MihrabEmblem()
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "MIHRAB // BOOX E-INK OS",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 14.sp,
                                        letterSpacing = 1.sp,
                                        color = c.ink
                                    )
                                    Text(
                                        text = "${location.city.uppercase()} · BAT $batteryPct%",
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 10.sp,
                                        color = c.inkMuted
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                EInkButton(
                                    text = if (darkInk) "PAPER" else "DARK",
                                    onClick = {
                                        darkInk = !darkInk
                                        prefs.edit().putBoolean("dark_ink", darkInk).apply()
                                    },
                                    compact = true
                                )
                                EInkButton(text = "◈", onClick = { cleanInk() }, compact = true)
                            }
                        }
                        EInkDivider(thickness = 2.dp)

                        if (banner.isNotBlank()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.invertedBg)
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "▸ $banner",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    color = c.invertedText
                                )
                            }
                        }

                        if (!showAllApps) {
                            // ---- SERENE MONOCHROME HOME CANVAS ----
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .verticalScroll(rememberScrollState())
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Hero Clock + Hijri + Next Prayer
                                HudBracketCard(
                                    label = HijriCalendar.gregorianHeader(nowMillis),
                                    rightLabel = HijriCalendar.hijriHeader(nowMillis)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = HijriCalendar.clock24(nowMillis),
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 48.sp,
                                            letterSpacing = 2.sp,
                                            color = c.ink
                                        )
                                        Column(horizontalAlignment = Alignment.End) {
                                            EInkTag(text = "NEXT: ${nextPrayer.name}", inverted = true)
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = nextPrayer.timeFormatted,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 20.sp,
                                                color = c.ink
                                            )
                                            Text(
                                                text = "IN ${nextPrayer.countdownFormatted}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 10.5.sp,
                                                color = c.inkMuted
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    SegmentedProgressBar(fraction = nextPrayer.progressFraction, segments = 20)
                                }

                                // 2x2 QALAM SUITE Command Grid
                                Text(
                                    text = "QALAM E-INK SUITE",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    letterSpacing = 1.sp,
                                    color = c.inkMuted
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    suiteTiles.chunked(2).forEach { rowTiles ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            rowTiles.forEach { tile ->
                                                val installed = tile.packageName in installedMap
                                                SuiteCommandTile(
                                                    spec = tile,
                                                    installed = installed,
                                                    onClick = { launchPkg(tile.packageName, tile.name) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Pinned Boox & Reading Apps
                                val pinnedList = pinnedPackages
                                    .filterNot { it in suitePkgSet }
                                    .mapNotNull { installedMap[it] }
                                    .sortedBy { it.label.lowercase() }

                                HudBracketCard(
                                    label = "PINNED BOOX APPS (${pinnedList.size})",
                                    rightLabel = "MANAGE IN ALL APPS"
                                ) {
                                    if (pinnedList.isEmpty()) {
                                        Text(
                                            text = "Open ALL APPS below and tap [☆ PIN] on NeoReader, Notes, Kindle, KOReader, or BOOXDrop.",
                                            fontFamily = FontFamily.Serif,
                                            fontSize = 13.sp,
                                            color = c.inkSecondary
                                        )
                                    } else {
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            pinnedList.chunked(2).forEach { pair ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    pair.forEach { app ->
                                                        EInkButton(
                                                            text = app.label.uppercase(),
                                                            onClick = { launchPkg(app.packageName, app.label) },
                                                            modifier = Modifier.weight(1f)
                                                        )
                                                    }
                                                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }

                                // Quiet contemplation strip + Home Settings action
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "\"In the remembrance of Allah do hearts find tranquility.\" (13:28)",
                                        fontFamily = FontFamily.Serif,
                                        fontStyle = FontStyle.Italic,
                                        fontSize = 12.sp,
                                        color = c.inkMuted,
                                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                                    )
                                    EInkButton(
                                        text = "SET DEFAULT HOME",
                                        onClick = {
                                            runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
                                        },
                                        compact = true
                                    )
                                }
                            }
                        } else {
                            // ---- ZERO-SCROLL PAGINATED A–Z APP DRAWER ----
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    EInkInputRow(
                                        label = "",
                                        value = searchQuery,
                                        onValueChange = {
                                            searchQuery = it
                                            drawerPage = 0
                                        },
                                        placeholder = "FILTER ${filteredDrawerApps.size} INSTALLED APPS...",
                                        onTextInputFocus = { isTextInputFocused = it },
                                        modifier = Modifier.weight(1f)
                                    )
                                    EInkButton(
                                        text = "↻",
                                        onClick = { installedApps = queryInstalledLaunchableApps() },
                                        compact = true
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val from = (drawerPage * pageSize).coerceAtMost(filteredDrawerApps.size)
                                    val to = (from + pageSize).coerceAtMost(filteredDrawerApps.size)
                                    filteredDrawerApps.subList(from, to).forEach { app ->
                                        val isPinned = app.packageName in pinnedPackages
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(1.2.dp, c.borderStrong)
                                                .clickable { launchPkg(app.packageName, app.label) }
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = app.label,
                                                    fontFamily = FontFamily.Serif,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 16.sp,
                                                    color = c.ink,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = app.packageName,
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 9.sp,
                                                    color = c.inkMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            EInkButton(
                                                text = if (isPinned) "★ PINNED" else "☆ PIN",
                                                onClick = { togglePin(app.packageName) },
                                                inverted = isPinned,
                                                compact = true
                                            )
                                        }
                                    }
                                }
                            }

                            EInkPaginationBar(
                                currentPage = drawerPage,
                                totalPages = totalPages,
                                onPrev = { if (drawerPage > 0) drawerPage-- },
                                onNext = { if (drawerPage < totalPages - 1) drawerPage++ }
                            )
                        }

                        // ---- BOTTOM HOME / ALL APPS DOCK ----
                        EInkDivider(thickness = 2.dp)
                        Row(modifier = Modifier.fillMaxWidth().background(c.paper)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (!showAllApps) c.invertedBg else c.paper)
                                    .clickable { showAllApps = false }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "◈ MIHRAB HOME",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = if (!showAllApps) c.invertedText else c.ink
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .background(if (showAllApps) c.invertedBg else c.paper)
                                    .border(0.5.dp, c.borderStrong)
                                    .clickable {
                                        installedApps = queryInstalledLaunchableApps()
                                        showAllApps = true
                                    }
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "≡ ALL APPS (${installedApps.size})",
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = if (showAllApps) c.invertedText else c.ink
                                )
                            }
                        }
                    }

                    CleanInkFlashOverlay(phase = cleanInkPhase)
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val consumed = BooxKeyDispatcher.handleKeyEvent(
            event = event,
            isTextInputActive = isTextInputFocused,
            invertButtons = false,
            onPageAction = { hardwareEvents.tryEmit(it) }
        )
        return if (consumed) true else super.dispatchKeyEvent(event)
    }

    private fun readBatteryPercent(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return 100
        return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
    }

    private fun queryInstalledLaunchableApps(): List<InstalledApp> {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        return packageManager.queryIntentActivities(mainIntent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val label = info.loadLabel(packageManager)?.toString()?.trim().orEmpty().ifBlank { pkg }
                InstalledApp(label = label, packageName = pkg)
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun autoDetectDefaultPins(apps: List<InstalledApp>): Set<String> {
        val preferredHints = listOf("onyx", "boox", "neoreader", "koreader", "kindle", "obsidian", "settings")
        return apps
            .filter { a ->
                val low = "${a.label} ${a.packageName}".lowercase()
                preferredHints.any { low.contains(it) }
            }
            .take(6)
            .map { it.packageName }
            .toSet()
    }
}

@Composable
private fun SuiteCommandTile(
    spec: SuiteTileSpec,
    installed: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalEInkColors.current
    Column(
        modifier = modifier
            .background(c.paper)
            .border(1.8.dp, if (installed) c.borderStrong else c.borderSubtle)
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (spec.key) {
                "qalam" -> QalamEmblem()
                "astrolb" -> AstrolbEmblem()
                "bayan" -> BayanEmblem()
                "kitab" -> KitabEmblem()
                else -> WaraqEmblem()
            }
            EInkTag(text = if (installed) "OPEN ▸" else "INSTALL", inverted = installed)
        }
        Text(
            text = spec.name,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            letterSpacing = 1.sp,
            color = c.ink
        )
        Text(
            text = spec.subtitle,
            fontFamily = FontFamily.SansSerif,
            fontSize = 12.sp,
            color = c.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
