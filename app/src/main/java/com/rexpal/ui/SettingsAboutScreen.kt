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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rexpal.BuildConfig
import com.rexpal.R
import com.rexpal.data.AppIcon
import com.rexpal.data.AppSettings
import com.rexpal.data.CursorShape
import com.rexpal.data.TailscaleDetector
import com.rexpal.data.TailscaleStatus
import com.rexpal.data.ThemeMode
import com.rexpal.haptics.LocalRexHaptics
import com.rexpal.terminal.TerminalPalette
import com.rexpal.terminal.TerminalPalettes
import com.rexpal.ui.theme.LocalAppIsDark
import com.rexpal.ui.theme.LocalMonoFontFamily
import com.rexpal.ui.theme.RexSheetShape
import com.rexpal.ui.theme.frostedBorderColor
import com.rexpal.ui.theme.modalBackdropBlur
import com.rexpal.ui.theme.rememberFrostedBarStyle
import com.rexpal.ui.theme.sheetScrimColor
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow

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
        role = "Open-source Rex client reference, Apache License 2.0",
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
        role = "Terminal emulator & GHOSTSNP decoder, MIT License",
        detail = "By Mitchell Hashimoto and contributors. Compiled natively from upstream vt-1.0.2.",
        url = "https://ghostty.org",
        licenseAsset = "licenses/Ghostty-MIT.txt",
    ),
    DisclosureEntry(
        name = "JetBrains Mono Nerd Font",
        role = "Bundled terminal typeface, SIL OFL 1.1 & MIT",
        detail = "JetBrains Mono patched with Nerd Fonts v3.4.0 glyphs for offline prompt and symbol rendering.",
        url = "https://www.nerdfonts.com",
        licenseAsset = "licenses/JetBrainsMono-OFL.txt",
    ),
    DisclosureEntry(
        name = "Schibsted Grotesk",
        role = "Bundled interface typeface, SIL OFL 1.1",
        detail = "By Bakken & Bæck and Henrik Kongsvoll for Schibsted.",
        url = "https://github.com/schibsted/schibsted-grotesk",
        licenseAsset = "licenses/SchibstedGrotesk-OFL.txt",
    ),
    DisclosureEntry(
        name = "Noto Sans Symbols 2",
        role = "Bundled Unicode symbol fallback, SIL OFL 1.1",
        detail = "Provides technical and geometric Unicode symbols (such as media triangles and TUI indicators) missing from monospace fonts.",
        url = "https://fonts.google.com/noto/specimen/Noto+Sans+Symbols+2",
        licenseAsset = "licenses/NotoSansSymbols2-OFL.txt",
    ),
    DisclosureEntry(
        name = "Haze",
        role = "Compose backdrop blur, Apache License 2.0",
        detail = "By Chris Banes. Powers subtle hardware-accelerated frosted chrome on Android 12+ with graceful translucent fallback.",
        url = "https://github.com/chrisbanes/haze",
    ),
    DisclosureEntry(
        name = "OkHttp, Jetpack Compose & Material 3",
        role = "Networking & Android UI, Apache License 2.0",
        detail = "Square OkHttp and AndroidX Jetpack Compose libraries.",
        url = "https://square.github.io/okhttp/",
    ),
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
    onAppIcon: (AppIcon) -> Unit,
    onPalette: (String) -> Unit,
    onFontSize: (Float) -> Unit,
    onCursorShape: (CursorShape) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onAlwaysShowQuickKeys: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalRexHaptics.current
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
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            item {
                SettingsGroup(title = "Appearance") {
                    ChoiceRow(
                        options = ThemeMode.entries,
                        selected = settings.themeMode,
                        label = { it.label },
                        onSelect = onThemeMode,
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        SwitchRow(
                            title = "Material You colors",
                            subtitle = "Tint the app from your wallpaper",
                            checked = settings.dynamicColor,
                            onCheckedChange = {
                                haptics.tick()
                                onDynamicColor(it)
                            },
                        )
                    }
                    Text(
                        text = "App icon",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp, bottom = 8.dp),
                    )
                    AppIconPicker(
                        selected = settings.appIcon,
                        onSelect = {
                            haptics.tick()
                            onAppIcon(it)
                        },
                    )
                }
            }

            item {
                SettingsGroup(title = "Terminal") {
                    TerminalSample(
                        palette = activePalette,
                        fontSizeSp = settings.fontSizeSp,
                        cursor = settings.cursorShape,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .fillMaxWidth()
                            .background(Color(activePalette.background), MaterialTheme.shapes.medium)
                            .padding(14.dp),
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(top = 8.dp).selectableGroup(),
                    ) {
                        items(TerminalPalettes.choices(appIsDark), key = { it.id }) { choice ->
                            PaletteSwatch(
                                label = choice.label,
                                palette = choice.preview,
                                selected = settings.paletteId == choice.id,
                                onClick = {
                                    haptics.tick()
                                    onPalette(choice.id)
                                },
                            )
                        }
                    }

                    Row(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp)) {
                        Text("Text size", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text(
                            text = "${settings.fontSizeSp.roundToInt()} sp",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        colors = SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )

                    Text(
                        text = "Cursor",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                    )
                    ChoiceRow(
                        options = CursorShape.entries,
                        selected = settings.cursorShape,
                        label = { it.label },
                        onSelect = onCursorShape,
                    )
                }
            }

            item {
                SettingsGroup(title = "Behavior") {
                    SwitchRow(
                        title = "Haptic feedback",
                        subtitle = "Confirm keys and gestures by touch",
                        checked = settings.hapticsEnabled,
                        onCheckedChange = {
                            onHaptics(it)
                            if (it) haptics.confirm()
                        },
                    )
                    SwitchRow(
                        title = "Keep screen awake",
                        subtitle = "While a terminal is open",
                        checked = settings.keepScreenOn,
                        onCheckedChange = {
                            haptics.tick()
                            onKeepScreenOn(it)
                        },
                    )
                    SwitchRow(
                        title = "Always show key bar",
                        subtitle = "Even with a hardware keyboard attached",
                        checked = settings.alwaysShowQuickKeys,
                        onCheckedChange = {
                            haptics.tick()
                            onAlwaysShowQuickKeys(it)
                        },
                    )
                }
            }

            item {
                SettingsGroup(title = "Connection") {
                    LinkRow(
                        title = when {
                            tailscaleStatus.vpnActive -> "Tailscale is on"
                            tailscaleStatus.appInstalled -> "Tailscale is off"
                            else -> "Tailscale is not installed"
                        },
                        subtitle = "RexPal has no VPN of its own. Tailnet hosts go through the Tailscale app.",
                        icon = Icons.AutoMirrored.Rounded.OpenInNew,
                        iconDescription = if (tailscaleStatus.appInstalled) "Open Tailscale app" else "Install Tailscale",
                        onClick = {
                            haptics.tap()
                            TailscaleDetector.openTailscaleApp(context)
                        },
                    )
                    LinkRow(
                        title = "About RexPal",
                        subtitle = "Version ${BuildConfig.VERSION_NAME}, license and acknowledgements",
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        iconDescription = "Open About",
                        onClick = {
                            haptics.tap()
                            onOpenAbout()
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    appIcon: AppIcon = AppIcon.DEFAULT,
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
    fun openUrl(url: String) {
        haptics.tap()
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
    }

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
                top = innerPadding.calculateTopPadding() + 4.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIconBadge(icon = appIcon, modifier = Modifier.size(56.dp))
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("RexPal", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                text = "Version ${BuildConfig.VERSION_NAME}, MIT License",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "An independent, open-source native Android client for Superlogical Rex, built with Jetpack Compose and libghostty-vt.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Spacer(Modifier.height(16.dp))
                    FilledTonalButton(onClick = { openUrl(REXPAL_REPO_URL) }, shape = MaterialTheme.shapes.medium) {
                        Text("Source on GitHub")
                    }
                }
            }

            item {
                SettingsGroup(title = "Built on") {
                    for (item in OpenSourceDisclosures) {
                        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)) {
                            Text(item.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = item.role,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(item.detail, style = MaterialTheme.typography.bodyMedium)
                            Row(modifier = Modifier.offset(x = (-12).dp)) {
                                TextButton(onClick = { openUrl(item.url) }) { Text("Project") }
                                if (item.licenseAsset != null) {
                                    TextButton(
                                        onClick = {
                                            haptics.tap()
                                            val text = runCatching {
                                                context.assets.open(item.licenseAsset).bufferedReader().use { it.readText() }
                                            }.getOrDefault("License text unavailable.")
                                            viewingLicense = item.name to text
                                        },
                                    ) { Text("License") }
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
            shape = RexSheetShape,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
            scrimColor = sheetScrimColor(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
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
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 10.dp))
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp), content = content)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T> ChoiceRow(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val haptics = LocalRexHaptics.current
    val shape = MaterialTheme.shapes.medium
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).selectableGroup(),
    ) {
        for (option in options) {
            ToggleButton(
                checked = option == selected,
                onCheckedChange = {
                    haptics.tick()
                    onSelect(option)
                },
                shapes = ToggleButtonShapes(shape, shape, shape),
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { role = Role.RadioButton },
            ) {
                Text(label(option), maxLines = 1)
            }
        }
    }
}

@Composable
private fun TerminalSample(
    palette: TerminalPalette,
    fontSizeSp: Float,
    cursor: CursorShape,
    modifier: Modifier = Modifier,
) {
    val style = TextStyle(color = Color(palette.foreground), fontFamily = LocalMonoFontFamily.current, fontSize = fontSizeSp.sp, lineHeight = (fontSizeSp * 1.35f).sp)
    Column(modifier = modifier) {
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(Color(palette.ansi16[4]), fontWeight = FontWeight.Bold)) { append("\uF07B ~/rexpal ") }
                withStyle(SpanStyle(Color(palette.ansi16[2]))) { append(" \uE725 main") }
            },
            style = style,
            maxLines = 1,
        )
        Row {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(Color(palette.ansi16[6]))) { append("\u276F ") }
                    append("rex status ")
                },
                style = style,
                maxLines = 1,
            )
            Text(
                text = " ",
                style = style,
                modifier = Modifier.drawBehind {
                    val thin = 2.dp.toPx()
                    when (cursor) {
                        CursorShape.BLOCK -> drawRect(Color(palette.cursor))
                        CursorShape.BAR -> drawRect(Color(palette.cursor), size = Size(thin, size.height))
                        CursorShape.UNDERLINE ->
                            drawRect(Color(palette.cursor), Offset(0f, size.height - thin), Size(size.width, thin))
                    }
                },
            )
        }
    }
}

