# 遥控对焦：当前行为、蓝牙与触屏选点

适用：v0.15.1。日期：2026-12-05。

## 当前 App 如何对焦

- AF-ON 向机身发送一次 Nikon `AfDrive (0x90c1)`，等待相机状态恢复；不发送新的对焦坐标，不修改 AF 区域、主体识别或 AF-S / AF-C / MF。
- 勾选「先对焦」时，拍摄前先独立执行上述指令，再用 `0x9207 (0xffffffff, 0)` 以当前焦点拍摄至相机存储卡。未勾选时 App 不先发出 AF 指令。使用标准拍摄回退指令时，相机自身的快门 / AF 配置仍可能影响行为。
- 单点 / 微点沿用机身当前选点；宽区域在机身当前区域内选择；自动区域由机身选择主体；主体识别按机身设置参与，MF 不会因 App 按钮而自动切为 AF。
- App 单击 AF-ON 不等于持续按住机身 AF-ON；不能承诺 AF-C 在指令结束和拍摄之间持续跟踪。App 没有读取到设置时，不猜测用户当前是单点、追眼或鸟类识别。

## 为什么显示不可调

旧版笼统的“未开放”容易被理解为机身没有功能。v0.15.1 区分当前连接属性列表未声明、相机当前状态拒绝、只读权限、数据类型未适配和 App 保留只读。不能从其中一项推断 Z8 所有连接方式都不支持。

对焦模式补充已知的 Nikon `0xd161` 读取路径，并区分它的 AF-A 与 `0xd061` 的 AF-F 标签；只读取相机已声明的属性，只提供其实际返回的已识别选项，写入前复核并回读。

「能力」报告新增 `0x90c1` 自动对焦与 `0x9205` AF 区域移动操作的声明情况。声明不代表已完成坐标适配；本版不发送移动区域指令，也不绘制假的可选对焦框。

## 蓝牙是否可以解决

Nikon 当前官方兼容表列出 Z8 支持 SnapBridge 蓝牙遥控。该模式可以触发对焦、快门等，但不显示实时镜头画面。带实时取景的远程拍摄使用 Wi-Fi，官方帮助明确描述可在画面中移动对焦点。

本 App 尚未实现 Nikon 的蓝牙配对、认证与控制协议，不能把蓝牙当成能自动解锁全部参数的替代接口。接入蓝牙需要独立适配及 Z8 实机验证；哪些参数可调仍由协议和机身状态决定。

触屏选点的下一步应核实当前连接是否声明 `0x9205`，解析已知机型的实时取景坐标空间、裁切、方向与缩放，验证点击位置与机身实际位置一致，再加入能力开关和失败反馈。仅找到操作码不足以安全地声称已支持选点。

## 来源

- [Nikon SnapBridge：兼容相机与功能，Z8](https://nikonimglib.com/snbr/onlinehelp/en/compatible_cameras_44.html)
- [Nikon：蓝牙遥控](https://nikonimglib.com/snbr/onlinehelp/en/remote_control_photography_21.html)
- [Nikon：带实时取景的遥控拍摄](https://nikonimglib.com/snbr/onlinehelp/en/remote_photography_with_live_view_17.html)
- [Nikon Z8：对焦模式、区域与主体识别](https://onlinemanual.nikonimglib.com/z8/en/focus_31.html)
- [libgphoto2：Nikon 操作码](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/ptp.h)
- [libgphoto2：AF 模式枚举与 ChangeAfArea](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/config.c)
