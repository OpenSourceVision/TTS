# ISSUES — 问题跟踪台账

> 本文件是项目的**问题审计账本**，供多模型 / 多端协作使用。
> 任何模型或开发者发现新问题、复核旧问题，请按文末「追加记录规范」登记，勿删除历史条目。

**图例**

- ✅ 已修复 — 标注修复提交哈希
- ⚖️ 维持现状 — 设计取舍，含维持原因
- 🕐 未处理 — 待办，含建议方案
- 📌 已确认无需修复 — 经核实为误报或预期行为

**最近更新**：2027-01-02（基准提交 `c0061cb`；代码改动全部已提交，仅本轮台账回填未提交）

---

## 一、快速索引

| 编号 | 级别 | 问题 | 状态 |
|---|---|---|---|
| H1 | 高 | `{` 开头正文被 JSON 解析吞掉 → 400 跳段 | ✅ 已修复 `c7d9992` |
| H2 | 高 | 表单启发式误判 `e=mc2` / `s=100，…` 类正文 | ✅ 已修复 `7fd2265` |
| H3 | 高 | GET 模板正文含 `#` 被截断 / POST 模板 JSON 转义破坏 | ✅ 已修复 `c7d9992` |
| H4 | 高 | 二次 URL 解码与 `+` 误转空格（启发式副作用） | ⚖️ 维持现状 |
| H5 | 高 | `ACCESS_NETWORK_STATE` 缺失导致局域网 IP 获取失效 | ✅ 已修复 `e8b6afe`（后续按用户决策移除局域网功能 `13f2b5b`） |
| H6 | 高 | Legado `{{speakSpeed}}`（倍率×10）被 `>40→/100` 分档错算（5.0x→0.5x） | ✅ 已修复 `b0e0369` |
| H7 | 高 | `webdavPassword` 明文写入公共目录 `Download/TTS/tts_backup.json` 与云端 `webdav_config.json` | 📌 已确认无需修复（用户决策） |
| M1 | 中 | 应用内「一键导入 / 复制」concurrentRate=100 与 README 不一致 | ✅ 已修复 `1747df8` |
| M2 | 中 | 应用内语速滑杆 0.1–4.0 与 API 0.1–5.0 不一致 | ✅ 已修复 `1747df8` |
| M3 | 中 | 应用内语速/语调设置值被误走分档归一化 | ✅ 已修复 `1747df8` |
| M4 | 中 | Legado 语速滑杆覆盖应用内语速 | 📌 预期行为 |
| M5 | 中 | `concurrentRate: "1/1000"` 不能阻止慢请求并发堆积 | ⚖️ 维持现状 |
| M6 | 中 | 取消请求时 CANCELLED 日志写入被二次取消丢失 | ✅ 已修复 `c7d9992` |
| M7 | 中 | 逐句 `setLanguage` IPC 开销 | ✅ 已修复 `c7d9992` |
| M8 | 中 | 导航栏指示器拖动时逐帧重组 | ✅ 已修复 `7fd2265` |
| M9 | 中 | Pager 页面切换逐帧重组 | ✅ 已修复 `1747df8` |
| M10 | 中 | `RulesScreen` `TIME_ASC` / `TIME_DESC` 排序顺序反转 | ✅ 已修复 `16d4628` |
| M11 | 中 | 清空所有规则后重启 App 会自动从旧备份/默认模板复活 | ✅ 已修复 `16d4628` |
| M12 | 中 | `TtsPreviewPlayer` 缺初始化超时/空包名保护且硬编码简体中文 | ✅ 已修复 `16d4628` |
| M13 | 中 | `SettingsScreen` WebDAV 弹窗草稿被无关设置覆盖且备份/恢复未互斥 | ✅ 已修复 `16d4628` |
| M14 | 中 | `LogsScreen` 静音兜底与已中断日志底部仍显示红色「异常」卡片 | ✅ 已修复 `16d4628` |
| M15 | 中 | `TtsPreviewPlayer` 5 秒初始化看门狗未在 `onInit` 成功后取消，长文本试听超 5 秒会被误中断 | ✅ 已修复 `ee00f07` |
| M16 | 中 | `SettingsScreen` 本地备份导入未限制文件大小，主线程读取大文件存在 OOM / ANR 风险 | ✅ 已修复 `13f2b5b` |
| M17 | 中 | 页面滑动与底部导航栏指示器不联动、松手回弹及选中态迟滞 | ✅ 已修复 `ad679f2` |
| M18 | 中 | 系统切换深/浅色模式时 Activity 重建卡页面且重置回主页 | ✅ 已修复 `c0061cb` |
| L1 | 低 | 重复导入生成多条引擎记录（id 漂移） | ✅ 已修复 `7fd2265` |
| L2 | 低 | `text/plain` 正文为合法 JSON 对象（`{"a":1}`）→ 400 | ✅ 已修复 `16d4628`（复核后二次修复） |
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
| L13 | 低 | `looksLikeFormBody` 单行纯数字/小数（如 `s=100`、`e=2.718`）仍误判 | ✅ 已修复 `e2f71ec` |
| L14 | 低 | `SettingsScreen` 语言下拉仅 1 项且 `language`/`country`/`useDynamicColor` 零实际消费 | ✅ 已修复 `16d4628` |
| L15 | 低 | `RulesScreen` 列表项内 O(G×R) 过滤且使用已弃用 `values()` | ✅ 已修复 `16d4628` |
| L16 | 低 | `CrashHandler` 的 `crash_logs.txt` 无限追加无大小上限 | ✅ 已修复 `16d4628` 登记 / `ee00f07` 落地实现 |
| L17 | 低 | `SettingsScreen` WebDAV 输入框逐键 `.trim()` 导致跳光标 | ✅ 已修复 `16d4628` |
| L18 | 低 | `TextRuleProcessor` `$i` 反向替换可链式误替；`cachedSilenceWav` 缺 `@Volatile` | ✅ 已修复 `16d4628` |
| L19 | 低 | `SettingsScreen` 移除语言行后“通用”卡片底部遗留多余分隔线 | ✅ 已修复 `ee00f07` |
| L20 | 低 | `TextRuleProcessor` / `RulesScreen` 热路径重复编译正则 | ✅ 已修复 `13f2b5b` |
| L21 | 低 | `DashboardScreen` 语速输入允许多个小数点且语速/端口越界或无效时静默兜底无提示 | ✅ 已修复 `13f2b5b` |
| L22 | 低 | `WebDavHelper.uploadFile` 未统一 trim URL 且 `fileName` 含子目录时未创建父目录 | ✅ 已修复 `13f2b5b` |
| L23 | 低 | `SettingsScreen` `auto_start_server_switch` 语义与仪表盘原局域网开关易混 / testTag 补齐 | ✅ 已修复 `13f2b5b`（局域网开关随后已移除） |
| L24 | 低 | `CouiComponents` `CouiSwitchRow` 内外层重复开关语义（无障碍双焦点） | ✅ 已修复 `13f2b5b` |
| L25 | 低 | 字体令牌细微不一致（输入框/搜索栏硬编码 `sp`、WebDAV 按钮 `15.sp`、主页右侧数值 `15.sp`） | ✅ 已修复 `ad679f2`（COUI 17 字阶对齐 `e070b37`） |
| D7 | 低 | 引擎 rate/pitch 每句仍走 setSpeechRate / setPitch IPC | ✅ 已修复 `e2f71ec` |
| L26 | 低 | 遗漏无用代码：`process`/`handleSynthesizeFailure` 死参数、`onErrorContainer` 零引用字段、Coui 组件 12 个零调用参数与死分支 | ✅ 已修复 `915e5b2` |
| L27 | 低 | 主页「朗读测试」输入框（`InputView`）在白/深灰卡片内无边框导致边界不明显 | ✅ 已修复 `c0061cb` |
| D8 | 低 | 构建配置模板残留（secrets/google-services 插件、`.env.example`、注释依赖、未引用 catalog 条目、无源码的 androidTest 依赖） | 🕐 未处理 |
| D9 | 低 | `LogsScreen` 旧状态分支 `PARTIAL_SUCCESS` / `SENTENCE_FAILED` 当前无写入方 | 🕐 未处理（决策：保留兼容历史日志） |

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
- **后续变更**（`13f2b5b`）：经用户确认本项目无需局域网转发模式，已移除 `useLanIp` UI 开关、`LegadoConfigHelper.getWifiIpAddress` 及 `AndroidManifest.xml` 中的 `ACCESS_NETWORK_STATE` 权限，复制/导入统一使用 `127.0.0.1`。

