package com.example

import com.example.service.TtsSynthesisHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class TtsSynthesisHelperTest {

    private fun buildPcmWav(
        sampleRate: Int,
        pcmData: ByteArray,
        declaredDataSize: Int = pcmData.size,
        channels: Int = 1
    ): ByteArray {
        val bitsPerSample = 16
        val blockAlign = channels * (bitsPerSample / 8)
        val byteRate = sampleRate * blockAlign
        val buf = ByteBuffer.allocate(44 + pcmData.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put("RIFF".toByteArray(Charsets.US_ASCII))
        buf.putInt(36 + declaredDataSize)
        buf.put("WAVE".toByteArray(Charsets.US_ASCII))
        buf.put("fmt ".toByteArray(Charsets.US_ASCII))
        buf.putInt(16)
        buf.putShort(1.toShort())
        buf.putShort(channels.toShort())
        buf.putInt(sampleRate)
        buf.putInt(byteRate)
        buf.putShort(blockAlign.toShort())
        buf.putShort(bitsPerSample.toShort())
        buf.put("data".toByteArray(Charsets.US_ASCII))
        buf.putInt(declaredDataSize)
        buf.put(pcmData)
        return buf.array()
    }

    @Test
    fun isValidWav_rejectsUnfinalizedOrTruncatedFiles() {
        val headerOnly = buildPcmWav(16000, ByteArray(0))
        assertFalse(TtsSynthesisHelper.isValidWav(headerOnly))

        val zeroDeclaredSize = buildPcmWav(16000, ByteArray(320), declaredDataSize = 0)
        assertFalse(TtsSynthesisHelper.isValidWav(zeroDeclaredSize))

        val truncatedPayload = buildPcmWav(16000, ByteArray(100), declaredDataSize = 640)
        assertFalse(TtsSynthesisHelper.isValidWav(truncatedPayload))

        val valid = buildPcmWav(16000, ByteArray(320) { 1 })
        assertTrue(TtsSynthesisHelper.isValidWav(valid))
    }

    @Test
    fun mergeWavChunks_combinesPcmPayloadsAndResamples() {
        val wav1 = buildPcmWav(16000, byteArrayOf(1, 2, 3, 4))
        val wav2 = buildPcmWav(16000, byteArrayOf(5, 6, 7, 8))
        val merged = TtsSynthesisHelper.mergeWavChunks(listOf(wav1, wav2))
        assertNotNull(merged)
        val info = TtsSynthesisHelper.parseWavInfo(merged!!)
        assertNotNull(info)
        assertEquals(8, info!!.dataSize)
        assertEquals(16000, info.sampleRate)
        assertEquals(listOf<Byte>(1, 2, 3, 4, 5, 6, 7, 8), merged.drop(info.dataOffset))

        // Different sample rates still merge cleanly without failing
        val wavOtherRate = buildPcmWav(8000, ByteArray(160))
        val mergedResampled = TtsSynthesisHelper.mergeWavChunks(listOf(wav1, wavOtherRate))
        assertNotNull(mergedResampled)
        assertTrue(TtsSynthesisHelper.isValidWav(mergedResampled!!))
    }

    @Test
    fun splitTextForSynthesis_splitsLongParagraphSafely() {
        val shortText = "这是一句短话。"
        assertEquals(listOf(shortText), TtsSynthesisHelper.splitTextForSynthesis(shortText, 200))

        val sentence = "夜色渐深，山风呼啸而过，树影在窗前摇曳不停。"
        val longParagraph = buildString {
            repeat(15) { append(sentence) }
        }
        val chunks = TtsSynthesisHelper.splitTextForSynthesis(longParagraph, 200)
        assertTrue(chunks.size >= 2)
        assertTrue(chunks.all { it.length <= 200 })
        assertTrue(chunks.all { TtsSynthesisHelper.isSpeakableText(it) })
        assertEquals(longParagraph, chunks.joinToString(""))
    }

    @Test
    fun parseQueryParams_preservesUnencodedAmpersandInsideText() {
        val parsed = TtsSynthesisHelper.parseQueryParams("text=Tom & Jerry & Friends&rate=1.25&pitch=1.0")
        assertEquals("Tom & Jerry & Friends", parsed["text"])
        assertEquals("1.25", parsed["rate"])
        assertEquals("1.0", parsed["pitch"])
    }

    @Test
    fun decodeIfStillUrlEncoded_recoversDoubleEncodedTitleWithoutTouchingNormalText() {
        assertEquals(
            "第365章  逃走了",
            TtsSynthesisHelper.decodeIfStillUrlEncoded("%E7%AC%AC365%E7%AB%A0++%E9%80%83%E8%B5%B0%E4%BA%86")
        )
        assertEquals("Chapter 1", TtsSynthesisHelper.decodeIfStillUrlEncoded("Chapter%201"))
        assertEquals("准确率99%以上", TtsSynthesisHelper.decodeIfStillUrlEncoded("准确率99%以上"))
        assertEquals("完成率100%20天", TtsSynthesisHelper.decodeIfStillUrlEncoded("完成率100%20天"))
        assertEquals("1+1=2", TtsSynthesisHelper.decodeIfStillUrlEncoded("1+1=2"))
    }

    @Test
    fun cleanAndSanitizeText_normalizesInteriorFullWidthSpaces() {
        assertEquals(
            "第一段 第二段",
            TtsSynthesisHelper.cleanAndSanitizeText("\u200B\u3000第一段\u3000\u3000第二段\uFEFF\u3000")
        )
        assertEquals(
            "A B C\nD E",
            TtsSynthesisHelper.cleanAndSanitizeText("A\u00A0B\u2002\u2003C\r\nD\u202F\u205FE")
        )
        assertEquals(
            "Hello\nWorld",
            TtsSynthesisHelper.cleanAndSanitizeText("Hello\rWorld")
        )
    }

    @Test
    fun normalizeRate_mapsLegadoSpeakSpeedTimesTenAndPercentForms() {
        // Legado {{speakSpeed}} = 语速倍率 × 10（滑杆 0.5x–5.0x → 5–50）
        assertEquals(0.5f, TtsSynthesisHelper.normalizeRate(5f))
        assertEquals(1.0f, TtsSynthesisHelper.normalizeRate(10f))
        assertEquals(2.0f, TtsSynthesisHelper.normalizeRate(20f))
        assertEquals(4.5f, TtsSynthesisHelper.normalizeRate(45f))
        assertEquals(5.0f, TtsSynthesisHelper.normalizeRate(50f))

        // 直接倍率
        assertEquals(1.5f, TtsSynthesisHelper.normalizeRate(1.5f))
        assertEquals(4.0f, TtsSynthesisHelper.normalizeRate(4.0f))

        // 百分比形式
        assertEquals(1.0f, TtsSynthesisHelper.normalizeRate(100f))
        assertEquals(3.0f, TtsSynthesisHelper.normalizeRate(300f))

        // 非法输入回落 1.0x
        assertEquals(1.0f, TtsSynthesisHelper.normalizeRate(0f))
        assertEquals(1.0f, TtsSynthesisHelper.normalizeRate(-1f))
    }

    @Test
    fun parseQueryParams_decodesLegadoSpacesAndEncodedPlus() {
        val chinese = TtsSynthesisHelper.parseQueryParams(
            "text=%E7%AC%AC365%E7%AB%A0+%E9%80%83%E8%B5%B0%E4%BA%86",
            preservePlus = false
        )
        assertEquals("第365章 逃走了", chinese["text"])

        val ascii = TtsSynthesisHelper.parseQueryParams(
            "text=Hello+world&rate=1.2",
            preservePlus = false
        )
        assertEquals("Hello world", ascii["text"])
        assertEquals("1.2", ascii["rate"])

        val math = TtsSynthesisHelper.parseQueryParams(
            "text=1+%2B+2+%3D+3",
            preservePlus = false
        )
        assertEquals("1 + 2 = 3", math["text"])
    }

    @Test
    fun looksLikeFormBody_distinguishesPlainTextWithEquals() {
        assertTrue(TtsSynthesisHelper.looksLikeFormBody("text=你好"))
        assertTrue(TtsSynthesisHelper.looksLikeFormBody("rate=1.2&text=你好"))
        assertFalse(TtsSynthesisHelper.looksLikeFormBody("1+1=2"))
        assertFalse(TtsSynthesisHelper.looksLikeFormBody("力量=100，敏捷=80"))
        // 单字母键需通过值形态校验，防止正文撞车（e=mc2、s=100，敏捷=80）
        assertFalse(TtsSynthesisHelper.looksLikeFormBody("e=mc2，s=100"))
        assertFalse(TtsSynthesisHelper.looksLikeFormBody("s=100，敏捷=80"))
        // 单字母键还需多参数（含 &），独立成段的 "e=..." / "s=..." 视为正文
        assertFalse(TtsSynthesisHelper.looksLikeFormBody("e=com.demo.tts"))
        assertFalse(TtsSynthesisHelper.looksLikeFormBody("s=100"))
        assertTrue(TtsSynthesisHelper.looksLikeFormBody("e=com.demo.tts&text=你好"))
        assertTrue(TtsSynthesisHelper.looksLikeFormBody("s=100&t=第365章"))
        assertTrue(TtsSynthesisHelper.looksLikeFormBody("t=任意中文正文"))
    }

    @Test
    fun parseQueryParams_preservePlusAndIgnoreNonNumericSingleLetterKeys() {
        val parsed = TtsSynthesisHelper.parseQueryParams(
            "text=A+B&s=abc&r=xyz&rate=1.5&pitch=1.1",
            preservePlus = true
        )
        assertEquals("A+B&s=abc&r=xyz", parsed["text"])
        assertEquals("1.5", parsed["rate"])
        assertEquals("1.1", parsed["pitch"])

        val shortParams = TtsSynthesisHelper.parseQueryParams(
            "t=你好&r=1.2&p=0.9&e=com.demo.tts",
            preservePlus = true
        )
        assertEquals("你好", shortParams["t"])
        assertEquals("1.2", shortParams["r"])
        assertEquals("0.9", shortParams["p"])
        assertEquals("com.demo.tts", shortParams["e"])
    }

    @Test
    fun mergeWavChunks_mergesMonoAndStereo16BitPcm() {
        val monoWav = buildPcmWav(16000, ByteArray(8) { 10 }, channels = 1)
        val stereoWav = buildPcmWav(16000, ByteArray(16) { 20 }, channels = 2)
        val merged = TtsSynthesisHelper.mergeWavChunks(listOf(monoWav, stereoWav))
        assertNotNull(merged)
        assertTrue(TtsSynthesisHelper.isValidWav(merged!!))
        val info = TtsSynthesisHelper.parseWavInfo(merged)
        assertNotNull(info)
        assertEquals(1, info!!.numChannels)
        assertEquals(16, info.dataSize)
    }
}
