package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.text.selection.SelectionContainer
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.liuzh.z8transfer.AppController
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.scoring.PhotoScore
import com.liuzh.z8transfer.scoring.PhotoScoringController
import com.liuzh.z8transfer.ftp.FtpReceiverService
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.liuzh.z8transfer.core.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.liuzh.z8transfer.storage.connectionDiagnostics
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap


@Composable
fun Z8Screen(controller: AppController, onConnect: () -> Unit, onDownload: (Boolean) -> Unit,
    onDelete: (DeletionPlan) -> Unit, onImmersiveChange: (Boolean) -> Unit,
    onWifiSettings: () -> Unit, onFtp: () -> Unit = {}, onProfileConnect: ((WifiProfile) -> Unit)? = null, onResumeDownloads: () -> Unit = {}) {
    val state by controller.state.collectAsStateWithLifecycle()
    val scoring by controller.photoScoring.collectAsStateWithLifecycle()
    val ftpActive by remember { FtpReceiverService.status.map { it.active }.distinctUntilChanged() }
        .collectAsStateWithLifecycle(initialValue = false)
    TransferContent(state, onConnect, controller::disconnect, controller::refresh, controller::toggle,
        controller::selectVisible, controller::clearSelection, onDownload, controller::requestStop,
        controller::dismissError, controller::thumbnail, controller::preview, controller::videoPreview, onDelete, onImmersiveChange,
        controller::connectWifi, onWifiSettings, controller.lastWifiEndpoint(), controller::selectUsbMode, controller::setSelection, controller::focusRegion, controller::openRemote, controller::remoteAction, controller::closeRemote,
        { next -> controller.selectPage(next, allowPhotoLoad = next != CameraPage.PHOTOS || state.photoLoadConfigured) },
        onMarkSelected = controller::markSelected, onRawJpegModeChange = controller::setRawJpegMode, onFtp = onFtp,
        onReconnect = controller::reconnect, ftpActive = ftpActive, onCancelConnection = controller::cancelConnection,
        onProfileConnect = onProfileConnect, onForgetProfile = controller::forgetWifiProfile,
        cachedThumbnail = controller::cachedThumbnail, onLoadPhotos = controller::loadPhotos, onPauseScan = controller::pausePhotoScan, onResumeDownloads = onResumeDownloads,
        scoring = scoring, onEnableScoring = controller::enablePhotoScoring,
        onScorePreview = { photo, bitmap -> controller.enablePhotoScoring(); controller.photoScoring.value?.scorePreview(photo, bitmap, controller.state.value.photos) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TransferContent(
    state: AppState, onConnect: () -> Unit, onDisconnect: () -> Unit, onRefresh: () -> Unit,
    onToggle: (CameraPhoto) -> Unit, onSelectVisible: (List<CameraPhoto>) -> Unit,
    onClearSelection: () -> Unit, onDownload: (Boolean) -> Unit, onStop: () -> Unit,
    onDismissError: () -> Unit, thumbnail: suspend (CameraPhoto) -> Bitmap?,
    preview: suspend (CameraPhoto) -> Bitmap? = thumbnail,
    videoPreview: suspend (CameraPhoto) -> String = { error("当前连接不提供视频预览") },
    onDelete: (DeletionPlan) -> Unit = {}, onImmersiveChange: (Boolean) -> Unit = {},
    onWifiConnect: (WifiEndpoint) -> Unit = {}, onWifiSettings: () -> Unit = {},
    wifiEndpoint: WifiEndpoint = WifiEndpoint(),
    onUsbModeChange: (UsbConnectionMode) -> Unit = {},
    onSelectionChange: ((Set<String>) -> Unit)? = null,
    focusRegion: suspend (CameraPhoto) -> FocusRegion? = { null },
    onOpenRemote: () -> Unit = {}, onRemoteAction: (RemoteAction) -> Unit = {}, onCloseRemote: () -> Unit = {},
    onPageChange: (CameraPage) -> Unit = {},
    onMarkSelected: () -> Unit = {}, onRawJpegModeChange: (RawJpegMode) -> Unit = {},
    onFtp: (() -> Unit)? = null,
    onReconnect: () -> Unit = {},
    ftpActive: Boolean = false,
    onCancelConnection: () -> Unit = {},
    onProfileConnect: ((WifiProfile) -> Unit)? = null, onForgetProfile: () -> Unit = {},
    cachedThumbnail: (CameraPhoto) -> Bitmap? = { null },
    onLoadPhotos: ((PhotoLoadOptions) -> Unit)? = null, onPauseScan: (() -> Unit)? = null,
    onResumeDownloads: () -> Unit = {},
    scoring: PhotoScoringController? = null, onEnableScoring: (() -> Unit)? = null,
    onScorePreview: ((CameraPhoto, Bitmap) -> Unit)? = null,
) {
    var category by rememberSaveable { mutableStateOf("全部") }
    var card by rememberSaveable { mutableStateOf<Int?>(null) }
    var day by rememberSaveable { mutableStateOf("所有日期") }
    var query by rememberSaveable { mutableStateOf("") }
    var advancedFilters by rememberSaveable { mutableStateOf(false) }
    var collapsed by rememberSaveable { mutableStateOf(false) }
    var immersiveGallery by rememberSaveable { mutableStateOf(false) }
    var selectionModeRequested by rememberSaveable { mutableStateOf(false) }
    var restoreGallery by rememberSaveable { mutableStateOf(false) }
    var galleryAnchor by rememberSaveable { mutableStateOf<String?>(null) }
    var galleryOffset by rememberSaveable { mutableIntStateOf(0) }
    var galleryIndex by rememberSaveable { mutableIntStateOf(0) }
    var tabNotice by remember { mutableStateOf(false) }
    var columns by rememberSaveable { mutableIntStateOf(2) }
    var sortName by rememberSaveable { mutableStateOf(PhotoSort.NEWEST.name) }
    var showFocus by rememberSaveable { mutableStateOf(false) }
    var scoringSheet by rememberSaveable { mutableStateOf(false) }
    var scoreFilterName by rememberSaveable { mutableStateOf(ScoreFilter.ALL.name) }
    var scoreOrderName by rememberSaveable { mutableStateOf(ScoreOrder.ORIGINAL.name) }
    val scoreFilter = ScoreFilter.valueOf(scoreFilterName)
    val scoreOrder = ScoreOrder.valueOf(scoreOrderName)
    val fallbackScoreRevision = remember { kotlinx.coroutines.flow.MutableStateFlow(0) }
    val scoreRevision by (scoring?.completedRevision ?: fallbackScoreRevision).collectAsStateWithLifecycle()
    LaunchedEffect(scoring, scoringSheet, state.photos) {
        if (scoringSheet) scoring?.prepare(state.photos)
    }
    val sort = PhotoSort.valueOf(sortName)
    val cards = remember(state.photos) {
        state.photos.distinctBy { it.storageId }.map { it.storageId to "${it.storageLabel} · ${it.storageId.toUInt().toString(16)}" }
    }
    val days = remember(state.photos) {
        listOf("所有日期") + state.photos.map { date(it.sortTime, "yyyy-MM-dd") }.distinct().sortedDescending()
    }
    var wifi by remember { mutableStateOf(false) }
    var usbExpanded by rememberSaveable { mutableStateOf(false) }
    var loadDialog by remember { mutableStateOf(false) }
    val navigationState by rememberUpdatedState(state)
    fun connectPreferred() {
        if (onProfileConnect == null) onConnect()
        else state.savedWifiProfile?.let(onProfileConnect) ?: run { wifi = true }
    }

    var info by remember { mutableStateOf(false) }
    var diagnosticReport by remember { mutableStateOf("") }
    val context = LocalContext.current
    LaunchedEffect(info, state.diagnostics) {
        if (info) diagnosticReport = withContext(Dispatchers.IO) {
            runCatching { connectionDiagnostics(context, state.diagnostics) }.getOrElse {
                "部分环境信息读取失败：${it.message}\n\n${state.diagnostics}"
            }
        }
    }
    var report by remember { mutableStateOf(false) }
    var transferCenter by rememberSaveable { mutableStateOf(false) }
    var reviewDownloadScope by rememberSaveable { mutableStateOf(false) }
    var selectionMenu by remember { mutableStateOf(false) }
    var deleteReport by remember { mutableStateOf(false) }
    var deletionPlan by remember { mutableStateOf<DeletionPlan?>(null) }
    var viewing by remember { mutableStateOf<Pair<List<CameraPhoto>, Int>?>(null) }
    var localOpen by rememberSaveable { mutableStateOf(false) }
    if (localOpen && state.page == CameraPage.PHOTOS) LocalPhotoGallery(state, ftpActive, scoring) { localOpen = false }
    val grid = rememberLazyGridState()
    val photoToolbar = rememberScrollState()
    val workspaceToolbar = rememberScrollState()
    val toolbarScroll = if (state.page == CameraPage.PHOTOS) photoToolbar else workspaceToolbar
    val selected = remember(state.photos, state.selected) { state.photos.filter { it.key in state.selected } }
    val planner = remember(state.photos) { DownloadPlanner(state.photos) }
    val downloadPlan = remember(selected, planner, state.rawJpegMode) { planner.plan(selected, state.rawJpegMode) }
    val orderIndex = remember { PhotoOrderIndex() }
    val sorted = remember(state.photos, sort) { orderIndex.update(state.photos, sort) }
    val baseVisible = remember(sorted, state.marked, category, card, day, query) {
        sorted.filter { p ->
            (when (category) { "照片" -> p.kind.isPhoto; "视频" -> p.kind.isVideo; "N-RAW" -> p.kind == PhotoKind.NEV;
                "RAW" -> p.kind == PhotoKind.RAW; "JPEG" -> p.kind == PhotoKind.JPEG; "已标记" -> p.importKey in state.marked;
                "其他" -> p.kind == PhotoKind.OTHER; else -> true }) &&
                (card == null || p.storageId == card) && (day == "所有日期" || date(p.sortTime, "yyyy-MM-dd") == day) &&
                p.name.contains(query, true)
        }
    }
    val scoreOptionsActive = scoring != null && (scoreFilter != ScoreFilter.ALL || scoreOrder != ScoreOrder.ORIGINAL)
    val scoreView by produceState(ScoreGalleryView(baseVisible, baseVisible, -1, ScoreFilter.ALL, ScoreOrder.ORIGINAL),
        baseVisible, scoreOptionsActive, scoreFilter, scoreOrder, scoreRevision) {
        val snapshot = scoring?.snapshot().orEmpty()
        value = if (!scoreOptionsActive) ScoreGalleryView(baseVisible, baseVisible, scoreRevision, scoreFilter, scoreOrder) else withContext(Dispatchers.Default) {
            ScoreGalleryView(if (scoreOptionsActive) applyScoreOptions(baseVisible, snapshot, scoreFilter, scoreOrder) else baseVisible,
                baseVisible, scoreRevision, scoreFilter, scoreOrder)
        }
    }
    val scoreViewBusy = scoreOptionsActive && (scoreView.source !== baseVisible || scoreView.revision != scoreRevision ||
        scoreView.filter != scoreFilter || scoreView.order != scoreOrder)
    val visible = if (scoreOptionsActive) scoreView.files else baseVisible
    val selectionMode = selectionModeRequested || state.selected.isNotEmpty()
    val visibleKeys = remember(visible) { visible.asSequence().map { it.key }.toSet() }
    val visibleSelection = remember(selected, visibleKeys) { selected.filter { it.key in visibleKeys } }
    val hiddenSelections = selected.size - visibleSelection.size
    val queueAvailable = state.progress.running || state.pendingDownloadCount > 0 || state.progress.totalFiles > 0 ||
        state.progress.stopped || state.progress.saved + state.progress.skipped + state.progress.failed > 0
    fun applyGallerySelection(keys: Set<String>) {
        if (onSelectionChange != null) onSelectionChange(keys) else {
            state.photos.filter { (it.key in keys) != (it.key in state.selected) }.forEach(onToggle)
        }
    }
    val navBlock = when {
        state.progress.running -> "下载进行中，请等当前任务结束再切换页面。"
        state.deletion.running -> "相机正在处理删除，请等任务结束再切换页面。"
        state.switchingPage -> "正在切换相机工作状态，请稍候。"
        else -> null
    }
    val firstLoadNeeded = onLoadPhotos != null && !state.photoLoadConfigured && !state.photosCurrent &&
        state.photos.isEmpty() && !state.scanning
    fun endSelection() {
        if (!state.busy) { selectionModeRequested = false; onClearSelection() }
    }
    fun navigate(page: CameraPage) {
        val current = navigationState
        if (page == current.page) return
        if (navBlock != null) { tabNotice = true; return }
        if (current.page == CameraPage.PHOTOS && visible.isNotEmpty()) {
            galleryIndex = grid.firstVisibleItemIndex
            galleryAnchor = visible.getOrNull(galleryIndex)?.key
            galleryOffset = grid.firstVisibleItemScrollOffset
            restoreGallery = true
        }
        onPageChange(page)
    }
    fun openFtpWorkspace() {
        if (navBlock != null || state.connecting) { tabNotice = true; return }
        onFtp?.invoke()
    }
    LaunchedEffect(category, card, day, query, sortName) { if (!restoreGallery) grid.scrollToItem(0) }
    LaunchedEffect(state.page, state.photosCurrent, visible, restoreGallery) {
        if (restoreGallery && state.page == CameraPage.PHOTOS && state.photosCurrent && visible.isNotEmpty()) {
            val same = visible.indexOfFirst { it.key == galleryAnchor }
            grid.scrollToItem(if (same >= 0) same else galleryIndex.coerceIn(0, visible.lastIndex), galleryOffset)
            restoreGallery = false
        }
    }
    LaunchedEffect(navBlock, state.connecting) { if (navBlock == null && !state.connecting) tabNotice = false }
    val selectionGesture = Modifier.dragSelect(grid, visible, state.selected, !state.busy && !scoreViewBusy, ::applyGallerySelection)
    // One transition coordinates every chrome element. Keep the grid instance and its scroll state.
    val chrome = updateTransition(collapsed, label = "photo-chrome")
    val bottomNav = updateTransition(immersiveGallery, label = "photo-tab-visibility")
    LaunchedEffect(scoring) {
        if (scoring != null) snapshotFlow { grid.isScrollInProgress || chrome.isRunning }
            .distinctUntilChanged().collect { scoring.setInteractionBusy(it) }
    }
    DisposableEffect(scoring) { onDispose { scoring?.setInteractionBusy(false) } }
    val immersive = state.connected && immersiveGallery && chrome.currentState && chrome.targetState &&
        bottomNav.currentState && bottomNav.targetState || viewing != null || state.remote.open
    LaunchedEffect(immersive) { onImmersiveChange(immersive) }
    DisposableEffect(Unit) { onDispose { onImmersiveChange(false) } }
    LaunchedEffect(state.cameraName) {
        card = null; day = "所有日期"
        if (!state.connected) {
            collapsed = false; immersiveGallery = false; viewing = null
            selectionModeRequested = false; restoreGallery = false
            galleryAnchor = null; galleryIndex = 0; galleryOffset = 0
        }
    }
    LaunchedEffect(state.photos, state.connected, state.scanning) {
        val old = viewing ?: return@LaunchedEffect
        if (!state.connected || state.scanning) { viewing = null; return@LaunchedEffect }
        val keys = state.photos.map { it.key }.toSet()
        val remaining = old.first.filter { it.key in keys }
        if (remaining != old.first) {
            val currentKey = old.first.getOrNull(old.second)?.key
            val next = remaining.indexOfFirst { it.key == currentKey }.takeIf { it >= 0 }
                ?: old.second.coerceAtMost((remaining.size - 1).coerceAtLeast(0))
            viewing = remaining.takeIf { it.isNotEmpty() }?.let { it to next }
        }
    }
    LaunchedEffect(state.page) {
        collapsed = false; immersiveGallery = false; viewing = null; deletionPlan = null
        if (state.page != CameraPage.PHOTOS) workspaceToolbar.scrollTo(0)
    }
    // Compose Dialog/Remote children consume their own Back before this root handler.
    BackHandler(enabled = viewing == null && (state.page != CameraPage.HOME || state.connecting)) {
        when {
            state.remote.open -> navigate(CameraPage.HOME)
            collapsed -> { collapsed = false; immersiveGallery = false }
            state.page == CameraPage.PHOTOS && selectionMode && !state.busy -> endSelection()
            state.page == CameraPage.PHOTOS && advancedFilters -> advancedFilters = false
            state.page != CameraPage.HOME -> navigate(CameraPage.HOME)
            state.connecting && !state.cancellingConnection -> onCancelConnection()
        }
    }
    val threshold = with(LocalDensity.current) { 32.dp.toPx() }
    var upward by remember { mutableFloatStateOf(0f) }
    var downward by remember { mutableFloatStateOf(0f) }
    val scrolling = remember(state.connected, threshold) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!state.connected || source != NestedScrollSource.UserInput) return Offset.Zero
                if (available.y < 0 && !collapsed) {
                    upward += -available.y; downward = 0f
                    if (upward >= threshold) { collapsed = true; upward = 0f; return Offset(0f, available.y) }
                }
                if (available.y > 0 && collapsed && grid.firstVisibleItemIndex == 0 && grid.firstVisibleItemScrollOffset == 0) {
                    downward += available.y; upward = 0f
                    if (downward >= threshold) { collapsed = false; immersiveGallery = false; downward = 0f; return Offset(0f, available.y) }
                }
                return Offset.Zero
            }
        }
    }
    val studioPalette = LocalStudioPalette.current
    val chromeColors = studioPalette.colors
    val navigationHeight = studioNavigationHeight()
    val hasDock = state.page == CameraPage.PHOTOS && (selected.isNotEmpty() || state.progress.running || state.deletion.running)
    var dockMeasuredHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        val density = LocalDensity.current
        val direction = androidx.compose.ui.platform.LocalLayoutDirection.current
        val separateHeader = maxWidth < 350.dp || density.fontScale > 1.35f ||
            (state.page == CameraPage.HOME && !state.connected && onProfileConnect != null &&
                LocalStudioOpenSettings.current != null && maxWidth < 460.dp)
        // Visibility-independent insets prevent a second relayout when Android hides the bars.
        val safe = WindowInsets.systemBarsIgnoringVisibility.union(WindowInsets.displayCutout)
        val cutout = WindowInsets.displayCutout
        val expandedTop = with(density) { safe.getTop(this).toDp() }
        val expandedBottom = with(density) { (safe.getBottom(this) - WindowInsets.ime.getBottom(this)).coerceAtLeast(0).toDp() }
        val expandedLeft = with(density) { safe.getLeft(this,direction).toDp() }
        val expandedRight = with(density) { safe.getRight(this,direction).toDp() }
        val cutoutTop = with(density) { cutout.getTop(this).toDp() }
        val cutoutLeft = with(density) { cutout.getLeft(this,direction).toDp() }
        val cutoutRight = with(density) { cutout.getRight(this,direction).toDp() }
        val topInset by chrome.animateDp({ tween(280,easing=FastOutSlowInEasing) }, label="top-inset") { if (it) 0.dp else expandedTop }
        val bottomInset by chrome.animateDp({ tween(280,easing=FastOutSlowInEasing) }, label="bottom-inset") { if (it && immersiveGallery) 0.dp else expandedBottom }
        val leftInset by chrome.animateDp({ tween(280,easing=FastOutSlowInEasing) }, label="left-inset") { if (it) cutoutLeft else expandedLeft }
        val rightInset by chrome.animateDp({ tween(280,easing=FastOutSlowInEasing) }, label="right-inset") { if (it) cutoutRight else expandedRight }
        val gridTop by chrome.animateDp({ tween(280,easing=FastOutSlowInEasing) },label="grid-top") { if (it) 48.dp+cutoutTop else 2.dp }
        val dockBottom by chrome.animateDp({ tween(280,easing=FastOutSlowInEasing) },label="dock-bottom") { if (it && immersiveGallery) 0.dp else navigationHeight + 4.dp + expandedBottom }
        val restoreTop by chrome.animateDp({ tween(280,easing=FastOutSlowInEasing) },label="restore-top") { if (it) cutoutTop+8.dp else expandedTop+8.dp }
        val toolbarHeight = (maxHeight-expandedTop-expandedBottom).coerceAtLeast(0.dp) * .62f
        if (state.remote.open) RemoteCameraContent(state.remote, state.remoteCapabilities, onRemoteAction,
            onClose = { navigate(CameraPage.HOME) }, onBrowsePhotos = { navigate(CameraPage.PHOTOS) }, onStop = onCloseRemote)
        else {
            Column(Modifier.fillMaxSize().absolutePadding(left=leftInset,top=topInset,right=rightInset,bottom=bottomInset)) {
                chrome.AnimatedVisibility(visible = { !it },
                    enter = expandVertically(expandFrom=Alignment.Top,animationSpec=tween(280,easing=FastOutSlowInEasing)) +
                        slideInVertically(tween(280,easing=FastOutSlowInEasing)) { -it } + fadeIn(tween(220)),
                    exit = shrinkVertically(shrinkTowards=Alignment.Top,animationSpec=tween(280,easing=FastOutSlowInEasing)) +
                        slideOutVertically(tween(280,easing=FastOutSlowInEasing)) { -it } + fadeOut(tween(280,easing=LinearEasing)),
                    modifier = Modifier.testTag("browser-toolbar-transition")) {
                Column(Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().heightIn(max = toolbarHeight)
                    .verticalScroll(toolbarScroll).padding(horizontal = 18.dp).testTag("browser-tools")) {
                    val headerActions: @Composable () -> Unit = {
                        val openSettings = LocalStudioOpenSettings.current
                        if (state.page == CameraPage.HOME && openSettings != null) TextButton(
                            onClick = openSettings, modifier = Modifier.testTag("studio-settings")) { Text("设置") }
                        if (state.connected && state.page == CameraPage.PHOTOS) {
                            TextButton(onClick = { collapsed = true; immersiveGallery = true }) { Text("全屏浏览", fontSize = 12.sp) }
                        }
                        if (state.page != CameraPage.HOME) TextButton(onClick = { navigate(CameraPage.HOME) },
                            enabled = !state.switchingPage && !state.progress.running && !state.deletion.running) { Text("首页", fontSize = 12.sp) }
                        if (!state.connected) TextButton(onClick = { wifi = true }, enabled = !state.busy && !ftpActive) { Text("Wi-Fi 连接", fontSize = 12.sp) }
                        if (!state.connected && onProfileConnect != null) TextButton(onClick = { usbExpanded = !usbExpanded }) { Text("USB", fontSize = 12.sp) }
                        if (!state.connected) TextButton(onClick = { info = true }) { Text("诊断", fontSize = 12.sp) }
                    }
                    val screenTitle = if (state.page == CameraPage.HOME) "Z8 Transfer" else state.page.label
                    if (separateHeader) {
                        Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)) {
                            StudioScreenTitle(screenTitle)
                            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { headerActions() }
                        }
                    } else Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        StudioScreenTitle(screenTitle, Modifier.weight(1f))
                        headerActions()
                    }
                    if (state.page == CameraPage.PHOTOS) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("相机照片", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        LocalStudioOpenSettings.current?.let { open -> TextButton(onClick = open, modifier = Modifier.testTag("gallery-settings")) { Text("设置") } }
                        OutlinedButton(onClick = { localOpen = true }, modifier = Modifier.testTag("open-local-gallery")) { Text("本地照片") }
                    }
                    Surface(color = chromeColors.surfaceContainerHigh, shape = MaterialTheme.shapes.large, contentColor = chromeColors.onSurface,
                        border = BorderStroke(1.dp, chromeColors.outlineVariant),
                        modifier = Modifier.fillMaxWidth().testTag("camera-connection-card")) {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(state.cameraName ?: "相机未连接", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(if (state.connected) "● ${state.connectionLabel} 已连接 · 照片与视频" else state.savedWifiProfile?.let { "上次 Wi-Fi · ${it.ssid}" } ?: "支持相机 Wi-Fi 与 USB 直连", color = chromeColors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(onClick = if (!state.connected) ::connectPreferred
                                else if (state.page == CameraPage.PHOTOS) { { if (firstLoadNeeded) loadDialog = true else onRefresh() } }
                                else onDisconnect,
                                enabled = !state.busy && !ftpActive,
                                colors = ButtonDefaults.buttonColors(containerColor = chromeColors.primary, contentColor = chromeColors.onPrimary),
                                contentPadding = PaddingValues(horizontal = 12.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                                Text(if (state.cancellingConnection) "取消中…" else if (state.connecting) "连接中…" else if (!state.connected) "连接相机" else if (state.page == CameraPage.PHOTOS) (if (firstLoadNeeded) "加载照片" else "刷新") else "断开", style = MaterialTheme.typography.labelLarge)
                            }
                            if (state.connected) {
                                var menu by remember { mutableStateOf(false) }
                                Box {
                                    TextButton(onClick = { menu = true },
                                        modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                                            .semantics { contentDescription = "相机操作与记录" },
                                        contentPadding = PaddingValues(0.dp)) { Text("⋯", color = chromeColors.primary, fontSize = 24.sp) }
                                    DropdownMenu(menu, { menu = false }) {
                                        DropdownMenuItem(text = { Text("连接信息") }, onClick = { menu = false; info = true })
                                        DropdownMenuItem(text = { Text("下载结果") }, onClick = { menu = false; report = true })
                                        DropdownMenuItem(text = { Text("删除结果") }, onClick = { menu = false; deleteReport = true })
                                        DropdownMenuItem(text = { Text("Wi-Fi 连接设置") }, enabled = !state.busy,
                                            onClick = { menu = false; wifi = true })
                                        DropdownMenuItem(text = { Text("断开相机") }, enabled = !state.busy, onClick = { menu = false; onDisconnect() })
                                    }
                                }
                            }
                        }
                    }
                    if (!state.connected && (onProfileConnect == null || usbExpanded)) {
                        var usbOptions by remember { mutableStateOf(false) }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            if (onProfileConnect != null) TextButton(onClick = onConnect, enabled = !state.busy) { Text("USB 连接") }
                            Text("有线连接方式", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                            Box {
                                TextButton(onClick = { usbOptions = true }, enabled = !state.busy, modifier = Modifier.testTag("usb-mode-selector")) {
                                    Text("${state.usbMode.label} ▾", fontSize = 12.sp)
                                }
                                DropdownMenu(usbOptions, { usbOptions = false }) {
                                    UsbConnectionMode.entries.forEach { mode ->
                                        DropdownMenuItem(text = { Text(mode.label) }, enabled = !state.busy,
                                            onClick = { usbOptions = false; onUsbModeChange(mode) })
                                    }
                                }
                            }
                        }
                        Text(if (state.usbMode == UsbConnectionMode.SYSTEM_MTP) "兼容性优先；大于等于 4 GiB 的文件暂不支持此模式" else
                            "实验连接；若发送失败，请拔线重连并切回系统 MTP", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (state.page == CameraPage.HOME && !state.connected) StudioTips("connection", StudioTip.CONNECTION)
                    if (state.page == CameraPage.PHOTOS && state.connected) StudioTips(
                        "photos", StudioTip.SELECTION, StudioTip.FILTER, StudioTip.DOWNLOAD, showSummary = false,
                    )
                    if (queueAvailable && state.page != CameraPage.REMOTE) TransferCenterEntry(
                        state = state, onOpen = { transferCenter = true }, modifier = Modifier.padding(top = 8.dp),
                    )
                    if (state.connected && state.page == CameraPage.PHOTOS && !firstLoadNeeded) {
                        if (onLoadPhotos != null) TextButton(onClick = { loadDialog = true },
                            enabled = !state.switchingPage && !state.stoppingScan && !state.progress.running && !state.deletion.running,
                            modifier = Modifier.testTag("photo-load-options")) { Text("加载范围 · ${state.photoLoad.label}", fontSize = 12.sp) }
                        PhotoBrowserControls(
                            visibleCount = visible.size, totalCount = state.photos.size,
                            columns = columns, category = category, advancedFilters = advancedFilters,
                            cards = cards, card = card, days = days, day = day, query = query,
                            allowSelection = !state.busy && !scoreViewBusy && visible.isNotEmpty(),
                            allSelected = visible.isNotEmpty() && visible.all { it.key in state.selected },
                            selectionMode = selectionMode,
                            canToggleSelection = !state.busy && (visible.isNotEmpty() || selectionMode),
                            onSelectionMode = { if (selectionMode) endSelection() else selectionModeRequested = true },
                            onColumns = { columns = it }, onSort = { sortName = it.name },
                            onCategory = { category = it }, onToggleFilters = { advancedFilters = !advancedFilters },
                            onCard = { card = it }, onDay = { day = it }, onQuery = { query = it },
                            onSelectAll = { onSelectVisible(visible) },
                            onResetSearch = { card = null; day = "所有日期"; query = "" },
                            onPhotoScoring = onEnableScoring?.let { enable -> ({ enable(); scoringSheet = true }) },
                        )
                        if (scoring != null) PhotoScoringStatus(scoring)
                        if (scoreViewBusy) Text("正在更新评分筛选与排序…", style = MaterialTheme.typography.labelSmall)
                        if (state.scanning) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text("已检查 ${state.examined} 项 · 已找到 ${state.photos.size} 个文件", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (onPauseScan != null) TextButton(onClick = onPauseScan, enabled = !state.stoppingScan,
                                modifier = Modifier.testTag("pause-photo-load")) {
                                Text(if (state.stoppingScan) "正在结束当前读取…" else "使用已加载文件（${state.photos.size}）", fontSize = 12.sp)
                            }
                        } else if (state.scanPaused) {
                            Text("已停止继续加载 · 当前 ${state.photos.size} 个文件可选择下载", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (state.scanPaused || state.photoLoadConfigured && state.photoLoad != PhotoLoadOptions()) {
                            Text("下载与 RAW/JPEG 配对仅使用当前已加载的文件。", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (state.error != null) ErrorNotice(state.error, onDismissError)
                if (ftpActive) TextButton(onClick = { onFtp?.invoke() }, modifier = Modifier.fillMaxWidth()) {
                    Text("FTP 收片正在运行 · 查看收片状态")
                }
                }
                }
                if (!state.connected && state.page != CameraPage.REMOTE && state.canReconnect && !state.connecting) {
                    OutlinedButton(onClick = onReconnect, enabled = !state.busy && !ftpActive,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp).testTag("reconnect")) {
                        Text("重新连接相机")
                    }
                }
                if (state.connecting) ConnectionWorkflowStatus(state, onCancelConnection, Modifier.fillMaxWidth())
                if (tabNotice) Text(navBlock ?: "请先完成或取消连接，再进入 FTP 收片。",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 18.dp)
                        .testTag("navigation-block-reason").semantics { liveRegion = LiveRegionMode.Polite })
                if (state.page == CameraPage.PHOTOS && !state.progress.running && state.progress.failed > 0) {
                    GalleryTransferResult(state.progress,
                        if (state.connected && state.storageReady && !state.busy) ({ onDownload(true) }) else null,
                        onDetails = { report = true }, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
                }
                if (!state.connected && state.page == CameraPage.REMOTE) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp)
                        .testTag("remote-connection"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("连接相机以开始遥控", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        Text(when {
                            ftpActive -> "请先停止 FTP 收片，再连接遥控相机。"
                            state.connecting -> "连接成功后将自动进入实时取景。"
                            state.savedWifiProfile != null -> "已保存 ${state.savedWifiProfile.ssid}，可重新连接或编辑连接配置。"
                            state.canReconnect -> "连接已断开，可重试上次连接或配置相机 Wi-Fi。"
                            else -> "配置相机 Wi-Fi 后即可连接并开始实时取景。"
                        }, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                        if (state.canReconnect || state.savedWifiProfile != null && onProfileConnect != null) {
                            Button(onClick = {
                                if (state.canReconnect) onReconnect() else state.savedWifiProfile?.let { onProfileConnect?.invoke(it) }
                            }, enabled = !state.busy && !ftpActive, modifier = Modifier.testTag("remote-retry-connection")) {
                                Text(if (state.connecting) "连接中…" else "重新连接相机")
                            }
                        }
                        OutlinedButton(onClick = { wifi = true }, enabled = !state.busy && !ftpActive,
                            modifier = Modifier.testTag("remote-configure-connection")) {
                            Text(if (state.savedWifiProfile == null) "配置相机 Wi-Fi" else "编辑连接配置")
                        }
                    }
                } else if (state.page == CameraPage.PHOTOS && (!state.connected || firstLoadNeeded)) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp)
                        .testTag("photo-entry"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (state.connected) "准备读取相机文件" else "连接相机查看相机照片",
                            style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                        Text(when {
                            ftpActive -> "请先停止 FTP 收片，再连接相机。"
                            state.connected -> "先选日期、格式或存储卡，避免每次扫描整张卡。"
                            state.connecting -> "相机连接中。连接后可以设置读取范围。"
                            else -> "这里只浏览相机里的原文件。连接不会删除照片。"
                        }, style = MaterialTheme.typography.bodyMedium, color = chromeColors.onSurfaceVariant)
                        if (state.connected) Button(onClick = { loadDialog = true }, enabled = !state.switchingPage,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("photo-first-load")) { Text("选择加载范围") }
                        else Button(onClick = ::connectPreferred, enabled = !state.busy && !ftpActive,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("photo-connect-camera")) { Text("连接相机") }
                    }
                } else if (state.page == CameraPage.HOME) {
                    HomeWorkspace(state.connected, state.page, state.savedWifiProfile, state.connecting, Modifier.weight(1f),
                        ::navigate, { wifi = true }, onFtp?.let { ::openFtpWorkspace },
                        openUsb = if (onProfileConnect != null) ({ onConnect() }) else null,
                        onTransferCenter = { transferCenter = true }, hasTransferActivity = queueAvailable,
                        connectionsEnabled = !state.busy && !ftpActive)
                } else if (state.page != CameraPage.PHOTOS) {
                    Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(if (state.page == CameraPage.REMOTE) {
                            if (state.remotePaused) "取景已暂停" else "准备开始遥控"
                        } else "相机已连接，选择功能", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        if (state.switchingPage) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                            Text("正在进入${state.page.label}…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else if (state.page == CameraPage.REMOTE) {
                            Text(if (state.remotePaused) "离开应用时已暂停遥控，点击继续恢复取景。" else if (state.remoteCapabilities.available) "直接开启实时取景和拍照，无需读取存储卡照片。" else state.remoteUnavailableReason,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                            Button(onClick = onOpenRemote, enabled = state.remoteCapabilities.available && !state.busy,
                                modifier = Modifier.testTag("start-remote")) { Text(if (state.remotePaused) "继续遥控拍摄" else "开始遥控拍摄") }

                        }
                    }
                } else if (visible.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(scrolling), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (state.scanning) "正在读取相机文件…" else "没有符合条件的文件", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!state.scanning) TextButton(onClick = {
                                if (onLoadPhotos != null && state.photoLoad != PhotoLoadOptions() &&
                                    category == "全部" && card == null && day == "所有日期" && query.isBlank()) onLoadPhotos(PhotoLoadOptions())
                                category = "全部"; card = null; day = "所有日期"; query = ""
                            }) { Text("查看全部文件") }
                        }
                    }
                } else Box(Modifier.weight(1f).fillMaxWidth()) {
                    LazyVerticalGrid(GridCells.Fixed(columns), state = grid,
                        modifier = Modifier.fillMaxSize().nestedScroll(scrolling).then(selectionGesture).testTag("file-grid"),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp,
                            top = gridTop,
                            bottom = if (hasDock && dockMeasuredHeight > 0) with(density) { dockMeasuredHeight.toDp() } + 20.dp
                                else if (hasDock) 152.dp else 16.dp)) {
                        items(visible, key = { it.key }) { file ->
                            FileTile(file, file.key in state.selected, file.key in state.downloaded, state.busy,
                                state.scanning || state.progress.running || state.deletion.running || grid.isScrollInProgress || chrome.isRunning, thumbnail,
                                onSelect = { onToggle(file) }, onPreview = { viewing = visible to visible.indexOf(file) },
                                selectionMode = selectionMode, compact = columns >= 4, marked = file.importKey in state.marked, cachedThumbnail = cachedThumbnail,
                                score = scoring?.score(file))
                        }
                    }
                    if (visible.size > columns && (grid.canScrollBackward || grid.canScrollForward)) {
                        GridPageHandle(grid, visible.size, columns)
                    }
                }
                bottomNav.AnimatedVisibility(visible = { !it },
                    enter = expandVertically(expandFrom = Alignment.Bottom, animationSpec = tween(280, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(280, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(220)),
                    exit = shrinkVertically(shrinkTowards = Alignment.Bottom, animationSpec = tween(280, easing = FastOutSlowInEasing)) +
                        slideOutVertically(tween(280, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(280, easing = LinearEasing))) {
                    AppNavigation(state.page, ::navigate)
                }
            }
            chrome.AnimatedVisibility(visible = { it }, enter = fadeIn(tween(160,120)), exit = fadeOut(tween(100)),
                modifier = Modifier.align(Alignment.TopEnd)) {
            Surface(color = chromeColors.surfaceContainerHigh, contentColor = chromeColors.onSurface,
                border = BorderStroke(1.dp, chromeColors.outline), shape = RoundedCornerShape(30.dp),
                modifier = Modifier.padding(top=restoreTop,end=cutoutRight+8.dp)) {
                TextButton(onClick = { collapsed = false; immersiveGallery = false }, modifier = Modifier.heightIn(min = 48.dp)) { Text("展开工具栏") }
            }
            }
            if (hasDock) Surface(color = chromeColors.surfaceContainerHigh, contentColor = chromeColors.onSurface, shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape = MaterialTheme.shapes.large,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom=dockBottom)
                    .padding(start=cutoutLeft,end=cutoutRight).padding(10.dp)
                    .heightIn(max = maxHeight * .54f).onSizeChanged { dockMeasuredHeight = it.height }
                    .testTag("selection-dock")) {
                Column(Modifier.padding(horizontal = 13.dp, vertical = 9.dp)) {
                    when {
                        state.deletion.running -> {
                            Text("正在删除相机文件 ${state.deletion.outcomes.size}/${state.deletion.total}", fontSize = 12.sp)
                            Text(state.deletion.currentName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = onStop) { Text("完成当前项后停止后续删除") }
                        }
                        state.progress.running -> {
                            Box(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                                TransferWorkflowStatus(state.progress)
                            }
                            TextButton(onClick = onStop, enabled = !state.progress.stopRequested) { Text(if (state.progress.stopRequested) "正在停止后续…" else "完成当前文件后停止") }
                        }
                        else -> {
                            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("已选 ${selected.size} 个文件", fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
                                    TextButton(onClick = onClearSelection, enabled = !state.busy, contentPadding = PaddingValues(0.dp)) { Text("清空", fontSize = 11.sp) }
                                    Text(selectionSize(downloadPlan.files), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (hiddenSelections > 0) Text(
                                    "当前显示 ${visibleSelection.size} 项 · 另选 ${hiddenSelections} 项不在此筛选中",
                                    style = MaterialTheme.typography.bodySmall, color = chromeColors.onSurfaceVariant,
                                    modifier = Modifier.testTag("gallery-hidden-selection"))
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) {
                                    TextButton(onClick = onMarkSelected, enabled = !state.busy, modifier = Modifier.testTag("mark-selected")) {
                                        Text(if (selected.all { it.importKey in state.marked }) "取消标记" else "标记选片", fontSize = 12.sp)
                                    }
                                    FilterMenu(state.rawJpegMode.label, RawJpegMode.entries.map { it to it.label }, onRawJpegModeChange)
                                    TextButton(onClick = { viewing = selected.toList() to 0 }, enabled = selected.isNotEmpty() && !state.busy,
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-preview-selected")) {
                                        Text("预览选中", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                                if (state.rawJpegMode != RawJpegMode.SELECTED) Text(
                                    "按同卡同目录配对 · 下载 ${downloadPlan.files.size} 个文件" +
                                        if (downloadPlan.unmatchedPhotos > 0) " · ${downloadPlan.unmatchedPhotos} 项无对应格式" else "",
                                    fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (collapsed) TextButton(onClick = ::endSelection, enabled = !state.busy,
                                    modifier = Modifier.heightIn(min = 48.dp)) { Text("退出选片") }
                                if (!state.supportsDeletion) Text(state.deletionUnavailableReason, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically) {
                                Button(onClick = { if (hiddenSelections == 0) onDownload(false) else reviewDownloadScope = true },
                                    enabled = state.connected && !state.busy && state.storageReady && downloadPlan.files.isNotEmpty(),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("gallery-download-primary")) {
                                    Text("下载 ${downloadPlan.files.size} 个原文件", style = MaterialTheme.typography.labelLarge)
                                }
                                Box {
                                    OutlinedButton(onClick = { selectionMenu = true }, enabled = !state.busy,
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-selection-more")
                                            .semantics { contentDescription = "更多选片操作" }) { Text("更多") }
                                    DropdownMenu(selectionMenu, { selectionMenu = false }) {
                                        DropdownMenuItem(
                                            text = { Text("删除相机文件", color = if (state.supportsDeletion) chromeColors.error else chromeColors.onSurfaceVariant) },
                                            onClick = {
                                                selectionMenu = false
                                                selected.firstOrNull()?.let { deletionPlan = DeletionPlan(it.sessionId, selected.toList()) }
                                            },
                                            enabled = state.connected && !state.busy && state.supportsDeletion && selected.isNotEmpty(),
                                            modifier = Modifier.testTag("gallery-delete-selection"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (loadDialog && onLoadPhotos != null) PhotoLoadDialog(
        if (state.photoLoadConfigured) state.photoLoad else PhotoLoadOptions(period = PhotoLoadPeriod.TODAY), cards,
        !state.switchingPage && !state.stoppingScan && !state.progress.running && !state.deletion.running,
        onApply = { options ->
            loadDialog = false
            if (options != state.photoLoad || !state.photoLoadConfigured) {
                category = "全部"; card = null; day = "所有日期"; query = ""
                selectionModeRequested = false
                restoreGallery = false
            }
            onLoadPhotos(options)
        }, onDismiss = { loadDialog = false })
    if (scoringSheet && scoring != null) PhotoScoringSheet(scoring,
        scopeFiles = if (selected.isNotEmpty()) visibleSelection else visible, all = state.photos,
        selectionScope = selected.isNotEmpty(), enabled = !state.busy && !scoreViewBusy,
        filter = scoreFilter, order = scoreOrder,
        onFilter = { scoreFilterName = it.name }, onOrder = { scoreOrderName = it.name }, onDismiss = { scoringSheet = false })
    if (wifi) WifiConnectionDialog(!state.busy, state.savedWifiProfile?.endpoint ?: wifiEndpoint, onWifiSettings,
        onConnect = { endpoint -> wifi = false; onWifiConnect(endpoint) }, onDismiss = { wifi = false }, initialProfile = state.savedWifiProfile, onForget = onForgetProfile,
        onProfileConnect = onProfileConnect?.let { connect -> { profile -> wifi = false; connect(profile) } })
    if (transferCenter) TransferCenterDialog(
        state = state, onClose = { transferCenter = false }, onStop = onStop,
        onResume = onResumeDownloads, onRetry = { onDownload(true) },
        onResults = { transferCenter = false; report = true },
        onOpenPhotos = { transferCenter = false; if (state.page != CameraPage.PHOTOS) navigate(CameraPage.PHOTOS) },
    )
    if (reviewDownloadScope && hiddenSelections > 0) DownloadScopeDialog(
        visibleCount = visibleSelection.size, hiddenCount = hiddenSelections, plannedCount = downloadPlan.files.size,
        canDownload = state.connected && !state.busy && state.storageReady && downloadPlan.files.isNotEmpty(),
        onDownloadAll = { reviewDownloadScope = false; onDownload(false) },
        onKeepVisible = { reviewDownloadScope = false; applyGallerySelection(visibleSelection.map { it.key }.toSet()) },
        onClose = { reviewDownloadScope = false },
    )
    LaunchedEffect(hiddenSelections, state.page) {
        if (hiddenSelections == 0 || state.page != CameraPage.PHOTOS) reviewDownloadScope = false
    }
    if (info) BasicDialog("连接信息", diagnosticReport.ifBlank { "正在读取本机连接环境…" }) { info = false }
    if (report) ReportDialog(state.progress, { report = false }, if (state.connected && state.storageReady && !state.busy && state.progress.failed > 0) {
        { report = false; onDownload(true) }
    } else null)
    if (deleteReport) BasicDialog("相机删除结果", "已删除 ${state.deletion.deleted} · 未成功 ${state.deletion.failed}\n" +
        state.deletion.outcomes.joinToString("\n") { "${it.file.name}：${if (it.deleted) "已删除" else it.error}" }) { deleteReport = false }
    viewing?.let { (files, initial) ->
        val viewerKey = remember(files) { Any() }
        key(viewerKey) {
            FullMediaViewer(files, initial, state, thumbnail, preview, videoPreview, onToggle, { viewing = null },
                showFocus, { showFocus = it }, focusRegion,
                onDeleteFile = { file -> deletionPlan = DeletionPlan(file.sessionId, listOf(file)) },
                onCurrentIndex = { index -> viewing?.let { current -> if (current.first == files) viewing = files to index } },
                scoring = scoring, onScorePreview = onScorePreview)
        }
    }
    // Confirmation must be above the viewer dialog, including when deleting its current photo.
    deletionPlan?.let { plan ->
        DeleteConfirmation(plan, state.connected && !state.busy && state.supportsDeletion, { deletionPlan = null },
            onConfirm = { deletionPlan = null; onDelete(plan) },
            companions = companionJpegs(plan.files, state.photos), onConfirmFiles = { files ->
                deletionPlan = null; onDelete(DeletionPlan(plan.sessionId, files))
            })
    }

}

@Composable
private fun StudioScreenTitle(title: String, modifier: Modifier = Modifier) {
    Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier.semantics { heading() })
}

@Composable
private fun FileTile(file: CameraPhoto, selected: Boolean, downloaded: Boolean, busy: Boolean, paused: Boolean,
    thumbnail: suspend (CameraPhoto) -> Bitmap?, onSelect: () -> Unit, onPreview: () -> Unit, compact: Boolean = false,
    marked: Boolean = false, cachedThumbnail: (CameraPhoto) -> Bitmap? = { null }, selectionMode: Boolean = false,
    score: PhotoScore? = null) {
    var bitmap by remember(file.key) { mutableStateOf(cachedThumbnail(file)) }
    LaunchedEffect(file.key, paused) { if (!paused && bitmap == null) bitmap = thumbnail(file) }
    val selectionScale by androidx.compose.animation.core.animateFloatAsState(if (selected) .94f else 1f,
        label = "photo-selection")
    val shape = RoundedCornerShape(if (compact) 4.dp else 7.dp)
    val palette = LocalStudioPalette.current
    val matte = palette.camera
    val interaction = if (selectionMode) Modifier.toggleable(value = selected, enabled = !busy, role = Role.Checkbox,
        onValueChange = { onSelect() }).semantics {
        stateDescription = if (selected) "已选择" else "未选择"
        contentDescription = "选择 ${file.name}"
        if (!busy) customActions = listOf(CustomAccessibilityAction("预览此文件") { onPreview(); true })
    } else Modifier.clickable(onClickLabel = "预览 ${file.name}", onClick = onPreview).semantics {
        if (!busy) customActions = listOf(CustomAccessibilityAction("选择此文件") { onSelect(); true })
    }
    Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .then(interaction).testTag("photo-tile-${file.key}")) {
        bitmap?.let { Image(it.asImageBitmap(), file.name, Modifier.fillMaxSize()
            .graphicsLayer { scaleX = selectionScale; scaleY = selectionScale }, contentScale = ContentScale.Crop) }
            ?: Text(if (file.kind.isVideo) "▷" else "▧", fontSize = if (compact) 22.sp else 40.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.align(Alignment.Center))
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().background(matte.panel)
                .padding(start = if (compact) 4.dp else 8.dp, end = if (downloaded) 21.dp else 4.dp,
                    top = if (compact) 2.dp else 4.dp, bottom = if (compact) 2.dp else 4.dp),
        ) {
            Text(file.name, color = matte.onPanel, fontSize = if (compact) 9.sp else 12.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!compact) Text("${file.kind.label} · ${fileSize(file)}", fontSize = 11.sp, color = matte.muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected) Box(Modifier.fillMaxSize().border(2.dp, MaterialTheme.colorScheme.primary, shape))
        if (selectionMode || !compact) CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides if (compact) 0.dp else 48.dp) {
            Checkbox(selected, if (selectionMode) null else ({ onSelect() }), enabled = !busy,
                colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.primary, uncheckedColor = matte.onPanel,
                    checkmarkColor = MaterialTheme.colorScheme.onPrimary),
                modifier = Modifier.align(Alignment.TopEnd).size(if (compact) 28.dp else 48.dp)
                    .background(matte.panel, RoundedCornerShape(bottomStart = 8.dp))
                    .then(if (selectionMode) Modifier else Modifier.semantics { contentDescription = "选择 ${file.name}" }))
        }
        if (marked) Text("★", color = matte.accent, fontSize = if (compact) 13.sp else 20.sp,
            modifier = Modifier.align(Alignment.TopStart).padding(4.dp).background(matte.panel, RoundedCornerShape(6.dp))
                .padding(horizontal = 4.dp).semantics { contentDescription = "已标记 ${file.name}" })
        if (downloaded) Text("✓", color = palette.onSuccess, fontSize = 11.sp,
            modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp).background(palette.success, RoundedCornerShape(10.dp))
                .padding(horizontal = 4.dp).semantics { contentDescription = "已下载 ${file.name}" })
        if (score != null) Text("AI ${score.label}", color = matte.onPanel, fontSize = if (compact) 8.sp else 10.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(start = 4.dp, bottom = if (compact) 18.dp else 43.dp)
                .background(matte.panel, RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 2.dp)
                .testTag("photo-score-${file.key}").semantics { contentDescription = "${file.name} AI 美学 ${score.label} 分，${score.source.label}" })
    }
}

@Composable
private fun FullMediaViewer(files: List<CameraPhoto>, initial: Int, state: AppState,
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
                                    runCatching { videoPreview(file) }.onSuccess { videoPath = it }.onFailure { error = it.message }
                                    loading = false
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
            Row(Modifier.align(Alignment.TopCenter).fillMaxWidth().background(matte.panel).safeDrawingPadding().padding(8.dp),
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

@Composable private fun ErrorNotice(message: String, dismiss: () -> Unit) {
    var details by remember(message) { mutableStateOf(false) }
    Surface(color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer, shape = MaterialTheme.shapes.medium,
        modifier = Modifier.padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 12.dp)) {
            Text(message.lineSequence().first(), style = MaterialTheme.typography.bodySmall, maxLines = 2,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            TextButton(onClick = { details = true }) { Text("查看详情", fontSize = 11.sp) }
            TextButton(onClick = dismiss) { Text("关闭") }
        }
    }
    if (details) BasicDialog("错误详情", message) { details = false }
}

@Composable private fun BasicDialog(title: String, text: String, close: () -> Unit) {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    var copied by remember(text) { mutableStateOf(false) }
    AlertDialog(onDismissRequest = close, title = { Text(title) },
        text = { SelectionContainer { Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) { Text(text, fontSize = 13.sp) } } },
        confirmButton = { TextButton(onClick = close) { Text("关闭") } },
        dismissButton = { TextButton(onClick = { clipboard.setPrimaryClip(ClipData.newPlainText("Z8 Transfer 信息", text)); copied = true }) {
            Text(if (copied) "已复制" else "复制信息")
        } })
}

@Composable internal fun <T> FilterMenu(label: String, values: List<Pair<T, String>>, choose: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("$label ▾", maxLines = 1, fontSize = 11.sp) }
        DropdownMenu(open, { open = false }) { values.forEach { (key, text) -> DropdownMenuItem(text = { Text(text, fontSize = 12.sp) }, onClick = { open = false; choose(key) }) } }
    }
}

@Composable private fun ReportDialog(p: TransferProgress, close: () -> Unit, retry: (() -> Unit)?) {
    AlertDialog(onDismissRequest = close, title = { Text("下载结果") }, text = {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("成功 ${p.saved} · 已存在 ${p.skipped} · 失败 ${p.failed}", fontSize = 13.sp) }
            if (p.elapsedMillis > 0) item { Text("成功导入 ${bytes(p.copiedBytes)} · ${String.format(Locale.CHINA, "%.1f", p.elapsedMillis / 1000.0)} 秒\n平均 ${bytes((p.copiedBytes * 1000.0 / p.elapsedMillis).toLong())}/s", fontSize = 12.sp) }
            items(p.outcomes) { result ->
                Text(result.photo.name + "\n" + when (result.status) {
                    OutcomeStatus.SAVED -> if (result.sizeVerified) "已保存 · 大小校验通过" else "协议传输完成 · 相机未提供精确大小，未独立核对长度"
                    OutcomeStatus.SKIPPED -> "本地文件已存在"
                    OutcomeStatus.FAILED -> result.error ?: "下载失败"
                }, fontSize = 11.sp, color = if (result.status == OutcomeStatus.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }, confirmButton = { TextButton(onClick = close) { Text("关闭") } }, dismissButton = { if (retry != null) TextButton(onClick = retry) { Text("重试失败项") } })
}

private val dateFormatters = ConcurrentHashMap<String, DateTimeFormatter>()
private fun date(millis: Long, pattern: String): String = if (millis > 0) dateFormatters.getOrPut(pattern) {
    DateTimeFormatter.ofPattern(pattern, Locale.CHINA).withZone(ZoneId.systemDefault())
}.format(Instant.ofEpochMilli(millis)) else "时间未知"
private fun fileSize(file: CameraPhoto): String = if (file.size > 0) bytes(file.size) else "大小未知/≥4GiB"
private fun selectionSize(files: List<CameraPhoto>): String = bytes(files.filter { it.size > 0 }.sumOf { it.size }) +
    if (files.any { it.size <= 0 }) " + 未知大小文件" else ""
internal fun bytes(value: Long): String = when {
    value >= 1024L * 1024 * 1024 -> String.format(Locale.CHINA, "%.2f GiB", value / (1024.0 * 1024 * 1024))
    value >= 1024L * 1024 -> String.format(Locale.CHINA, "%.1f MiB", value / (1024.0 * 1024))
    value >= 1024 -> String.format(Locale.CHINA, "%.0f KiB", value / 1024.0)
    else -> "$value B"
}
