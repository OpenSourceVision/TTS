<div align="center">

# TTS

把 Android 本地 / 第三方 TTS 引擎转为标准 HTTP 音频接口，供阅读类应用本地朗读。

[![Kotlin](https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Ktor](https://img.shields.io/badge/Server-Ktor%20CIO-087CFA?logo=ktor&logoColor=white)](https://ktor.io)
[![UI](https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![CI](https://github.com/OpenSourceVision/TTS/actions/workflows/build-release.yml/badge.svg)](https://github.com/OpenSourceVision/TTS/actions/workflows/build-release.yml)
[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)

</div>

---

## 界面预览

<div align="center">

| 控制台 | 实时日志 | 发音规则 | 系统设置 |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/dashboard.png" width="200" alt="控制台"/> | <img src="docs/screenshots/logs.png" width="200" alt="实时日志"/> | <img src="docs/screenshots/rules.png" width="200" alt="发音规则"/> | <img src="docs/screenshots/settings.png" width="200" alt="系统设置"/> |

</div>

## 核心特性

- **高性能转发** — Ktor CIO 承载 HTTP 服务，Room Flow 内存快照消除高频 SQLite 查询
- **智能防跳段** — 清洗不可见字符；纯标点 / 空白段落返回静音 WAV
- **引擎自愈** — 单句 10 秒超时打断，连续 3 次失败自动重建引擎；长文本超时按分段放大（上限 3 分钟）
- **断连识别** — 预加载取消（`Broken pipe`）记为 `CANCELLED`，立即释放通道
- **发音规则** — 字面量 + 正则替换（长词优先）、捕获组引用、快照 + LRU 缓存
- **后台保活** — 前台服务 + 电池优化白名单

## 快速开始

**环境要求**：Android Studio（最新稳定版）、JDK 25（Gradle Daemon 工具链）、Gradle 9.6.0、AGP 9.5.3、Android SDK 36.1

```bash
git clone https://github.com/OpenSourceVision/TTS.git
cd TTS
./gradlew :app:assembleDebug      # Windows 使用 gradlew.bat
```

也可在 GitHub Actions（`Android CI & Release` 工作流）手动触发，自动构建签名 Release。

## 阅读（Legado）配置

服务监听 `http://127.0.0.1:8080`，路径 `/`、`/tts`、`/api/tts`，支持 GET / POST。

**GET（推荐）** — 在阅读「网络导入」或「新建 HTTP-TTS」中填入：

```json
{
  "name": "本地TTS转发 (GET)",
  "url": "http://127.0.0.1:8080/tts?text={{speakText}}&speed={{speakSpeed}}",
  "contentType": "audio/wav",
  "concurrentRate": "1/1000"
}
```

**POST**：

```json
{
  "name": "本地TTS转发 (POST)",
  "url": "http://127.0.0.1:8080/tts,{\"method\":\"POST\",\"body\":\"{{speakText}}\"}",
  "contentType": "audio/wav",
  "concurrentRate": "1/1000"
}
```

> [!IMPORTANT]
> 仅适配 **Legado 3.0**。`concurrentRate: "1/1000"` 限制串行请求，防止并发跳段；`contentType` 必须为 **audio/wav**。

## API 参数

| 参数 | 别名 | 类型 | 说明 |
|---|---|---|---|
| `text` | `key` `t` `txt` `speakText` | String | 待合成文本，必填；POST 纯文本即 Body，上限 64KB |
| `rate` | `speed` `speakSpeed` `speechRate` `r` `s` | Float | 语速倍率 0.1–5.0，自动兼容百分比与 Legado `倍率×10` |
| `pitch` | `speakPitch` `p` | Float | 语调倍率 0.1–2.5 |
| `engine` | `e` | String | TTS 引擎包名，留空用应用内默认 |

## 推荐阅读应用

| 应用 | 特点 |
|---|---|
| **[Legado 阅读](https://github.com/LegadoTeam/legado)** | 开源阅读应用，支持 TTS 网络导入、多源书城与朗读 |

## 推荐 TTS 引擎

| 引擎 | 特点 |
|---|---|
| **MultiTTS** | 离线多音源，语音包与规则生态丰富 |
| **CloneTTS** | 离线原生引擎，1–3 秒音色克隆 |
| **TalkifyTTS** | 多云连接器，支持微软 / 腾讯 / 阿里云 |

## 技术栈

| 模块 | 选型 |
|---|---|
| 语言 / 异步 | Kotlin + Coroutines Flow |
| UI | Jetpack Compose + COUI（ColorOS 风格组件） |
| 网络 | Ktor Server CIO |
| 存储 | Room + KSP |
| 可靠性 | 自定义 CrashHandler 全局崩溃捕获 |

## 致谢

- [COUI](https://costben.github.io/coui17/zh_CN/)（[Costben/coui17](https://github.com/Costben/coui17) · 上游 [suqi8/coui](https://github.com/suqi8/coui)，基于 [Miuix](https://github.com/compose-miuix-ui/miuix)，Apache-2.0）— UI 采用其 ColorOS 设计语言
- [Legado 阅读](https://github.com/LegadoTeam/legado) — 接口为其 HTTP TTS 扩展而设计
- [Ktor](https://ktor.io) · [Compose](https://developer.android.com/jetpack/compose) · [Room](https://developer.android.com/training/data-storage/room) · [OkHttp](https://square.github.io/okhttp/) · [Robolectric](https://robolectric.org) · [Roborazzi](https://github.com/takahirom/roborazzi)

## 开源许可

[MIT License](LICENSE)

---

<div align="center">

如果这个项目对你有帮助，欢迎 ⭐ Star 支持

</div>
