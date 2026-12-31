package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.AppDatabase
import com.example.data.HistoryEntity
import com.example.data.RuleProcessResult
import com.example.data.SettingsEntity
import com.example.data.TextRuleProcessor
import com.example.data.toHitsJsonString
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.applicationEngineEnvironment
import io.ktor.server.engine.connector
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.contentCharset
import io.ktor.server.request.contentLength
import io.ktor.server.request.httpMethod
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.header
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondBytesWriter
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import io.ktor.utils.io.writeFully
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

class TtsServerService : Service() {

    private val job = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + job)

    // 【关键改动1】：使用 Ktor 的 ApplicationEngine (CIO 引擎) 替代原生的 Socket/ServerSocket
    private var ktorServer: ApplicationEngine? = null
    private var currentPort: Int = -1
    private val serverMutex = Mutex()
    @Volatile
    private var shouldRunServer: Boolean = false
    private var stopJob: Job? = null

    private var activeTts: TextToSpeech? = null
    private var activeEnginePackage: String? = null
    private var requestedEnginePackage: String? = null
    private var fallbackRetryAfterMs: Long = 0L
    private val utteranceSeq = AtomicLong(0L)
    private val consecutiveFailureCount = java.util.concurrent.atomic.AtomicInteger(0)
    private val synthesisMutex = Mutex()
    private val pendingUtterances = java.util.concurrent.ConcurrentHashMap<String, CompletableDeferred<Boolean>>()
    // 保留并发限制信号量
    private val requestSemaphore = Semaphore(4)
    private var settingsJob: Job? = null

    companion object {
        private const val CHANNEL_ID = "TtsServerChannel"
        private const val NOTIFICATION_ID = 2026
        private const val PER_UTTERANCE_TIMEOUT_MS = 10_000L
        private const val FALLBACK_RETRY_COOLDOWN_MS = 60_000L

        const val ACTION_START_SERVER = "com.example.ACTION_START_SERVER"
        const val ACTION_STOP_SERVER = "com.example.ACTION_STOP_SERVER"

        private val _isServerRunning = MutableStateFlow(false)
        val isServerRunning: StateFlow<Boolean> = _isServerRunning.asStateFlow()

        private val _serverPort = MutableStateFlow(8080)
        val serverPort: StateFlow<Int> = _serverPort.asStateFlow()

        private val _activeEngine = MutableStateFlow("")
        val activeEngine: StateFlow<String> = _activeEngine.asStateFlow()
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START_SERVER
        if (action == ACTION_STOP_SERVER) {
            shouldRunServer = false
            settingsJob?.cancel()
            settingsJob = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopJob?.cancel()
            stopJob = serviceScope.launch {
                serverMutex.withLock {
                    stopServerLocked()
                }
                withContext(Dispatchers.Main) {
                    if (!shouldRunServer) {
                        stopSelf()
                    }
                }
            }
            return START_NOT_STICKY
        }

        shouldRunServer = true
        stopJob?.cancel()
        stopJob = null

        // 立即调用 startForeground 满足 Android 8.0+ / 12+ / 14+ 前台服务 5 秒超时限制，防止闪退
        val initialPort = if (_serverPort.value > 0) _serverPort.value else 8080
        val initialEngineLabel = if (_activeEngine.value.isNotBlank()) getEngineLabel(_activeEngine.value) else "系统默认"
        val initialNotification = buildNotification(initialPort, initialEngineLabel)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    initialNotification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(
                    NOTIFICATION_ID,
                    initialNotification
                )
            }
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        settingsJob?.cancel()
        settingsJob = serviceScope.launch {
            val db = AppDatabase.getDatabase(applicationContext)
            db.appDao().getSettingsFlow().collect { settingsOpt ->
                if (!shouldRunServer) return@collect
                val settings = settingsOpt ?: SettingsEntity()

                _serverPort.value = settings.port
                _activeEngine.value = settings.targetEnginePackage

                val started = serverMutex.withLock {
                    if (!shouldRunServer) {
                        false
                    } else if (ktorServer != null && currentPort != settings.port) {
                        startHttpServerLocked(settings.port)
                    } else if (ktorServer == null) {
                        startHttpServerLocked(settings.port)
                    } else {
                        true
                    }
                }

                withContext(Dispatchers.Main) {
                    val engineLabel = getEngineLabel(settings.targetEnginePackage)
                    val notification = if (started) {
                        buildNotification(settings.port, engineLabel)
                    } else {
                        buildNotification(settings.port, "端口 ${settings.port} 被占用，启动失败")
                    }

                    val manager = getSystemService(NotificationManager::class.java)
                    manager?.notify(NOTIFICATION_ID, notification)
                }
            }
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        shouldRunServer = false
        settingsJob?.cancel()
        stopJob?.cancel()
        stopServerLocked()
        activeTts?.shutdown()
        job.cancel()
        super.onDestroy()
    }

    private fun getEngineLabel(packageName: String): String {
        return try {
            val pm = packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (e: Exception) {
            packageName.substringAfterLast('.')
        }
    }

    private fun isPortAvailable(port: Int): Boolean {
        return try {
            java.net.ServerSocket().use { socket ->
                socket.reuseAddress = true
                socket.bind(java.net.InetSocketAddress(port))
            }
            true
        } catch (e: Throwable) {
            false
        }
    }

    // 【关键改动3】：通过 Ktor embeddedServer 启动 CIO 引擎服务器，隔离异步绑定异常并等待端口释放
    private suspend fun startHttpServerLocked(port: Int): Boolean {
        try {
            stopServerLocked()

            // 若端口正处于刚释放或 TIME_WAIT 过渡态，短暂重试等待内核释放
            var portReady = false
            for (attempt in 1..6) {
                if (!shouldRunServer) return false
                if (isPortAvailable(port)) {
                    portReady = true
                    break
                }
                delay(200)
            }

            if (!portReady) {
                _isServerRunning.value = false
                currentPort = -1
                logToDatabase(
                    text = "HTTP Server (:$port)",
                    engine = "System",
                    status = "FAILED",
                    durationMs = 0L,
                    errorMsg = "端口 $port 已被其他进程占用，请更换端口或稍后重试"
                )
                return false
            }

            currentPort = port
            val serverExceptionHandler = CoroutineExceptionHandler { _, throwable ->
                throwable.printStackTrace()
                _isServerRunning.value = false
                currentPort = -1
                ktorServer = null
                serviceScope.launch {
                    try {
                        logToDatabase(
                            text = "HTTP Server (:$port)",
                            engine = "System",
                            status = "FAILED",
                            durationMs = 0L,
                            errorMsg = "服务器监听异常: ${throwable.javaClass.simpleName}: ${throwable.message}"
                        )
                    } catch (_: Throwable) {}
                }
            }

            val env = applicationEngineEnvironment {
                parentCoroutineContext = SupervisorJob(job) + Dispatchers.IO + serverExceptionHandler
                connector {
                    this.port = port
                }
                module {
                    routing {
                        // 【关键改动4】：同时支持 GET/POST 请求以及 /、/tts 与 /api/tts 路径
                        get("/") { handleTtsRequest(call) }
                        post("/") { handleTtsRequest(call) }
                        get("/tts") { handleTtsRequest(call) }
                        post("/tts") { handleTtsRequest(call) }
                        get("/api/tts") { handleTtsRequest(call) }
                        post("/api/tts") { handleTtsRequest(call) }
                    }
                }
            }

            val server = embeddedServer(CIO, env)
            server.start(wait = false)
            ktorServer = server
            _isServerRunning.value = true
            return true
        } catch (e: Throwable) {
            e.printStackTrace()
            _isServerRunning.value = false
            currentPort = -1
            return false
        }
    }

    private fun stopServerLocked() {
        try {
            ktorServer?.stop(200, 1000)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
        ktorServer = null
        currentPort = -1
        _isServerRunning.value = false
    }

    private fun isClientDisconnectException(e: Throwable): Boolean {
        val msg = e.message ?: ""
        return e is kotlinx.coroutines.CancellationException ||
            e is java.net.SocketException ||
            e.javaClass.name.contains("Channel") ||
            e.javaClass.name.contains("Socket") ||
            msg.contains("Broken pipe", ignoreCase = true) ||
            msg.contains("Connection reset", ignoreCase = true) ||
            msg.contains("ClosedReceiveChannelException", ignoreCase = true) ||
            msg.contains("ClosedWriteChannelException", ignoreCase = true)
    }

    private suspend fun readRequestBodyLimited(
        call: ApplicationCall,
        maxBytes: Int = 65536
    ): Pair<String, Boolean> {
        val channel = call.receiveChannel()
        val buffer = ByteArray(4096)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = channel.readAvailable(buffer, 0, buffer.size)
            if (read == -1) break
            if (read == 0) continue
            total += read
            if (total > maxBytes) {
                return Pair("", true)
            }
            out.write(buffer, 0, read)
        }
        val charset = call.request.contentCharset() ?: Charsets.UTF_8
        return Pair(out.toString(charset.name()), false)
    }

    // 【关键改动5】：核心请求处理逻辑全流程迁移至 Ktor ApplicationCall
    private suspend fun handleTtsRequest(call: ApplicationCall) {
        val startTime = System.currentTimeMillis()
        var text = ""
        var enginePackage = ""

        try {
            requestSemaphore.withPermit {
                // 【关键改动6】：64KB 请求体大小限制拦截（兼容无 Content-Length 的 chunked POST）
                val contentLength = call.request.contentLength()
                if (contentLength != null && contentLength > 65536) {
                    val duration = System.currentTimeMillis() - startTime
                    logToDatabase("HTTP Request ($contentLength bytes)", "System", "FAILED", duration, "Request Body Too Large (Max 64KB)", null)
                    call.respondText("Request Body Too Large (Max 64KB)", status = HttpStatusCode.BadRequest)
                    return@withPermit
                }

                // 【关键改动7】：仅在 GET 或明确 contentLength == 0 时跳过读取；chunked POST 按 64KB 上限流式读取防止大包内存占用
                var bodyReadError: String? = null
                var bodyTooLarge = false
                val requestBody = if (call.request.httpMethod == HttpMethod.Get || contentLength == 0L) {
                    ""
                } else {
                    try {
                        val readOutcome = withTimeoutOrNull(8000) {
                            readRequestBodyLimited(call, maxBytes = 65536)
                        }
                        if (readOutcome == null) {
                            bodyReadError = "Request body read timeout (8s)"
                            ""
                        } else if (readOutcome.second) {
                            bodyTooLarge = true
                            ""
                        } else {
                            readOutcome.first
                        }
                    } catch (e: Throwable) {
                        if (isClientDisconnectException(e)) {
                            throw e
                        }
                        bodyReadError = "Request body read error: ${e.javaClass.simpleName}: ${e.message}"
                        ""
                    }
                }

                if (bodyTooLarge) {
                    val duration = System.currentTimeMillis() - startTime
                    logToDatabase("HTTP Request", "System", "FAILED", duration, "Request Body Too Large (Max 64KB)", null)
                    call.respondText("Request Body Too Large (Max 64KB)", status = HttpStatusCode.BadRequest)
                    return@withPermit
                }

                // 【关键改动8】：保留完整的参数合并逻辑（Query 参数 + JSON Body / Form Body / 纯文本，避免正文含 '=' 被误解析）
                val params = mutableMapOf<String, String>()
                call.request.queryParameters.forEach { key, values ->
                    if (values.isNotEmpty()) {
                        params[key] = values.first()
                    }
                }

                val contentTypeHeader = call.request.headers["Content-Type"]
                val isFormUrlEncoded = contentTypeHeader?.contains("application/x-www-form-urlencoded", ignoreCase = true) == true

                if (requestBody.isNotBlank()) {
                    val trimmedBody = requestBody.trim()
                    if (trimmedBody.startsWith("{")) {
                        try {
                            val json = org.json.JSONObject(trimmedBody)
                            val keys = json.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                params[k] = json.optString(k)
                            }
                        } catch (e: Throwable) {
                            // Not valid JSON
                        }
                    } else if (TtsSynthesisHelper.looksLikeFormBody(trimmedBody)) {
                        params.putAll(TtsSynthesisHelper.parseQueryParams(trimmedBody, preservePlus = !isFormUrlEncoded))
                    } else {
                        // 如果 POST Body 直接是纯文本（阅读 App 常用配置，包括含 '=' 的正文），直接作为朗读文本
                        params["text"] = trimmedBody
                    }
                }

                // 字段别名完全保持一致
                val rawExtractedText = params["text"] ?: params["key"] ?: params["t"] ?: params["txt"] ?: params["speakText"] ?: ""
                text = TtsSynthesisHelper.decodeIfStillUrlEncoded(rawExtractedText)
                if (text.isEmpty()) {
                    val duration = System.currentTimeMillis() - startTime
                    val err = bodyReadError ?: "Error: 'text' or 'key' parameter is required."
                    val label = if (bodyReadError != null) "(Body read failed)" else "(Empty text parameter)"
                    logToDatabase(label, "System", "FAILED", duration, err, null)
                    call.respondText(
                        err,
                        status = if (bodyReadError != null) HttpStatusCode.InternalServerError else HttpStatusCode.BadRequest
                    )
                    return@withPermit
                }

                val db = AppDatabase.getDatabase(applicationContext)
                val originalText = text
                val ruleResult = processTextRules(originalText, db)
                text = TtsSynthesisHelper.cleanAndSanitizeText(ruleResult.processedText)
                val hitsJson = ruleResult.hits.toHitsJsonString()

                val settings = db.appDao().getSettings() ?: SettingsEntity()

                val rawRateStr = params["rate"] ?: params["speed"] ?: params["speakSpeed"] ?: params["speechRate"] ?: params["r"] ?: params["s"]
                val rawRate = rawRateStr?.toFloatOrNull() ?: settings.speechRate

                val rawPitchStr = params["pitch"] ?: params["speakPitch"] ?: params["p"]
                val rawPitch = rawPitchStr?.toFloatOrNull() ?: settings.pitch

                val rate = normalizeRate(rawRate)
                val pitch = normalizePitch(rawPitch)
                enginePackage = params["engine"] ?: params["e"] ?: settings.targetEnginePackage

                if (!TtsSynthesisHelper.isSpeakableText(text)) {
                    val duration = System.currentTimeMillis() - startTime
                    logToDatabase(originalText, enginePackage, "SUCCESS", duration, "Text is empty or contains only punctuation/symbols (returned silence audio)", hitsJson)
                    val silenceWav = getSilenceWav()
                    call.respondBytes(silenceWav, ContentType("audio", "wav"))
                    return@withPermit
                }

                // 将排队等待锁超时与实际合成超时分开计算，防止多个长段并发时排队耗尽合成超时；使用 locked 标志避免超时取消竞态导致未释放锁
                var locked = false
                val resultPair = try {
                    val acquired = withTimeoutOrNull(60000) {
                        synthesisMutex.lock()
                        locked = true
                        true
                    } ?: false

                    if (!acquired) {
                        Pair(null, "Server synthesis queue wait timeout (60s)")
                    } else {
                        withTimeoutOrNull(60000) {
                            synthesizeText(text, rate, pitch, enginePackage)
                        } ?: Pair(null, "Server synthesis execution timeout (60s)")
                    }
                } finally {
                    if (locked) {
                        synthesisMutex.unlock()
                    }
                }
                val (audioBytes, errorDetails) = resultPair

                if (audioBytes == null || !TtsSynthesisHelper.isValidWav(audioBytes)) {
                    val duration = System.currentTimeMillis() - startTime
                    val errorMsg = errorDetails ?: "Synthesis failed or returned invalid WAV for text: $text"
                    logToDatabase(originalText, enginePackage, "FAILED", duration, errorMsg, hitsJson)
                    call.respondText("Error: Failed to synthesize audio. ($errorMsg)", status = HttpStatusCode.InternalServerError)
                    return@withPermit
                }

                try {
                    call.respondBytes(audioBytes, ContentType("audio", "wav"))

                    val duration = System.currentTimeMillis() - startTime
                    logToDatabase(originalText, enginePackage, "SUCCESS", duration, null, hitsJson)
                } catch (e: Throwable) {
                    val duration = System.currentTimeMillis() - startTime
                    if (isClientDisconnectException(e)) {
                        logToDatabase(originalText, enginePackage, "CANCELLED", duration, "客户端主动断开连接 (Broken pipe/预加载取消)", hitsJson)
                    } else {
                        logToDatabase(originalText, enginePackage, "FAILED", duration, e.message, hitsJson)
                    }
                }
            }
        } catch (e: Throwable) {
            val duration = System.currentTimeMillis() - startTime
            if (isClientDisconnectException(e)) {
                logToDatabase(text.ifEmpty { "Legado Request" }, enginePackage.ifEmpty { "System" }, "CANCELLED", duration, "客户端主动断开连接 (Broken pipe)", null)
            } else {
                val stackTrace = android.util.Log.getStackTraceString(e)
                val errorMsg = "CRASH IN REQUEST: ${e.javaClass.name}: ${e.message}\n$stackTrace"
                e.printStackTrace()
                logToDatabase(text.ifEmpty { "Legado Request" }, enginePackage.ifEmpty { "System" }, "CRASH", duration, errorMsg, null)
                try {
                    call.respondText("Error: Internal server processing exception (${e.message})", status = HttpStatusCode.InternalServerError)
                } catch (ex: Throwable) {}
            }
        }
    }



    private var cachedSilenceWav: ByteArray? = null

    private fun getSilenceWav(): ByteArray {
        return cachedSilenceWav ?: generateSilenceWav().also { cachedSilenceWav = it }
    }

    private fun generateSilenceWav(durationMs: Int = 200, sampleRate: Int = 16000): ByteArray {
        val numChannels = 1
        val bitsPerSample = 16
        val byteRate = sampleRate * numChannels * bitsPerSample / 8
        val blockAlign = numChannels * bitsPerSample / 8
        val numSamples = (sampleRate * (durationMs / 1000.0)).toInt()
        val dataSize = numSamples * blockAlign
        val totalSize = 36 + dataSize

        val header = java.nio.ByteBuffer.allocate(44 + dataSize).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(totalSize)
        header.put("WAVE".toByteArray(Charsets.US_ASCII))
        header.put("fmt ".toByteArray(Charsets.US_ASCII))
        header.putInt(16)
        header.putShort(1.toShort())
        header.putShort(numChannels.toShort())
        header.putInt(sampleRate)
        header.putInt(byteRate)
        header.putShort(blockAlign.toShort())
        header.putShort(bitsPerSample.toShort())
        header.put("data".toByteArray(Charsets.US_ASCII))
        header.putInt(dataSize)
        return header.array()
    }

    private fun normalizeRate(rate: Float): Float {
        if (rate <= 0f) return 1.0f
        val calculated = when {
            rate in 0.1f..4.0f -> rate
            rate in 4.01f..40.0f -> rate / 10f
            rate > 40.0f -> rate / 100f
            else -> rate
        }
        return calculated.coerceIn(0.1f, 4.0f)
    }

    private fun normalizePitch(pitch: Float): Float {
        if (pitch <= 0f) return 1.0f
        val calculated = when {
            pitch in 0.1f..2.5f -> pitch
            pitch in 2.51f..25.0f -> pitch / 10f
            pitch > 25.0f -> pitch / 100f
            else -> pitch
        }
        return calculated.coerceIn(0.1f, 2.5f)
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

    private data class SingleAttemptResult(
        val wavBytes: ByteArray?,
        val error: String?,
        val timedOut: Boolean = false
    )

    private suspend fun handleSynthesizeFailure(
        tempFile: File?,
        errorMsg: String,
        targetEnginePackage: String
    ): Pair<Boolean, String> {
        // 1. 尝试删除孤儿临时文件
        if (tempFile != null && tempFile.exists()) {
            try { tempFile.delete() } catch (e: Throwable) {}
        }

        // 2. 连续失败计数自增
        val failures = consecutiveFailureCount.incrementAndGet()
        var finalErrorMsg = errorMsg
        var didReset = false

        // 3. 当连续失败达到 3 次时，在 Main 线程主动 shutdown 并清空引擎实例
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
            android.util.Log.w("TtsServerService", finalErrorMsg)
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

        // 若单次 10s 超时且分片较长，重试时切得更细避免再次超时跳段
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
        text: String,
        rate: Float,
        pitch: Float,
        enginePackage: String
    ): Pair<ByteArray?, String?> {
        val chunks = TtsSynthesisHelper.splitTextForSynthesis(text, maxChunkLength = 200)
        if (chunks.isEmpty()) {
            return Pair(getSilenceWav(), null)
        }

        val chunkWavs = mutableListOf<ByteArray>()
        var hasResetAndRetried = false
        for (chunk in chunks) {
            var (synthesizedChunk, lastError) = synthesizeChunkWithRetry(chunk, rate, pitch, enginePackage)
            if (synthesizedChunk == null) {
                val (didReset, failureMsg) = handleSynthesizeFailure(
                    tempFile = null,
                    errorMsg = lastError ?: "Synthesized audio missing or invalid after retry",
                    targetEnginePackage = enginePackage
                )
                // 若刚好在第 3 次失败触发了引擎重置，立即用新引擎补救重试一次当前段，避免丢段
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
            try { tempFile.delete() } catch (e: Throwable) {}
        }
        val deferredResult = CompletableDeferred<Boolean>()
        pendingUtterances[utteranceId] = deferredResult
        var synthStarted = false
        var synthCompleted = false

        try {
            val bundle = Bundle()
            try {
                bundle.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, utteranceId)
            } catch (e: Throwable) {
                // ignore bundle write errors
            }

            val synthResult = withContext(Dispatchers.Main) {
                try {
                    // 设置语言 (加 try-catch 保护)
                    try {
                        val hasChinese = text.any { it.code in 0x4E00..0x9FFF }
                        if (hasChinese) {
                            val result = tts.setLanguage(Locale.SIMPLIFIED_CHINESE)
                            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                                tts.setLanguage(Locale.CHINESE)
                            }
                        } else {
                            tts.setLanguage(Locale.getDefault())
                        }
                    } catch (e: Throwable) {
                        if (errorDetails == null) {
                            errorDetails = "setLanguage error: ${e.javaClass.name}: ${e.message}"
                        }
                    }

                    // 设置语速和音调 (加 try-catch 保护)
                    try {
                        tts.setSpeechRate(rate)
                    } catch (e: Throwable) {
                        if (errorDetails == null) {
                            errorDetails = "setSpeechRate error: ${e.javaClass.name}: ${e.message}"
                        }
                    }

                    try {
                        tts.setPitch(pitch)
                    } catch (e: Throwable) {
                        if (errorDetails == null) {
                            errorDetails = "setPitch error: ${e.javaClass.name}: ${e.message}"
                        }
                    }

                    // 合成音频文件 (加 try-catch 保护)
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

            // 单次合成严格遵守 10 秒超时上限；超时未收到 onDone 必须中止并拒绝返回残缺文件
            val waitResult = try {
                withTimeoutOrNull(PER_UTTERANCE_TIMEOUT_MS) {
                    deferredResult.await()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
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
                // 短暂等待底层引擎触发 onStop 完成中止，避免立即重试与上一句冲突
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

            // 收到明确的 onDone 回调后，若文件处于落盘临界状态，最多轮询等待 300ms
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
            // 若协程在合成中途被取消（例如客户端断连），必须先停止底层合成任务再释放锁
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
                // 目标引擎不可用而处于回退模式时，冷却期内直接复用当前默认引擎，避免每段反复销毁重建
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
            fallbackRetryAfterMs = 0L

            val deferred = CompletableDeferred<Int>()
            var tts: TextToSpeech? = null

            if (enginePackage.isNotBlank()) {
                try {
                    tts = TextToSpeech(applicationContext, { status ->
                        try { deferred.complete(status) } catch (e: Throwable) {}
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
                } catch (e: Throwable) {
                    TextToSpeech.ERROR
                }
            } else {
                TextToSpeech.ERROR
            }

            if (status != TextToSpeech.SUCCESS) {
                isFallback = true
                try { tts?.shutdown() } catch (e: Throwable) {}

                val fallbackDeferred = CompletableDeferred<Int>()
                tts = try {
                    TextToSpeech(applicationContext) { s ->
                        try { fallbackDeferred.complete(s) } catch (e: Throwable) {}
                    }
                } catch (e: Throwable) {
                    null
                }

                status = if (tts != null) {
                    try {
                        withTimeoutOrNull(5000) {
                            fallbackDeferred.await()
                        } ?: TextToSpeech.ERROR
                    } catch (e: Throwable) {
                        TextToSpeech.ERROR
                    }
                } else {
                    TextToSpeech.ERROR
                }
            }

            if (status == TextToSpeech.SUCCESS && tts != null) {
                setupTtsListener(tts)
                activeTts = tts
                requestedEnginePackage = enginePackage
                if (isFallback) {
                    activeEnginePackage = try { tts.defaultEngine ?: enginePackage } catch (e: Throwable) { enginePackage }
                    fallbackRetryAfterMs = System.currentTimeMillis() + FALLBACK_RETRY_COOLDOWN_MS
                } else {
                    activeEnginePackage = enginePackage
                    fallbackRetryAfterMs = 0L
                }
                tts
            } else {
                try { tts?.shutdown() } catch (e: Throwable) {}
                null
            }
        } catch (e: Throwable) {
            e.printStackTrace()
            null
        }
    }



    private suspend fun logToDatabase(
        text: String,
        engine: String,
        status: String,
        durationMs: Long,
        errorMsg: String? = null,
        hitsJson: String? = null
    ) {
        val database = AppDatabase.getDatabase(applicationContext)
        val history = HistoryEntity(
            text = if (text.length > 150) text.substring(0, 147) + "..." else text,
            length = text.length,
            enginePackage = engine,
            timestamp = System.currentTimeMillis(),
            status = status,
            durationMs = durationMs,
            errorMsg = errorMsg,
            hitsJson = hitsJson
        )
        database.appDao().insertHistory(history)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TTS转发器后台服务",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "提供本地TTS转发接口，以便阅读APP朗读小说"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(port: Int, engineName: String): Notification {
        val stopIntent = Intent(this, TtsServerService::class.java).apply {
            action = ACTION_STOP_SERVER
        }
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openActivityIntent = Intent(this, MainActivity::class.java)
        val openPendingIntent = PendingIntent.getActivity(
            this, 0, openActivityIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("TTS 转发器已启动")
            .setContentText("正在监听端口: $port | 引擎: $engineName")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(openPendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "停止服务", stopPendingIntent)
            .setOngoing(true)
            .build()
    }

    private suspend fun processTextRules(originalText: String, db: AppDatabase): RuleProcessResult {
        return TextRuleProcessor.process(originalText, db.appDao(), applicationContext)
    }
}
