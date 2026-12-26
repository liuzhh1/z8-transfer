package com.liuzh.z8transfer.ui

import android.content.Intent
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.localphotos.*
import com.liuzh.z8transfer.scoring.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

private val albumIo = Dispatchers.IO.limitedParallelism(3)

@Composable
internal fun LocalPhotoGallery(state: AppState, ftpActive: Boolean,
                              cameraScoring: PhotoScoringController?, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()
    val gate = remember { MutableStateFlow<String?>("正在检查相册") }
    val scorer = remember(app) {
        PhotoScoringController(app, scope, gate, imageProvider = { photo, _ -> localBitmap(app, photo, 720, false) },
            databaseName = "local-photo-scores.db")
    }
    DisposableEffect(scorer) { onDispose { scorer.close() } }
    val progress by scorer.progress.collectAsState()
    val cameraProgress = cameraScoring?.progress?.collectAsState()?.value
    var access by remember { mutableStateOf(albumAccess(app)) }
    var foreground by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var revision by remember { mutableIntStateOf(0) }
    var hot by remember { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf<String?>(null) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf(emptySet<String>()) }
    var limit by rememberSaveable { mutableIntStateOf(LOCAL_PAGE) }
    var requested by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        access = albumAccess(app); revision++; requested = true; preview = null; selected = emptySet(); scorer.cancel()
    }
    DisposableEffect(lifecycle, scorer) {
        val obs = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> { foreground = true; access = albumAccess(app); revision++ }
                Lifecycle.Event.ON_PAUSE -> { foreground = false; gate.value = "应用不在前台" }
                Lifecycle.Event.ON_STOP -> { scorer.cancel(); preview = null; selected = emptySet() }
                else -> Unit
            }
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    DisposableEffect(app, foreground, access) {
        val power = app.getSystemService(PowerManager::class.java)
        val thermal = PowerManager.OnThermalStatusChangedListener { hot = it >= PowerManager.THERMAL_STATUS_SEVERE }
        val thermalWatching = foreground && power != null && runCatching {
            hot = power.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
            power.addThermalStatusListener(app.mainExecutor, thermal)
        }.isSuccess
        val handler = Handler(Looper.getMainLooper())
        val refresh = Runnable { access = albumAccess(app); revision++ }
        val observer = object: ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) { handler.removeCallbacks(refresh); handler.postDelayed(refresh, 350) }
        }
        val watching = foreground && access != AlbumAccess.NONE && runCatching {
            app.contentResolver.registerContentObserver(localCollection, true, observer)
        }.isSuccess
        onDispose {
            if (thermalWatching) runCatching { power?.removeThermalStatusListener(thermal) }
            if (watching) app.contentResolver.unregisterContentObserver(observer)
            handler.removeCallbacks(refresh)
        }
    }
    val pause = when {
        !foreground -> "应用不在前台"
        access == AlbumAccess.NONE -> "等待照片访问权限"
        state.busy || ftpActive -> "优先处理相机、下载或收片任务"
        cameraProgress?.running == true -> "等待相机照片评分结束"
        hot -> "手机温度偏高"
        else -> null
    }
    SideEffect { gate.value = pause }
    var page by remember { mutableStateOf(LocalPage(emptyList(), false)) }
    var version by remember { mutableIntStateOf(-1) }
    var failure by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    LaunchedEffect(access, foreground, revision, limit) {
        if (!foreground || access == AlbumAccess.NONE) {
            page = LocalPage(emptyList(), false); version = -1; failure = null; loading = false
            if (access == AlbumAccess.NONE) scorer.cancel()
            return@LaunchedEffect
        }
        loading = true; failure = null
        try {
            val fresh = withContext(albumIo) { listLocal(app, limit) }
            page = fresh; version = revision
            val ids = fresh.photos.mapTo(HashSet()) { it.importKey }
            selected = selected.intersect(ids)
            if (preview !in ids) preview = null
            scorer.prepare(fresh.photos)
        } catch (e: CancellationException) { throw e }
        catch (_: SecurityException) {
            page = LocalPage(emptyList(), false); preview = null; selected = emptySet(); access = albumAccess(app)
            scorer.cancel(); failure = "系统已更改照片权限，请重新授权。"
        } catch (_: Exception) { page = LocalPage(emptyList(), false); failure = "暂时无法读取系统相册，请重试。" }
        finally { loading = false }
    }
    val photos = if (version == revision && foreground && access != AlbumAccess.NONE) page.photos else emptyList()
    val current = photos.firstOrNull { it.importKey == preview }
    val grid = rememberLazyGridState()
    LaunchedEffect(grid, scorer) {
        snapshotFlow { grid.isScrollInProgress }.collect { scorer.setInteractionBusy(it) }
    }
    fun back() {
        if (preview != null) preview = null
        else if (selecting) { selecting = false; selected = emptySet() }
        else onClose()
    }
    Dialog(onDismissRequest = { back() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("local-gallery")) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(if (current == null) "本地照片" else "本地预览", style = MaterialTheme.typography.titleLarge)
                        Text("手机相册 · 只读", style = MaterialTheme.typography.labelSmall)
                    }
                    LocalStudioOpenSettings.current?.let { open -> TextButton(onClick = open) { Text("设置") } }
                    TextButton(onClick = { if (current != null) preview = null else onClose() }) {
                        Text(if (current == null) "返回相机照片" else "返回相册")
                    }
                }
                when {
                    access == AlbumAccess.NONE -> Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("不用连接相机，也能查看和评价手机照片。")
                        Text("点击授权后才读取系统相册。照片不会上传，也不会修改或删除原片。", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { requested = true; launcher.launch(albumPermissions(android.os.Build.VERSION.SDK_INT)) },
                            modifier = Modifier.testTag("local-grant")) { Text("授权查看照片") }
                        if (requested) TextButton(onClick = {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + app.packageName)))
                        }) { Text("去系统设置调整权限") }
                    }
                    current != null -> {
                        var reviewImage by remember(current.importKey, revision) { mutableStateOf<ScoreImage?>(null) }
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            key(current.importKey, revision) { LocalBitmapView(current, true) { reviewImage = it } }
                        }
                        Column(Modifier.fillMaxWidth().weight(.55f).verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(current.name, style = MaterialTheme.typography.titleMedium)
                            val score = scorer.score(current)
                            if (score != null) {
                                Text("美学参考 " + score.label + " / 10 · " + score.source.label)
                                Text(score.advice, style = MaterialTheme.typography.bodyMedium)
                            } else Text("尚未评价。评分仅供选片参考。")
                            ReviewEntry(current, reviewImage?.bitmap, true, pause == null, score?.label, if (progress.running) null else ({ scorer.start(listOf(current), photos, false) }))
                            Button(onClick = { scorer.start(listOf(current), photos, false) },
                                enabled = !progress.running, modifier = Modifier.testTag("local-rate-one")) { Text("离线评价此照片") }
                            Text("RAW 依赖系统解码或缩略图，不支持时会跳过。", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    else -> {
                        if (access == AlbumAccess.SELECTED) TextButton(onClick = {
                            requested = true; launcher.launch(albumPermissions(android.os.Build.VERSION.SDK_INT))
                        }) { Text("仅显示已授权照片 · 调整范围") }
                        if (photos.isNotEmpty()) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(if (selecting) "已选 " + selected.size + " 张" else "已载入 " + photos.size + " 张",
                                    Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { selecting = !selecting; selected = emptySet() }) {
                                    Text(if (selecting) "退出选择" else "选择")
                                }
                            }
                            if (selecting) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { selected = if (selected.size == photos.size) emptySet() else photos.mapTo(HashSet()) { it.importKey } }) {
                                    Text(if (selected.size == photos.size) "清空选择" else "全选已载入")
                                }
                                Button(onClick = { scorer.start(photos.filter { it.importKey in selected }, photos, false) },
                                    enabled = selected.isNotEmpty() && !progress.running, modifier = Modifier.testTag("local-rate-selected")) {
                                    Text("评价所选")
                                }
                            }
                            LazyVerticalGrid(columns = GridCells.Adaptive(96.dp), modifier = Modifier.weight(1f), state = grid,
                                horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                items(photos, key = { it.importKey }) { photo ->
                                    val chosen = photo.importKey in selected
                                    val score = scorer.score(photo)
                                    Column(Modifier.clickable {
                                        if (selecting) selected = if (chosen) selected - photo.importKey else selected + photo.importKey
                                        else preview = photo.importKey
                                    }.testTag("local-tile-" + photo.name).padding(2.dp)) {
                                        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(MaterialTheme.colorScheme.surfaceVariant),
                                            contentAlignment = Alignment.Center) { LocalBitmapView(photo, false) }
                                        Text((if (selecting) (if (chosen) "☑ " else "□ ") else "") + photo.name,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                                        if (score != null) Text(score.label + " / 10", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                if (page.more) item(span = { GridItemSpan(maxLineSpan) }) {
                                    OutlinedButton(onClick = { limit += LOCAL_PAGE }, enabled = !loading) { Text("加载更多照片") }
                                }
                            }
                        } else Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (loading || !foreground) CircularProgressIndicator()
                            else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(failure ?: "没有可见的照片")
                                TextButton(onClick = { revision++ }) { Text("刷新相册") }
                            }
                        }
                    }
                }
                if (access != AlbumAccess.NONE && (progress.running || progress.total > 0 || progress.error != null)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(progress.error ?: progress.paused ?: if (progress.running)
                            "离线评价 " + progress.completed + "/" + progress.total else progress.message,
                            Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                        if (progress.running) TextButton(onClick = { scorer.cancel() }) { Text("停止") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LocalBitmapView(photo: CameraPhoto, preview: Boolean, onLoaded: ((ScoreImage?) -> Unit)? = null) {
    val notifyLoaded by rememberUpdatedState(onLoaded)
    val app = LocalContext.current.applicationContext
    var image by remember(photo.importKey, preview) { mutableStateOf<ScoreImage?>(null) }
    var finished by remember(photo.importKey, preview) { mutableStateOf(false) }
    LaunchedEffect(photo.importKey, preview) {
        image = withContext(albumIo) { localBitmap(app, photo, if (preview) 1600 else 224, !preview) }
        notifyLoaded?.invoke(image)
        finished = true
    }
    val shown = image
    if (shown != null) Image(shown.bitmap.asImageBitmap(), photo.name,
        Modifier.fillMaxSize(), contentScale = if (preview) ContentScale.Fit else ContentScale.Crop)
    else if (finished) Text(if (preview) "系统无法解码这张照片" else "无缩略图", style = MaterialTheme.typography.bodySmall)
}
