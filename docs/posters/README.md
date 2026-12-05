# Z8 Transfer 项目介绍海报

本页收录 **1 张总览 + 5 张功能与页面详解**，对应 v0.14.0 Android 开发测试版。第三张采用已修正重复导入说明的最终版本，未收录被替换的初稿。

[项目首页](../../README.md) · [完整页面与功能说明](../FEATURE_GUIDE.md) · [版本记录](../releases/README.md)

海报采用生成式配图；手机画面、图标、示例参数和文件为功能示意，不是 App 实机截图。可用能力与操作边界请同时阅读文本说明和 [验证记录](../../VALIDATION.md)。

| 编号 | 内容 | 原图 |
| --- | --- | --- |
| 00 | 项目总览：照片传输、按需选片、遥控、FTP | [PNG](00-overview.png) |
| 01 | 首页导航、USB / Wi-Fi、保存配置、取消重连与诊断 | [PNG](01-home-and-connection.png) |
| 02 | 日期与格式加载、提前使用结果、网格、排序、标记与批选 | [PNG](02-photo-loading-and-selection.png) |
| 03 | 全屏预览、对焦框、RAW/JPEG、原片下载、目录与删除 | [PNG](03-preview-download-and-management.png) |
| 04 | 实时取景、对焦快门、拍摄参数、全屏与监看辅助 | [PNG](04-remote-shooting-and-monitoring.png) |
| 05 | FTP 连接参数、拍后上传、手机/外接盘和接收状态 | [PNG](05-ftp-and-storage.png) |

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
