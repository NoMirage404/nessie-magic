# 验证记录 · Nessie Magic 0.1.0-alpha03

日期为 2026-12-09。最低支持 Android 9 / API 28，compile 和 target SDK 均为 35。

## 构建与测试

Windows 工作区使用 JDK 17、Gradle 8.11.1、Kotlin 2.1.20、Android SDK 35 和 build-tools 35.0.0。

```powershell
./tools/build-local.ps1 -Tasks ':core:test',':app:testDebugUnitTest',':app:lintDebug',':app:assembleDebug',':app:assembleDebugAndroidTest',':test-editor:assembleDebug',':test-editor:assembleDebugAndroidTest',':app:assemblePreview'
```

最终构建通过，耗时 4 分 8 秒。58 项测试全部通过，包括 43 项核心测试、12 项 Robolectric 测试和 3 项本地 HTTP 协议测试。Lint 为 0 错误、37 条警告。旧的“预览开关”设定通过迁移测试覆盖。设备测试源已更新，覆盖已确认组词仍需预览、子菜单逐级返回和非菜单按钮起始拖动。

## 预览 APK

- `Nessie-Magic-0.1.0-alpha03-preview.apk` 共 3,135,347 字节，包名 `org.inputweave.app`，版本号 3。
- `aapt2 dump badging` 确认应用标签为 Nessie Magic 并声明新版图标。`apksigner verify --verbose --print-certs` 通过 APK v2 签名验证，与 Alpha02 的开发证书相同。
- APK SHA-256 为 `ad2e57bf59a66bd5927ae7fd87e7df9d0918826fe653141582141256f0b86d27`。

## 素材

应用图标和悬浮入口使用同一张带透明背景的小水怪。采用内置 ImageGen 对用户提供的图片提取主体，应用尺寸资产为 `app/src/main/res/drawable-xxxhdpi/ic_nessie.png`。

> Edit the user's sole attached image, the green Nessie mascot with long neck, dark green charcoal outline, off-white belly, glossy black eye with two white highlights, and tail to the right. The attachment is the source being edited. Extract that exact complete original mascot as a transparent-background cutout for the Nessie Magic app icon and a tiny in-app toolbar button. Remove only the exterior pale textured background all the way up to its silhouette. Preserve silhouette, body proportions, pose, eye highlights, inside cream areas, outline, and green and cream palette as exactly as possible. Include the entire outline (head and tail and bottom flipper), keep the view centered, use minimal clear padding, and leave clean antialiased edges without a white halo. True transparent alpha outside the mascot, including in the concave gap around the neck. No new drawing, no frame, no shadow outside the shape, no text.

## 本版未重跑的检查

- Android instrumentation 仅编译。未执行模拟器或真机测试，包括微信、QQ、Chrome 和中文输入法的跨应用回填。
- 未重新测量后台 PSS、CPU、网络、耗电或 72 小时稳定性。实际离线推理扩展延期，未测离线模型的速度、内存和功耗。
- HTTP 协议测试使用本地测试端点。真实供应商联调与 GitHub 发布均未执行。

历史记录见 [Alpha02](ALPHA02.md) 和 [Alpha01](ALPHA01.md)。
