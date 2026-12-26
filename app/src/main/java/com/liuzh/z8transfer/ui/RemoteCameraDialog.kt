package com.liuzh.z8transfer.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.*
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

// The AF-request mark is a camera signal (the on-screen legend names it), not a theme accent.
internal val FocusRequestMark = Color(0xFFFFCF45)

@Composable
internal fun RemoteCameraDialog(state: RemoteUiState, capabilities: RemoteCapabilities,
    onAction: (RemoteAction) -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        RemoteCameraContent(state, capabilities, onAction, onClose)
    }
}

@Composable
internal fun RemoteCameraContent(state: RemoteUiState, capabilities: RemoteCapabilities,
    onAction: (RemoteAction) -> Unit, onClose: () -> Unit,
    onBrowsePhotos: (() -> Unit)? = null, onStop: () -> Unit = onClose) {
    val current = LocalStudioPalette.current
    Z8Theme(darkTheme = true, style = current.style, highContrast = current.highContrast) {
        RemoteCameraSurface(state, capabilities, onAction, onClose, onBrowsePhotos, onStop)
    }
}

@Composable
private fun RemoteCameraSurface(state: RemoteUiState, capabilities: RemoteCapabilities,
    onAction: (RemoteAction) -> Unit, onClose: () -> Unit,
    onBrowsePhotos: (() -> Unit)?, onStop: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    var autofocus by rememberSaveable { mutableStateOf(capabilities.autofocus) }
    var tapAutofocus by rememberSaveable { mutableStateOf(capabilities.autofocus) }
    var showParameters by rememberSaveable { mutableStateOf(false) }
    var expandedParameters by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<ShootingSetting?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val editorPreferences = remember(context) { context.getSharedPreferences("parameter-overlay", android.content.Context.MODE_PRIVATE) }
    var editorStyleName by rememberSaveable { mutableStateOf(editorPreferences.getString("style", ParameterEditorStyle.RULER.name) ?: ParameterEditorStyle.RULER.name) }
    val editorStyle = ParameterEditorStyle.entries.firstOrNull { it.name == editorStyleName } ?: ParameterEditorStyle.RULER
    var overlayOpacity by rememberSaveable { mutableFloatStateOf(editorPreferences.getFloat("opacity", .7f).coerceIn(.15f, 1f)) }
    var histogram by rememberSaveable { mutableStateOf(false) }
    var zebra by rememberSaveable { mutableStateOf(false) }
    var peaking by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var rgb by rememberSaveable { mutableStateOf(false) }
    var zebraThreshold by rememberSaveable { mutableIntStateOf(235) }
    var edgeThreshold by rememberSaveable { mutableIntStateOf(38) }
    var monitorSettings by rememberSaveable { mutableStateOf(false) }
    var fullscreen by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = monitorSettings) { monitorSettings = false }
    BackHandler(enabled = fullscreen) { fullscreen = false }
    BackHandler(enabled = showParameters) { if (selected != null) selected = null else showParameters = false }
    val owner = LocalLifecycleOwner.current
    val close by rememberUpdatedState(onStop)
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) close() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); close() }
    }
    val view = LocalView.current
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state.status.live) {
        while (state.status.live) { now = SystemClock.elapsedRealtime(); delay(250) }
    }
    fun openParameters(setting: ShootingSetting? = null) {
        if (showParameters && selected == setting && setting != null) { selected = null; showParameters = false; return }
        monitorSettings = false
        selected = setting; showParameters = true
        if (!state.status.parametersLoaded || state.status.parameterGroup != ShootingGroup.COMMON)
            onAction(RemoteAction.ReadParameters)
    }
    val quick = state.status.quickParameters.ifEmpty {
        if (state.status.parameterGroup == ShootingGroup.COMMON) state.status.parameters else emptyList()
    }
    val canCapture = capabilities.capture && !state.busy && !state.status.captureBlocked &&
        state.status.parameterGroup != ShootingGroup.VIDEO
    val fresh = liveFrameIsFresh(state.status.live,state.frame != null,state.receivedAt,now)
    val fontScale = LocalDensity.current.fontScale
    val touchEnabled = fresh && !state.busy && !showParameters && !monitorSettings && capabilities.focusPoint && state.liveViewInfo != null
    BoxWithConstraints(Modifier.fillMaxSize().background(camera.background).imePadding().safeDrawingPadding().testTag("remote-camera")) {
        val landscape = maxWidth > maxHeight && maxWidth >= 600.dp
        val sideWidth = (212.dp * fontScale.coerceIn(1f, 1.3f)).coerceAtMost(maxWidth * .4f)
        val panelHeight by animateDpAsState((maxHeight * if (expandedParameters) .72f else .52f)
            .coerceAtMost(if (expandedParameters) 480.dp else 360.dp), label = "parameter-panel-height")
        val consoleActionsWidth = maxWidth * .58f
        Column(Modifier.fillMaxSize()) {
            RemoteConsoleHeader(fresh, state.status.live, state.frame != null, capabilities.liveView, state.fps, state.closing,
                consoleActionsWidth, onClose, onBrowsePhotos)
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().background(Color.Black).testTag("live-view-frame"), contentAlignment = Alignment.Center) {
                        val frame = state.frame?.let { MonitorFrame(it, state.frameNumber, state.receivedAt, state.liveViewInfo) }
                        LiveViewMonitor(frame, histogram, zebra, peaking, grid, Modifier.fillMaxSize(), rgb,
                            zebraThreshold, edgeThreshold, fresh = fresh, now = now) { display ->
                            LiveViewFocusLayer(display.width, display.height, display.info, state.status.focusRequest,
                                touchEnabled && display.info != null, fresh) { point ->
                                display.info?.let {
                                    onAction(RemoteAction.FocusAt(point, it.geometry, tapAutofocus && capabilities.autofocus))
                                }
                            }
                        }
                        if (state.frame == null) Text(when { !capabilities.liveView -> "当前连接不提供取景"; state.status.live -> "等待相机画面…"; else -> "取景尚未开启或已暂停" },
                            color = camera.muted, fontSize = 12.sp)
                        TextButton(onClick = { fullscreen = !fullscreen; showParameters = false; monitorSettings = false },
                            modifier = Modifier.align(Alignment.TopEnd).testTag("monitor-fullscreen")) {
                            Surface(shape = CircleShape, color = Color.Black.copy(alpha = .82f)) {
                                Text(if (fullscreen) "恢复控件" else "全屏监看", color = Color.White, fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                            }
                        }
                        if (state.frame != null && !fresh) Text(
                            if (state.status.live) "画面暂未更新" else "取景已暂停 · 保留最后一帧", color = Color.White, fontSize = 11.sp,
                            modifier = Modifier.align(Alignment.TopCenter).background(Color.Black.copy(alpha = .7f)).padding(8.dp))
                        if (state.closing) Text("正在结束相机控制…", color = Color.White,
                            modifier = Modifier.background(Color.Black.copy(alpha = .8f)).padding(16.dp))
                        if (monitorSettings && !fullscreen) MonitorOptions(
                            rgb, { rgb = it }, zebraThreshold, { zebraThreshold = it }, edgeThreshold, { edgeThreshold = it },
                            Modifier.align(Alignment.BottomCenter).widthIn(max = 460.dp).fillMaxWidth()
                                .heightIn(max = maxHeight * .50f)
                        ) { monitorSettings = false }
                        if (showParameters && !fullscreen) ShootingParametersPanel(state, onAction, selected, { selected = it },
                            Modifier.align(Alignment.BottomCenter)
                                .widthIn(max = if (editorStyle == ParameterEditorStyle.DIAL && selected != null) 600.dp else 440.dp).fillMaxWidth()
                                .height(if (selected != null && (editorStyle == ParameterEditorStyle.DIAL || maxHeight < 320.dp || fontScale > 1.3f)) maxHeight * .95f
                                    else panelHeight.coerceAtMost(maxHeight * if (expandedParameters || selected != null) .95f else .78f)),
                            expanded = expandedParameters, onToggleExpanded = { expandedParameters = !expandedParameters },
                            backgroundOpacity = overlayOpacity, editorStyle = editorStyle,
                            onEditorStyle = { editorStyleName = it.name; editorPreferences.edit().putString("style", it.name).apply() },
                            onOpacity = { overlayOpacity = it; editorPreferences.edit().putFloat("opacity", it).apply() }) {
                                selected = null; showParameters = false
                            }
                    }
                    if (!showParameters) Row(Modifier.fillMaxWidth().background(camera.panel).horizontalScroll(rememberScrollState())
                        .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (capabilities.focusPoint) TextButton(onClick = { tapAutofocus = !tapAutofocus },
                            enabled = capabilities.autofocus && !state.busy,
                            modifier = Modifier.testTag("touch-focus-mode"), contentPadding = PaddingValues(horizontal = 6.dp)) {
                            Text(if (tapAutofocus && capabilities.autofocus) "点按：选点＋AF" else "点按：仅选点",color = camera.accent,fontSize = 11.sp)
                        }
                        Text(when {
                            !capabilities.focusPoint -> "当前连接未提供选点；可用 AF-ON 时沿用机身区域"
                            !fresh -> "等待实时画面，选点暂停"
                            state.liveViewInfo == null -> "坐标格式暂未识别，仍可使用 AF-ON"
                            state.busy -> "相机处理中…"
                            else -> "黄框：请求位置 · 白框：机身区域，均不代表已合焦"
                        },color = camera.muted,fontSize = 10.sp,modifier = Modifier.padding(vertical = 8.dp).testTag("touch-focus-hint"))
                    }
                    if (!fullscreen && !showParameters) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            MonitorChip("直方图", histogram, "monitor-toggle-histogram") { histogram = !histogram }
                            MonitorChip("斑马纹", zebra, "monitor-toggle-zebra") { zebra = !zebra }
                            MonitorChip("峰值", peaking, "monitor-toggle-peaking") { peaking = !peaking }
                            MonitorChip("网格", grid, "monitor-toggle-grid") { grid = !grid }
                            TextButton(onClick = { monitorSettings = !monitorSettings }, contentPadding = PaddingValues(horizontal = 7.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("monitor-settings")) {
                                Text(if (monitorSettings) "收起监看设置" else "监看设置", color = camera.accent, fontSize = 12.sp)
                            }
                        }
                    }
                    if (!fullscreen) CameraExposureStrip(quick, !state.closing && capabilities.parameters &&
                        (!state.busy || state.status.parameterGroup == ShootingGroup.COMMON),
                        loading = capabilities.parameters && quick.isEmpty() && !state.status.parametersLoaded && state.status.error == null,
                        onSelect = ::openParameters)
                }
                if (landscape && !fullscreen) Column(Modifier.width(sideWidth).fillMaxHeight()
                    .background(camera.panel)) {
                    Column(Modifier.weight(1f).padding(12.dp)) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                            Text("照片遥控", color = Color.White, fontSize = 18.sp)
                            Text("点按画面下方参数调节\n滑动刻度选档，自动同步相机", color = camera.muted,
                                fontSize = 12.sp, modifier = Modifier.padding(vertical = 10.dp))
                        }
                        ParameterMenuButton(capabilities.parameters && !state.busy) { openParameters() }
                    }
                    RemoteShutterControls(state, capabilities, autofocus, { autofocus = it }, canCapture, onAction,
                        compact = true, menu = null)
                }
            }
            if (!landscape || fullscreen) {
                RemoteShutterControls(state, capabilities, autofocus, { autofocus = it }, canCapture, onAction,
                    compact = fullscreen || showParameters, menu = if (!showParameters && !fullscreen) {
                        { ParameterMenuButton(capabilities.parameters && !state.busy) { openParameters() } }
                    } else null)
            }
            if (!fullscreen || state.status.focusRequest != null || state.status.error != null) Text(state.status.error ?: state.status.message.takeUnless { !fresh && it in setOf("实时画面传输中", "实时取景已暂停") }.orEmpty().ifBlank { "照片保存在相机存储卡 · 监看基于预览画面" },
                color = if (state.status.error != null) camera.error else camera.muted, fontSize = 10.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
                    .semantics { if (state.status.error != null) liveRegion = LiveRegionMode.Polite })
        }
    }

}

