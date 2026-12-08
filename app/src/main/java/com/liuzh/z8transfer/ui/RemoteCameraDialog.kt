package com.liuzh.z8transfer.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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

internal val CameraBlack = Color(0xFF101114)
internal val CameraPanel = Color(0xFF1C1E22)
internal val CameraYellow = Color(0xFFFFCF45)
internal val CameraMuted = Color(0xFFA5ABB5)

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
    var autofocus by rememberSaveable { mutableStateOf(capabilities.autofocus) }
    var tapAutofocus by rememberSaveable { mutableStateOf(capabilities.autofocus) }
    var showParameters by rememberSaveable { mutableStateOf(false) }
    var expandedParameters by rememberSaveable { mutableStateOf(false) }
    var quickEditor by rememberSaveable { mutableStateOf(false) }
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
    BackHandler(enabled = fullscreen) { fullscreen = false }
    BackHandler(enabled = showParameters) {
        if (quickEditor || selected == null) showParameters = false else selected = null
    }
    val overlayVisibility = remember { MutableTransitionState(false) }
    overlayVisibility.targetState = showParameters && !fullscreen
    val overlayActive = !overlayVisibility.isIdle || overlayVisibility.currentState || overlayVisibility.targetState
    val chromeAlpha = animateFloatAsState(if (overlayActive) 0f else 1f, tween(160), label = "parameter-chrome-alpha")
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
    fun openParameters(setting: ShootingSetting? = null, fromQuick: Boolean = false) {
        if (fromQuick && showParameters && quickEditor && selected == setting) {
            showParameters = false
            return
        }
        selected = setting; quickEditor = fromQuick; showParameters = true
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
    val touchEnabled = fresh && !state.busy && !overlayActive && capabilities.focusPoint && state.liveViewInfo != null
    BoxWithConstraints(Modifier.fillMaxSize().background(CameraBlack).imePadding().safeDrawingPadding().testTag("remote-camera")) {
        val landscape = maxWidth > maxHeight && maxWidth >= 600.dp
        val sideWidth = (212.dp * fontScale.coerceIn(1f, 1.3f)).coerceAtMost(maxWidth * .4f)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Z 8", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White)
                Spacer(Modifier.width(10.dp))
                Text(if (fresh) "● LIVE" else "● 暂停",
                    color = if (state.status.live) CameraYellow else CameraMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
                Text(String.format(Locale.ROOT, "%.1f fps", if (fresh) state.fps else 0.0),
                    color = CameraMuted, fontSize = 10.sp)
                TextButton(onClick = onClose, enabled = !state.closing) {
                    Text(if (onBrowsePhotos == null) "返回照片" else "返回首页", color = Color.White, fontSize = 11.sp)
                }
                if (onBrowsePhotos != null) TextButton(onClick = onBrowsePhotos, enabled = !state.closing) {
                    Text("下载照片", color = Color.White, fontSize = 11.sp)
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds().testTag("parameter-overlay-bounds")) {
                        Column(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black).testTag("live-view-frame"), contentAlignment = Alignment.Center) {
                                LiveViewMonitor(state.frame, histogram, zebra, peaking, grid, Modifier.fillMaxSize(), rgb, zebraThreshold, edgeThreshold, frameNumber = state.frameNumber, receivedAt = state.receivedAt, frameFresh = fresh)
                                state.frame?.let { frame -> LiveViewFocusLayer(frame.width,frame.height,state.liveViewInfo,
                                    state.status.focusRequest,touchEnabled,fresh) { point ->
                                    state.liveViewInfo?.let { onAction(RemoteAction.FocusAt(point,it.geometry,tapAutofocus && capabilities.autofocus)) }
                                } }
                                if (state.frame == null) Text(if (capabilities.liveView) "等待相机实时画面…" else "当前连接不提供实时取景",
                                    color = CameraMuted, fontSize = 12.sp)
                                TextButton(onClick = { fullscreen = !fullscreen; showParameters = false },
                                    modifier = Modifier.align(Alignment.TopEnd).testTag("monitor-fullscreen")) {
                                    Text(if (fullscreen) "恢复控件" else "全屏监看", color = Color.White, fontSize = 11.sp)
                                }
                                if (state.frame != null && !fresh) Text(
                                    if (state.status.live) "画面暂未更新" else "取景已暂停 · 保留最后一帧", color = Color.White, fontSize = 11.sp,
                                    modifier = Modifier.align(Alignment.TopCenter).background(Color.Black.copy(alpha = .7f)).padding(8.dp))
                                if (state.closing) Text("正在结束相机控制…", color = Color.White,
                                    modifier = Modifier.background(Color.Black.copy(alpha = .8f)).padding(16.dp))
                            }
                            Row(Modifier.fillMaxWidth().graphicsLayer { alpha = chromeAlpha.value }
                                .then(if (overlayActive) Modifier.clearAndSetSemantics {} else Modifier).background(CameraPanel).horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (capabilities.focusPoint) TextButton(onClick = { tapAutofocus = !tapAutofocus },
                                    enabled = capabilities.autofocus && !state.busy && !overlayActive,
                                    modifier = Modifier.testTag("touch-focus-mode"), contentPadding = PaddingValues(horizontal = 6.dp)) {
                                    Text(if (tapAutofocus && capabilities.autofocus) "点按：选点＋AF" else "点按：仅选点",color = CameraYellow,fontSize = 11.sp)
                                }
                                Text(when {
                                    !capabilities.focusPoint -> "当前连接未提供选点；可用 AF-ON 时沿用机身区域"
                                    !fresh -> "等待实时画面，选点暂停"
                                    state.liveViewInfo == null -> "坐标格式暂未识别，仍可使用 AF-ON"
                                    state.busy -> "相机处理中…"
                                    else -> "黄框：请求位置 · 白框：机身区域，均不代表已合焦"
                                },color = CameraMuted,fontSize = 10.sp,modifier = Modifier.padding(vertical = 8.dp).testTag("touch-focus-hint"))
                            }
                            if (!fullscreen) {
                                Row(Modifier.fillMaxWidth().graphicsLayer { alpha = chromeAlpha.value }
                                    .then(if (overlayActive) Modifier.clearAndSetSemantics {} else Modifier).heightIn(min = 40.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    MonitorChip("直方图", histogram, "monitor-toggle-histogram") { if (!overlayActive) histogram = !histogram }
                                    MonitorChip("斑马纹", zebra, "monitor-toggle-zebra") { if (!overlayActive) zebra = !zebra }
                                    MonitorChip("峰值", peaking, "monitor-toggle-peaking") { if (!overlayActive) peaking = !peaking }
                                    MonitorChip("网格", grid, "monitor-toggle-grid") { if (!overlayActive) grid = !grid }
                                    TextButton(onClick = { monitorSettings = true }, enabled = !overlayActive, contentPadding = PaddingValues(horizontal = 7.dp),
                                        modifier = Modifier.testTag("monitor-settings")) { Text("设置", color = CameraMuted, fontSize = 11.sp) }
                                }
                            }
                        }
                        val editorWidth = maxWidth.coerceAtMost(if (editorStyle == ParameterEditorStyle.DIAL && selected?.usesRuler() == true) 480.dp else 440.dp)
                        val editorHeight = 50.dp + 118.dp * fontScale.coerceIn(1f, 1.8f) +
                            if (editorStyle == ParameterEditorStyle.DIAL) (editorWidth - 20.dp) / 1.85f else 92.dp
                        val desiredHeight = if (selected?.usesRuler() == true) editorHeight
                            else (maxHeight * if (expandedParameters) .88f else .62f).coerceAtMost(if (expandedParameters) 480.dp else 360.dp)
                        val panelHeight by animateDpAsState(desiredHeight.coerceAtMost(maxHeight * .98f),
                            spring(dampingRatio = 1f, stiffness = 500f), label = "parameter-dock-height")
                        androidx.compose.animation.AnimatedVisibility(visibleState = overlayVisibility,
                            modifier = Modifier.align(Alignment.BottomCenter).width(editorWidth),
                            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { it / 8 },
                            exit = fadeOut(tween(130)) + slideOutVertically(tween(180)) { it / 8 }) {
                            val editorState = if (selected == null) state else state.copy(status = state.status.copy(
                                parameters = (state.status.parameters + quick).distinctBy { it.setting }))
                            ShootingParametersPanel(editorState, onAction, selected, { selected = it },
                                Modifier.fillMaxWidth().height(panelHeight),
                                expanded = expandedParameters, onToggleExpanded = { expandedParameters = !expandedParameters },
                                backgroundOpacity = overlayOpacity, editorStyle = editorStyle, quickAccess = quickEditor,
                                onEditorStyle = { editorStyleName = it.name; editorPreferences.edit().putString("style", it.name).apply() },
                                onOpacity = { overlayOpacity = it; editorPreferences.edit().putFloat("opacity", it).apply() }) {
                                    showParameters = false
                                }
                        }
                    }
                    if (!fullscreen) CameraExposureStrip(quick, !state.busy && capabilities.parameters,
                        loading = capabilities.parameters && quick.isEmpty() && !state.status.parametersLoaded && state.status.error == null,
                        selected = selected.takeIf { showParameters }, onSelect = { openParameters(it, fromQuick = true) })
                }
                if (landscape && !fullscreen) Column(Modifier.width(sideWidth).fillMaxHeight()
                    .background(CameraPanel)) {
                    Column(Modifier.weight(1f).padding(12.dp)) {
                        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.Center) {
                            Text("照片遥控", color = Color.White, fontSize = 18.sp)
                            Text("长按下方参数调节\n滑动刻度选档，确认后同步相机", color = CameraMuted,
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
                    compact = fullscreen, menu = if (!fullscreen) {
                        { ParameterMenuButton(capabilities.parameters && !state.busy) { openParameters() } }
                    } else null)
            }
            if (!fullscreen || state.status.focusRequest != null || state.status.error != null) Text(state.status.error ?: state.status.message.ifBlank { "照片保存在相机存储卡 · 监看基于预览画面" },
                color = if (state.status.error != null) Color(0xFFFFA294) else CameraMuted, fontSize = 10.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
                    .semantics { contentDescription = "相机状态" })
        }
    }
    if (monitorSettings) AlertDialog(onDismissRequest = { monitorSettings = false }, containerColor = CameraPanel,
        titleContentColor = Color.White, textContentColor = Color.White, title = { Text("监看设置") }, text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("RGB 彩色直方图", modifier = Modifier.weight(1f))
                    Switch(rgb, { rgb = it }, modifier = Modifier.testTag("histogram-rgb"))
                }
                Text("斑马纹亮度阈值  $zebraThreshold / 255", fontSize = 13.sp)
                Slider(zebraThreshold.toFloat(), { zebraThreshold = it.roundToInt() }, valueRange = 180f..255f, steps = 74,
                    modifier = Modifier.testTag("zebra-threshold"))
                Text("峰值对焦边缘阈值  $edgeThreshold", fontSize = 13.sp)
                Slider(edgeThreshold.toFloat(), { edgeThreshold = it.roundToInt() }, valueRange = 16f..80f, steps = 63)
                Text("边缘阈值越低，标记越多。直方图与斑马纹基于 8 位预览亮度，不能代表 RAW 曝光；阈值不是 IRE。",
                    color = CameraMuted, fontSize = 11.sp)
            }
        }, confirmButton = { TextButton(onClick = { monitorSettings = false }) { Text("完成", color = CameraYellow) } })
}

