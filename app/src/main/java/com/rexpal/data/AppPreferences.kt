package com.rexpal.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.rexpal.core.RexHost
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    companion object {
        fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class CursorShape(val key: String, val label: String) {
    BLOCK("block", "Block"),
    BAR("bar", "Bar"),
    UNDERLINE("underline", "Underline");

    companion object {
        fun fromKey(key: String?): CursorShape = entries.firstOrNull { it.key == key } ?: BLOCK
    }
}

enum class AppIcon(val key: String, val label: String, val aliasName: String) {
    DEFAULT("default", "Rex", "com.rexpal.MainActivityDefault"),
    MONOCHROME_LIGHT("monochrome", "Light", "com.rexpal.MainActivityMonochrome"),
    MONOCHROME_DARK("monochrome_dark", "Dark", "com.rexpal.MainActivityMonochromeDark");

    companion object {
        fun fromKey(key: String?): AppIcon = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}

fun applyAppIcon(context: Context, icon: AppIcon) {
    val pm = context.packageManager
    val pkg = context.packageName
    // Enable the new alias first so the launcher always sees an active entry and preserves placement.
    pm.setComponentEnabledSetting(
        ComponentName(pkg, icon.aliasName),
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
        PackageManager.DONT_KILL_APP,
    )
    for (other in AppIcon.entries) {
        if (other != icon) {
            pm.setComponentEnabledSetting(
                ComponentName(pkg, other.aliasName),
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
        }
    }
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val appIcon: AppIcon = AppIcon.DEFAULT,
    val paletteId: String = "match_app",
    val fontSizeSp: Float = 13f,
    val cursorShape: CursorShape = CursorShape.BLOCK,
    val hapticsEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val alwaysShowQuickKeys: Boolean = false,
)

data class SavedTerminalState(
    val hostId: String,
    val sessionId: String,
    val windowId: String,
    val blockId: String,
    val zoomedBlockId: String? = null,
)

internal fun encodeSavedTerminalState(state: SavedTerminalState): String =
    JSONObject()
        .put("hostId", state.hostId)
        .put("sessionId", state.sessionId)
        .put("windowId", state.windowId)
        .put("blockId", state.blockId)
        .apply { if (state.zoomedBlockId != null) put("zoomedBlockId", state.zoomedBlockId) }
        .toString()

internal fun decodeSavedTerminalState(raw: String?): SavedTerminalState? {
    if (raw.isNullOrBlank()) return null
    return runCatching {
        val o = JSONObject(raw)
        val hostId = o.optString("hostId")
        val sessionId = o.optString("sessionId")
        val windowId = o.optString("windowId")
        val blockId = o.optString("blockId")
        if (hostId.isBlank() || sessionId.isBlank() || windowId.isBlank() || blockId.isBlank()) {
            null
        } else {
            SavedTerminalState(
                hostId = hostId,
                sessionId = sessionId,
                windowId = windowId,
                blockId = blockId,
                zoomedBlockId = o.optString("zoomedBlockId").takeIf { it.isNotBlank() },
            )
        }
    }.getOrNull()
}

class AppPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("rexpal_prefs", Context.MODE_PRIVATE)

    private val _hosts = MutableStateFlow(loadHosts())
    val hosts: StateFlow<List<RexHost>> = _hosts.asStateFlow()

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val _collapsedHostIds = MutableStateFlow(loadCollapsedHostIds())
    val collapsedHostIds: StateFlow<Set<String>> = _collapsedHostIds.asStateFlow()

    private fun loadHosts(): List<RexHost> {
        val raw = prefs.getString(KEY_HOSTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    val addr = o.optString("address")
                    if (id.isNotBlank() && addr.isNotBlank()) {
                        add(RexHost(id = id, name = name.ifBlank { addr }, address = addr))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveHosts(list: List<RexHost>) {
        val arr = JSONArray()
        for (h in list) {
            arr.put(
                JSONObject()
                    .put("id", h.id)
                    .put("name", h.name)
                    .put("address", h.address),
            )
        }
        prefs.edit().putString(KEY_HOSTS, arr.toString()).apply()
        _hosts.value = list
    }

    fun upsertHost(host: RexHost) {
        val current = _hosts.value.toMutableList()
        val idx = current.indexOfFirst { it.id == host.id }
        if (idx >= 0) current[idx] = host else current.add(host)
        saveHosts(current)
    }

    fun removeHost(hostId: String) {
        saveHosts(_hosts.value.filterNot { it.id == hostId })
        setHostCollapsed(hostId, collapsed = false)
    }

    private fun loadCollapsedHostIds(): Set<String> =
        prefs.getStringSet(KEY_COLLAPSED_HOSTS, null)?.toSet().orEmpty()

    fun setHostCollapsed(hostId: String, collapsed: Boolean) {
        val current = _collapsedHostIds.value
        val next = if (collapsed) current + hostId else current - hostId
        if (next == current) return
        // Always pass a fresh copy because SharedPreferences retains the Set reference.
        prefs.edit().putStringSet(KEY_COLLAPSED_HOSTS, next.toSet()).apply()
        _collapsedHostIds.value = next
    }

    fun loadTerminalState(): SavedTerminalState? =
        decodeSavedTerminalState(prefs.getString(KEY_SAVED_TERMINAL, null))

    fun saveTerminalState(state: SavedTerminalState?) {
        val editor = prefs.edit()
        if (state == null) {
            editor.remove(KEY_SAVED_TERMINAL)
        } else {
            editor.putString(KEY_SAVED_TERMINAL, encodeSavedTerminalState(state))
        }
        editor.apply()
    }

    private fun loadSettings(): AppSettings = AppSettings(
        themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null)),
        dynamicColor = prefs.getBoolean(KEY_DYNAMIC_COLOR, false),
        appIcon = AppIcon.fromKey(prefs.getString(KEY_APP_ICON, null)),
        paletteId = prefs.getString(KEY_PALETTE_ID, "match_app") ?: "match_app",
        fontSizeSp = prefs.getFloat(KEY_FONT_SIZE, 13f).coerceIn(9f, 24f),
        cursorShape = CursorShape.fromKey(prefs.getString(KEY_CURSOR_SHAPE, null)),
        hapticsEnabled = prefs.getBoolean(KEY_HAPTICS, true),
        keepScreenOn = prefs.getBoolean(KEY_KEEP_AWAKE, false),
        alwaysShowQuickKeys = prefs.getBoolean(KEY_ALWAYS_SHOW_QUICK_KEYS, false),
    )

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_settings.value)
        prefs.edit()
            .putString(KEY_THEME_MODE, updated.themeMode.key)
            .putBoolean(KEY_DYNAMIC_COLOR, updated.dynamicColor)
            .putString(KEY_APP_ICON, updated.appIcon.key)
            .putString(KEY_PALETTE_ID, updated.paletteId)
            .putFloat(KEY_FONT_SIZE, updated.fontSizeSp.coerceIn(9f, 24f))
            .putString(KEY_CURSOR_SHAPE, updated.cursorShape.key)
            .putBoolean(KEY_HAPTICS, updated.hapticsEnabled)
            .putBoolean(KEY_KEEP_AWAKE, updated.keepScreenOn)
            .putBoolean(KEY_ALWAYS_SHOW_QUICK_KEYS, updated.alwaysShowQuickKeys)
            .apply()
        _settings.value = updated
    }

    companion object {
        private const val KEY_HOSTS = "hosts_v1"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_DYNAMIC_COLOR = "dynamic_color"
        private const val KEY_APP_ICON = "app_icon"
        private const val KEY_PALETTE_ID = "palette_id"
        private const val KEY_FONT_SIZE = "font_size_sp"
        private const val KEY_CURSOR_SHAPE = "cursor_shape"
        private const val KEY_HAPTICS = "haptics_enabled"
        private const val KEY_KEEP_AWAKE = "keep_screen_on"
        private const val KEY_ALWAYS_SHOW_QUICK_KEYS = "always_show_quick_keys"
        private const val KEY_SAVED_TERMINAL = "saved_terminal_v1"
        private const val KEY_COLLAPSED_HOSTS = "collapsed_hosts_v1"
    }
}