### H6 Legado `{{speakSpeed}}` 语义错算（5.0x → 0.5x）

- **状态**：✅ 已修复（`b0e0369`）
- **位置**：`TtsSynthesisHelper.normalizeRate`；`TtsServerService`
- **原问题**：经 Legado 源码核实（`ttsSpeechRate` 存储值 = 倍率×10 − 5，发送时 +5 抵消），`{{speakSpeed}}` 实际 = **倍率 × 10**（滑杆 0.5–5.0x → 5–50）。旧分档 `>40 → /100` 把最大档 5.0x（发送 50）错算成 0.5x。
- **修复**：分档改为 `4.01–50.0 → /10`，倍率上限放宽至 5.0；`normalizeRate` 移入 `TtsSynthesisHelper` 并新增 12 断言回归测试。
- **关联**：Legado 每次发送 `speechRatePlay + 5`，+5 与存储侧 −5 抵消，**不存在额外偏移**（早期"恒快 5%"的判断是错的，已纠正）。

### H7 `webdavPassword` 明文导出至公共目录与云端备份

**状态**：📌 已确认无需修复（用户决策：备份内容非敏感信息，明文可接受）

（原登记内容，保留审计痕迹）

- **原状态**：🕐 未处理（系 D2 的高风险扩展）
- **位置**：`RuleBackupRepository.kt:109–116`（`buildCombinedBackupJson`）；`TtsViewModel.kt:398–413`（`backupToWebDav`）
- **现象**：本地备份会把 `webdavPassword` 以**明文**写入所有应用均可读的公共路径 `Download/TTS/tts_backup.json`；云端备份还会把含明文密码的 `webdav_config.json` 上传至 WebDAV。
- **根因**：`CombinedBackupPackage` 与 `WebDavConfigPackage` 直接序列化明文密码。
- **建议方案**：备份默认排除或脱敏 `webdavPassword`（或提供显式开关 + Android Keystore 加密后再导出）。
- **关闭理由**（2027-01-02）：经用户确认，备份内容不属于敏感信息，明文存储与导出可接受；加密方案仅在用户后续提出需求时再评估。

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
- **关联**：`setSpeechRate` / `setPitch` 的逐句 IPC 同样已由 `appliedRate` / `appliedPitch` 缓存消除（见 D7，`e2f71ec`）。

