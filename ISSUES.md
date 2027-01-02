# ISSUES — 问题跟踪台账

> 本文件是项目的**问题审计账本**，供多模型 / 多端协作使用。
> 任何模型或开发者发现新问题、复核旧问题，请按文末「追加记录规范」登记，勿删除历史条目。

**图例**

- ✅ 已修复 — 标注修复提交哈希
- ⚖️ 维持现状 — 设计取舍，含维持原因
- 🕐 未处理 — 待办，含建议方案
- 📌 已确认无需修复 — 经核实为误报或预期行为

**最近更新**：2027-01-02（同步至提交 `7fd2265`）

---

## 一、快速索引

| 编号 | 级别 | 问题 | 状态 |
|---|---|---|---|
| H1 | 高 | `{` 开头正文被 JSON 解析吞掉 → 400 跳段 | ✅ 已修复 `c7d9992` |
| H2 | 高 | 表单启发式误判 `e=mc2` / `s=100，…` 类正文 | ✅ 已修复 `7fd2265` |
| H3 | 高 | GET 模板正文含 `#` 被截断 / POST 模板 JSON 转义破坏 | ✅ 已修复 `c7d9992` |
| H4 | 高 | 二次 URL 解码与 `+` 误转空格（启发式副作用） | ⚖️ 维持现状 |
| H5 | 高 | `ACCESS_NETWORK_STATE` 缺失导致局域网 IP 获取失效 | ✅ 已修复 `e8b6afe` |
| H6 | 高 | Legado `{{speakSpeed}}`（倍率×10）被 `>40→/100` 分档错算（5.0x→0.5x） | ✅ 已修复 `b0e0369` |
| M1 | 中 | 应用内「一键导入 / 复制」concurrentRate=100 与 README 不一致 | ✅ 已修复 `1747df8` |
| M2 | 中 | 应用内语速滑杆 0.1–4.0 与 API 0.1–5.0 不一致 | ✅ 已修复 `1747df8` |
| M3 | 中 | 应用内语速/语调设置值被误走分档归一化 | ✅ 已修复 `1747df8` |
| M4 | 中 | Legado 语速滑杆覆盖应用内语速 | 📌 预期行为 |
| M5 | 中 | `concurrentRate: "1/1000"` 不能阻止慢请求并发堆积 | ⚖️ 维持现状 |
| M6 | 中 | 取消请求时 CANCELLED 日志写入被二次取消丢失 | ✅ 已修复 `c7d9992` |
| M7 | 中 | 逐句 `setLanguage` IPC 开销 | ✅ 已修复 `c7d9992` |
| M8 | 中 | 导航栏指示器拖动时逐帧重组 | ✅ 已修复 `7fd2265` |
| M9 | 中 | Pager 页面切换逐帧重组 | ✅ 已修复 `1747df8` |
| L1 | 低 | 重复导入生成多条引擎记录（id 漂移） | ✅ 已修复 `7fd2265` |
| L2 | 低 | `text/plain` 正文为合法 JSON 对象（`{"a":1}`）→ 400 | ✅ 已修复 `7fd2265` |
| L3 | 低 | 外部 HTTP 直传 rate=4.01–5.0 语义重叠 | ⚖️ 维持现状 |
| L4 | 低 | `POST_NOTIFICATIONS` 未检查授权即请求 | ✅ 已修复 `7fd2265` |
| L5 | 低 | FileProvider 与 file_paths.xml 未被代码使用 | ✅ 已修复 `7fd2265` |
| L6 | 低 | 端口弹窗文案「重启服务生效」过时 | ✅ 已修复 `c7d9992` |
| L7 | 低 | 15 个零引用颜色别名（Color.kt） | ✅ 已修复 `1747df8` |
| L8 | 低 | 7 个模板残留色值（res/values/colors.xml 整文件） | ✅ 已修复 `e8b6afe` |
| L9 | 低 | 未使用导入（border / clip） | ✅ 已修复 `1747df8` |
| L10 | 低 | `.gitignore` 遗漏 `.build-outputs/`、`debug.keystore.base64` | ✅ 已修复 `1747df8` |
| L11 | 低 | RedundantLabel / StaticFieldLeak（良性） | ✅ 已修复 `e8b6afe` |
| L12 | 低 | `requestIgnoreBatteryOptimizations` 触发 Play 政策警告 | ⚖️ 维持现状 |
| D1 | 中 | `history` 逐条写入，无批量合并 | 🕐 未处理 |
| D2 | 中 | WebDAV 密码明文存 Room 且随备份导出 | 🕐 未处理 |
| D3 | 低 | `material-icons-extended` 拖慢 debug 构建 | 🕐 未处理 |
| D4 | 低 | `matchWord` / `isForwardMatch` 死字段（UI 采集、引擎不用） | 🕐 未处理（决策：保留） |
| D5 | 低 | SettingsEntity 7 个 AI 字段（customGemini* / localModel*）零引用 | 🕐 未处理（决策：保留） |
| D6 | 低 | 依赖版本提示类 Lint（NewerVersionAvailable ×16 等） | 🕐 未处理（信息性） |
| D7 | 低 | 引擎 rate/pitch 每句仍走 setSpeechRate / setPitch IPC | 🕐 未处理 |