@Composable
private fun MonitorChip(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val tone = if (selected) CameraYellow else CameraMuted
    Box(Modifier.clip(RoundedCornerShape(5.dp)).background(if (selected) CameraYellow.copy(alpha = .12f) else Color.Transparent)
        .clickable(onClick = onClick).testTag(tag).semantics { contentDescription = "$label${if (selected) "已开启" else "已关闭"}" }
        .padding(horizontal = 9.dp, vertical = 9.dp)) { Text(label, color = tone, fontSize = 11.sp) }
}

@Composable
private fun CameraExposureStrip(parameters: List<ShootingParameter>, enabled: Boolean, loading: Boolean,
    onSelect: (ShootingSetting?) -> Unit, selected: ShootingSetting? = null) {
    Row(Modifier.fillMaxWidth().background(CameraBlack).height(IntrinsicSize.Min).testTag("quick-parameters")) {
        listOf(ShootingSetting.MODE, ShootingSetting.SHUTTER, ShootingSetting.APERTURE, ShootingSetting.ISO, ShootingSetting.EXPOSURE).forEach { setting ->
            val item = parameters.firstOrNull { it.setting == setting }
            val tone by animateColorAsState(if (selected == setting) CameraYellow.copy(alpha = .12f) else Color.Transparent,
                tween(160), label = "quick-parameter-highlight")
            Column(Modifier.weight(1f).heightIn(min = 58.dp).background(tone)
                .combinedClickable(enabled = enabled && (item == null || item.editable), onClick = {},
                    onLongClickLabel = "调节${setting.title}", onLongClick = { onSelect(setting) })
                .semantics { this.selected = selected == setting }
                .testTag("quick-${setting.name}").padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center) {
                Text(if (setting == ShootingSetting.MODE) "模式" else setting.title, color = CameraMuted, fontSize = 9.sp)
                Text(item?.currentLabel?.substringBefore(" · ") ?: if (loading) "读取中…" else "—", color = Color.White, maxLines = 1,
                    fontWeight = FontWeight.Medium, fontSize = if (setting == ShootingSetting.EXPOSURE) 12.sp else 15.sp)
            }
        }
    }
}