### M8 导航栏指示器拖动时逐帧重组

- **状态**：✅ 已修复（`7fd2265`）
- **修复**：`dragPosition` 从组合态读取改为 `dragPositionProvider` lambda + `Modifier.offset { }` 布局阶段延迟读取；拖动 / 惯性滑行时仅重排指示器，零重组。松手切回弹簧动画的视觉行为不变。

### M9 Pager 页面切换逐帧重组

- **状态**：✅ 已修复（`1747df8`）
- **修复**：`pageOffset` / `activeProgress` 的读取移入 `graphicsLayer { }`（deferred read），拖动时只更新图层属性。
- **保留项**：两段式 `scrollToPage`（>1 页跳转先滚邻页）是跨页动画的必要实现；`collectIsDraggedAsState` 供指示器 lambda 使用，均为功能需求。

### M10 `RulesScreen` 时间排序正倒序写反

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`RulesScreen.kt:138–139`（`sortedGroups`）
- **现象**：`GroupSortOrder.TIME_ASC`（"创建时间正序"）使用 `sortedByDescending { it.id }`，而 `TIME_DESC`（"创建时间倒序"）使用 `sortedBy { it.id }`，两者完全相反。
- **根因**：`RuleGroupEntity.id` 为自增主键，正序应按 `id` 升序。
- **建议方案**：互换 `TIME_ASC` / `TIME_DESC` 的排序方向。

### M11 清空所有规则后重启 App 会自动复活旧规则

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`TtsViewModel.kt:116–141`（`init`）、`346–356`（`clearAllRules`）
- **现象**：用户执行「清空所有规则」后，下次冷启动时 `existingGroups.isEmpty()` 为真，`init` 会依次尝试从公共目录旧备份（`Download/TTS/tts_backup.json` 等）、WebDAV 或默认模板（重-虫 / 重-众）重新导入，导致已清空的规则“复活”。
- **根因**：未区分「首次安装空库」与「用户主动清空」。
- **建议方案**：在 `SettingsEntity` 或 SharedPreferences 记录 `hasInitializedRules` / `userClearedRules` 标记，主动清空后不再自动回填。

### M12 `TtsPreviewPlayer` 缺少初始化超时与空引擎保护

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`TtsPreviewPlayer.kt:68–143`（`play`）
- **现象**：若所选 TTS 引擎初始化挂起不回调，`isTesting` 会一直保持 `true`（UI 按钮卡死在「停止」）；`enginePackage` 为空字符串时直接传给 `TextToSpeech(ctx, listener, "")` 在部分机型会失败；且硬编码 `Locale.SIMPLIFIED_CHINESE`。
- **根因**：试听播放器未复用 `TtsEngineController` 的超时、回退与语言策略。
- **建议方案**：增加 `withTimeoutOrNull(5000)` 兜底重置 `isTesting`，空包名改用无参 `TextToSpeech` 构造，并按文本是否含汉字选语言。

### M13 `SettingsScreen` WebDAV 弹窗草稿覆盖与操作未互斥

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`SettingsScreen.kt:98–104`（`LaunchedEffect(settings)`）、`369–441`
- **现象**：打开 WebDAV 弹窗编辑时若其他无关设置（如引擎自动选中、端口/主题）变化，`LaunchedEffect(settings)` 会覆盖用户未保存的草稿；点取消再重开也会残留上次草稿；底部「备份」与「恢复」按钮未互相禁用（可并发点击）。
- **根因**：弹窗直接复用页面级状态，且 `enabled` 只检查了自身 flag。
- **建议方案**：每次打开弹窗时从 `settings` 初始化弹窗内部草稿状态；两个同步按钮均使用 `enabled = !syncingBackup && !syncingRestore`。

### M14 `LogsScreen` 静音兜底与已中断日志仍渲染红色异常框

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`LogsScreen.kt:176–194, 308–342`
- **现象**：纯标点返回静音 WAV 或 `CANCELLED` 切章中断日志，顶部徽章为琥珀色/灰色，但底部 `errorMsg` 卡片仍硬编码 `colors.errorContainer` + `colors.error` + `"异常 · 点击查看"`，视觉上像是严重报错。
- **根因**：底部信息框未按 `isSilenceFallback` / `isCancelled` 区分样式与标题。
- **建议方案**：静音兜底使用 `warningContainer` / `"说明"`，已中断使用 `surfaceSecondary` / `"已取消"`。

