# Nessie Magic

轻量、跨输入法的 Android 文本增强工具。
这是一个娱乐向工具，
这是一个娱乐向工具，
这是一个娱乐向工具，
这是一个娱乐向工具，
这是一个娱乐向工具，
这是一个娱乐向工具，
这是一个娱乐向工具，
这是一个娱乐向工具，
这是一个娱乐向工具，
请不要较真
bug可能很多。
和朋友聊天，突然冒出这么个想法。
于是抽时间压力codex做了个。
使用用户现有的输入法，不需要 Root、Shizuku、ADB 或厂商私有接口。GPL-3.0-only，通过 GitHub Releases 分发；无账号、广告、遥测或官方中转服务器。

压力Codex制作。当前版本为 **V1.2**。最低支持 Android 9（API 28），Android 13+ 可使用无障碍输入法接口核对组词和选区。设备验证及限制见 [验证记录](docs/VALIDATION.md) 和 [兼容性](docs/COMPATIBILITY.md)。

## 当前实现

- 当前普通输入框的事件驱动监听；焦点、密码、敏感类型、私密编辑器标记、锁屏和应用范围检查。
- Android 13+ `AccessibilityInputConnection` 读取校验与组词回调；`ACTION_SET_TEXT` 指向具体节点回填、光标恢复、回填确认和自身事件抑制。
- 原生 View 悬浮工具栏使用小水怪打开菜单，展开后逐级返回，右侧 × 隐藏整栏。拖动整个悬浮栏可移动并保存位置。支持快捷短语、日期时间、长按 AI 切换风格、撤销和恢复原文。
- 默认主题色取自小水怪的浅绿（`#74B474`）。在「更多 → 主题取色盘」可用轮盘和亮度、RGB 或 HEX 选择颜色，点击「应用」后同步到设置页与悬浮窗。回填按钮固定在预览文字的滚动区域外，随面板方向靠近主悬浮栏。
- 完全离线的关键词、RE2 正则、词边界、句首句尾、前后/双侧插入、替换、删除、随机短语/颜文字、指令展开、大小写、全半角、日期时间及最长匹配字典转换。默认规则包括“晚安”颜文字、`/gg` 和 `/date`。
- OpenCC 公开字符字典提供简繁**字符**转换；多义字、语境和地区短语并非完整 OpenCC 转换算法，可通过用户短语字典补充。转换规则包默认不加入全局规则。
- 多模型 BYOK 配置、可编辑 Base URL / Model ID / 生成参数 / 超时、Keystore 加密密钥、模型列表和真实连接测试。独立 OpenAI Chat Compatible、Gemini、Anthropic 适配器；兼容协议服务使用自定义地址，无供应商固定端点。
- 在「AI → 风格」直接导入、新建和管理风格卡，预览里可查看和切换风格。内置中文转文言文、诗词、全部都是喵和中文转英语，署名 Mirage404。AI 输出的句尾标点偏好也在此页。
- 在「本地 → 本地规则」从模板创建规则或导入规则包。「快捷短语」管理悬浮栏「插入」中的内容。
- 工作流可就地新建、选择和编辑触发条件，在同页设置应用范围、停顿时间和默认关闭的自动预览。流程支持 1–12 步、拖动或按钮排序、本地与 AI 模块组合。
- 严格 JSON 资源与 ZIP 资源包、依赖/循环校验、导入预览、原子保存、HTTPS 自定义仓库索引和 SHA-256 校验。
- 为未来离线 AI 保留独立扩展协议和宿主(大概率会鸽掉)，用户自行获取兼容模型，从设备导入。离线失败后由用户决定是否改用在线连接。GitHub 用于分发软件和源码。

## 安装与使用

1. 安装 `Nessie-Magic-1.2-release.apk`。已安装 V1.0 或 V1.1 正式版的用户可以直接覆盖升级。若旧流程引用已移除的内置风格，可在「流程」里为该步骤选择替代资源。
2. 在系统无障碍设置中启用 Nessie Magic。Android 13+ 对旁加载应用可能要求在应用详情菜单中手动“允许受限设置”。
3. 保留原输入法，在其他应用的普通输入框输入“晚安”或 `/gg`，点击悬浮栏“本地”，核对预览后回填。
4. 在线 AI 需先自行配置协议、服务地址、密钥和模型。选好风格后点击悬浮栏“AI”，在预览面板查看请求状态和结果，再确认回填。
5. 自动处理默认关闭（仅在Android17 Chrome浏览器搜索栏测试过）开启后仅在组词与输入连接可核对时自动生成预览，写入仍须确认。Android 9–12 使用手动预览。工具不会点击发送。自绘、受保护、WebView 或未正确实现无障碍编辑能力的输入框可能拒绝操作。
## 开发

```sh
# JDK 17 + Android SDK platform 35 / build-tools 35.0.0
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
./gradlew :test-editor:assembleDebug :app:assembleDebugAndroidTest
```

Windows 使用 `gradlew.bat`；当前工作区提供 `tools/build-local.ps1` 自动使用 `.tools` 内的开发工具。构建详情和签名见 [BUILDING](docs/BUILDING.md)。

| 模块 | 职责 |
| --- | --- |
| `core` | 文本模型、写入门禁、规则、触发、工作流、严格资源编解码 |
| `app/input` | 无障碍会话、组词状态、请求生命周期与回填 |
| `app/ui` | Material 3 设置及独立的原生悬浮工具栏 |
| `app/ai` | 可扩展 HTTP Provider Adapter |
| `app/data` | 密钥、模型配置、资源、仓库和模型文件引用 |
| `app/extension` + `extension-api` | 可选 Local Provider IPC 和签名信任 |
| `test-editor` | 独立应用的跨进程测试编辑器 |

[模块接口](docs/ARCHITECTURE.md) · [资源格式](docs/RESOURCE_FORMAT.md) · [隐私](PRIVACY.md) · [路线图](docs/ROADMAP.md) · [贡献](CONTRIBUTING.md) · [更新记录](CHANGELOG.md) · [第三方许可](THIRD_PARTY_NOTICES.md)。