---

## 二、高优先级

### H1 `{` 开头正文被 JSON 解析吞掉 → HTTP 400 跳段

- **状态**：✅ 已修复（`c7d9992`）
- **位置**：`TtsServerService.kt`（请求体解析段）
- **原问题**：正文以 `{` 开头（如小说设定 `{系统提示} 恭喜宿主…`）会走 `JSONObject` 解析；解析异常被空 catch 吞掉，`params["text"]` 为空 → 400 → 阅读跳段。
- **修复**：JSON 解析失败时回退为纯文本 `params["text"] = trimmedBody`；并按 Content-Type 细分（见 H2 / L2）。
- **测试**：正文 `{系统提示}`、`{"a":1}` 场景建议手工回归。

### H2 表单启发式误判正文（`e=mc2`、`s=100，敏捷=80`）

- **状态**：✅ 已修复（`7fd2265`）
- **位置**：`TtsSynthesisHelper.kt` `looksLikeFormBody`
- **原问题**：正文恰好以 `t=` `s=` `r=` `p=` `e=` 开头时，首个键命中已知参数键集合，被误判为表单 → text 为空 400 或前缀被截。
- **修复**：单字母键（除 `t`）增加**值形态校验**——`e` 值必须含 `.`（包名形态）、`r/s/p` 值必须可解析为数值；`t` 为正文主键保持宽松；多字符键（text/rate/pitch/engine）误判概率低，保持宽松。
- **回归测试**：`TtsSynthesisHelperTest.looksLikeFormBody_distinguishesPlainTextWithEquals` 已覆盖 5 个新断言。

### H3 README 模板的传输编码问题（`#` 截断 / JSON 转义）

- **状态**：✅ 已修复（`c7d9992`）
- **原问题**：
  1. GET 模板 `text={{speakText}}` 依赖阅读内部编码，含 `#` 的段落存在截断风险；
  2. POST 模板 `"body":"{{speakText}}"` 把正文内插进 JSON 字符串，含 `"` `\` 换行即破坏解析。
- **修复**：GET / POST 模板统一改为 `text={{java.encodeURI(speakText)}}`（URLEncoder 语义：空格→`+`、真加号→`%2B`、`#`→`%23`），POST 改为 form 编码并显式声明 Content-Type。服务端 `preservePlus = false` 与该语义精确闭环。
- **注意**：已导入旧模板的用户需重新复制 / 导入新配置。

### H4 二次 URL 解码与 `+` 误转空格（启发式副作用）

- **状态**：⚖️ 维持现状
- **位置**：`TtsSynthesisHelper.kt` `decodeIfStillUrlEncoded`；`TtsServerService.kt`（text 提取后调用处）
- **现象**：正文本身包含连续 `%XX`（如引用的 URL 编码串）时会被二次解码；启发式触发时 `URLDecoder.decode` 会把字面 `+` 变空格。
- **维持原因**：该启发式是修复「Legado 模板替换后 query 被判已编码而跳过编码 → 送达时仍含 `%XX`」这一实际双重编码场景的兜底（AGENTS.md 有记录），且已有防护：
  1. 正则要求连续 `%XX`（≥2 个）或行首 `%20`（`(?<!\d)%20` 避免 `100%20天` 误伤，有测试覆盖）；
  2. 解码结果含 `\uFFFD` 则回退原文。
- **残留风险**：正文恰好包含合法可解码的 `%XX%XX` 字面量时无法与"双重编码"区分，属信息论上的固有歧义。触发概率极低（正文含 URL 编码串）。
- **若未来要改**：可记录请求原始 query（Ktor 解码前）判断是否存在双编码特征，仅在确有双编码痕迹时执行二次解码。改动较大，暂不实施。

