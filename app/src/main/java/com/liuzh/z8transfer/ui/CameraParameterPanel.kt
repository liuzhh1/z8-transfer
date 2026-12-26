package com.liuzh.z8transfer.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liuzh.z8transfer.RemoteUiState
import com.liuzh.z8transfer.core.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class ParameterEditorStyle { RULER, DIAL }

private fun ShootingParameter.hasScaleEditor(): Boolean =
    editable && property?.type != 0xffff && setting.usesRuler()

@Composable
internal fun ShootingParametersPanel(state: RemoteUiState, onAction: (RemoteAction) -> Unit,
    selected: ShootingSetting?, onSelect: (ShootingSetting?) -> Unit, modifier: Modifier = Modifier,
    expanded: Boolean = false, onToggleExpanded: () -> Unit = {},
    backgroundOpacity: Float = 1f, editorStyle: ParameterEditorStyle = ParameterEditorStyle.RULER,
    onEditorStyle: (ParameterEditorStyle) -> Unit = {}, onOpacity: (Float) -> Unit = {},
    onClose: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    var coverage by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val group = state.status.parameterGroup
    val editingScale = state.status.parameters.firstOrNull { it.setting == selected }?.hasScaleEditor() == true
    var appearance by remember(selected, editingScale) { mutableStateOf(false) }
    Surface(modifier.fillMaxWidth().testTag("shooting-parameters-panel"),
        color = if (editingScale) Color.Transparent else camera.panel, contentColor = camera.onPanel) {
        Column(Modifier.fillMaxSize().padding(horizontal = if (editingScale) 0.dp else 10.dp)) {
            if (!editingScale) Row(Modifier.fillMaxWidth().background(camera.panel).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(selected?.title ?: "相机参数", fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).clickable(enabled = selected != null, onClick = onToggleExpanded)
                        .semantics { heading() }.testTag("parameter-panel-title"))
                TextButton(onClick = { keyboard?.hide(); if (selected != null) onSelect(null) else onClose() },
                    modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(6.dp)) { Text(if (selected != null) "返回参数" else "返回取景", color = camera.accent, fontSize = 11.sp) }
            }
            if (selected == null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onToggleExpanded, modifier = Modifier.heightIn(min = 48.dp).testTag("parameter-expand"),
                    contentPadding = PaddingValues(6.dp)) { Text(if (expanded) "还原布局" else "展开设置", color = camera.accent, fontSize = 11.sp) }
                TextButton(onClick = { coverage = true }, enabled = state.status.parameterCoverage != null, modifier = Modifier.heightIn(min = 48.dp),
                    contentPadding = PaddingValues(6.dp)) { Text("能力", color = camera.muted, fontSize = 10.sp) }
                TextButton(onClick = {
                    keyboard?.hide()
                    onAction(if (group == ShootingGroup.COMMON) RemoteAction.ReadParameters else RemoteAction.ReadParameterGroup(group))
                }, enabled = !state.busy, modifier = Modifier.heightIn(min = 48.dp), contentPadding = PaddingValues(6.dp)) { Text("刷新", color = camera.muted, fontSize = 11.sp) }
            }
            if (selected == null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ShootingGroup.entries.forEach { next ->
                    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).background(if (next == group) camera.accent else camera.elevated, RoundedCornerShape(5.dp))
                        .selectable(selected = next == group, enabled = !state.busy, role = Role.Tab) { onSelect(null); onAction(RemoteAction.ReadParameterGroup(next)) }
                        .testTag("parameter-group-${next.name}").padding(horizontal = 10.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
                        Text(next.title, color = if (next == group) camera.onAccent else camera.onPanel, fontSize = 11.sp)
                    }
                }
            }
            if (!editingScale) {
                if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp).semantics { contentDescription = "正在与相机同步参数" }, color = camera.accent, trackColor = camera.panel)
                else Spacer(Modifier.height(2.dp))
            }
            AnimatedContent(targetState = selected, modifier = Modifier.weight(1f).fillMaxWidth(), label = "parameter-navigation",
                transitionSpec = { (fadeIn(tween(160)) + slideInHorizontally(tween(180)) { it/7 }) togetherWith
                    (fadeOut(tween(100)) + slideOutHorizontally(tween(150)) { -it/7 }) }) { selection ->
                val parameter = state.status.parameters.firstOrNull { it.setting == selection }
                when {
                    selection == null -> LazyColumn(Modifier.fillMaxSize().testTag("parameter-options"),
                        contentPadding = PaddingValues(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!state.status.parametersLoaded && !state.busy) item {
                            Text("读取未完成，请点刷新重试", color = camera.muted, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
                        }
                        items(state.status.parameters.chunked(if (group == ShootingGroup.COMMON) 2 else 1), key = { it.first().setting }) { pair ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                pair.forEach { p -> ParameterCell(p, state.busy, Modifier.weight(1f)) { onSelect(p.setting) } }
                                if (group == ShootingGroup.COMMON && pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        item("parameter-help") { ParameterHelp(group) }
                    }
                    parameter == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(if (state.busy) "正在读取相机档位…" else "参数暂不可用，请刷新", color = camera.muted)
                    }
                    parameter.hasScaleEditor() -> RulerParameterEditor(parameter, state, onAction, editorStyle, backgroundOpacity) {
                        keyboard?.hide()
                        appearance = true
                    }
                    else -> LazyColumn(Modifier.fillMaxSize().testTag("parameter-options")) {
                        if (parameter.property?.type == 0xffff) items(parameter.property.textChoices, key = { it }) { text ->
                            ParameterChoice(text, parameter.property.currentText == text, !state.busy, "parameter-text-$text") {
                                onSelect(null); onAction(RemoteAction.SetTextParameter(parameter.setting, text))
                            }
                        } else items(parameter.options, key = { it }) { value ->
                            ParameterChoice(parameter.label(value), parameter.property?.current == value, !state.busy, "parameter-value-$value") {
                                onSelect(null); onAction(RemoteAction.SetParameter(parameter.setting, value))
                            }
                        }
                    }
                }
            }

        }
    }
    if (editingScale && appearance) AlertDialog(onDismissRequest = { appearance = false }, containerColor = camera.panel,
        titleContentColor = camera.onPanel, textContentColor = camera.onPanel,
        title = { Text("调参控件设置") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("parameter-control-settings")) {
                Text("只改变手机端调参控件，不改变当前相机档位。", style = MaterialTheme.typography.bodySmall, color = camera.muted)
                Text("调节方式", fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ParameterEditorStyle.entries.forEachIndexed { index, style ->
                        SegmentedButton(selected = editorStyle == style, onClick = { onEditorStyle(style) },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("parameter-style-${style.name}")) {
                            Text(if (style == ParameterEditorStyle.RULER) "标尺" else "拨盘")
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text("控件透明度 ${((1f - backgroundOpacity) * 100).roundToInt()}%", fontSize = 13.sp)
                Slider(1f - backgroundOpacity, { onOpacity(1f - it) }, valueRange = 0f.. .85f,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("parameter-opacity").semantics { contentDescription = "控件透明度" })
            }
        }, confirmButton = { TextButton(onClick = { appearance = false }, modifier = Modifier.testTag("parameter-settings-done")) {
            Text("完成", color = camera.accent)
        } })
    if (coverage) AlertDialog(onDismissRequest = { coverage = false }, title = { Text("相机控制能力") },
        text = { Text(state.status.parameterCoverage.orEmpty().substringBefore("属性编号："),
            modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) },
        confirmButton = { TextButton(onClick = {
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(
                ClipData.newPlainText("Z8 参数能力", state.status.parameterCoverage.orEmpty()))
        }) { Text("复制完整报告") } }, dismissButton = { TextButton(onClick = { coverage = false }) { Text("返回") } })
}

@Composable
private fun ParameterHelp(group: ShootingGroup) {
    val camera = LocalStudioPalette.current.camera
    Text(when (group) {
        ShootingGroup.EXPOSURE -> "M 模式固定 ISO 时，补偿主要改变曝光指示。"
        ShootingGroup.FOCUS -> "AF-ON 触发一次机身自动对焦，沿用机身对焦设置。连接支持选点且取景画面有效时，可返回取景点按选点，或点按选点并触发 AF。"
        ShootingGroup.RELEASE -> "连拍 / 自拍可能一次产生多张照片。"
        ShootingGroup.COLOR -> "色温需配合机身白平衡模式使用。"
        ShootingGroup.VIDEO -> "视频设置需先在机身切到视频模式；本版不提供录像开始/停止。请切回照片模式后拍照。"
        else -> "灰色项会说明未读取、机身只读或 App 待适配的原因；修改后回读确认。"
    }, color = camera.muted, fontSize = 10.sp, lineHeight = 15.sp,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("parameter-help"))
}

@Composable
private fun ParameterCell(parameter: ShootingParameter, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    val enabled = parameter.editable && !busy
    Column(modifier.heightIn(min = 48.dp).background(camera.elevated, RoundedCornerShape(5.dp))
        .clickable(enabled = enabled, onClick = onClick).testTag("parameter-${parameter.setting.name}")
        .padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(parameter.setting.title, color = camera.muted, fontSize = 10.sp)
        Text(parameter.currentLabel + if (parameter.editable) "  ›" else "", color = if (parameter.editable) camera.onPanel else camera.muted,
            fontSize = 16.sp, fontWeight = FontWeight.Medium)
        parameter.explanation?.let { Text(it, color = camera.muted, fontSize = 10.sp, lineHeight = 14.sp) }
    }
}

@Composable
private fun ParameterChoice(label: String, selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
        .background(if (selected) camera.accent.copy(alpha = .13f) else camera.elevated, RoundedCornerShape(6.dp))
        .border(if (selected) 1.dp else 0.dp, if (selected) camera.accent else Color.Transparent, RoundedCornerShape(6.dp))
        .heightIn(min = 48.dp).selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick).testTag(tag).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (selected) camera.accent else camera.onPanel, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (selected) Text("✓", color = camera.accent)
    }
}