// These controls adjust the phone preview, not camera parameters. Keep the
// live frame mounted so histogram, zebra and peaking reflect edits immediately.
@Composable
private fun MonitorOptions(rgb: Boolean, setRgb: (Boolean) -> Unit, zebra: Int, setZebra: (Int) -> Unit,
    edge: Int, setEdge: (Int) -> Unit, modifier: Modifier, onDone: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    Surface(modifier.testTag("monitor-options"), color = camera.panel, contentColor = camera.onPanel,
        shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, camera.border)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("监看设置", Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) { Text("完成", color = camera.accent) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text("只影响手机取景，不改变相机设置。", style = MaterialTheme.typography.bodySmall, color = camera.muted)
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("histogram-rgb")
                    .toggleable(value = rgb, role = Role.Switch, onValueChange = setRgb),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text("RGB 彩色直方图", modifier = Modifier.weight(1f))
                    Switch(rgb, onCheckedChange = null)
                }
                Text("斑马纹亮度阈值  $zebra / 255", style = MaterialTheme.typography.bodySmall)
                Slider(zebra.toFloat(), { setZebra(it.roundToInt()) }, valueRange = 180f..255f, steps = 74,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("zebra-threshold")
                        .semantics { contentDescription = "斑马纹亮度阈值" })
                Text("峰值对焦边缘阈值  $edge", style = MaterialTheme.typography.bodySmall)
                Slider(edge.toFloat(), { setEdge(it.roundToInt()) }, valueRange = 16f..80f, steps = 63,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("peaking-threshold")
                        .semantics { contentDescription = "峰值对焦边缘阈值" })
                Text("边缘阈值越低，标记越多。监看依据预览画面，不代表 RAW 曝光。",
                    style = MaterialTheme.typography.bodySmall, color = camera.muted)
            }
        }
    }
}

