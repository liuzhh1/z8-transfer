# 版本历史

## v0.17.6 · 2026-12-08

- 标尺、半圆拨盘和透明度的设置只在相应调参控件内显示。参数总览、枚举列表和不可用页面不显示该入口。
- 直方图保留最近有效结果，斑马纹与峰值匹配实际分析的帧，三分网格按取景边界独立绘制。
- 补充固定只读与条件不可写项目的核查，记录计划验证的参数和开放条件。

## v0.17.5 · 2026-12-08

- 单击参数展开 / 收起，半圆拨盘和标尺紧贴底部参数栏；移除独立编辑框及确认按钮，设置入口移至中心。
- 合法档位改变后自动提交；逐条写入并回读，同参数等待值合并，失败或会话结束清空队列；快门和对焦不排队重放。
- 进入遥控复用有效连接，缺少配置或失败时内联提示，主动配置才打开 Wi-Fi 设置。
- 修复回读中断连续手势、同步状态清理与标尺校正反馈问题。
- 发布用户提供的完整独立 Beta APK，沿用原 Beta 证书；339 项测试通过。

## v0.17.4 · 2026-12-08

- 调参控件停靠到常用参数行正上方，按内容计算高度。
- 长按参数展开，长按另一参数切换，再次长按或“收起”关闭。
- 保留取景、参数行和快门的固定布局；淡入上移、淡出下移、弹簧高度和颜色过渡。
- 取景更新不重启动画，退出期间继续防止误触对焦；跨分组使用缓存常用参数。

## v0.17.3 · 2026-12-08

- 接入独立半圆参数拨盘，固定金色指针、旋转刻度与切线标签。
- 连续角度拖动、真实档位边界、触觉反馈和松手弹簧吸附。
- 半圆外透明合成，调参叠层在取景内居中，保留确认写入、设置偏好和快门。
- 沿用 Release / Beta 证书；版本号升级至 0.17.3 / 25。

## v0.17.2 · 2026-12-08

- 合入用户更新的调参控件设置：标尺 / 拨盘与透明度统一放入“设置”弹窗，关闭后恢复简洁编辑面板。
- 透明度只应用于标尺背景或圆形拨盘，标题、参数值和确认栏保持不透明；使用“控件透明度”百分比表达。
- 拨盘显示相机实际档位刻度与文字标签，十二点固定指针，调整每档转角。
- 沿用 v0.17.1 响应式布局、草稿确认交互及原 Release / Beta 签名。


## v0.17.1 · 2026-12-08

- 合入用户提供的参数叠层修改：在取景区域内显示参数面板，保留取景与快门；增加标尺 / 拨盘切换、背景透明度和偏好保存。
- 编辑参数期间暂停画面点选对焦，防止调整控件时误触对焦。
- 修复小屏、大字体下编辑区域过矮，以及横屏大字体时参数入口被挤压的问题；横屏操作区自适应字号，说明可滚动，参数入口固定保留。
- 增加真实拨盘拖动、确认后才写相机、偏好重建恢复及叠层边界回归。
- 沿用 v0.17.0 的私有 Release / 独立 Beta 签名和传输恢复逻辑。


## v0.17.0 · 2026-12-08

- 新增不可调试的私有签名 Release 与独立 Beta 分发，Release 缺少私有配置或使用公开测试证书时拒绝打包。
- 下载队列持久化；重连扫描后恢复匹配的剩余文件，按声明的 PTP/MTP 能力分段续传，逐段落盘并记录偏移。
- PTP 文件身份改用原始日期字符串，保留显示时间；兼容迁移旧版时区相关去重键。
- 相册发布增加可恢复日志与事务台账，覆盖发布前后退出窗口。
- FTP 增加绝对认证时限、每 IP / 总未登录连接限制及限流。
- 预览缓存计入新文件预算；扫描和界面排序增量归并；节流字节进度，复用结果快照与统计。
- 监看分析绑定确切源帧、帧号和时间，停流或换帧不显示旧空间叠层。