### H5 `ACCESS_NETWORK_STATE` 缺失 → 局域网 IP 获取失效

- **状态**：✅ 已修复（`e8b6afe`，Lint MissingPermission ×2 发现）
- **位置**：`AndroidManifest.xml`；`LegadoConfigHelper.getWifiIpAddress`
- **原问题**：`ConnectivityManager.getActiveNetwork` 需要该权限；缺失时运行时抛 SecurityException 被 try/catch 吞掉，**静默回退 127.0.0.1**——仪表盘「局域网导入」功能实际从未生效。
- **修复**：Manifest 添加 `<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />`（normal 级别，无需运行时授权）。

### H6 Legado `{{speakSpeed}}` 语义错算（5.0x → 0.5x）

- **状态**：✅ 已修复（`b0e0369`）
- **位置**：`TtsSynthesisHelper.normalizeRate`；`TtsServerService`
- **原问题**：经 Legado 源码核实（`ttsSpeechRate` 存储值 = 倍率×10 − 5，发送时 +5 抵消），`{{speakSpeed}}` 实际 = **倍率 × 10**（滑杆 0.5–5.0x → 5–50）。旧分档 `>40 → /100` 把最大档 5.0x（发送 50）错算成 0.5x。
- **修复**：分档改为 `4.01–50.0 → /10`，倍率上限放宽至 5.0；`normalizeRate` 移入 `TtsSynthesisHelper` 并新增 12 断言回归测试。
- **关联**：Legado 每次发送 `speechRatePlay + 5`，+5 与存储侧 −5 抵消，**不存在额外偏移**（早期"恒快 5%"的判断是错的，已纠正）。

---

## 三、中优先级

### M1 应用内复制 / 导出的 concurrentRate 与文档不一致

- **状态**：✅ 已修复（`1747df8`）
- **原问题**：`LegadoConfigHelper` 输出 `"concurrentRate": "100"`——按 Legado `ConcurrentRateLimiter` 语义为「每 100ms 一次」＝可达 10 req/s，远超 README 承诺的串行。
- **修复**：统一为 `"1/1000"`（每秒 1 个请求），并在代码注释说明语义。

### M2 应用内语速滑杆与 API 上限不一致

- **状态**：✅ 已修复（`1747df8`）
- **修复**：UI 滑杆 / 输入框 / 校验从 0.1–4.0 放开到 **0.1–5.0**（5 处），steps 同步调整。

### M3 应用内语速 / 语调设置被误走分档归一化

- **状态**：✅ 已修复（`1747df8` 语速、`7fd2265` 语调）
- **原问题**：`settings.speechRate` 作为默认值时也经过 `normalizeRate` 分档——若应用内设 5.0 会被按 Legado 语义错算成 0.5x。
- **修复**：仅当 HTTP 请求携带 rate/pitch 参数时才归一化；应用内设置值为"直接倍率"语义，直接 `coerceIn(0.1f, 5.0f)` / `(0.1f, 2.5f)`。

### M4 Legado 语速滑杆覆盖应用内语速

- **状态**：📌 已确认无需修复（预期行为）
- **说明**：补 `speed={{speakSpeed}}` 后，阅读端实时调速即时生效、优先级高于应用内设置；应用内语速仅用于「试听」和无 rate 参数的请求。属正常优先级设计，README API 表已说明兼容语义。

### M5 `concurrentRate: "1/1000"` 不能阻止慢请求并发堆积

- **状态**：⚖️ 维持现状
- **原因**：经 Legado 源码核实，`ConcurrentRateLimiter` 只控制**发起间隔**，不等待上一请求完成——这是 Legado 端的固有语义边界，客户端无法表达"等上一条结束"。
- **服务端兜底**（已具备）：`Semaphore(4)` 并发上限 + `synthesisMutex` 全局串行 + 排队 60s 超时 + 单句 10s 超时打断。堆叠请求会在队列中超时返回，不会拖垮引擎。
- **若未来要改**：可考虑调大间隔（如 `1/3000`）牺牲预取速度，或服务端按队列深度提前返回 503 让 Legado 快速失败重试。

### M6 取消请求时 CANCELLED 日志丢失

- **状态**：✅ 已修复（`c7d9992`）
- **修复**：`logToDatabase` 的 Room 落库包在 `withContext(NonCancellable)` 中，切章 / 翻页触发的协程取消不再吞掉日志。