### M15 `TtsPreviewPlayer` 5 秒初始化看门狗未在 `onInit` 成功后取消

- **状态**：✅ 已修复（`ee00f07`）
- **位置**：`TtsPreviewPlayer.kt`（`initWatchdogJob` / `play` / `stop`）
- **现象**：试听启动的 5 秒延迟看门狗仅检查 `seq == playSeq.get() && _isTesting.value`，并未在引擎 `onInit(TextToSpeech.SUCCESS)` 回调后取消。若试听文本播放时长超过 5 秒，看门狗会在第 5 秒强行调用 `stop()` 截断朗读并弹出 `"测试初始化超时"`。
- **根因**：未保存看门狗 `Job` 并在初始化完成（成功或失败）时 `watchdogJob.cancel()`。
- **修复**：新增 `initWatchdogJob` 字段保存看门狗协程，在 `onInit` 回调入口和 `stop()` 中立即取消。

### M16 `SettingsScreen` 本地备份导入缺大小上限与 IO 调度

- **状态**：✅ 已修复（`13f2b5b`）
- **位置**：`SettingsScreen.kt`（`MAX_IMPORT_FILE_BYTES` / `fileImportLauncher`）
- **现象**：通过 `OpenDocument` 选择备份文件时无大小限制，直接读取易在误选大文件时引发 OOM 或界面卡顿。
- **修复**：新增 `MAX_IMPORT_FILE_BYTES = 5 * 1024 * 1024`（5MB），改为在 `Dispatchers.IO` 中按 8KB 分块读取并在超限时立即中止提示，显式按 UTF-8 解码。

### M17 页面滑动与底部导航栏指示器不联动、松手回弹及选中态迟滞

- **状态**：✅ 已修复（`ad679f2`）
- **位置**：`MainActivity.kt`（`dragPositionProvider` / `displayTab` / `LaunchedEffect(selectedTab)`）
- **现象**：滑动切换页面时，松手瞬间 `isDraggedState.value` 立即变 `false`，`dragPositionProvider` 返回 `null` 后指示器回弹到旧 Tab，直到 `settledPage` 完全结束才切换；图标/文字选中态同样等到 `settledPage` 才变色，体感明显不联动与迟滞。
- **修复**：布局阶段 `dragPositionProvider` 持续跟踪 `pagerState.currentPage + currentPageOffsetFraction`（涵盖拖动、惯性滑行与回弹），仅在多页点击跳转（`abs > 1`）时使用同步 `Animatable` 避免瞬移；`displayTab` 通过 `derivedStateOf` 读取 `pagerState.currentPage`（或点击跳转时的 `navigationStack.last()`）实现过半即切。

### M18 系统切换深/浅色模式时 Activity 重建卡页面且重置回主页

- **状态**：✅ 已修复（`c0061cb`）
- **位置**：`AndroidManifest.xml`（`MainActivity`）；`Theme.kt`（`LocalCouiColors` / `SideEffect`）；`MainActivity.kt`（`navigationStack`）
- **现象**：切换系统深/浅色模式时页面明显卡顿，且在非主页 Tab 时会直接重置回「主页」。
- **根因**：`MainActivity` 未声明 `android:configChanges="uiMode"`，叠加 `beyondViewportPageCount = 3` 导致整颗 Activity 与 4 个页面同步重建；`LocalCouiColors` 使用 `staticCompositionLocalOf` 会强制全树重组；`navigationStack` 未用 `rememberSaveable`。
- **修复**：Manifest 补齐 `android:configChanges="uiMode"` 原地切换主题；`LocalCouiColors` 改为 `compositionLocalOf` 并在 `SideEffect` 同步窗口底色；`navigationStack` 改为 `rememberSaveable(stateSaver = listSaver(...))`。

---

## 四、低优先级

### L1 重复导入生成多条引擎记录

- **状态**：✅ 已修复（`7fd2265`）
- **修复**：导入 id 固定为 `999001001L`（重复导入覆盖同一条）。
- **备注**：审计曾建议 `1700000000000L`，但该值恰在毫秒时间戳量级（2023-11 前后），与第三方模板常见的时间戳 id 撞车概率反而更高；`999001001L` 远离时间戳区间与常用小 id，更安全。

### L2 `text/plain` 正文为合法 JSON 对象 → 400

- **状态**：✅ 已修复（`16d4628`，复核后二次修复：显式增加 text/plain 分支，跳过 JSON 试探）
- **位置**：`TtsServerService.kt:457–471`（`handleTtsRequest`）
- **原描述**：Content-Type 细分后，`text/plain` 不再尝试 JSON 解析，`{"a":1}` 按纯文本朗读；仅 `application/json`（及缺失 / 未知类型保持旧行为兼容）走 JSON 试探。
- **复核发现**：实际 `when` 分支只显式处理了 `application/x-www-form-urlencoded` 与 `application/json`，**`text/plain` 仍落入 `else` 分支**，第 463 行依然执行 `if (trimmedBody.startsWith("{")) parseJsonObjectIntoParams()`，导致 `Content-Type: text/plain` + 正文 `{"a":1}` 仍因缺少 `text` 键返回 400。
- **建议方案**：显式增加 `requestContentType == "text/plain"` 分支（跳过 JSON 试探；若仍需兼容旧模板表单，则仅保留 `looksLikeFormBody` 启发式，否则直接 `params["text"] = trimmedBody`）。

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

