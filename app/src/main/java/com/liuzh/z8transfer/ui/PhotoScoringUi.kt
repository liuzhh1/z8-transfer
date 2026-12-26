package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.scoring.PhotoScore
import com.liuzh.z8transfer.scoring.PhotoScoringController
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class ScoreFilter(val label: String) {
    ALL("全部评分"), RATED("已评分"), UNRATED("待评分"), SEVEN("≥7 分"), SIX("≥6 分"), LOW("<5 分");
    fun matches(value: PhotoScore?) = when (this) {
        ALL -> true; RATED -> value != null; UNRATED -> value == null
        SEVEN -> value != null && value.displayedAesthetic >= 7f
        SIX -> value != null && value.displayedAesthetic >= 6f
        LOW -> value != null && value.displayedAesthetic < 5f
    }
}

internal enum class ScoreOrder(val label: String) {
    ORIGINAL("沿用原排序"), BEST("AI 分从高到低"), WORST("AI 分从低到高"),
}

internal fun applyScoreOptions(files: List<CameraPhoto>, scores: Map<String, PhotoScore>, filter: ScoreFilter, order: ScoreOrder): List<CameraPhoto> {
    if (filter == ScoreFilter.ALL && order == ScoreOrder.ORIGINAL) return files
    val filtered = files.filter { (filter == ScoreFilter.ALL || it.kind.isPhoto) && filter.matches(scores[it.importKey]) }
    if (order == ScoreOrder.ORIGINAL) return filtered
    return filtered.sortedWith { a, b ->
        val first = scores[a.importKey]?.aesthetic
        val second = scores[b.importKey]?.aesthetic
        when {
            first == null && second == null -> 0
            first == null -> 1
            second == null -> -1
            order == ScoreOrder.BEST -> second.compareTo(first)
            else -> first.compareTo(second)
        }
    }
}

internal data class ScoreGalleryView(val files: List<CameraPhoto>, val source: List<CameraPhoto>,
    val revision: Int, val filter: ScoreFilter, val order: ScoreOrder)