@Composable
private fun RemoteConsoleHeader(fresh: Boolean, live: Boolean, hasFrame: Boolean, supportsLive: Boolean, fps: Double, closing: Boolean,
    actionsWidth: androidx.compose.ui.unit.Dp, onClose: () -> Unit, onBrowsePhotos: (() -> Unit)?) {
    val camera = LocalStudioPalette.current.camera
    val status = when {
        closing -> "正在退出"
        !supportsLive -> "取景不可用"
        fresh -> "实时取景"
        live && hasFrame -> "画面停止更新"
        live -> "等待首帧"
        else -> "取景暂停"
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
            Text("Z 8", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
            val frameRate = if (fresh && fps.isFinite() && fps > 0) String.format(Locale.ROOT, " · %.1f fps", fps) else ""
            Text(status + frameRate, style = MaterialTheme.typography.labelSmall,
                color = if (fresh) camera.accent else camera.muted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("remote-live-state"))
        }
        Row(Modifier.widthIn(max = actionsWidth).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onClose, enabled = !closing, contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (onBrowsePhotos == null) "返回照片" else "返回首页",
                    color = if (closing) camera.muted else Color.White, fontSize = 12.sp)
            }
            if (onBrowsePhotos != null) TextButton(onClick = onBrowsePhotos, enabled = !closing,
                contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                Text("下载照片", color = if (closing) camera.muted else Color.White, fontSize = 12.sp)
            }
            if (!closing) StudioTips("remote", StudioTip.REMOTE, tint = Color.White, showSummary = false)
        }
    }
}

