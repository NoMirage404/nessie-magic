# Third-party notices

Project code is GPL-3.0-only; dependency licenses remain with their authors. No inference engines or model weights are bundled.

| Component | License | Source |
| --- | --- | --- |
| Kotlin / kotlinx.coroutines / kotlinx.serialization | Apache-2.0 | https://github.com/JetBrains/kotlin, https://github.com/Kotlin |
| AndroidX / AppCompat | Apache-2.0 | https://android.googlesource.com/platform/frameworks/support |
| Material Components Android | Apache-2.0 | https://github.com/material-components/material-components-android |
| OkHttp / Okio | Apache-2.0 | https://github.com/square/okhttp, https://github.com/square/okio |
| RE2/J | BSD-3-Clause | https://github.com/google/re2j |
| OpenCC STCharacters.txt / TSCharacters.txt v1.1.9 | Apache-2.0 | https://github.com/BYVoid/OpenCC/tree/ver.1.1.9/data/dictionary |

`app/src/main/assets/resources/{simplified,traditional}.rule.json` converts the OpenCC v1.1.9 character dictionary to declarative JSON, selecting the first listed conversion where alternatives exist. No OpenCC inference or segmentation runtime is used. Dictionary data: Copyright OpenCC contributors. Apache license text is included in `licenses/Apache-2.0.txt`; RE2/J notice is included in `licenses/RE2J-LICENSE.txt`.

JUnit, Robolectric, MockWebServer and AndroidX Test are test-only dependencies and are not packaged in the core APK. Android SDK/JDK/Gradle in `.tools` are local development tools, not release contents.
