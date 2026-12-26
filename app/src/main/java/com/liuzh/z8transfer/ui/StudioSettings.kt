package com.liuzh.z8transfer.ui

import android.app.Activity
import android.app.UiModeManager
import android.os.Build
import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import java.util.Locale

internal enum class StudioAppearance(val label: String) {
    SYSTEM("跟随系统"), LIGHT("浅色"), DARK("深色");

    fun isDark(systemDark: Boolean): Boolean = this == DARK || this == SYSTEM && systemDark
}

internal enum class StudioStyle(val label: String, val description: String, val number: String) {
    AMBER("琥珀", "暖纸色 · 黄铜刻度", "01"),
    BLUE("海蓝", "蓝灰底 · 冷钢面板", "02"),
    FOREST("松绿", "雾绿底 · 深绿层次", "03"),
}

internal enum class StudioTip { CONNECTION, SELECTION, FILTER, DOWNLOAD, REMOTE, FTP }

internal data class StudioPreferences(
    val appearance: StudioAppearance = StudioAppearance.SYSTEM,
    val style: StudioStyle = StudioStyle.AMBER,
    val hiddenTips: Set<StudioTip> = emptySet(),
    val connection: com.liuzh.z8transfer.core.ConnectionPolicy = com.liuzh.z8transfer.core.ConnectionPolicy()
)

internal class StudioSettingsStore(context: Context) {
    private val data = context.applicationContext.getSharedPreferences("studio_preferences_v1", Context.MODE_PRIVATE)
    private val connections = com.liuzh.z8transfer.core.ConnectionPolicyStore(context)
    internal fun setConnection(value: com.liuzh.z8transfer.core.ConnectionPolicy) { connections.write(value); preferences=read() }
    internal var preferences by mutableStateOf(read())
        private set

    internal fun setAppearance(value: StudioAppearance) = update { putString("appearance", value.name) }
    internal fun setStyle(value: StudioStyle) = update { putString("style", value.name) }
    internal fun hideTip(tip: StudioTip) = update { putStringSet("hidden_tips", savedTipKeys() + tip.name) }
    internal fun resetTips() = update { remove("hidden_tips") }

