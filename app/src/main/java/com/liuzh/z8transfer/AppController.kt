package com.liuzh.z8transfer

import android.content.Context
import com.liuzh.z8transfer.ftp.FtpReceiverService
import androidx.core.content.edit
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import com.liuzh.z8transfer.core.NikonFocusMetadata
import com.liuzh.z8transfer.core.FocusRegion
import com.liuzh.z8transfer.core.FocusRequest
import com.liuzh.z8transfer.core.FocusRequestPhase
import com.liuzh.z8transfer.core.RemoteCapabilities
import com.liuzh.z8transfer.core.RemoteAction
import com.liuzh.z8transfer.core.RemoteSession
import com.liuzh.z8transfer.core.ParameterWriteQueue
import com.liuzh.z8transfer.core.ShootingGroup
import com.liuzh.z8transfer.core.CameraPage
import com.liuzh.z8transfer.core.ConnectionAttempt
import com.liuzh.z8transfer.core.WifiProfile
import com.liuzh.z8transfer.storage.WifiProfileStore
import com.liuzh.z8transfer.wifi.SavedWifiNetwork
import android.os.SystemClock
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.util.LruCache
import com.liuzh.z8transfer.core.mergePhotoBatch
import com.liuzh.z8transfer.storage.reservePreviewBudget
import com.liuzh.z8transfer.storage.DownloadQueue
import com.liuzh.z8transfer.core.CameraPhoto
import com.liuzh.z8transfer.core.CameraTransport
import com.liuzh.z8transfer.core.DeletionPlan
import com.liuzh.z8transfer.core.DeletionProgress
import com.liuzh.z8transfer.core.DeletionEngine
import com.liuzh.z8transfer.core.PhotoKind
import com.liuzh.z8transfer.core.PhotoLoadOptions
import com.liuzh.z8transfer.core.OriginalDestination
import com.liuzh.z8transfer.core.proxyFrom
import com.liuzh.z8transfer.core.stableHash
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import com.liuzh.z8transfer.core.OutcomeStatus
import com.liuzh.z8transfer.core.TransferEngine
import com.liuzh.z8transfer.core.TransferProgress
import com.liuzh.z8transfer.storage.MediaImportStore
import com.liuzh.z8transfer.storage.PhotoMarkStore
import com.liuzh.z8transfer.core.RawJpegMode
import com.liuzh.z8transfer.core.planDownload
import com.liuzh.z8transfer.usb.UsbMtpTransport
import com.liuzh.z8transfer.usb.UsbPtpTransport
import com.liuzh.z8transfer.usb.describeUsbConnection
import com.liuzh.z8transfer.core.openSelectedUsb
import com.liuzh.z8transfer.core.UsbConnectionMode
import com.liuzh.z8transfer.wifi.WifiPtpTransport
import com.liuzh.z8transfer.core.WifiEndpoint
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import com.liuzh.z8transfer.scoring.PhotoScoringController
import com.liuzh.z8transfer.scoring.ScoreImage
import com.liuzh.z8transfer.scoring.ScoreSource
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

data class AppState(
    val storageReady: Boolean = false,
    val pendingDownloadCount: Int = 0,
    val cameraName: String? = null,
    val diagnostics: String = "",
    val connecting: Boolean = false,
    val cancellingConnection: Boolean = false,
    val canReconnect: Boolean = false,
    val savedWifiProfile: WifiProfile? = null,
    val wifiProfileReady: Boolean = false,
    val autoConnectPaused: Boolean = false,
    val connectionMessage: String = "",
    val page: CameraPage = CameraPage.HOME,
    val switchingPage: Boolean = false,
    val photosCurrent: Boolean = false,
    val scanning: Boolean = false,
    val scanPaused: Boolean = false,
    val stoppingScan: Boolean = false,
    val photoLoad: PhotoLoadOptions = PhotoLoadOptions(),
    val photoLoadConfigured: Boolean = false,
    val examined: Int = 0,
    val photos: List<CameraPhoto> = emptyList(),
    val selected: Set<String> = emptySet(),
    val downloaded: Set<String> = emptySet(),
    val marked: Set<String> = emptySet(),
    val rawJpegMode: RawJpegMode = RawJpegMode.SELECTED,
    val progress: TransferProgress = TransferProgress(),
    val error: String? = null,
    val deletion: DeletionProgress = DeletionProgress(),
    val supportsDeletion: Boolean = false,
    val connectionLabel: String = "USB",
    val deletionUnavailableReason: String = "当前相机连接未声明支持删除",
    val remoteCapabilities: RemoteCapabilities = RemoteCapabilities(),
    val remoteUnavailableReason: String = "连接相机后检查遥控能力",
    val remote: RemoteUiState = RemoteUiState(),
    val remotePaused: Boolean = false,
    val remoteCleanupWarning: String? = null,
    val usbMode: UsbConnectionMode = UsbConnectionMode.SYSTEM_MTP,
) {
    val connected: Boolean get() = cameraName != null
    val busy: Boolean get() = connecting || switchingPage || scanning || progress.running || deletion.running || remote.open
}