@Composable
private fun MonitorChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    val tone = if (selected) camera.accent else camera.muted
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).testTag(tag)
        .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
        .semantics { stateDescription = if (selected) "已开启" else "已关闭" },
        contentAlignment = Alignment.Center) {
        Surface(shape = RoundedCornerShape(7.dp), color = if (selected) camera.elevated else Color.Transparent,
            border = if (selected) BorderStroke(1.dp, camera.accent) else null) {
            Text(if (selected) "✓ $label" else label, color = tone, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp))
        }
    }
}

@Composable
private fun CameraExposureStrip(parameters: List<ShootingParameter>, enabled: Boolean, loading: Boolean,
    onSelect: (ShootingSetting?) -> Unit) {
    val camera = LocalStudioPalette.current.camera
    Row(Modifier.fillMaxWidth().background(camera.background).height(IntrinsicSize.Min)) {
        listOf(ShootingSetting.MODE, ShootingSetting.SHUTTER, ShootingSetting.APERTURE, ShootingSetting.ISO, ShootingSetting.EXPOSURE).forEach { setting ->
            val item = parameters.firstOrNull { it.setting == setting }
            Column(Modifier.weight(1f).heightIn(min = 58.dp).clickable(enabled = enabled && (item == null || item.editable)) { onSelect(setting) }
                .testTag("quick-${setting.name}").padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(if (setting == ShootingSetting.MODE) "模式" else setting.title, color = camera.muted, fontSize = 9.sp)
                Text(item?.currentLabel?.substringBefore(" · ") ?: if (loading) "读取中…" else "—", color = Color.White, maxLines = 1,
                    fontWeight = FontWeight.Medium, fontSize = if (setting == ShootingSetting.EXPOSURE) 12.sp else 15.sp)
            }
        }
    }
}

