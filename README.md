<div align="center">

# TTS

把 Android 本地 / 第三方 TTS 引擎转为标准 HTTP 接口，供阅读类应用本地朗读。

[![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Ktor](https://img.shields.io/badge/Server-Ktor%20CIO-087CFA?logo=ktor&logoColor=white)](https://ktor.io)
[![Compose](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![CI](https://github.com/OpenSourceVision/TTS/actions/workflows/build-release.yml/badge.svg)](https://github.com/OpenSourceVision/TTS/actions/workflows/build-release.yml)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

</div>

---

## 界面预览

| 控制台 | 实时日志 | 发音规则 | 系统设置 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/dashboard.png" width="200" alt="控制台"/> | <img src="docs/screenshots/logs.png" width="200" alt="实时日志"/> | <img src="docs/screenshots/rules.png" width="200" alt="发音规则"/> | <img src="docs/screenshots/settings.png" width="200" alt="系统设置"/> |

---

## 特性

| 特性 | 说明 |
|---|---|
| 单通道串行合成 | 单句 10 秒超时打断、连续 3 次失败自动重建引擎、客户端断连即释放 |
| 防跳段 | 清洗不可见字符，纯标点 / 空白段落返回静音 WAV |
| 发音规则 | 字面量 + 正则替换（长词优先）、捕获组引用、快照 + LRU 缓存 |
| 高性能与保活 | Ktor CIO + Room Flow 内存快照，前台服务 + 电池优化白名单 |
| 长文本友好 | 超时预算按分段数自动放大（上限 3 分钟），WAV 无缝拼接 |

---

## Legado 配置

> [!NOTE]
> 本项目针对 [LegadoTeam/legado](https://github.com/LegadoTeam/legado)（Legado 3.0）优化与测试。
> 阅读生态中还存在大量其他开发者维护的衍生分支，其参数语义与并发行为可能不同，不保证兼容。

服务监听 `http://127.0.0.1:8080`，路径 `/`、`/tts`、`/api/tts`，GET / POST 均可。

**GET（推荐）**：

```json
{
  "name": "本地TTS转发 (GET)",
  "url": "http://127.0.0.1:8080/tts?text={{java.encodeURI(speakText)}}&speed={{speakSpeed}}",
  "contentType": "audio/wav",
  "concurrentRate": "1/1000"
}
```

**POST**：

```json
{
  "name": "本地TTS转发 (POST)",
  "url": "http://127.0.0.1:8080/tts,{\"method\":\"POST\",\"headers\":{\"Content-Type\":\"application/x-www-form-urlencoded; charset=utf-8\"},\"body\":\"text={{java.encodeURI(speakText)}}&speed={{speakSpeed}}\"}",
  "contentType": "audio/wav",
  "concurrentRate": "1/1000"
}
```

> [!IMPORTANT]
> `contentType` 必须为 **audio/wav**；`concurrentRate: "1/1000"` 限制串行请求，防止并发跳段。

---

## API

| 参数 | 别名 | 说明 |
|---|---|---|
| `text` | `key` `t` `txt` `speakText` | 待合成文本，必填；POST 纯文本即 Body，上限 64KB |
| `rate` | `speed` `speakSpeed` `r` `s` | 语速倍率 0.1–5.0，自动兼容百分比与 Legado `倍率×10` |
| `pitch` | `speakPitch` `p` | 语调倍率 0.1–2.5 |
| `engine` | `e` | TTS 引擎包名，留空用应用内默认 |

---

## 推荐搭配

| 类型 | 应用 | 特点 |
|---|---|---|
| 阅读应用 | **[Legado 阅读](https://github.com/LegadoTeam/legado)** | 开源，支持 TTS 网络导入、多源书城与朗读 |
| TTS 引擎 | MultiTTS | 离线多音源（闭源，经作者分发渠道获取） |
| TTS 引擎 | [CloneTTS](https://github.com/sipeter/CloneTTS) | 离线音色克隆 |
| TTS 引擎 | [TalkifyTTS](https://github.com/LonePheasantWarrior/TalkifyTTS) | 云端大模型 TTS，支持 ChatGPT / Gemini / 豆包 / 微软等 |

---

## 快速开始

环境：Android Studio（最新稳定版）、JDK 25（Gradle Daemon 工具链）、Gradle 9.6.0、AGP 9.5.3、Android SDK 36.1

```bash
git clone https://github.com/OpenSourceVision/TTS.git
cd TTS
./gradlew :app:assembleDebug      # Windows 使用 gradlew.bat
```

也可在 GitHub Actions（`Android CI & Release` 工作流）手动触发，自动构建签名 Release。

---

## 技术栈

Kotlin · Coroutines Flow · Jetpack Compose + COUI · Ktor Server CIO · Room + KSP · OkHttp · CrashHandler

---

## 致谢

- [COUI](https://costben.github.io/coui17/zh_CN/)（[Costben/coui17](https://github.com/Costben/coui17) · 上游 [suqi8/coui](https://github.com/suqi8/coui)，基于 [Miuix](https://github.com/compose-miuix-ui/miuix)）— UI 采用其 ColorOS 设计语言
- [Legado 阅读](https://github.com/LegadoTeam/legado) — 接口为其 HTTP TTS 扩展而设计
- [Ktor](https://ktor.io) · [Compose](https://developer.android.com/jetpack/compose) · [Room](https://developer.android.com/training/data-storage/room) · [OkHttp](https://square.github.io/okhttp/) · [Robolectric](https://robolectric.org) · [Roborazzi](https://github.com/takahirom/roborazzi)

---

## 许可

[MIT](LICENSE)

---

<div align="center">

如果这个项目对你有帮助，欢迎 ⭐ Star 支持

</div>
