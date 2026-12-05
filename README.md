# USB显示器

用 HDMI 转 USB 视频采集卡，把电脑画面显示在 Android 手机或平板上。电脑可以把采集卡用作复制屏或扩展屏，手机负责预览采集卡送来的视频。

## 接上画面

1. 准备一台支持 USB Host（OTG）的 Android 7.0 或更新设备，以及一张支持 UVC 的 HDMI 转 USB 采集卡。按接口选用支持数据传输的 USB 线或 OTG 转接头。
2. 将电脑的 **HDMI 输出**接到采集卡的 **HDMI IN**，再把采集卡的 USB 端接到手机或平板。
3. 打开「USB显示器」，在 Android 提示时允许相机权限和对这张 USB 设备的访问。相机权限用于打开 UVC 视频设备。
4. 在电脑的显示设置中启用对应 HDMI 输出。画面出现后，轻点屏幕可看到旋转和 **HD** 按钮，以及当前分辨率和估算的预览帧率。

## 选择清晰度

**自动模式**从宽不超过 1920、高不超过 1080 的档位中选择。默认「流畅优先」优先考虑采集卡报告的 59–60 fps。长按画面可切换到「高清高帧」或「清晰度优先」。如果没有合适的自动候选，应用使用采集卡默认档。

**固定档位**在轻点画面后的 **HD** 菜单中选择。菜单列出采集卡报告的「分辨率 × 帧率」组合，只保留标称 **20 fps 及以上**的档位。例如，设备报告的 2560×1440 / 20 fps 和 3840×2160 / 30 fps 可以手动选，3840×2160 / 15 fps 会被过滤。选择会保存，切换时预览会短暂重连。换卡后若已保存的档位不可用，应用会恢复自动选择。

包装标注的「4K 输入」可能只对应 HDMI 接收能力。手机能选的清晰度取决于采集卡的 USB 输出，实际预览帧率也受 USB 带宽和手机处理能力影响。如果选档后一直没有画面，请检查 HDMI 输入并点「重新连接」，让应用尝试采集卡默认档。

## 调整显示

| 操作 | 效果 |
| --- | --- |
| 轻点画面，再点旋转按钮 | 切换横屏和竖屏 |
| 长按画面，选择「横屏按原比例」或「横屏拉伸铺满」 | 在保留比例和填满屏幕之间切换 |
| 双指捏合，放大后单指拖动 | 查看桌面局部细节 |
| 双击画面 | 恢复初始缩放和位置 |

## 从源码构建

使用 JDK 17、Android SDK Platform 35，以及支持 Android Gradle Plugin 9.0 的 Android Studio。首次同步时按提示安装所需的 SDK Build Tools。Android Studio 可直接打开仓库根目录。命令行构建时请先配置 `ANDROID_HOME` 或本机的 `local.properties`。

macOS 或 Linux 在仓库根目录运行：

```sh
sh gradlew :app:testDebugUnitTest :app:assembleDebug
```

Windows PowerShell 使用：

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

生成的安装包位于 `app/build/outputs/apk/debug/app-debug.apk`。预览和 2K/4K 档位需要连接实际采集卡验证。

在 ARM64 Linux / Proot 上，如果 Android 构建工具提供的 AAPT2 无法运行，可在上述命令中增加 `-Pandroid.aapt2FromMavenOverride=/path/to/aapt2`，指向本机与当前 Android Gradle Plugin 兼容的可执行文件。常规桌面构建使用插件选择的 AAPT2。

## 依赖与许可

USB 视频采集使用 `com.herohan:UVCAndroid:1.0.13`，其发布元数据标注 Apache License 2.0。底层原生组件（包括 libusb、libuvc、libjpeg-turbo）各有自己的许可，分发包含这些组件的 APK 时请查看对应版本的上游说明。[UVCAndroid 1.0.13](https://github.com/shiyinghan/UVCAndroid/tree/1.0.13) · [原生组件和许可证](https://github.com/shiyinghan/UVCAndroid/tree/1.0.13/libuvccamera/src/main/jni)

仓库包含 Gradle 9.1.0 Wrapper。上游许可和声明随仓库提供。[Gradle LICENSE](third_party/gradle/LICENSE) · [Gradle NOTICE](third_party/gradle/NOTICE)

应用自身的源码目前尚未指定开源许可证。
