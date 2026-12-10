# Nessie Magic V1.2 验证记录

2026-12-10。应用 ID 为 `org.inputweave.app`，版本名为 `1.2`，版本号为 6。最低支持 Android 9（API 28），目标 API 为 35。

## 构建与回归

使用 JDK 17、Gradle 8.11.1、Android SDK 35 和 Build Tools 35.0.0。

```powershell
./tools/build-local.ps1 -Tasks ':app:packageDebugUnitTestForUnitTest','--rerun',':core:test',':app:testDebugUnitTest',':app:lintDebug',':app:assembleDebug',':app:assembleRelease',':app:assembleDebugAndroidTest',':test-editor:assembleDebug',':test-editor:assembleDebugAndroidTest','--continue','--offline'
```

正式及调试构建、设备测试编译均通过。自动化测试共 63 项通过，其中 43 项核心测试，20 项应用测试。Lint 为 0 个错误、46 条警告。

新增回归覆盖 AI 页导入入口、句尾标点说明及开关保存、导出文件名，以及升级后引用已移除内置卡的流程。引用缺失卡片的旧流程执行前校验并提示，在步骤列表可选择替代资源，其他资源仍可正常导入。

## 安装包

```powershell
apksigner verify --verbose --print-certs --min-sdk-version 24 dist/Nessie-Magic-1.2-release.apk
aapt2 dump badging dist/Nessie-Magic-1.2-release.apk
zipalign -c 4 dist/Nessie-Magic-1.2-release.apk
```

v2 和 v3 验证均通过，发行证书 SHA-256 为 `109f6cd1e99824cb0208e8fb70005626f9ce4daae17609d541be8c1754a9a2c5`，与 V1.1 一致。初始 V1.2 构建核对了当时五张内置卡的显示名称和作者，并核对单独分享的中文命名文件与 APK 内文件的字节一致。Windows 上的 Robolectric 无法打开中文命名的 APK 资源，因此内部资源文件使用 ASCII 名称，并重新生成测试资源包。分发文件校验和见 `dist/SHA256SUMS.txt`。

## 验证范围

本轮没有运行设备测试。真机覆盖升级、系统文件选择器体验、联网模型输出和跨应用回填未进行新一轮实测。以前版本的记录见 [V1.1 验证记录](validation/V1.1.md)。

## V1.2 界面修订

AI 风格页直接显示句尾标点开关和说明，移除了折叠标题。本次继续使用版本名 `1.2` 和版本号 6。

```powershell
./tools/build-local.ps1 -Tasks ':core:test',':app:testDebugUnitTest',':app:lintDebug',':app:assembleDebug',':app:assembleRelease','--continue','--offline'
```

本次构建通过，63 项自动化测试通过，Lint 为 0 个错误、46 条警告。核对正式 APK 中已移除折叠标题，保留原发行证书，v2、v3 签名和对齐检查均通过。

## V1.2 卡片按钮对齐修订

本地规则、AI 风格和流程的横排按钮平分可用宽度并留出间距，整排左右边缘与卡片内的长按钮对齐。根据可用宽度和按钮文字宽度判断是否纵向排列。版本名为 `1.2`，版本号为 6。

```powershell
./tools/build-local.ps1 -Tasks ':core:test',':app:testDebugUnitTest',':app:lintDebug',':app:assembleDebug',':app:assembleRelease','--offline'
```

本次构建通过，64 项自动化测试通过，Lint 为 0 个错误、46 条警告。布局测试在 API 33 的 Robolectric 环境中以 330 dp 卡片宽度核对按钮宽度、高度、间距、文字行数和对齐，以 176 dp 卡片宽度与放大字体核对纵向排列。使用同一发行证书完成 v2、v3 签名及 APK 对齐检查。未执行真机布局测试。

## V1.2 默认风格卡修订

从 APK、源码和内置风格卡分享文件中移除猫娘。剩余四张默认卡的简介已与提示词逐一核对。用户导入的猫娘保留，已知旧猫娘卡的商务简介和标签在升级或导入时会得到更正。已有流程如果仍引用被移除的内置预设，可选择替代资源。

```powershell
./tools/build-local.ps1 -Tasks ':app:packageDebugUnitTestForUnitTest','--rerun',':core:test',':app:testDebugUnitTest',':app:lintDebug',':app:assembleDebug',':app:assembleRelease','--offline'
```

本次构建通过，66 项自动化测试通过，Lint 为 0 个错误、46 条警告。新增用例核对四张默认卡的名单与简介、用户猫娘卡的简介修正与绑定保留，以及引用旧预设的流程修复。正式签名和 APK 对齐均已核验。未进行真机升级测试。
