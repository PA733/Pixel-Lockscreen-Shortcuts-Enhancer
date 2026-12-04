# 锁屏快捷键

`com.ypemc.keyguardshortcuts` 是适配 Pixel SystemUI 的 LSPosed API 102 模块。在模块应用中管理快捷键，再到「壁纸和样式 → 锁屏 → 快捷键」选择左侧或右侧。长按手势、触感反馈和解锁提示沿用系统快捷键。

## 使用

- **自定义快捷键**可设置标题、图标、是否需要先解锁，以及要打开的 Activity。点「图标」可浏览当前 Pixel SystemUI 的 drawable 网格，按资源名或关键词搜索，点选后保存。可以搜索应用和 Activity，也可以输入 `包名/.Activity`。目标须允许模块应用启动。
- **开关**可分别指定开启和关闭时打开的 Activity。成功发起启动后切换状态，状态按 Android 用户保存。目标应用自身的操作不会自动同步到这种通用开关。
- **录音**读取 Google 录音机前台录音服务的状态。从 App 开始的录音也可以在锁屏上停止并保存。
- **微信**提供我的二维码、扫一扫和付款码。**支付宝**提供扫一扫、收付款和乘车码。这些入口默认先解锁。点击模块中的内建项目可查看操作与状态说明。
- 对于允许锁屏触发的自定义快捷键，目标 Activity 能否直接显示，由目标应用和系统锁屏策略决定。

## 构建与安装

使用 Android SDK 37 和 JDK 17 或更高版本。运行 `./gradlew :app:assembleDebug`，APK 位于 `app/build/outputs/apk/debug/app-debug.apk`。在 LSPosed 中启用模块并勾选 System UI，然后重启 SystemUI 或手机。之后增删和编辑快捷键可即时生效。

已适配 Pixel 11 Pro XL 的 Android 17 构建 `CP4A.261105.040.D1`。SystemUI 私有模型和应用快捷入口可能随系统或应用更新而变化。旧录音模块的源码和 APK 在 [archive](archive/)。