@Composable
private fun ParameterMenuButton(enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, CameraMuted),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp), modifier = Modifier.testTag("remote-parameters")) {
        Text("i  拍摄参数", color = if (enabled) Color.White else CameraMuted, fontSize = 12.sp)
    }
}

@Composable
private fun RemoteShutterControls(state: RemoteUiState, capabilities: RemoteCapabilities, autofocus: Boolean,
    onAutofocus: (Boolean) -> Unit, canCapture: Boolean, onAction: (RemoteAction) -> Unit, compact: Boolean,
    menu: (@Composable () -> Unit)?) {
    val scale by animateFloatAsState(if (state.busy) .90f else 1f, label = "shutter-feedback")
    Column(Modifier.fillMaxWidth().background(CameraBlack).padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
                TextButton(onClick = { onAction(if (state.status.live) RemoteAction.Pause else RemoteAction.Start) },
                    enabled = capabilities.liveView && !state.busy, contentPadding = PaddingValues(4.dp)) {
                    Text(if (state.status.live) "暂停取景" else "开启取景", color = CameraMuted, fontSize = 11.sp)
                }
                if (menu != null) menu()
            }
            Box(Modifier.padding(horizontal = 9.dp).size(if (compact) 58.dp else 68.dp)
                .graphicsLayer { scaleX = scale; scaleY = scale }.border(2.dp, if (canCapture) Color.White else CameraMuted, CircleShape)
                .padding(5.dp).clip(CircleShape).background(if (canCapture) Color.White else Color(0xFF50555F))
                .clickable(enabled = canCapture) { onAction(RemoteAction.Capture(autofocus && capabilities.autofocus)) }
                .testTag("remote-shutter").semantics { contentDescription = "拍照" }, contentAlignment = Alignment.Center) {
                if (state.busy) CircularProgressIndicator(Modifier.size(24.dp), color = CameraBlack, strokeWidth = 2.dp)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                TextButton(onClick = { onAction(RemoteAction.Focus) }, enabled = capabilities.autofocus && !state.busy,
                    contentPadding = PaddingValues(4.dp),
                    modifier = Modifier.semantics { contentDescription = "触发一次机身自动对焦，沿用机身 AF 设置" }) { Text("AF-ON", color = Color.White, fontSize = 12.sp) }
                if (capabilities.autofocus && !compact) Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("先对焦", color = CameraMuted, fontSize = 10.sp)
                    Checkbox(autofocus, onAutofocus, enabled = !state.busy,
                        colors = CheckboxDefaults.colors(checkedColor = CameraYellow, checkmarkColor = CameraBlack, uncheckedColor = CameraMuted),
                        modifier = Modifier.size(32.dp).semantics { contentDescription = "拍照前自动对焦" })
                }
            }
        }
    }
}
