package com.liuzh.z8transfer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.rangeSelection
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

/** Long press anywhere on a tile, then drag a contiguous range, including across viewport edges. */
@Composable
internal fun Modifier.dragSelect(grid: LazyGridState, files: List<CameraPhoto>, selected: Set<String>,
    enabled: Boolean, onSelection: (Set<String>) -> Unit): Modifier {
    val currentSelection by rememberUpdatedState(selected)
    val change by rememberUpdatedState(onSelection)
    var anchor by remember { mutableIntStateOf(-1) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var original by remember { mutableStateOf(emptySet<String>()) }
    val edge = with(LocalDensity.current) { 64.dp.toPx() }
    fun indexAt(point: Offset): Int? {
        val items = grid.layoutInfo.visibleItemsInfo
        return items.firstOrNull { point.x >= it.offset.x && point.x < it.offset.x + it.size.width &&
            point.y >= it.offset.y && point.y < it.offset.y + it.size.height }?.index
            ?: items.minByOrNull {
                val x = (point.x - it.offset.x - it.size.width / 2).toDouble()
                val y = (point.y - it.offset.y - it.size.height / 2).toDouble()
                x * x + y * y
            }?.index
    }
    fun selectAtPointer() { if (anchor >= 0) indexAt(pointer)?.let { change(rangeSelection(files, original, anchor, it)) } }
    LaunchedEffect(anchor, files, enabled) {
        if (anchor < 0 || !enabled) return@LaunchedEffect
        while (anchor >= 0) {
            val bottom = grid.layoutInfo.viewportEndOffset.toFloat() - grid.layoutInfo.afterContentPadding
            val top = grid.layoutInfo.viewportStartOffset.toFloat().coerceAtLeast(0f)
            val speed = when {
                pointer.y < top + edge -> -((top + edge - pointer.y) / edge).coerceIn(0f, 1f) * 24f
                pointer.y > bottom - edge -> ((pointer.y - bottom + edge) / edge).coerceIn(0f, 1f) * 24f
                else -> 0f
            }
            if (speed != 0f) { grid.scrollBy(speed); selectAtPointer() }
            delay(16)
        }
    }
    return pointerInput(files, enabled) {
        if (enabled) detectDragGesturesAfterLongPress(
            onDragStart = { point ->
                pointer = point; original = currentSelection
                anchor = indexAt(point) ?: -1
                selectAtPointer()
            },
            onDragEnd = { anchor = -1 }, onDragCancel = { anchor = -1 },
            onDrag = { event, _ -> event.consume(); pointer = event.position; selectAtPointer() },
        )
    }
}

@Composable
internal fun BoxScope.GridPageHandle(grid: LazyGridState, count: Int, columns: Int) {
    var requestedIndex by remember { mutableIntStateOf(-1) }
    LaunchedEffect(requestedIndex, count) {
        val index = requestedIndex
        if (index >= 0 && count > 0) {
            grid.scrollToItem(index.coerceAtMost(count - 1))
            if (requestedIndex == index) requestedIndex = -1
        }
    }
    // Sample displacement over a stable interval. Slow browsing leaves the indicator hidden.
    var revealed by remember { mutableStateOf(false) }
    var lastMotion by remember { mutableLongStateOf(0L) }
    var dragging by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    LaunchedEffect(grid, count, columns) {
        snapshotFlow { grid.isScrollInProgress }.collectLatest { scrolling ->
            if (!scrolling) return@collectLatest
            var lastTime = withFrameNanos { it }
            var lastIndex = grid.firstVisibleItemIndex
            var lastOffset = grid.firstVisibleItemScrollOffset
            var fastSamples = 0
            while (true) {
                val now = withFrameNanos { it }
                val index = grid.firstVisibleItemIndex
                val offset = grid.firstVisibleItemScrollOffset
                val rowHeight = (grid.layoutInfo.visibleItemsInfo.firstOrNull()?.size?.height ?: 1) +
                    grid.layoutInfo.mainAxisItemSpacing
                val distance = (index/columns - lastIndex/columns)*rowHeight + offset-lastOffset
                val milliseconds = (now-lastTime).coerceAtLeast(1L)/1_000_000f
                val fast = abs(distance)/milliseconds > density.density*.7f
                fastSamples = if (fast) fastSamples+1 else 0
                if (fastSamples >= 2) { revealed = true; lastMotion = now }
                lastIndex = index; lastOffset = offset; lastTime = now
            }
        }
    }
    LaunchedEffect(lastMotion, dragging) {
        if (!dragging && revealed) { delay(1200); revealed = false }
    }
    val thumbHeight = 38.dp
    val currentIndex by remember { derivedStateOf { grid.firstVisibleItemIndex + 1 } }
    val rows = ((count + columns - 1) / columns).coerceAtLeast(1)
    val visibleRows by remember { derivedStateOf {
        grid.layoutInfo.visibleItemsInfo.map { it.row }.filter { it >= 0 }.distinct().size.coerceAtLeast(1)
    } }
    val maxRow = (rows - visibleRows).coerceAtLeast(1)
    val position by remember(count, columns, maxRow) { derivedStateOf {
        if (!grid.canScrollForward && grid.canScrollBackward) 1f else
            (grid.firstVisibleItemIndex / columns.toFloat() / maxRow).coerceIn(0f, 1f)
    } }
    val alpha by animateFloatAsState(if (revealed || dragging) 1f else 0f, tween(180), label = "page-handle-visibility")
    BoxWithConstraints(Modifier.align(Alignment.CenterEnd).width(48.dp).fillMaxHeight().padding(vertical = 8.dp)) {
        val travel = with(density) { (maxHeight - thumbHeight).coerceAtLeast(0.dp).toPx() }
        val livePosition by rememberUpdatedState(position)
        fun seek(value: Float) {
            fraction = value.coerceIn(0f, 1f)
            requestedIndex = if (fraction >= .999f) (count-1).coerceAtLeast(0) else
                ((maxRow * fraction).roundToInt() * columns).coerceIn(0, (count-1).coerceAtLeast(0))
        }
        Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(0, ((if (dragging) fraction else position) * travel).roundToInt()) }
            .width(48.dp).height(thumbHeight).testTag("page-handle")
            .semantics {
                contentDescription = "拖动翻页"
                stateDescription = if (revealed || dragging) "已显示" else "已隐藏"
                progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f)
                setProgress { revealed = true; lastMotion = SystemClock.uptimeMillis(); seek(it); true }
            }
            .pointerInput(travel, count, columns, revealed) {
                if (!revealed && !dragging) return@pointerInput
                detectDragGestures(onDragStart = { fraction = livePosition; dragging = true },
                    onDragEnd = { dragging = false; lastMotion = SystemClock.uptimeMillis() },
                    onDragCancel = { dragging = false; lastMotion = SystemClock.uptimeMillis() },
                    onDrag = { change, delta -> change.consume(); if (travel > 0f) seek(fraction + delta.y / travel) })
            }, contentAlignment = Alignment.CenterEnd) {
            Canvas(Modifier.padding(end = 3.dp).width(5.dp).fillMaxHeight()
                .graphicsLayer { this.alpha = alpha }) {
                drawRoundRect(Color(0xEE64748B), cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.width / 2))
            }
        }
        if (dragging) Text("$currentIndex / $count", color = Color.White, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.TopEnd).offset { IntOffset(-with(density) { 50.dp.toPx() }.roundToInt(), (fraction * travel).roundToInt()) }
                .background(Color(0xE6182D27), RoundedCornerShape(8.dp)).padding(10.dp))
    }
}
