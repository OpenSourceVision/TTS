package com.example.service

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Owns the single-channel Android TextToSpeech engine, serialization mutex,
 * fallback cooldown, per-utterance timeout/cancellation cleanup, retry with
 * finer chunking, and automatic engine recovery after 3 consecutive failures.
 */
class TtsEngineController(
    private val context: Context,
    private val cacheDir: File,
    private val silenceWavProvider: () -> ByteArray
) {
    private var activeTts: TextToSpeech? = null
    private var activeEnginePackage: String? = null
    private var requestedEnginePackage: String? = null
    private var appliedLanguage: Locale? = null
    private var appliedRate: Float? = null
    private var appliedPitch: Float? = null
    private var fallbackRetryAfterMs: Long = 0L

    private val utteranceSeq = AtomicLong(0L)
    private val consecutiveFailureCount = AtomicInteger(0)
    private val synthesisMutex = Mutex()
    private val pendingUtterances = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    companion object {
        private const val TAG = "TtsEngineController"
        private const val PER_UTTERANCE_TIMEOUT_MS = 10_000L
        private const val QUEUE_WAIT_TIMEOUT_MS = 60_000L
        private const val EXECUTION_TIMEOUT_MS = 60_000L
        private const val MAX_EXECUTION_TIMEOUT_MS = 180_000L
        private const val RESET_RETRY_OVERHEAD_MS = 5_000L
        private const val MAX_CHUNK_LENGTH = 200
        private const val FALLBACK_RETRY_COOLDOWN_MS = 60_000L
    }

    private data class SingleAttemptResult(
        val wavBytes: ByteArray?,
        val error: String?,
        val timedOut: Boolean = false
    )

    suspend fun synthesizeSerialized(
        text: String,
        rate: Float,
        pitch: Float,
        enginePackage: String
    ): Pair<ByteArray?, String?> {
        // 锁外完成纯文本切分，避免空/纯标点文本占用排队锁，也避免重复切分
        val chunks = TtsSynthesisHelper.splitTextForSynthesis(text, maxChunkLength = MAX_CHUNK_LENGTH)
        if (chunks.isEmpty()) {
            return Pair(silenceWavProvider(), null)
        }

        // 将排队等待锁超时与实际合成超时分开计算；使用 locked 标志避免超时取消竞态导致未释放锁
        var locked = false
        return try {
            val acquired = withTimeoutOrNull(QUEUE_WAIT_TIMEOUT_MS) {
                synthesisMutex.lock()
                locked = true
                true
            } ?: false

            if (!acquired) {
                Pair(null, "Server synthesis queue wait timeout (60s)")
            } else {
                val executionTimeoutMs = computeExecutionTimeoutMs(chunks.size)
                withTimeoutOrNull(executionTimeoutMs) {
                    synthesizeText(chunks, rate, pitch, enginePackage)
                } ?: Pair(null, "Server synthesis execution timeout (${executionTimeoutMs / 1000}s)")
            }
        } finally {
            if (locked) {
                synthesisMutex.unlock()
            }
        }
    }

    /**
     * 多 chunk 合成的总预算随 chunk 数线性放大，防止长文本在固定 60s 内中途超时，
     * 同时将上限收紧为 3 分钟，避免异常长段落长期独占单通道合成锁导致后续队列全部饿死。
     */
    private fun computeExecutionTimeoutMs(chunkCount: Int): Long {
        val safeChunkCount = chunkCount.coerceAtLeast(1)
        val budget = (safeChunkCount * 2 + 1) * PER_UTTERANCE_TIMEOUT_MS + RESET_RETRY_OVERHEAD_MS
        return budget.coerceAtLeast(EXECUTION_TIMEOUT_MS).coerceAtMost(MAX_EXECUTION_TIMEOUT_MS)
    }

    fun shutdown() {
        try {
            activeTts?.shutdown()
        } catch (_: Throwable) {
        }
        activeTts = null
        activeEnginePackage = null
        requestedEnginePackage = null
        appliedLanguage = null
        appliedRate = null
        appliedPitch = null
        fallbackRetryAfterMs = 0L
        pendingUtterances.values.forEach { it.complete(false) }
        pendingUtterances.clear()
    }

    private fun setupTtsListener(tts: TextToSpeech) {
        try {
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String) {}

                override fun onDone(id: String) {
                    // 严格按 utteranceId 精确匹配，避免超时或被取消的旧请求回调误唤醒后续请求
                    pendingUtterances.remove(id)?.complete(true)
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    if (utteranceId != null) {
                        pendingUtterances.remove(utteranceId)?.complete(false)
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onError(id: String) {
                    pendingUtterances.remove(id)?.complete(false)
                }

                override fun onError(id: String, errorCode: Int) {
                    pendingUtterances.remove(id)?.complete(false)
                }
            })
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    private suspend fun handleSynthesizeFailure(
        tempFile: File?,
        errorMsg: String,
        targetEnginePackage: String
    ): Pair<Boolean, String> {
        if (tempFile != null && tempFile.exists()) {
            try { tempFile.delete() } catch (_: Throwable) {}
        }

        val failures = consecutiveFailureCount.incrementAndGet()
        var finalErrorMsg = errorMsg
        var didReset = false

        if (failures >= 3) {
            val currentPkg = targetEnginePackage.ifBlank { requestedEnginePackage ?: activeEnginePackage ?: "" }
            withContext(Dispatchers.Main) {
                try {
                    activeTts?.shutdown()
                } catch (e: Throwable) {
                    e.printStackTrace()
                }
                activeTts = null
                activeEnginePackage = null
                requestedEnginePackage = null
                fallbackRetryAfterMs = 0L

                // 立即尝试重新构建 TTS 实例，避免后续排队请求遇到 null 而触发连续跳段
                if (currentPkg.isNotBlank()) {
                    try {
                        getTtsInstance(currentPkg)
                    } catch (e: Throwable) {
                        e.printStackTrace()
                    }
                }
            }
            consecutiveFailureCount.set(0)
            didReset = true
            finalErrorMsg += " [检测到引擎连续 3 次合成失败，已自动重置并重新构建 TTS 引擎实例]"
            Log.w(TAG, finalErrorMsg)
        }

        return Pair(didReset, finalErrorMsg)
    }

    private suspend fun synthesizeChunkWithRetry(
        chunk: String,
        rate: Float,
        pitch: Float,
        enginePackage: String
    ): Pair<ByteArray?, String?> {
        val first = performSingleSynthesis(chunk, rate, pitch, enginePackage)
        if (first.wavBytes != null && TtsSynthesisHelper.isValidWav(first.wavBytes)) {
            return Pair(first.wavBytes, null)
        }

        delay(if (first.timedOut) 500 else 250)
        if (first.timedOut && chunk.length > 80) {
            val smallerLen = (chunk.length / 2).coerceIn(40, 80)
            val subChunks = TtsSynthesisHelper.splitTextForSynthesis(chunk, maxChunkLength = smallerLen)
            if (subChunks.size > 1) {
                val subWavs = mutableListOf<ByteArray>()
                var subError: String? = null
                var allOk = true
                for (sub in subChunks) {
                    val subRes = performSingleSynthesis(sub, rate, pitch, enginePackage)
                    if (subRes.wavBytes != null && TtsSynthesisHelper.isValidWav(subRes.wavBytes)) {
                        subWavs.add(subRes.wavBytes)
                    } else {
                        subError = subRes.error
                        allOk = false
                        break
                    }
                }
                if (allOk) {
                    val mergedSub = TtsSynthesisHelper.mergeWavChunks(subWavs)
                    if (mergedSub != null && TtsSynthesisHelper.isValidWav(mergedSub)) {
                        return Pair(mergedSub, null)
                    }
                }
                return Pair(null, subError ?: first.error)
            }
        }

        val second = performSingleSynthesis(chunk, rate, pitch, enginePackage)
        if (second.wavBytes != null && TtsSynthesisHelper.isValidWav(second.wavBytes)) {
            return Pair(second.wavBytes, null)
        }
        return Pair(null, second.error ?: first.error)
    }

    private suspend fun synthesizeText(
        chunks: List<String>,
        rate: Float,
        pitch: Float,
        enginePackage: String
    ): Pair<ByteArray?, String?> {
        if (chunks.isEmpty()) {
            return Pair(silenceWavProvider(), null)
        }

        val chunkWavs = mutableListOf<ByteArray>()
        var hasResetAndRetried = false
        for (chunk in chunks) {
            currentCoroutineContext().ensureActive()
            var (synthesizedChunk, lastError) = synthesizeChunkWithRetry(chunk, rate, pitch, enginePackage)
            if (synthesizedChunk == null) {
                val (didReset, failureMsg) = handleSynthesizeFailure(
                    tempFile = null,
                    errorMsg = lastError ?: "Synthesized audio missing or invalid after retry",
                    targetEnginePackage = enginePackage
                )
                if (didReset && !hasResetAndRetried) {
                    hasResetAndRetried = true
                    delay(250)
                    val retryAfterReset = performSingleSynthesis(chunk, rate, pitch, enginePackage)
                    if (retryAfterReset.wavBytes != null && TtsSynthesisHelper.isValidWav(retryAfterReset.wavBytes)) {
                        synthesizedChunk = retryAfterReset.wavBytes
                    } else {
                        return Pair(null, failureMsg + " | 重置后补救失败: ${retryAfterReset.error}")
                    }
                } else {
                    return Pair(null, failureMsg)
                }
            }
            chunkWavs.add(synthesizedChunk)
        }

        val merged = TtsSynthesisHelper.mergeWavChunks(chunkWavs)
        if (merged == null) {
            val (_, failureMsg) = handleSynthesizeFailure(
                tempFile = null,
                errorMsg = "Failed to merge synthesized WAV chunks (${chunkWavs.size} parts)",
                targetEnginePackage = enginePackage
            )
            return Pair(null, failureMsg)
        }

        consecutiveFailureCount.set(0)
        return Pair(merged, null)
    }

    private suspend fun performSingleSynthesis(
        text: String,
        rate: Float,
        pitch: Float,
        enginePackage: String
    ): SingleAttemptResult {
        var errorDetails: String? = null

        val tts = try {
            getTtsInstance(enginePackage)
        } catch (e: Throwable) {
            errorDetails = "getTtsInstance exception: ${e.javaClass.name}: ${e.message}"
            null
        }

        if (tts == null) {
            return SingleAttemptResult(null, errorDetails ?: "TTS engine initialization failed for package '$enginePackage'")
        }

        val utteranceId = "tts_" + System.currentTimeMillis() + "_" + utteranceSeq.incrementAndGet()
        val tempFile = File(cacheDir, "$utteranceId.wav")
        if (tempFile.exists()) {
            try { tempFile.delete() } catch (_: Throwable) {}
        }
        val deferredResult = CompletableDeferred<Boolean>()
        pendingUtterances[utteranceId] = deferredResult
        var synthStarted = false
        var synthCompleted = false

        try {
            val bundle = Bundle()
            try {
                bundle.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            } catch (_: Throwable) {
            }

            val synthResult = withContext(Dispatchers.Main) {
                try {
                    try {
                        // 仅在目标语言变化时调用 setLanguage，避免逐句 IPC 并覆盖多音色引擎的音色语言
                        val targetLang = if (text.any { it.code in 0x4E00..0x9FFF }) Locale.SIMPLIFIED_CHINESE else Locale.getDefault()
                        if (appliedLanguage != targetLang) {
                            if (targetLang == Locale.SIMPLIFIED_CHINESE) {
                                val result = tts.setLanguage(targetLang)
                                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                                    tts.setLanguage(Locale.CHINESE)
                                }
                                appliedLanguage = Locale.SIMPLIFIED_CHINESE
                            } else {
                                tts.setLanguage(targetLang)
                                appliedLanguage = targetLang
                            }
                        }
                    } catch (e: Throwable) {
                        if (errorDetails == null) {
                            errorDetails = "setLanguage error: ${e.javaClass.name}: ${e.message}"
                        }
                    }

                    try {
                        // 仅在语速变化时调用，减少逐句 IPC；引擎重建 / 切换时重置缓存
                        if (appliedRate != rate) {
                            tts.setSpeechRate(rate)
                            appliedRate = rate
                        }
                    } catch (e: Throwable) {
                        if (errorDetails == null) {
                            errorDetails = "setSpeechRate error: ${e.javaClass.name}: ${e.message}"
                        }
                    }

                    try {
                        if (appliedPitch != pitch) {
                            tts.setPitch(pitch)
                            appliedPitch = pitch
                        }
                    } catch (e: Throwable) {
                        if (errorDetails == null) {
                            errorDetails = "setPitch error: ${e.javaClass.name}: ${e.message}"
                        }
                    }

                    tts.synthesizeToFile(text, bundle, tempFile, utteranceId)
                } catch (e: Throwable) {
                    errorDetails = "synthesizeToFile exception: ${e.javaClass.name}: ${e.message}"
                    TextToSpeech.ERROR
                }
            }

            if (synthResult == TextToSpeech.ERROR) {
                synthCompleted = true
                return SingleAttemptResult(null, errorDetails ?: "TextToSpeech.ERROR returned from synthesizeToFile")
            }
            synthStarted = true

            val waitResult = try {
                withTimeoutOrNull(PER_UTTERANCE_TIMEOUT_MS) {
                    deferredResult.await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                if (errorDetails == null) {
                    errorDetails = "deferredResult await exception: ${e.javaClass.name}: ${e.message}"
                }
                null
            }

            if (waitResult == null) {
                withContext(NonCancellable + Dispatchers.Main) {
                    try {
                        tts.stop()
                    } catch (e: Throwable) {
                        e.printStackTrace()
                    }
                }
                withContext(NonCancellable) {
                    withTimeoutOrNull(400) {
                        try { deferredResult.await() } catch (_: Throwable) {}
                    }
                }
                synthCompleted = true
                return SingleAttemptResult(
                    wavBytes = null,
                    error = errorDetails ?: "UtteranceListener timeout (10s), tts.stop() invoked",
                    timedOut = true
                )
            }

            synthCompleted = true
            if (waitResult == false) {
                return SingleAttemptResult(null, errorDetails ?: "TTS engine returned onError/onStop callback for utterance")
            }

            var fileValid = tempFile.exists() && tempFile.length() > 44
            if (!fileValid) {
                for (i in 1..6) {
                    delay(50)
                    if (tempFile.exists() && tempFile.length() > 44) {
                        fileValid = true
                        break
                    }
                }
            }

            if (!fileValid) {
                return SingleAttemptResult(null, errorDetails ?: "Synthesized audio file missing or empty (<=44 bytes)")
            }

            val bytes = tempFile.readBytes()
            return if (TtsSynthesisHelper.isValidWav(bytes)) {
                SingleAttemptResult(bytes, null)
            } else {
                SingleAttemptResult(null, errorDetails ?: "Synthesized WAV header or payload invalid (${bytes.size} bytes)")
            }
        } finally {
            if (synthStarted && !synthCompleted) {
                withContext(NonCancellable + Dispatchers.Main) {
                    try {
                        tts.stop()
                    } catch (_: Throwable) {}
                }
                withContext(NonCancellable) {
                    withTimeoutOrNull(300) {
                        try { deferredResult.await() } catch (_: Throwable) {}
                    }
                }
            }
            pendingUtterances.remove(utteranceId)
            try {
                if (tempFile.exists()) tempFile.delete()
            } catch (_: Throwable) {}
        }
    }

    private suspend fun getTtsInstance(enginePackage: String): TextToSpeech? = withContext(Dispatchers.Main) {
        try {
            if (activeTts != null) {
                if (activeEnginePackage == enginePackage) {
                    return@withContext activeTts
                }
                if (requestedEnginePackage == enginePackage && System.currentTimeMillis() < fallbackRetryAfterMs) {
                    return@withContext activeTts
                }
            }

            try {
                activeTts?.shutdown()
            } catch (e: Throwable) {
                e.printStackTrace()
            }
            activeTts = null
            activeEnginePackage = null
            requestedEnginePackage = null
            appliedLanguage = null
            appliedRate = null
            appliedPitch = null
            fallbackRetryAfterMs = 0L

            val deferred = CompletableDeferred<Int>()
            var tts: TextToSpeech? = null

            if (enginePackage.isNotBlank()) {
                try {
                    tts = TextToSpeech(context, { status ->
                        try { deferred.complete(status) } catch (_: Throwable) {}
                    }, enginePackage)
                } catch (e: Throwable) {
                    tts = null
                    e.printStackTrace()
                }
            }

            var isFallback = false
            var status = if (tts != null) {
                try {
                    withTimeoutOrNull(5000) {
                        deferred.await()
                    } ?: TextToSpeech.ERROR
                } catch (_: Throwable) {
                    TextToSpeech.ERROR
                }
            } else {
                TextToSpeech.ERROR
            }

            if (status != TextToSpeech.SUCCESS) {
                isFallback = true
                try { tts?.shutdown() } catch (_: Throwable) {}

                val fallbackDeferred = CompletableDeferred<Int>()
                tts = try {
                    TextToSpeech(context) { s ->
                        try { fallbackDeferred.complete(s) } catch (_: Throwable) {}
                    }
                } catch (_: Throwable) {
                    null
                }

                status = if (tts != null) {
                    try {
                        withTimeoutOrNull(5000) {
                            fallbackDeferred.await()
                        } ?: TextToSpeech.ERROR
                    } catch (_: Throwable) {
                        TextToSpeech.ERROR
                    }
                } else {
                    TextToSpeech.ERROR
                }
            }

            if (status == TextToSpeech.SUCCESS && tts != null) {
                setupTtsListener(tts)
                activeTts = tts
                appliedLanguage = null
                appliedRate = null
                appliedPitch = null
                requestedEnginePackage = enginePackage
                if (isFallback) {
                    activeEnginePackage = try { tts.defaultEngine ?: enginePackage } catch (_: Throwable) { enginePackage }
                    fallbackRetryAfterMs = System.currentTimeMillis() + FALLBACK_RETRY_COOLDOWN_MS
                } else {
                    activeEnginePackage = enginePackage
                    fallbackRetryAfterMs = 0L
                }
                tts
            } else {
                try { tts?.shutdown() } catch (_: Throwable) {}
                null
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            null
        }
    }
}
