package com.rexpal.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.VpnLock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexpal.BuildConfig
import com.rexpal.R
import com.rexpal.data.AppSettings
import com.rexpal.data.CursorShape
import com.rexpal.data.TailscaleDetector
import com.rexpal.data.TailscaleStatus
import com.rexpal.data.ThemeMode
import com.rexpal.haptics.LocalRexHaptics
import com.rexpal.terminal.TerminalPalettes
import com.rexpal.ui.theme.LocalAppIsDark
import com.rexpal.ui.theme.LocalMonoFontFamily
import com.rexpal.ui.theme.LocalRexStatusColors
import com.rexpal.ui.theme.frostedBorderColor
import com.rexpal.ui.theme.frostedSheetContainerColor
import com.rexpal.ui.theme.frostedSheetScrimColor
import com.rexpal.ui.theme.modalBackdropBlur
import com.rexpal.ui.theme.rememberFrostedBarStyle
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlin.math.roundToInt

private const val REXPAL_REPO_URL = "https://github.com/Lorenzoantonelli/rexpal"

private data class DisclosureEntry(
    val name: String,
    val role: String,
    val detail: String,
    val url: String,
    val licenseAsset: String? = null,
)

private val OpenSourceDisclosures = listOf(
    DisclosureEntry(
        name = "Superlogical Rex",
        role = "Terminal multiplexer & wire protocol",
        detail = "RexPal is an independent, unofficial client for Rex.",
        url = "https://www.superlogical.com/rex",
    ),
    DisclosureEntry(
        name = "Rexling",
        role = "Open-source Rex client reference · Apache License 2.0",
        detail = "By Shulhi Sapli and contributors. Referenced to understand the Rex control/data wire protocol; RexPal is an original codebase and design.",
        url = "https://github.com/shulhi/rexling",
    ),
    DisclosureEntry(
        name = "RexPocket",
        role = "Open-source Rex client reference",
        detail = "By Lei Zhiyuan and contributors. Referenced to understand the Rex control/data wire protocol; RexPal is an original codebase and design.",
        url = "https://github.com/leizhiyuan/rexpocket",
    ),
    DisclosureEntry(
        name = "Ghostty (libghostty-vt)",
        role = "Terminal emulator & GHOSTSNP decoder · MIT License",
        detail = "By Mitchell Hashimoto and contributors. Compiled natively from upstream vt-1.0.2.",
        url = "https://ghostty.org",
        licenseAsset = "licenses/Ghostty-MIT.txt",
    ),
    DisclosureEntry(
        name = "JetBrains Mono Nerd Font",
        role = "Bundled terminal typeface · SIL OFL 1.1 & MIT",
        detail = "JetBrains Mono patched with Nerd Fonts v3.4.0 glyphs for offline prompt and symbol rendering.",
        url = "https://www.nerdfonts.com",
        licenseAsset = "licenses/JetBrainsMono-OFL.txt",
    ),
    DisclosureEntry(
        name = "Noto Sans Symbols 2",
        role = "Bundled Unicode symbol fallback · SIL OFL 1.1",
        detail = "Provides technical and geometric Unicode symbols (such as media triangles and TUI indicators) missing from monospace fonts.",
        url = "https://fonts.google.com/noto/specimen/Noto+Sans+Symbols+2",
        licenseAsset = "licenses/NotoSansSymbols2-OFL.txt",
    ),
    DisclosureEntry(
        name = "Haze",
        role = "Compose backdrop blur · Apache License 2.0",
        detail = "By Chris Banes. Powers subtle hardware-accelerated frosted chrome on Android 12+ with graceful translucent fallback.",
        url = "https://github.com/chrisbanes/haze",
    ),
    DisclosureEntry(
        name = "OkHttp, Jetpack Compose & Material 3",
        role = "Networking & Android UI · Apache License 2.0",
        detail = "Square OkHttp and AndroidX Jetpack Compose libraries.",
        url = "https://square.github.io/okhttp/",
    ),
)

private data class GestureGuideRow(
    val gesture: String,
    val action: String,
)