@Composable
internal fun PhotoScoringStatus(scoring: PhotoScoringController) {
    val state by scoring.progress.collectAsStateWithLifecycle()
    if (!state.running) return
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).testTag("score-status"),
        verticalAlignment = Alignment.CenterVertically) {
        if (state.paused == null) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Text(state.paused ?: "离线评分 ${state.completed}/${state.total}",
            style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
        TextButton(onClick = scoring::cancel, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("停止") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PhotoScoringSheet(scoring: PhotoScoringController, scopeFiles: List<CameraPhoto>, all: List<CameraPhoto>,
    selectionScope: Boolean, enabled: Boolean, filter: ScoreFilter, order: ScoreOrder,
    onFilter: (ScoreFilter) -> Unit, onOrder: (ScoreOrder) -> Unit, onDismiss: () -> Unit) {
    val progress by scoring.progress.collectAsStateWithLifecycle()
    var readMissing by rememberSaveable { mutableStateOf(false) }
    var showModel by remember { mutableStateOf(false) }
    var modelNotice by remember { mutableStateOf("") }
    val context = LocalContext.current
    LaunchedEffect(showModel) {
        if (showModel && modelNotice.isEmpty()) modelNotice = withContext(Dispatchers.IO) {
            context.assets.open("scoring/nima-LICENSE.txt").bufferedReader().use { it.readText() }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = 620.dp).verticalScroll(rememberScrollState())
            .navigationBarsPadding().padding(horizontal = 20.dp).padding(bottom = 20.dp)
            .testTag("photo-scoring-sheet"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("AI 离线选片", style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            Text("对${if (selectionScope) "当前可见的已选" else "当前筛选中的"} ${scopeFiles.count { it.kind.isPhoto }} 张照片评分。AI 分独立于手动标记。",
                style = MaterialTheme.typography.bodyMedium)
            Text("默认只用已加载预览；可补齐相机缩略图。缩略图评分仅供粗筛，RAW 使用可用的 JPEG 预览。",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(readMissing, { readMissing = it }, enabled = !progress.running,
                    modifier = Modifier.testTag("score-read-missing").semantics { contentDescription = "补齐缺失的相机缩略图" })
                Text("补齐缺失缩略图（会读取相机，不下载原片）", style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f))
            }
            if (progress.running) {
                if (progress.total > 0) LinearProgressIndicator(progress = { progress.completed.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
                Text(progress.paused ?: "${progress.completed}/${progress.total} · ${progress.currentName}", style = MaterialTheme.typography.bodySmall)
                OutlinedButton(onClick = scoring::cancel, modifier = Modifier.fillMaxWidth().testTag("score-stop")) { Text("停止评分，保留已完成结果") }
            } else Button(onClick = { scoring.start(scopeFiles, all, readMissing) },
                enabled = enabled && scopeFiles.any { it.kind.isPhoto }, modifier = Modifier.fillMaxWidth().testTag("score-start")) {
                Text(if (readMissing) "评分当前范围" else "快速评分已加载预览")
            }
            Text(progress.message, style = MaterialTheme.typography.bodySmall)
            progress.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            if (progress.unavailable > 0) Text("${progress.unavailable} 组暂无可用预览，可浏览加载后重试，或开启补齐缩略图。", style = MaterialTheme.typography.bodySmall)
            HorizontalDivider()
            Text("评分筛选", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ScoreFilter.entries.forEach { entry -> FilterChip(filter == entry, { onFilter(entry) }, label = { Text(entry.label) },
                    modifier = Modifier.testTag("score-filter-${entry.name}")) }
            }
            Text("评分排序", style = MaterialTheme.typography.titleSmall)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ScoreOrder.entries.forEach { entry -> FilterChip(order == entry, { onOrder(entry) }, label = { Text(entry.label) },
                    modifier = Modifier.testTag("score-sort-${entry.name}")) }
            }
            Text("评分过程中更新角标，任务结束后更新排序，避免列表跳动。", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (progress.p50Ms != null) Text(String.format(Locale.ROOT,
                "本机本次推理 P50 %.1f ms · P95 %.1f ms（不含取图、模型加载与预处理）", progress.p50Ms, progress.p95Ms),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("score-performance"))
            TextButton(onClick = { showModel = true }, modifier = Modifier.testTag("score-model-info")) { Text("评分依据与模型许可") }
        }
    }
    if (showModel) AlertDialog(onDismissRequest = { showModel = false }, title = { Text("评分依据与模型许可") },
        text = { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("NIMA MobileNet AVA · 本地 CPU 推理。美学分反映训练数据中的大众偏好，不能代替个人审美。曝光与细节提示来自预览像素统计，不代表 RAW 动态范围或可靠的主体合焦检测。", style = MaterialTheme.typography.bodySmall)
            Text("预训练权重来源：idealo/image-quality-assessment（Apache-2.0）；端侧运行库：Google LiteRT 1.4.2（Apache-2.0）。本版权重以 FP32 保存，转换结果已做一致性验证。", style = MaterialTheme.typography.bodySmall)
            Text(modelNotice.ifEmpty { "正在读取许可…" }, style = MaterialTheme.typography.bodySmall)
        } }, confirmButton = { TextButton(onClick = { showModel = false }) { Text("关闭") } })
}

@Composable
internal fun PreviewScoreControls(photo: CameraPhoto, bitmap: Bitmap?, scoring: PhotoScoringController?, enabled: Boolean,
    onScore: (CameraPhoto, Bitmap) -> Unit, modifier: Modifier = Modifier) {
    val progress by (scoring?.progress ?: remember { kotlinx.coroutines.flow.MutableStateFlow(com.liuzh.z8transfer.scoring.ScoringProgress()) })
        .collectAsStateWithLifecycle()
    val result = scoring?.score(photo)
    val matte = LocalStudioPalette.current.camera
    Surface(color = matte.panel, modifier = modifier, shape = MaterialTheme.shapes.small) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(result?.let { "AI ${it.label}/10 · ${it.source.label}" } ?: "AI 离线评分", color = matte.onPanel,
                    style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("preview-ai-result"))
                Text(result?.advice ?: "用当前显示的预览评价，不额外读取原片", color = matte.muted, style = MaterialTheme.typography.labelSmall)
                if (!progress.running && progress.error != null) Text(progress.error!!, color = matte.error, style = MaterialTheme.typography.labelSmall)
            }
            ReviewEntry(photo, bitmap, false, enabled, result?.label, if (progress.running) null else ({ bitmap?.let { onScore(photo, it) }; Unit }))
            TextButton(onClick = { bitmap?.let { onScore(photo, it) } }, enabled = enabled && bitmap != null && !progress.running,
                modifier = Modifier.testTag("preview-ai-score")) { Text(if (progress.running) "评分中" else if (result == null) "评分" else "复核", color = matte.accent) }
        }
    }
}
