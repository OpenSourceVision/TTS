package com.example

import com.example.data.RuleBackupRepository
import com.example.data.RuleEntity
import com.example.data.TextRuleProcessor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TextRuleProcessorAndBackupTest {

    @Test
    fun textRuleProcessor_appliesLiteralFastPathLongestFirstAndRegexGroups() {
        val rules = listOf(
            RuleEntity(id = 1, groupId = 1, target = "重", replacement = "虫", matchWord = "", isEnabled = true),
            RuleEntity(id = 2, groupId = 1, target = "重要", replacement = "众要", matchWord = "", isEnabled = true),
            RuleEntity(id = 3, groupId = 1, target = "禁用词", replacement = "X", matchWord = "", isEnabled = false),
            RuleEntity(id = 4, groupId = 1, target = "第(\\d+)章", replacement = "第$1回", matchWord = "", isEnabled = true),
            RuleEntity(id = 5, groupId = 1, target = "[invalid(", replacement = "bad", matchWord = "", isEnabled = true)
        )

        val compiled = TextRuleProcessor.compileRules(rules)
        val result = TextRuleProcessor.applyRules("第3章 重要的一重禁用词", compiled)

        assertEquals("第3回 众要的一虫禁用词", result.processedText)
        assertEquals(3, result.hits.size)
        assertEquals("第(\\d+)章", result.hits[0].ruleTarget)
        assertEquals("重要", result.hits[1].ruleTarget)
        assertEquals("重", result.hits[2].ruleTarget)
    }

    @Test
    fun parseRulesArray_validatesAndRejectsEmptyOrMalformedBackups() {
        assertNull(RuleBackupRepository.parseRulesArray(""))
        assertNull(RuleBackupRepository.parseRulesArray("[]"))
        assertNull(RuleBackupRepository.parseRulesArray("""[{"groupName":"缺少规则字段的错误","rules":[{"target":"a"}]}]"""))

        val validJson = """
            [
              {
                "groupName": "重-虫",
                "groupReplacement": "",
                "rules": [
                  {"target": "一重", "replacement": "一虫", "isEnabled": true}
                ]
              }
            ]
        """.trimIndent()
        val parsed = RuleBackupRepository.parseRulesArray(validJson)
        assertNotNull(parsed)
        assertEquals(1, parsed!!.size)
        assertEquals("重-虫", parsed[0].first.name)
        assertEquals("一重", parsed[0].second[0].target)
        assertEquals("一虫", parsed[0].second[0].replacement)
    }
}
