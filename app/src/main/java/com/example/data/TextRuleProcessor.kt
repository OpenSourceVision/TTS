package com.example.data

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

data class RuleProcessResult(
    val processedText: String,
    val hits: List<RuleHit>
)

data class RuleHit(
    val ruleTarget: String,
    val replacement: String
)

internal data class CompiledRule(
    val target: String,
    val replacement: String,
    val literalOnly: Boolean,
    val regex: Regex?
)

object TextRuleProcessor {
    private val REGEX_META_CHARS = charArrayOf(
        '\\', '^', '$', '.', '|', '?', '*', '+', '(', ')', '[', ']', '{', '}'
    )
    private val CAPTURE_GROUP_REGEX = Regex("\\$(\\d+)")

    @Volatile
    private var snapshot: List<CompiledRule>? = null
    private val snapshotVersion = AtomicLong(0L)
    private val snapshotMutex = Mutex()

    fun invalidateSnapshot() {
        snapshotVersion.incrementAndGet()
        snapshot = null
    }

    internal fun compileRules(rules: List<RuleEntity>): List<CompiledRule> {
        // 按规则 target 长度降序排序（稳定排序），优先匹配更具体的长字符串，避免短规则提前拦截长规则匹配
        return rules
            .asSequence()
            .filter { it.isEnabled && it.target.isNotEmpty() }
            .sortedByDescending { it.target.length }
            .mapNotNull { rule ->
                val isLiteral = rule.target.none { it in REGEX_META_CHARS }
                if (isLiteral) {
                    CompiledRule(
                        target = rule.target,
                        replacement = rule.replacement,
                        literalOnly = true,
                        regex = null
                    )
                } else {
                    try {
                        val compiled = RulePatternCache.getOrCompile(rule.target).toRegex()
                        CompiledRule(
                            target = rule.target,
                            replacement = rule.replacement,
                            literalOnly = false,
                            regex = compiled
                        )
                    } catch (_: Exception) {
                        null
                    }
                }
            }
            .toList()
    }

    internal fun applyRules(originalText: String, rules: List<CompiledRule>): RuleProcessResult {
        var processed = originalText
        val hits = mutableListOf<RuleHit>()

        for (rule in rules) {
            if (rule.literalOnly) {
                if (processed.contains(rule.target)) {
                    processed = processed.replace(rule.target, rule.replacement)
                    hits.add(RuleHit(rule.target, rule.replacement))
                }
            } else {
                val regex = rule.regex ?: continue
                try {
                        var hit = false
                        val replaced = regex.replace(processed) { matchResult ->
                            hit = true
                            var res = rule.replacement
                            if (res.contains('$')) {
                                // 单遍替换 $N，避免捕获值中含字面 "$1" 时的链式误替换
                                res = CAPTURE_GROUP_REGEX.replace(res) { m ->
                                    val idx = m.groupValues[1].toIntOrNull()
                                    if (idx != null && idx < matchResult.groupValues.size) {
                                        matchResult.groupValues[idx]
                                    } else {
                                        m.value
                                    }
                                }
                            }
                            res
                    }
                    if (hit) {
                        hits.add(RuleHit(rule.target, rule.replacement))
                        processed = replaced
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }

        return RuleProcessResult(processedText = processed, hits = hits)
    }

    private suspend fun getOrLoadSnapshot(appDao: AppDao): List<CompiledRule> {
        snapshot?.let { return it }
        return snapshotMutex.withLock {
            snapshot?.let { return@withLock it }
            val loadVersion = snapshotVersion.get()
            val loaded = compileRules(appDao.getAllRules())
            if (snapshotVersion.get() == loadVersion) {
                snapshot = loaded
            }
            loaded
        }
    }

    suspend fun process(originalText: String, appDao: AppDao, @Suppress("UNUSED_PARAMETER") context: Context? = null): RuleProcessResult {
        RuleCache.get(originalText)?.let { return it }

        val result = try {
            val rules = getOrLoadSnapshot(appDao)
            applyRules(originalText, rules)
        } catch (e: Exception) {
            e.printStackTrace()
            RuleProcessResult(processedText = originalText, hits = emptyList())
        }

        RuleCache.put(originalText, result)
        return result
    }
}
