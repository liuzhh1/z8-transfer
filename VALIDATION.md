# Z8 Transfer 验证记录

## v0.27.0 · 2026-12-26 GitHub 发行核对

GitHub Actions 重新构建 ARM64 Beta，431 项测试全部通过，无失败、错误或跳过。Lint 通过，本次 XML 报告包含 28 条记录。逐项比较两份 APK，122 个 ZIP 条目中仅 `META-INF/version-control-info.textproto` 不同，代码、资源、清单和内置模型一致。发布附件保留 12 月 23 日的原始 APK。 [查看构建日志](https://github.com/liuzhh1/z8-transfer/actions/runs/51954028992)。

从 v0.21.0 到 v0.27.0 逐一核对七个源码快照。版本代码依次为 35、36、37、38、40、41、42。v0.25.0 没有对应的独立源码快照。每一版 app 目录与原归档按文件核对，保留主线已有的公开测试签名配置、发布记录与海报。

2026-12-23 的原始构建记录包含 431 项自动化测试，0 失败、0 错误、0 跳过。Lint 0 错误、18 条警告。测试覆盖握手中切页、机身忙时收尾、Wi-Fi 地址暂时缺失、下载恢复与禁止重复操作。

[原始 APK 核验](https://github.com/liuzhh1/z8-transfer/actions/runs/51953854143) 检查了 v0.19.1、v0.27.0 的 APK v2 签名、证书、包名、版本和文件校验值。v0.27.0 通过 ARM64 与 16 KiB ZIP 对齐检查。原版 v0.19.1 附件已按发布说明中的 SHA-256 补齐。

[公开下载复核](https://github.com/liuzhh1/z8-transfer/actions/runs/51955080314) 已从 GitHub 下载 v0.27.0 的 APK 与校验文件并逐字节比对，同时核对了 v0.19.1 的 APK 摘要。Latest 指向 [v0.27.0](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.27.0)，标签固定在 [90b1048](https://github.com/liuzhh1/z8-transfer/commit/90b10483a3eee8e558c97950ec4af70377d1b722)。v0.3.2 已从下载表移除，保留原始源码标签。

待实机检查的项目包括同签名覆盖安装、实体 Z8 的 Wi-Fi 切页与休眠、VPN 共存、USB 大文件传输和实际拍摄操作。详见[本版说明](docs/releases/v0.27.0.md)和[交付检查](RELEASE_CHECKLIST.md)。

## v0.20.1 · 2026-12-18 GitHub 集成验证

发布已完成：PR #11 合入 main，v0.20.1 为公开 Beta 预发布。8 个 GitHub 附件均核对大小及 SHA-256，原始完整 APK 未改变；发布标签为 `037ab34f5bd1e957dedc6f679944e16831fe2ddb`。

源码来自 dot 的 v0.20.0 完整包及 v0.20.1 修改。离线执行 `:app:testDebugUnitTest :app:lintBeta` 成功：45 个套件、363 项测试，0 失败、0 错误、0 跳过；Lint 0 错误、5 条警告。发布原始完整 Beta APK，版本 0.20.1 / 34；APK v2 签名、16 KB 对齐、原 Beta 证书及 SHA-256 均已核验。

[累计更新、完整包校验及来源](docs/releases/v0.20.1.md) · [v0.20.0 原始交互验收](docs/releases/v0.20.0.md)。本轮没有真实手机与 Z8 联调，模拟界面测试不代表实机动画流畅性已验收。

## v0.17.6 · 2026-12-08

- 源码基于主分支 `301234d894a49b374eb849f53ae72b887b83bb42`，版本 `0.17.6` / `versionCode 28`。
- `:app:testDebugUnitTest` 通过。40 个测试套件、344 项测试，0 失败、0 错误、0 跳过。新增调参入口可见性、连续帧分析配对、暂停与恢复、几何变化和网格回归。
- Release 变体的 `:app:minifyReleaseWithR8` 与 `:app:lintRelease` 均通过。Lint 为 0 个错误、5 条警告。
- 已与 GitHub 上的 v0.17.2 Release APK 核对覆盖升级所需的签名证书 SHA-256，指纹为 `c827f2d9b8b337b461024804efec0d510dec757017faa7a7ab0a2c2d3755eb4b`。v0.17.6 APK 的签名与文件 SHA-256 待正式构建后验证。
- 尚未完成 Nikon Z8 与 Android 手机联调。

## v0.17.5 上传版本的 GitHub 集成验证

日期：2026-12-08；基于 v0.17.4 `3f37262`；版本 `0.17.5` / versionCode `27`。

合入上传源码中的单击快捷调参、贴栏半圆拨盘 / 标尺、中心设置入口、参数自动提交及串行回读队列、连接复用修复。生产源码仅统一换行，不改写上传版本的功能实现。移除 v0.17.4 专用的 3 项长按 / 手动确认 / 固定布局测试，这些交互已由上传包的新单击、自动应用和控件贴栏测试替代。

本次离线执行 `:app:testDebugUnitTest :app:lintBeta` 成功：**339 项测试通过，0 失败 / 0 错误 / 0 跳过**。当前 JDK 21 / Gradle 8.13 / SDK 36 缓存环境 lintBeta 为 0 错误、5 项提示。随包验证报告记录原 Windows JDK 17 构建同为 339 项测试通过，Lint 0 错误、8 项警告；环境和检查建议数分别记录，不混用。

本次发布上传的原始完整 Beta APK，未重新生成或替换其字节。重新验证包名、版本、不可调试标志、APK v2 签名及 `zipalign -c -P 16 4`。证书与 v0.17.4 Beta 一致。本版没有另行生成私有 Release APK。

| 项目 | 值 |
| --- | --- |
| 文件 | `Z8Transfer-v0.17.5-beta-full.apk` |
| 包名 | `com.liuzh.z8transfer.wifi` |
| 版本 | `0.17.5` / `27` |
| 大小 | 3,389,249 字节 |
| SHA-256 | `46358ceca4e170fde8214d4bfd1eef7ea7aac0932a193082b2bd8097e6c89f18` |
| 证书 SHA-256 | `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e` |
| 源码修改包 SHA-256 | `6f4d6c16e0b81dc9f8f2b58da15086338623a75a39f4360ef4bc928592be5e2b` |

GitHub v0.17.5 已发布为预发布，源码通过 PR #10 合入 main；发布标签指向 `893ad4576b425b2af83c73e6fc851525c8cdc7ae`。远端 APK 与源码修改 ZIP 的大小及 GitHub SHA-256 均与上传原件一致。

本轮未连接真实 Android 手机或 Nikon Z8；软件回归不代替硬件联调、真实触感或长期网络验证。

[更新说明](docs/releases/v0.17.5.md) · [上传原始验证记录](docs/releases/v0.17.5-uploaded-validation.md)

---

# Z8 Transfer v0.17.4 底部长按调参与动画回归

日期：2026-12-08；基于 v0.17.3 `af389c3`，版本 `0.17.4` / versionCode `26`。

半圆拨盘 / 标尺停靠在常用参数行正上方，按内容计算高度；长按参数展开或切换，再次长按当前参数或点击“收起”关闭。普通点按不打开快捷编辑器。参数行、取景画面和快门在编辑前后及动画过程中保持原位。辅助控件保持原布局空间并淡出，避免取景区域跳变；弹出叠层裁切在参数行上方。

展开使用 180 ms 淡入与 220 ms 上移，收起使用 130 ms 淡出与 180 ms 下移，面板高度使用临界阻尼弹簧，参数选中颜色渐变。动画状态独立于新取景帧，关闭过渡结束前保持对焦手势保护。移除不再使用约束的内部 BoxWithConstraints，减少多余布局测量。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:assembleBeta :app:lintRelease :app:lintBeta` 成功。**328 项测试通过，0 失败 / 0 错误 / 0 跳过**；三个通道 Lint 均 0 错误、5 项提示（1 项既有 API 属性兼容、4 项 KTX 建议）。

新增回归以真实触摸验证普通点按不展开、长按打开和再次长按关闭、长按切换参数、控件位于参数行正上方，以及取景 / 参数行 / 快门边界不变。冻结动画时钟，连续模拟新取景帧并逐段推进时钟，确认进入与退出正常完成、布局不跳动。跨分组缓存参数可立即编辑，刷新与确认写入分别验证。原有控件透明合成、连续拖动、吸附、确认回读、小屏大字体、横屏、传输、FTP 和遥控回归通过。透明像素测试选点避开测试图像两侧留黑区。

Release / Beta 的版本、包名、不可调试 Manifest、无测试 Activity、签名和 16 KiB 对齐检查通过，最终 DEX 包含底部布局及半圆拨盘组件。两通道沿用 v0.17.3 证书，可覆盖对应旧包。

JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35，离线构建。本轮未连接真实 Z8 或用户手机；动画时序和布局测试不能替代目标手机上的实际帧率与触控手感测试。

| 通道 | 文件名 | 字节数 | SHA-256 | 证书 SHA-256 |
| --- | --- | --- | --- | --- |
| release | `Z8Transfer-v0.17.4-release.apk` | 3,389,233 | `7b9ed46b24df5a72471d938ad33fb1bff2b42c3a381832155066ef6f822d9b64` | `c827f2d9b8b337b461024804efec0d510dec757017faa7a7ab0a2c2d3755eb4b` |
| beta | `Z8Transfer-v0.17.4-beta.apk` | 3,389,249 | `68e6f07a7a91ec0fcdff2521749fe4d77084161b19a5b2da3404ee104f42d8d6` | `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e` |

[本版说明](docs/releases/v0.17.4.md)

---

# Z8 Transfer v0.17.3 半圆参数拨盘回归

日期：2026-12-08；基于 `221af68` 的 v0.17.2 主线，版本 `0.17.3` / versionCode `25`。

接入已保存的半圆拨盘组件与布局修改，替换旧圆形拨盘，保留确认写入与回读流程。固定金色指针、旋转刻度和切线标签，连续角度拖动、边界限制、触觉反馈与松手弹簧吸附；弧外保持透明，弧内按透明度合成。调参叠层位于取景区域内，快门独立保留。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:assembleBeta :app:lintRelease :app:lintBeta` 成功。**325 项测试通过，0 失败 / 0 错误 / 0 跳过**；Debug、Release、Beta 的 Lint 均 0 错误、5 项提示（1 项既有 API 属性兼容、3 项 SharedPreferences KTX 建议、1 项 Canvas 旋转 KTX 建议）。

新增与更新回归覆盖连续移动但尚未跨档、松手吸附、拖动中禁止确认、真实触摸跨档后仅确认时写相机、真实档位边界、透明背景像素合成、440 dp 高度和 1.8 倍字体下确认及快门可见。保留原传输、FTP、遥控、监看和横屏布局回归。透明合成测试首次采样落在横向测试图像的留黑区，改用覆盖采样区域的纵向测试图像后通过；未放宽透明度断言。

两份 APK 通过签名、版本、包名、不可调试 Manifest、无测试 Activity 和 16 KiB 对齐校验。额外检查最终 DEX 包含 `arc-snap` 与半圆拨盘文案，确认交付包已包含新组件。Release 与 Beta 证书均与 v0.17.2 相同，可覆盖对应通道原包，无需新的签名备份。

JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35，缓存依赖离线构建。未连接真实 Z8 或用户手机，不能以模拟 UI 和协议测试替代实机手感、相机响应或固件参数可写性验证。当前拨盘用于拍摄参数，不包含相机变焦控制。

| 通道 | 文件名 | 字节数 | SHA-256 | 证书 SHA-256 |
| --- | --- | --- | --- | --- |
| release | `Z8Transfer-v0.17.3-release.apk` | 3,372,849 | `84c3120153aba3501ee46c1eeb1f43e01457a54f22f709861e58a6abcd5ddcfa` | `c827f2d9b8b337b461024804efec0d510dec757017faa7a7ab0a2c2d3755eb4b` |
| beta | `Z8Transfer-v0.17.3-beta.apk` | 3,372,865 | `5cff2338c6c32d994f9dcf74ac638417cc0f21947371bd76a18738015064cc1b` | `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e` |

[本版说明](docs/releases/v0.17.3.md)

---

# Z8 Transfer v0.17.2 调参控件设置回归

日期：2026-12-08；基于 `1d1eab6` 的 v0.17.1 主线，版本 `0.17.2` / versionCode `24`。

合入用户更新的 `CameraParameterPanel.kt`、`ParameterLayoutRegressionTest.kt`：调参设置集中于弹窗，透明度仅作用于控件，拨盘使用相机实际档位标签与固定指针。保留原响应式布局和确认写入逻辑。导航测试使用普通 Application 隔离其自行创建的控制器，避免 Z8Application 启动时额外创建控制器而干扰初始化；没有修改 App 导航和下载运行逻辑。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:assembleBeta :app:lintRelease :app:lintBeta` 成功。**319 项测试通过，0 失败 / 0 错误 / 0 跳过**；三个通道 Lint 均 0 错误、4 项提示（1 项旧 API 属性兼容、3 项 SharedPreferences KTX 建议）。覆盖设置弹窗关闭后不常驻、控件透明度、样式切换、真实拨盘拖动、确认前不写相机、UI 重建后恢复偏好，以及原有布局、传输、FTP、遥控和监看回归。

两份 APK 的签名、版本、包名、不可调试 Manifest 和 16 KiB 对齐检查通过，不包含测试 Activity。Release 与 Beta 证书均沿用上一版，可覆盖对应通道旧包；无需新的签名备份。

JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35，缓存依赖离线构建。未连接真实 Z8 或用户手机，不能以模拟测试替代实机手感、延迟或机身参数可写性验证。

| 通道 | 文件名 | 字节数 | SHA-256 | 证书 SHA-256 |
| --- | --- | --- | --- | --- |
| release | `Z8Transfer-v0.17.2-release.apk` | 3,372,849 | `b859931a9997eb3224ef7e222a94d5073759619d46bd2fe59bfd48329d64588d` | `c827f2d9b8b337b461024804efec0d510dec757017faa7a7ab0a2c2d3755eb4b` |
| beta | `Z8Transfer-v0.17.2-beta.apk` | 3,372,865 | `2dcbf1a620f45bdd76c5a459ee3267e02821887e62b89a0111f53bc0802c5027` | `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e` |

[本版说明](docs/releases/v0.17.2.md)

---

# Z8 Transfer v0.17.1 参数叠层与拨盘回归

日期：2026-12-08；基于 `da06ce6` 的 v0.17.0 主线。版本 `0.17.1` / versionCode `23`。

合入用户压缩包内的 `RemoteCameraDialog.kt`、`CameraParameterPanel.kt`、`ParameterLayoutRegressionTest.kt`。定向回归先复现两处问题：小屏 / 1.8 倍字体时标尺在滚动区域内被遮挡，点击未能选档；横屏 / 1.5 倍字体时侧栏说明和快门挤占参数入口，使其实际高度为零。现在小屏编辑面板使用更大的取景内高度，编辑内容可纵向滚动；横屏侧栏随字体调整宽度，说明独立滚动，参数入口固定保留。修改保持面板在取景区域内。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:assembleBeta :app:lintRelease :app:lintBeta` 成功。**319 项测试通过，0 失败 / 0 错误 / 0 跳过**；三个通道 Lint 均 0 错误、4 项警告（1 项旧 API 属性兼容提示、3 项 SharedPreferences KTX 建议）。新增测试验证拨盘与透明度边界、真实拖动只更新草稿而不立即写相机、确认后发送正确参数，以及 UI 重建后偏好恢复。原有传输恢复、FTP、对焦与监看回归通过。

两份 APK 的包名、版本、签名和 16 KiB 对齐检查通过；最终 Manifest 确认不可调试且没有测试 Activity。签名证书与 v0.17.0 相同，Beta 可以覆盖旧测试包，Release 可以覆盖 v0.17.0 私有签名正式包。没有生成新私钥，无需新的签名备份。

JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35，使用缓存依赖离线构建。没有连接真实 Z8 或用户手机；模拟 UI 和协议测试不替代实机手感、延迟或机身参数可写性验证。

| 通道 | 文件名 | 字节数 | SHA-256 | 证书 SHA-256 |
| --- | --- | --- | --- | --- |
| release | `Z8Transfer-v0.17.1-release.apk` | 3,372,849 | `20cffd49b93338000fbaf2c789a7736b762a2dba5b02ea5f0100f8d9b379cdc8` | `c827f2d9b8b337b461024804efec0d510dec757017faa7a7ab0a2c2d3755eb4b` |
| beta | `Z8Transfer-v0.17.1-beta.apk` | 3,372,861 | `dc0e3e351c4ee10d67fecf0c346bda8c5fc25af787effbd1a7162dd72b9c08d1` | `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e` |

[本版说明](docs/releases/v0.17.1.md)

---

# Z8 Transfer v0.17.0 传输恢复与分发加固

日期：2026-12-08。基于 `8b70fea` 的 v0.16.1 主线；版本 `0.17.0` / `22`。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleRelease :app:assembleBeta :app:lintRelease :app:lintBeta` 成功：**316 项测试通过，0 失败 / 0 错误 / 0 跳过；Debug、Release、Beta Lint 均 0 错误，2 项既有警告**（旧版 API 属性兼容提示、SharedPreferences KTX 建议）。Release / Beta 均启用 R8，最终 Manifest 确认不可调试，未包含测试 Activity；APK 签名、版本、包名与 16 KiB 对齐验证通过。私有签名证书与私密备份中的密钥相符，Beta 证书与旧测试版相符。额外执行三次签名门禁：未配置私钥时拒绝、使用仓库公开测试证书时拒绝、正确私有配置时通过。

新增 26 项回归覆盖：持久化队列与新会话句柄绑定、未匹配与失败任务保留、PTP 原始日期身份及旧键迁移、旧数据库升级、发布前后进程中断、真实临时文件分段尾部截断和整文件回退、标准与 Nikon 64 位分段参数、Wi-Fi 分段顺序及换卡拒绝、预览预算、扫描与 UI 增量排序、进度节流与结果快照复用、FTP 慢连接认证时限及 IP / 并发 / 频率限制、叠层源帧关联和停流隐藏、恢复入口条件。存储测试使用独立 Application，避免后台启动清理干扰，并以真实文件操作补齐 Robolectric 的截断/定位空实现。

JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35，使用已缓存依赖离线构建。模拟 PTP/PTP-IP、临时文件及本机 TCP 不能替代 Z8 和用户手机实测；尚未实测相机分段能力声明、断线恢复、系统强制停止、后台省电或吞吐。没有按型号强行开放续传，拒绝请求时会报告失败；无可靠身份或长度时整文件重新选择下载。旧版没有台账的公开文件无法可靠补建历史身份。

| 通道 | APK | 字节数 | 文件 SHA-256 | 证书 SHA-256 |
| --- | --- | --- | --- | --- |
| release | `Z8Transfer-v0.17.0-release.apk` | 3,340,081 | `299b198de5e1da757743ef8110b2b7ed196a7c1a5ac188def1d5972eb80695ae` | `c827f2d9b8b337b461024804efec0d510dec757017faa7a7ab0a2c2d3755eb4b` |
| beta | `Z8Transfer-v0.17.0-beta.apk` | 3,340,097 | `99f664580e217d55e10c98610374218febf05af99d60e671b55cfc6e6d5e1ddd` | `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e` |

[更新说明](docs/releases/v0.17.0.md) · [恢复操作与限制](docs/RELIABLE_TRANSFERS.md)

---

# Z8 Transfer v0.16.1 遥控闪动、响应与参数初始化修复

日期：2026-12-07。基于 `db8eaf4` 的 v0.16.0。

- 复现 v0.16.0 的时序回归：新帧 `receivedAt` 比界面上一次计时更新，负时间差落在原 `0..2499` 判断之外，错误地禁用选点、隐藏框并重建手势处理。现在把新帧视为有效，独立 250 ms 计时检查真实停流，不按帧重启计时任务；核心相机指令的几何/时效校验没有放宽。
- 点选提交时即发布发送中位置，保持单次脉冲，不在 AF 完成时重复播放。串行会话用通道/超时原子选择唤醒，避免额外等待 125 ms 取景间隔，时限边界不丢失或重复命令。
- 有画面时首帧后自动读取一次常用参数，无实时取景时直接读取；UI 显示读取状态。其他组按需读取，底部保留最近常用值，失败不循环重试，可手动刷新。不枚举照片、不增加后台参数轮询。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` 成功：**290 项测试通过，0 失败/0 错误/0 跳过；Lint 0 错误、2 项既有警告**。新增 11 项覆盖计时落后新帧、按住手指跨越连续 8 帧时提示/机身框和点击连续性、真实停流、读取状态与跨组缓存、指令立即唤醒和超时边界、首帧不等待参数完成、自动读取仅一次、失败不停流及显式重试、无取景初始化、机身处理期间立即显示发送中反馈。

JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35；使用已有依赖离线构建。APK 签名、aapt 版本与 zipalign 16 KiB 对齐核验通过。

APK：`Z8Transfer-v0.16.1.apk`，29,711,492 字节；包名 `com.liuzh.z8transfer.wifi`，版本 `0.16.1` / versionCode `21`。

SHA-256：`567b58bab8ea1691cc8337e8c672c21a6d45bc14277c4bfa58375f01506401c4`。

证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与旧测试版一致，可覆盖升级。

没有连接真实 Z8 或用户手机。已复现并修正软件时序与手势问题，但不能承诺真实相机网络延迟、镜头合焦速度或所有机身状态；常用值为最近读取结果，机身手动调整后仍应刷新。

[本版说明](docs/releases/v0.16.1.md) · [对焦说明](docs/FOCUS_CONTROL.md)

---

# Z8 Transfer v0.16.0 实时取景点选对焦

日期：2026-12-07。基于 `bfb8021` 的 v0.15.2。

- 接入 `ChangeAfArea (0x9205)`；在同一会话内串行执行选点和可选的单次 AF，不发快门、不改变 AF/主体识别设置。当前连接未声明操作、没有可识别帧几何或过期时禁用。
- 校验常见 Nikon 帧头、JPEG SOF 尺寸、全图/显示区域/中心/方向；按裁切换算机身坐标，旋转画面并逆变换点击位置。未知布局只禁用坐标，不中断取景；能力报告提供不含画面字节的字段诊断。
- 区分黄框请求、白框返回区域及红框失败，显示指令处理中/已接受/AF 失败，不把操作成功当作光学合焦。全屏保留错误；黑边、暂停、忙状态不提交点选，执行前复核几何与 2.5 秒时效，无自动重发。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` 成功：**279 项测试通过，0 失败/0 错误/0 跳过；Lint 0 错误、2 项既有警告**。新增 20 项覆盖帧头与 JPEG 边界、裁切/旋转、黑边过滤、过期/暂停/未知几何、指令顺序、不触发快门、失败及通信不确定性、会话去重、手机/全屏交互、真实控制器解码旋转和 Wi-Fi PTP/IP 帧。原 259 项功能回归通过。检查了 Compose 实际渲染的选点框和全屏状态。

构建使用 JDK 21 / Gradle 8.13 / SDK 36，Robolectric API 35；验证依赖从官方源恢复，SDK 与 Gradle 下载校验通过。没有连接真实 Z8 或目标手机。

APK：`Z8Transfer-v0.16.0.apk`，29,328,385 字节；包名 `com.liuzh.z8transfer.wifi`，版本 `0.16.0` / versionCode `20`。

SHA-256：`d98fa2dfcf3c5550f6ee1ff59e121c3e625edd3b33bdc0527a1d4ec5ecb64470`。

证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与旧测试版一致。apksigner、zipalign 16 KiB 对齐与 aapt 版本核验通过，可覆盖升级。

仍需实机确认 Z8 固件实际帧布局、点击位置/机身点位吸附、放大与裁切、镜头 AF-S/AF-C 和主体识别行为；当前不提供光学合焦判定、持续按住 AF-ON 或蓝牙控制。不能将模拟协议和界面测试当作固件适配完成的证明。

[对焦与选点说明](docs/FOCUS_CONTROL.md) · [本版更新](docs/releases/v0.16.0.md)

---

# Z8 Transfer v0.15.2 照片工具栏平滑过渡

日期：2026-12-05，基于 `ad9412c` 的 v0.15.1。

- 工具区与底部导航使用同一 280 ms 过渡协调滑动、收缩和透明度；网格顶部留白、页面安全边距、选片操作栏及展开入口同步变化，避免达到阈值后直接移除布局。
- 使用不受系统栏可见性影响的安全边距；收起动画完成后再进入系统沉浸，减少二次布局跳动。输入法仍避让，横屏保留开孔安全区。
- 复用原网格和滚动状态，动画过程中暂缓新的缩略图请求，已显示图片保持；反向操作从当前状态继续，保留上滑收起、顶部下拉、点击展开及返回键恢复。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` 成功：**259 项测试通过，0 失败 / 0 错误；Lint 0 错误、2 项既有警告**。新增测试使用可控动画时钟检查中间帧高度和网格变化、沉浸切换时序、收起途中返回恢复，以及选片操作栏的连续移动与滚动后文件仍可见；原有上滑隐藏 / 恢复用例和全量功能检查均通过。检查了展开、中间帧、收起后的 Compose 实际渲染。JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35。

APK：`Z8Transfer-v0.15.2.apk`，29,262,849 字节；包名 `com.liuzh.z8transfer.wifi`，版本 `0.15.2` / versionCode `19`。

SHA-256：`ee1adbc3460f741260e14518b6cff34911ccc3b5f8b452d6161969b668965387`。

证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与旧测试版一致，可覆盖升级。apksigner、zipalign 16 KiB 对齐及 aapt 版本核验通过。

没有连接真实 Z8 或目标手机；未测得真机帧率，系统栏动画、挖孔屏和不同手势导航模式仍需实机验证。未改变相机连接、照片加载条件或传输协议。

[本版更新](docs/releases/v0.15.2.md)

---

# Z8 Transfer v0.15.1 参数遮挡修复与对焦说明

日期：2026-12-05，基于 `34af86c` 的 v0.15.0。

- 参数标题、工具栏与数值取消固定高度和单行省略；长原因可换行并滚动。数值编辑内容独立滚动，确认按钮固定；窗口避让软键盘，可用空间较小时优先展示设置区，新增手动展开 / 还原布局。
- 将帮助提示纳入列表，保留横竖屏快门与返回入口。新增小视口 + 1.8 倍字体、640×360 dp 横屏 + 1.5 倍字体、长文本及展开 / 还原回归检查。
- 区分连接属性列表未声明、机身当前状态拒绝、只读与 App 待适配；补充 `0xd161` AF 模式读取兼容，并通过测试确保 AF-A 与 `0xd061` 的 AF-F 不混淆。
- 能力报告新增 `0x90c1` / `0x9205` 声明状态，明确 AF-ON 只触发一次机身 AF，沿用机身模式与区域，不保证等同持续按住 AF-ON。本版没有新增蓝牙或触屏移动对焦点。

完整任务 `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` 成功：**256 项测试通过，0 失败 / 0 错误；Lint 0 错误、2 项既有警告**（Manifest 兼容属性、FTP KTX 建议）。JDK 21 / Gradle 8.13 / SDK 36 / Robolectric API 35。测试使用本地缓存的 Android 运行库。

APK：`Z8Transfer-v0.15.1.apk`，29,213,697 字节；包名 `com.liuzh.z8transfer.wifi`，版本 `0.15.1` / versionCode `18`。

SHA-256：`90d08c509f75a6b467e37887ac3ce165b391785ef118bca0407219968f965205`。

证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与旧测试版一致，可覆盖升级。apksigner、zipalign 16 KiB 对齐及 aapt 版本核验通过。

没有连接真实 Z8 或目标手机；缩小视口模拟输入法压缩后的可用区域，不能代替真机键盘、系统大字体、固件权限、AF 行为或连续跟踪验证。新增对焦模式读取路径只在机身声明并返回已适配选项时开放。触屏选点仍需取景坐标空间、裁切、方向及实际位置回读验证。

[对焦、蓝牙与选点说明](docs/FOCUS_CONTROL.md) · [本版更新](docs/releases/v0.15.1.md)

---

# Z8 Transfer v0.15.0 照片浏览与相机式遥控

验证日期：2026-12-05。基于 main 的 `0e41f75`（v0.14.0 功能及项目文档）。

## 变更与验证

- 照片页为方形缩略图、统一间距与渐变信息，去掉右侧固定预留，保留 1–6 列和选片缩放反馈。
- 细翻页手柄仅在连续快速滚动时浮现，停止约 1.2 秒后淡出，拖动期间常显。用同一显示帧时钟测量速度，静止时不请求连续动画帧；隐藏时不拦截触摸，仍可无障碍定位到最后文件。
- 遥控采用深色信息区、黄色提示、快捷参数、AF-ON 与圆形快门，横屏右侧参数面板。保留按能力开放的拍摄和生命周期清理。
- 数值参数使用相机可选档位 / 范围步长的吸附标尺、待应用值、触觉反馈和过渡动画；点击确认才写入。参数操作与取景串行，写入期间保留已确认值和编辑面板，回读后更新，失败不显示未确认草稿为当前值。
- 监看为 256 档亮度 / RGB 直方图、0–255 刻度与通道触顶提示；屏幕密度一致的细黑白斑马纹只作用于真实亮部掩膜，亮度阈值可调；Sobel 峰值阈值可调。辅助分析后台最高 5 Hz，不阻塞取景获取。

## 自动化

等效标准任务：

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

**251 项测试全通过，0 失败 / 0 错误。Lint 0 错误、2 项既有警告，Debug APK 构建成功。** 既有警告分别为 Manifest 中旧 Android 忽略 `usesPermissionFlags`，以及 FTP 存储代码建议使用 KTX；本次修改文件没有新增 Lint 问题。

测试环境：JDK 21、Gradle 8.13、AGP 8.13.2、Kotlin 2.2.10、Android SDK 36，Robolectric API 35，竖屏 393×852 dp / 横屏 852×393 dp。运行库因环境 DNS 限制先下载至本地，再使用离线依赖目录执行测试；完整任务最终成功。

新增 / 更新验证包括：慢滑不显示手柄、快滑显示及停止隐藏、隐藏后的无障碍定位；方形等宽缩略图与无右侧固定空白；标尺不自动写入、确认发送精确值、等待时保留旧确认值、回读后更新；相机快门有理数排序、ISO 自动档与正负补偿、逐 K 精确范围；RGB 真实通道计数、亮部阈值与掩膜；监看设置和横竖屏快门 / 画面可见。原有连接、扫描、预览、传输、删除与 FTP 测试也全部通过。

## 安装包

- 文件：`Z8Transfer-v0.15.0.apk`，29,197,313 字节。
- 包名：`com.liuzh.z8transfer.wifi`，versionName `0.15.0` / versionCode `17`，minSdk 29 / targetSdk 36。
- SHA-256：`a9efcae4cef939ad4a2a0144259e941d7fbfb30a7dc0403fcbcf041181110b6f`。
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与旧测试版一致，可覆盖升级。
- `apksigner verify --print-certs` 和 `zipalign -c -P 16 4` 通过；`aapt dump badging` 已核验包名与版本。

## 实机范围

本次没有连接真实 Z8 或目标手机，未实际拍摄、写入相机参数、下载或删除相机文件。界面截图使用 Compose 实际渲染和合成测试画面，不是相机实拍画面。真机滚动帧率、Wi-Fi 延迟、触觉、机身状态联动及固件权限仍需用户设备验证。监看分析基于下采样 8 位预览，不能代表 RAW 曝光，亮度阈值不是 IRE。App 布局参照机身信息区与 i 菜单习惯，没有同步机身自定义菜单或完整复制所有机身功能。

详见 [本版更新](docs/releases/v0.15.0.md)。

---

# Z8 Transfer v0.14.0 按条件加载与提前使用扫描结果

验证日期为 2026-12-05。基于 v0.13.0 提交 `7e831b66f4fd7bf32ad0fd75b36516df5d44055e`。

## 本次行为

- 从首页、底部导航或遥控页进入「下载照片」，先选择加载范围，再发起扫描。默认今天，可选择昨天、最近 7 天、全部日期或指定日期范围；可组合格式、文件名关键词和已识别的存储卡。选择取消不会因该操作启动扫描。未连接时确认条件后沿用已保存 Wi-Fi 的连接流程。
- USB 系统 MTP、标准 PTP 和 Wi-Fi PTP/IP 共用扫描过滤条件。存储卡条件可跳过其他卡；日期、格式和文件名条件在文件信息读出后判断，不符合条件的文件不加入列表。PTP 跳过这些文件的额外大文件大小查询，不读取其缩略图或原片。
- 日期范围以手机时区的自然日计算，起点包含、下一天零点不包含；最近 7 天包含今天及之前 6 天。创建时间缺失时使用修改时间，二者未知时不进入有日期限制的结果。一次扫描固定日期边界，避免跨午夜时范围变化。
- 日期扫描尝试优先检查较大的无符号句柄，以便较早出现近期结果；这只是遍历顺序优化，不假定句柄或文件名能证明时间先后。目录始终遍历，不按目录日期排除；遇到旧照片仍继续检查后续条目，避免遗漏乱序的符合条件文件。
- 扫描中可点「使用已加载文件」。立即使旧扫描代次失效，等待当前事务退出并释放扫描互斥后，再开放选择、预览和下载。保留已经发布的匹配结果，明确显示列表未完整加载；迟到批次及计数不会混入已有结果。下载不与扫描争用相机事务。
- 更改加载条件先结束旧扫描，再清理列表并按新条件读取。「刷新」按当前条件重新扫描。照片页的原有显示筛选继续作用于当前已加载列表；无结果时可切换到全部日期重新加载。
- RAW/JPEG 配对及视频代理只从已加载文件查找，界面标明当前结果范围。需要成对下载时应同时加载相应格式；停止扫描后可能尚未读取到配对文件。
- README 顶部增加本版及全部历史更新，v0.13.0 的历史链接固定到对应提交。

## 自动化验证

```bash
./gradlew --no-daemon --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

JDK 21、Gradle 8.13、AGP 8.13.2、Kotlin 2.2.10、Android SDK 36。**243 项测试通过，失败、错误和跳过均为 0；Lint 无错误，7 条警告；Debug 构建成功。** 警告为依赖版本提示和既有 SharedPreferences KTX 建议。

新增 12 项检查：6 项日期与过滤规则测试，覆盖自然日、最近 7 天、夏令时、未知日期、格式/文件名/存储卡组合及无效日期；2 项控制器测试覆盖加载条件切换与未扫描完即可排队下载；1 项实际 PTP/IP 协议流测试验证旧日期文件不触发额外大小查询，且遇到旧文件后继续读取后续匹配文件；3 项界面测试验证先选择条件、取消不扫描及停止扫描后可下载。原有取消连接、会话隔离、删除复核、完整性校验、FTP 和遥控参数回归通过。

已查看 Robolectric API 35 的加载范围选择及部分结果下载页面截图，竖屏 393×852 dp 和既有 852×393 dp 横屏回归通过。自动化检查发现的弹窗重复测量问题已通过限制弹窗尺寸修复；相关交互测试通过。

## 安装包

- 文件为 `Z8Transfer-v0.14.0.apk`，包名为 `com.liuzh.z8transfer.wifi`，versionName 为 0.14.0，versionCode 为 16。
- 大小为 29,033,473 字节。
- SHA-256 为 `abca84bfac85802f1e64360b4df121cac932a77a4ad6e532231039b8d2a9ea03`。
- 签名证书 SHA-256 为 `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与 v0.13.0 测试包一致，可覆盖升级。
- apksigner 验签、ZIP 完整性、zipalign 16 KiB 和 4 个 ABI 原生库的 ELF LOAD 16 KiB 对齐检查通过。
- 当前开发对话提供安装包；GitHub Releases 新版安装包附件仍待补传，源码与发布附件分别记录。

## 协议限制及实机待验证

[Android MtpDevice 文档](https://developer.android.com/reference/android/mtp/MtpDevice#getObjectHandles(int,%20int,%20int)) 的句柄查询仅接收存储卡、格式及父目录，不提供日期参数。[MtpObjectInfo](https://developer.android.com/reference/android/mtp/MtpObjectInfo#getDateCreated()) 单独提供文件时间。本版未加入依赖相机私有日期查询的实现：为了完整找出今天的照片，仍可能检查全卡文件元数据；不会把「只显示今天」表述为相机免于全卡元数据遍历。

没有连接真实 Z8、手机或外接存储。卡内文件多时的首批结果时间、停止当前事务所需时间、真实拍摄时间与手机时区是否一致，以及正在拍摄时的新增文件可见性需要实机验证。不能保证首次筛选扫描立即完成；已找到目标文件时可停止继续扫描后下载。没有测量实机速度或帧率。

---

# Z8 Transfer v0.13.0 保存热点连接与界面、预览优化

验证日期为 2026-12-05。基于 v0.12.0 提交 `1d03435d10cb7718c6722766215c1e7478657221`。

## 本次行为

- 首页采用底部功能导航、白色图标卡片和蓝灰配色。USB 连接设置收起到顶部 USB 入口；Wi-Fi 的地址、端口高级设置默认收起，保留展开入口和使用当前 Wi-Fi 的手动方式。
- App 保存热点名称、密码、加密方式、地址、端口和自动连接选项，使用 Android Keystore 管理密钥，以 AES-GCM 加密持久化。可删除已保存配置。首次由 Android 请求权限和网络确认。
- 未连接时点击遥控或照片功能可直接发起已保存热点的连接，并在连接完成后进入所选功能。系统网络确认暂时让 App 进入后台时，请求的遥控页会在返回前台后启动；之后普通后台暂停继续沿用显式恢复入口。
- 勾选自动连接后，App 在前台且权限已允许时自动尝试，连续失败最多 3 次，重试等待为 0.4 / 1.5 / 4 秒。热点请求等待 IPv4，整体等待上限 45 秒；握手继续使用原有协议超时。用户取消、手动断开、改用 USB 或进入 FTP 收片会暂停自动连接，显式连接可恢复；FTP 收片运行时不自动连接相机 AP。
- 请求网络的回调随取消、连接失败或会话关闭而释放。相机 socket 继续单独绑定所选 Wi-Fi 网络，保留原有 Wi-Fi 锁和掉线清理。
- 全屏照片预览预加载相邻页缩略图，只在当前页停稳 150 毫秒后读取清晰预览，滑动时取消过期加载。保存 32 MiB 解码预览缓存，连接切换或断开时清理；迟到缩略图不会覆盖已显示的清晰图。网格滑动中可直接显示已有缩略图缓存。
- README 顶部展示本版及全部历史更新；v0.12.0 的源码和验证链接固定到对应提交。

## 自动化验证

```bash
./gradlew --no-daemon --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

JDK 21、Gradle 8.13、AGP 8.13.2、Kotlin 2.2.10、Android SDK 36。**231 项测试通过，失败、错误和跳过均为 0；Lint 无错误，7 条警告；Debug 构建成功。** 警告为依赖版本提示和既有 SharedPreferences KTX 建议。

新增 13 项回归覆盖配置加密往返和删除、篡改拒绝、密码校验、热点等待 IPv4、取消请求、热点不可用和提前掉线时释放回调、取消后暂停自动连接、网络确认后返回前台继续所选遥控功能、解码预览复用、保存热点直达功能、首次配置保存以及相邻缩略图加载时机。原有 FTP 协议与目录写入、传输完整性、相机删除复核、遥控参数、横屏监看及相册交互测试通过。

已查看 Robolectric API 35 的 393×852 dp 首页、照片选择、Wi-Fi 配置及全屏预览截图。既有 852×393 dp 横屏交互回归通过。截图使用测试文件和测试位图；没有测量实机帧率。

## 安装包

- 文件为 `Z8Transfer-v0.13.0.apk`，包名为 `com.liuzh.z8transfer.wifi`，versionName 为 0.13.0，versionCode 为 15。
- 大小为 29,826,596 字节。
- SHA-256 为 `135ad164a583631663f7575e47f94922e524f61c923eda345525c22473ed3051`。
- 签名证书 SHA-256 为 `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与 v0.12.0 测试包一致。
- apksigner 验签、ZIP 完整性、zipalign 16 KiB 和 4 个 ABI 原生库的 ELF LOAD 16 KiB 对齐检查通过。
- GitHub Releases 的新版 APK 附件尚待补传；当前开发对话提供安装包。此状态与源码同步分开记录。

## 实机待验证

本轮没有连接真实 Z8、手机或外接 SSD。需验证 Android 首次 Wi-Fi 授权、已批准热点再次连接时的系统提示、小米的网络选择策略、相机休眠与热点掉线后的前台重试，以及 RAW/JPEG 大相册连续翻页的实际帧率。前台自动连接不唤醒相机、不保证绕过系统确认，也不自动开启相机热点。Android 12 及更早版本需要相应位置权限用于 Wi-Fi 连接；Android 13 及以后使用附近设备权限。

FTP 收片继续使用已有网络与收片配置；本版保存的相机 AP 配置用于遥控和下载模式。手机热点、同路由器组网、锁屏收片、外接盘持续写入及各机型兼容性仍需实机测试。没有声称真实传输提速或流畅度指标。

---

# Z8 Transfer v0.12.0 连接取消与相册响应优化

日期为 2026-12-04。基于 v0.11.0 提交 `ec64e543f33d49f899e3aef9f516aca26244e328`。

## 本次行为

- 连接过程中可点击「取消连接」或按系统返回键。取消后先显示释放状态，关闭本次握手登记的 Wi-Fi socket、路由和 USB 句柄，清理完成后恢复连接入口。切换已有连接时，取消也会等待旧连接的清理。
- 握手资源在建立过程中归本次连接尝试管理，成功后交由相机会话管理。取消后新创建的资源会立即关闭，迟到的握手结果不会发布为连接成功。已建立的会话在结束握手清理时保持可用。
- 遥控因进入后台而暂停后，显示「取景已暂停」和「继续遥控拍摄」。返回前台后由用户点击恢复。断开相机或离开遥控页会清除该提示。
- 照片排序结果按相册和排序方式缓存，搜索、格式筛选和标记筛选复用已排序列表。RAW/JPEG 下载规划复用同一相册快照的来源及配对索引，开始下载时继续根据当前相册重新确认队列。
- 快速翻页使用最新定位请求，替换连续拖动产生的过期请求。补齐深色连接卡片上禁用按钮的文字和背景颜色，取消状态清楚可见。
- README 顶部展示本版和全部历史版本记录，v0.11.0 的源码及验证链接固定到对应提交。

## 验证

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

JDK 21、Gradle 8.13、AGP 8.13.2、Kotlin 2.2.10、Android SDK 36。218 项测试通过，失败、错误和跳过均为 0。Lint 无错误，有 5 条依赖版本提示和 1 条既有同步 SharedPreferences 写入的 KTX 建议。构建成功。

新增 10 项回归覆盖取消期间的迟到握手、重复取消、取消后重连、旧连接清理、后台暂停及恢复、资源清理异常、取消后新资源登记、成功握手的资源交接、不可变相册索引、Wi-Fi socket 及路由清理和界面操作。原有文件完整性、删除复核、RAW/JPEG 隔离、遥控参数、FTP、横屏取景及快速翻页测试通过。

已查看 Robolectric API 35 的连接取消和遥控恢复页面截图。自动化交互使用 393×852 dp 竖屏，既有 852×393 dp 横屏测试通过。

## 安装包

- 文件为 `Z8Transfer-v0.12.0.apk`，包名为 `com.liuzh.z8transfer.wifi`，versionName 为 0.12.0，versionCode 为 14。
- 大小为 29,608,872 字节。
- SHA-256 为 `de73c9b4272b7d2bca2ea03d12a94dd183ef75bef377ba0301dfc40838a70ffd`。
- 签名证书 SHA-256 为 `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与 v0.11.0 测试包一致。
- apksigner 验签、ZIP 完整性、zipalign 16 KiB 和 4 个 ABI 原生库的 ELF LOAD 16 KiB 对齐检查通过。

## 实机待验证

本轮没有连接真实相机或手机。系统 MTP 的取消耗时取决于手机驱动，界面会等待清理完成。Z8 的 USB/Wi-Fi 取消与重连、后台返回后的取景、大相册实际滚动表现及外接盘持续收片仍需实机测试。没有测量实机帧率或传输提速。

---

# Z8 Transfer v0.11.0 UI 与连接优化

日期为 2026-12-04。基于 v0.10.0 提交 `f7504620019932dddc341e331686efb254db30f0`。

## 本次行为

- 补齐全局控件、卡片和文字配色，首页增加功能卡片。照片页保持格式、排序和列数入口，存储卡、日期和文件名搜索通过「筛选」展开。支持清除搜索、重置筛选和空列表恢复。工具区有高度上限并可单独滚动，页面切换时回到顶部。
- FTP 页的启停和接收状态固定在底部，编辑或滚动设置时仍可操作。复制参数后显示反馈。已有相机连接时提供明确的断开入口，并根据实际连接状态启用收片按钮。首页可查看后台 FTP 状态。
- 缓存相册的存储卡和日期选项，按批合并本机已下载标记。缩略图最多两个请求同时进入处理，网格滚动时暂停新请求，等待中的请求在连接或扫描代次变化后失效。保留相机协议自身的事务串行化。
- 连接失败或断开后可以按本进程中上次的连接配置手动重连。重复点击受连接状态约束，重连保留当前功能页，清理旧选择和旧会话。
- Wi-Fi 相机会话持有 Wi-Fi 锁，网络失去或关闭时释放。相机所在网络的 IPv4 子网变化会失效旧路由并关闭会话。FTP 服务运行时持有 Wi-Fi 锁，每两秒检查监听地址是否仍存在，地址消失后停止服务并保留错误提示，需刷新后手动启动。
- README 顶部直接展开全部可追溯的版本记录，并保留逐版源码和验证链接。

## 自动化验证

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

JDK 21.0.13.1、Gradle 8.13、AGP 8.13.2、Kotlin 2.2.10、Android SDK 36。

208 项测试通过，失败、错误和跳过均为 0。Lint 无错误，有 2 条依赖版本更新提示。Debug APK 构建成功。新增回归覆盖失败后重连、重复重连约束、重连后的页面与选择、筛选展开和重置、滚动工具区返回首页、FTP 底部操作、Wi-Fi 子网变化及锁释放。原有无线删除、拍摄参数、遥控切换、文件完整性和 FTP 协议测试通过。

已查看 Robolectric API 35 的 393×852 dp 首页、照片选择、筛选、遥控及 FTP 页截图。852×393 dp 横屏监看与参数操作测试通过。

## 安装包

- 文件为 `Z8Transfer-v0.11.0.apk`，包名为 `com.liuzh.z8transfer.wifi`，versionName 为 0.11.0，versionCode 为 13。
- 大小为 29,568,772 字节。
- SHA-256 为 `529add279d3ea2c79bce7c6ee73ef1b1895519af99f9e2ce8b8bdb52feeba773`。
- 签名证书 SHA-256 为 `513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与 v0.10.0 测试包一致。
- apksigner 验签、ZIP 完整性、zipalign 16 KiB 和 4 个 ABI 原生库的 ELF LOAD 16 KiB 对齐检查通过。

## 实机待验证

本轮没有连接真实 Z8、手机或外接 SSD。小米手机锁屏后的持续传输、热点切换、USB 拔插与授权、外接盘掉线、照片滚动帧率和遥控延迟仍需实机验证。Wi-Fi 锁的实际效果受 Android 版本及设备策略影响。本版重连由用户点击触发，进程结束后重新选择连接。既有大文件、RAW 解码和相机功能开放范围见后续历史记录。

---

# Z8 Transfer v0.10.0：FTP 自动收片

日期：2026-12-04。基于 v0.9.0 提交 `1d7e6d80dbe739d5f713dda618f875dcdcc0af40`。

- 「FTP 收片」页面提供局域网地址选择、默认 2121 的可配置端口、用户名和密码。收片服务通过前台服务运行，并显示实时接收进度及最近保存文件。
- 目的地可以是手机的 `Download/Z8Transfer FTP`，也可以是系统文件选择器授权的本机、SD 卡或 OTG 外接盘目录。外接盘边收边写。只有完整文件写入并同步后才向相机报告保存成功。
- 通过 TCP 回环验证 FTP 登录、PASV/EPSV、原始字节、同名保留、保存确认时机、存储错误、声明长度不符、停止清理及路径保护。通过模拟 Android 文件提供程序测试目录授权后的原片写入和回滚，以及手机待发布文件清理范围。
- `:app:testDebugUnitTest :app:lintDebug :app:assembleDebug` 通过。201 项用例全部通过，Lint 无错误。APK 验签、ZIP 与 4 个原生库的 16 KiB 对齐检查通过。
- APK 与 v0.9.0 使用相同包名和测试签名。版本号 0.10.0 / 12，文件大小 28,721,997 字节。SHA-256 为 `415690e9678d59812392e513443d225a0c18743901e4ba5ed861b95f80f392a8`。
- Z8 实际握手、手机热点、锁屏后台和小米手机的外接 SSD 挂载与供电仍待实机验证。

---

# Z8 Transfer v0.9.0：监看辅助与选片下载

日期：2026-11-25。基于 v0.8.0 提交 `2a80a64137bd7b7e2645fbcbc79a1b5deadbc51f`。

## 本次行为

- 遥控画面增加亮度直方图、斑马纹、峰值对焦和三分网格，各自独立开关。全屏监看收起参数控件并保留快门，横屏采用紧凑控制区，打开参数时保留画面。
- 预览分析在后台线程每秒最多五次，采样最长边 256 像素，不增加相机请求。直方图为 64 档亮度统计，斑马阈值为 RGB 亮度 235/255，峰值为预览边缘检测。结果不代表 RAW 数据曝光或相机 AF 合焦确认。
- 手机选片标记按原文件来源指纹保存，重连换句柄仍可恢复；卡身份或来源元数据改变后不继承。只改本机标记，最多 20000 项。
- 下载提供仅所选、RAW＋JPEG 成对、只 RAW、只 JPEG。配对核对当前会话、相机、卡编号及卷身份、目录和文件名主体；视频和其他格式保持原选择，缺少目标格式会显示数量。实际下载队列采用该计划；重试只针对失败原文件，删除清单保持明确所选。
- 连接信息按需读取手机、USB 权限、Wi-Fi 地址、VPN、通知和省电状态；针对常见手机系统给出设置提示。不增加联网探测，不自行切换连接或改变权限。

## 自动化验证

JDK 21.0.13.1 / Gradle 8.13 / AGP 8.13.2 / Kotlin 2.2.10 / Android SDK 36。

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

**193 项测试全部通过，无失败、错误或跳过；Lint 0 错误、7 条构建工具/依赖版本更新提示。Debug APK 构建成功。**

新增 17 项覆盖：RAW/JPEG 双向配对及去重、跨相机/卡/卷/目录/会话隔离、缺少目标格式、视频/HEIF 保留、失效选择拒绝、文件名大小写；亮度端点、斑马区域和条纹、峰值边缘、透明叠层及尺寸校验；标记持久化与来源变化；真实控制器的队列扩展；标记筛选、下载数量、全屏监看及横屏参数布局。保留零相册扫描遥控、参数回读、文件完整性和删除复核的全部回归。

Robolectric API 35 的 393×852 dp 竖屏与 852×393 dp 横屏交互通过。已检查新增监看、标记和配对下载界面截图。没有连接真实 Z8 或手机。

## 安装包

- 文件：`Z8Transfer-v0.9.0.apk`
- 包名：`com.liuzh.z8transfer.wifi`；versionName 0.9.0 / versionCode 11。
- 大小：29,301,036 字节。
- SHA-256：`0be2a1d23c3eea50aadcc461d133590dd53996dd193fec3c2e0b53a55e34212a`。
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`。
- apksigner 验签、zipalign 16 KiB 检查、4 个 ABI 原生库 ELF LOAD 16 KiB 对齐检查通过。
- 与实际 v0.8.0 APK 包名、签名一致，版本号递增，可覆盖安装。

## 实机验证边界

当前仍需在 Z8 与目标手机验证取景帧率、叠层延迟、峰值参考效果、标记恢复、配对下载和息屏传输。监看分析不会把预览提升为 RAW 测光仪。保留既有 MTP 大文件、标准 USB PTP 兼容性和按连接能力开放遥控的边界。录像/B 门起止、间隔拍摄、触屏对焦、STA/FTP、LUT 上传等仍属于后续版本范围。

---

# Z8 Transfer v0.8.0：分类遥控设置与拍摄模式

日期：2026-11-21。基于 0.7.0 提交 `01be5f65c02c2bdec28fb04eca58698a378e15c8`。

## 本次范围

- 目录扩展到 65 项设置/状态、10 类；52 项提供条件式写入路径、13 项保留只读。目录不等于 Z8 全部菜单或全部真机已验证功能。逐项策略见 [CAMERA_CONTROLS.md](CAMERA_CONTROLS.md)。
- P/A/S/M 模式切换，重新回读当前组更新光圈/快门权限；常用六项使用双列布局，模式与曝光补偿可同时看到，保留实时画面和快门。
- 扩展自动 ISO、测光/步长、对焦/AF 区域、图像品质/尺寸、RAW、色温、降噪、释放/自拍/菜单库、闪光补偿、取景、视频参数和状态读取。未开放或未适配项目显示原因。
- 仅进入参数面板读取当前组，进入遥控仍不枚举照片、不等待参数加载。每次写入复核设备描述符、权限和选项，单次写入后回读所选设置所在组，不自动重发。
- 支持字符串枚举（图像尺寸）和有界大整数范围（色温、张数）；按真实值而非选项下标写入。色温输入校验机身上下限与步长。
- 保留 16 位厂商属性发现，新增 Nikon GetVendorCodes 0x9439 参数 0x0d 的 32 位属性发现，完整保留 0x1dxxx 请求/写入编号。自适应数值项拒绝文本描述符；未知类型禁用。
- 能力报告可查看目录匹配情况、发现失败原因，并复制完整属性编号供后续实机适配。没有扫描或写入未知属性。
- 参数/取景/对焦/快门串行；视频参数类别禁用照片快门，未提供录像开始/停止。面板与输入框按深色背景设置文字颜色。

## 自动化验证

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

**176 项测试全部通过，Lint 0 错误（6 条 GradleDependency 更新提示），Debug APK 构建成功。** APK 签名与 16 KiB 对齐检查通过。

新增覆盖：模式值编码和权限联动、分组只读取已声明字段、扩展 32 位发现与完整写入编号、畸形发现列表回退、色温范围/步长和越界拒绝、精确 UTF-16 字符串选项/截断拒绝、机身选项改变后的写入复核、未适配/状态项目强制只读、自适应数值项拒绝文本类型、分组会话和文本回读，以及模式选择、常用模式/曝光补偿同屏、视频页快门限制、范围编辑和能力报告复制。保留原有零相册扫描、传输、删除和全部照片 UI 回归。

| 测试集 | 用例数 | 结果 |
|---|---:|---|
| CameraNavigationTest | 10 | 全通过 |
| CameraSettingsTest | 12 | 全通过 |
| DeletionEngineTest | 7 | 全通过 |
| NikonFocusMetadataTest | 4 | 全通过 |
| PhotoBrowserTest | 3 | 全通过 |
| PtpIpProtocolTest | 16 | 全通过 |
| PtpProtocolTest | 13 | 全通过 |
| RemoteCameraTest | 10 | 全通过 |
| RemoteSessionTest | 6 | 全通过 |
| ShootingParametersTest | 13 | 全通过 |
| TransferEngineTest | 17 | 全通过 |
| UsbSessionInitializerTest | 20 | 全通过 |
| ScreenTest | 36 | 全通过 |
| WifiDeletionTest | 5 | 全通过 |
| WifiRouteTest | 4 | 全通过 |

## 安装包校验

- 文件：`Z8Transfer-v0.8.0.apk`
- 大小：29,138,804 字节
- 包名：`com.liuzh.z8transfer.wifi`，versionName 0.8.0 / versionCode 10。
- SHA-256：`d6affd1d304934eaeb18d56a46dfd42ce7ca497426858d8c4235b01897c2a748`
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与 0.7.0 一致，可覆盖安装。

## 实机边界

本次没有连接真实 Z8/手机，没有实际调参、拍照或删除。52 条写入适配路径不代表当前相机一定全部可写；固件、镜头、P/A/S/M、自动 ISO、照片/视频状态和连接能力会限制可用性。优化校准、主体侦测、部分速度和卡槽策略仍只读，需结合实机数据继续适配。未接入录像/B 门起止、触屏对焦、间隔/焦点变化/像素变化拍摄、HDR 编排、视频分辨率/帧率/编码选择或云创/LUT 上传。系统 MTP 仍不开放遥控参数接口，标准 USB PTP 的既有兼容性边界保留。

协议和功能参考见 CAMERA_CONTROLS.md 中的 Nikon 官方手册及 libgphoto2 源码链接。

---

# Z8 Transfer v0.7.0：遥控拍摄参数调节

日期：2026-11-21。基于 0.6.0 提交 `5454fee531dbc290ee45dc8120ddde8906a79623`。

## 新行为

- 遥控页内调节快门、光圈、ISO、曝光补偿、白平衡。点击「拍摄参数」时读取，进入遥控本身不会额外等待参数、照片列表或缩略图加载。
- 参数面板位于同一页面，限制占用高度，上方实时画面和下方快门仍可见；可返回取景或用系统返回键收起。
- 仅使用设备声明的标准/尼康厂商属性。读取 DevicePropDesc 当前值、类型、读写权限和枚举/范围；不预设镜头光圈，不改 P/A/S/M、自动 ISO、释放模式、白平衡微调或具体色温。
- 尼康快门优先使用 D100 的分子/分母编码，标准曝光时间作为回退。特殊 B 门、Time、闪光同步档不提供选择，保留机身控制。
- 每次写入前重新读取描述符，复核可写和可选值。USB 发送同事务数据容器；PTP/IP 使用 data-phase 2、StartData、EndData。一次写入后回读五项参数；相机拒绝、连接丢失或回读不一致时不显示虚假的成功、不自动重发写入。
- 参数读取/写入与取景、对焦、快门在同一会话串行执行。操作期间快门禁用；正常完成后继续取景。机身改变设置后点「刷新」同步，显示值标记为「已读取」。
- 仍仅显式进入「下载照片」才枚举文件，参数操作与拍照均不扫描相册。保留照片浏览、删除、预览、批选、六列和翻页手柄等既有功能。

## 自动化验证

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

**160 项测试全部通过，Lint 0 错误（6 条 GradleDependency 更新提示），Debug APK 构建成功。** APK 签名与 16 KiB 对齐检查通过。

新增/扩展检查涵盖有符号与无符号属性、精确快门档位、范围展开上限、只读和畸形描述符、尼康厂商属性发现、修改前权限变化、写入一次与真实回读、不确定结果无重发、USB/PTP-IP 出站容器与事务编号、Wi-Fi 完整调参链路、参数与取景/快门串行、控制器零相册扫描，以及参数面板的选择、只读提示、失败刷新和可见快门。

| 测试集 | 用例数 | 结果 |
|---|---:|---|
| CameraNavigationTest | 10 | 全通过 |
| DeletionEngineTest | 7 | 全通过 |
| NikonFocusMetadataTest | 4 | 全通过 |
| PhotoBrowserTest | 3 | 全通过 |
| PtpIpProtocolTest | 16 | 全通过 |
| PtpProtocolTest | 13 | 全通过 |
| RemoteCameraTest | 10 | 全通过 |
| RemoteSessionTest | 5 | 全通过 |
| ShootingParametersTest | 13 | 全通过 |
| TransferEngineTest | 17 | 全通过 |
| UsbSessionInitializerTest | 20 | 全通过 |
| ScreenTest | 33 | 全通过 |
| WifiDeletionTest | 5 | 全通过 |
| WifiRouteTest | 4 | 全通过 |

## 安装包校验

- 文件：`Z8Transfer-v0.7.0.apk`
- 大小：29,009,784 字节
- 包名：`com.liuzh.z8transfer.wifi`，versionName 0.7.0 / versionCode 9。
- SHA-256：`61eec3b77bc58c726ccb867cef2ef9ee4529cdcd66a442c3927fa3aed2862967`
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，沿用 0.6.0 测试签名，可覆盖安装。

## 实机边界与协议依据

本次没有连接真实 Z8 或手机，没有实际修改机身参数、触发快门或删除文件。选项、可写性和实时生效效果取决于固件、P/A/S/M、镜头、自动 ISO、机身锁定及当前连接模式；设备拒绝时显示原因，请先在机身检查。调参期间取景请求会短暂停顿，未承诺零延迟或固定帧率。Android 系统 MTP 继续不提供遥控与参数控制，请使用相机开放能力的 Wi-Fi / 标准 USB PTP；标准 PTP 的既有手机兼容性问题保留。

编码和指令核对来源：[libgphoto2 ptp.h](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/ptp.h)、[config.c](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/config.c)、[ptp.c](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/ptp.c)、[ptpip.c](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/ptpip.c)。没有引入该项目的代码依赖。

---

# Z8 Transfer v0.6.0：遥控与下载独立页面，按需加载相册

日期：2026-11-21。基于 0.5.0 提交 `b365cecc3c38a630774bdd59a5450ad6a2f81027`。

## 问题与新行为

旧版连接成功立即扫描全卡；扫描状态禁用遥控入口；退出遥控拍照后又自动扫描，导致拍摄依赖相册加载完成。

- 初次连接后停留在功能首页，不读取照片列表。
- 「遥控拍摄」是独立页面，直接建立取景/拍照会话，保留明确的快门按钮。
- 仅进入「下载照片」后扫描相册。先选择下载页再连接也视为显式请求；先选择遥控页则在前台连接完成后直接开启遥控。
- 下载页扫描未结束时，遥控入口仍可用；取消扫描、等待当前相机事务结束后再开启取景，保留同一连接。
- 退出遥控、返回首页或后台停止不触发相册扫描；拍摄后的新文件在用户进入下载页时读取。
- 新一轮下载页访问更新列表，当前页重复点击不重复扫描；重新加载仍保留有效选择。旧扫描回调按连接、页面和扫描代次过滤。
- 真实原片下载、删除任务继续保持任务期间的切换限制，避免打断写入或删除。
- 相机连接在后台完成时不自动启动遥控；回到前台后需显式开启。

## 验证范围

CameraNavigationTest 使用真实 AppController 的连接与页面切换路径，注入可长时间保持未完成扫描的模拟相机，验证：连接时零扫描、遥控与快门零扫描、先选择页面再连接、取消未完成扫描并忽略迟到回调、拍后退出不扫描、下载页显式更新、原有选择保留、读取相册失败不妨碍遥控，以及后台连接不启动取景。

Compose 检查首页不显示相册、扫描期间遥控按钮可用、遥控全页没有列表控件、可直接切到下载页；同时回归单张预览删除、RAW 配套删除和所有既有协议/传输测试。

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

**135 项测试全部通过，Lint 0 错误，Debug APK 构建成功**。Lint 有 6 条固定依赖版本更新提示，未升级依赖、未忽略功能/API 检查。apksigner 验签与 zipalign 16 KiB 对齐检查通过。

| 测试集 | 用例数 | 结果 |
|---|---:|---|
| CameraNavigationTest | 9 | 全通过 |
| DeletionEngineTest | 7 | 全通过 |
| NikonFocusMetadataTest | 4 | 全通过 |
| PhotoBrowserTest | 3 | 全通过 |
| PtpIpProtocolTest | 14 | 全通过 |
| PtpProtocolTest | 11 | 全通过 |
| RemoteCameraTest | 10 | 全通过 |
| RemoteSessionTest | 3 | 全通过 |
| TransferEngineTest | 17 | 全通过 |
| UsbSessionInitializerTest | 19 | 全通过 |
| ScreenTest | 30 | 全通过 |
| WifiDeletionTest | 4 | 全通过 |
| WifiRouteTest | 4 | 全通过 |

## 安装包校验

- 文件：`Z8Transfer-v0.6.0.apk`
- 大小：28,862,768 字节
- 包名：`com.liuzh.z8transfer.wifi`，versionName 0.6.0 / versionCode 8。
- SHA-256：`643831b7710604755cd11f4e8e1f9ee2cbe7f10c4e420bb0c7e0d7ce8a90cdd8`
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与 0.5.0 相同，可覆盖更新。

## 实机边界

本次未连接真实 Z8 或手机，未实际触发快门或删除文件。扫描取消需要当前正在读取的相机响应先完成；不会强行中断协议数据流，也不能消除相机自身的连接、开取景或响应延迟。默认系统 MTP 的遥控限制及标准 USB PTP 的已知兼容性边界保留。

---

# Z8 Transfer v0.5.0：遥控拍照、实时取景与单张预览删除

日期：2026-11-20。基于已完成的 0.4.0 分支提交 `6803060b6c5d6346f78cf06b0d6e186e335b2dfe`，保留全部照片浏览改造。

## 新增实现

- 能力按相机当前连接的操作码开放；系统 MTP 提供说明，Wi-Fi PTP/IP 与标准 USB PTP 接入同一 Nikon 遥控引擎。
- 遥控页面自动开启可用取景，显示实际帧数/帧率，可暂停、恢复、自动对焦、拍照；帧只用于显示。
- 遥控、对焦、快门、帧拉取串行执行；快门只发送一次，不因相机忙、错误、响应丢失自动重发。未知结果时阻止继续拍照。
- 相机存储卡为拍照目标，不切换为仅 SDRAM；退出遥控后重扫列表并保留有效选择，可手动下载原片。
- 退出、后台停止或断连时结束取景、释放本会话取得的控制；清理失败则提示重连。画面超时显示停更提示，不将旧帧伪装为新帧。
- 单张预览提供删除按钮及确认，支持 RAW 配套 JPEG；删除后跳到剩余文件，最后一张删除后关闭预览。

## 协议依据

操作码与参数含义核对 [libgphoto2 ptp.h](https://github.com/gphoto/libgphoto2/blob/master/camlibs/ptp2/ptp.h) 及其 Nikon 取景/拍照实现；本项目自行实现 Kotlin 控制状态与会话管理。

| 指令 | 用途 / 参数 |
|---|---|
| 0x90C2 | 切换遥控模式；1 进入，0 释放本 App 成功取得的模式 |
| 0x90C8 | DeviceReady；只轮询相机状态，不触发拍照 |
| 0x9201 / 0x9202 / 0x9203 | 开始 / 结束 / 拉取实时取景；三项均声明支持才开放取景 |
| 0x90C1 | 相机声明支持时提供 AF Drive |
| 0x9207 | 优先卡内拍照，参数 0xffffffff（使用当前焦点）、0（相机存储卡）；需要时先独立对焦 |
| 0x100E | 未声明 0x9207 且声明标准拍照时使用，参数 0、0；发出快门后不切换其他指令重试 |

取景数据跳过 Nikon 帧头并提取完整 JPEG；限制协议数据、JPEG 大小与解码尺寸。收到忙状态可等待后继续读取画面，取景被相机中断时最多自动恢复一次；不自动重发拍照。

## 自动化验证

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

**123 项测试全部通过，Lint 0 错误、0 警告，Debug APK 构建成功**。apksigner 验签及 zipalign 16 KiB 对齐检查通过。

| 测试集 | 用例数 | 结果 |
|---|---:|---|
| DeletionEngineTest | 7 | 全通过 |
| NikonFocusMetadataTest | 4 | 全通过 |
| PhotoBrowserTest | 3 | 全通过 |
| PtpIpProtocolTest | 14 | 全通过 |
| PtpProtocolTest | 11 | 全通过 |
| RemoteCameraTest | 10 | 全通过 |
| RemoteSessionTest | 3 | 全通过 |
| TransferEngineTest | 17 | 全通过 |
| UsbSessionInitializerTest | 19 | 全通过 |
| ScreenTest | 27 | 全通过 |
| WifiDeletionTest | 4 | 全通过 |
| WifiRouteTest | 4 | 全通过 |

## 安装包校验

- 文件：`Z8Transfer-v0.5.0.apk`
- 大小：28,809,532 字节
- 包名：`com.liuzh.z8transfer.wifi`，versionName 0.5.0 / versionCode 7。
- SHA-256：`71ef991f194fed9e16e0bd213780d2d2b5c041673f77061e291237fb6d9979d9`
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与 0.4.0 相同，可覆盖更新。

新增测试覆盖模式释放、实际 USB / PTP-IP 容器中的操作码与卡目标参数、快门不重发、忙/对焦失败/结果不明、JPEG 边界、暂停恢复和取消清理，以及 Compose 遥控按钮、后台停止、预览删除、RAW 配套删除和翻页后的删除目标。

## 实机边界

没有连接真实 Z8/手机，也没有实际触发拍摄或删除。需要在 Z8 + 小米手机验证当前固件是否开放控制指令、Wi-Fi 控制认证、标准 USB PTP 的已知发送问题、取景帧头/方向/帧率/延迟、AF 与快门、卡内新文件发现及退出清理。不能将模拟协议流或界面截图视为真机画面。

0.5.0 不提供曝光/ISO/光圈等参数修改、指定对焦点、录像或 Bulb 控制；相机应选择普通照片单张模式。默认系统 MTP 浏览/下载保留。

---

# Z8 Transfer v0.4.0：照片浏览与删除改造

日期：2026-11-20。基于仓库 main 的 `f7a7465a378944d59ed7d61bda06696f8e77b35b`。

## 本次实现

| 需求 | 行为 |
|---|---|
| 排序按钮 | 时间、名称、大小各支持升降序，保留原有选择 |
| 长按滑动批量选择 | 连续范围选择/取消、反向缩回恢复原始选择、边缘自动滚动 |
| RAW / JPEG 筛选 | 独立格式入口，与存储卡、日期、文件名筛选叠加 |
| Wi-Fi 删除 | 按 DeleteObject 能力开放；逐文件复核会话、存储卡卷、元数据、保护状态；无通配、无自动重试 |
| 对焦框开关 | 读取 Nikon AFInfo2 0400 明确坐标，按 EXIF 方向变换并随图片缩放/平移；无坐标时显示提示 |
| 六列 | 1–6 列菜单，4–6 列紧凑展示 |
| 翻页手柄 | 网格右侧拖动定位，提供无障碍进度操作和拖动序号 |
| RAW 配套 JPEG 删除 | 确认框可选，限定同卡卷/同目录/同主文件名，大小写和 .jpg/.jpeg 兼容；改变选项后重新确认 |

NEF 优先使用配套 JPEG；没有配套时尝试读取内嵌 JPEG。此功能读取内嵌预览，未实现 RAW 像素解码。JPEG/HEIF 原图缓存上限 64 MiB，NEF 192 MiB，内嵌 JPEG 32 MiB。对焦坐标与预览使用相同来源和方向。

## 自动化验证

JDK 21.0.13.1 / Gradle 8.13 / AGP 8.13.2 / Kotlin 2.2.10 / compileSdk、targetSdk 36 / minSdk 29。

```bash
./gradlew --max-workers=2 :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

完整检查通过：**103 项测试全部通过，Lint 0 错误、0 警告，Debug APK 构建成功**。apksigner 验签与 zipalign 16 KiB 对齐检查通过。

| 测试集 | 用例数 | 结果 |
|---|---:|---|
| DeletionEngineTest | 7 | 全通过 |
| NikonFocusMetadataTest | 4 | 全通过 |
| PhotoBrowserTest | 3 | 全通过 |
| PtpIpProtocolTest | 14 | 全通过 |
| PtpProtocolTest | 11 | 全通过 |
| TransferEngineTest | 17 | 全通过 |
| UsbSessionInitializerTest | 19 | 全通过 |
| ScreenTest | 21 | 全通过 |
| WifiDeletionTest | 3 | 全通过 |
| WifiRouteTest | 4 | 全通过 |

## 安装包校验

- 文件：`Z8Transfer-v0.4.0.apk`
- 大小：28,614,364 字节
- SHA-256：`fc398a7ce59d656bf05b73c7556e836851a8e380817522de1803a98637d1b51c`
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`，与仓库原 0.3.2 记录一致，可覆盖更新。

测试使用本地合成 EXIF/TIFF、PTP/IP 字节流、Robolectric API 35（393×852 dp）和 Compose 触控注入。
Wi-Fi 删除验证实际经过 WifiPtpTransport 和 PtpIpProtocol，检查 DeleteObject 的句柄和参数；拒绝、不支持、受保护、卡卷变化、元数据变化、旧会话均有覆盖。

## 实机验证边界

本次没有连接真实 Z8 或手机，没有实际删除相机文件。需在用户设备验证 Wi-Fi 固件是否开放删除及保护状态反馈、长按拖选与边缘滚动、1–6 列布局、手柄定位，以及不同方向的 NEF/JPEG 对焦框位置。

对焦框只支持 AFInfo2 0400 的明确矩形坐标；没有坐标的 AF 点掩码、其他布局、HEIF、视频或无法解码的内嵌预览不承诺显示。无线删除被相机拒绝时显示错误，用户可在相机中删除。RAW 和 JPEG 独立逐项执行，部分失败会分别报告。

公开测试签名与 0.3.2 相同，包名继续使用 `com.liuzh.z8transfer.wifi`，versionName 0.4.0 / versionCode 6。

---

# Z8 Transfer v0.3.2：系统 MTP 默认连接验证记录

日期：2026-11-09。

## 用户实机反馈与本次判断

用户：Xiaomi 2509FPN0BC / Android 17，Nikon Z8 USB VID/PID 04b0/0451；接口 class=6/subclass=1/protocol=1，bulk IN 0x81 / OUT 0x02，maxPacket 1024。v0.3.1 的首个 GetDeviceInfo 0x1001 命令在 USB 发送阶段失败，后续系统 MTP 也无法读取信息和卡；用户确认 0.1.0 test 有线正常。

当前源码确认 v0.3.1 会先打开自写 PTP，失败后自动打开系统 MTP。先前失败是否改变了设备/驱动状态尚属推断，本次没有 USB 总线抓包或真实手机。基于用户版本对照，移除默认连接中的自写 PTP 前置尝试，直接使用 Android MtpDevice。

## 当前行为

- AppState 默认 SYSTEM_MTP，直接 UsbManager.openDevice → MtpDevice.open；不先手动 claim、不先发自写 PTP 命令。
- 一次连接只调用一个已选择的驱动；系统失败不自动尝试标准 PTP，标准发送失败也不立即接着打开系统 MTP。
- 标准 PTP 仅在未连接时手动选取「标准 PTP（实验）」才运行，不宣称已解决这台 Android 17 的底层命令发送失败。
- 默认值不保存为实验偏好；新进程启动恢复系统 MTP。连接/任务进行时不可切换，连接后隐藏选择器并显示实际连接标签。
- 全屏、选择下载、USB 确认后删除、视频/代理显示和 Wi-Fi 实现保留。
- 系统 MTP 原有大于等于 4 GiB/大小未知文件的保守拒绝保留，文件仍可显示，不会自动换驱动或发布截断成功副本。该限制在入口明确显示。

## 自动化检查

JDK 21.0.2 / Gradle 8.13 / AGP 8.13.2 / Kotlin 2.2.10 / compileSdk、targetSdk 36 / minSdk 29。

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

构建和全部 87 项测试通过。Lint 0 错误；3 条固定依赖更新提示（GradleDependency / NewerVersionAvailable），没有忽略功能/API 兼容性错误。

| 测试集 | 用例数 | 结果 |
|---|---:|---|
| DeletionEngineTest | 7 | 全通过 |
| PtpIpProtocolTest | 14 | 全通过 |
| PtpProtocolTest | 11 | 全通过 |
| TransferEngineTest | 17 | 全通过 |
| UsbSessionInitializerTest | 19 | 全通过 |
| ScreenTest | 15 | 全通过 |
| WifiRouteTest | 4 | 全通过 |

关键回归：默认连接绝不执行 raw PTP，实验模式必须主动选择，任一失败/取消都不会换到另一驱动，选择方式不会自动发起连接，忙时无法更改、连接后显示实际系统 MTP 标签。检查了 API 35 / 393×852 dp / Robolectric 原生图形截图，默认系统连接和文件大小限制可见。

其余回归包括文件完整性/回滚、删除保护、USB 合成协议流、16 KiB 数据阶段、PTP/IP 本机 TCP 模拟相机、Wi-Fi 路由模拟和全屏/预览/代理等交互。它们不能代替真实 USB/HyperOS、视频编码和相机测试。

## 安装包校验

应用名 `Z8 Transfer Wi-Fi`，包名 `com.liuzh.z8transfer.wifi`，versionCode 5，versionName 0.3.2。apksigner 校验及与实际 v0.3.1 APK 的签名比对通过，可覆盖 v0.3.0/0.3.1。zipalign 16 KiB 和各 ABI 原生库 ELF LOAD 对齐检查通过。

- APK：`Z8Transfer-v0.3.2-mtp-default.apk`
- 大小：28,374,836 字节
- SHA-256：`b959ad929af2814fbf33bceb96947c0d6421a5abd93b80b109c61dce11ba0625`
- 签名证书 SHA-256：`513855ef2625e9748888bf597768d9e056b297b80ec592e09d950203c45e398e`

工程中的公开测试密钥仅供连续测试更新，不能用作正式发布签名。旧 0.1/0.2 为独立包名/签名，保留即可，测试时退出旧 App，避免同时访问相机。

## 尚待实机验证

- 0.3.2 在用户这台手机上是否恢复连接，及预览/下载/删除、双卡、后台和速度。此次没有真实下载或删除相机文件。
- 同步 raw PTP 发送失败的系统级原因仍未解决；实验模式保留供排查，不作为本机大视频解决方案。
- 系统 MTP 大文件限制、Wi-Fi AP 实际固件兼容性、无 N-RAW/ProRes RAW 解码、无电脑/PIN/STA 专有认证、无线删除、自动重连与单文件断点续传等边界仍在。
