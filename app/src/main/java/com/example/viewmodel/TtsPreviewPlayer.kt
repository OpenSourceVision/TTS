package com.example.viewmodel

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.AppDao
import com.example.data.TextRuleProcessor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class TtsPreviewPlayer(
    private val scope: CoroutineScope,
    private val appDao: AppDao,
    private val onErrorMessage: suspend (String) -> Unit
) {
    private val _isTesting = MutableStateFlow(false)
    val isTesting: StateFlow<Boolean> = _isTesting.asStateFlow()

    private var testTts: TextToSpeech? = null
    @Volatile
    private var initWatchdogJob: Job? = null
    private val playSeq = AtomicLong(0L)

    suspend fun loadEngines(context: Context): List<TtsEngineInfo> {
        val appCtx = context.applicationContext
        return withContext(Dispatchers.Main) {
            val initDeferred = CompletableDeferred<Int>()
            var dummyTts: TextToSpeech? = null
            try {
                dummyTts = TextToSpeech(appCtx) { status ->
                    initDeferred.complete(status)
                }
                withTimeoutOrNull(5000) {
                    initDeferred.await()
                }
                dummyTts.engines.map { engine ->
                    TtsEngineInfo(packageName = engine.name, label = engine.label)
                }
            } catch (_: Exception) {
                emptyList()
            } finally {
                try {
                    dummyTts?.shutdown()
                } catch (_: Exception) {
                }
            }
        }
    }

    fun play(context: Context, text: String, enginePackage: String, rate: Float, pitch: Float) {
        val seq = playSeq.incrementAndGet()
        scope.launch {
            stop(invalidateSeq = false)
            _isTesting.value = true

            // 初始化看门狗：引擎挂起不回调时兜底复位，并在 onInit / stop 时取消避免截断长文本试听
            val watchdogJob = scope.launch {
                delay(5000)
                if (seq == playSeq.get() && _isTesting.value) {
                    stop()
                    onErrorMessage("测试初始化超时")
                }
            }
            initWatchdogJob = watchdogJob

            val processedText = withContext(Dispatchers.IO) {
                TextRuleProcessor.process(text, appDao).processedText
            }
            if (seq != playSeq.get()) return@launch

            withContext(Dispatchers.Main) {
                var currentTts: TextToSpeech? = null
                // 空包名回退系统默认引擎
                currentTts = TextToSpeech(context.applicationContext, { status ->
                    watchdogJob.cancel()
                    if (initWatchdogJob === watchdogJob) initWatchdogJob = null
                    val tts = currentTts
                    if (seq != playSeq.get() || tts == null) {
                        try {
                            tts?.stop()
                            tts?.shutdown()
                        } catch (_: Exception) {
                        }
                        return@TextToSpeech
                    }
                    if (status == TextToSpeech.SUCCESS) {
                        try {
                            val targetLang = if (processedText.any { it.code in 0x4E00..0x9FFF }) {
                                Locale.SIMPLIFIED_CHINESE
                            } else {
                                Locale.getDefault()
                            }
                            val langResult = tts.setLanguage(targetLang)
                            if (targetLang == Locale.SIMPLIFIED_CHINESE &&
                                (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED)
                            ) {
                                tts.setLanguage(Locale.CHINESE)
                            }
                        } catch (e: Exception) {
                            e.printStackTrace()
                        }
                        tts.setSpeechRate(rate)
                        tts.setPitch(pitch)
                        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(utteranceId: String?) {}

                            override fun onDone(utteranceId: String?) {
                                scope.launch {
                                    if (seq == playSeq.get()) stop()
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(utteranceId: String?) {
                                scope.launch {
                                    if (seq == playSeq.get()) {
                                        stop()
                                        onErrorMessage("播放出错")
                                    }
                                }
                            }

                            override fun onError(utteranceId: String?, errorCode: Int) {
                                scope.launch {
                                    if (seq == playSeq.get()) {
                                        stop()
                                        onErrorMessage("播放出错: 错误码 $errorCode")
                                    }
                                }
                            }

                            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                                scope.launch {
                                    if (seq == playSeq.get()) stop()
                                }
                            }
                        })
                        tts.speak(processedText, TextToSpeech.QUEUE_FLUSH, null, "test_utterance_$seq")
                    } else {
                        scope.launch {
                            if (seq == playSeq.get()) {
                                stop()
                                onErrorMessage("测试初始化失败")
                            }
                        }
                    }
                }, enginePackage.ifBlank { null })
                if (seq != playSeq.get()) {
                    try {
                        currentTts.shutdown()
                    } catch (_: Exception) {
                    }
                } else {
                    testTts = currentTts
                }
            }
        }
    }

    fun stop(invalidateSeq: Boolean = true) {
        if (invalidateSeq) {
            playSeq.incrementAndGet()
        }
        _isTesting.value = false
        initWatchdogJob?.cancel()
        initWatchdogJob = null
        val tts = testTts
        testTts = null
        try {
            tts?.stop()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        try {
            tts?.shutdown()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
