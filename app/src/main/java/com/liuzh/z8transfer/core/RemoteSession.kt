package com.liuzh.z8transfer.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.selects.onTimeout
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

sealed interface RemoteAction {
    data object Start : RemoteAction
    data object Pause : RemoteAction
    data object Focus : RemoteAction
    data class FocusAt(val point: FocusPoint, val geometry: LiveViewGeometry, val autofocus: Boolean = true) : RemoteAction
    data class Capture(val autofocus: Boolean) : RemoteAction
    data object ReadParameters : RemoteAction
    data class ReadParameterGroup(val group: ShootingGroup) : RemoteAction
    data class SetParameter(val setting: ShootingSetting, val value: Long) : RemoteAction
    data class SetTextParameter(val setting: ShootingSetting, val value: String) : RemoteAction
}
data class RemoteStatus(val busy: Boolean = false, val live: Boolean = false,
    val message: String = "", val error: String? = null, val captureBlocked: Boolean = false,
    val parameters: List<ShootingParameter> = emptyList(), val parametersLoaded: Boolean = false,
    val parameterGroup: ShootingGroup = ShootingGroup.COMMON, val parameterCoverage: String? = null,
    val focusRequest: FocusRequest? = null,
    val quickParameters: List<ShootingParameter> = emptyList())
class CaptureUncertainException(message: String, cause: Throwable) : IOException(message, cause)