private val TerminalGestures = listOf(
    GestureGuideRow("Swipe right anywhere", "Return to Hub with a card transition"),
    GestureGuideRow("Scroll up terminal output", "Automatically dismisses the keyboard while reading"),
    GestureGuideRow("2-finger swipe right / down", "Split the active pane side-by-side or below"),
    GestureGuideRow("Double-tap a split pane", "Zoom pane full screen or restore all splits"),
    GestureGuideRow("Tap corner × twice on a split", "Quickly close a split pane without opening a menu"),
    GestureGuideRow("Pinch in / out", "Resize terminal font live (9–24 sp)"),
    GestureGuideRow("Pull down top header pill", "Open tabs, split, and session actions"),
    GestureGuideRow("Tap / double-tap / hold CTRL", "One-shot · lock · open Ctrl chord strip"),
    GestureGuideRow("Long-press terminal text", "Open link sheet or start text selection"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    appIsDark: Boolean,
    tailscaleStatus: TailscaleStatus,
    swipeBackState: SwipeBackState? = null,
    onBack: () -> Unit,
    onOpenAbout: () -> Unit,
    onThemeMode: (ThemeMode) -> Unit,
    onDynamicColor: (Boolean) -> Unit,
    onPalette: (String) -> Unit,
    onFontSize: (Float) -> Unit,
    onCursorShape: (CursorShape) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onAlwaysShowQuickKeys: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalRexHaptics.current
    val statusColors = LocalRexStatusColors.current
    val mono = LocalMonoFontFamily.current
    val isDark = LocalAppIsDark.current

    var backProgress by remember { mutableFloatStateOf(0f) }
    var backFromLeft by remember { mutableStateOf(true) }

    val hazeState = rememberHazeState()
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    val barStyle = rememberFrostedBarStyle(baseColor = MaterialTheme.colorScheme.background, isDark = isDark)
    val dividerColor by animateColorAsState(
        targetValue = if (isScrolled) frostedBorderColor(isDark) else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "settings_bar_divider",
    )

    PredictiveBackHandler(enabled = true) { flow: Flow<BackEventCompat> ->
        try {
            flow.collect { ev ->
                backProgress = ev.progress
                backFromLeft = ev.swipeEdge == BackEventCompat.EDGE_LEFT
                swipeBackState?.predictiveBackProgress = ev.progress
            }
            haptics.confirm()
            backProgress = 0f
            swipeBackState?.predictiveBackProgress = 0f
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
            swipeBackState?.predictiveBackProgress = 0f
        }
    }

    val activePalette = remember(settings.paletteId, appIsDark) {
        TerminalPalettes.resolve(settings.paletteId, appIsDark)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = backProgress.coerceIn(0f, 1f)
                val scale = 1f - (p * 0.06f)
                scaleX = scale
                scaleY = scale
                translationX = (if (backFromLeft) 1f else -1f) * p * 44.dp.toPx()
                shape = RoundedCornerShape((p * 24f).dp)
                clip = p > 0.005f
            },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeBlur(input = HazeInput.Sources(hazeState), style = barStyle),
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                if (swipeBackState != null) {
                                    swipeBackState.dismiss()
                                } else {
                                    onBack()
                                }
                            },
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                        }
                    },
                    title = { Text("Settings") },
                )
                HorizontalDivider(thickness = 0.75.dp, color = dividerColor)
            }
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // 1. Appearance
            item {
                SettingsGroup(title = "Appearance", horizontalPadding = 0.dp) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        Text(
                            text = "Theme",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            ThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = {
                                        haptics.tick()
                                        onThemeMode(mode)
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                                    label = { Text(mode.label) },
                                )
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Spacer(Modifier.height(14.dp))
                            SwitchRow(
                                title = "Material You dynamic color",
                                subtitle = "Derive interface tones from your wallpaper",
                                checked = settings.dynamicColor,
                                onCheckedChange = {
                                    haptics.tick()
                                    onDynamicColor(it)
                                },
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Terminal palette",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(TerminalPalettes.choices(appIsDark), key = { it.id }) { choice ->
                            val selected = settings.paletteId == choice.id
                            val p = choice.preview
                            val cardShape = RoundedCornerShape(16.dp)
                            Surface(
                                shape = cardShape,
                                color = Color(p.background),
                                modifier = Modifier
                                    .width(142.dp)
                                    .clip(cardShape)
                                    .border(
                                        width = if (selected) 2.dp else 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.outlineVariant
                                        },
                                        shape = cardShape,
                                    )
                                    .clickable {
                                        haptics.tick()
                                        onPalette(choice.id)
                                    },
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = choice.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color(p.foreground),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        if (selected) {
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Selected",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        for (ansiIdx in listOf(1, 2, 3, 4, 5, 6)) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(p.ansi16[ansiIdx])),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Terminal & Typography
            item {
                SettingsGroup(title = "Terminal") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "JetBrains Mono Nerd Font",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "${settings.fontSizeSp.roundToInt()} sp",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = mono),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Slider(
                        value = settings.fontSizeSp,
                        onValueChange = { next ->
                            if (next.roundToInt() != settings.fontSizeSp.roundToInt()) {
                                haptics.tick()
                            }
                            onFontSize(next)
                        },
                        valueRange = 9f..24f,
                        steps = 14,
                    )

                    val previewShape = RoundedCornerShape(14.dp)
                    Surface(
                        shape = previewShape,
                        color = Color(activePalette.background),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, previewShape),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "\uF07B ~/rexpal  \uE725 main  \uF120 rex",
                                fontFamily = mono,
                                fontSize = settings.fontSizeSp.sp,
                                color = Color(activePalette.ansi16[4]),
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "$ rex status --tailscale",
                                fontFamily = mono,
                                fontSize = settings.fontSizeSp.sp,
                                color = Color(activePalette.foreground),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "Cursor shape",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        CursorShape.entries.forEachIndexed { idx, shape ->
                            SegmentedButton(
                                selected = settings.cursorShape == shape,
                                onClick = {
                                    haptics.tick()
                                    onCursorShape(shape)
                                },
                                shape = SegmentedButtonDefaults.itemShape(idx, CursorShape.entries.size),
                                label = { Text(shape.label) },
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    SwitchRow(
                        title = "Haptic feedback",
                        subtitle = "Subtle tactile confirmation for keys, pane swipes, and gestures",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = {
                            onHaptics(it)
                            if (it) haptics.confirm()
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    SwitchRow(
                        title = "Keep screen awake",
                        subtitle = "Prevent sleep while a terminal is open",
                        checked = settings.keepScreenOn,
                        onCheckedChange = {
                            haptics.tick()
                            onKeepScreenOn(it)
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                    SwitchRow(
                        title = "Always show quick-key bar",
                        subtitle = "Keep ESC, ^C, CTRL, and arrows visible even with a hardware keyboard",
                        checked = settings.alwaysShowQuickKeys,
                        onCheckedChange = {
                            haptics.tick()
                            onAlwaysShowQuickKeys(it)
                        },
                    )
                }
            }

            // 3. Gestures & Shortcuts guide
            item {
                SettingsGroup(title = "Gestures & Shortcuts") {
                    TerminalGestures.forEachIndexed { idx, row ->
                        if (idx > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 10.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                                thickness = 0.5.dp,
                            )
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = row.gesture,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = row.action,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // 4. External Tailscale integration
            item {
                SettingsGroup(title = "Tailscale") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VpnLock,
                            contentDescription = null,
                            tint = if (tailscaleStatus.vpnActive) statusColors.live else statusColors.waiting,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    tailscaleStatus.vpnActive -> "External Tailscale VPN active"
                                    tailscaleStatus.appInstalled -> "Tailscale app installed (VPN off)"
                                    else -> "Tailscale app not installed"
                                },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "RexPal has no embedded VPN and routes tailnet hosts through your configured Tailscale Android app.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    TextButton(
                        onClick = {
                            haptics.tap()
                            TailscaleDetector.openTailscaleApp(context)
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (tailscaleStatus.appInstalled) "Open Tailscale app" else "Install Tailscale")
                    }
                }
            }

            // 5. About drill-down entry
            item {
                val cardShape = RoundedCornerShape(22.dp)
                Surface(
                    shape = cardShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(cardShape)
                        .border(0.75.dp, frostedBorderColor(isDark), cardShape)
                        .clickable {
                            haptics.tap()
                            onOpenAbout()
                        },
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "About RexPal",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME} · MIT License & acknowledgements",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Open About",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    swipeBackState: SwipeBackState? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalRexHaptics.current
    val mono = LocalMonoFontFamily.current
    val isDark = LocalAppIsDark.current

    var backProgress by remember { mutableFloatStateOf(0f) }
    var backFromLeft by remember { mutableStateOf(true) }
    var viewingLicense by remember { mutableStateOf<Pair<String, String>?>(null) }

    val hazeState = rememberHazeState()
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 8 }
    }
    val barStyle = rememberFrostedBarStyle(baseColor = MaterialTheme.colorScheme.background, isDark = isDark)
    val dividerColor by animateColorAsState(
        targetValue = if (isScrolled) frostedBorderColor(isDark) else Color.Transparent,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "about_bar_divider",
    )

    PredictiveBackHandler(enabled = true) { flow: Flow<BackEventCompat> ->
        try {
            flow.collect { ev ->
                backProgress = ev.progress
                backFromLeft = ev.swipeEdge == BackEventCompat.EDGE_LEFT
                swipeBackState?.predictiveBackProgress = ev.progress
            }
            haptics.confirm()
            backProgress = 0f
            swipeBackState?.predictiveBackProgress = 0f
            onBack()
        } catch (_: CancellationException) {
            backProgress = 0f
            swipeBackState?.predictiveBackProgress = 0f
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .modalBackdropBlur(active = viewingLicense != null)
            .graphicsLayer {
                val p = backProgress.coerceIn(0f, 1f)
                val scale = 1f - (p * 0.06f)
                scaleX = scale
                scaleY = scale
                translationX = (if (backFromLeft) 1f else -1f) * p * 44.dp.toPx()
                shape = RoundedCornerShape((p * 24f).dp)
                clip = p > 0.005f
            },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .hazeBlur(input = HazeInput.Sources(hazeState), style = barStyle),
            ) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                haptics.tap()
                                if (swipeBackState != null) {
                                    swipeBackState.dismiss()
                                } else {
                                    onBack()
                                }
                            },
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Settings")
                        }
                    },
                    title = { Text("About") },
                )
                HorizontalDivider(thickness = 0.75.dp, color = dividerColor)
            }
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = innerPadding.calculateTopPadding() + 12.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // App identity hero card
            item {
                val heroShape = RoundedCornerShape(26.dp)
                Surface(
                    shape = heroShape,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(0.75.dp, frostedBorderColor(isDark), heroShape),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .border(0.75.dp, frostedBorderColor(isDark), RoundedCornerShape(18.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    painter = painterResource(id = R.mipmap.ic_launcher_background),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = 1.45f
                                            scaleY = 1.45f
                                        },
                                )
                                Image(
                                    painter = painterResource(id = R.mipmap.ic_launcher_foreground),
                                    contentDescription = "RexPal app icon",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            scaleX = 1.45f
                                            scaleY = 1.45f
                                        },
                                )
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "RexPal",
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "Version ${BuildConfig.VERSION_NAME} · MIT License",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "An independent, open-source native Android client for Superlogical Rex, built with Jetpack Compose and libghostty-vt.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(16.dp))
                        FilledTonalButton(
                            onClick = {
                                haptics.tap()
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(REXPAL_REPO_URL)))
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Source on GitHub")
                        }
                    }
                }
            }

            // Acknowledgements & Prior Art
            item {
                SettingsGroup(title = "Acknowledgements & Prior Art") {
                    OpenSourceDisclosures.forEachIndexed { idx, item ->
                        if (idx > 0) {
                            Spacer(Modifier.height(10.dp))
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            Spacer(Modifier.height(10.dp))
                        }
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = item.role,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = item.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(
                                    onClick = {
                                        haptics.tap()
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.url)))
                                        }
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                ) {
                                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Project")
                                }
                                if (item.licenseAsset != null) {
                                    TextButton(
                                        onClick = {
                                            haptics.tap()
                                            val text = runCatching {
                                                context.assets.open(item.licenseAsset).bufferedReader().use { it.readText() }
                                            }.getOrDefault("License text unavailable.")
                                            viewingLicense = item.name to text
                                        },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Icon(Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("License")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    viewingLicense?.let { (title, body) ->
        ModalBottomSheet(
            onDismissRequest = { viewingLicense = null },
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            containerColor = frostedSheetContainerColor(isDark),
            contentColor = MaterialTheme.colorScheme.onSurface,
            scrimColor = frostedSheetScrimColor(isDark),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
            ) {
                Text(text = "$title License", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = mono),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    horizontalPadding: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable () -> Unit,
) {
    val isDark = LocalAppIsDark.current
    val shape = RoundedCornerShape(22.dp)
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
        )
        Surface(
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier
                .fillMaxWidth()
                .border(0.75.dp, frostedBorderColor(isDark), shape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPadding, vertical = 16.dp),
            ) {
                content()
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
