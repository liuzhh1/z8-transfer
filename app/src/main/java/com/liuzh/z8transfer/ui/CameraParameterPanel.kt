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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.PI
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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

@Composable
internal fun ShootingParametersPanel(state: RemoteUiState, onAction: (RemoteAction) -> Unit,
    selected: ShootingSetting?, onSelect: (ShootingSetting?) -> Unit, modifier: Modifier = Modifier,
    expanded: Boolean = false, onToggleExpanded: () -> Unit = {},
    backgroundOpacity: Float = 1f, editorStyle: ParameterEditorStyle = ParameterEditorStyle.RULER,
    onEditorStyle: (ParameterEditorStyle) -> Unit = {}, onOpacity: (Float) -> Unit = {},
    onClose: () -> Unit) {
    var coverage by remember { mutableStateOf(false) }
    var appearance by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val group = state.status.parameterGroup
    val editingScale = state.status.parameters.any {
        it.setting == selected && it.editable && it.property?.type != 0xffff && it.setting.usesRuler()
    }
    Surface(modifier.fillMaxWidth().testTag("shooting-parameters-panel"),
        color = if (editingScale) Color.Transparent else CameraPanel, contentColor = Color.White) {
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
            Row(Modifier.fillMaxWidth().background(CameraPanel).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(selected?.title ?: "i  拍摄参数", fontSize = 15.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).clickable(enabled = selected != null, onClick = onToggleExpanded)
                        .testTag("parameter-panel-title"))
                TextButton(onClick = { keyboard?.hide(); appearance = true }, modifier = Modifier.testTag("parameter-appearance"),
                    contentPadding = PaddingValues(6.dp)) { Text("设置", color = CameraMuted, fontSize = 11.sp) }
                TextButton(onClick = { keyboard?.hide(); if (selected != null) onSelect(null) else onClose() },
                    contentPadding = PaddingValues(6.dp)) { Text(if (selected != null) "返回参数" else "返回取景", color = CameraYellow, fontSize = 11.sp) }
            }
            if (selected == null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onToggleExpanded, modifier = Modifier.testTag("parameter-expand"),
                    contentPadding = PaddingValues(6.dp)) { Text(if (expanded) "还原布局" else "展开设置", color = CameraYellow, fontSize = 11.sp) }
                TextButton(onClick = { coverage = true }, enabled = state.status.parameterCoverage != null,
                    contentPadding = PaddingValues(6.dp)) { Text("能力", color = CameraMuted, fontSize = 10.sp) }
                TextButton(onClick = {
                    keyboard?.hide()
                    onAction(if (group == ShootingGroup.COMMON) RemoteAction.ReadParameters else RemoteAction.ReadParameterGroup(group))
                }, enabled = !state.busy, contentPadding = PaddingValues(6.dp)) { Text("刷新", color = CameraMuted, fontSize = 11.sp) }
            }
            if (selected == null) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                ShootingGroup.entries.forEach { next ->
                    Box(Modifier.background(if (next == group) CameraYellow else Color(0xFF30333A), RoundedCornerShape(5.dp))
                        .clickable(enabled = !state.busy) { onSelect(null); onAction(RemoteAction.ReadParameterGroup(next)) }
                        .testTag("parameter-group-${next.name}").padding(horizontal = 10.dp, vertical = 8.dp)) {
                        Text(next.title, color = if (next == group) CameraBlack else Color.White, fontSize = 11.sp)
                    }
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth().height(2.dp), color = CameraYellow, trackColor = CameraPanel)
            else Spacer(Modifier.height(2.dp))
            AnimatedContent(targetState = selected, modifier = Modifier.weight(1f).fillMaxWidth(), label = "parameter-navigation",
                transitionSpec = { (fadeIn(tween(160)) + slideInHorizontally(tween(180)) { it/7 }) togetherWith
                    (fadeOut(tween(100)) + slideOutHorizontally(tween(150)) { -it/7 }) }) { selection ->
                val parameter = state.status.parameters.firstOrNull { it.setting == selection }
                when {
                    selection == null -> LazyColumn(Modifier.fillMaxSize().testTag("parameter-options"),
                        contentPadding = PaddingValues(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!state.status.parametersLoaded && !state.busy) item {
                            Text("读取未完成，请点刷新重试", color = CameraMuted, fontSize = 12.sp, modifier = Modifier.padding(10.dp))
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
                        Text(if (state.busy) "正在读取相机档位…" else "参数暂不可用，请刷新", color = CameraMuted)
                    }
                    parameter.editable && parameter.property?.type != 0xffff && parameter.setting.usesRuler() -> RulerParameterEditor(parameter, state.busy, onAction, editorStyle, backgroundOpacity)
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
    if (appearance) AlertDialog(onDismissRequest = { appearance = false }, containerColor = CameraPanel,
        titleContentColor = Color.White, textContentColor = Color.White,
        title = { Text("调参控件设置") }, text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("parameter-control-settings")) {
                Text("调节方式", fontSize = 13.sp)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ParameterEditorStyle.entries.forEachIndexed { index, style ->
                        SegmentedButton(selected = editorStyle == style, onClick = { onEditorStyle(style) },
                            shape = SegmentedButtonDefaults.itemShape(index, 2),
                            modifier = Modifier.testTag("parameter-style-${style.name}")) {
                            Text(if (style == ParameterEditorStyle.RULER) "标尺" else "拨盘")
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Text("控件透明度 ${((1f - backgroundOpacity) * 100).roundToInt()}%", fontSize = 13.sp)
                Slider(1f - backgroundOpacity, { onOpacity(1f - it) }, valueRange = 0f.. .85f,
                    modifier = Modifier.testTag("parameter-opacity"))
            }
        }, confirmButton = { TextButton(onClick = { appearance = false }, modifier = Modifier.testTag("parameter-settings-done")) {
            Text("完成", color = CameraYellow)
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
    Text(when (group) {
        ShootingGroup.EXPOSURE -> "M 模式固定 ISO 时，补偿主要改变曝光指示。"
        ShootingGroup.FOCUS -> "AF-ON 只发送一次机身自动对焦指令，沿用机身的 AF-S / AF-C / MF、AF 区域和主体识别设置；不会自动改为中央点，也不等于持续按住机身 AF-ON。本版尚未适配触屏移动对焦点，不代表 Z8 不支持。"
        ShootingGroup.RELEASE -> "连拍 / 自拍可能一次产生多张照片。"
        ShootingGroup.COLOR -> "色温需配合机身白平衡模式使用。"
        ShootingGroup.VIDEO -> "视频设置需先在机身切到视频模式；本版不提供录像开始/停止。请切回照片模式后拍照。"
        else -> "灰色项会说明未读取、机身只读或 App 待适配的原因；修改后回读确认。"
    }, color = CameraMuted, fontSize = 10.sp, lineHeight = 15.sp,
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("parameter-help"))
}

@Composable
private fun ParameterCell(parameter: ShootingParameter, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val enabled = parameter.editable && !busy
    Column(modifier.background(Color(0xFF292C32), RoundedCornerShape(5.dp))
        .clickable(enabled = enabled, onClick = onClick).testTag("parameter-${parameter.setting.name}")
        .padding(horizontal = 10.dp, vertical = 8.dp)) {
        Text(parameter.setting.title, color = CameraMuted, fontSize = 10.sp)
        Text(parameter.currentLabel + if (parameter.editable) "  ›" else "", color = if (parameter.editable) Color.White else CameraMuted,
            fontSize = 16.sp, fontWeight = FontWeight.Medium)
        parameter.explanation?.let { Text(it, color = CameraMuted, fontSize = 10.sp, lineHeight = 14.sp) }
    }
}

@Composable
private fun ParameterChoice(label: String, selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)
        .background(if (selected) CameraYellow.copy(alpha = .13f) else Color(0xFF292C32), RoundedCornerShape(6.dp))
        .border(if (selected) 1.dp else 0.dp, if (selected) CameraYellow else Color.Transparent, RoundedCornerShape(6.dp))
        .clickable(enabled = enabled, onClick = onClick).testTag(tag).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = if (selected) CameraYellow else Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
        if (selected) Text("✓", color = CameraYellow)
    }
}

@Composable
private fun RulerParameterEditor(parameter: ShootingParameter, busy: Boolean, onAction: (RemoteAction) -> Unit,
    editorStyle: ParameterEditorStyle, controlOpacity: Float) {
    val scale = remember(parameter) { ParameterScale(parameter) }
    val actual = parameter.property?.current ?: scale.valueAt(0)
    var draft by rememberSaveable(parameter.setting, actual) { mutableLongStateOf(actual) }
    var numericInput by rememberSaveable(parameter.setting) { mutableStateOf(false) }
    var number by rememberSaveable(parameter.setting, actual) { mutableStateOf(actual.toString()) }
    var scrolling by remember { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("parameter-editor-scroll")) {
            Row(Modifier.fillMaxWidth().background(CameraPanel).padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("相机当前  ${parameter.currentLabel}", color = CameraMuted, fontSize = 11.sp,
                        modifier = Modifier.testTag("parameter-confirmed-value"))
                    Text(if (numericInput) number.toLongOrNull()?.let(parameter::label) ?: "—" else parameter.label(draft),
                        color = CameraYellow, fontSize = 28.sp, fontWeight = FontWeight.Medium,
                        modifier = Modifier.testTag("parameter-draft-value"))
                }
                if (parameter.manualRange != null) TextButton(onClick = {
                    numericInput = !numericInput; number = draft.toString(); keyboard?.hide()
                }) { Text(if (numericInput) "刻度调节" else "输入数值", color = CameraMuted, fontSize = 11.sp) }
            }
            if (numericInput) {
                OutlinedTextField(number, { number = it }, enabled = !busy, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text("目标数值") },
                    isError = number.toLongOrNull()?.let(parameter::accepts) != true,
                    colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                        focusedBorderColor = CameraYellow, unfocusedBorderColor = CameraMuted, cursorColor = CameraYellow,
                        focusedLabelColor = CameraYellow, unfocusedLabelColor = CameraMuted),
                    modifier = Modifier.fillMaxWidth().background(CameraPanel).testTag("parameter-range-input"))
            } else Box(Modifier.fillMaxWidth().testTag("parameter-control-surface").semantics {
                stateDescription = "控件透明度 ${((1f - controlOpacity) * 100).roundToInt()}%"
            }) {
                if (editorStyle == ParameterEditorStyle.DIAL)
                    CameraValueDial(parameter, scale, draft, !busy, { draft = it }, { scrolling = it }, controlOpacity)
                else Box(Modifier.background(CameraPanel.copy(alpha = controlOpacity))) {
                    CameraValueRuler(parameter, scale, draft, !busy, { draft = it }, { scrolling = it })
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        HorizontalDivider(color = CameraMuted.copy(alpha = .2f))
        Row(Modifier.fillMaxWidth().background(CameraPanel).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (busy) "正在等待相机确认…" else if (draft == actual && !numericInput)
                if (editorStyle == ParameterEditorStyle.DIAL) "转动拨盘选择档位" else "滑动标尺，松手吸附档位"
                else "待应用 · 确认后同步相机",
                color = CameraMuted, fontSize = 10.sp, modifier = Modifier.weight(1f))
            val value = if (numericInput) number.toLongOrNull() else draft
            Button(onClick = { keyboard?.hide(); onAction(RemoteAction.SetParameter(parameter.setting, checkNotNull(value))) },
                enabled = !busy && !scrolling && value != null && value != actual && parameter.accepts(value),
                colors = ButtonDefaults.buttonColors(containerColor = CameraYellow, contentColor = CameraBlack,
                    disabledContainerColor = Color(0xFF343840), disabledContentColor = CameraMuted),
                shape = RoundedCornerShape(6.dp), modifier = Modifier.testTag(if (parameter.manualRange != null) "parameter-range-apply" else "parameter-apply")) {
                Text("确认", fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CameraValueDial(parameter: ShootingParameter, scale: ParameterScale, value: Long, enabled: Boolean,
    onValue: (Long) -> Unit, onScrolling: (Boolean) -> Unit, opacity: Float) {
    val haptic = LocalHapticFeedback.current
    val latestValue by rememberUpdatedState(value)
    val update by rememberUpdatedState(onValue)
    val moving by rememberUpdatedState(onScrolling)
    DisposableEffect(Unit) { onDispose { moving(false) } }
    val labelPaint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = android.graphics.Paint.Align.CENTER
        typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
    } }
    Canvas(Modifier.fillMaxWidth().height(176.dp).testTag("parameter-dial")
        .semantics {
            contentDescription = "${parameter.setting.title}拨盘"
            progressBarRangeInfo = ProgressBarRangeInfo(scale.indexOf(value).toFloat(), 0f..(scale.count - 1).coerceAtLeast(0).toFloat(), (scale.count - 2).coerceAtLeast(0))
            setProgress { target ->
                if (!enabled || scale.count == 0) false else {
                    onValue(scale.valueAt(target.roundToInt().coerceIn(0, scale.count - 1))); true
                }
            }
        }
        .pointerInput(parameter.setting, scale, enabled) {
            if (!enabled || scale.count == 0) return@pointerInput
            var remainder = 0f
            var dragIndex = scale.indexOf(latestValue)
            detectDragGestures(onDragStart = { remainder = 0f; dragIndex = scale.indexOf(latestValue); moving(true) },
                onDragEnd = { moving(false) }, onDragCancel = { moving(false) }) { change, amount ->
                change.consume()
                val center = Offset(size.width / 2f, size.height / 2f)
                val previous = change.position - amount - center
                val current = change.position - center
                if (previous.getDistance() > 20.dp.toPx() && current.getDistance() > 20.dp.toPx()) {
                    var delta = atan2(current.y, current.x) - atan2(previous.y, previous.x)
                    if (delta > PI) delta -= (2 * PI).toFloat()
                    if (delta < -PI) delta += (2 * PI).toFloat()
                    remainder += delta / .48f
                    val steps = remainder.toInt()
                    if (steps != 0) {
                        remainder -= steps
                        val index = (dragIndex + steps).coerceIn(0, scale.count - 1)
                        if (index != dragIndex) {
                            dragIndex = index
                            update(scale.valueAt(index))
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    }
                }
            }
        }) {
        val radius = minOf(size.width, size.height) / 2 - 8.dp.toPx()
        val center = Offset(size.width / 2, size.height / 2)
        drawCircle(CameraPanel.copy(alpha = opacity), radius, center)
        drawCircle(Color.White.copy(alpha = .25f), radius, center, style = Stroke(1.dp.toPx()))
        drawCircle(Color.White.copy(alpha = .12f), radius - 4.dp.toPx(), center, style = Stroke(1.dp.toPx()))
        val index = scale.indexOf(value)
        // Each major tick is one camera-advertised stop; the pointer stays fixed at twelve o'clock.
        for (relative in -5..5) {
            val stopIndex = index + relative
            if (stopIndex !in 0 until scale.count) continue
            val angle = -PI / 2 + relative * .48
            for (minor in 0..3) {
                if (stopIndex == scale.count - 1 && minor > 0) continue
                val tickAngle = angle + minor * .12
                val major = minor == 0
                val outerRadius = radius - 8.dp.toPx()
                val innerRadius = outerRadius - (if (major) 14.dp.toPx() else 6.dp.toPx())
                val tone = if (relative == 0 && major) CameraYellow else Color.White.copy(alpha = if (major) .9f else .4f)
                drawLine(tone,
                    Offset(center.x + cos(tickAngle).toFloat() * innerRadius, center.y + sin(tickAngle).toFloat() * innerRadius),
                    Offset(center.x + cos(tickAngle).toFloat() * outerRadius, center.y + sin(tickAngle).toFloat() * outerRadius),
                    if (major) 1.6.dp.toPx() else .7.dp.toPx())
            }
            if (relative % 2 == 0) {
                val labelRadius = radius - 34.dp.toPx()
                labelPaint.textSize = 9.sp.toPx()
                labelPaint.color = if (relative == 0) android.graphics.Color.rgb(255,207,69) else android.graphics.Color.WHITE
                val label = parameter.label(scale.valueAt(stopIndex))
                val maxLabelWidth = 40.dp.toPx()
                val measured = labelPaint.measureText(label)
                if (measured > maxLabelWidth) labelPaint.textSize *= maxLabelWidth / measured
                val x = center.x + cos(angle).toFloat() * labelRadius
                val y = center.y + sin(angle).toFloat() * labelRadius - (labelPaint.ascent() + labelPaint.descent()) / 2
                drawIntoCanvas { it.nativeCanvas.drawText(label, x, y, labelPaint) }
            }
        }
        drawCircle(CameraBlack.copy(alpha = opacity), radius * .26f, center)
        drawCircle(Color.White.copy(alpha = .18f), radius * .26f, center, style = Stroke(1.dp.toPx()))
        drawLine(CameraYellow, Offset(center.x, center.y - radius - 4.dp.toPx()),
            Offset(center.x, center.y - radius + 14.dp.toPx()), 3.dp.toPx())
    }
}

@Composable
private fun CameraValueRuler(parameter: ShootingParameter, scale: ParameterScale, value: Long, enabled: Boolean,
    onValue: (Long) -> Unit, onScrolling: (Boolean) -> Unit) {
    val initial = remember(parameter.setting, parameter.property?.current) { scale.indexOf(value) }
    val list = rememberLazyListState(initialFirstVisibleItemIndex = initial)
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val currentValue by rememberUpdatedState(onValue)
    val scrollingChanged by rememberUpdatedState(onScrolling)
    val currentEnabled by rememberUpdatedState(enabled)
    val centerIndex by remember { derivedStateOf {
        val info = list.layoutInfo
        val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
        info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size/2-center) }?.index ?: initial
    } }
    // Readback, including dependent camera changes, repositions the same editor without closing it.
    LaunchedEffect(parameter.setting, parameter.property?.current) { list.scrollToItem(scale.indexOf(value)) }
    LaunchedEffect(list, scale) {
        var previous = initial
        snapshotFlow { centerIndex to list.isScrollInProgress }.distinctUntilChanged().collect { (index, moving) ->
            scrollingChanged(moving)
            if (index != previous && currentEnabled) {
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
                            drawLine(if (index == centerIndex && minor == 0) CameraYellow else CameraMuted.copy(alpha = .65f),
                                Offset(x, 5.dp.toPx()), Offset(x, if (minor == 0) 29.dp.toPx() else 18.dp.toPx()),
                                if (minor == 0) 1.5.dp.toPx() else .7.dp.toPx())
                        }
                    }
                    Text(parameter.label(stop), color = if (index == centerIndex) CameraYellow else CameraMuted,
                        fontSize = 10.sp, maxLines = 1)
                }
            }
        }
        Canvas(Modifier.align(Alignment.TopCenter).width(10.dp).height(7.dp)) {
            val path = androidx.compose.ui.graphics.Path().apply { moveTo(0f,0f); lineTo(size.width,0f); lineTo(size.width/2,size.height); close() }
            drawPath(path, CameraYellow)
        }
    }
}