/** One foreground session serializes frame polling, focus and shutter. No shutter is replayed. */
class RemoteSession(private val camera: RemoteCamera) {
    private val actions = Channel<RemoteAction>(1)
    private val pending = AtomicBoolean(false)
    fun submit(action: RemoteAction): Boolean {
        if (!pending.compareAndSet(false, true)) return false
        if (actions.trySend(action).isSuccess) return true
        pending.set(false); return false
    }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    suspend fun run(onState: (RemoteStatus) -> Unit, onFrame: suspend (ByteArray) -> Unit,
        onAccepted: () -> Unit, onCleanupFailure: (Exception) -> Unit) {
        var status = RemoteStatus()
        fun publish(value: RemoteStatus) {
            status = if (value.parametersLoaded && value.parameterGroup == ShootingGroup.COMMON)
                value.copy(quickParameters = value.parameters) else value
            onState(status)
        }
        suspend fun execute(action: RemoteAction) {
            if (action is RemoteAction.Capture && status.captureBlocked) { pending.set(false); return }
            val group = when (action) {
                RemoteAction.ReadParameters -> ShootingGroup.COMMON
                is RemoteAction.ReadParameterGroup -> action.group
                is RemoteAction.SetParameter -> action.setting.group
                is RemoteAction.SetTextParameter -> action.setting.group
                else -> null
            }
            if (group != null && (group != status.parameterGroup ||
                    action == RemoteAction.ReadParameters || action is RemoteAction.ReadParameterGroup))
                status = status.copy(parameters = emptyList(), parametersLoaded = false, parameterGroup = group)
            if (action is RemoteAction.FocusAt) status = status.copy(focusRequest =
                FocusRequest(action.point,action.geometry,FocusRequestPhase.SENDING))
            else if (action == RemoteAction.Start || action == RemoteAction.Pause || group != null || action is RemoteAction.Capture)
                status = status.copy(focusRequest = null)
            publish(status.copy(busy = true, error = null, message = when (action) {
                RemoteAction.Start -> "正在开启实时取景…"
                RemoteAction.Pause -> "正在暂停取景…"
                RemoteAction.Focus -> "正在自动对焦…"
                is RemoteAction.FocusAt -> if (action.autofocus) "正在选点并自动对焦…" else "正在移动对焦点…"
                is RemoteAction.Capture -> "正在发送拍照指令…"
                RemoteAction.ReadParameters -> "正在读取相机拍摄参数…"
                is RemoteAction.ReadParameterGroup -> "正在读取${action.group.title}参数…"
                is RemoteAction.SetParameter -> "正在设置${action.setting.title}并核对相机…"
                is RemoteAction.SetTextParameter -> "正在设置${action.setting.title}并核对相机…"
            }))
            try {
                when (action) {
                    RemoteAction.Start -> { camera.startLiveView(); publish(status.copy(live = true, message = "实时画面传输中")) }
                    RemoteAction.Pause -> { camera.stopLiveView(); publish(status.copy(live = false, message = "实时取景已暂停")) }
                    RemoteAction.Focus -> { camera.focus(); publish(status.copy(message = "AF 指令已完成，请检查取景画面确认焦点")) }
                    is RemoteAction.FocusAt -> {
                        check(status.live) { "请先开启实时取景再点选" }
                        camera.focusAt(action.point,action.geometry,action.autofocus)
                        publish(status.copy(focusRequest = status.focusRequest?.copy(phase = FocusRequestPhase.ACCEPTED),
                            message = if (action.autofocus) "选点与 AF 指令已完成，合焦请以画面为准" else "选点指令已接受，未触发 AF"))
                    }
                    RemoteAction.ReadParameters -> publish(status.copy(parameters = camera.readParameters(),
                        parametersLoaded = true, parameterCoverage = camera.parameterCoverage, message = "已读取相机拍摄参数"))
                    is RemoteAction.ReadParameterGroup -> publish(status.copy(parameters = camera.readParameterGroup(action.group),
                        parametersLoaded = true,parameterCoverage = camera.parameterCoverage,message = "已读取${action.group.title}参数"))
                    is RemoteAction.SetParameter -> publish(status.copy(parameters = camera.setParameter(action.setting, action.value),
                        parametersLoaded = true,parameterCoverage = camera.parameterCoverage,message = "${action.setting.title}已由相机确认"))
                    is RemoteAction.SetTextParameter -> publish(status.copy(parameters = camera.setTextParameter(action.setting, action.value),
                        parametersLoaded = true,parameterCoverage = camera.parameterCoverage,message = "${action.setting.title}已由相机确认"))
                    is RemoteAction.Capture -> {
                        val receipt = camera.capture(action.autofocus) {
                            onAccepted()
                            publish(status.copy(message = "拍照指令已接受，等待相机处理…"))
                        }
                        publish(status.copy(message = receipt.message, captureBlocked = !receipt.ready))
                    }
                }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) {
                if (action is RemoteAction.FocusAt) status = status.copy(focusRequest = status.focusRequest?.copy(phase = FocusRequestPhase.FAILED))
                if (error is ParameterVerificationException) status = status.copy(parameters = error.actual, parametersLoaded = true)
                else if (group != null) status = status.copy(parameters = emptyList(), parametersLoaded = false)
                publish(status.copy(message = if (error is CaptureUncertainException) "拍照结果未确认" else "操作未完成", error = error.message ?: "相机遥控失败",
                    captureBlocked = status.captureBlocked || error is CaptureUncertainException))
            } finally { pending.set(false); publish(status.copy(busy = false)) }
        }
        try {
            if (camera.capabilities.liveView) execute(RemoteAction.Start)
            else publish(status.copy(message = "当前连接支持遥控拍照，未开放实时取景"))
            var failures = 0
            var emptyFrames = 0
            var nextAction: RemoteAction? = null
            while (true) {
                currentCoroutineContext().ensureActive()
                val action = nextAction ?: if (status.live) actions.tryReceive().getOrNull() else actions.receive()
                nextAction = null
                if (action != null) { execute(action); failures = 0; emptyFrames = 0 }
                if (status.live) {
                    val before = System.nanoTime()
                    try {
                        val bytes = camera.frame()
                        if (bytes != null) { onFrame(bytes); failures = 0; emptyFrames = 0 }
                        else if (++emptyFrames > 120) throw IOException("相机长时间未提供画面，请重新开启取景")
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (error: Exception) {
                        if (++failures >= 3) {
                            runCatching { camera.stopLiveView() }.onFailure { if (it is CancellationException) throw it }
                            publish(status.copy(live = false, focusRequest = null, error = error.message ?: "实时画面传输中断"))
                        }
                    }
                    // Wake for a user command instead of making it wait for the next 8 Hz frame tick.
                    nextAction = select {
                        actions.onReceive { it }
                        onTimeout((125L - (System.nanoTime() - before) / 1_000_000).coerceAtLeast(20)) { null }
                    }
                }
            }
        } finally {
            actions.close()
            withContext(NonCancellable) {
                try { camera.close() } catch (error: Exception) { onCleanupFailure(error) }
            }
        }
    }
}