### M7 逐句 `setLanguage` IPC

- **状态**：✅ 已修复（`c7d9992`）
- **修复**：`TtsEngineController` 缓存 `appliedLanguage`，仅在目标语言（含中文→SIMPLIFIED_CHINESE，否则系统默认）变化时调用；引擎重建 / 切换 / shutdown 时重置。
- **残留**：`setSpeechRate` / `setPitch` 仍逐句调用（见 D7），改动收益更小、风险更高（速率参数更频繁变化），暂缓。

### M8 导航栏指示器拖动时逐帧重组

- **状态**：✅ 已修复（`7fd2265`）
- **修复**：`dragPosition` 从组合态读取改为 `dragPositionProvider` lambda + `Modifier.offset { }` 布局阶段延迟读取；拖动 / 惯性滑行时仅重排指示器，零重组。松手切回弹簧动画的视觉行为不变。

### M9 Pager 页面切换逐帧重组

- **状态**：✅ 已修复（`1747df8`）
- **修复**：`pageOffset` / `activeProgress` 的读取移入 `graphicsLayer { }`（deferred read），拖动时只更新图层属性。
- **保留项**：两段式 `scrollToPage`（>1 页跳转先滚邻页）是跨页动画的必要实现；`collectIsDraggedAsState` 供指示器 lambda 使用，均为功能需求。

---

## 四、低优先级

### L1 重复导入生成多条引擎记录

- **状态**：✅ 已修复（`7fd2265`）
- **修复**：导入 id 固定为 `999001001L`（重复导入覆盖同一条）。
- **备注**：审计曾建议 `1700000000000L`，但该值恰在毫秒时间戳量级（2023-11 前后），与第三方模板常见的时间戳 id 撞车概率反而更高；`999001001L` 远离时间戳区间与常用小 id，更安全。

### L2 `text/plain` 正文为合法 JSON 对象 → 400

- **状态**：✅ 已修复（`7fd2265`）
- **修复**：Content-Type 细分后，`text/plain` 不再尝试 JSON 解析，`{"a":1}` 按纯文本朗读；仅 `application/json`（及缺失 / 未知类型保持旧行为兼容）走 JSON 试探。

### L3 外部 HTTP 直传 rate=4.01–5.0 语义重叠

- **状态**：⚖️ 维持现状
- **原因**：直接倍率（0.1–4.0）与 Legado 倍率×10（5–50）在 4.01–5.0 区间二选一是固有歧义。Legado 是主要客户端（5–50 完整覆盖），通用客户端直传 4.1–5.0 倍率的场景罕见。README API 表已写明兼容语义。
- **若未来要改**：可增加显式参数（如 `rateMode=direct`）或改用 `speed` 专用字段区分。

### L4 `POST_NOTIFICATIONS` 未检查授权即请求

- **状态**：✅ 已修复（`7fd2265`）：先 `checkSelfPermission` 再 `requestPermissions`。

### L5 FileProvider 与 file_paths.xml 未使用

- **状态**：✅ 已修复（`7fd2265`）：全项目零代码引用，已从 Manifest 移除并删除 xml。

### L6 端口弹窗文案过时

- **状态**：✅ 已修复（`c7d9992`）：改为「修改后自动生效」（服务通过 Room Flow 监听端口变化自动重启 Ktor）。

### L7 Color.kt 15 个零引用颜色别名

- **状态**：✅ 已修复（`1747df8`）：整块移除，项目统一使用 `Coui*` 前缀色值。

### L8 colors.xml 模板残留色值

- **状态**：✅ 已修复（`e8b6afe`）：Lint UnusedResources 发现 7 个未引用色值（purple/teal/black/white），整文件删除（XML 中 `@color/` 零引用）。

### L9 未使用导入

- **状态**：✅ 已修复（`1747df8`）：DashboardScreen 的 `border`、`clip`。

### L10 .gitignore 遗漏

- **状态**：✅ 已修复（`1747df8`）：补 `debug.keystore.base64`、`.build-outputs/`（CI 签名 base64 机制可能落地）。

### L11 RedundantLabel / StaticFieldLeak

- **状态**：✅ 已修复（`e8b6afe`）：Manifest 冗余 activity label 移除；`TtsViewModel` 构造的 context 经工厂固定为 `applicationContext`（随进程存活，良性），加注释并抑制警告。

### L12 REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 触发 Play 政策警告

