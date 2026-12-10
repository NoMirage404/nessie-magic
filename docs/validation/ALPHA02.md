# 验证记录 · 0.1.0-alpha02

日期：2026-12-08。最低 Android 9 / API 28，compile/target SDK 35。当前版本重点修订悬浮栏与自定义交互，未宣称全部产品需求已完成。

## 构建与单元测试

JDK 17.0.17、Gradle 8.11.1、AGP 8.9.2、Kotlin 2.1.20、SDK 35 / build-tools 35.0.0。

实际命令：

```powershell
./tools/build-local.ps1 -Tasks ':test-editor:assembleDebugAndroidTest',':core:test',':app:testDebugUnitTest',':app:lintDebug',':app:assembleDebug',':app:assembleDebugAndroidTest',':test-editor:assembleDebug',':app:assemblePreview'
```

最终结果：`BUILD SUCCESSFUL in 5m 9s`，260 个任务，25 个执行、235 个无需重跑。**58 项全部通过**：core 43 项、Robolectric 12 项、MockWebServer HTTP 3 项。Lint 0 错误，仍有本地化、API 弃用及依赖升级等警告。

新增验证包括：句尾句号处理与保留问号/感叹号、未知组词和未知连接不能一键写入、选区越界及 emoji 代理对边界拒绝、悬浮主条和展开面板独立定位、横屏侧方展开、拖动位置持久化、旧模型配置迁移。HTTP 测试是本地协议测试，没有使用真实供应商凭据。

## 实际 Android 设备测试

官方 AOSP API 33 x86_64 模拟器，WHPX，720×1280、2 核、1536 MB。没有连接用户物理手机。测试 target 是独立 fixture，UiAutomation 使用 `FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES`，宿主使用最终 non-debuggable、R8 精简的 preview APK。

```text
adb -s emulator-5554 install -r app/build/outputs/apk/preview/app-preview.apk
adb -s emulator-5554 install -r test-editor/build/outputs/apk/debug/test-editor-debug.apk
adb -s emulator-5554 install -r test-editor/build/outputs/apk/androidTest/debug/test-editor-debug-androidTest.apk
adb -s emulator-5554 shell am instrument -w -r org.inputweave.fixture.test/androidx.test.runner.AndroidJUnitRunner
```

最终 **12 项全部通过，102.125 秒**：

- 普通跨进程回填、用户编辑或切换输入框使预览失效。
- 密码焦点移除工具栏、人工 composing span 阻止写入。
- 已确认组词且连接验证一致时，点击一次本地处理即可回填。
- 展开菜单或插入面板时主条坐标不变。
- 拖动位置跨输入会话保留。
- 缺少 `findFocus`、周边文字 `offset=-1` 的自定义虚拟输入框可手动预览并安全回填。
- 自身写回不重复应用规则，撤销保留预览并恢复原文。
- 常用模型/风格表单默认隐藏高级字段。

自定义虚拟输入框是明确标注的独立测试 fixture，**不能将它当成微信实测**。模拟器初轮有 3 项未等待新窗口完成显示而失败，补充显式等待；交替安装 debug/preview 后还出现失效/重复无障碍绑定与 2 项工具栏缺失失败，隔离模拟器重启后使用最终 APK 完整重跑，通过数量仅取最终结果。开发时曾因工具下载副本占满磁盘而构建失败，清理已验证的重复缓存后完成全部检查；这些失败没有伪装为成功。

## 微信与组词兼容边界

已检查用户提供的录屏及问题图片；原始文件没有修改、上传、加入源码或分发包。录屏中显示的是“组词状态或焦点不明确”，无法单凭视频确定具体接口返回值。

官方 [SurroundingText](https://developer.android.com/reference/android/view/inputmethod/SurroundingText#getOffset()) 明确允许 `offset=-1` 表示偏移未知。旧版将其当成失败；本版改为手动预览降级。节点来自当前焦点应用窗口的焦点事件，或该窗口内仍聚焦的原节点重新刷新，仍先检查密码/敏感/私密/应用范围，再读取文字；不扫描控件树、不强制聚焦、不使用剪贴板。

有矛盾的文本、选区或应用信息仍拒绝回填。只有当前组词明确结束、周边文字与选区一致且写前再次验证通过，才允许省略预览；未知状态始终需要明确确认。结果没有写入时，提示会说明当前连接不一致或尚在组词。

**尚需用户手机上的微信复测**，包括其 Android/IME/微信版本组合；不宣称已解决全部微信编辑器或 Android 17 的兼容问题。本版没有重新运行 API 28 或其他品牌真机，API 28 的旧版 6 项测试只保留在历史记录，不冒充新版结果。

## APK 与性能

- `InputWeave-0.1.0-alpha02-preview.apk`：**3,071,251 bytes**，版本号 2，min SDK 28、target SDK 35。
- `apksigner verify --verbose --print-certs` 通过，v2 签名；开发证书 SHA-256 `1150d38c0f0c1fae81113dd236b477fcfe8c585fdcebc506b4783bd7bff1436a`，与 Alpha01 相同，可覆盖安装；正式分发需维护者签名。
- APK SHA-256：`f559e855c22d74ffccc15a6678bfa02448f4fb6706875810ea6562e20a9a7616`。
- 未重新测量后台 PSS、CPU、网络或耗电；不沿用旧版本的单次内存样本冒充本版性能。8 小时对照耗电、72 小时稳定性、多品牌/多 IME、浮动键盘、分屏及长文本适配仍待验证。
- 真实远程 API 的各供应商联调与独立离线推理引擎仍未完成。

[Alpha01 历史验证记录](ALPHA01.md)。本次未创建 GitHub 仓库或发布 Release。