### L13 `looksLikeFormBody` 对极短独立赋值句（`s=100`、`e=2.718`）仍误判

- **状态**：✅ 已修复（`e2f71ec`）
- **位置**：`TtsSynthesisHelper.kt:476–482`（`looksLikeFormBody`）
- **现象**：H2 修复后，`e=mc2`、`s=100，敏捷=80` 已正确识别为纯文本；但独立成段的纯数值/小数赋值（如正文整段只有 `s=100` 或 `e=2.718`）仍命中 `toFloatOrNull() != null` 或 `contains('.')`，被误判为表单导致 `text` 为空 400。
- **根因**：`text/plain` 或缺失 `Content-Type` 时走启发式，而合法单字母表单参数与极短赋值句在无 `&` 时结构相同。
- **建议方案**：属极罕见边界，若要彻底消除，可在启发式中要求 `body.contains('&')` 或排除 `text/plain`（需权衡旧版无 `Content-Type` 模板兼容）。

### L14 语言设置下拉与 `useDynamicColor` 无实际消费者

- **状态**：✅ 已修复（`16d4628`，隐藏无实际消费的语言下拉；DB 列保留）
- **位置**：`SettingsScreen.kt:75–77, 193–224`；`SettingsEntity.kt:17`
- **现象**：语言下拉仅含「简体中文」1 项，`settings.language` / `settings.country` 未在引擎或 UI 中被读取；`useDynamicColor` 在回退 COUI 后亦零引用（DB 列保留以防迁移成本）。
- **建议方案**：隐藏无意义的语言下拉入口（或补齐实际语言切换逻辑）；`useDynamicColor` 列保持不删。

### L15 `RulesScreen` 规则列表项内 O(G×R) 过滤与弃用 API

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`RulesScreen.kt:187, 285–293`
- **现象**：每个分组卡片在组合阶段都全量扫描 `rulesList`（未先 `remember { rulesList.groupBy { it.groupId } }`）；`GroupSortOrder.values()` 已在 Kotlin 1.9+ 弃用。
- **建议方案**：外层预分组缓存并改用 `GroupSortOrder.entries`。

### L16 `CrashHandler` 崩溃日志文件无限追加

- **状态**：✅ 已修复（`ee00f07`；本条最初由 `16d4628` 登记，复核发现未落地，由外部审计端补齐实现）
- **位置**：`CrashHandler.kt`（`saveCrashLogFile` / `trimCrashLogFile`）
- **现象**：`crash_logs.txt` 以追加模式写入，无大小上限或截断轮转，仅在清空全部日志时删除。
- **复核发现**（2027-01-01）：检查磁盘当前 `CrashHandler.kt:72–82`，仍直接执行 `FileWriter(file, true).use { ... }`，未包含 1MB 检查与尾部 256KB 轮转逻辑。
- **修复**：新增 `MAX_CRASH_LOG_BYTES = 1MB` 与 `KEEP_CRASH_LOG_BYTES = 256KB`；超过 1MB 时通过 `RandomAccessFile` 仅读取尾部 256KB（按换行对齐避免截断 UTF-8），写入截断提示头后覆写，再追加本次崩溃堆栈。

### L17 `SettingsScreen` WebDAV 输入框逐键 `.trim()`

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`SettingsScreen.kt:499, 508, 517, 527, 536`
- **现象**：`onValueChange` 中直接调用 `.trim()`，输入中途可能导致光标跳动且无法正常输入带空格内容。
- **建议方案**：改为仅在点击「测试连接」/「保存」时执行 `.trim()`。

### L18 `TextRuleProcessor` `$i` 链式替换与 `cachedSilenceWav` 可见性

- **状态**：✅ 已修复（`16d4628`）
- **位置**：`TextRuleProcessor.kt:89–93`；`TtsServerService.kt:86`
- **现象**：若 `$2` 捕获值中恰好含字面 `"$1"`，倒序 `replace` 会触发二次替换；`cachedSilenceWav` 缺 `@Volatile`（因生成结果确定，实际竞态良性）。
- **建议方案**：正则替换改为单次 `Regex("""\$(\d+)""").replace(...)`；`cachedSilenceWav` 加 `@Volatile`。

### L19 `SettingsScreen` 移除语言行后遗留多余分隔线

- **状态**：✅ 已修复（`ee00f07`）
- **位置**：`SettingsScreen.kt`（“通用”卡片内）
- **现象**：`L14` 移除“通用”卡片中的语言下拉行后，末尾的 `CouiHairlineDivider(insetStart = 16.dp)` 未同步删除，导致单行卡片底部多出一条细线。
- **修复**：移除该多余的 `CouiHairlineDivider(insetStart = 16.dp)`。