@Composable
private fun RulerParameterEditor(parameter: ShootingParameter, state: RemoteUiState, onAction: (RemoteAction) -> Unit,
    editorStyle: ParameterEditorStyle, controlOpacity: Float, onSettings: () -> Unit) {
    val camera = LocalStudioPalette.current.camera
    val scale = remember(parameter.setting, parameter.options, parameter.manualRange, parameter.property?.code) { ParameterScale(parameter) }
    val actual = parameter.property?.current
    val setting = parameter.setting
    var draft by rememberSaveable(setting) { mutableLongStateOf(actual ?: scale.valueAt(0)) }
    var lastRequested by remember(setting) { mutableStateOf<Long?>(null) }
    var requestStatus by remember(setting) { mutableStateOf<RemoteStatus?>(null) }
    var scrolling by remember { mutableStateOf(false) }
    // The controller retains the last snapshot through errors and pending writes.
    // A matching number by itself is not an acknowledgement for this request.
    val hasNewStatus = requestStatus != null && state.status != requestStatus
    val verified = lastRequested != null && hasNewStatus && !state.busy &&
        state.status.parametersLoaded && state.status.error == null &&
        state.status.message == "${setting.title}已由相机确认" && actual == lastRequested
    val feedback = when {
        lastRequested != null && state.busy -> "写入中 · 等待机身回读"
        lastRequested != null && hasNewStatus && state.status.error != null -> "相机未确认修改"
        verified -> "机身回读匹配"
        lastRequested != null -> "尚未校验机身回读"
        state.busy && !state.status.parametersLoaded -> "正在读取相机…"
        state.status.error != null -> "相机参数未验证"
        actual == null || !state.status.parametersLoaded -> "未读取机身档位"
        else -> "当前机身档位"
    }
    LaunchedEffect(actual, state.busy, scrolling, lastRequested, state.status.error, verified) {
        if (!scrolling && !state.busy && actual != null &&
            (lastRequested == null || verified || hasNewStatus && state.status.error != null)) draft = actual
    }
    fun change(value: Long) {
        if (value == draft || !parameter.accepts(value)) return
        draft = value
        requestStatus = state.status
        lastRequested = value
        onAction(RemoteAction.SetParameter(setting, value))
    }
    Box(Modifier.fillMaxSize().testTag("parameter-editor-scroll"), contentAlignment = Alignment.BottomCenter) {
        Column(Modifier.fillMaxWidth().testTag("parameter-control-surface").semantics {
            stateDescription = "控件透明度 ${((1f - controlOpacity) * 100).roundToInt()}%"
        }) {
            if (editorStyle == ParameterEditorStyle.DIAL) {
                Box(Modifier.fillMaxWidth()) {
                    ArcParameterDial(parameter, scale, draft, !state.closing,
                        ::change, { scrolling = it }, controlOpacity, showReadout = false)
                    Column(Modifier.align(Alignment.TopCenter).padding(top = 72.dp).padding(horizontal = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(parameter.label(draft), color = camera.accent, fontSize = 25.sp,
                            modifier = Modifier.testTag("parameter-draft-value"))
                        Text(parameter.setting.title, color = camera.muted, fontSize = 10.sp)
                        TextButton(onClick = onSettings, modifier = Modifier.testTag("parameter-appearance"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)) {
                            Text("设置", color = camera.onPanel, fontSize = 11.sp)
                        }
                        Text(feedback, color = if (hasNewStatus && state.status.error != null) camera.error else camera.muted,
                            fontSize = 10.sp, modifier = Modifier.testTag("parameter-write-feedback")
                                .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
            } else {
                Column(Modifier.fillMaxWidth().background(camera.panel), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(parameter.label(draft), color = camera.accent, fontSize = 25.sp,
                        modifier = Modifier.testTag("parameter-draft-value"))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(parameter.setting.title, color = camera.muted, fontSize = 10.sp)
                        TextButton(onClick = onSettings, modifier = Modifier.testTag("parameter-appearance")) {
                            Text("设置", color = camera.onPanel, fontSize = 11.sp)
                        }
                        Text(feedback, color = if (hasNewStatus && state.status.error != null) camera.error else camera.muted,
                            fontSize = 10.sp, modifier = Modifier.testTag("parameter-write-feedback")
                                .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                }
                Box(Modifier.background(camera.panel.copy(alpha = controlOpacity))) {
                    CameraValueRuler(parameter, scale, draft, !state.closing, ::change, { scrolling = it })
                }
            }
        }
    }
}

@Composable
private fun CameraValueRuler(parameter: ShootingParameter, scale: ParameterScale, value: Long, enabled: Boolean,
    onValue: (Long) -> Unit, onScrolling: (Boolean) -> Unit) {
    val camera = LocalStudioPalette.current.camera
    val initial = remember(parameter.setting, parameter.property?.current) { scale.indexOf(value) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = initial)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(onValue)
    val displayedValue by rememberUpdatedState(value)
    var synchronizing by remember { mutableStateOf(false) }
    val scrollingChanged by rememberUpdatedState(onScrolling)
    val currentEnabled by rememberUpdatedState(enabled)
    val centerIndex by remember { derivedStateOf {
        val info = list.layoutInfo
        val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
        info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size/2-center) }?.index ?: initial
    } }
    // Readback, including dependent camera changes, repositions the same editor without closing it.
    LaunchedEffect(parameter.setting, value, list.isScrollInProgress) {
        if (!list.isScrollInProgress && centerIndex != scale.indexOf(value)) {
            synchronizing = true
            try { list.scrollToItem(scale.indexOf(value)) } finally { synchronizing = false }
        }
    }
    LaunchedEffect(list, scale) {
        var previous = initial
        snapshotFlow { centerIndex to list.isScrollInProgress }.distinctUntilChanged().collect { (index, moving) ->
            scrollingChanged(moving)
            if (index != previous && currentEnabled && !synchronizing && moving && scale.valueAt(index) != displayedValue) {
                currentValue(scale.valueAt(index))
                if (moving) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            previous = index
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(92.dp).testTag("parameter-ruler")
        .semantics {
            contentDescription = "${parameter.setting.title}刻度"
            progressBarRangeInfo = ProgressBarRangeInfo(scale.indexOf(value).toFloat(), 0f..(scale.count-1).coerceAtLeast(0).toFloat(), (scale.count-2).coerceAtLeast(0))
            setProgress { target ->
                if (!enabled) false else {
                    val index = target.roundToInt().coerceIn(0, scale.count-1)
                    onValue(scale.valueAt(index)); scope.launch { list.animateScrollToItem(index) }; true
                }
            }
        }) {
        val stepWidth = 64.dp
        LazyRow(state = list, userScrollEnabled = enabled, flingBehavior = rememberSnapFlingBehavior(list),
            contentPadding = PaddingValues(horizontal = ((maxWidth-stepWidth)/2).coerceAtLeast(0.dp)),
            modifier = Modifier.fillMaxSize()) {
            items(scale.count, key = { it }) { index ->
                val stop = scale.valueAt(index)
                Column(Modifier.width(stepWidth).fillMaxHeight().clickable(enabled = enabled) {
                    onValue(stop); scope.launch { list.animateScrollToItem(index) }
                }.testTag("parameter-value-$stop"), horizontalAlignment = Alignment.CenterHorizontally) {
                    Canvas(Modifier.fillMaxWidth().height(38.dp)) {
                        for (minor in -2..2) {
                            val x = size.width/2 + minor*size.width/5
                            drawLine(if (index == centerIndex && minor == 0) camera.accent else camera.muted.copy(alpha = .65f),
                                Offset(x, 5.dp.toPx()), Offset(x, if (minor == 0) 29.dp.toPx() else 18.dp.toPx()),
                                if (minor == 0) 1.5.dp.toPx() else .7.dp.toPx())
                        }
                    }
                    Text(parameter.label(stop), color = if (index == centerIndex) camera.accent else camera.muted,
                        fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Canvas(Modifier.align(Alignment.TopCenter).width(10.dp).height(7.dp)) {
            val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f,0f); lineTo(size.width,0f); lineTo(size.width/2,size.height); close() }
            drawPath(path, camera.accent)
        }
    }
}
