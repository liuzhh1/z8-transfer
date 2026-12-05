# 版本更新与测试安装包记录

本页集中保存各版本更新、精确源码提交、验证记录及原始测试包 SHA-256。最新源码版本为 **v0.14.0**；本次介绍材料同步没有修改 App 功能或增加新的 App 版本。

[项目首页](../../README.md) · [完整版本历史](../../CHANGELOG.md) · [页面与功能说明](../FEATURE_GUIDE.md) · [全部海报](../posters/README.md)

## GitHub 发布状态

截至 2026-12-05，本次同步前公开的 GitHub Release 为 [v0.3.2](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.3.2)。v0.4.0–v0.14.0 的源码与下列更新说明已具备，各原始测试 APK 已核验；**Releases 安装包附件仍待补传**。源码同步、更新说明入库不等同于 Release 已发布，本页不提供尚不存在的安装包下载链接。

历史记录与包名保留原版本信息，不将旧版本重新构建后冒充原始测试包。全部开发测试包的适用边界以对应验证记录为准。

## 逐版说明

| 版本 | 主要更新 | 详细记录 | 对应源码 |
| --- | --- | --- | --- |
| v0.3.2 | 默认系统 MTP，保留浏览、预览、下载与删除 | [GitHub Release](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.3.2) | [f7a7465](https://github.com/liuzhh1/z8-transfer/commit/f7a7465a378944d59ed7d61bda06696f8e77b35b) |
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