### L20 `TextRuleProcessor` / `RulesScreen` 热路径重复编译正则

- **状态**：✅ 已修复（`13f2b5b`）
- **位置**：`TextRuleProcessor.kt`（`CAPTURE_GROUP_REGEX`）；`RulesScreen.kt`（`GROUP_SPLIT_REGEX`）
- **现象**：规则替换与分组名拆分在循环/高频调用中重复创建 `Regex` 对象。
- **修复**：将 `CAPTURE_GROUP_REGEX` 与 `GROUP_SPLIT_REGEX` 提升为顶层/对象级复用常量。

### L21 `DashboardScreen` 语速输入小数点过滤与弹窗越界提示缺失

- **状态**：✅ 已修复（`13f2b5b`）
- **位置**：`DashboardScreen.kt`（语速 / 端口弹窗）
- **现象**：语速输入框未限制单个小数点；输入非法或越界语速/端口点确定时静默回退，无提示。
- **修复**：过滤仅保留首个 `.`；语速与端口格式无效或超出范围时通过 `Toast` 提示实际采用的数值。

### L22 `WebDavHelper.uploadFile` URL trim 与子目录创建缺失

- **状态**：✅ 已修复（`13f2b5b`）
- **位置**：`WebDavHelper.kt`（`createDirectory` / `uploadFile` / `downloadFile`）
- **现象**：上传前未统一对 `url` 执行 `trim()`；当 `fileName` 包含 `/` 子路径时仅创建 `dirName`，可能导致 PUT 404/409。
- **修复**：统一 `url.trim()`，并在 `uploadFile` 中合并 `dirName` 与 `fileName` 的父目录段一并调用 `createDirectory`。

### L23 `SettingsScreen` 开关语义清晰化

- **状态**：✅ 已修复（`13f2b5b`）
- **位置**：`SettingsScreen.kt`（`auto_start_server_switch`）
- **说明**：保留「后台」卡片中的「自动开启服务」开关及 `auto_start_server_switch` 标识（文案调整 ⑱）；原主页局域网地址开关已按用户决策在清理轮次 ⑪ 移除。

### L24 `CouiSwitch` 与 `CouiSwitchRow` 重复开关交互语义

- **状态**：✅ 已修复（`13f2b5b`）
- **位置**：`CouiComponents.kt`（`CouiSwitch` 的 `interactive` 参数）
- **现象**：`CouiSwitchRow` 整行与内部 `CouiSwitch` 同时具备 `Role.Switch` / `toggleable`，导致无障碍双焦点。
- **修复**：为 `CouiSwitch` 新增 `interactive: Boolean = true` 参数，在行级可切换容器中传入 `interactive = false`，保留单一无障碍开关语义。

### L25 字体令牌细微不一致

- **状态**：✅ 已修复（`ad679f2`；后续 `e070b37` 按 COUI 17 官方字阶统一重映射）
- **位置**：`CouiComponents.kt`（`CouiTextField` / `CouiSearchBar` / `CouiBentoMetricCard`）；`SettingsScreen.kt`（WebDAV「备份 / 恢复」按钮）；`ui/theme/Type.kt`
- **现象**：输入框与搜索栏硬编码 `15.sp`（且行高 `22.sp` vs `20.sp` 不一致）；WebDAV 操作按钮使用 `bodyLarge`（`15.sp`）而通用按钮使用 `labelLarge`（`14.sp`）；主页语速/端口右侧取值使用 `bodyLarge`（`15.sp`）而设置页行右侧取值使用 `bodySmall`（`13.sp`）。
- **修复**：初轮统一输入框与搜索栏复用 `bodyMedium`、WebDAV 按钮改 `labelLarge`、主页 `CouiBentoMetricCard` 右侧取值改 `bodySmall`；随后 `e070b37` 将 `Typography` 对齐 COUI 17 字阶（`bodyLarge` 16sp、`bodyMedium` 14sp、`bodySmall` 13sp、`labelLarge` 16sp Medium），`CouiTextField` 采用 `bodyLarge`（COUI body1 16sp）、`CouiActionButton` 采用 `labelLarge`（COUI button 16sp Medium）、`CouiSearchBar` 显式 15sp/17.4sp（COUI InputField 规范），全项目不再散落任意 `sp` 硬编码。

---

## 五、未处理待办（🕐）

### D1 history 逐条写入，无批量合并

- **建议方案**：`Channel` 缓冲 + 单写协程，每 300ms 或攒满 20 条批量 insert；CANCELLED 条目可降采样（Legado 预取消焦期间会产生大量记录）。
- **风险**：进程被杀时缓冲内日志丢失（可接受，日志非关键数据）。

### D2 WebDAV 密码明文存储

- **现状**：`settings.webdavPassword` 明文存 Room；`allowBackup=true` 会随系统备份导出。（公共目录 `Download/TTS/tts_backup.json` 与云端 `webdav_config.json` 明文导出问题已单独升级登记为 **H7**。）
- **处置更新**（2027-01-02）：H7 已按用户决策关闭（备份内容非敏感），本条降为低关注度的长期改进项，仅在引入 Keystore 加密等方案时一并处理。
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