    internal fun observe(): () -> Unit {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> preferences = read() }
        data.registerOnSharedPreferenceChangeListener(listener)
        preferences = read()
        return { data.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    private fun update(block: SharedPreferences.Editor.() -> Unit) {
        data.edit().apply(block).apply()
        preferences = read()
    }

    private fun savedTipKeys(): Set<String> = runCatching { data.getStringSet("hidden_tips", null).orEmpty() }.getOrDefault(emptySet())
    private fun savedString(key: String) = runCatching { data.getString(key, null) }.getOrNull()
    private fun read(): StudioPreferences {
        val keys = savedTipKeys()
        val appearance = savedString("appearance")
        val style = savedString("style")
        return StudioPreferences(
            StudioAppearance.entries.firstOrNull { it.name == appearance } ?: StudioAppearance.SYSTEM,
            StudioStyle.entries.firstOrNull { it.name == style } ?: StudioStyle.AMBER,
            StudioTip.entries.filterTo(linkedSetOf()) { it.name in keys }, connections.read()
        )
    }
}

internal class StudioSettingsAccess(private val store: StudioSettingsStore) {
    val preferences: StudioPreferences get() = store.preferences
    fun hideTip(tip: StudioTip) = store.hideTip(tip)
}

internal val LocalStudioSettings = staticCompositionLocalOf<StudioSettingsAccess?> { null }
internal val LocalStudioOpenSettings = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun StudioSettingsTheme(
    store: StudioSettingsStore = rememberStudioStore(),
    lowLightChrome: Boolean = false,
    privacyActions: PrivacyActions? = null,
    onStartupToggle: (Boolean) -> Unit = {},
    content: @Composable () -> Unit
) {
    DisposableEffect(store) {
        val unsubscribe = store.observe()
        onDispose { unsubscribe() }
    }
    val prefs = store.preferences
    val access = remember(store) { StudioSettingsAccess(store) }
    var show by rememberSaveable { mutableStateOf(false) }
    val open = remember { { show = true } }
    val dark = prefs.appearance.isDark(isSystemInDarkTheme())
    val highContrast = rememberSystemContrast()
    val window = LocalContext.current.activity()?.window
    SideEffect {
        window?.let {
            val controller = WindowCompat.getInsetsController(it, it.decorView)
            controller.isAppearanceLightStatusBars = !dark && !lowLightChrome
            controller.isAppearanceLightNavigationBars = !dark && !lowLightChrome
        }
    }
    CompositionLocalProvider(LocalStudioSettings provides access, LocalStudioOpenSettings provides open) {
        Z8Theme(darkTheme = dark, style = prefs.style, highContrast = highContrast) {
            content()
            if (show) StudioSettingsDialog(store, privacyActions, onStartupToggle) { show = false }
        }
    }
}

@Composable
private fun rememberStudioStore(): StudioSettingsStore {
    val context = LocalContext.current.applicationContext
    return remember(context) { StudioSettingsStore(context) }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

@Composable
private fun rememberSystemContrast(): Boolean {
    if (Build.VERSION.SDK_INT < 34) return false
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(UiModeManager::class.java) } ?: return false
    var high by remember(manager) { mutableStateOf(manager.contrast > 0f) }
    DisposableEffect(manager, context) {
        val listener = UiModeManager.ContrastChangeListener { value -> high = value > 0f }
        manager.addContrastChangeListener(context.mainExecutor, listener)
        onDispose { manager.removeContrastChangeListener(listener) }
    }
    return high
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StudioSettingsDialog(store: StudioSettingsStore, privacyActions: PrivacyActions?, onStartupToggle: (Boolean) -> Unit, onClose: () -> Unit) {
    val preferences = store.preferences
    val palette = LocalStudioPalette.current
    val colors = palette.colors
    val type = MaterialTheme.typography
    var resetDone by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().background(colors.surface).safeDrawingPadding(),
            contentAlignment = Alignment.Center) {
            val panelHeight = maxHeight
            Surface(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth().height(panelHeight)
                    .testTag("studio-settings-dialog"),
                shape = androidx.compose.ui.graphics.RectangleShape, color = colors.surface, contentColor = colors.onSurface,
                border = BorderStroke(1.dp, colors.outlineVariant),
            ) {
                Column {
                    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)) {
                        Text("全局设置", style = type.headlineSmall, modifier = Modifier.semantics { heading() })
                        Text("连接、外观、功能提示与隐私", color = colors.onSurfaceVariant, style = type.bodySmall)
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                        .testTag("studio-settings-scroll").padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("显示模式", style = type.titleMedium, modifier = Modifier.semantics { heading() })
                        FlowRow(Modifier.selectableGroup(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioAppearance.entries.forEach { option ->
                                AppearanceOption(option, preferences.appearance == option) { store.setAppearance(option) }
                            }
                        }
                        HorizontalDivider(color = colors.outlineVariant)
                        ConnectionSettingsSection(preferences.connection) { next ->
                            val toggleChanged = next.launchAuto != preferences.connection.launchAuto
                            store.setConnection(next); if (toggleChanged) onStartupToggle(next.launchAuto)
                        }
                        HorizontalDivider(color = colors.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("主题风格", style = type.titleMedium, modifier = Modifier.semantics { heading() })
                            Text("按当前显示模式预览，点选后立即应用。", style = type.bodySmall, color = colors.onSurfaceVariant)
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val wide = maxWidth >= 520.dp && LocalDensity.current.fontScale <= 1.25f
                            if (wide) {
                                Row(Modifier.fillMaxWidth().selectableGroup(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StudioStyle.entries.forEach { option ->
                                        ThemeOption(option, preferences.style == option, palette, Modifier.weight(1f), wide = true) {
                                            store.setStyle(option)
                                        }
                                    }
                                }
                            } else {
                                Column(Modifier.fillMaxWidth().selectableGroup(),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    StudioStyle.entries.forEach { option ->
                                        ThemeOption(option, preferences.style == option, palette, Modifier.fillMaxWidth(), wide = false) {
                                            store.setStyle(option)
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = colors.outlineVariant)
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("功能提示", style = type.titleMedium, modifier = Modifier.semantics { heading() })
                            Text(
                                when {
                                    resetDone && preferences.hiddenTips.isEmpty() -> "已恢复全部功能提示"
                                    preferences.hiddenTips.isEmpty() -> "当前没有隐藏的提示。"
                                    else -> "已隐藏 ${preferences.hiddenTips.size} 条提示。"
                                },
                                style = type.bodySmall, color = colors.onSurfaceVariant,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            OutlinedButton(
                                onClick = { store.resetTips(); resetDone = true },
                                enabled = preferences.hiddenTips.isNotEmpty(),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("studio-tips-reset"),
                            ) { Text("恢复全部功能提示") }
                        }
                        if (privacyActions != null) {
                            HorizontalDivider(color = colors.outlineVariant)
                            PrivacySettingsSection(privacyActions)
                        }
                    }
                    HorizontalDivider(color = colors.outlineVariant)
                    Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Button(onClick = onClose, modifier = Modifier.fillMaxWidth()
                            .heightIn(min = 48.dp).testTag("studio-settings-done")) { Text("完成") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearanceOption(appearance: StudioAppearance, selected: Boolean, onSelected: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.medium
    Surface(
        shape = shape,
        color = if (selected) c.primaryContainer else c.surface,
        contentColor = if (selected) c.onPrimaryContainer else c.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outline),
    ) {
        Row(Modifier.heightIn(min = 48.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelected)
            .testTag("studio-appearance-" + appearance.name.lowercase(Locale.ROOT))
            .padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selected) Text("✓", modifier = Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.labelLarge)
            Text(appearance.label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ThemeOption(style: StudioStyle, selected: Boolean, current: StudioPalette, modifier: Modifier,
    wide: Boolean, onSelected: () -> Unit) {
    val c = current.colors
    val label = MaterialTheme.typography
    val preview = remember(style, current.dark, current.highContrast) { studioPalette(style, current.dark, current.highContrast) }
    val tag = "studio-style-" + style.name.lowercase(Locale.ROOT)
    Surface(
        modifier = modifier, shape = MaterialTheme.shapes.large,
        color = if (selected) c.primaryContainer else c.surfaceContainerLow,
        contentColor = if (selected) c.onPrimaryContainer else c.onSurface,
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.outline),
    ) {
        val entry = Modifier.fillMaxWidth().heightIn(min = 76.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelected)
            .testTag(tag)
            .padding(horizontal = 10.dp, vertical = 9.dp)
        val details: @Composable (Modifier) -> Unit = { detailModifier ->
            Column(detailModifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(style.label, style = label.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(style.description, style = label.bodySmall,
                    color = if (selected) c.onPrimaryContainer else c.onSurfaceVariant)
            }
        }
        if (wide) {
            Column(entry, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                StudioContactPrint(preview, Modifier.fillMaxWidth().height(58.dp).testTag("$tag-preview"))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    details(Modifier.weight(1f))
                    RadioButton(selected, onClick = null, modifier = Modifier.clearAndSetSemantics {})
                }
            }
        } else {
            val thumbnail = if (LocalDensity.current.fontScale > 1.35f) 62.dp else 91.dp
            Row(entry, horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioContactPrint(preview, Modifier.width(thumbnail).height(55.dp).testTag("$tag-preview"))
                details(Modifier.weight(1f))
                RadioButton(selected, onClick = null, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}