@Composable
private fun PaletteSwatch(label: String, palette: TerminalPalette, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .width(116.dp)
            .clip(MaterialTheme.shapes.medium)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(palette.background), MaterialTheme.shapes.medium)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) colors.primary else colors.outlineVariant,
                    shape = MaterialTheme.shapes.medium,
                )
                .padding(12.dp),
        ) {
            for (line in listOf(listOf(4 to 26, 2 to 34), listOf(6 to 6, null to 44, 3 to 18), listOf(1 to 14, 5 to 30, null to 20))) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    for ((ansi, width) in line) {
                        val color = ansi?.let { palette.ansi16[it] } ?: palette.foreground
                        Box(Modifier.size(width.dp, 5.dp).background(Color(color), RoundedCornerShape(1.dp)))
                    }
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun AppIconPicker(selected: AppIcon, onSelect: (AppIcon) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val stageBrush = Brush.linearGradient(
        colors = listOf(colors.surfaceContainerHighest, colors.surfaceContainerHigh),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .selectableGroup(),
    ) {
        for (icon in AppIcon.entries) {
            val isSelected = icon == selected
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(icon) }),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(stageBrush)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) colors.primary else colors.outlineVariant,
                            shape = MaterialTheme.shapes.medium,
                        ),
                ) {
                    AppIconBadge(icon = icon, modifier = Modifier.size(56.dp))
                }
                Text(
                    text = icon.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isSelected) colors.onSurface else colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun AppIconBadge(icon: AppIcon, modifier: Modifier = Modifier) {
    Box(modifier = modifier.clip(MaterialTheme.shapes.large)) {
        when (icon) {
            AppIcon.DEFAULT -> {
                for (layer in listOf(R.mipmap.ic_launcher_background, R.mipmap.ic_launcher_foreground)) {
                    Image(
                        painter = painterResource(id = layer),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().scale(1.45f),
                    )
                }
            }
            AppIcon.MONOCHROME_LIGHT -> {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFFD9D9D7)))
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_monochrome),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.tint(Color(0xFF30343A)),
                    modifier = Modifier.fillMaxSize().scale(1.45f),
                )
            }
            AppIcon.MONOCHROME_DARK -> {
                Box(modifier = Modifier.fillMaxSize().background(Color(0xFF30343A)))
                Image(
                    painter = painterResource(id = R.mipmap.ic_launcher_monochrome),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    colorFilter = ColorFilter.tint(Color(0xFFD9D9D7)),
                    modifier = Modifier.fillMaxSize().scale(1.45f),
                )
            }
        }
    }
}

@Composable
private fun LinkRow(title: String, subtitle: String, icon: ImageVector, iconDescription: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(16.dp))
        Icon(
            imageVector = icon,
            contentDescription = iconDescription,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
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
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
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
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
