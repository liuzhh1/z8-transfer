# Z8 Transfer v0.18.1：拍摄工作台

源码基线：`0c67a0bc36e1c3f577b5b319d865209e47c06240`（v0.17.6）。

v0.18.1：修复少数页面标题未继承深色文本色的问题，并补充验证其默认前景色的测试。

## 设计依据

参考 [Apple Design Skill（dickwu）](https://github.com/dickwu/apple-design-skill) 的跨平台设计思路，以及 [Apple HIG 文字](https://developer.apple.com/design/human-interface-guidelines/typography)、[Apple HIG 布局](https://developer.apple.com/design/human-interface-guidelines/layout) 和 [Android 可访问性](https://developer.android.com/guide/topics/ui/accessibility/apps)。这是 Android 工具，不移植 iOS 手势、Apple 字体或材质。使用 Compose Material 3、Android 返回与系统深浅色。没有安装或执行参考项目的脚本，也没有增加第三方依赖。

## 已重构

| 位置 | 变化 |
| --- | --- |
| 首页 | 将相机连接反馈与功能入口分开，明确遥控、选片与下载、FTP 的区别。小屏或大字体让标题和连接操作换行。 |
| 设计系统 | 新增暖白 / 石墨主题与琥珀色主要动作。导航选中、状态、信息、危险操作使用独立的颜色角色，并保留文字区分。 |
| 照片页 | 从主界面抽出照片控件组件；格式、列数、排序、存储卡、日期和文件名仍可用。增加结果数读屏说明和照片的可访问选择动作；把下载作为主按钮，删除仍须确认。 |
| 遥控页 | 分开显示实时、等待、暂停、不可用、退出。快门点击覆盖整环；监看开关有读屏状态，并保留直方图、斑马纹、对焦框等原有功能。 |
| FTP 页 | 把保存位置、连接参数和最近收片分区；启停位置固定且状态持续可见。 |

主题的十组主要文字/背景对比（含深浅色主按钮、普通正文、次要正文、主容器和错误容器）按 WCAG sRGB 相对亮度核算，最低 **7.23:1**。这不是对 App 所有颜色、系统缩放、实景照片覆盖层或 TalkBack 的完整认证。

## 未改变的边界

- 相机控制、USB / Wi-Fi / FTP 协议、文件身份与 RAW/JPEG 配对、下载队列、断点续传、去重台账、数据迁移和签名配置保持原实现。
- 新版 Beta 仍走仓库已有 Wi-Fi 测试渠道，包名 `com.liuzh.z8transfer.wifi`。正式渠道必须使用用户原私有证书。本源码不会生成、读取或替换正式私钥。
- 触屏取景/对焦的实际机身响应不能由 Android 模拟测试确认。不要用存有重要未备份照片的相机卡测试删除流程。

## 构建与回归

JDK 21、Android SDK 36、Gradle 8.13。切到源码目录，在具备 Android 工具链的电脑上运行：

```sh
./gradlew :app:testDebugUnitTest :app:lintBeta :app:assembleBeta
```

Windows 使用 `gradlew.bat`。Beta 安装包输出目录为 `app/build/outputs/apk/beta/`。正式渠道需原有私有签名配置，再执行 `assembleRelease`。