限制与恢复操作见 [传输恢复与发布安全](docs/RELIABLE_TRANSFERS.md)。


[逐版更新说明与测试包校验](docs/releases/README.md) · [五张功能介绍](docs/posters/README.md) · [完整页面指南](docs/FEATURE_GUIDE.md)

日期为各版本验证记录中的日期。源码链接指向该版本对应的提交，验证记录列出测试结果、安装包校验和及待验证项目。已发布的 Android 测试 APK 可在 [GitHub Releases](https://github.com/liuzhh1/z8-transfer/releases) 下载。

| 版本 | 日期 | 主要变更 | 源码与验证 |
| --- | --- | --- | --- |
| v0.16.1 | 2026-12-07 | 修复新帧误判导致的选点提示/对焦框闪动与手势中断；即时选点反馈、指令唤醒、常用参数自动加载及跨类别保留。 | [更新与验证](docs/releases/v0.16.1.md) |
| v0.16.0 | 2026-12-07 | 实时取景点选、选点＋AF / 仅选点、机身区域显示，校验裁切方向与画面时效；失败反馈不误报合焦。 | [更新与验证](docs/releases/v0.16.0.md) |
| v0.15.2 | 2026-12-05 | 工具栏、底部导航、照片网格和选片操作栏同步平滑过渡，避免系统栏切换带来二次布局跳动，保留浏览位置与反向恢复。 | [更新与验证](docs/releases/v0.15.2.md) |
| v0.15.1 | 2026-12-05 | 参数设置避让软键盘、自适应标题和长值，增加展开设置与固定确认；改进未开放原因和 AF 能力报告，补充 Nikon 对焦模式读取兼容。 | [更新与验证](docs/releases/v0.15.1.md) |
| v0.15.0 | 2026-12-05 | 紧凑照片网格、快速滚动浮现并自动隐藏的细手柄；深色相机遥控、常用参数快捷入口、吸附标尺与确认回读；256 档亮度 / RGB 直方图和可调阈值细斑马纹。 | [更新与验证](docs/releases/v0.15.0.md) |
| v0.14.0 | 2026-12-05 | 进入下载照片前选择今天、昨天、最近 7 天、全部或指定日期范围，可组合格式、文件名和已识别的存储卡。扫描时仅加入匹配文件；支持停止继续加载，使用已有结果选片和下载。USB / Wi-Fi 共用过滤条件，按日期读取仍可能检查全卡元数据。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/165882e1de0b105bb9a3089bf43c48451e6eca50) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/165882e1de0b105bb9a3089bf43c48451e6eca50/VALIDATION.md) |
| v0.13.0 | 2026-12-05 | 保存相机热点后可直接进入功能页并请求连接；前台有限重试，取消或手动断开后暂停自动连接。新增底部导航、白色图标卡片和蓝灰配色，USB 与 Wi-Fi 高级设置收起。预加载相邻缩略图，滑动停稳再读取清晰预览，复用解码缓存。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/7e831b66f4fd7bf32ad0fd75b36516df5d44055e) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/7e831b66f4fd7bf32ad0fd75b36516df5d44055e/VALIDATION.md) |
| v0.12.0 | 2026-12-04 | 连接中支持按钮或返回键取消，清理临时连接后可重试。后台暂停遥控后提供继续入口，改善禁用按钮文字对比度。相册复用排序及 RAW/JPEG 配对索引，快速翻页合并连续定位请求。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/1d03435d10cb7718c6722766215c1e7478657221) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/1d03435d10cb7718c6722766215c1e7478657221/VALIDATION.md) |
| v0.11.0 | 2026-12-04 | 精简照片页常驻筛选，增加一键重置、横屏可滚动工具区和首页功能卡片。FTP 启停固定在底部并显示模式切换入口。限制缩略图并发，滚动时暂停新请求，合并已下载状态更新。连接失败可手动重连，活动会话使用 Wi-Fi 锁，网络地址变化时释放旧会话或停止 FTP。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/ec64e543f33d49f899e3aef9f516aca26244e328) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/ec64e543f33d49f899e3aef9f516aca26244e328/VALIDATION.md) |
| v0.10.0 | 2026-12-04 | 手机运行 FTP 收片服务，支持 Z8 拍摄后自动上传。可保存至手机或已授权的 SD 卡、OTG 外接存储。Z8 与目标手机的自动上传、锁屏接收和外接 SSD 写入仍待实机验证。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/f7504620019932dddc341e331686efb254db30f0) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/f7504620019932dddc341e331686efb254db30f0/VALIDATION.md) |
| v0.9.0 | 2026-11-25 | 加入亮度直方图、斑马纹、峰值对焦和构图网格，支持全屏监看、本地选片标记和 RAW＋JPEG 配对下载。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/1d7e6d80dbe739d5f713dda618f875dcdcc0af40) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/1d7e6d80dbe739d5f713dda618f875dcdcc0af40/VALIDATION.md) |
| v0.8.0 | 2026-11-21 | 拍摄设置分组，增加 P/A/S/M 切换、曝光补偿和相机能力报告。实际可用设置由相机和连接方式决定。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/2a80a64137bd7b7e2645fbcbc79a1b5deadbc51f) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/2a80a64137bd7b7e2645fbcbc79a1b5deadbc51f/VALIDATION.md) |
| v0.7.0 | 2026-11-21 | 遥控页面可读取和调节受支持的拍摄参数，写入后回读确认。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/01be5f65c02c2bdec28fb04eca58698a378e15c8) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/01be5f65c02c2bdec28fb04eca58698a378e15c8/VALIDATION.md) |
| v0.6.0 | 2026-11-21 | 遥控拍摄与照片下载分为独立页面。进入遥控即可取景和拍摄，进入下载页再加载相机文件。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/5454fee531dbc290ee45dc8120ddde8906a79623) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/5454fee531dbc290ee45dc8120ddde8906a79623/VALIDATION.md) |
| v0.5.0 | 2026-11-20 | 加入遥控快门、实时取景和从全屏预览删除当前照片。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/b365cecc3c38a630774bdd59a5450ad6a2f81027) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/b365cecc3c38a630774bdd59a5450ad6a2f81027/VALIDATION.md) |
| v0.4.0 | 2026-11-20 | 新增排序、长按拖选、RAW/JPEG 筛选、最多六列、拖动定位和可开关对焦框。按相机能力开放 Wi-Fi 删除，删除 RAW 时可选同目录同名 JPEG。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/6803060b6c5d6346f78cf06b0d6e186e335b2dfe) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/6803060b6c5d6346f78cf06b0d6e186e335b2dfe/VALIDATION.md) |
| v0.3.2 | 2026-11-09 | USB 默认使用 Android 系统 MTP，标准 PTP 保留为手动选择的实验模式。保留全屏预览、文件下载、USB 删除和 Wi-Fi AP 直连。 | [源码](https://github.com/liuzhh1/z8-transfer/commit/f7a7465a378944d59ed7d61bda06696f8e77b35b) · [验证记录](https://github.com/liuzhh1/z8-transfer/blob/f7a7465a378944d59ed7d61bda06696f8e77b35b/VALIDATION.md) |

## 早期测试版本

- **v0.3.1** 使用自写 PTP 优先、失败后尝试系统 MTP 的 USB 连接策略。目标手机曾在首条 PTP 命令发送时失败，随后 MTP 也未能读取相机信息。
- **v0.3.0 / v0.3.1** 使用与 v0.3.2 相同的测试签名，可覆盖升级到 v0.3.2。
- **v0.1 系列 / v0.2 系列** 使用独立包名或签名，可与后续测试版共存。用户曾确认 v0.1.0 test 的 USB 有线连接正常。

早期版本依据 [v0.3.2 验证记录](https://github.com/liuzhh1/z8-transfer/blob/f7a7465a378944d59ed7d61bda06696f8e77b35b/VALIDATION.md) 和仓库 README 归档。当前仓库可追溯的版本源码从 v0.3.2 开始。
