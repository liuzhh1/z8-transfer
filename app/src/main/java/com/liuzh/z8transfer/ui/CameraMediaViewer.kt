package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.*
import com.liuzh.z8transfer.scoring.PhotoScoringController
import kotlinx.coroutines.launch

@Composable
internal fun FullMediaViewer(files: List<CameraPhoto>, initial: Int, state: AppState,
    thumbnail: suspend (CameraPhoto) -> Bitmap?, preview: suspend (CameraPhoto) -> Bitmap?,
    videoPreview: suspend (CameraPhoto) -> String, onToggle: (CameraPhoto) -> Unit, onClose: () -> Unit,
    showFocus: Boolean, onShowFocus: (Boolean) -> Unit, focusRegion: suspend (CameraPhoto) -> FocusRegion?,
    onDeleteFile: (CameraPhoto) -> Unit, onCurrentIndex: (Int) -> Unit,
    scoring: PhotoScoringController? = null, onScorePreview: ((CameraPhoto, Bitmap) -> Unit)? = null) {
    val matte = LocalStudioPalette.current.camera
    val pager = rememberPagerState(initialPage = initial, pageCount = { files.size })
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.settledPage) { onCurrentIndex(pager.settledPage) }
    var currentScale by remember { mutableFloatStateOf(1f) }
    var showInfo by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        DisposableEffect(view) {
            (view.parent as? DialogWindowProvider)?.window?.let { window ->
                WindowCompat.getInsetsController(window, view).apply {
                    systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    hide(WindowInsetsCompat.Type.systemBars())
                }
            }
            onDispose { }
        }
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("full-media-viewer")) {
            HorizontalPager(pager, beyondViewportPageCount = 1, key = { files[it].key }, userScrollEnabled = currentScale <= 1.01f, modifier = Modifier.fillMaxSize()) { index ->
                val file = files[index]
                var bitmap by remember(file.key) { mutableStateOf<Bitmap?>(null) }
                var loading by remember(file.key) { mutableStateOf(false) }
                var videoPath by remember(file.key) { mutableStateOf<String?>(null) }
                var error by remember(file.key) { mutableStateOf<String?>(null) }
                var focus by remember(file.key) { mutableStateOf<FocusRegion?>(null) }
                var focusStatus by remember(file.key) { mutableStateOf<String?>(null) }
                val settled = index == pager.settledPage && !pager.isScrollInProgress
                LaunchedEffect(file.key, showFocus, settled) {
                    focus = null; focusStatus = null
                    if (showFocus && file.kind.isPhoto && settled) {
                        focusStatus = "正在读取对焦信息…"
                        try {
                            focus = focusRegion(file)
                            focusStatus = if (focus == null) "此照片无可用对焦坐标，或预览格式暂不支持" else null
                        } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                        catch (e: Exception) { focusStatus = e.message ?: "对焦信息读取失败" }
                    }
                }
                var scale by remember(file.key) { mutableFloatStateOf(1f) }
                var offset by remember(file.key) { mutableStateOf(Offset.Zero) }
                LaunchedEffect(pager.currentPage) { if (index == pager.currentPage) currentScale = scale }
                LaunchedEffect(file.key) {
                    if (bitmap == null) {
                        val image = thumbnail(file)
                        if (bitmap == null) bitmap = image
                    }
                }
                LaunchedEffect(file.key, settled, state.busy) {
                    if (settled && file.kind.isPhoto && !state.busy) {
                        kotlinx.coroutines.delay(150)
                        loading = true
                        try { bitmap = preview(file) ?: bitmap }
                        finally { loading = false }
                    }
                }
                val transform = rememberTransformableState { zoom, pan, _ ->
                    scale = (scale * zoom).coerceIn(1f, 8f)
                    offset = if (scale <= 1.01f) Offset.Zero else Offset((offset.x + pan.x).coerceIn(-2500f, 2500f), (offset.y + pan.y).coerceIn(-2500f, 2500f))
                    if (index == pager.currentPage) currentScale = scale
                }
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    val path = videoPath
                    if (path != null) {
                        var player by remember { mutableStateOf<VideoView?>(null) }
                        AndroidView(factory = { context -> VideoView(context).also { video ->
                            player = video
                            video.setMediaController(MediaController(context).also { it.setAnchorView(video) })
                            video.setOnErrorListener { _, _, _ -> error = "手机无法解码此视频，原文件仍可下载"; videoPath = null; true }
                            video.setVideoPath(path); video.start()
                        } }, modifier = Modifier.fillMaxSize())
                        DisposableEffect(path, index == pager.currentPage) { onDispose { player?.stopPlayback() } }
                    } else {
                        bitmap?.let { image ->
                            Box(Modifier.fillMaxSize().transformable(transform, canPan = { scale > 1.01f })
                                .pointerInput(file.key) { detectTapGestures(onDoubleTap = {
                                    scale = if (scale > 1f) 1f else 3f; offset = Offset.Zero; currentScale = scale
                                }) }.graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y)) {
                                Image(image.asImageBitmap(), file.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                                if (showFocus && focus != null && !loading) Canvas(Modifier.fillMaxSize().testTag("focus-overlay")) {
                                    val fit = minOf(size.width / image.width, size.height / image.height)
                                    val w = image.width * fit; val h = image.height * fit
                                    val f = focus!!
                                    drawRect(if (f.inFocus) Color.Green else Color.Red,
                                        topLeft = Offset((size.width - w) / 2 + f.left * w, (size.height - h) / 2 + f.top * h),
                                        size = Size((f.right - f.left) * w, (f.bottom - f.top) * h), style = Stroke(2.dp.toPx()))
                                }
                            }
                        } ?: Text(if (file.kind.isVideo) "${file.kind.label} 视频" else "暂无可用预览", color = matte.onPanel, fontSize = 24.sp)
                        if (showFocus && file.kind.isPhoto && focusStatus != null) Text(focusStatus!!, color = matte.muted,
                            fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = if (onScorePreview != null) 155.dp else 100.dp))
                        if (loading) CircularProgressIndicator(Modifier.size(36.dp), color = matte.accent)
                        if (file.kind.isVideo) Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 130.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (file.kind == PhotoKind.NEV) Text("N-RAW 原文件可下载；播放使用同目录、同名 MP4 代理", color = matte.onPanel, fontSize = 12.sp)
                            Button(enabled = !loading && !state.busy, onClick = {
                                scope.launch {
                                    loading = true; error = null
                                    try { videoPath = videoPreview(file) }
                                    catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                                    catch (failure: Exception) { error = failure.message ?: "预览失败，请重试" }
                                    finally { loading = false }
                                }
                            }) { Text(if (file.proxyFrom(state.photos) != null) "播放 MP4 代理" else "尝试播放") }
                            error?.let { Text(it, color = matte.error, fontSize = 12.sp) }
                        }
                        if (file.kind.isPhoto && index == pager.currentPage && onScorePreview != null)
                            PreviewScoreControls(file, bitmap, scoring, !state.busy && !loading, onScorePreview,
                                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 82.dp))
                    }
                }
            }
            val file = files[pager.currentPage]
            val deleteFailure = state.deletion.outcomes.lastOrNull { it.file.key == file.key && !it.deleted }
            if (!state.deletion.running && deleteFailure != null) Text("删除未成功：${deleteFailure.error}",
                color = matte.error, fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 18.dp, end = 18.dp, bottom = 86.dp)
                    .background(matte.panel, MaterialTheme.shapes.small).padding(8.dp))
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(matte.panel)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onClose) { Text("返回", color = matte.onPanel) }
                Column(Modifier.weight(1f)) {
                    Text(file.name, color = matte.onPanel, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${pager.currentPage + 1}/${files.size} · ${file.kind.label} · ${fileSize(file)}", color = matte.muted, fontSize = 11.sp)
                }
                if (file.kind.isPhoto) TextButton(onClick = { onShowFocus(!showFocus) }, modifier = Modifier.testTag("focus-toggle")) {
                    Text(if (showFocus) "隐藏对焦框" else "显示对焦框", color = if (showFocus) matte.accent else matte.onPanel, fontSize = 12.sp)
                }
                TextButton(onClick = { showInfo = !showInfo }) { Text("信息", color = matte.onPanel) }
            }
            if (showInfo) Surface(color = matte.elevated, modifier = Modifier.align(Alignment.Center).padding(20.dp), shape = RoundedCornerShape(16.dp)) {
                Text("${file.name}\n${file.kind.label} · ${fileSize(file)}\n${file.storageLabel}/${file.folder}\n${date(file.sortTime, "yyyy-MM-dd HH:mm:ss")}\n照片支持双指缩放、双击放大；左右滑动切换文件。",
                    color = matte.onPanel, fontSize = 13.sp, modifier = Modifier.padding(20.dp))
            }
            Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(matte.panel).navigationBarsPadding().padding(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Checkbox(file.key in state.selected, { onToggle(file) }, enabled = !state.busy,
                    colors = CheckboxDefaults.colors(uncheckedColor = matte.onPanel), modifier = Modifier.semantics { contentDescription = "选择预览文件 ${file.name}" })
                Text("选择此文件", color = matte.onPanel, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onDeleteFile(file) }, enabled = state.connected && !state.busy && state.supportsDeletion,
                    modifier = Modifier.testTag("delete-preview-file")) { Text("删除此文件", color = if (state.supportsDeletion) matte.error else matte.muted, fontSize = 12.sp) }
                TextButton(onClick = { scope.launch { currentScale = 1f; pager.animateScrollToPage((pager.currentPage + 1).coerceAtMost(files.lastIndex)) } },
                    enabled = pager.currentPage < files.lastIndex) { Text("下一个", color = matte.onPanel) }
            }
        }
    }
}
