package com.liuzh.z8transfer.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.liuzh.z8transfer.AppState
import com.liuzh.z8transfer.core.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.Before
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.TimeUnit
import androidx.test.espresso.IdlingPolicies

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w393dp-h852dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Before fun failQuicklyOnLayoutLoops() { IdlingPolicies.setMasterPolicyTimeout(15, TimeUnit.SECONDS) }
    private fun photo(handle: Int = 1, name: String = "DSC_0001.NEF", kind: PhotoKind = PhotoKind.RAW) = CameraPhoto(
        "preview-session", "camera-preview", 1, "card-preview", "CFexpress", handle,
        "DCIM/100NZ_8", name, if (kind == PhotoKind.NEV) 6L * 1024 * 1024 * 1024 else 12_582_912L,
        1_793_930_400_000L, 1_793_930_400_000L, kind,
    )
    private fun connected(files: List<CameraPhoto> = listOf(photo())) = AppState(storageReady = true, cameraName = "Nikon Z8", page = CameraPage.PHOTOS, photosCurrent = true, photos = files, supportsDeletion = true)

    @Test fun disconnectedScreenGuidesConnectionWithoutDestructiveActions() {
        var connections = 0
        compose.setContent { Z8Theme { TransferContent(AppState(storageReady = true), { connections++ }, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("删除相机文件").assertDoesNotExist()
        compose.onNodeWithText("连接相机").performClick()
        assertEquals(1, connections)
        snapshot("v02-disconnected")
    }

    @Test fun featureEntryConnectsTheSavedWifiProfileDirectly() {
        val profile = WifiProfile("Nikon_Z8_TEST", "camera-test-123")
        var requested: WifiProfile? = null
        var destination: CameraPage? = null
        compose.setContent { Z8Theme { TransferContent(AppState(storageReady = true, savedWifiProfile = profile, wifiProfileReady = true),
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onPageChange = { destination = it }, onProfileConnect = { requested = it }) } }
        compose.onNodeWithTag("open-photos").assertIsEnabled().performClick()
        assertEquals(CameraPage.PHOTOS, destination)
        assertEquals(profile, requested)
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertDoesNotExist()
        snapshot("v013-saved-profile-home")
    }

    @Test fun firstRemoteEntryOffersInlineConfigurationBeforeSavingCredentials() {
        var requested: WifiProfile? = null
        var state by mutableStateOf(AppState(storageReady = true, wifiProfileReady = true))
        compose.setContent { Z8Theme { TransferContent(state,
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onPageChange = { state = state.copy(page = it) },
            onProfileConnect = { requested = it }) } }
        compose.onNodeWithTag("open-remote").performClick()
        compose.onNodeWithTag("remote-connection").assertIsDisplayed()
        compose.onNodeWithText("保存并连接").assertDoesNotExist()
        assertNull(requested)
        compose.onNodeWithTag("open-home").performClick()
        compose.onNodeWithTag("open-remote").performClick()
        compose.onNodeWithText("保存并连接").assertDoesNotExist()
        compose.onNodeWithTag("remote-configure-connection").performClick()
        compose.onNodeWithText("保存并连接").assertIsNotEnabled()
        compose.onNodeWithText("相机热点名称（SSID）").performScrollTo().performTextInput("Nikon_Z8_TEST")
        compose.onNodeWithText("热点密码").performScrollTo().performTextInput("camera-test-123")
        compose.onNodeWithText("保存并连接").assertIsEnabled()
        snapshot("v013-wifi-profile")
        compose.onNodeWithText("保存并连接").performClick()
        assertEquals("Nikon_Z8_TEST", requested?.ssid)
        assertTrue(requested?.autoConnect == true)
    }

    @Test fun remoteEntryReusesConnectedCameraWithoutRequestingAnotherConnection() {
        var state by mutableStateOf(connected().copy(page = CameraPage.HOME))
        var profileConnections = 0
        var usbConnections = 0
        compose.setContent { Z8Theme { TransferContent(state, { usbConnections++ }, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onPageChange = { state = state.copy(page = it) }, onProfileConnect = { profileConnections++ }) } }
        compose.onNodeWithTag("open-remote").performClick()
        compose.runOnIdle {
            assertEquals(CameraPage.REMOTE, state.page)
            assertEquals(0, profileConnections)
            assertEquals(0, usbConnections)
        }
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertDoesNotExist()
        compose.onNodeWithTag("remote-connection").assertDoesNotExist()
    }

    @Test fun remoteSavedProfileConnectsInlineAndFailureWaitsForExplicitRetry() {
        val profile = WifiProfile("Nikon_Z8_TEST", "camera-test-123")
        var state by mutableStateOf(AppState(storageReady = true, savedWifiProfile = profile, wifiProfileReady = true))
        var profileConnections = 0
        var retries = 0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onPageChange = { state = state.copy(page = it) },
            onProfileConnect = { profileConnections++; state = state.copy(connecting = true, canReconnect = true) },
            onReconnect = { retries++; state = state.copy(connecting = true) }) } }
        compose.onNodeWithTag("open-remote").performClick()
        compose.onNodeWithTag("remote-connection").assertIsDisplayed()
        compose.onNodeWithTag("remote-retry-connection").assertIsNotEnabled()
        compose.onNodeWithTag("remote-configure-connection").assertIsNotEnabled()
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, profileConnections)
            state = state.copy(connecting = false, error = "相机连接失败")
        }
        compose.onNodeWithTag("open-remote").performClick()
        compose.runOnIdle {
            assertEquals(1, profileConnections)
            assertEquals(0, retries)
        }
        compose.onNodeWithTag("remote-retry-connection").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(1, retries) }
        compose.onNodeWithTag("remote-retry-connection").assertIsNotEnabled()
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertDoesNotExist()
    }

    @Test fun remoteWithoutSavedProfileCanRetryLastConnectionAndConfigureExplicitly() {
        var retries = 0
        compose.setContent { Z8Theme { TransferContent(AppState(storageReady = true, page = CameraPage.REMOTE,
            canReconnect = true, error = "相机连接失败"), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onReconnect = { retries++ }) } }
        compose.onNodeWithTag("remote-connection").assertIsDisplayed()
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertDoesNotExist()
        compose.onNodeWithTag("remote-retry-connection").performClick()
        assertEquals(1, retries)
        compose.onNodeWithTag("remote-configure-connection").performClick()
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertIsDisplayed()
    }

    @Test fun photoEntryWithoutSavedProfileStillOpensConnectionSetup() {
        compose.setContent { Z8Theme { TransferContent(AppState(storageReady = true, wifiProfileReady = true),
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onProfileConnect = {}) } }
        compose.onNodeWithTag("open-photos").performClick()
        compose.onNodeWithText("保存并连接").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test fun viewerPreloadsAdjacentThumbnailsBeforeFullPreview() {
        val first = photo(1, "FIRST.JPG", PhotoKind.JPEG)
        val next = photo(2, "NEXT.JPG", PhotoKind.JPEG)
        val thumbnails = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val previews = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val image = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        compose.setContent { Z8Theme { TransferContent(connected(listOf(first, next)), {}, {}, {}, {}, {}, {}, {}, {}, {},
            { file -> thumbnails += file.name; image }, preview = { file -> previews += file.name; image }) } }
        compose.onNodeWithText("FIRST.JPG").performClick()
        compose.onNodeWithTag("full-media-viewer").assertIsDisplayed()
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        assertTrue("previews=$previews thumbnails=$thumbnails", first.name in previews && next.name in thumbnails)
        assertFalse(next.name in previews)
        snapshot("v013-preview")
    }

    @Test fun reconnectionIsExplicitAndDisabledWhileConnecting() {
        var state by mutableStateOf(AppState(storageReady = true, canReconnect = true))
        var attempts = 0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onReconnect = { attempts++ }) } }
        compose.onNodeWithTag("reconnect").assertIsDisplayed().performClick()
        assertEquals(1, attempts)
        compose.runOnIdle { state = state.copy(connecting = true) }
        compose.onNodeWithTag("reconnect").assertDoesNotExist()
        compose.onNodeWithText("连接中…").assertIsNotEnabled()
    }

    @Test fun connectionCancellationHasImmediateFeedbackAndCannotBeRepeated() {
        var state by mutableStateOf(AppState(storageReady = true, connecting = true))
        var cancelled = 0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onCancelConnection = { cancelled++; state = state.copy(cancellingConnection = true) }) } }
        compose.onNodeWithTag("cancel-connection").assertIsDisplayed().performClick()
        assertEquals(1, cancelled)
        compose.onNodeWithTag("cancel-connection").assertIsNotEnabled()
        compose.onNodeWithText("正在取消并释放连接…").assertIsDisplayed()
        snapshot("v012-cancel-connection")
    }

    @Test fun pausedRemoteOffersExplicitResume() {
        var resumed = 0
        compose.setContent { Z8Theme { TransferContent(connected().copy(page = CameraPage.REMOTE,
            remotePaused = true, remoteCapabilities = RemoteCapabilities(true, true, true)),
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onOpenRemote = { resumed++ }) } }
        assertEquals(0, resumed)
        compose.onNodeWithText("继续遥控拍摄").assertIsDisplayed().assertIsEnabled().performClick()
        assertEquals(1, resumed)
        snapshot("v012-resume-remote")
    }

    @Test fun advancedGalleryFiltersCanBeOpenedAndCleared() {
        compose.setContent { Z8Theme { TransferContent(connected(), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("搜索文件名").assertDoesNotExist()
        compose.onNodeWithText("筛选").performClick()
        compose.onNodeWithText("搜索文件名").assertIsDisplayed().performTextInput("missing-photo")
        compose.onNodeWithText("没有符合条件的文件").assertIsDisplayed()
        compose.onNodeWithText("查看全部文件").performClick()
        compose.onNodeWithText("DSC_0001.NEF").assertIsDisplayed()
        snapshot("v011-gallery-filters")
    }

    @Test fun returningHomeResetsTheScrollablePhotoToolbar() {
        var state by mutableStateOf(connected())
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("筛选").performClick()
        compose.onNodeWithText("搜索文件名").performScrollTo()
        compose.runOnIdle { state = state.copy(page = CameraPage.HOME) }
        compose.onNodeWithText("Z8 Transfer").assertIsDisplayed()
        snapshot("v011-home")
    }

    @Test fun selectingFileEnablesOriginalDownload() {
        var state by mutableStateOf(connected())
        var downloads = 0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, { p -> state = state.copy(selected = state.selected + p.key) },
            {}, {}, { downloads++ }, {}, {}, { null }) } }
        compose.onNodeWithContentDescription("选择 DSC_0001.NEF").performClick()
        compose.onNodeWithText("下载 1 个原文件").assertIsEnabled().performClick()
        assertEquals(1, downloads)
        snapshot("v02-selection")
    }

    @Test fun photoEntryAsksForLoadConditionsBeforeStartingAScan() {
        var requested: PhotoLoadOptions? = null
        compose.setContent { Z8Theme { TransferContent(connected().copy(page = CameraPage.HOME),
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onLoadPhotos = { requested = it }) } }
        compose.onNodeWithTag("open-photos").performClick()
        assertNull(requested)
        compose.onNodeWithText("选择加载范围").assertIsDisplayed()
        compose.onNodeWithText("JPEG").performScrollTo().performClick()
        snapshot("v014-load-options")
        compose.onNodeWithTag("apply-photo-load").assertIsEnabled().performClick()
        assertEquals(PhotoLoadPeriod.TODAY, requested?.period)
        assertEquals(PhotoLoadKind.JPEG, requested?.kind)
    }

    @Test fun cancellingLoadConditionsDoesNotStartLoading() {
        var requests = 0
        compose.setContent { Z8Theme { TransferContent(connected().copy(page = CameraPage.HOME),
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onLoadPhotos = { requests++ }) } }
        compose.onNodeWithTag("open-photos").performClick()
        compose.onNodeWithText("取消").performClick()
        assertEquals(0, requests)
        compose.onNodeWithText("选择加载范围").assertDoesNotExist()
    }

    @Test fun stoppingEnumerationMakesPublishedFilesSelectableAndDownloadable() {
        var state by mutableStateOf(connected().copy(scanning = true, photosCurrent = false))
        var downloads = 0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, { p -> state = state.copy(selected = setOf(p.key)) },
            {}, {}, { downloads++ }, {}, {}, { null }, onPauseScan = { state = state.copy(scanning = false, scanPaused = true) }) } }
        compose.onNodeWithContentDescription("选择 DSC_0001.NEF").assertIsNotEnabled()
        compose.onNodeWithTag("pause-photo-load").performScrollTo().assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("选择 DSC_0001.NEF").performClick()
        compose.onNodeWithText("下载 1 个原文件").assertIsEnabled().performClick()
        assertEquals(1, downloads)
        snapshot("v014-partial-download")
    }

    @Test fun tappingFileOpensFullScreenInsteadOfSmallDialog() {
        compose.setContent { Z8Theme { TransferContent(connected(), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("DSC_0001.NEF").performClick()
        val bounds = compose.onNodeWithTag("full-media-viewer").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(bounds.height > bounds.width * 1.5f)
        compose.onNodeWithText("选择此文件").assertIsDisplayed()
        compose.onNodeWithText("返回").performClick()
        compose.onNodeWithTag("full-media-viewer").assertDoesNotExist()
    }

    @Test fun upwardSwipeHidesToolsAndExpandsGridAndCanRestore() {
        var immersive = false
        compose.setContent { Z8Theme { TransferContent(connected(), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }, onImmersiveChange = { immersive = it }) } }
        val before = compose.onNodeWithTag("file-grid").fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithTag("file-grid").performTouchInput { swipeUp() }
        compose.onNodeWithTag("browser-tools").assertDoesNotExist()
        val after = compose.onNodeWithTag("file-grid").fetchSemanticsNode().boundsInRoot.height
        assertTrue(after > before + 100)
        compose.runOnIdle { assertTrue(immersive) }
        snapshot("v02-fullscreen-grid")
        compose.onNodeWithText("展开工具栏").performClick()
        compose.onNodeWithTag("browser-tools").assertExists()
        compose.runOnIdle { assertFalse(immersive) }
    }

    @Test fun rawVideoAppearsAndUsesExplicitProxyPlayback() {
        val raw = photo(1, "CLIP.NEV", PhotoKind.NEV)
        val proxy = photo(2, "CLIP.MP4", PhotoKind.MP4)
        compose.setContent { Z8Theme { TransferContent(connected(listOf(raw, proxy)), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onAllNodesWithText("N-RAW")[0].performClick()
        compose.onNodeWithText("CLIP.NEV").assertIsDisplayed().performClick()
        compose.onNodeWithText("N-RAW 原文件可下载；播放使用同目录、同名 MP4 代理").assertIsDisplayed()
        compose.onNodeWithText("播放 MP4 代理").assertIsDisplayed()
        // The filtered viewer contains only N-RAW, but the playback callback resolves
        // proxies against the entire camera list, not just the visible category.
        compose.onNodeWithTag("full-media-viewer").assertIsDisplayed()
    }

    @Test fun deletionDoesNotExecuteUntilIrreversibleActionIsAcknowledged() {
        val file = photo()
        var deletions = 0
        compose.setContent { Z8Theme { DeleteConfirmation(DeletionPlan(file.sessionId, listOf(file)), true, {}, { deletions++ }) } }
        compose.onNodeWithText("永久删除 1 个文件").assertIsNotEnabled()
        assertEquals(0, deletions)
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        compose.onNodeWithText("永久删除 1 个文件").assertIsEnabled().performClick()
        assertEquals(1, deletions)
    }

    @Test fun cancellingDeletionDoesNotExecuteTheAction() {
        var deletions = 0
        var dismissed = false
        val p = photo()
        compose.setContent { Z8Theme { DeleteConfirmation(DeletionPlan(p.sessionId, listOf(p)), true, { dismissed = true }, { deletions++ }) } }
        compose.onNodeWithText("取消").performClick()
        assertTrue(dismissed); assertEquals(0, deletions)
    }

    @Test fun disconnectedConfirmationStaysDisabledEvenAfterAcknowledgement() {
        val p = photo()
        compose.setContent { Z8Theme { DeleteConfirmation(DeletionPlan(p.sessionId, listOf(p)), false, {}, { fail("Must not delete") }) } }
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        compose.onNodeWithText("永久删除 1 个文件").assertIsNotEnabled()
    }

    @Test fun wifiEntryOpensSetupSettingsAndStartsConnectionWithAutomaticAddress() {
        var settings = 0
        var endpoint: WifiEndpoint? = null
        compose.setContent { Z8Theme { TransferContent(AppState(storageReady = true), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onWifiConnect = { endpoint = it }, onWifiSettings = { settings++ }) } }
        compose.onNodeWithText("Wi-Fi 连接").performClick()
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertIsDisplayed()
        compose.onNodeWithText("打开手机 Wi-Fi 设置").performScrollTo().performClick()
        assertEquals(1, settings)
        compose.onNodeWithText("连接 Wi-Fi 相机").assertIsEnabled().performClick()
        assertEquals(WifiEndpoint(), endpoint)
        compose.onNodeWithText("连接 Z8 Wi-Fi").assertDoesNotExist()
        snapshot("v03-wifi-entry")
    }

    @Test fun wifiSetupRejectsInvalidAddressOrPortAndAcceptsManualLocalAddress() {
        var endpoint: WifiEndpoint? = null
        compose.setContent { Z8Theme { WifiConnectionDialog(true, WifiEndpoint(), {}, { endpoint = it }, {}) } }
        compose.onNodeWithText("相机 IPv4 地址").performScrollTo().performTextInput("8.8.8.8")
        compose.onNodeWithText("连接 Wi-Fi 相机").assertIsNotEnabled()
        compose.onNodeWithText("相机 IPv4 地址").performTextReplacement("192.168.1.1")
        compose.onNodeWithText("端口").performScrollTo().performTextReplacement("0")
        compose.onNodeWithText("连接 Wi-Fi 相机").assertIsNotEnabled()
        compose.onNodeWithText("端口").performTextReplacement("15740")
        snapshot("v03-wifi-setup")
        compose.onNodeWithText("连接 Wi-Fi 相机").assertIsEnabled().performClick()
        assertEquals(WifiEndpoint("192.168.1.1"), endpoint)
    }

    @Test fun wifiConnectionShowsCorrectTransportAndAllowsDownloadButNoWirelessDeletion() {
        val p = photo()
        val state = connected().copy(connectionLabel = "Wi-Fi", selected = setOf(p.key), supportsDeletion = false,
            deletionUnavailableReason = "Wi-Fi 测试版支持浏览与下载；删除相机文件请使用 USB 连接")
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("● Wi-Fi 已连接 · 照片与视频").assertIsDisplayed()
        compose.onNodeWithText("下载 1 个原文件").assertIsEnabled()
        compose.onNodeWithText("删除相机文件").assertIsNotEnabled()
    }

    @Test fun wifiSetupCannotStartDuplicateConnectionWhileBusy() {
        compose.setContent { Z8Theme { WifiConnectionDialog(false, WifiEndpoint(), {}, { fail("duplicate connection") }, {}) } }
        compose.onNodeWithText("连接 Wi-Fi 相机").assertIsNotEnabled()
        snapshot("v03-wifi-dialog")
    }

    @Test fun usbFailureShowsBothDriversAndCanCopyCompleteError() {
        val message = "USB 连接失败\n标准 PTP：读取设备信息（0x1001）超时\n系统 MTP：无法读取相机信息\nUSB VID/PID：04b0/0451"
        compose.setContent { Z8Theme { TransferContent(AppState(storageReady = true, error = message), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("USB 连接失败").assertIsDisplayed()
        compose.onNodeWithText("查看详情").performClick()
        compose.onNodeWithText("错误详情").assertIsDisplayed()
        compose.onNodeWithText(message).assertExists()
        compose.onNodeWithText("复制信息").performClick()
        val clipboard = compose.activity.getSystemService(android.content.ClipboardManager::class.java)
        assertEquals(message, clipboard.primaryClip!!.getItemAt(0).text.toString())
        compose.onNodeWithText("已复制").assertIsDisplayed()
        snapshot("v031-usb-error-details")
    }

    @Test fun usbDefaultsToSystemMtpAndOnlyChangesAfterExplicitSelection() {
        var state by mutableStateOf(AppState(storageReady = true))
        var attempts = 0
        compose.setContent { Z8Theme { TransferContent(state, { attempts++ }, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onUsbModeChange = { state = state.copy(usbMode = it) }) } }
        assertEquals(UsbConnectionMode.SYSTEM_MTP, state.usbMode)
        compose.onNodeWithText("系统 MTP（推荐） ▾").assertIsDisplayed()
        snapshot("v032-system-mtp-default")
        compose.onNodeWithTag("usb-mode-selector").performClick()
        compose.onNodeWithText("标准 PTP（实验）").performClick()
        assertEquals(UsbConnectionMode.DIRECT_PTP, state.usbMode)
        assertEquals(0, attempts)
        compose.onNodeWithText("连接相机").performClick()
        assertEquals(1, attempts)
    }

    @Test fun usbModeCannotBeChangedDuringConnectionAndIsHiddenWhenConnected() {
        var state by mutableStateOf(AppState(storageReady = true, connecting = true))
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithTag("usb-mode-selector").assertIsNotEnabled()
        compose.runOnIdle { state = connected().copy(connectionLabel = "USB · 系统 MTP") }
        compose.onNodeWithTag("usb-mode-selector").assertDoesNotExist()
        compose.onNodeWithText("● USB · 系统 MTP 已连接 · 照片与视频").assertIsDisplayed()
    }

    @Test fun rawAndJpegFiltersAndSortingAreIndependentOfSelection() {
        val raw = photo(1, "B.NEF")
        val jpeg = photo(2, "A.JPG", PhotoKind.JPEG)
        var state by mutableStateOf(connected(listOf(raw, jpeg)).copy(selected = setOf(raw.key)))
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onAllNodesWithText("JPEG")[0].performClick()
        compose.onNodeWithText("A.JPG").assertIsDisplayed()
        compose.onNodeWithText("B.NEF").assertDoesNotExist()
        compose.onNodeWithText("已选 1 个文件").assertIsDisplayed()
        compose.onAllNodesWithText("RAW")[0].performClick()
        compose.onNodeWithText("B.NEF").assertIsDisplayed()
        compose.onNodeWithText("排序 ▾").performClick()
        compose.onNodeWithText("文件名：升序").performClick()
        compose.onNodeWithText("B.NEF").assertExists()
    }

    @Test fun sixColumnLayoutAndFastScrollCanReachEndOfLargeList() {
        val files = (1..180).map { photo(it, "DSC_%04d.NEF".format(it)) }
        compose.setContent { Z8Theme { TransferContent(connected(files), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("2列 ▾").performClick()
        compose.onNodeWithText("6列").performClick()
        compose.onNodeWithText("6列 ▾").assertIsDisplayed()
        snapshot("v040-six-columns")
        compose.onNodeWithTag("page-handle").assertIsDisplayed().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(1f) }
        compose.onNodeWithText("DSC_0180.NEF").assertExists()
    }

    @Test fun longPressDragSelectsRangeAndCanDeselectIt() {
        val files = (1..6).map { photo(it, "DSC_%04d.NEF".format(it)) }
        var state by mutableStateOf(connected(files))
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onSelectionChange = { state = state.copy(selected = it) }) } }
        compose.onNodeWithText("全屏浏览").performClick()
        fun drag() {
            compose.onNodeWithTag("file-grid").performTouchInput {
                down(androidx.compose.ui.geometry.Offset(width * .25f, 100f))
            }
            compose.mainClock.advanceTimeBy(750)
            compose.onNodeWithTag("file-grid").performTouchInput {
                moveTo(androidx.compose.ui.geometry.Offset(width * .7f, 120f), 100)
                up()
            }
        }
        drag()
        compose.runOnIdle { assertEquals(setOf(files[0].key, files[1].key), state.selected) }
        drag()
        compose.runOnIdle { assertTrue(state.selected.isEmpty()) }
        compose.onNodeWithTag("full-media-viewer").assertDoesNotExist()
    }

    @Test fun focusToggleShowsRealOverlayAndRemovesItWhenHidden() {
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        compose.setContent { Z8Theme { TransferContent(connected(), {}, {}, {}, {}, {}, {}, {}, {}, {}, { bitmap },
            focusRegion = { FocusRegion(.2f, .3f, .4f, .5f, true) }) } }
        compose.onNodeWithText("DSC_0001.NEF").performClick()
        compose.onNodeWithText("显示对焦框").performClick()
        compose.onNodeWithTag("focus-overlay").assertExists()
        snapshot("v040-focus-overlay")
        compose.onNodeWithText("隐藏对焦框").performClick()
        compose.onNodeWithTag("focus-overlay").assertDoesNotExist()
    }

    @Test fun optionalCompanionJpegAppearsInConfirmedListAndChangingItResetsAcknowledgement() {
        val raw = photo(); val jpeg = photo(2, "DSC_0001.JPG", PhotoKind.JPEG)
        var confirmed = emptyList<CameraPhoto>()
        compose.setContent { Z8Theme { DeleteConfirmation(DeletionPlan(raw.sessionId, listOf(raw)), true, {}, onConfirm = {},
            companions = listOf(jpeg), onConfirmFiles = { confirmed = it }) } }
        compose.onNodeWithText("DSC_0001.JPG").assertDoesNotExist()
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        compose.onNodeWithContentDescription("同时删除同名 JPEG").performClick()
        compose.onNodeWithText("DSC_0001.JPG").assertIsDisplayed()
        compose.onNodeWithText("永久删除 2 个文件").assertIsNotEnabled()
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        snapshot("v040-paired-delete")
        compose.onNodeWithText("永久删除 2 个文件").performClick()
        assertEquals(listOf(raw, jpeg), confirmed)
    }

    @Test fun wirelessDeletionIsEnabledWhenCameraAdvertisesIt() {
        val p = photo()
        compose.setContent { Z8Theme { TransferContent(connected().copy(connectionLabel = "Wi-Fi", selected = setOf(p.key)),
            {}, {}, {}, {}, {}, {}, {}, {}, {}, { null }) } }
        compose.onNodeWithText("删除相机文件").assertIsEnabled().performClick()
        compose.onNodeWithText("永久删除 1 个文件").assertIsNotEnabled()
    }

    @Test fun previewDeleteShowsConfirmationAndCanIncludeCompanionJpeg() {
        val raw = photo(); val jpeg = photo(2, "DSC_0001.JPG", PhotoKind.JPEG)
        val next = photo(3, "DSC_0002.JPG", PhotoKind.JPEG)
        var state by mutableStateOf(connected(listOf(raw, jpeg, next)))
        var removed = emptyList<CameraPhoto>()
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onDelete = { plan -> removed = plan.files; state = state.copy(photos = state.photos.filterNot { p -> p.key in plan.files.map { it.key } }) }) } }
        compose.onNodeWithText("DSC_0001.NEF").performClick()
        compose.onNodeWithText("删除此文件").assertIsEnabled().performClick()
        compose.onNodeWithText("永久删除 1 个文件").assertIsNotEnabled()
        assertTrue(removed.isEmpty())
        compose.onNodeWithContentDescription("同时删除同名 JPEG").performClick()
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        snapshot("v050-preview-delete")
        compose.onNodeWithText("永久删除 2 个文件").performClick()
        assertEquals(listOf(raw,jpeg),removed)
        compose.onNodeWithTag("full-media-viewer").assertIsDisplayed()
        compose.onNode(hasText("DSC_0002.JPG") and hasAnyAncestor(hasTestTag("full-media-viewer"))).assertIsDisplayed()
    }

    @Test fun deletingLastPreviewClosesViewerAndUnsupportedDeletionIsDisabled() {
        var state by mutableStateOf(connected().copy(supportsDeletion = false))
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onDelete = { state = state.copy(photos = emptyList()) }) } }
        compose.onNodeWithText("DSC_0001.NEF").performClick()
        compose.onNodeWithText("删除此文件").assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(supportsDeletion = true) }
        compose.onNodeWithText("删除此文件").performClick()
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        compose.onNodeWithText("永久删除 1 个文件").performClick()
        compose.onNodeWithTag("full-media-viewer").assertDoesNotExist()
    }

    @Test fun remoteEntryUsesIndependentPageAndMtpExplainsConnectionChoices() {
        var state by mutableStateOf(connected().copy(remoteUnavailableReason = "系统 MTP 不提供遥控，请使用 Wi-Fi"))
        var opened = 0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onOpenRemote = { opened++ }, onPageChange = { state = state.copy(page = it) }) } }
        compose.onNodeWithTag("open-remote").performClick()
        compose.onNodeWithTag("file-grid").assertDoesNotExist()
        compose.onNodeWithText("系统 MTP 不提供遥控，请使用 Wi-Fi").assertIsDisplayed()
        compose.onNodeWithTag("start-remote").assertIsNotEnabled()
        compose.runOnIdle { state = state.copy(remoteCapabilities = RemoteCapabilities(true,true,true)) }
        compose.onNodeWithTag("start-remote").performClick()
        assertEquals(1,opened)
    }

    @Test fun remoteDialogShowsLiveFrameAndSendsExplicitShutterAndFocusCommands() {
        val bitmap = Bitmap.createBitmap(1280,720,Bitmap.Config.ARGB_8888)
        var remote by mutableStateOf(com.liuzh.z8transfer.RemoteUiState(open = true,
            status = RemoteStatus(live = true, message = "实时画面传输中"), frame = bitmap,
            receivedAt = android.os.SystemClock.elapsedRealtime(), frameNumber = 25, fps = 6.5))
        val actions = mutableListOf<RemoteAction>(); var closes = 0
        compose.setContent { Z8Theme { RemoteCameraDialog(remote, RemoteCapabilities(true,true,true), { actions += it }, { closes++ }) } }
        compose.onNodeWithContentDescription("相机实时取景").assertIsDisplayed()
        compose.onNodeWithText("AF-ON").performClick()
        compose.onNodeWithTag("remote-shutter").performClick()
        assertEquals(listOf(RemoteAction.Focus,RemoteAction.Capture(true)),actions)
        compose.onNodeWithText("暂停取景").performClick()
        assertEquals(RemoteAction.Pause,actions.last())
        snapshot("v050-camera-remote")
        compose.runOnIdle { remote = remote.copy(status = remote.status.copy(busy = true)) }
        compose.onNodeWithTag("remote-shutter").assertIsNotEnabled()
        compose.runOnIdle { remote = remote.copy(status = remote.status.copy(busy = false,captureBlocked = true)) }
        compose.onNodeWithTag("remote-shutter").assertIsNotEnabled()
        compose.onNodeWithText("返回照片").performClick()
        assertTrue(closes > 0)
    }

    @Test fun remoteViewStopsWhenActivityGoesToBackground() {
        val closes = java.util.concurrent.atomic.AtomicInteger()
        compose.setContent { Z8Theme { RemoteCameraDialog(com.liuzh.z8transfer.RemoteUiState(open = true),
            RemoteCapabilities(true,true,true), {}, { closes.incrementAndGet() }) } }
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
        assertTrue(closes.get() > 0)
    }
    @Test fun remoteParametersLoadOnlyOnTapAndSelectionSendsExactCameraValue() {
        val iso = ShootingParameter(ShootingSetting.ISO,DeviceProperty(0x500f,4,true,100,listOf(100,200,400)))
        val parameters = listOf(
            ShootingParameter(ShootingSetting.MODE,DeviceProperty(0x500e,4,true,1,listOf(1,2,3,4))),
            ShootingParameter(ShootingSetting.SHUTTER,DeviceProperty(0xd100,6,true,0x100fa,listOf(0x100fa,0x101f4))),
            ShootingParameter(ShootingSetting.APERTURE,DeviceProperty(0x5007,4,true,400,listOf(400,560))), iso,
            ShootingParameter(ShootingSetting.EXPOSURE,DeviceProperty(0x5010,3,true,0,listOf(-333,0,333))),
            ShootingParameter(ShootingSetting.WHITE_BALANCE,DeviceProperty(0x5005,4,true,2,listOf(2,4,0x8010))))
        var remote by mutableStateOf(com.liuzh.z8transfer.RemoteUiState(open = true,status = RemoteStatus(live=true)))
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true), { action ->
            actions += action
            if (action == RemoteAction.ReadParameters) remote = remote.copy(status = remote.status.copy(parameters=parameters,parametersLoaded=true))
        }, {}) } }
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed().assertIsEnabled()
        assertTrue(actions.isEmpty())
        compose.onNodeWithTag("remote-parameters").performClick()
        assertEquals(listOf(RemoteAction.ReadParameters),actions)
        compose.onNodeWithTag("parameter-MODE").assertIsDisplayed()
        compose.onNodeWithTag("parameter-EXPOSURE").assertIsDisplayed()
        compose.onNodeWithTag("shooting-parameters-panel").assertIsDisplayed()
        val frame = compose.onNodeWithTag("live-view-frame").fetchSemanticsNode().boundsInRoot
        assertTrue("Parameter panel must leave room for the live image",frame.height > frame.width * .35f)
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("parameter-ISO").performScrollTo().performClick()
        compose.onNodeWithTag("parameter-value-200").performClick()
        compose.waitForIdle()
        assertEquals(RemoteAction.SetParameter(ShootingSetting.ISO,200),actions.last())
        compose.onNodeWithTag("parameter-apply").assertDoesNotExist()
        compose.onNodeWithTag("parameter-draft-value").assertTextContains("200",substring=true)
        // Camera readback synchronizes the open editor without another explicit apply action.
        compose.runOnIdle { remote = remote.copy(status = remote.status.copy(parameters=parameters.map {
            if (it.setting == ShootingSetting.ISO) iso.copy(property=iso.property!!.copy(current=200)) else it })) }
        compose.onNodeWithTag("parameter-draft-value").assertTextContains("200",substring=true)
        snapshot("v015-parameter-ruler")
        compose.onNodeWithTag("quick-ISO").performClick()
        compose.onNodeWithTag("shooting-parameters-panel").assertDoesNotExist()
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed().assertIsEnabled()
    }
    @Test fun readOnlyParameterExplainsModeRestrictionAndCannotOpenChoices() {
        val aperture = ShootingParameter(ShootingSetting.APERTURE,DeviceProperty(0x5007,4,false,400,listOf(400,560)))
        var remote by mutableStateOf(com.liuzh.z8transfer.RemoteUiState(open=true,
            status=RemoteStatus(parameters=listOf(aperture),parametersLoaded=true)))
        compose.setContent { Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true),{}, {}) } }
        compose.onNodeWithTag("remote-parameters").performClick()
        compose.onNodeWithTag("parameter-APERTURE").assertIsNotEnabled()
        compose.onNodeWithText("相机设为只读",substring=true).assertIsDisplayed()
        compose.onNodeWithTag("parameter-value-400").assertDoesNotExist()
        compose.runOnIdle { remote=remote.copy(pending=true) }
        compose.onNodeWithText("刷新").assertIsNotEnabled()
    }
    @Test fun unavailableParameterConnectionAndReadFailureLeaveExplicitRecovery() {
        var caps by mutableStateOf(RemoteCapabilities(true,true,true))
        var remote by mutableStateOf(com.liuzh.z8transfer.RemoteUiState(open=true))
        compose.setContent { Z8Theme { RemoteCameraContent(remote,caps,{}, {}) } }
        compose.onNodeWithTag("remote-parameters").assertIsNotEnabled()
        compose.runOnIdle { caps=caps.copy(parameters=true); remote=remote.copy(status=RemoteStatus(error="相机忙")) }
        compose.onNodeWithTag("remote-parameters").performClick()
        compose.onNodeWithText("读取未完成，请点刷新重试").assertIsDisplayed()
        compose.onNodeWithText("刷新").assertIsEnabled()
        compose.onNodeWithText("返回取景").performClick()
        compose.onNodeWithTag("remote-shutter").assertIsEnabled()
    }
    @Test fun modePickerAndGroupTabsUseCameraValuesWithoutHidingShutter() {
        val mode = ShootingParameter(ShootingSetting.MODE,DeviceProperty(0x500e,4,true,1,listOf(1,2,3,4)))
        var remote by mutableStateOf(com.liuzh.z8transfer.RemoteUiState(open=true,status=RemoteStatus()))
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true),{ action ->
            actions += action
            if (action == RemoteAction.ReadParameters) remote=remote.copy(status=remote.status.copy(parameters=listOf(mode),parametersLoaded=true))
            if (action is RemoteAction.ReadParameterGroup) remote=remote.copy(status=remote.status.copy(parameterGroup=action.group,parameters=emptyList(),parametersLoaded=true))
        },{}) } }
        compose.onNodeWithTag("remote-parameters").performClick()
        compose.onNodeWithTag("parameter-MODE").performClick()
        compose.onNodeWithText("M · 手动").assertIsDisplayed()
        compose.onNodeWithTag("parameter-value-3").performScrollTo().performClick()
        assertEquals(RemoteAction.SetParameter(ShootingSetting.MODE,3),actions.last())
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed().assertIsEnabled()
        compose.onNodeWithTag("parameter-group-VIDEO").performScrollTo().performClick()
        assertEquals(RemoteAction.ReadParameterGroup(ShootingGroup.VIDEO),actions.last())
        compose.onNodeWithTag("remote-shutter").assertIsNotEnabled()
        compose.onNodeWithText("视频设置需先",substring=true).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("parameter-group-COMMON").performScrollTo().performClick()
        compose.onNodeWithTag("remote-shutter").assertIsEnabled()
    }
    @Test fun rangeRulerAutomaticallyAppliesExactKelvinWithinCameraRange() {
        val kelvin = ShootingParameter(ShootingSetting.COLOR_TEMPERATURE,DeviceProperty(0xd01e,4,true,6500,emptyList(),PropertyRange(2500,10000,1)))
        var remote by mutableStateOf(com.liuzh.z8transfer.RemoteUiState(open=true,status=RemoteStatus()))
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true),{ action ->
            actions += action
            if (action is RemoteAction.ReadParameterGroup) remote=remote.copy(status=remote.status.copy(parameterGroup=action.group,parameters=listOf(kelvin),parametersLoaded=true))
        },{}) } }
        compose.onNodeWithTag("remote-parameters").performClick()
        compose.onNodeWithTag("parameter-group-COLOR").performScrollTo().performClick()
        compose.onNodeWithTag("parameter-COLOR_TEMPERATURE").performClick()
        compose.onNodeWithTag("parameter-range-input").assertDoesNotExist()
        val scale = ParameterScale(kelvin)
        compose.onNodeWithTag("parameter-ruler").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) {
            it(scale.indexOf(7601).toFloat())
        }
        compose.waitForIdle()
        assertEquals(RemoteAction.SetParameter(ShootingSetting.COLOR_TEMPERATURE,7601),actions.last())
        assertTrue(actions.filterIsInstance<RemoteAction.SetParameter>().all { kelvin.accepts(it.value) })
    }
    @Test fun stringSizePickerAndCoverageReportRemainReviewable() {
        val size = ShootingParameter(ShootingSetting.IMAGE_SIZE,DeviceProperty(0x5003,0xffff,true,0,emptyList(),currentText="8256x5504",textChoices=listOf("8256x5504","6192x4128")))
        var remote by mutableStateOf(com.liuzh.z8transfer.RemoteUiState(open=true,status=RemoteStatus()))
        val actions = mutableListOf<RemoteAction>()
        compose.setContent { Z8Theme { RemoteCameraContent(remote,RemoteCapabilities(true,true,true,true),{ action ->
            actions += action
            if (action is RemoteAction.ReadParameterGroup) remote=remote.copy(status=remote.status.copy(parameterGroup=action.group,
                parameters=listOf(size),parametersLoaded=true,parameterCoverage="本版接入 65 项设置/状态。\n属性编号：0x5003"))
        },{}) } }
        compose.onNodeWithTag("remote-parameters").performClick()
        compose.onNodeWithTag("parameter-group-QUALITY").performScrollTo().performClick()
        compose.onNodeWithTag("parameter-IMAGE_SIZE").performClick()
        compose.onNodeWithTag("parameter-text-6192x4128").performClick()
        assertEquals(RemoteAction.SetTextParameter(ShootingSetting.IMAGE_SIZE,"6192x4128"),actions.last())
        compose.onNodeWithText("能力").performClick()
        compose.onNodeWithText("本版接入 65 项设置/状态。",substring=true).assertIsDisplayed()
        compose.onNodeWithText("复制完整报告").performClick()
        val clipboard = compose.activity.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        assertTrue(clipboard.primaryClip!!.getItemAt(0).text.toString().contains("0x5003"))
    }

    @Test fun deletingSwipedPreviewTargetsCurrentFileRatherThanInitialFile() {
        val first = photo(1,"A.JPG",PhotoKind.JPEG); val second = photo(2,"B.JPG",PhotoKind.JPEG)
        var removed = emptyList<CameraPhoto>()
        compose.setContent { Z8Theme { TransferContent(connected(listOf(first,second)), {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onDelete = { removed = it.files }) } }
        compose.onNodeWithText("A.JPG").performClick()
        compose.onNodeWithText("下一个").performClick()
        compose.onNodeWithText("删除此文件").performClick()
        compose.onNodeWithContentDescription("确认永久删除相机原文件").performClick()
        compose.onNodeWithText("永久删除 1 个文件").performClick()
        assertEquals(listOf(second),removed)
    }

    @Test fun scanningGalleryStillAllowsSwitchingToRemotePage() {
        var state by mutableStateOf(connected().copy(scanning = true, photosCurrent = false))
        var target: CameraPage? = null
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onPageChange = { target = it; state = state.copy(page = it, scanning = false) }) } }
        compose.onNodeWithTag("open-remote").assertIsEnabled().performClick()
        assertEquals(CameraPage.REMOTE,target)
        compose.onNodeWithTag("file-grid").assertDoesNotExist()
        compose.onNodeWithText("搜索文件名").assertDoesNotExist()
    }

    @Test fun connectedHomeHasNoGalleryAndDownloadsRequiresExplicitPageSelection() {
        var state by mutableStateOf(connected().copy(page = CameraPage.HOME))
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onPageChange = { state = state.copy(page = it) }) } }
        compose.onNodeWithTag("file-grid").assertDoesNotExist()
        compose.onNodeWithText("相机已连接，选择功能").assertIsDisplayed()
        snapshot("v060-home")
        compose.onNodeWithTag("open-photos").performClick()
        compose.onNodeWithTag("file-grid").assertExists()
    }

    @Test fun remoteIsAFullPageWithDirectDownloadsNavigation() {
        val state = connected().copy(page = CameraPage.REMOTE, remoteCapabilities = RemoteCapabilities(true,true,true),
            remote = com.liuzh.z8transfer.RemoteUiState(open = true))
        var target: CameraPage? = null
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onPageChange = { target = it }) } }
        compose.onNodeWithTag("remote-camera").assertIsDisplayed()
        compose.onNodeWithTag("file-grid").assertDoesNotExist()
        compose.onNodeWithTag("browser-tools").assertDoesNotExist()
        snapshot("v060-remote-page")
        compose.onNodeWithText("下载照片").performClick()
        assertEquals(CameraPage.PHOTOS,target)
    }

    @Test fun markedFilterUsesSavedFingerprintsAndSelectionCanToggleMarks() {
        val raw = photo()
        val jpeg = photo(2, "DSC_0002.JPG", PhotoKind.JPEG)
        var state by mutableStateOf(connected(listOf(raw, jpeg)).copy(selected = setOf(raw.key)))
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onMarkSelected = { state = state.copy(marked = setOf(raw.importKey)) }) } }
        compose.onNodeWithTag("mark-selected").performClick()
        compose.onNodeWithContentDescription("已标记 DSC_0001.NEF").assertExists()
        compose.onNodeWithText("已标记", substring = false).performClick()
        compose.onNodeWithText("DSC_0001.NEF").assertExists()
        compose.onNodeWithText("DSC_0002.JPG").assertDoesNotExist()
        snapshot("v090-marked-photos")
    }

    @Test fun rawJpegStrategyShowsActualDownloadCountWithoutChangingDeleteSelection() {
        val raw = photo()
        val jpeg = photo(2, "DSC_0001.JPG", PhotoKind.JPEG)
        var state by mutableStateOf(connected(listOf(raw, jpeg)).copy(selected = setOf(raw.key)))
        var downloads = 0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, { downloads++ }, {}, {}, { null },
            onRawJpegModeChange = { state = state.copy(rawJpegMode = it) }) } }
        compose.onNodeWithText("仅所选文件", substring = true).performClick()
        compose.onNodeWithText("RAW＋JPEG 成对").performClick()
        compose.onNodeWithText("已选 1 个文件").assertExists()
        compose.onNodeWithText("下载 2 个原文件").performClick()
        assertEquals(1, downloads)
        assertEquals(setOf(raw.key), state.selected)
        snapshot("v090-paired-download")
    }

    @Test fun monitoringOverlaysAndFullscreenKeepPreviewAndShutterAvailable() {
        val bitmap = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        compose.setContent { Z8Theme { RemoteCameraContent(com.liuzh.z8transfer.RemoteUiState(open = true, frame = bitmap, status=RemoteStatus(live=true), receivedAt=android.os.SystemClock.elapsedRealtime()),
            RemoteCapabilities(true, true, true, true), {}, {}) } }
        val before = compose.onNodeWithTag("live-view-frame").fetchSemanticsNode().boundsInRoot.height
        compose.onNodeWithTag("monitor-toggle-grid").performClick()
        compose.onNodeWithTag("monitor-grid").assertExists()
        compose.onNodeWithTag("monitor-toggle-zebra").performClick()
        compose.onNodeWithTag("monitor-toggle-histogram").performClick()
        compose.waitUntil(5000) { compose.onAllNodesWithTag("monitor-histogram").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("monitor-zebra").assertExists()
        compose.onNodeWithContentDescription("相机实时取景").assertIsDisplayed()
        compose.onNodeWithTag("monitor-fullscreen").performClick()
        val after = compose.onNodeWithTag("live-view-frame").fetchSemanticsNode().boundsInRoot.height
        assertTrue(after > before)
        compose.onNodeWithTag("remote-shutter").assertIsDisplayed()
        snapshot("v090-monitor-fullscreen")
        compose.onNodeWithText("恢复控件").performClick()
        compose.onNodeWithTag("remote-parameters").assertExists()
    }

    @Test fun recoveryRequiresFreshCameraListAndUsesDedicatedAction() {
        var state by mutableStateOf(connected().copy(pendingDownloadCount=2,photosCurrent=false))
        var resumed=0
        compose.setContent { Z8Theme { TransferContent(state, {}, {}, {}, {}, {}, {}, {}, {}, {}, { null },
            onResumeDownloads={resumed++}) } }
        compose.onNodeWithTag("resume-downloads").assertIsNotEnabled()
        compose.runOnIdle { state=state.copy(photosCurrent=true) }
        compose.onNodeWithTag("resume-downloads").assertIsEnabled().performClick()
        assertEquals(1,resumed)
        compose.runOnIdle { state=state.copy(pendingDownloadCount=0) }
        compose.onNodeWithTag("resume-downloads").assertDoesNotExist()
    }

    private fun snapshot(name: String) {
        val directory = System.getProperty("z8.screenshotDir") ?: return
        val file = File(directory, "$name.png").apply { parentFile?.mkdirs() }
        compose.runOnIdle {
            val view = org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView
                ?: compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
