package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.AppDatabase
import com.example.data.HistoryEntity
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
import io.ktor.server.request.contentType
import io.ktor.server.request.contentCharset
import io.ktor.server.request.contentLength
import io.ktor.server.request.httpMethod
import io.ktor.server.request.receiveChannel
import io.ktor.server.response.respondBytes
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.SocketException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger

class TtsServerService : Service() {

    private val job = SupervisorJob()
    private val serviceScope = CoroutineScope(Dispatchers.IO + job)

    @Volatile
    private var ktorServer: ApplicationEngine? = null
    @Volatile
    private var currentPort: Int = -1
    private val serverMutex = Mutex()
    @Volatile
    private var shouldRunServer: Boolean = false
    @Volatile
    private var latestSettings: SettingsEntity = SettingsEntity()
    private var stopJob: Job? = null
    private var settingsJob: Job? = null

    private val requestSemaphore = Semaphore(4)
    private val historyInsertCounter = AtomicInteger(0)
    @Volatile
    private var cachedSilenceWav: ByteArray? = null
    private lateinit var engineController: TtsEngineController

    companion object {
        private const val CHANNEL_ID = "TtsServerChannel"
        private const val NOTIFICATION_ID = 2026
        private const val MAX_REQUEST_BODY_BYTES = 65536
        private const val HISTORY_TRIM_INTERVAL = 25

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
        engineController = TtsEngineController(
            context = applicationContext,
            cacheDir = cacheDir,
            silenceWavProvider = ::getSilenceWav
        )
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
                    if (!shouldRunServer) stopSelf()
                }
            }
            return START_NOT_STICKY
        }

        shouldRunServer = true
        stopJob?.cancel()
        stopJob = null

        val initialPort = if (_serverPort.value > 0) _serverPort.value else 8080
        val initialEngineLabel = if (_activeEngine.value.isNotBlank()) getEngineLabel(_activeEngine.value) else "系统默认"
        val initialNotification = buildNotification(initialPort, initialEngineLabel)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                initialNotification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotification)
        }

        settingsJob?.cancel()
        settingsJob = serviceScope.launch {
            val db = AppDatabase.getDatabase(applicationContext)
            db.appDao().getSettingsFlow().collect { settingsOpt ->
                if (!shouldRunServer) return@collect
                val settings = settingsOpt ?: SettingsEntity()
                latestSettings = settings
                _serverPort.value = settings.port
                _activeEngine.value = settings.targetEnginePackage

                val started = serverMutex.withLock {
                    if (!shouldRunServer) {
                        false
                    } else if (ktorServer == null || currentPort != settings.port) {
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
                    getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification)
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
        job.cancel()
        val stoppedInLock = try {
            runBlocking(Dispatchers.IO) {
                withTimeoutOrNull(1_000L) {
                    serverMutex.withLock {
                        stopServerLocked(gracePeriodMs = 100, timeoutMs = 500)
                        true
                    }
                } ?: false
            }
        } catch (_: Throwable) {
            false
        }
        if (!stoppedInLock) {
            // 锁被进行中的启动/停止占用时避免主线程再次同步 stop 造成 ANR 与竞态，交由守护线程兜底释放
            val pendingServer = ktorServer
            ktorServer = null
            currentPort = -1
            _isServerRunning.value = false
            if (pendingServer != null) {
                Thread({
                    try { pendingServer.stop(0, 300) } catch (_: Throwable) {}
                }, "tts-server-stop").apply { isDaemon = true }.start()
            }
        }
        if (::engineController.isInitialized) {
            engineController.shutdown()
        }
        super.onDestroy()
    }

    private fun getEngineLabel(packageName: String): String {
        return try {
            val pm = packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            packageName.substringAfterLast('.')
        }
    }

    private fun isPortAvailable(port: Int): Boolean {
        return try {
            ServerSocket().use { socket ->
                socket.reuseAddress = true
                socket.bind(InetSocketAddress(port))
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private suspend fun startHttpServerLocked(port: Int): Boolean {
        return try {
            stopServerLocked()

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
                        get("/") { handleTtsRequest(call) }
                        post("/") { handleTtsRequest(call) }
                        get("/tts") { handleTtsRequest(call) }
                        post("/tts") { handleTtsRequest(call) }
                        get("/api/tts") { handleTtsRequest(call) }
                        post("/api/tts") { handleTtsRequest(call) }
                    }
                }
            }

            if (!shouldRunServer) {
                _isServerRunning.value = false
                currentPort = -1
                return false
            }
            val server = embeddedServer(CIO, env)
            server.start(wait = false)
            if (!shouldRunServer) {
                try { server.stop(0, 300) } catch (_: Throwable) {}
                _isServerRunning.value = false
                currentPort = -1
                return false
            }
            ktorServer = server
            _isServerRunning.value = true
            true
        } catch (e: Throwable) {
            e.printStackTrace()
            _isServerRunning.value = false
            currentPort = -1
            false
        }
    }

    private fun stopServerLocked(gracePeriodMs: Long = 200, timeoutMs: Long = 1000) {
        val server = ktorServer
        ktorServer = null
        currentPort = -1
        _isServerRunning.value = false
        try {
            server?.stop(gracePeriodMs, timeoutMs)
        } catch (e: Throwable) {
            e.printStackTrace()
        }
    }

    private fun isClientDisconnectException(e: Throwable): Boolean {
        val msg = e.message ?: ""
        return e is CancellationException ||
            e is SocketException ||
            e.javaClass.name.contains("Channel") ||
            e.javaClass.name.contains("Socket") ||
            msg.contains("Broken pipe", ignoreCase = true) ||
            msg.contains("Connection reset", ignoreCase = true) ||
            msg.contains("ClosedReceiveChannelException", ignoreCase = true) ||
            msg.contains("ClosedWriteChannelException", ignoreCase = true)
    }

    private suspend fun readRequestBodyLimited(
        call: ApplicationCall,
        maxBytes: Int = MAX_REQUEST_BODY_BYTES
    ): Pair<String, Boolean> {
        val channel = call.receiveChannel()
        val buffer = ByteArray(4096)
        val out = ByteArrayOutputStream()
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

    private suspend fun handleTtsRequest(call: ApplicationCall) {
        val startTime = System.currentTimeMillis()
        var text = ""
        var enginePackage = ""

        try {
            requestSemaphore.withPermit {
                val contentLength = call.request.contentLength()
                if (contentLength != null && contentLength > MAX_REQUEST_BODY_BYTES) {
                    val duration = System.currentTimeMillis() - startTime
                    logToDatabase("HTTP Request ($contentLength bytes)", "System", "FAILED", duration, "Request Body Too Large (Max 64KB)", null)
                    call.respondText("Request Body Too Large (Max 64KB)", status = HttpStatusCode.BadRequest)
                    return@withPermit
                }

                var bodyReadError: String? = null
                var bodyTooLarge = false
                val requestBody = if (call.request.httpMethod == HttpMethod.Get || contentLength == 0L) {
                    ""
                } else {
                    try {
                        val readOutcome = withTimeoutOrNull(8000) {
                            readRequestBodyLimited(call)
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
                        if (isClientDisconnectException(e)) throw e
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

                val params = mutableMapOf<String, String>()
                call.request.queryParameters.forEach { key, values ->
                    if (values.isNotEmpty()) params[key] = values.first()
                }

                if (requestBody.isNotBlank()) {
                    val trimmedBody = requestBody.trim()
                    // 按 Content-Type 分流：form 走表单解析；json 仅在正文为 JSON 对象时提取键值；
                    // text/plain / 缺失 / 未知类型（旧版阅读模板）保持 JSON 试探 + 已知参数键启发式
                    val requestContentType = call.request.contentType().withoutParameters().toString().lowercase()
                    fun parseJsonObjectIntoParams() {
                        try {
                            val json = JSONObject(trimmedBody)
                            val keys = json.keys()
                            while (keys.hasNext()) {
                                val k = keys.next()
                                params[k] = json.optString(k)
                            }
                        } catch (_: Throwable) {
                            // 正文恰好以 { 开头但不是 JSON（如小说里的 {系统提示}）——回退为纯文本，避免吞字跳段
                            params["text"] = trimmedBody
                        }
                    }
                    when {
                        requestContentType == "application/x-www-form-urlencoded" ->
                            params.putAll(TtsSynthesisHelper.parseQueryParams(trimmedBody, preservePlus = false))
                        requestContentType == "text/plain" ->
                            if (TtsSynthesisHelper.looksLikeFormBody(trimmedBody)) {
                                params.putAll(TtsSynthesisHelper.parseQueryParams(trimmedBody, preservePlus = false))
                            } else {
                                params["text"] = trimmedBody
                            }
                        requestContentType == "application/json" ->
                            if (trimmedBody.startsWith("{")) parseJsonObjectIntoParams() else params["text"] = trimmedBody
                        else -> {
                            if (trimmedBody.startsWith("{")) {
                                parseJsonObjectIntoParams()
                            } else if (TtsSynthesisHelper.looksLikeFormBody(trimmedBody)) {
                                params.putAll(TtsSynthesisHelper.parseQueryParams(trimmedBody, preservePlus = false))
                            } else {
                                params["text"] = trimmedBody
                            }
                        }
                    }
                }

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
                val ruleResult = TextRuleProcessor.process(originalText, db.appDao())
                text = TtsSynthesisHelper.cleanAndSanitizeText(ruleResult.processedText)
                val hitsJson = ruleResult.hits.toHitsJsonString()

                // 直接读取由 Room Flow 维护的内存快照，避免每句朗读都查 SQLite
                val settings = latestSettings
                val rawRateStr = params["rate"] ?: params["speed"] ?: params["speakSpeed"] ?: params["speechRate"] ?: params["r"] ?: params["s"]
                val rawPitchStr = params["pitch"] ?: params["speakPitch"] ?: params["p"]
                // 应用内设置的语速是“直接倍率”语义，不经过 Legado ×10 / 百分比分档；
                // 仅当请求携带 rate 参数时才做归一化
                val rate = rawRateStr?.toFloatOrNull()
                    ?.let { TtsSynthesisHelper.normalizeRate(it) }
                    ?: settings.speechRate.coerceIn(0.1f, 5.0f)
                // 应用内设置的语调为“直接倍率”语义，不经过分档归一化
                val pitch = rawPitchStr?.toFloatOrNull()
                    ?.let { normalizePitch(it) }
                    ?: settings.pitch.coerceIn(0.1f, 2.5f)
                enginePackage = params["engine"] ?: params["e"] ?: settings.targetEnginePackage

                if (!TtsSynthesisHelper.isSpeakableText(text)) {
                    val duration = System.currentTimeMillis() - startTime
                    logToDatabase(originalText, enginePackage, "SUCCESS", duration, "Text is empty or contains only punctuation/symbols (returned silence audio)", hitsJson)
                    call.respondBytes(getSilenceWav(), ContentType("audio", "wav"))
                    return@withPermit
                }

                val (audioBytes, errorDetails) = engineController.synthesizeSerialized(text, rate, pitch, enginePackage)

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
                } catch (_: Throwable) {}
            }
        }
    }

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
        val header = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray(Charsets.US_ASCII))
        header.putInt(36 + dataSize)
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

    private suspend fun logToDatabase(
        text: String,
        engine: String,
        status: String,
        durationMs: Long,
        errorMsg: String? = null,
        hitsJson: String? = null
    ) {
        val dao = AppDatabase.getDatabase(applicationContext).appDao()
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
        // 每 25 条才裁剪一次历史记录，降低高频朗读时的 SQLite 写放大
        // Legado 切章/翻页会取消当前请求协程；NonCancellable 保证 CANCELLED 日志落库不被二次取消
        withContext(NonCancellable) {
            if (historyInsertCounter.incrementAndGet() % HISTORY_TRIM_INTERVAL == 0) {
                dao.insertHistory(history)
            } else {
                dao.insertHistoryRaw(history)
            }
        }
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
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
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
}
