package com.liuzh.z8transfer.core

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

/** Camera operations advertised by this connection; capabilities are never inferred from model name. */
data class RemoteCapabilities(val liveView: Boolean = false, val capture: Boolean = false, val autofocus: Boolean = false,
    val parameters: Boolean = false, val focusPoint: Boolean = false) {
    val available: Boolean get() = liveView || capture
}
data class CaptureReceipt(val ready: Boolean, val message: String)
interface RemoteCamera {
    val capabilities: RemoteCapabilities
    val parameterCoverage: String? get() = null
    val liveViewInfo: LiveViewInfo? get() = null
    suspend fun startLiveView()
    suspend fun stopLiveView()
    suspend fun frame(): ByteArray?
    suspend fun focus()
    suspend fun focusAt(point: FocusPoint, geometry: LiveViewGeometry, autofocus: Boolean) {
        error("本 App 尚未适配当前连接的触摸选点")
    }
    suspend fun capture(autofocus: Boolean, onAccepted: () -> Unit = {}): CaptureReceipt
    suspend fun readParameters(): List<ShootingParameter> = emptyList()
    suspend fun readParameterGroup(group: ShootingGroup): List<ShootingParameter> = readParameters().filter { it.setting.group == group }
    suspend fun setParameter(setting: ShootingSetting, value: Long): List<ShootingParameter> = error("当前连接未开放参数调节")
    suspend fun setTextParameter(setting: ShootingSetting, value: String): List<ShootingParameter> = error("当前连接未开放文本参数调节")
    suspend fun close()
}

/** A well-formed reply is not itself a transport failure. Some codes invalidate the session. */
internal class RemoteCommandRejected(val code: Int, action: String) : IOException("$action：${remoteError(code)}") {
    val sessionIntact get() = code != 0x2003 && code != 0x2004 // SessionNotOpen, InvalidTransactionID
}

/** Nikon command numbers/parameter meanings checked against libgphoto2 camlibs/ptp2/ptp.h.
 * This implements control sequences only; the transport owns serialization and network/USB framing.
 * Capture always targets the memory card and is issued exactly once, including on ambiguous I/O errors.
 */
