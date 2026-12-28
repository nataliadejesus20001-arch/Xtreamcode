package com.example.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

data class StreamProbeResult(
    val reachable: Boolean,
    val httpCode: Int,
    val latencyMs: Long,
    val contentType: String,
    val message: String
)

data class NetworkStatusInfo(
    val label: String,
    val isCellular: Boolean,
    val isWifi: Boolean,
    val isConnected: Boolean
)

data class ExternalXtreamSession(
    val serverBaseUrl: String,
    val username: String,
    val password: String,
    val status: String,
    val maxConnections: String,
    val expiresAtEpochMs: Long,
    val categories: List<ChannelCategory>,
    val channels: List<ChannelStream>
)

object NetworkHelper {
    private val secureRandom = SecureRandom()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    fun getNetworkStatus(context: Context): NetworkStatusInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkStatusInfo("Desconhecido", isCellular = false, isWifi = false, isConnected = false)
        val activeNetwork = cm.activeNetwork
            ?: return NetworkStatusInfo("Offline", isCellular = false, isWifi = false, isConnected = false)
        val caps = cm.getNetworkCapabilities(activeNetwork)
            ?: return NetworkStatusInfo("Offline", isCellular = false, isWifi = false, isConnected = false)

        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isCellular = caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
        val isEthernet = caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        val label = when {
            isVpn && isCellular -> "VPN • 4G/5G"
            isVpn && isWifi -> "VPN • Wi-Fi"
            isWifi -> "Wi-Fi"
            isCellular -> "4G / 5G (Externo)"
            isEthernet -> "Ethernet"
            else -> "Conectado"
        }
        return NetworkStatusInfo(
            label = label,
            isCellular = isCellular,
            isWifi = isWifi,
            isConnected = true
        )
    }

    suspend fun fetchPublicIp(): Result<String> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://api.ipify.org?format=text")
                .header("User-Agent", "XtreamCore/2.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(IllegalStateException("HTTP ${resp.code} ao consultar IP público"))
                }
                val ip = resp.body?.string()?.trim().orEmpty()
                if (ip.isBlank()) {
                    Result.failure(IllegalStateException("Resposta vazia ao detectar IP"))
                } else {
                    Result.success(ip)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun probeStreamUrl(url: String): StreamProbeResult = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (clean.startsWith("rtmp://", true) || clean.startsWith("rtmps://", true)) {
            return@withContext StreamProbeResult(
                reachable = false,
                httpCode = 0,
                latencyMs = 0L,
                contentType = "RTMP",
                message = "Teste HTTP indisponível para RTMP. Use um player RTMP para validar."
            )
        }
        val start = System.currentTimeMillis()
        try {
            val headReq = Request.Builder()
                .url(clean)
                .head()
                .header("User-Agent", "XtreamCore/2.4")
                .build()
            val headResult = runCatching {
                client.newCall(headReq).execute().use { resp ->
                    val latency = System.currentTimeMillis() - start
                    Triple(resp.code, resp.header("Content-Type").orEmpty(), resp.isSuccessful)
                }
            }
            val (code, contentType, ok) = if (headResult.isSuccess && headResult.getOrThrow().third) {
                headResult.getOrThrow()
            } else {
                val getReq = Request.Builder()
                    .url(clean)
                    .get()
                    .header("Range", "bytes=0-1024")
                    .header("User-Agent", "XtreamCore/2.4")
                    .build()
                client.newCall(getReq).execute().use { resp ->
                    Triple(resp.code, resp.header("Content-Type").orEmpty(), resp.isSuccessful || resp.code == 206)
                }
            }
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            StreamProbeResult(
                reachable = ok,
                httpCode = code,
                latencyMs = latency,
                contentType = contentType.ifBlank { "desconhecido" },
                message = if (ok) {
                    "Acessível • HTTP $code • ${latency}ms"
                } else {
                    "Inacessível • HTTP $code • ${latency}ms"
                }
            )
        } catch (e: Exception) {
            val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
            StreamProbeResult(
                reachable = false,
                httpCode = 0,
                latencyMs = latency,
                contentType = "erro",
                message = "Falha de conexão (${e.localizedMessage ?: "timeout"})"
            )
        }
    }

    suspend fun downloadRemoteM3u(url: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val clean = url.trim()
            require(clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                "Informe uma URL HTTP ou HTTPS válida."
            }
            val req = Request.Builder()
                .url(clean)
                .header("User-Agent", "XtreamCore/2.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Erro HTTP ${resp.code} ao baixar a lista.")
                    )
                }
                val body = resp.body ?: return@withContext Result.failure(
                    IllegalStateException("Resposta vazia do servidor.")
                )
                val maxBytes = 5L * 1024L * 1024L
                val source = body.source()
                source.request(maxBytes + 1)
                val text = source.buffer.readUtf8(minOf(source.buffer.size, maxBytes))
                if (text.isBlank()) {
                    Result.failure(IllegalStateException("A lista baixada está vazia."))
                } else {
                    Result.success(text)
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Real External Xtream Codes API Login (player_api.php) ---
    suspend fun authenticateExternalXtream(
        serverUrl: String,
        username: String,
        password: String
    ): Result<ExternalXtreamSession> = withContext(Dispatchers.IO) {
        try {
            val base = M3uHelper.normalizeHost(serverUrl, 80L)
                .removeSuffix(":80")
                .trimEnd('/')
            val encUser = URLEncoder.encode(username.trim(), "UTF-8")
            val encPass = URLEncoder.encode(password.trim(), "UTF-8")
            val authUrl = "$base/player_api.php?username=$encUser&password=$encPass"

            val authJsonStr = executeGetText(authUrl)
                ?: return@withContext Result.failure(IllegalStateException("Servidor não respondeu ao login."))
            val authJson = JSONObject(authJsonStr)
            val userInfo = authJson.optJSONObject("user_info")
                ?: return@withContext Result.failure(IllegalStateException("Resposta inválida do servidor Xtream."))

            val isAuthenticated = userInfo.optInt("auth", 0) == 1 ||
                userInfo.optString("auth", "0") == "1"
            if (!isAuthenticated) {
                return@withContext Result.failure(IllegalStateException("Usuário ou senha inválidos no servidor."))
            }

            val status = userInfo.optString("status", "Active")
            val maxConns = userInfo.optString("max_connections", "1")
            val expSec = userInfo.optString("exp_date", "0").toLongOrNull() ?: 0L
            val expMs = if (expSec > 0L) expSec * 1000L else 0L

            // Fetch live categories
            val catMap = mutableMapOf<String, ChannelCategory>()
            val catJsonStr = runCatching {
                executeGetText("$authUrl&action=get_live_categories")
            }.getOrNull()
            if (!catJsonStr.isNullOrBlank()) {
                val arr = JSONArray(catJsonStr)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("category_id").ifBlank { "cat_$i" }
                    val name = obj.optString("category_name").ifBlank { "Geral" }.take(60)
                    catMap[id] = ChannelCategory(
                        id = id,
                        name = name,
                        sortOrder = i.toLong(),
                        categoryType = CategoryType.LIVE.name
                    )
                }
            }

            // Fetch live streams
            val channels = mutableListOf<ChannelStream>()
            val streamJsonStr = runCatching {
                executeGetText("$authUrl&action=get_live_streams")
            }.getOrNull()
            if (!streamJsonStr.isNullOrBlank()) {
                val arr = JSONArray(streamJsonStr)
                val limit = minOf(arr.length(), 400)
                for (i in 0 until limit) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val streamId = obj.optString("stream_id").ifBlank { continue }
                    val name = obj.optString("name").ifBlank { "Canal $streamId" }.take(80)
                    val catId = obj.optString("category_id").ifBlank { "geral" }
                    val catName = catMap[catId]?.name ?: "Geral"
                    val icon = obj.optString("stream_icon").takeIf { it.isNotBlank() }
                    val epgId = obj.optString("epg_channel_id").takeIf { it.isNotBlank() }
                    val liveUrl = "$base/live/$encUser/$encPass/$streamId.m3u8"
                    channels.add(
                        ChannelStream(
                            id = streamId,
                            name = name,
                            streamUrl = liveUrl,
                            logoUrl = icon,
                            categoryId = catId,
                            categoryName = catName,
                            epgChannelId = epgId,
                            streamType = StreamType.HLS.name,
                            status = StreamStatus.ONLINE.name,
                            bitrateKbps = 0L,
                            resolution = StreamResolution.FHD.ruleValue
                        )
                    )
                }
            }

            Result.success(
                ExternalXtreamSession(
                    serverBaseUrl = base,
                    username = username.trim(),
                    password = password.trim(),
                    status = status,
                    maxConnections = maxConns,
                    expiresAtEpochMs = expMs,
                    categories = catMap.values.sortedBy { it.sortOrder },
                    channels = channels
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // --- Real Webhook HTTP POST (Automation Notifications) ---
    suspend fun sendWebhook(
        webhookUrl: String,
        event: String,
        detail: String,
        serverName: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val clean = webhookUrl.trim()
            require(clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
                "URL de webhook inválida (use http:// ou https://)."
            }
            val payload = JSONObject().apply {
                put("event", event)
                put("detail", detail)
                put("server", serverName)
                put("source", "Xtream Core")
                put("timestamp", System.currentTimeMillis())
            }.toString()
            val body = payload.toRequestBody("application/json; charset=utf-8".toMediaType())
            val req = Request.Builder()
                .url(clean)
                .post(body)
                .header("User-Agent", "XtreamCore/2.4")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    Result.success(resp.code)
                } else {
                    Result.failure(IllegalStateException("Webhook respondeu HTTP ${resp.code}"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun executeGetText(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "XtreamCore/2.4")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("HTTP ${resp.code} em $url")
            }
            return resp.body?.string()
        }
    }

    // --- Salted SHA-256 Hashing for Panel Operator Login ---
    fun generateSalt(): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun hashPanelPassword(password: String, salt: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$salt:$password".toByteArray(Charsets.UTF_8)
        return digest.digest(input).joinToString("") { "%02x".format(it) }
    }

    fun verifyPanelPassword(password: String, salt: String?, expectedHash: String?): Boolean {
        if (salt.isNullOrBlank() || expectedHash.isNullOrBlank()) return false
        val actual = hashPanelPassword(password, salt).toByteArray(Charsets.UTF_8)
        val expected = expectedHash.toByteArray(Charsets.UTF_8)
        return MessageDigest.isEqual(actual, expected)
    }
}
