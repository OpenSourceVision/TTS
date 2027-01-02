<div align="center">

# TTS

将 Android 本地及第三方 TTS 语音引擎转换为标准 HTTP 音频接口，为阅读类应用提供稳定可靠的本地朗读服务。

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

- **高性能转发** — Ktor CIO 引擎承载 HTTP 服务，Room Flow 内存快照消除高频 SQLite 查询
- **智能防跳段** — 不可见字符自动清洗；纯标点/空白段落返回静音 WAV，杜绝 `ContentType not match` 跳段
- **引擎自愈** — 单句合成 10 秒超时自动打断，长文本预算按分段数自动放大（上限 3 分钟）；连续 3 次失败自动重建 TTS 引擎实例
- **断连识别** — 阅读 App 预加载取消（`Broken pipe`）标记为 `CANCELLED`，不计入失败、立即释放通道
- **发音规则** — 字面量与正则替换（长词优先），支持捕获组引用，规则快照 + LRU 结果缓存
- **后台保活** — 前台服务 + 电池优化白名单，锁屏长效稳定朗读

## 快速开始

**环境要求**：Android Studio（最新稳定版）、JDK 25（Gradle Daemon 工具链）、Gradle 9.6.0、AGP 9.5.3、Android SDK 36.1

```bash
git clone https://github.com/OpenSourceVision/TTS.git
cd TTS
./gradlew :app:assembleDebug      # Windows 使用 gradlew.bat
```

也可在 GitHub Actions（`Android CI & Release` 工作流）手动触发，自动构建签名 Release。

## 阅读（Legado）配置

服务启动后监听 `http://127.0.0.1:8080`，支持 `/`、`/tts`、`/api/tts` 三个路径及 GET / POST。

**GET 请求（推荐）** — 在阅读 App「网络导入」或「新建 HTTP-TTS」中填入：

```json
{
  "name": "本地TTS转发 (GET)",
  "url": "http://127.0.0.1:8080/tts?text={{speakText}}&speed={{speakSpeed}}",
  "contentType": "audio/wav",
  "concurrentRate": "1/1000"
}
```

**POST 请求**：

```json
{
  "name": "本地TTS转发 (POST)",
  "url": "http://127.0.0.1:8080/tts,{\"method\":\"POST\",\"body\":\"{{speakText}}\"}",
  "contentType": "audio/wav",
  "concurrentRate": "1/1000"
}
```

> [!IMPORTANT]
> 仅适配 **Legado 3.0**：`concurrentRate` 设为 `1/1000`（每秒最多 1 个请求）——Android TTS 引擎为单通道串行处理，并发请求会导致队列超时跳段。
> `contentType` 必须为 **audio/wav**。

## API 参数

| 参数 | 别名 | 类型 | 说明 |
|---|---|---|---|
| `text` | `key` `t` `txt` `speakText` | String | 待合成文本（必填；POST 纯文本时直接读取 Body，上限 64KB） |
| `rate` | `speed` `speakSpeed` `speechRate` `r` `s` | Float | 语速倍率 0.1–5.0（自动归一化百分比形式与阅读的 `倍率×10` 语义，如 `100` → `1.0`、`{{speakSpeed}}` 直传即可） |
| `pitch` | `speakPitch` `p` | Float | 语调倍率 0.1–2.5（自动归一化） |
| `engine` | `e` | String | TTS 引擎包名（留空使用应用内默认设置） |

## 推荐阅读应用

| 应用 | 特点 |
|---|---|
| **[Legado 阅读](https://github.com/LegadoTeam/legado)** | 开源阅读应用，支持网络导入 TTS 配置、多源书城与朗读 |

## 推荐 TTS 引擎

| 引擎 | 特点 |
|---|---|
| **MultiTTS** | 经典离线多音源引擎，语音包与规则生态丰富 |
| **CloneTTS** | 离线原生引擎，1–3 秒音色克隆，可注册为系统引擎 |
| **TalkifyTTS** | 多云连接器，支持微软 / 腾讯 / 阿里等云端语音服务 |

## 技术栈

| 模块 | 选型 |
|---|---|
| 语言 / 异步 | 100% Kotlin + Coroutines Flow |
| UI | Jetpack Compose + COUI（ColorOS 风格组件） |
| 网络 | Ktor Server CIO（BOM 统一版本） |
| 存储 | Room + KSP |
| 可靠性 | 自定义 CrashHandler 全局崩溃捕获 |

## 致谢

- [COUI](https://costben.github.io/coui17/zh_CN/)（[Costben/coui17](https://github.com/Costben/coui17) · 上游 [suqi8/coui](https://github.com/suqi8/coui)，基于 [Miuix](https://github.com/compose-miuix-ui/miuix)，Apache-2.0）— UI 采用其 ColorOS 设计语言
- [Legado 阅读](https://github.com/LegadoTeam/legado) — 接口为其 HTTP TTS 扩展而设计
- [Ktor](https://ktor.io) · [Compose](https://developer.android.com/jetpack/compose) · [Room](https://developer.android.com/training/data-storage/room) · [OkHttp](https://square.github.io/okhttp/) · [Robolectric](https://robolectric.org) · [Roborazzi](https://github.com/takahirom/roborazzi)

## 开源许可

本项目基于 [MIT License](LICENSE) 开源。

---

<div align="center">

如果这个项目对你有帮助，欢迎 ⭐ Star 支持

</div>