class NikonRemoteCamera(private val operations: Set<Int>, private val properties: Set<Int>? = null,
    private val dataCommand: (suspend (Int, IntArray, ByteArray) -> PtpReply)? = null,
    private val clockNanos: () -> Long = System::nanoTime,
    private val command: suspend (Int, IntArray) -> PtpReply) : RemoteCamera {
    override val capabilities = RemoteCapabilities(
        liveView = setOf(0x9201, 0x9202, 0x9203).all(operations::contains),
        capture = 0x9207 in operations || 0x100e in operations,
        autofocus = 0x90c1 in operations,
        parameters = 0x1014 in operations,
        focusPoint = 0x9205 in operations && setOf(0x9201,0x9202,0x9203).all(operations::contains),
    )
    private val gate = Mutex()
    private var controlOwned = false
    private var live = false
    private var startAttempted = false
    private var recovering = false
    override var liveViewInfo: LiveViewInfo? = null
        private set
    private var frameAtNanos = 0L
    private var frameDiagnostics = "尚未收到实时帧"
    private var vendorProperties: Set<Int> = emptySet()
    private var vendorPropertiesRead = false
    private var discoveryNotes = emptyList<String>()
    override val parameterCoverage: String get() {
        val known = properties.orEmpty() + vendorProperties
        return buildString {
            append("本版接入 ${ShootingSetting.entries.size} 项设置/状态；机身声明其中 ${ShootingSetting.entries.count { it.codes.any(known::contains) }} 项。")
            append("发现 ${known.size} 个相机属性，未列出的属性不写入。\n")
            append("AF 驱动 0x90c1：${if (0x90c1 in operations) "当前连接已声明" else "当前连接未声明"}。\n")
            append("对焦区域移动 0x9205：${if (0x9205 in operations) "当前连接已声明；识别实时帧坐标后启用点选" else "当前连接未声明，不能据此判断机身所有连接均不支持"}。\n")
            append("实时坐标：${liveViewInfo?.geometry ?: "尚无可识别的坐标，保留实时监看"}。\n")
            append("实时帧诊断：$frameDiagnostics。\n")
            append("AF-ON 触发一次机身 AF，沿用机身 AF 区域与主体识别；不保证持续 AF-C 跟踪。蓝牙控制尚未接入本 App。\n")
            ShootingGroup.entries.forEach { group ->
                val items = ShootingSetting.entries.filter { it.group == group && it.codes.any(known::contains) }
                append(group.title + "：" + items.joinToString("、") { it.title } + "\n")
            }
            if (discoveryNotes.isNotEmpty()) append(discoveryNotes.joinToString("\n") + "\n")
            append("属性编号：" + known.sorted().joinToString(",") { "0x${it.toString(16)}" })
        }
    }
    private suspend fun send(op: Int, vararg args: Int) = command(op, args)
    private fun PtpReply.ok(action: String): PtpReply {
        if (code != 0x2001) throw RemoteCommandRejected(code, action)
        return this
    }
    // Retry only idempotent cleanup, and only after the camera explicitly returned DeviceBusy.
    // Never retry an ambiguous socket write, a shutter press or a file operation here.
    private suspend fun cleanupCommand(op: Int, vararg args: Int): PtpReply {
        var reply = send(op, *args)
        for (wait in listOf(150L, 350L)) {
            if (reply.code != 0x2019) break
            delay(wait)
            reply = send(op, *args)
        }
        return reply
    }

    private suspend fun prepare() {
        if (!controlOwned && 0x90c2 in operations) {
            val reply = send(0x90c2, 1)
            // Some Nikon bodies reject changing mode while already under control.
            if (reply.code != 0xa003) reply.ok("进入遥控模式")
            controlOwned = reply.code == 0x2001
        }
    }
    private suspend fun ready(attempts: Int = 20) {
        if (0x90c8 !in operations) return
        repeat(attempts) {
            val reply = send(0x90c8)
            if (reply.code == 0x2001) return
            if (reply.code != 0x2019) reply.ok("检查相机状态")
            delay(150)
        }
        throw IOException("相机仍在处理，请检查曝光时间、对焦及存储卡状态")
    }
    private suspend fun start() {
        check(capabilities.liveView) { "当前连接未开放实时取景" }
        liveViewInfo = null
        prepare(); ready()
        startAttempted = true
        val reply = send(0x9201)
        if (reply.code != 0x2019) reply.ok("开启实时取景")
        ready()
        live = true
    }
    override suspend fun startLiveView() = gate.withLock { if (!live) start(); recovering = false }
    override suspend fun stopLiveView() = gate.withLock { stop() }
    private suspend fun stop() {
        liveViewInfo = null
        if (!startAttempted) return
        // NotLiveView means there is already nothing to stop.
        val reply = cleanupCommand(0x9202)
        if (reply.code != 0xa00b) reply.ok("结束实时取景")
        live = false; startAttempted = false; recovering = false
    }
    override suspend fun frame(): ByteArray? = gate.withLock {
        check(live) { "请先开启实时取景" }
        val reply = send(0x9203)
        when (reply.code) {
            0x2019, 0xa004 -> null // Completed transaction, no image ready yet.
            0xa00b -> {
                check(!recovering) { "相机已结束实时取景，请重新开启" }
                // A shutter release may stop live view. Restart the stream once, never the shutter.
                recovering = true; live = false; start(); null
            }
            else -> {
                reply.ok("读取实时画面")
                val jpeg = liveViewJpeg(reply.data)
                liveViewInfo = liveViewInfo(reply.data, jpeg)
                frameDiagnostics = liveViewFocusDiagnostics(reply.data,jpeg)
                frameAtNanos = clockNanos()
                recovering = false
                jpeg
            }
        }
    }
    private suspend fun autofocus() {
        check(capabilities.autofocus) { "当前连接未开放自动对焦，请在相机上对焦" }
        prepare(); ready()
        send(0x90c1).ok("自动对焦")
        ready(40)
    }
    override suspend fun focus() = gate.withLock { autofocus() }

    override suspend fun focusAt(point: FocusPoint, geometry: LiveViewGeometry, autofocus: Boolean) = gate.withLock {
        check(capabilities.focusPoint) { "当前连接未声明触摸选点操作；不代表机身没有此功能" }
        require(point.valid) { "对焦位置无效" }
        fun validateFrame() {
            check(live && liveViewInfo?.geometry == geometry && clockNanos() - frameAtNanos in 0..2_500_000_000L) {
                "取景坐标已变化或画面过期，请等待新画面后重新点选"
            }
        }
        validateFrame()
        check(!autofocus || capabilities.autofocus) { "当前连接未声明 AF 驱动，可选择仅移动对焦点" }
        prepare(); ready(); validateFrame()
        val (x,y) = geometry.cameraPoint(point)
        // One explicit coordinate command; no retry, shutter, mode change or inferred capability.
        try { send(0x9205,x,y).ok("移动对焦点") }
        catch (cancelled: CancellationException) { throw cancelled }
        catch (error: IOException) { throw IOException("选点未确认：${error.message}。请核对机身；不会自动重发",error) }
        if (autofocus) {
            try { this.autofocus() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { throw IOException("选点指令已接受，但自动对焦未完成：${error.message}",error) }
        }
        Unit
    }

    private suspend fun parameter(setting: ShootingSetting): ShootingParameter {
        var lastReason = setting.readOnlyNote?.takeUnless { it == "状态信息" }?.let { "本 App 尚未适配此项：$it" } ?: "当前连接的属性列表未声明此设置；不代表机身不支持"
        var readOnly: ShootingParameter? = null
        for (code in setting.codes) {
            if (properties != null && code !in properties && code !in vendorProperties) continue
            val reply = send(0x1014, code)
            if (reply.code != 0x2001) { lastReason = remoteError(reply.code); continue }
            val property = try { DeviceProperty.parse(reply.data, code) }
                catch (error: Exception) { lastReason = error.message ?: "相机参数数据不可识别"; continue }
            if (setting.type == 0 && property.type !in 1..6 || setting.type != 0 && property.type != setting.type) {
                lastReason = "相机返回的参数类型暂不支持"; continue
            }
            val item = ShootingParameter(setting, property,
                if (0x1016 !in operations || dataCommand == null) "当前连接未开放参数写入" else null)
            if (item.editable) return item
            if (readOnly == null) readOnly = item
        }
        return readOnly ?: ShootingParameter(setting, reason = lastReason)
    }
    private suspend fun discoverProperties() {
        if (vendorPropertiesRead) return
        val notes = mutableListOf<String>()
        for (op in listOf(0x90ca,0x9439).filter(operations::contains)) {
            val reply = if (op == 0x9439) send(op,0xd) else send(op)
            if (reply.code != 0x2001) { notes += "扩展属性发现：${remoteError(reply.code)}"; continue }
            val codes = try {
                val p = java.nio.ByteBuffer.wrap(reply.data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                val count = p.int.toLong() and 0xffffffffL
                val width = if (op == 0x9439) 4 else 2
                require(count <= 8192 && count * width == p.remaining().toLong()) { "扩展属性列表长度无效" }
                List(count.toInt()) { if (width == 4) p.int else p.short.toInt() and 0xffff }.toSet().also {
                    require(it.all { code -> code > 0 }) { "扩展属性编号无效" }
                }
            } catch (_: Exception) { notes += "扩展属性列表不可解析，保留标准属性"; emptySet() }
            vendorProperties = vendorProperties + codes
        }
        discoveryNotes = notes; vendorPropertiesRead = true
    }
    private suspend fun parameters(group: ShootingGroup): List<ShootingParameter> {
        discoverProperties()
        return ShootingSetting.entries.filter { it.group == group }.map { parameter(it) }
    }
    override suspend fun readParameters(): List<ShootingParameter> = readParameterGroup(ShootingGroup.COMMON)
    override suspend fun readParameterGroup(group: ShootingGroup): List<ShootingParameter> = gate.withLock {
        check(capabilities.parameters) { "当前连接未开放拍摄参数读取" }
        prepare(); ready()
        parameters(group)
    }
    override suspend fun setParameter(setting: ShootingSetting, value: Long): List<ShootingParameter> = gate.withLock {
        setValue(setting,value,null)
    }
    override suspend fun setTextParameter(setting: ShootingSetting, value: String): List<ShootingParameter> = gate.withLock {
        setValue(setting,null,value)
    }
    private suspend fun setValue(setting: ShootingSetting, value: Long?, text: String?): List<ShootingParameter> {
        check(capabilities.parameters && 0x1016 in operations && dataCommand != null) { "当前连接未开放参数调节" }
        prepare(); ready()
        discoverProperties()
        // Revalidate mode, lens, data type, access and supported values immediately before writing.
        val item = parameter(setting)
        check(item.editable && if (text != null) text in item.property?.textChoices.orEmpty() else value != null && item.accepts(value)) {
            item.explanation ?: "参数选项已变化，请刷新后重新选择"
        }
        val property = checkNotNull(item.property)
        if (if (text != null) property.currentText != text else property.current != value) {
            val data = if (text != null) property.encodeText(text) else property.encode(checkNotNull(value))
            val reply = try { checkNotNull(dataCommand).invoke(0x1016, intArrayOf(property.code), data) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { throw IOException("参数写入结果未确认，请刷新参数或重新连接后核对机身；不会自动重发", error) }
            reply.ok("设置${setting.title}")
            ready()
        }
        val actual = parameters(setting.group)
        val confirmed = actual.first { it.setting == setting }.property
        if (confirmed?.code != property.code || confirmed.type != property.type ||
            (if (text != null) confirmed.currentText != text else confirmed.current != value))
            throw ParameterVerificationException(actual, "相机尚未确认所选${setting.title}，已显示重新读取的当前值；请检查模式和参数锁定")
        return actual
    }
    override suspend fun capture(autofocus: Boolean, onAccepted: () -> Unit): CaptureReceipt = gate.withLock {
        check(capabilities.capture) { "当前连接未开放遥控拍照" }
        prepare(); ready()
        if (autofocus) autofocus()
        // 0xffffffff: use existing focus. Destination 0: camera memory card.
        // No retry or fallback after issuing this operation: timeouts may follow a real exposure.
        val reply = try {
            if (0x9207 in operations) send(0x9207, -1, 0) else send(0x100e, 0, 0)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            throw CaptureUncertainException("拍照结果未确认，请先检查相机或退出遥控刷新列表，避免重复拍摄", error)
        }
        reply.ok("拍照指令")
        onAccepted()
        try {
            ready(300)
            CaptureReceipt(true, "拍照指令已接受，原片保存目标为相机存储卡")
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            CaptureReceipt(false, "拍照指令已接受，完成状态未确认：${error.message}。请先检查相机，再退出遥控刷新列表")
        }
    }
    override suspend fun close() = gate.withLock {
        var failure: Exception? = null
        try { stop() } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) { failure = error }
        if (controlOwned) {
            try { cleanupCommand(0x90c2, 0).ok("释放相机控制") ; controlOwned = false }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { if (failure == null) failure = error }
        }
        failure?.let { throw it }
        Unit
    }
}

fun remoteError(code: Int): String = when (code) {
    0x2019 -> "相机忙，请稍后重试"
    0x2005 -> "当前连接不支持此功能"
    0x200a -> "相机在当前连接 / 状态下拒绝读取此属性（0x200a）；不代表机身没有此功能"
    0x201b -> "相机不接受此参数的数据格式，请刷新或重新连接"
    0x201c -> "相机不接受此参数值，请刷新可用选项"
    0x201d -> "相机拒绝了请求参数，请刷新并检查机身模式和镜头"
    0x200c -> "存储卡已满"
    0x200f -> "访问被拒绝，请检查相机连接及控制模式"
    0xa002 -> "未能合焦，请检查镜头与对焦模式"
    0xa004 -> "当前相机状态不允许此操作，请检查照片/视频开关、菜单和连接模式"
    0xa00b -> "相机未处于实时取景状态"
    else -> "相机返回 0x${code.toString(16)}"
}

class ParameterVerificationException(val actual: List<ShootingParameter>, message: String) : IOException(message)

/** Nikon live-view data includes a model-specific header before the JPEG. */
fun liveViewJpeg(payload: ByteArray): ByteArray {
    require(payload.size in 4..8 * 1024 * 1024) { "实时画面长度无效或超过 8 MiB" }
    val start = (0..minOf(payload.size - 4, 65535)).firstOrNull {
        payload[it] == 0xff.toByte() && payload[it + 1] == 0xd8.toByte() && payload[it + 2] == 0xff.toByte()
    } ?: throw IOException("相机实时数据中没有可识别的 JPEG")
    var end = payload.lastIndex - 1
    while (end > start + 2 && !(payload[end] == 0xff.toByte() && payload[end + 1] == 0xd9.toByte())) end--
    require(end > start + 2) { "实时画面不完整，请重新开启取景" }
    return payload.copyOfRange(start, end + 2)
}
