# Z8Transfer v0.28.0 · 单卡浏览与离线像素偏移
## 使用
1. 在相机「像素偏移拍摄」使用 FX 大尺寸、无损压缩原始 NEF，固定机身，拍下完整的一组。可选 4、8、16、32 张。非像素偏移连拍、JPEG、HE/HE★ 或缺帧不能代替。
2. 若素材仍在相机里，在「照片」先将整组**原始 NEF**下载到手机。在「照片 → 本地照片 → 像素偏移合成 → 选择原始 NEF」里长按多选同组全部文件；不必按文件名或拍摄顺序选。合成不联网、不写入相机卡、不覆盖原片。
3. 4、8 张输出 **8256×5504**；16、32 张输出 **16512×11008**。相同分辨率的较长序列可利用重复实测样本降噪。输出在 Pictures/Z8Transfer/PixelShift，有 16 位、三通道线性 DNG 及相机 D65 矩阵、白平衡和方向。不是 NEFX、不是显示用 JPEG，不会自动套用尼康 Picture Control。
4. 地面日光、静止细纹物体和三脚架最适合验收。请给手机留约 1 GB（4 张）／4.3 GB（32 张）以上，保持应用在前台。操作系统或相册解码器可能不显示 DNG 缩略图，建议使用支持线性 DNG 的桌面 RAW 软件打开。移动、人群、海浪、枝叶会重影；没有自动运动修复，不承诺与 NX Studio 逐像素一致。建议另保留全部 NEF。
5. 单卡：卡槽界面选择「全部」，空槽返回 StoreNotAvailable 或 InvalidStorageID 不会中断另一槽浏览；手动锁定已拔出的卡时会提示而非伪装成空目录；真正的传输中断、正在访问子目录时拔卡、下载/删除错误不被忽略。

## 工程
- Kotlin 读取 Nikon 相机型号、组号、帧序、快门基准、曝光参数、白平衡、黑电平、有效裁切和每帧感光器实测位移；拒绝缺帧、混组、相位覆盖不足或位移离标过大。LibRaw 解包原始 Bayer，不使用内嵌预览。
- 将实测位移映射到整数或半像素网格，为每个目标位置检查 R/G/B 的独立样本数，对重复观察按通道归一化后合并。以磁盘暂存每帧 Bayer，逐行合成，内存不随输出总像素线性增长。余量检查、显式取消及失败清理；写入成功及长度核验后发布结果。
- `third_party/libraw/LibRaw-0.22.3.tar.gz` 为未修改源码，上游双许可中选用 CDDL，许可证及权利声明随源码和应用分发。原始归档 SHA-256：789f3c33466210a1a0907f747a97c715d21bbf4af712f257fcbbd90111b227e4。使用 Linux x86_64、Android NDK r27c 和 `ANDROID_NDK_HOME=... bash scripts/build_pixelshift_libraw.sh` 重新生成 ARM64 JNI 库。APK 已内置该库。
- 使用 JDK 17 或 21、Android SDK Platform 36、Gradle 8.13，运行 `gradle :app:testDebugUnitTest :app:lintBeta :app:assembleBeta`。Compose 测试的宿主 Activity 仅在 debug 测试变体提供，不能用 beta 变体的 Compose 测试代替。源码压缩包不含任何 keystore；要复现公开 .wifi 兼容签名可从原仓库相同提交恢复 public fixture signing/wifi-test.keystore，**正式商店签名必须另用私钥**。
- Native 逐像素夹具：`scripts/pixelshift_raster_test.cpp`，其 Linux 编译和其他验证可参考同包的 `scripts/pixelshift_roundtrip/`。不含用户照片。端到端发布前建议以同组真实 NEF 和 NX Studio 做参考对照，并用 Z8 与手机实测单双卡、合成完整性及温度/内存。
- 官方像素偏移拍摄与软件合成说明：https://onlinemanual.nikonimglib.com/z8/en/psm_pixel_shift_shooting_156.html · https://onlinemanual.nikonimglib.com/technicalguide/z8/pixelshift/en/composite_pixelshift_images_using_nx_studio_10.html 。LibRaw：https://www.libraw.org/ 。
