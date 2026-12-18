# 版本更新与安装包记录

本页集中保存各版本更新、源码、验证记录及安装包 SHA-256。当前同步版本为 **v0.20.1 Beta**，见[更新与集成验证](v0.20.1.md)。公开安装包以 GitHub Releases 的附件为准。

[项目首页](../../README.md) · [完整版本历史](../../CHANGELOG.md) · [页面与功能说明](../FEATURE_GUIDE.md) · [全部海报](../posters/README.md)

## GitHub 发布状态

v0.20.1 已于 2026-12-18 发布为 [Beta 预发布](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.20.1)，源码通过 [PR #11](https://github.com/liuzhh1/z8-transfer/pull/11) 合入 main。包含 [完整独立 APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.20.1/Z8Transfer-v0.20.1-beta-full.apk)、完整源码、原始修改包、交互验收、界面对比及集成测试报告。版本 0.20.1 / 34；363 项测试通过。已核验 GitHub 全部附件的大小及 SHA-256 与本地上传文件一致，APK 保持 dot 原包字节。发布标签指向 `037ab34f5bd1e957dedc6f679944e16831fe2ddb`。

v0.19.1 已有 GitHub 发布页但无 APK 附件；v0.20.0 的累计工作随 v0.20.1 同步。[开发交互验收](v0.20.0.md)。

v0.17.5 已发布为 [预发布](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.17.5)，包含 [完整独立 Beta APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.17.5/Z8Transfer-v0.17.5-beta-full.apk)、原始源码修改包、更新说明和验证记录。GitHub 附件大小及 SHA-256 与上传原包一致，源码已通过 PR #10 合入 main。见 [更新与集成验证](v0.17.5.md)。

v0.17.4 的 Release / Beta APK 已在本轮交付，尚未作为 GitHub Release 发布。长按交互与布局说明见 [v0.17.4](v0.17.4.md)。

v0.17.3 的 Release / Beta APK 已在本轮交付，尚未作为 GitHub Release 发布。源码与本轮回归见 [v0.17.3 说明](v0.17.3.md)。

v0.17.2 已发布为 [预发布](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.17.2)，包含 [Release APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.17.2/Z8Transfer-v0.17.2-release.apk) 和 [Beta APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.17.2/Z8Transfer-v0.17.2-beta.apk)。附件大小及 GitHub SHA-256 与本次交付一致，沿用原证书。

v0.17.1 已发布为 [预发布](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.17.1)，包含 [Release APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.17.1/Z8Transfer-v0.17.1-release.apk) 和 [Beta APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.17.1/Z8Transfer-v0.17.1-beta.apk)。附件大小和 GitHub SHA-256 均与本次交付一致；签名沿用上一版。


v0.17.0 已发布为 [预发布](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.17.0)，包含私有签名 [Release APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.17.0/Z8Transfer-v0.17.0-release.apk) 与可覆盖旧测试版的 [Beta APK](https://github.com/liuzhh1/z8-transfer/releases/download/v0.17.0/Z8Transfer-v0.17.0-beta.apk)。两份附件大小及 GitHub SHA-256 摘要均与本地交付一致；不包含私钥备份。

v0.16.1 已发布为 [开发测试版](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.16.1)，含 [原始 APK 附件](https://github.com/liuzhh1/z8-transfer/releases/download/v0.16.1/Z8Transfer-v0.16.1.apk)；附件大小与 SHA-256 已核对。

截至 2026-12-05 已核验 [v0.14.0](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.14.0) 与 [v0.13.0](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.13.0) 开发测试发布页及同名 APK 附件。v0.15.0 已发布为 [开发测试版](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.15.0)，含 [原始 APK 附件](https://github.com/liuzhh1/z8-transfer/releases/download/v0.15.0/Z8Transfer-v0.15.0.apk)，大小及 SHA-256 与本次交付一致。其余历史版本附件状态以实际发布页为准。

历史记录与包名保留原版本信息，不将旧版本重新构建后冒充原始测试包。全部开发测试包的适用边界以对应验证记录为准。

## 逐版说明

| 版本 | 主要更新 | 详细记录 | 对应源码 |
| --- | --- | --- | --- |
| v0.3.2 | 默认系统 MTP，保留浏览、预览、下载与删除 | [GitHub Release](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.3.2) | [f7a7465](https://github.com/liuzhh1/z8-transfer/commit/f7a7465a378944d59ed7d61bda06696f8e77b35b) |
| v0.20.1 Beta | 拨盘中央背景透明，累计交互工作流更新 | [更新与验证](v0.20.1.md) | [主线](https://github.com/liuzhh1/z8-transfer/tree/main) |
| v0.20.0 Beta | 导航、加载、选片、删除与局部反馈 | [交互验收](v0.20.0.md) | 随 v0.20.1 同步 |
| v0.19.1 Beta | 三款主题与设置预览 | [设计与验证](v0.19.1.md) | [f41a3a8](https://github.com/liuzhh1/z8-transfer/commit/f41a3a8cd226fd1a6ffc2ce5b4c01f263230e22e) |
| v0.17.6 | 调参设置入口调整、连续监看与参数可用性核查 | [完整功能](v0.17.6.md) | [主线](https://github.com/liuzhh1/z8-transfer/tree/main) |
| v0.17.5 | 单击调参、自动应用队列、连接复用 | [更新与验证](v0.17.5.md) | [主线](https://github.com/liuzhh1/z8-transfer/tree/main) |
| v0.17.4 | 底部长按调参、固定布局与展开收起动画 | [更新与验证](v0.17.4.md) | [开发分支](https://github.com/liuzhh1/z8-transfer/tree/codex/v0.17.3-half-circle-dial) |
| v0.17.3 | 半圆拨盘、连续转动、松手吸附与透明合成 | [更新与验证](v0.17.3.md) | [开发分支](https://github.com/liuzhh1/z8-transfer/tree/codex/v0.17.3-half-circle-dial) |
| v0.17.2 | 调参设置弹窗、控件透明度与档位拨盘 | [更新与验证](v0.17.2.md) | [48dd48c](https://github.com/liuzhh1/z8-transfer/commit/48dd48c4abed4e169d50610107c7d0dc6284b27f) |
| v0.17.1 | 参数叠层、拨盘与透明度、响应式布局修复 | [更新与验证](v0.17.1.md) | [5428ba2](https://github.com/liuzhh1/z8-transfer/commit/5428ba238802f1c8a0c9b986f38ed32e4f8bb506) |
| v0.17.0 | 私有签名、恢复队列与分段续传、发布日志和性能加固 | [更新与验证](v0.17.0.md) | [017cbce](https://github.com/liuzhh1/z8-transfer/commit/017cbce6fa6fd0c01019160b07687400a38f55d8) |
| v0.16.1 | 修复取景选点闪动、手势响应和参数初始空白 | [更新与验证](v0.16.1.md) | [0d8485e](https://github.com/liuzhh1/z8-transfer/commit/0d8485e681166b4a8f2d1eed4a20be9d709d53f8) |
| v0.16.0 | 实时取景触摸选点与 AF、机身区域显示 | [更新与验证](v0.16.0.md) | [8d90b8b](https://github.com/liuzhh1/z8-transfer/commit/8d90b8bddfcfb74043831bdf7749dc4921fee1bf) |
| v0.15.2 | 工具栏与照片网格平滑过渡、保持浏览位置 | [更新与验证](v0.15.2.md) | [bd3cf10](https://github.com/liuzhh1/z8-transfer/commit/bd3cf10fd574f1ae4fdc892abb3efb4bbf381f8e) |
| v0.15.1 | 参数遮挡与长文本修复、固定确认、展开设置和对焦说明 | [更新与验证](v0.15.1.md) | [0d88876](https://github.com/liuzhh1/z8-transfer/commit/0d888769699c89395d78d087659fab32da106835) |
| v0.15.0 | 紧凑照片网格、浮现手柄、相机式遥控与吸附标尺、RGB 监看 | [更新与验证](v0.15.0.md) | [20d1f32](https://github.com/liuzhh1/z8-transfer/commit/20d1f321dd5d4bea87603b2a944b6c15a1ae1f79) |
| v0.14.0 | 按条件加载照片 | [更新说明与校验](v0.14.0.md) | [165882e](https://github.com/liuzhh1/z8-transfer/commit/165882e1de0b105bb9a3089bf43c48451e6eca50) |
| v0.13.0 | 保存热点与预览、界面优化 | [更新说明与校验](v0.13.0.md) | [7e831b6](https://github.com/liuzhh1/z8-transfer/commit/7e831b66f4fd7bf32ad0fd75b36516df5d44055e) |
| v0.12.0 | 连接取消与相册响应优化 | [更新说明与校验](v0.12.0.md) | [1d03435](https://github.com/liuzhh1/z8-transfer/commit/1d03435d10cb7718c6722766215c1e7478657221) |
| v0.11.0 | UI 与连接优化 | [更新说明与校验](v0.11.0.md) | [ec64e54](https://github.com/liuzhh1/z8-transfer/commit/ec64e543f33d49f899e3aef9f516aca26244e328) |
| v0.10.0 | FTP 自动收片 | [更新说明与校验](v0.10.0.md) | [f750462](https://github.com/liuzhh1/z8-transfer/commit/f7504620019932dddc341e331686efb254db30f0) |
| v0.9.0 | 监看辅助与选片下载 | [更新说明与校验](v0.9.0.md) | [1d7e6d8](https://github.com/liuzhh1/z8-transfer/commit/1d7e6d80dbe739d5f713dda618f875dcdcc0af40) |
| v0.8.0 | 扩展拍摄参数 | [更新说明与校验](v0.8.0.md) | [2a80a64](https://github.com/liuzhh1/z8-transfer/commit/2a80a64137bd7b7e2645fbcbc79a1b5deadbc51f) |
| v0.7.0 | 遥控参数调节 | [更新说明与校验](v0.7.0.md) | [01be5f6](https://github.com/liuzhh1/z8-transfer/commit/01be5f65c02c2bdec28fb04eca58698a378e15c8) |
| v0.6.0 | 遥控与下载独立页面 | [更新说明与校验](v0.6.0.md) | [5454fee](https://github.com/liuzhh1/z8-transfer/commit/5454fee531dbc290ee45dc8120ddde8906a79623) |
| v0.5.0 | 遥控拍照与实时取景 | [更新说明与校验](v0.5.0.md) | [b365cec](https://github.com/liuzhh1/z8-transfer/commit/b365cecc3c38a630774bdd59a5450ad6a2f81027) |
| v0.4.0 | 照片浏览与删除改造 | [更新说明与校验](v0.4.0.md) | [6803060](https://github.com/liuzhh1/z8-transfer/commit/6803060b6c5d6346f78cf06b0d6e186e335b2dfe) |

## 安装包核验

[机器可读清单](manifest.json) · [SHA-256 清单](apk-checksums.sha256)

清单只包含版本、包名、大小、校验值和源码对应关系，不包含本机路径、账号凭据或私人下载地址。APK 应放在 GitHub Releases 附件中，不作为源码文件提交；海报 PNG 则位于 `docs/posters/`。

## 早期测试版

v0.1 系列 / v0.2 系列使用独立包名或签名，v0.3.0 / v0.3.1 的连接策略与当前默认系统 MTP 不同。其历史背景保留在 [CHANGELOG.md](../../CHANGELOG.md)，不虚构缺少原始包的历史附件。