@Composable
private fun ParameterMenuButton(enabled: Boolean, onClick: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    OutlinedButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, camera.border),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp), modifier = Modifier.heightIn(min = 48.dp).testTag("remote-parameters")) {
        Text("i  拍摄参数", color = if (enabled) Color.White else camera.muted, fontSize = 12.sp)
    }
}

@Composable
private fun RemoteShutterControls(state: RemoteUiState, capabilities: RemoteCapabilities, autofocus: Boolean,
    onAutofocus: (Boolean) -> Unit, canCapture: Boolean, onAction: (RemoteAction) -> Unit, compact: Boolean,
    menu: (@Composable () -> Unit)?) {
    val camera = LocalStudioPalette.current.camera
    val scale by animateFloatAsState(if (state.busy) .90f else 1f, label = "shutter-feedback")
    Column(Modifier.fillMaxWidth().background(camera.background).padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                TextButton(onClick = { onAction(if (state.status.live) RemoteAction.Pause else RemoteAction.Start) },
                    enabled = capabilities.liveView && !state.busy, contentPadding = PaddingValues(4.dp)) {
                    Text(if (state.status.live) "暂停取景" else "开启取景", color = camera.muted, fontSize = 11.sp)
                }
                if (menu != null) menu()
            }
            Box(Modifier.padding(horizontal = 9.dp).size(if (compact) 58.dp else 68.dp)
                .clip(CircleShape)
                .clickable(enabled = canCapture, role = Role.Button) { onAction(RemoteAction.Capture(autofocus && capabilities.autofocus)) }
                .testTag("remote-shutter").semantics { contentDescription = "拍照" }, contentAlignment = Alignment.Center) {
                Box(Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale }
                    .border(2.dp, if (canCapture) Color.White else camera.muted, CircleShape)
                    .padding(5.dp).clip(CircleShape).background(if (canCapture) Color.White else camera.elevated),
                    contentAlignment = Alignment.Center) {
                    if (state.busy) CircularProgressIndicator(Modifier.size(24.dp), color = Color.White, strokeWidth = 2.dp)
                }
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onAction(RemoteAction.Focus) }, enabled = capabilities.autofocus && !state.busy,
                    contentPadding = PaddingValues(4.dp),
                    modifier = Modifier.semantics { contentDescription = "触发一次机身自动对焦，沿用机身 AF 设置" }) { Text("AF-ON", color = Color.White, fontSize = 12.sp) }
                if (capabilities.autofocus && !compact) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("先对焦", color = camera.muted, fontSize = 10.sp)
                    Checkbox(autofocus, onAutofocus, enabled = !state.busy,
                        colors = CheckboxDefaults.colors(checkedColor = camera.accent, checkmarkColor = camera.onAccent, uncheckedColor = camera.muted),
                        modifier = Modifier.size(32.dp).semantics { contentDescription = "拍照前自动对焦" })
                }
            }
        }
    }
}
