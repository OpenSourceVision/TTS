package com.example.data

import java.util.concurrent.ConcurrentHashMap

object RuleCache {
    private const val MAX_ENTRIES = 1000

    // LRU 淘汰：满了只移除最久未命中的条目，而不是整表清空（整表清空会瞬时击穿全部缓存）
    private val cache = object : LinkedHashMap<String, RuleProcessResult>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, RuleProcessResult>): Boolean {
            return size > MAX_ENTRIES
        }
    }

    fun get(key: String): RuleProcessResult? = synchronized(cache) { cache[key] }

    fun put(key: String, value: RuleProcessResult) {
        synchronized(cache) { cache[key] = value }
    }

    fun clear() {
        synchronized(cache) { cache.clear() }
        RulePatternCache.clear()
        TextRuleProcessor.invalidateSnapshot()
    }
}

object RulePatternCache {
    private val cache = ConcurrentHashMap<String, java.util.regex.Pattern>()

    fun getOrCompile(regexStr: String): java.util.regex.Pattern {
        return cache.getOrPut(regexStr) {
            java.util.regex.Pattern.compile(regexStr)
        }
    }

    fun clear() {
        cache.clear()
    }
}