- **状态**：⚖️ 维持现状
- **原因**：后台保活是本应用的核心功能（锁屏持续朗读），该权限是必要手段。当前主要经由 GitHub 分发，不受 Play 审核约束；若未来上架 Play，需在提审说明中引用"音频播放类应用"豁免场景，或改用前台服务媒体会话证明。

---

## 五、未处理待办（🕐）

### D1 history 逐条写入，无批量合并

- **建议方案**：`Channel` 缓冲 + 单写协程，每 300ms 或攒满 20 条批量 insert；CANCELLED 条目可降采样（Legado 预取消焦期间会产生大量记录）。
- **风险**：进程被杀时缓冲内日志丢失（可接受，日志非关键数据）。

### D2 WebDAV 密码明文存储

- **现状**：`settings.webdavPassword` 明文存 Room；`allowBackup=true` 会随系统备份导出。
- **建议方案**：Android Keystore 加密（EncryptedFile / Tink），或至少在备份 JSON 中脱敏。涉及迁移与备份格式兼容，需单独设计。

### D3 material-icons-extended 体积

- **现状**：依赖约 30MB（R8 压缩后 release 可控，但 debug 构建慢）。
- **建议方案**：清点实际使用的图标（当前仅 Home/Subject/Tune/Settings/PlayArrow 等少数），改为矢量 drawable 或仅用 material-icons-core。

### D4 matchWord / isForwardMatch 死字段

- **现状**：UI 采集、DB 存储、备份序列化均包含，但 `TextRuleProcessor` 引擎完全未使用。**决策：保留**（避免迁移破坏用户数据），不在 UI 中宣传该能力。
- **若未来实现**：在 `compileRules` / `applyRules` 中按字段语义（整词匹配、前向匹配）接入。

### D5 SettingsEntity AI 字段零引用

- **现状**：`customGemini*` / `useLocalModel` / `localModel*` 共 7 字段，UI / 服务层零引用（历史功能残留）。**决策：保留**（删除需 v14 迁移，收益低）。

### D6 依赖版本提示类 Lint

- **现状**：NewerVersionAvailable ×16、GradleDependency ×4、OldTargetApi ×1、UseKtx ×5。信息性提示，升级依赖需整体回归测试，按需处理。

### D7 引擎 rate/pitch 逐句 IPC

- **现状**：`setSpeechRate` / `setPitch` 每句调用（`setLanguage` 已缓存）。可仿照 `appliedLanguage` 缓存（仅在值变化时设置），但速率变化频率高、缓存收益有限；引擎重建时需同步重置。

---

## 六、追加记录规范（供其他模型 / 开发者）

1. **新问题**：在对应优先级章节末尾追加，编号续接（如 H7、M10、L13、D8），并同步更新「快速索引」表。
2. **必填字段**：状态（图例四选一）、位置（文件:行号，行号易漂移建议附函数名）、现象、根因、处置（修复提交哈希 / 维持原因 / 建议方案）。
3. **修复后**：把条目状态改为 ✅ 并补提交哈希；不要删除原描述（保留审计痕迹）。
4. **维持现状**：必须写清维持原因与"若未来要改"的方向，避免后续模型重复分析。
5. **验证要求**：代码修复必须通过 `:app:testDebugUnitTest`（必要时 `:app:lintDebug`）；涉及协议行为的修改（编码、Content-Type、并发）需对照 `E:\legado-master`（Legado 3.0 源码）核实。
6. **已知基线**：本项目仅适配 Legado 3.0（LegadoTeam/legado）；`{{speakSpeed}}` = 语速倍率 × 10；服务端响应恒为 `audio/wav`。

---

## 七、历史审计轮次索引

| 轮次 | 时间 | 范围 | 主要提交 |
|---|---|---|---|
| 初审 | 2027-01-01 | 全项目架构 / 性能 / 死代码 | `5b88508` |
| 复审 | 2027-01-01 | 死代码清理（多音字功能、模板残留） | `5b88508` |
| 构建 | 2027-01-01 | Windows 构建、编译、21 项测试 | `b0e0369` 前后 |
| 外部审计 ① | 2027-01-02 | 并发限速、语速范围、gitignore、Pager 重组 | `1747df8` |
| Lint | 2027-01-02 | Android Lint 全量（43 → 32 条） | `e8b6afe` |
| 外部审计 ② | 2027-01-02 | 解析健壮性、模板编码、日志可靠性 | `c7d9992` |
| 外部审计 ③ | 2027-01-02 | 表单误判、导航重组、权限、清理 | `7fd2265` |
