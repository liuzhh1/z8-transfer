# Z8 Transfer 项目介绍海报

本页收录 **v0.20.1 Beta 更新海报**及历史 **1 张总览 + 5 张功能与页面详解**。最新更新海报涵盖 v0.20.0 交互工作流与 v0.20.1 拨盘透明背景修复；六张历史介绍对应 v0.14.0，第三张采用最终修订版。

[项目首页](../../README.md) · [完整页面与功能说明](../FEATURE_GUIDE.md) · [版本记录](../releases/README.md)

海报采用生成式配图；手机画面、图标、示例参数和文件为功能示意，不是 App 实机截图。可用能力与操作边界请同时阅读文本说明和 [验证记录](../../VALIDATION.md)。

| 编号 | 内容 | 原图 |
| --- | --- | --- |
| v0.20.1 | 交互焕新：透明拨盘、导航、选片、删除反馈与取景内设置 | [PNG](v0.20.1-update.png) |
| 00 | 项目总览：照片传输、按需选片、遥控、FTP | [PNG](00-overview.png) |
| 01 | 首页导航、USB / Wi-Fi、保存配置、取消重连与诊断 | [PNG](01-home-and-connection.png) |
| 02 | 日期与格式加载、提前使用结果、网格、排序、标记与批选 | [PNG](02-photo-loading-and-selection.png) |
| 03 | 全屏预览、对焦框、RAW/JPEG、原片下载、目录与删除 | [PNG](03-preview-download-and-management.png) |
| 04 | 实时取景、对焦快门、拍摄参数、全屏与监看辅助 | [PNG](04-remote-shooting-and-monitoring.png) |
| 05 | FTP 连接参数、拍后上传、手机/外接盘和接收状态 | [PNG](05-ftp-and-storage.png) |

## v0.20.1 更新海报

![Z8 Transfer v0.20.1 Beta 交互焕新更新海报](v0.20.1-update.png)

[下载原图](v0.20.1-update.png) · [完整安装包与版本发布](https://github.com/liuzhh1/z8-transfer/releases/tag/v0.20.1) · [更新与验证](../releases/v0.20.1.md)

原图为 1024 × 1536 PNG。363 项测试与 GitHub 发布状态已核验；手机画面为功能示意，真实手机与相机联调仍待验证。

## 00 项目总览

![Z8 Transfer 项目总览](00-overview.png)

## 01 首页与相机连接

![首页与相机连接详细介绍](01-home-and-connection.png)

## 02 照片加载与高效选片

![照片加载与高效选片详细介绍](02-photo-loading-and-selection.png)

## 03 预览、下载与文件管理

![预览、下载与文件管理详细介绍，最终修订版](03-preview-download-and-management.png)

补充说明：图中的绿色对焦框只示意叠加效果；真实文件需要支持的 Nikon 坐标元数据。重复导入会检查来源元数据及本地副本，不是遇到同名文件就直接跳过。

## 04 遥控拍摄与专业监看

![遥控拍摄与专业监看详细介绍](04-remote-shooting-and-monitoring.png)

## 05 FTP 自动收片与存储

![FTP 自动收片与存储详细介绍](05-ftp-and-storage.png)

常规 USB / Wi-Fi 原文件下载保存到手机默认目录；海报中的外接盘目录选择属于 FTP 收片功能。

图像清单与 SHA-256 见 [manifest.json](manifest.json)。