- **状态**：✅ 已修复（`e2f71ec`）：新增 `appliedRate` / `appliedPitch` 缓存，仅在值变化时调用；引擎重建 / 切换时随 `appliedLanguage` 一并重置。
- **原登记**：`setSpeechRate` / `setPitch` 每句调用（`setLanguage` 已缓存）。可仿照 `appliedLanguage` 缓存（仅在值变化时设置），但速率变化频率高、缓存收益有限；引擎重建时需同步重置。

### D8 构建配置模板残留

- **状态**：🕐 未处理（建议单独清理轮次处理，不影响运行期行为）
- **位置**：`app/build.gradle.kts`；`gradle/libs.versions.toml`；`.env.example`
- **现状**：
  1. `secrets` 插件 + `.env.example`（`GEMINI_API_KEY`）为 AI Studio 模板残留，全项目零 `BuildConfig` / `.env` 消费；
  2. `google-services` 插件无 `google-services.json`（仅靠 `MissingGoogleServicesStrategy.WARN` 通过），无 Firebase 依赖启用；
  3. `dependencies` 中保留大量注释掉的依赖行（作者注释说明为方便后续恢复），`libs.versions.toml` 中对应 20+ 条目零引用（firebase / camera / coil / retrofit / moshi / datastore 等）；
  4. `androidTestImplementation` 4 条依赖但 `app/src/androidTest` 目录不存在。
- **建议方案**：确认不再使用 AI/Firebase 模板后，移除 `secrets` / `google-services` 插件与 `.env.example`；删除未引用 catalog 条目与注释依赖；无仪器测试时移除 `androidTestImplementation` 块。需验证 release 构建与签名流程。

### D9 `LogsScreen` 旧状态分支无写入方

- **状态**：🕐 未处理（决策：保留，兼容历史日志）
- **位置**：`LogsScreen.kt:172,178,185,193-194`
- **现状**：`PARTIAL_SUCCESS` / `SENTENCE_FAILED` 自 `f85cbb8`（移除逐句切分）后已无任何写入方，当前服务端仅写入 `SUCCESS` / `FAILED` / `CANCELLED` / `CRASH`。
- **保留原因**：升级用户 Room `history` 表中可能仍存有旧版本写入的这两类状态，移除后会被兜底渲染为红色「失败」，保留可正确显示为「部分成功 / 跳过」。
- **若未来要改**：可在历史表迁移或裁剪策略中统一归一化旧状态后再删除分支。

### L26 遗漏无用代码清理（2027-01-02）

- **状态**：✅ 已修复（`915e5b2`；`:app:testDebugUnitTest` 通过）
- **清理内容**：
  1. `TextRuleProcessor.process`：移除带 `@Suppress("UNUSED_PARAMETER")` 的零调用 `context: Context? = null` 参数及 `Context` 导入；
  2. `TtsEngineController.handleSynthesizeFailure`：移除恒为 `null` 的 `tempFile` 参数及对应的死删除分支（临时文件清理已由 `performSingleSynthesis` 的 `finally` 统一负责）；
  3. `CouiColorPalette.onErrorContainer`：零引用字段，从调色板数据类及明/暗两套实例移除（`CouiOnErrorContainer*` 色值仍被 Material `ColorScheme` 使用，保留）；
  4. `CouiComponents` 零调用参数与死分支：`CouiLargeHeader.subtitle`、`CouiCard.border`、`CouiRow.leadingIcon/leadingTint/minHeight/trailingContent`、`CouiSwitchRow.leadingContent`、`CouiSwitch.enabled`、`CouiIconButton.containerColor`、`CouiTextField.containerModifier/leadingIcon/shape/containerColor`、`CouiBentoActionCard.isPrimary`（调用方恒传 `false`，同步移除 `DashboardScreen` 两处 `isPrimary = false`）；默认视觉参数（72dp/44dp/12dp 圆角/surface 底色等）保持不变。

### L27 「朗读测试」输入框（`InputView`）缺少边框

