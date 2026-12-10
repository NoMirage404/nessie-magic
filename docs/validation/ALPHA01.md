# 验证记录

日期：2026-12-08。最低支持版本已按最新要求调整为 **Android 9 / API 28**，compile/target SDK 35。本文区分源码检查、真实 HTTP 协议测试、Android 模拟器和未完成的真机验收。

## 环境与构建

Windows / PowerShell，JDK Zulu 17.0.17、Gradle 8.11.1、AGP 8.9.2、Kotlin 2.1.20、Android SDK 35 / build-tools 35.0.0。工具安装在忽略的 `.tools/`，不会随源码或 APK 分发。没有连接物理手机。

实际执行的项目本地构建命令：

```powershell
./tools/build-local.ps1 -Tasks ':core:test',':app:testDebugUnitTest',':app:lintDebug',':app:assembleDebug',':app:assemblePreview',':app:assembleDebugAndroidTest',':test-editor:assembleDebug',':test-editor:assembleDebugAndroidTest'
```

标准工具链下对应 `./gradlew` 的同名任务。包含最终 ZIP 导入边界加固的完整检查已成功：`BUILD SUCCESSFUL in 8m 42s`，260 个任务，24 个执行、236 个无需重跑。日志随本地交付保存。

单元 / 本地 Android 测试共 **49 项通过，0 失败、0 跳过**：core 36 项、Robolectric API 33 隐私和资源测试 10 项、MockWebServer 真实 HTTP 协议测试 3 项。包含写入身份/代次/版本/原文/选区门禁、组词拒绝、回填抑制、选区范围随规则长度变化、规则和工作流顺序、资源依赖/路径/执行代码拒绝和 OpenAI Compatible 请求结构。ZIP 回归测试额外覆盖目录数据载荷、目录数量绕过和 Windows 驱动器路径；读取还限制压缩数据总量，避免解压目录载荷或超量读取。HTTP 测试连接本机测试服务，没有使用真实供应商凭据。

Lint 已通过；依赖升级建议、KTX 建议、中文主界面的本地化、部分旧 Activity Result API 等警告仍待处理。通过静态检查不代表所有 Android 接口和 IME 组合已验证。

## Android 13 模拟器

官方 AOSP API 33 x86_64 镜像，WHPX，720×1280、2 核、1536 MB，官方 emulator / platform-tools。ADB 只用于开发验证，产品运行不依赖 ADB。

测试编辑器是单独安装的 `org.inputweave.fixture` APK，包含普通文本、第二输入框、密码框和明确标注的人工组词按钮；不会打进核心 APK。所有测试文本均为人工样例。

最初把 UI instrumentation 放在宿主应用内，运行器强制停止宿主，API 33 留下失效的无障碍绑定。测试已移到 fixture 的独立进程，并请求 `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES`。这不是绕过写入门禁。隔离模拟器重启后服务可正常绑定。模拟器重启时还出现一次 System UI ANR，关闭该系统对话框后继续；没有把这次受阻测试记为成功。

实际执行：

```text
adb -s emulator-5554 install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -r org.inputweave.app.test/androidx.test.runner.AndroidJUnitRunner
adb -s emulator-5554 install -r test-editor/build/outputs/apk/androidTest/debug/test-editor-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -r org.inputweave.fixture.test/androidx.test.runner.AndroidJUnitRunner
```

设备 Android Keystore AES-GCM 测试 **1 项通过**：加密读回、相同明文产生不同随机数密文、篡改密文被拒绝、删除测试条目。测试未输出密钥或真实凭据。

第一轮独立 fixture 中，真实跨进程规则回填、用户修改使预览失效、密码焦点移除工具栏三项通过。新增输入框切换测试发现点击位置被展开悬浮窗遮挡；增加实际焦点断言并改点未遮挡区域。

**minSdk 28、R8 精简且 non-debuggable 的 preview APK 在 API 33 上全部 7 项通过，耗时 91.425 秒**：普通回填、输入后预览失效、密码移除工具栏、切换编辑器使预览失效、人工 composing span 阻止手动写入、自身写回后同一规则不重复应用、显式预览撤销并恢复原文。后两项验证回填观察和内存撤销链路；人工组词测试不等于真实中文 IME 的全部兼容性。这轮 APK 的 SHA-256 是 `c2987be5052188d7c1ef5ca5c869d2a27d7bc77726faf5b3f5b24673a5751871`，发生在最终 ZIP 导入边界加固之前；随后修改只涉及资源管理器和其安全回归测试。

## Android 9 模拟器

官方 AOSP API 28 x86_64 镜像，720×1280、WHPX、2 核、1536 MB。官方新模拟器强制至少 6 GiB 的数据分区，初次启动因本机磁盘空间不足而失败；清理已完成测试的专用 API 33 镜像和 AVD 缓存后成功启动。该环境问题没有计为应用兼容失败或成功。

相同输入层和工具栏构建在 API 28 **6 项全部通过，耗时 73.244 秒**，验证手动确认降级、回填、预览失效、密码排除、输入框切换、撤销和重复规则抑制。API 33 专用的 composing-span 测试由 `@SdkSuppress` 排除，不计入 API 28 的通过数量。这不代表 Android 9 可可靠获知输入法内部组词。

