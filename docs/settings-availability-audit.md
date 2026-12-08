# 拍摄参数不可用项核实与开发计划

核对基线为 `main` 的 `301234d`。当前目录有 65 项，其中 52 项已实现按能力写入，9 项因适配未完成而保持只读，另有 4 项状态读数。完整编号和分类见[遥控设置适配矩阵](../CAMERA_CONTROLS.md)。本次根据项目代码、尼康和商业软件的公开资料核实，写入权限和档位映射待用 Z8 实测。

## 9 项待适配设置

| 项目 | 功能与远控依据 | 开发安排与验收 |
|---|---|---|
| 动态 D-Lighting `0xd14e` | Z8 [照片菜单](https://onlinemanual.nikonimglib.com/z8/en/psm_active_d-lighting_130.html)支持，NX Tether 的[拍摄设置](https://nikonimglib.com/nx_tether/onlinehelp/en/03_shooting_settings_pane_14.html#settinglist_still)提供选择入口。 | **第一批**。采集照片模式实际枚举，逐一核对档位名称。用机身切换档位验证读取，再从 App 写入两个不同档位并回读，验证不提供该项的模式仍正确禁用。 |
| 优化校准 `0xd200` | Z8 支持[选择优化校准](https://onlinemanual.nikonimglib.com/z8/en/psm_set_picture_control_126.html)，NX Tether 的[拍摄设置](https://nikonimglib.com/nx_tether/onlinehelp/en/03_shooting_settings_pane_14.html#settinglist_still)支持选择。 | **第一批**。核对照片模式下选择预设的属性类型或专用操作，先支持可识别的预设。验证标准、单色等预设的写入和回读，遇到未知数据保留只读。自定义预设编辑和导入另行立项。 |
| 主体侦测档位 `0x1d005` | Z8 [对焦手册](https://onlinemanual.nikonimglib.com/z8/en/focus_31.html)说明主体类别，NX Tether 的[拍摄设置](https://nikonimglib.com/nx_tether/onlinehelp/en/03_shooting_settings_pane_14.html#settinglist_still)明确提供优先主体选择。 | **第一批**。按照片和视频分别核对属性和枚举，保持 32 位编号。联测 AF 区域模式，验证只显示当前机身返回且已识别的选项，写入后回读。 |
| 取景放大档位 `0xd1a3` | [NX Tether](https://nikonimglib.com/nx_tether/onlinehelp/en/03_liveview_window_15.html)支持放大预览显示，[CamRanger Z8](https://camranger.com/knowledge-base/nikon-z8/)列出 Live View Zoom。公开资料未确认这些入口使用 `0xd1a3`。 | **第二批**。先核对该属性的可写性和几何变化。如果机身放大路径验证通过，连同触摸对焦坐标、网格和监看叠层验收。若不支持写入，可单独开发明确标注的 App 预览放大。 |
| 低速连拍速度 `0xd068` | Z8 [d1](https://onlinemanual.nikonimglib.com/z8/en/csmd_continuous_shooting_speed_231.html)支持低速连拍帧率。[NX Tether](https://nikonimglib.com/nx_tether/onlinehelp/en/03_shooting_settings_pane_14.html#release_mode)文档列出释放模式和每次释放张数，未确认可远设 d1 帧率。 | **验证后开发**。在 CL 下采集档位和权限，用两种帧率核对机身读数与实际连拍，确认每次释放张数的设置独立。 |
| 高速连拍速度 `0xd186` | Z8 [d1](https://onlinemanual.nikonimglib.com/z8/en/csmd_continuous_shooting_speed_231.html)支持高速连拍帧率。[CamRanger Z8](https://camranger.com/knowledge-base/nikon-z8/)列出各释放模式下拍摄，未确认能改 d1 帧率。 | **验证后开发**。分别核对 CH 和高速画面捕捉模式的属性，验证 CH 调节，避免将 C30 等释放模式映射成 CH 档位。 |
| 主插槽 `0xd156` | Z8 [主插槽选择](https://onlinemanual.nikonimglib.com/z8/en/psm_primary_slot_selection_117.html)在机身可用。公开软件资料未确认可远设主卡槽。 | **验证后开发**。用两张测试卡验证 CFexpress/XQD 和 SD 的原始编号、写入回读与文件去向，再测单卡状态。 |
| 副插槽功能 `0xd148` | Z8 [副插槽功能](https://onlinemanual.nikonimglib.com/z8/en/psm_secondary_slot_function_118.html)在双卡状态可用。公开软件资料未确认可远设副卡策略。 | **验证后开发**。逐一核对溢出、备份和分卡策略对应的代码与文件去向，验证单卡、卡不可用、画质变化时的行为。 |
| 闪光同步速度 `0xd074` | Z8 [e1](https://onlinemanual.nikonimglib.com/z8/en/csme_flash_sync_speed_252.html)设定同步速度和 Auto FP。NX Tether 的[拍摄设置](https://nikonimglib.com/nx_tether/onlinehelp/en/03_shooting_settings_pane_14.html#settinglist_still)列出的闪光补偿是另一项功能。 | **验证后开发**。分别验证常规同步与 Auto FP 的编码，用兼容闪光灯对照机身读数和实际拍摄。 |

## 4 项状态读数

| 项目 | 处理 |
|---|---|
| 电池电量 `0x5001` | 只读。NX Tether [取景窗口](https://nikonimglib.com/nx_tether/onlinehelp/en/03_liveview_window_15.html)也显示电量。验收时比对机身与 App 显示。 |
| 镜头焦距 `0x5008` | 只读，验证定焦和变焦镜头的读数及单位。电动变焦属于独立的镜头控制功能。 |
| 剩余可拍张数 `0xd1f1` | 只读，验证画质、写入卡槽或已拍张数变化后的估算值。 |
| 当前存储卡 `0xd1f2` | 只读，验证单卡、双卡和切换主卡槽后的状态。改变记录策略对应上表的主插槽和副插槽功能。 |

## 会随会话灰显的已有功能

52 项已有条件式写入路径，清单见[逐项目录](../CAMERA_CONTROLS.md#逐项目录)。灰显时先检查连接是否声明属性、描述符是否可解析、相机是否授予写权限、类型和档位是否已适配，以及当前是否有可用选项。P/A/S/M、照片/视频模式、镜头、卡槽和相机忙碌状态会改变结果。普通 USB MTP 用于文件传输。遥控适配测试采用 Wi-Fi PTP/IP 和实验性 USB PTP，分别记录结果。

下一轮先在 Z8 上采集「能力 → 复制完整报告」，记录固件、连接、拍摄模式和相机菜单值。能力报告提供发现信息，开发时还要单独采集已知属性的描述符和回读值。新写入入口须完成机身改值、App 读值、App 写入、机身确认、回读和恢复原值的闭环。当前会话未声明、值未知或回读不一致时，界面应给出实际状态与提示。
