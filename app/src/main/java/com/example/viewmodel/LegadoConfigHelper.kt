package com.example.viewmodel

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import org.json.JSONObject
import java.net.Inet4Address
import java.net.URLEncoder

object LegadoConfigHelper {

    fun buildConfigJson(ip: String, port: Int): String {
        val requestOptions = JSONObject().apply {
            put("method", "POST")
            put("headers", JSONObject().apply {
                put("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
            })
            put("body", "text={{java.encodeURI(speakText)}}&speed={{speakSpeed}}")
        }.toString().replace("\\/", "/")

        return JSONObject().apply {
            put("name", "TTS转发")
            put("url", "http://${ip}:${port}/api/tts,$requestOptions")
            put("contentType", "audio/wav")
            // 与 README 推荐一致：每秒最多 1 个请求（"100" 会被 Legado 解析为每 100ms 1 次，即 10 req/s）
            put("concurrentRate", "1/1000")
            // 固定 id：重复导入时覆盖同一条记录，而不是每次新增（HttpTTS 以 id 为主键）。
            // 选用非时间戳量级的常量，避免与第三方模板常见的毫秒时间戳 id 撞车
            put("id", 999001001L)
        }.toString(2).replace("\\/", "/")
    }

    fun copyToClipboard(context: Context, json: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Legado TTS Config", json)
        clipboard.setPrimaryClip(clip)
    }

    fun launchImportIntent(context: Context, json: String): Boolean {
        val encodedJson = URLEncoder.encode(json, "UTF-8").replace("+", "%20")
        for (scheme in listOf("legado", "yuedu")) {
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse("$scheme://import/httpTTS?src=$encodedJson")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
            }
        }
        return false
    }

    fun getWifiIpAddress(context: Context): String {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val network = cm?.activeNetwork
            val linkProps = if (network != null) cm.getLinkProperties(network) else null
            val ipv4 = linkProps?.linkAddresses
                ?.mapNotNull { it.address }
                ?.firstOrNull { addr -> addr is Inet4Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress }
                ?.hostAddress
            if (!ipv4.isNullOrBlank() && ipv4 != "0.0.0.0") ipv4 else "127.0.0.1"
        } catch (_: Exception) {
            "127.0.0.1"
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        return try {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    fun openBatteryOptimizationSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        return try {
            val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            try {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }
}