命令：`adb -s emulator-5556 shell am instrument -w -r org.inputweave.fixture.test/androidx.test.runner.AndroidJUnitRunner`。最终资源安全加固后的复测结果记录在交付节。

## 真实中文输入法试验

安装开源 Trime **3.3.13 x86_64**，IME `com.osfans.trime/.ime.core.TrimeInputMethodService`，使用应用私有词库目录、朙月拼音。实际点击软键盘输入 `wanan`，候选为“晚安”；候选确认前没有修改编辑器，选择候选后文字进入编辑器。运行本地规则、查看预览、明确确认后，成功写回“晚安”及随机颜文字，未发送消息。保留了开发截图作为证据。

此配置把未确认拼音保留在 IME 内部，编辑器本身为空，不能据此证明宿主可以识别所有内部组词阶段。默认自动处理关闭；显式确认仍是必要的兼容降级。人工 composing-span 测试与真实 IME 测试分开记录。尚未验证 Trime 的全部组词模式、候选替换、长句、快速删除，以及 Gboard、三星、搜狗、百度、讯飞等组合。

## 短时测量与限制

一次 API 33 模拟器开发证书 preview 构建、离开设置及编辑器后的 `dumpsys meminfo org.inputweave.app` 样本：**TOTAL PSS 38,677 KB**。这是单次模拟器样本，不是稳态承诺，也不代表多品牌手机。该样本取自确认按钮布局修复前的 preview 构建。

`dumpsys cpuinfo` 返回的是较早的累计时间窗口，包含交互活动；不能据此宣称空闲 CPU 已达 0%。未完成稳定空闲 CPU、无主动任务时的网络抓包、规则匹配/回填延迟分位数、发热或续航测试。调试面板的耗时是一次宿主处理/发起写入耗时，不等于编辑器已确认的端到端延迟。

**未完成**：多品牌物理手机、API 34+ 敏感字段硬件验证、自绘/WebView/富文本编辑器、浮动/分离键盘、分屏与旋转、真实远程 API 的各供应商联调、8 小时对照耗电与 72 小时稳定性。不能从 JVM、Robolectric 或短时模拟器测试推导这些结果。

## 功能边界

- `ACTION_SET_TEXT` 实际替换整个字段并请求恢复光标；最小差异用于计算光标，尚未启用无原子事务保证的分离式局部选择/提交。富文本格式可能受影响。
- Android 9–12 没有 API 33 的 AccessibilityInputConnection，采用手动预览确认；并非自动处理兼容承诺。节点没有暴露的私密属性和应用自行实现的安全编辑器无法普遍识别，应排除相关应用。
- 已实现离线扩展宿主和 AIDL 协议，没有随附真实 llama.cpp / ONNX 推理扩展或模型，离线文言文 AI 翻译尚不可直接使用；失败不会自动改用在线 API。
- 简繁转换使用公开字符字典，不等于完整上下文 OpenCC 转换。社区资源支持 schema / 依赖校验，跨资源版本约束和迁移仍列路线图。
- 社区下载有 45 秒超时和大小限制；当前取消 UI 任务不会立即取消其同步 HTTP 读取，需继续完善。AI 请求的取消会取消 OkHttp Call。
- 本地扩展的协议元数据查询是同步 Binder 调用，坏扩展可能占住查询线程；暂不把任意第三方 APK 视为可信。
- 没有创建远程 GitHub 仓库或发布 Release。分发签名必须由维护者保护；本地 preview 使用开发证书，仅供评估。

## 最终交付记录

- `dist/InputWeave-0.1.0-alpha01-preview.apk`：**3,029,163 bytes**，开发证书签名，non-debuggable。API 33 的 7 项测试所用前一版 APK 与最终包仅有 ZIP 导入安全加固差异；输入层、工具栏及工作流代码相同。
- `aapt2 dump badging` 复核 `minSdkVersion: 28`、`targetSdkVersion: 35`、版本 `0.1.0-alpha01-preview`。
- `apksigner verify --verbose --print-certs`：`Verifies`，APK Signature Scheme v2 成功；证书 `CN=Android Debug`，不是正式分发签名。
- 最终 APK SHA-256：`804bd9850301870a8a6c9e8559a9115cfaa580b363bb032d3b42c0901d43a21e`。
- 源码 ZIP、测试 fixture APK、构建/测试日志和校验和位于 `dist/`；源码包排除 `.tools/`、构建缓存、密钥、模型、无关原有文件及 APK。
- 最终 APK 在 Android 9 上复测 **6 项全部通过，63.501 秒**；命令和 fixture 不变，记录为 `dist/validation/android9-delivery-instrumentation.txt`。API 33 的同一输入实现 7 项测试通过，但 ZIP 加固后没有重新运行 API 33，未将其冒充为最终 APK 的设备复测。
- 手动触发的 GitHub Actions 已配置 API 28 / 33 / 35 测试矩阵，本次未在远程 GitHub 执行。