class AppController(context: Context) {
    private val app = context.applicationContext
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(AppState())
    val state = mutableState.asStateFlow()
    private val mutableScoring = MutableStateFlow<PhotoScoringController?>(null)
    val photoScoring = mutableScoring.asStateFlow()
    private val scoringForeground = MutableStateFlow(true)
    private val scoringThermalPause = MutableStateFlow(false)
    private val manager = app.getSystemService(UsbManager::class.java)
    private val store = MediaImportStore(app)
    private val markStore = PhotoMarkStore(app)
    private val wifiProfileStore = WifiProfileStore(app)
    private val wifiProfileGate = Mutex()
    private val preferences = app.getSharedPreferences("download-preferences", Context.MODE_PRIVATE)
    private val engine = TransferEngine(store)
    private val downloadQueue = DownloadQueue(app)
    @Volatile private var transport: CameraTransport? = null
    private var requestedProfile: WifiProfile? = null
    private var sessionProfile: WifiProfile? = null
    private var connectIntent = 0L
    private var lastRecovery = -60_000L
    private var lastConnection: (suspend (ConnectionAttempt) -> CameraTransport)? = null
    private var connectionAttempt: ConnectionAttempt? = null
    private var connectionJob: Job? = null
    private val thumbnailSlots = Semaphore(2)
    private var scanJob: Job? = null
    private var downloadJob: Job? = null
    private var remoteJob: Job? = null
    @Volatile private var remoteSession: RemoteSession? = null
    private val remoteCaptured = AtomicBoolean(false)
    private val remoteActionGate = Any()
    private val parameterWrites = ParameterWriteQueue()
    private var startPageAfterWifi = false
    private var photoLoadRequested = false
    @Volatile private var foreground = true
    private var queued: List<CameraPhoto> = emptyList()
    private var queuedDeletion: DeletionPlan? = null
    private var cleanupJob: Job? = null
    private val remoteCloseGate = Mutex()
    private val previewGate = Mutex()
    @Volatile private var scanGeneration = 0
    private val stop = AtomicBoolean(false)
    private val thumbnailCache = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }
    private val previewCache = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    init {
        mutableState.update { it.copy(marked = markStore.read(), rawJpegMode = runCatching {
            RawJpegMode.valueOf(preferences.getString("raw-jpeg-mode", RawJpegMode.SELECTED.name).orEmpty())
        }.getOrDefault(RawJpegMode.SELECTED)) }
        scope.launch {
            try {
                wifiProfileGate.withLock {
                    val profile = withContext(Dispatchers.IO) { wifiProfileStore.read() }
                    mutableState.update { it.copy(savedWifiProfile = profile, wifiProfileReady = true) }
                }
            } catch (error: Exception) {
                mutableState.update { it.copy(wifiProfileReady = true, error = "保存的 Wi-Fi 配置无法读取，请重新保存") }
            }
        }
        scope.launch {
            runCatching { store.cleanupIncomplete() }.onFailure {
                showError("未完成副本清理失败：${it.message}。请关闭 App 后重试")
            }.onSuccess { mutableState.update { it.copy(storageReady = true, pendingDownloadCount = downloadQueue.count()) } }
        }
    }

    fun selectUsbMode(mode: UsbConnectionMode) {
        if (!state.value.busy && !state.value.connected) {
            lastConnection = null
            mutableState.update { it.copy(usbMode = mode, canReconnect = false) }
        }
    }

    private val connectionPolicies = com.liuzh.z8transfer.core.ConnectionPolicyStore(app)
    private var autoHandshake = false
    private var connectingUsb: Int? = null
    fun pauseActiveStartupConnection() { if (autoHandshake && state.value.connecting) cancelConnection() }

    fun connect(device: UsbDevice, automatic: Boolean = false) {
        startPageAfterWifi = false
        if (state.value.busy || FtpReceiverService.status.value.active) return
        connectingUsb = device.deviceId
        val mode = state.value.usbMode
        connectConfigured(automatic, { manager.hasPermission(device) && manager.deviceList.values.any { it.deviceId == device.deviceId && it.deviceName == device.deviceName } }) { attempt ->
            val opened = try { openSelectedUsb<CameraTransport>(mode,
                system = { UsbMtpTransport.open(manager, device, attempt) },
                standard = { UsbPtpTransport.open(manager, device, attempt) }) }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                throw java.io.IOException("USB 连接失败（${mode.label}）\n${error.message ?: error.javaClass.simpleName}\n" +
                    "本次只尝试所选连接方式，未自动切换驱动。\n\n${describeUsbConnection(device)}", error)
            }
            if (manager.deviceList.values.none { it.deviceName == device.deviceName && it.deviceId == device.deviceId }) {
                opened.close(); error("相机已断开，请重新连接")
            }
            opened
        }
    }

    fun connectWifi(endpoint: WifiEndpoint) {
        startPageAfterWifi = false
        pauseAutoConnection()
        connectCamera { attempt -> WifiPtpTransport.open(app, endpoint, attempt) }
    }

    suspend fun saveWifiProfile(profile: WifiProfile) = withContext(NonCancellable) {
        wifiProfileGate.withLock {
            withContext(Dispatchers.IO) { wifiProfileStore.save(profile) }
            mutableState.update { it.copy(savedWifiProfile = profile, wifiProfileReady = true) }
        }
    }

    fun forgetWifiProfile() {
        pauseActiveStartupConnection()
        scope.launch {
            try {
                wifiProfileGate.withLock {
                    withContext(Dispatchers.IO) { wifiProfileStore.clear() }
                    mutableState.update { it.copy(savedWifiProfile = null, autoConnectPaused = true) }
                }
            } catch (error: Exception) { showError("删除配置失败：${error.message}") }
        }
    }

    fun pauseAutoConnection() { connectIntent++; mutableState.update { it.copy(autoConnectPaused = true) } }

    fun resumeAutoConnection() { mutableState.update { it.copy(autoConnectPaused = false) } }

    fun connectWifiProfile(profile: WifiProfile, automatic: Boolean = false) = connectConfigured(automatic, { !automatic || state.value.savedWifiProfile == profile }, profile) { attempt ->
        startPageAfterWifi = true
        mutableState.update { it.copy(connectionMessage = "正在连接 ${profile.ssid} · 第 ${attempt.number}/${attempt.total} 次") }
        val lease = SavedWifiNetwork.join(app, profile, attempt)
        attempt.ensureActive()
        mutableState.update { it.copy(connectionMessage = "热点已连接，正在建立相机会话 · 第 ${attempt.number}/${attempt.total} 次") }
        WifiPtpTransport.open(app, profile.endpoint, attempt, lease.network, lease::close)
    }

    fun cancelConnection() {
        val attempt = connectionAttempt ?: return
        if (!state.value.connecting || state.value.cancellingConnection) return
        startPageAfterWifi = false
        mutableState.update { it.copy(cancellingConnection = true, autoConnectPaused = true) }
        connectionJob?.cancel()
        scope.launch(Dispatchers.IO) { attempt.cancel() }
    }

    fun reconnect() {
        if (state.value.connected) return
        val profile = requestedProfile
        if (profile != null && profile == state.value.savedWifiProfile) {
            resumeAutoConnection()
            connectWifiProfile(profile)
        } else lastConnection?.let(::connectCamera)
    }

    fun lastWifiEndpoint(): WifiEndpoint {
        val prefs = app.getSharedPreferences("wifi-connection", Context.MODE_PRIVATE)
        return runCatching { WifiEndpoint(prefs.getString("last-host", "") ?: "", prefs.getInt("last-port", 15740)) }.getOrDefault(WifiEndpoint())
    }

    private fun connectCamera(open: suspend (ConnectionAttempt) -> CameraTransport) = connectConfigured(false, {true}, open = open)

    private fun connectConfigured(automatic: Boolean, valid: () -> Boolean, profile: WifiProfile? = null, open: suspend (ConnectionAttempt) -> CameraTransport) {
        if (state.value.busy || transport?.attached == true) return
        if (FtpReceiverService.status.value.active) {
            showError("请先停止 FTP 收片，再连接到遥控或下载模式")
            return
        }
        connectIntent++
        requestedProfile = profile
        lastConnection = { attempt -> if (!valid()) throw com.liuzh.z8transfer.core.DoNotRetryConnection("请重新选择可用连接"); open(attempt) }
        val policy = connectionPolicies.read()
        autoHandshake = automatic
        var attempt = ConnectionAttempt(policy.seconds * 1000L)
        connectionAttempt = attempt
        mutableState.update { it.copy(connecting = true, cancellingConnection = false, canReconnect = true,
            connectionMessage = "正在建立相机连接…", error = null) }
        connectionJob = scope.launch {
            val previous = transport
            var opened: CameraTransport? = null
            try {
                scanJob?.cancelAndJoin()
                cleanupJob?.join()
                transport?.close()
                transport = null
                thumbnailCache.evictAll()
                previewCache.evictAll()
                mutableState.update { it.copy(cameraName = null, photos = emptyList(), selected = emptySet(), downloaded = emptySet(), supportsDeletion = false) }
                val source = com.liuzh.z8transfer.core.connectWithPolicy(policy,
                    allowed = { valid() && !FtpReceiverService.status.value.active && (!automatic || connectionPolicies.read().launchAuto && !state.value.autoConnectPaused) },
                    report = { next, index -> attempt = next; connectionAttempt = next
                        mutableState.update { it.copy(connectionMessage = "建立相机连接 · 第 " + index + "/" + policy.attempts + " 次") }
                    }, open = open)
                opened = source
                ensureActive()
                attempt.complete()
                transport = source
                sessionProfile = profile
                if (source is WifiPtpTransport) source.onDisconnected = { scope.launch {
                    if (transport === source) onConnectionLost(source, "相机 Wi-Fi 已断开。已完成的下载已保留；重连后可重试未完成文件")
                } }
                if (!source.attached) {
                    transport = null; source.close(); error("相机连接已中断，请重新连接")
                }
                mutableState.update { it.copy(cameraName = source.displayName, diagnostics = source.diagnostics, connecting = false,
                    supportsDeletion = source.supportsDeletion, connectionLabel = source.connectionLabel,
                    remoteCapabilities = source.remoteControl?.capabilities ?: RemoteCapabilities(),
                    remoteUnavailableReason = source.remoteUnavailableReason, remoteCleanupWarning = null, remote = RemoteUiState(), remotePaused = false, photosCurrent = false, scanPaused = false, stoppingScan = false,
                    deletionUnavailableReason = source.deletionUnavailableReason, error = null) }
                if (!state.value.switchingPage) startRequestedPage()
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) {
                    withContext(Dispatchers.IO) {
                        attempt.cancel()
                        runCatching { opened?.markDetached() }
                        runCatching { opened?.close() }
                        if (previous !== opened) {
                            runCatching { previous?.markDetached() }
                            runCatching { previous?.close() }
                        }
                    }
                    if (transport === opened || transport === previous) transport = null
                    mutableState.update { it.copy(cameraName = null, supportsDeletion = false, error = null) }
                }
                throw cancelled
            } catch (error: Exception) {
                transport?.let { runCatching { it.close() } }; transport = null
                mutableState.update { it.copy(cameraName = null, supportsDeletion = false, error = error.message ?: "相机连接失败") }
            } finally {
                withContext(NonCancellable) {
                    withContext(Dispatchers.IO) { attempt.cancel() }
                    if (connectionAttempt === attempt) {
                        connectionAttempt = null
                        connectionJob = null
                        autoHandshake = false
                        connectingUsb = null
                        mutableState.update { it.copy(connecting = false, cancellingConnection = false) }
                    }
                }
            }
        }
    }

    fun selectPage(page: CameraPage, allowPhotoLoad: Boolean = true) {
        val current = state.value
        if (current.progress.running || current.deletion.running || current.switchingPage) return
        if (page == current.page && when (page) {
            CameraPage.HOME -> true
            CameraPage.REMOTE -> current.remote.open || current.connecting
            CameraPage.PHOTOS -> current.scanning || current.photosCurrent || current.connecting
        }) return
        // The application owns the handshake; navigation changes only its destination.
        if (page == CameraPage.PHOTOS) photoLoadRequested = allowPhotoLoad
        // Hide the gallery immediately. Its current transaction may finish, but no remaining files are enumerated.
        mutableState.update { it.copy(page = page, switchingPage = true,
            remotePaused = it.remotePaused && page == CameraPage.REMOTE,
            photosCurrent = if (page == CameraPage.PHOTOS) false else it.photosCurrent, error = null) }
        scope.launch {
            try {
                cancelPhotoScan()
                finishRemoteSession()
            } finally {
                mutableState.update { it.copy(switchingPage = false) }
            }
            if (!state.value.connecting && state.value.connected) startRequestedPage()
        }
    }

    private fun startRequestedPage() {
        when (state.value.page) {
            CameraPage.HOME -> { startPageAfterWifi = false }
            CameraPage.REMOTE -> beginRemote()
            CameraPage.PHOTOS -> { startPageAfterWifi = false; if (photoLoadRequested && !state.value.photosCurrent && !state.value.scanPaused) scanCamera(true) }
        }
    }

    private suspend fun cancelPhotoScan() {
        mutableScoring.value?.cancel()
        val previous = scanJob
        scanGeneration++
        scanJob = null
        previous?.cancelAndJoin()
        mutableState.update { it.copy(scanning = false, stoppingScan = false) }
    }

    fun refresh() {
        if (state.value.page == CameraPage.PHOTOS && photoLoadRequested) scanCamera(false)
    }

    fun loadPhotos(options: PhotoLoadOptions) {
        val current = state.value
        if (current.progress.running || current.deletion.running || current.switchingPage || current.stoppingScan) return
        photoLoadRequested = true
        mutableState.update { it.copy(photoLoad = options, photoLoadConfigured = true, photosCurrent = false, scanPaused = false) }
        if (current.page != CameraPage.PHOTOS) selectPage(CameraPage.PHOTOS)
        else {
            mutableState.update { it.copy(switchingPage = true) }
            scope.launch {
                try { cancelPhotoScan() }
                finally { mutableState.update { it.copy(switchingPage = false) } }
                scanCamera(false)
            }
        }
    }

    /** Keep published matches, wait for the active camera transaction to finish, then release the scan gate. */
    fun pausePhotoScan() {
        if (!state.value.scanning || state.value.stoppingScan || state.value.switchingPage) return
        val previous = scanJob
        mutableScoring.value?.cancel()
        val generation = ++scanGeneration
        mutableState.update { it.copy(stoppingScan = true) }
        scope.launch {
            previous?.cancelAndJoin()
            if (generation == scanGeneration) {
                scanJob = null
                mutableState.update { it.copy(scanning = false, stoppingScan = false, scanPaused = true, photosCurrent = false) }
            }
        }
    }

    private fun scanCamera(preserveSelection: Boolean) {
        val source = transport ?: return
        if (state.value.page != CameraPage.PHOTOS || state.value.busy || !source.attached) return
        scanJob?.cancel()
        mutableScoring.value?.cancel()
        val generation = ++scanGeneration
        val filter = state.value.photoLoad.resolve()
        fun currentScan() = generation == scanGeneration && source === transport &&
            state.value.page == CameraPage.PHOTOS && !state.value.switchingPage
        thumbnailCache.evictAll()
        mutableState.update { it.copy(scanning = true, scanPaused = false, stoppingScan = false, photosCurrent = false, examined = 0, photos = emptyList(),
            selected = if (preserveSelection) it.selected else emptySet(),
            downloaded = if (preserveSelection) it.downloaded else emptySet(), error = null) }
        scanJob = scope.launch {
            try {
                val pending = mutableListOf<CameraPhoto>()
                var lastPublish = 0L
                var examined = 0
                fun publish(force: Boolean = false) {
                    val now = System.nanoTime()
                    if (!currentScan() || (!force && now - lastPublish < 200_000_000L)) return
                    val batch = pending.toList(); pending.clear(); lastPublish = now
                    mutableState.update { old -> if (!currentScan()) old else
                        old.copy(photos = mergePhotoBatch(old.photos, batch), examined = examined) }
                }
                source.scan(filter, onBatch = { batch -> pending += batch.filter(filter::matches); publish() },
                    onExamined = { count -> examined = count; publish() })
                publish(true)
                if (!currentScan()) return@launch
                mutableState.update { current ->
                    val keys = current.photos.map { it.key }.toSet()
                    current.copy(scanning = false, photosCurrent = true, selected = current.selected.intersect(keys), downloaded = current.downloaded.intersect(keys))
                }
                val downloaded = mutableSetOf<String>()
                for ((index, photo) in state.value.photos.withIndex()) {
                    ensureActive()
                    if (!currentScan() || !source.attached) break
                    if (store.existing(photo) != null) downloaded += photo.key
                    if (index % 64 == 63 && currentScan()) {
                        val found = downloaded.toSet()
                        mutableState.update { it.copy(downloaded = it.downloaded + found) }
                    }
                }
                if (currentScan()) mutableState.update { it.copy(downloaded = it.downloaded + downloaded) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (currentScan()) mutableState.update { it.copy(scanning = false, error = error.message ?: "读取照片列表失败") }
                if (!source.attached) invalidateConnection(source)
            }
        }
    }

    fun disconnect() {
        startPageAfterWifi = false
        pauseAutoConnection()
        if (state.value.connecting) { cancelConnection(); return }
        if (state.value.progress.running || state.value.deletion.running) return
        if (state.value.remote.open) {
            val owner = transport ?: return
            scope.launch { finishRemoteSession(); if (owner === transport) disconnect() }
            return
        }
        mutableScoring.value?.cancel()
        synchronized(remoteActionGate) { parameterWrites.clear() }
        val previous = transport
        previous?.markDetached()
        transport = null
        scanGeneration++; scanJob?.cancel()
        thumbnailCache.evictAll()
        previewCache.evictAll()
        mutableState.update { it.copy(cameraName = null, remoteCleanupWarning = null, photosCurrent = false, remotePaused = false, scanning = false, scanPaused = false, stoppingScan = false, photos = emptyList(), selected = emptySet(), downloaded = emptySet()) }
        cleanupJob = scope.launch { previous?.close() }
    }

    fun onDetached(device: UsbDevice) {
        if (state.value.connecting && connectingUsb == device.deviceId) { cancelConnection(); return }
        val previous = transport ?: return
        if (previous.usbDeviceId != device.deviceId) return
        onConnectionLost(previous, "相机已断开。已完成的照片已保留；未完成照片可在重连后重新下载")
    }

    private fun onConnectionLost(previous: CameraTransport, message: String) {
        if (previous !== transport) return
        mutableScoring.value?.cancel()
        startPageAfterWifi = false
        thumbnailCache.evictAll()
        previewCache.evictAll()
        previous.markDetached()
        stop.set(true)
        transport = null
        scanGeneration++; scanJob?.cancel()
        synchronized(remoteActionGate) {
            parameterWrites.clear()
            remoteJob?.cancel(); remoteSession = null
        }
        mutableState.update { it.copy(cameraName = null, remoteCleanupWarning = null, photosCurrent = false, remote = RemoteUiState(), remotePaused = false, remoteCapabilities = RemoteCapabilities(), scanning = false, scanPaused = false, stoppingScan = false, photos = emptyList(), selected = emptySet(), downloaded = emptySet(),
            supportsDeletion = false, error = message) }
        cleanupJob = scope.launch { previous.close() }
        val profile = sessionProfile
        sessionProfile = null
        if (profile != null) {
            val intent = connectIntent
            scope.launch {
                delay(1_200)
                val now = android.os.SystemClock.elapsedRealtime()
                val current = state.value
                if (intent == connectIntent && transport == null &&
                    com.liuzh.z8transfer.core.shouldRecoverWifi(connectionPolicies.read(), profile.autoConnect &&
                        profile == current.savedWifiProfile, foreground, current.autoConnectPaused,
                        current.busy, FtpReceiverService.status.value.active, now - lastRecovery)) {
                    // Only rebuild this saved session. Never replay the user's camera operation.
                    lastRecovery = now
                    connectWifiProfile(profile, automatic = true)
                }
            }
        }
    }

    fun setForeground(visible: Boolean) {
        foreground = visible
        scoringForeground.value = visible
        if (!visible) {
            if (state.value.remote.open) mutableState.update { it.copy(remotePaused = true) }
            closeRemote()
        }
        if (visible && startPageAfterWifi && state.value.connected && !state.value.busy) startRequestedPage()
    }

    fun openRemote() = selectPage(CameraPage.REMOTE)

    private fun beginRemote() {
        val source = transport ?: return
        val camera = source.remoteControl
        if (!foreground || state.value.page != CameraPage.REMOTE || state.value.busy || !source.attached) return
        if (camera == null || !camera.capabilities.available || state.value.remoteCleanupWarning != null) return
        startPageAfterWifi = false
        remoteCaptured.set(false)
        val session = RemoteSession(camera)
        synchronized(remoteActionGate) {
            parameterWrites.clear()
            remoteSession = session
            mutableState.update { it.copy(remote = RemoteUiState(open = true, pending = true), remotePaused = false) }
        }
        remoteJob = scope.launch(Dispatchers.IO) {
            var frames = 0L
            var windowFrames = 0L
            var windowStart = SystemClock.elapsedRealtime()
            var initialParametersRequested = false
            fun queueInitialParameters(): Boolean = synchronized(remoteActionGate) {
                if (remoteSession !== session || state.value.remote.closing || parameterWrites.pending ||
                    initialParametersRequested || !camera.capabilities.parameters) return@synchronized false
                val current = state.value.remote
                if (current.status.parametersLoaded || current.status.parameterGroup != ShootingGroup.COMMON) {
                    initialParametersRequested = true
                    return@synchronized false
                }
                if (!session.submit(RemoteAction.ReadParameters)) return@synchronized false
                initialParametersRequested = true
                true
            }
            try {
                session.run(onState = { status ->
                    synchronized(remoteActionGate) {
                        if (source !== transport || remoteSession !== session) throw CancellationException("遥控连接已结束")
                        if (!state.value.remote.open || state.value.remote.closing) return@synchronized
                        // Keep the last authoritative values until the camera supplies readback.
                        val previous = state.value.remote.status
                        val shown = if ((parameterWrites.pending || status.error != null) && !status.parametersLoaded) status.copy(
                            parameters = previous.parameters, parametersLoaded = previous.parametersLoaded,
                            parameterGroup = previous.parameterGroup, quickParameters = previous.quickParameters) else status
                        if (status.error != null) parameterWrites.clear()
                        else if (!status.busy) parameterWrites.complete(success = true)
                        val nextWrite = !status.busy && status.error == null && submitNextParameter(session)
                        val initialRead = !nextWrite && !camera.capabilities.liveView && !status.busy &&
                            status.error == null && queueInitialParameters()
                        mutableState.update { current ->
                            current.copy(remote = current.remote.copy(status = shown,
                                pending = parameterWrites.pending || initialRead))
                        }
                    }
                    if (!source.attached && source === transport) invalidateConnection(source)
                }, onFrame = { bytes ->
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    check(bounds.outWidth in 1..8192 && bounds.outHeight in 1..8192 &&
                        bounds.outWidth.toLong() * bounds.outHeight <= 24_000_000) { "相机实时画面尺寸无效" }
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
                    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
                        BitmapFactory.Options().apply { inSampleSize = sample }) ?: error("实时画面无法解码")
                    val info = camera.liveViewInfo
                    val rotation = info?.geometry?.rotation ?: 0
                    val image = if (rotation == 0) decoded else {
                        val matrix = android.graphics.Matrix().apply { postRotate(rotation.toFloat()) }
                        Bitmap.createBitmap(decoded,0,0,decoded.width,decoded.height,matrix,true).also {
                            if (it !== decoded) decoded.recycle()
                        }
                    }
                    frames++; windowFrames++
                    val now = SystemClock.elapsedRealtime()
                    val elapsed = now - windowStart
                    if (source === transport && state.value.remote.open && !state.value.remote.closing) {
                        // Deliver a first image promptly, then read common parameters exactly once in this session.
                        val initialRead = queueInitialParameters()
                        mutableState.update { current -> current.copy(remote = current.remote.copy(frame = image,
                            frameNumber = frames, receivedAt = now, liveViewInfo = info, pending = current.remote.pending || initialRead,
                            fps = if (elapsed >= 1000) windowFrames * 1000.0 / elapsed else current.remote.fps)) }
                    }
                    if (elapsed >= 1000) { windowFrames = 0; windowStart = now }
                }, onAccepted = { if (source === transport) remoteCaptured.set(true) }, onCleanupFailure = { error ->
                    if (source === transport) {
                        if (source.attached && error is com.liuzh.z8transfer.core.RemoteCommandRejected && error.sessionIntact) {
                            mutableState.update { it.copy(remoteCleanupWarning = "相机连接仍在，但机身未确认退出遥控：${error.message}") }
                        } else scope.launch {
                            onConnectionLost(source, "相机会话已中断，结束遥控未确认：${error.message}")
                        }
                    }
                })
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                synchronized(remoteActionGate) {
                    if (source === transport && remoteSession === session) {
                        parameterWrites.clear()
                        mutableState.update { current -> current.copy(remote = current.remote.copy(
                            pending = false, status = current.remote.status.copy(busy = false,
                                error = error.message ?: "相机遥控中断"))) }
                    }
                }
                if (!source.attached && source === transport) invalidateConnection(source)
            }
        }
    }

    private fun submitNextParameter(session: RemoteSession): Boolean {
        val next = parameterWrites.poll() ?: return false
        if (session.submit(next)) return true
        parameterWrites.complete(success = false)
        return false
    }

    fun remoteAction(action: RemoteAction) = synchronized(remoteActionGate) {
        val current = state.value.remote
        val session = remoteSession ?: return@synchronized
        if (!current.open || current.closing) return@synchronized
        if (action is RemoteAction.SetParameter) {
            parameterWrites.offer(action)
            if (!current.busy) submitNextParameter(session)
            mutableState.update { it.copy(remote = it.remote.copy(pending = it.remote.pending || parameterWrites.pending)) }
            return@synchronized
        }
        if (current.busy || action is RemoteAction.Capture && current.status.captureBlocked) return@synchronized
        val request = (action as? RemoteAction.FocusAt)?.let { FocusRequest(it.point,it.geometry,FocusRequestPhase.SENDING) }
        mutableState.update { it.copy(remote = it.remote.copy(pending = true,
            status = if (request == null) it.remote.status else it.remote.status.copy(focusRequest = request))) }
        if (remoteSession?.submit(action) == true) {
            if (action is RemoteAction.Capture) remoteCaptured.set(true)
        } else mutableState.update { it.copy(remote = it.remote.copy(pending = false,
            status = if (request != null && it.remote.status.focusRequest == request)
                it.remote.status.copy(focusRequest = current.status.focusRequest) else it.remote.status)) }
    }

    fun retryRemoteCleanup() {
        val source = transport ?: return
        if (state.value.remoteCleanupWarning == null || state.value.busy) return
        mutableState.update { it.copy(switchingPage = true) }
        scope.launch {
            try {
                remoteCloseGate.withLock {
                    if (source !== transport) return@withLock
                    source.remoteControl?.close()
                    if (source === transport) mutableState.update { it.copy(remoteCleanupWarning = null) }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (source === transport) {
                    if (!source.attached || error !is com.liuzh.z8transfer.core.RemoteCommandRejected || !error.sessionIntact)
                        onConnectionLost(source, "相机会话已中断：${error.message}")
                    else mutableState.update { it.copy(remoteCleanupWarning = "机身仍未确认退出遥控：${error.message}") }
                }
            } finally { mutableState.update { it.copy(switchingPage = false) } }
            if (source === transport && state.value.remoteCleanupWarning == null && state.value.page == CameraPage.REMOTE)
                startRequestedPage()
        }
    }

    fun closeRemote() {
        synchronized(remoteActionGate) {
            parameterWrites.clear()
            if (!state.value.remote.open || state.value.remote.closing) return
            mutableState.update { it.copy(remote = it.remote.copy(closing = true, pending = false)) }
        }
        scope.launch { finishRemoteSession() }
    }

    private suspend fun finishRemoteSession() = remoteCloseGate.withLock {
        if (!state.value.remote.open) return@withLock
        val source = transport
        val job = remoteJob
        synchronized(remoteActionGate) {
            parameterWrites.clear()
            mutableState.update { it.copy(remote = it.remote.copy(closing = true, pending = false)) }
        }
        job?.cancelAndJoin()
        if (source === transport) {
            remoteJob = null; remoteSession = null
            val dirty = remoteCaptured.getAndSet(false)
            // The next explicit visit to Downloads reloads new photographs. Closing the camera never starts a scan.
            mutableState.update { it.copy(remote = RemoteUiState(), photosCurrent = it.photosCurrent && !dirty) }
        }
    }

    fun toggle(photo: CameraPhoto) {
        if (state.value.busy) return
        mutableState.update { it.copy(selected = if (photo.key in it.selected) it.selected - photo.key else it.selected + photo.key) }
    }

    fun setSelection(keys: Set<String>) {
        if (state.value.busy) return
        mutableState.update { current ->
            val valid = current.photos.map { it.key }.toSet()
            current.copy(selected = keys.intersect(valid))
        }
    }

    fun selectVisible(photos: List<CameraPhoto>) {
        if (state.value.busy) return
        val keys = photos.map { it.key }.toSet()
        mutableState.update { it.copy(selected = if (keys.all(it.selected::contains)) it.selected - keys else it.selected + keys) }
    }

    fun clearSelection() { if (!state.value.busy) mutableState.update { it.copy(selected = emptySet()) } }

    fun setRawJpegMode(mode: RawJpegMode) {
        if (state.value.busy) return
        preferences.edit { putString("raw-jpeg-mode", mode.name) }
        mutableState.update { it.copy(rawJpegMode = mode) }
    }

    fun markSelected() {
        val current = state.value
        if (current.busy) return
        val fingerprints = current.photos.filter { it.key in current.selected }.map { it.importKey }.toSet()
        if (fingerprints.isEmpty()) return
        val next = if (current.marked.containsAll(fingerprints)) current.marked - fingerprints else current.marked + fingerprints
        if (next.size > 20_000) { showError("已达到 20000 个标记，请先取消部分标记"); return }
        markStore.write(next)
        mutableState.update { it.copy(marked = next) }
    }

    /** Called from the visible activity before starting the foreground service. */
    fun queueDownload(retryFailures: Boolean = false, resumePending: Boolean = false): Boolean {
        if (state.value.busy || !state.value.storageReady || transport?.attached != true) return false
        val failures = state.value.progress.outcomes.filter { it.status == OutcomeStatus.FAILED }.map { it.photo.importKey }.toSet()
        if (resumePending && !state.value.photosCurrent) { showError("请先读取相机照片列表，再恢复下载"); return false }
        queued = if (resumePending) downloadQueue.match(state.value.photos) else if (retryFailures) state.value.photos.filter { it.importKey in failures }
            else planDownload(state.value.photos.filter { it.key in state.value.selected }, state.value.photos, state.value.rawJpegMode).files
        if (queued.isEmpty()) {
            if (resumePending) showError("当前列表没有匹配的待下载文件，请检查相机、存储卡和加载范围")
            if (!retryFailures && state.value.selected.isNotEmpty()) showError("没有符合下载策略的文件，请检查同卡同目录是否存在配对 RAW/JPEG")
            return false
        }
        try { downloadQueue.enqueue(queued) } catch (error: Exception) {
            queued = emptyList(); showError("保存下载队列失败：${error.message}"); return false
        }
        stop.set(false)
        mutableState.update { it.copy(pendingDownloadCount = downloadQueue.count(), progress = TransferProgress(running = true, totalFiles = queued.size), error = null) }
        return true
    }

    fun startQueuedTransfer() {
        if (downloadJob?.isActive == true) return
        val source = transport
        val batch = queued
        queued = emptyList()
        if (source?.attached != true || batch.isEmpty()) {
            failToStart("连接已失效，请重新选择照片")
            return
        }
        downloadJob = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    var recorded = 0
                    var pendingCount = downloadQueue.count()
                    engine.run(source, batch, shouldStop = { stop.get() }) { progress ->
                        if (progress.outcomes.size > recorded) {
                            downloadQueue.complete(progress.outcomes.drop(recorded))
                            recorded = progress.outcomes.size
                            pendingCount = downloadQueue.count()
                        }
                        // Keep the service alive until result bookkeeping is complete.
                        mutableState.update { it.copy(progress = progress.copy(running = true), pendingDownloadCount = pendingCount) }
                    }
                }
                val savedKeys = result.outcomes.filter { it.status != OutcomeStatus.FAILED }.map { it.photo.key }.toSet()
                downloadJob = null
                mutableState.update { it.copy(selected = it.selected - savedKeys, downloaded = it.downloaded + savedKeys, progress = result) }
                if (!source.attached) invalidateConnection(source)
            } catch (error: Exception) {
                downloadJob = null
                mutableState.update { it.copy(progress = it.progress.copy(running = false), error = error.message ?: "下载任务中断") }
            }
        }
    }

    fun failToStart(message: String) {
        queued = emptyList()
        queuedDeletion = null
        mutableState.update { it.copy(progress = it.progress.copy(running = false), deletion = it.deletion.copy(running = false), error = message) }
    }

    fun requestStop() {
        stop.set(true)
        mutableState.update { it.copy(progress = it.progress.copy(stopRequested = true)) }
    }

    fun queueDeletion(plan: DeletionPlan): Boolean {
        val source = transport ?: return false
        if (state.value.remoteCleanupWarning != null) {
            showError("请先重试结束遥控，再删除相机文件"); return false
        }
        if (state.value.busy || !source.attached || !source.supportsDeletion) return false
        if (plan.sessionId != source.sessionId || plan.files.any { selected -> state.value.photos.none { it.key == selected.key } }) {
            showError("文件列表已变化，请重新选择文件并确认删除"); return false
        }
        mutableScoring.value?.cancel()
        queuedDeletion = plan; stop.set(false)
        mutableState.update { it.copy(deletion = DeletionProgress(running = true, total = plan.files.size), error = null) }
        return true
    }

    fun startQueuedDeletion() {
        val source = transport
        val plan = queuedDeletion
        queuedDeletion = null
        if (source == null || plan == null) { failToStart("删除请求已失效，请重新确认"); return }
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    DeletionEngine().run(source, plan, { stop.get() }) { p -> mutableState.update { it.copy(deletion = p.copy(running = true)) } }
                }
                val removed = result.outcomes.filter { it.deleted }.map { it.file.key }.toSet()
                removed.forEach(thumbnailCache::remove)
                mutableState.update { it.copy(deletion = result, photos = it.photos.filterNot { p -> p.key in removed },
                    selected = it.selected - removed, downloaded = it.downloaded - removed) }
                if (!source.attached) invalidateConnection(source)
            } catch (error: Exception) { mutableState.update { it.copy(deletion = it.deletion.copy(running = false), error = error.message) } }
        }
    }

    private fun invalidateConnection(source: CameraTransport) {
        onConnectionLost(source, "${source.connectionLabel} 会话已中断，请重新连接。已完成的下载已保留")
    }

    private fun previewTarget(photo: CameraPhoto): CameraPhoto =
        if (photo.kind == PhotoKind.RAW) state.value.photos.firstOrNull {
            it.sessionId == photo.sessionId && it.storageId == photo.storageId && it.folder == photo.folder && it.kind == PhotoKind.JPEG &&
                it.name.substringBeforeLast('.').equals(photo.name.substringBeforeLast('.'), true)
        } ?: photo else photo

    suspend fun preview(photo: CameraPhoto): Bitmap? {
        val target = previewTarget(photo)
        previewCache.get(target.key)?.let { return it }
        if (!target.kind.isPhoto) return thumbnail(photo)
        val limit = if (target.kind == PhotoKind.RAW) 192L * 1024 * 1024 else 64L * 1024 * 1024
        if (target.size !in 1..limit || state.value.busy) return thumbnail(photo)
        val source = transport ?: return null
        val generation = scanGeneration
        return withContext(Dispatchers.IO) {
            runCatching {
                val file = cacheOriginal(target)
                val metadata = NikonFocusMetadata.read(file)
                val embedded = if (target.kind == PhotoKind.RAW) metadata.preview?.let { region ->
                    RandomAccessFile(file, "r").use { input ->
                        input.seek(region.offset); ByteArray(region.length).also(input::readFully)
                    }
                } ?: return@runCatching null else null
                fun decode(options: BitmapFactory.Options) = if (embedded != null)
                    BitmapFactory.decodeByteArray(embedded, 0, embedded.size, options) else BitmapFactory.decodeFile(file.absolutePath, options)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                decode(bounds)
                var scale = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / scale > 2560) scale *= 2
                val bitmap = decode(BitmapFactory.Options().apply { inSampleSize = scale })
                val orientation = metadata.orientation
                if (bitmap == null || orientation == 1) bitmap else {
                    val matrix = Matrix().apply {
                        when (orientation) {
                            2 -> setScale(-1f, 1f)
                            3 -> setRotate(180f)
                            4 -> setScale(1f, -1f)
                            5 -> { setRotate(90f); postScale(-1f, 1f) }
                            6 -> setRotate(90f)
                            7 -> { setRotate(90f); postScale(1f, -1f) }
                            8 -> setRotate(270f)
                        }
                    }
                    Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                }
            }.getOrNull()
        }?.also { image ->
            if (source === transport && generation == scanGeneration) previewCache.put(target.key, image)
        } ?: thumbnail(photo)
    }

    suspend fun focusRegion(photo: CameraPhoto): FocusRegion? = withContext(Dispatchers.IO) {
        val target = previewTarget(photo)
        // The overlay and bitmap must use the same original and orientation.
        val limit = if (target.kind == PhotoKind.RAW) 192L * 1024 * 1024 else 64L * 1024 * 1024
        if ((target.kind != PhotoKind.JPEG && target.kind != PhotoKind.RAW) || target.size !in 1..limit || state.value.busy) return@withContext null
        val metadata = NikonFocusMetadata.read(cacheOriginal(target))
        if (target.kind == PhotoKind.RAW && metadata.preview == null) null else metadata.focus
    }

    suspend fun videoPreview(photo: CameraPhoto): String = withContext(Dispatchers.IO) {
        check(!state.value.busy) { "请等待相机任务完成后播放" }
        val target = photo.proxyFrom(state.value.photos) ?: photo
        check(target.kind.canPlayOnAndroid) { "此格式不支持手机直接播放；可下载原文件，或使用同名 MP4 代理预览" }
        check(target.size in 1..512L * 1024 * 1024) { "此视频较大或大小未知，请先下载到手机后使用播放器打开" }
        cacheOriginal(target).absolutePath
    }

    private suspend fun cacheOriginal(photo: CameraPhoto): File = previewGate.withLock {
        val source = transport ?: error("相机已断开")
        val folder = File(app.cacheDir, "previews").apply { mkdirs() }
        val file = File(folder, stableHash(photo.key) + "." + photo.name.substringAfterLast('.'))
        if (file.exists() && file.length() == photo.size) {
            reservePreviewBudget(folder, file, photo.size, keepTarget = true)
            file.setLastModified(System.currentTimeMillis())
            return@withLock file
        }
        reservePreviewBudget(folder, file, photo.size)
        val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_CREATE or ParcelFileDescriptor.MODE_TRUNCATE or ParcelFileDescriptor.MODE_READ_WRITE)
        val destination = object : OriginalDestination {
            override val fileDescriptor get() = descriptor.fileDescriptor
            override fun size(): Long = descriptor.statSize
            override suspend fun commit(): String = file.absolutePath
            override suspend fun rollback() { file.delete() }
            override fun close() { descriptor.close() }
        }
        try {
            source.copyOriginal(photo, destination) {}
            check(destination.size() == photo.size) { "预览文件不完整" }
            return@withLock file
        } catch (error: Exception) { file.delete(); throw error }
        finally { destination.close() }
    }

    fun cachedThumbnail(photo: CameraPhoto): Bitmap? = thumbnailCache.get(photo.key)

    /** No model or score database is opened until the user enters AI selection. */
    fun enablePhotoScoring() {
        if (mutableScoring.value != null) return
        app.getSystemService(android.os.PowerManager::class.java)?.let { power ->
            scoringThermalPause.value = power.currentThermalStatus >= android.os.PowerManager.THERMAL_STATUS_SEVERE
            power.addThermalStatusListener(app.mainExecutor) { status ->
                scoringThermalPause.value = status >= android.os.PowerManager.THERMAL_STATUS_SEVERE
            }
        }
        val availability = combine(state.map { current ->
            when {
                !current.connected -> "相机已断开，等待连接"
                current.page != CameraPage.PHOTOS -> "返回照片页后继续"
                current.busy -> "相机任务优先，稍后继续评分"
                else -> null
            }
        }.distinctUntilChanged(), scoringForeground, scoringThermalPause,
            FtpReceiverService.status.map { it.active }.distinctUntilChanged()) { reason, visible, hot, ftp ->
            when { !visible -> "应用在后台，评分已暂停"; hot -> "手机温度较高，冷却后继续";
                ftp -> "FTP 收片优先，稍后继续评分"; else -> reason }
        }
        mutableScoring.value = PhotoScoringController(app, scope, availability, ::scoringImage)
    }

    fun stopPhotoScoring() { mutableScoring.value?.cancel() }
    fun releaseScoringMemory() { mutableScoring.value?.releaseMemory() }

    private suspend fun scoringImage(photo: CameraPhoto, readMissing: Boolean): ScoreImage? {
        val current = state.value
        if (!foreground || current.busy || !current.connected || current.photos.firstOrNull()?.sessionId != photo.sessionId) return null
        previewCache.get(photo.key)?.let { return ScoreImage(it, ScoreSource.PREVIEW) }
        thumbnailCache.get(photo.key)?.let { return ScoreImage(it, ScoreSource.THUMBNAIL) }
        if (!readMissing) return null
        // This only reads the camera thumbnail. Never call preview/cacheOriginal from batch scoring.
        return thumbnail(photo)?.let { ScoreImage(it, ScoreSource.THUMBNAIL) }
    }

    suspend fun thumbnail(photo: CameraPhoto): Bitmap? {
        thumbnailCache.get(photo.key)?.let { return it }
        val current = state.value
        if (current.scanning || current.progress.running || current.deletion.running) return null
        val source = transport ?: return null
        val generation = scanGeneration
        return withContext(Dispatchers.IO) {
            thumbnailSlots.withPermit {
                thumbnailCache.get(photo.key)?.let { return@withPermit it }
                val latest = state.value
                if (source !== transport || generation != scanGeneration || latest.busy || !source.attached) return@withPermit null
                try {
                    val bytes = source.thumbnail(photo) ?: return@withPermit null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withPermit null
                    var scale = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / scale > 640) scale *= 2
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = scale })
                        ?.takeIf { generation == scanGeneration && source === transport }
                        ?.also { thumbnailCache.put(photo.key, it) }
                } catch (cancelled: CancellationException) { throw cancelled }
                catch (_: Exception) {
                    if (!source.attached) invalidateConnection(source)
                    null
                }
            }
        }
    }

    fun showError(message: String) { mutableState.update { it.copy(error = message) } }
    fun dismissError() { mutableState.update { it.copy(error = null) } }
}