- **状态**：✅ 已修复（`c0061cb`）
- **位置**：`CouiComponents.kt`（`CouiTextField` `CouiTextFieldStyle.InputView` 分支）
- **现象**：主页「朗读测试」卡片内的输入框与外层 `CouiCard` 同为 `colors.surface` 且无边框，视觉边界不明显。
- **修复**：为 `InputView` 容器增加圆角边框（默认 `1.dp` `colors.cardBorder`，聚焦 `1.25.dp` `colors.primary`，错误 `1.25.dp` `colors.error`，带 150ms 过渡动画）。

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
| 外部审计 ④ | 2027-01-01 | 读取并核对 `ISSUES.md` 与实际代码（登记 L2 未生效、L13） | — |
| 全量自检 ⑤ | 2027-01-01 | 深审 `data/` / `util/` / `ui/` / `TtsPreviewPlayer`（登记 H7、M10–M14、L14–L18） | — |
| 批量修复 ⑥ | 2027-01-02 | 修复 M10–M14、L2、L13–L18、D7（测试通过） | `16d4628` / `e2f71ec` |
| 外部审计 ⑦ | 2027-01-02 | 复核 ⑥：纠正 L16 虚假登记并补齐落地实现；登记 M15（看门狗误截断）、L19（遗留分隔线）并修复 | `ee00f07` |
| 复核验证 ⑦ | 2027-01-01 | 核对 `16d4628` / `e2f71ec` 修复代码与 `ISSUES.md` 一致性（构建与定向单测通过；发现 L16 未落盘、新增 M15/L19） | — |
| 修复 ⑧ | 2027-01-01 | 修复 M15（取消看门狗）、L16（1MB/256KB 轮转）、L19（移除多余分隔线），构建与单测通过 | `ee00f07` |
| 全量自检 ⑨ | 2027-01-01 | 深审其余文件，登记 M16、L20–L24 | — |
| 修复 ⑩ | 2027-01-01 | 修复 M16、L20–L24，并移除日志页空状态小字提示「开启服务后的请求与状态将在此显示」（构建与单测通过） | `13f2b5b` |
| 清理 ⑪ | 2027-01-01 | 按用户决策移除局域网地址相关代码/UI 及 `ACCESS_NETWORK_STATE`；主页服务开关/配置/转发卡片高度统一设为 `80.dp`（构建通过） | `13f2b5b` |
| 复核 ⑫ | 2027-01-01 | 核对本地代码与上述全部改动一致（代码零丢失）；发现 `ISSUES.md` 被外部覆盖回 `ee00f07`，补录 M16、L20–L24、H5 说明及轮次 ⑨–⑪ | — |
| 样式调整 ⑬ | 2027-01-01 | `CouiRow` / `CouiSwitchRow` 默认最小高度与设置页 WebDAV 备份/恢复行高度统一调整为 `70.dp`（主页显式 `80.dp` 保持不变） | `f837975` |
| 修复 ⑭ | 2027-01-01 | 修复 M17（页面滑动与底部导航栏实时联动，消除松手回弹与选中态迟滞） | `ad679f2` |
| 修复 ⑮ | 2027-01-01 | 修复 L25（统一输入框/搜索栏/按钮/右侧数值字体令牌） | `ad679f2` |
| 清理 ⑯ | 2027-01-02 | 清理遗漏无用代码（L26：死参数、零引用调色板字段、Coui 组件零调用参数与死分支）；登记 D8/D9 | `915e5b2` |
| 修复 ⑰ | 2027-01-01 | 修复 M18（补 `configChanges="uiMode"`、`compositionLocalOf`、窗口底色同步、`navigationStack` 持久化）与 L27（朗读测试输入框加圆角边框与聚焦态动画） | `c0061cb` |
| 文案调整 ⑱ | 2027-01-01 | 设置页「启动时自动开启服务」精简为「自动开启服务」（行为与 testTag 不变） | `c0061cb` |
| 文案调整 ⑲ | 2027-01-01 | 设置页「忽略电池优化」改为「允许后台运行」（行为与 testTag 不变） | `c0061cb` |
| 样式对齐 ⑳ | 2027-01-02 | `e070b37` 将字体/色值/组件尺寸对齐 COUI 17（ColorOS 17）官方规范并刷新 Roborazzi 截图；`9ced39d` 修复 CI Release Notes UTF-8 中文；`e2a7d29` CI 移除公开 fallback keystore | `e070b37` / `9ced39d` / `e2a7d29` |
| 台账回填 ㉑ | 2027-01-02 | 核对代码与台账一致性：回填全部「待提交」条目至真实提交哈希，修正 M7 残留描述与 L25 字体令牌说明 | 待提交 |

---

## 八、批量修复记录（2027-01-02，提交 `16d4628` / `e2f71ec`）

- **M10**：互换 `TIME_ASC` / `TIME_DESC` 排序方向。
- **M11**：新增 `user_cleared_rules` SharedPreferences 标记，`clearAllRules` 置位、`init` 检查跳过自动回填。
- **M12**：试听增加 5 秒初始化看门狗；空包名回退系统默认引擎；语言按文本是否含汉字选择。
- **M13**：WebDAV 弹窗草稿改为打开时初始化（`LaunchedEffect(showWebdavConfigDialog)`）；备份 / 恢复按钮互斥禁用。
- **M14**：日志底部信息框按状态区分样式与标题（静音兜底 / 已中断 / 异常）。
- **L2**：显式 `text/plain` 分支跳过 JSON 试探。
- **L13**：单字母键（除 `t`）额外要求正文含 `&` 分隔符，独立短赋值句视为正文。
- **L14**：移除单选项语言下拉及 `LanguageOption` 数据类。
- **L15**：`rulesByGroup` 预分组缓存消除 O(G×R)；`values()` → `entries`。
- **L16**：崩溃日志超 1MB 时保留尾部 256KB 再追加。
- **L17**：输入框不再逐键 trim，改在测试 / 保存时 trim。
- **L18**：`$N` 改单遍正则替换；`cachedSilenceWav` 加 `@Volatile`。
- **D7**：新增 `appliedRate` / `appliedPitch` 缓存，减少逐句 IPC。
