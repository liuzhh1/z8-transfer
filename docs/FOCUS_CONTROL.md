# 遥控对焦：当前行为、蓝牙与触屏选点

适用：v0.16.0。日期：2026-12-07。

## 手机实时选点（v0.16.0）

通过 Wi-Fi 进入「遥控拍摄」，等待实时画面与对焦坐标就绪。在画面下方选择「点按：选点＋AF」或「点按：仅选点」，然后点击实际图像区域。前者先移动对焦点再触发一次 AF；后者只移动，不触发 AF。两者都不会拍照，也不会替用户改变 AF 模式、区域模式、主体识别或照片/视频开关。

- 黄框标示本次请求位置，红框表示请求失败；白框来自相机返回的 AF 区域，不保证与点击位置完全重合（机身可吸附到有效点或选择主体）。这些颜色均不表示已确认光学合焦。状态栏显示处理中、指令已接受或具体失败原因；全屏仍显示选点状态。
- AF 驱动失败时明确提示选点指令可能已经被接受，不把整个过程误报为完全未执行。相机返回忙、拒绝、通信中断时不会自动重发选点或 AF。
- 仅在当前连接声明 `0x9205`、实时取景可用且本帧坐标可解析时开放选点；未知头格式保留实时监看和独立 AF-ON。不能据此推断 Z8 不支持。
- 解析常见 Nikon 64/128/384/1024 字节帧头；JPEG SOF 尺寸必须与帧头匹配，整幅大小、显示区域、中心、宽高比和方向必须有效。基于机身返回的显示裁切与中心换算到全图坐标，不把手机像素直接当成机身像素。
- 按帧头方向旋转图像并逆变换点击坐标；手机横竖屏、参数面板和全屏改变可用区域后，按实际等比显示矩形重新计算，黑边点击无效。
- 暂停、过期画面（2.5 秒）、正在执行操作时禁用选点；执行前再次检查当前帧几何和时效，裁切或方向已变化则要求重新点选。连续点击不会排队触发多次动作。

尚无真实 Z8/目标手机的连接验证。当前实现和测试覆盖的是已识别帧头与模拟协议，不能保证每个固件/连接都会返回同一布局。如提示坐标未识别，可在「拍摄参数 → 能力 → 复制完整报告」提供操作声明、帧前缀长度和几何字段；报告不包含画面字节。需以机身对焦框和实际照片验证点位、AF-S/AF-C、主体识别与裁切/放大效果。

## 当前 App 如何对焦

- AF-ON 向机身发送一次 Nikon `AfDrive (0x90c1)`，等待相机状态恢复；不发送新的对焦坐标，不修改 AF 区域、主体识别或 AF-S / AF-C / MF。
- 勾选「先对焦」时，拍摄前先独立执行上述指令，再用 `0x9207 (0xffffffff, 0)` 以当前焦点拍摄至相机存储卡。未勾选时 App 不先发出 AF 指令。使用标准拍摄回退指令时，相机自身的快门 / AF 配置仍可能影响行为。
- 单点 / 微点沿用机身当前选点；宽区域在机身当前区域内选择；自动区域由机身选择主体；主体识别按机身设置参与，MF 不会因 App 按钮而自动切为 AF。
- App 单击 AF-ON 不等于持续按住机身 AF-ON；不能承诺 AF-C 在指令结束和拍摄之间持续跟踪。App 没有读取到设置时，不猜测用户当前是单点、追眼或鸟类识别。

## 为什么显示不可调

旧版笼统的“未开放”容易被理解为机身没有功能。v0.15.1 区分当前连接属性列表未声明、相机当前状态拒绝、只读权限、数据类型未适配和 App 保留只读。不能从其中一项推断 Z8 所有连接方式都不支持。

对焦模式补充已知的 Nikon `0xd161` 读取路径，并区分它的 AF-A 与 `0xd061` 的 AF-F 标签；只读取相机已声明的属性，只提供其实际返回的已识别选项，写入前复核并回读。

「能力」报告列出 `0x90c1` 自动对焦与 `0x9205` AF 区域移动操作声明，并附当前帧坐标解析状态。声明操作码本身不足以启用选点，必须通过帧几何校验。

## 蓝牙是否可以解决

Nikon 当前官方兼容表列出 Z8 支持 SnapBridge 蓝牙遥控。该模式可以触发对焦、快门等，但不显示实时镜头画面。带实时取景的远程拍摄使用 Wi-Fi，官方帮助明确描述可在画面中移动对焦点。

本 App 尚未实现 Nikon 的蓝牙配对、认证与控制协议，不能把蓝牙当成能自动解锁全部参数的替代接口。接入蓝牙需要独立适配及 Z8 实机验证；哪些参数可调仍由协议和机身状态决定。

本版使用 Wi-Fi PTP/IP 的现有会话发送坐标和 AF，不增加蓝牙依赖。USB 实验 PTP 走同一能力检查；默认 Android 系统 MTP 仍没有这组接口。尚未实现持续按住 AF-ON、光学合焦判定或自动追踪主体控制。

## 来源

- [Nikon SnapBridge：兼容相机与功能，Z8](https://nikonimglib.com/snbr/onlinehelp/en/compatible_cameras_44.html)
- [Nikon：蓝牙遥控](https://nikonimglib.com/snbr/onlinehelp/en/remote_control_photography_21.html)
- [Nikon：带实时取景的遥控拍摄](https://nikonimglib.com/snbr/onlinehelp/en/remote_photography_with_live_view_17.html)
- [Nikon Z8：对焦模式、区域与主体识别](https://onlinemanual.nikonimglib.com/z8/en/focus_31.html)
- [libgphoto2：Nikon 操作码](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/ptp.h)
- [libgphoto2：AF 模式枚举与 ChangeAfArea](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/config.c)
- [digiCamControl：Nikon 帧头字段（固定参考提交）](https://github.com/dukus/digiCamControl/blob/c420d401483799c16c60bda8ced1269a28a76e90/CameraControl.Devices/Nikon/NikonD500Base.cs)
- [DslrDashboard：显示裁切与对焦坐标](https://github.com/deas/dslrdashboard/blob/master/DslrDashboard/src/com/dslr/dashboard/PtpLiveViewObject.java)
