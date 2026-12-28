package com.example.data

import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

object M3uHelper {
    private val secureRandom = SecureRandom()
    private const val PASSWORD_CHARS = "abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val USERNAME_CHARS = "abcdefghjkmnpqrstuvwxyz23456789"

    private val tvgIdRegex = Regex("""tvg-id="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val tvgLogoRegex = Regex("""tvg-logo="([^"]*)"""", RegexOption.IGNORE_CASE)
    private val groupTitleRegex = Regex("""group-title="([^"]*)"""", RegexOption.IGNORE_CASE)

    fun generateUsername(prefix: String = "xc"): String {
        val cleanPrefix = prefix.lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
            .take(6)
            .ifBlank { "xc" }
        val suffix = (1..6).map { USERNAME_CHARS[secureRandom.nextInt(USERNAME_CHARS.length)] }.joinToString("")
        return "${cleanPrefix}_$suffix"
    }

    fun generatePassword(length: Int = 10): String =
        (1..length).map { PASSWORD_CHARS[secureRandom.nextInt(PASSWORD_CHARS.length)] }.joinToString("")

    fun detectStreamType(url: String): String {
        val lower = url.trim().lowercase(Locale.ROOT)
        return when {
            lower.startsWith("rtmp://") || lower.startsWith("rtmps://") -> StreamType.RTMP.name
            lower.contains(".m3u8") || lower.contains("/hls/") -> StreamType.HLS.name
            lower.contains(".mpd") -> StreamType.DASH.name
            lower.endsWith(".ts") || lower.contains("output=ts") -> StreamType.MPEG_TS.name
            lower.contains(".mp4") || lower.contains(".mkv") -> StreamType.MP4.name
            else -> StreamType.HLS.name
        }
    }

    fun normalizeHost(host: String, port: Long): String {
        val trimmed = host.trim().trimEnd('/')
        if (trimmed.isBlank()) return "https://panel.xtreamcore.tv"
        val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val withoutScheme = withScheme.substringAfter("://")
        return if (withoutScheme.contains(":") || port == 80L || port == 443L) {
            withScheme
        } else {
            "$withScheme:$port"
        }
    }

    fun resolveActiveBaseUrl(config: PanelConfig, preferExternal: Boolean = false): String {
        val extHost = config.externalHost?.trim().orEmpty()
        if ((preferExternal || config.externalAccessEnabled) && extHost.isNotBlank()) {
            val scheme = if (config.useHttpsExternal) "https://" else "http://"
            val cleaned = extHost
                .removePrefix("https://")
                .removePrefix("http://")
                .trimEnd('/')
            val port = config.externalPort ?: config.serverPort
            val needsPort = !cleaned.contains(":") &&
                !((config.useHttpsExternal && port == 443L) || (!config.useHttpsExternal && port == 80L))
            return if (needsPort) "$scheme$cleaned:$port" else "$scheme$cleaned"
        }
        return normalizeHost(config.serverHost, config.serverPort)
    }

    fun buildM3uPlusUrl(
        config: PanelConfig,
        subscriber: SubscriberLine,
        preferExternal: Boolean = false
    ): String {
        val base = resolveActiveBaseUrl(config, preferExternal)
        val format = subscriber.outputFormat.ifBlank { config.defaultOutputFormat }
        return "$base/get.php?username=${subscriber.username}&password=${subscriber.password}&type=m3u_plus&output=$format"
    }

    fun buildPlayerApiUrl(
        config: PanelConfig,
        subscriber: SubscriberLine,
        preferExternal: Boolean = false
    ): String {
        val base = resolveActiveBaseUrl(config, preferExternal)
        return "$base/player_api.php?username=${subscriber.username}&password=${subscriber.password}"
    }

    fun buildDirectStreamUrl(
        config: PanelConfig,
        subscriber: SubscriberLine,
        channelId: String,
        preferExternal: Boolean = false
    ): String {
        val base = resolveActiveBaseUrl(config, preferExternal)
        val format = subscriber.outputFormat.ifBlank { config.defaultOutputFormat }
        return "$base/live/${subscriber.username}/${subscriber.password}/$channelId.$format"
    }

    fun exportM3uPlaylist(channels: List<ChannelStream>): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        channels.forEach { ch ->
            val tvgId = ch.epgChannelId.orEmpty()
            val logo = ch.logoUrl.orEmpty()
            sb.appendLine(
                """#EXTINF:-1 tvg-id="$tvgId" tvg-logo="$logo" group-title="${ch.categoryName}",${ch.name}"""
            )
            sb.appendLine(ch.streamUrl)
        }
        return sb.toString()
    }

    fun parseM3uPlaylist(rawText: String, defaultCategory: String = "Geral"): List<ParsedM3uEntry> {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val results = mutableListOf<ParsedM3uEntry>()
        var pendingMeta: String? = null

        for (line in lines) {
            if (line.startsWith("#EXTINF", ignoreCase = true)) {
                pendingMeta = line
            } else if (!line.startsWith("#") &&
                (line.startsWith("http://", true) ||
                    line.startsWith("https://", true) ||
                    line.startsWith("rtmp://", true) ||
                    line.startsWith("rtmps://", true))
            ) {
                val meta = pendingMeta
                val name = meta?.substringAfterLast(",")?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?: "Canal ${results.size + 1}"
                val category = meta?.let { groupTitleRegex.find(it)?.groupValues?.getOrNull(1) }
                    ?.trim()?.takeIf { it.isNotBlank() }
                    ?: defaultCategory
                val logo = meta?.let { tvgLogoRegex.find(it)?.groupValues?.getOrNull(1) }
                    ?.trim()?.takeIf { it.isNotBlank() }
                val epgId = meta?.let { tvgIdRegex.find(it)?.groupValues?.getOrNull(1) }
                    ?.trim()?.takeIf { it.isNotBlank() }

                results.add(
                    ParsedM3uEntry(
                        name = name.take(80),
                        streamUrl = line.take(1000),
                        categoryName = category.take(60),
                        logoUrl = logo?.take(1000),
                        epgChannelId = epgId?.take(120),
                        streamType = detectStreamType(line)
                    )
                )
                pendingMeta = null
            }
        }
        return results
    }

    /** Public, open-access adaptive HLS streams for testing live ExoPlayer playback. */
    val publicTestStreams: List<ParsedM3uEntry> = listOf(
        ParsedM3uEntry(
            name = "Mux Adaptive Live (FHD)",
            streamUrl = "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8",
            categoryName = "Testes HLS",
            logoUrl = null,
            epgChannelId = "mux.test.hd",
            streamType = StreamType.HLS.name
        ),
        ParsedM3uEntry(
            name = "Apple BipBop fMP4 (HD)",
            streamUrl = "https://devstreaming-cdn.apple.com/videos/streaming/examples/img_bipbop_adv_example_fmp4/master.m3u8",
            categoryName = "Testes HLS",
            logoUrl = null,
            epgChannelId = "apple.bipbop.hd",
            streamType = StreamType.HLS.name
        ),
        ParsedM3uEntry(
            name = "Akamai Live Signal (HLS)",
            streamUrl = "https://cph-p2p-msl.akamaized.net/hls/live/2000341/test/master.m3u8",
            categoryName = "Ao Vivo 24h",
            logoUrl = null,
            epgChannelId = "akamai.live.01",
            streamType = StreamType.HLS.name
        )
    )

    fun formatEpochDate(epochMs: Long): String {
        if (epochMs <= 0L) return "Sem validade"
        val formatter = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("pt-BR"))
        return formatter.format(Date(epochMs))
    }

    fun formatShortDate(epochMs: Long): String {
        if (epochMs <= 0L) return "--"
        val formatter = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))
        return formatter.format(Date(epochMs))
    }

    fun daysRemaining(epochMs: Long, nowMs: Long = System.currentTimeMillis()): Long {
        if (epochMs <= 0L) return 0L
        val diff = epochMs - nowMs
        return if (diff <= 0L) 0L else TimeUnit.MILLISECONDS.toDays(diff) + 1L
    }

    fun formatRelativeTime(date: Date?): String {
        if (date == null) return "agora"
        val diffMs = (System.currentTimeMillis() - date.time).coerceAtLeast(0L)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(diffMs)
        val hours = TimeUnit.MILLISECONDS.toHours(diffMs)
        val days = TimeUnit.MILLISECONDS.toDays(diffMs)
        return when {
            minutes < 1 -> "agora"
            minutes < 60 -> "há ${minutes}min"
            hours < 24 -> "há ${hours}h"
            else -> "há ${days}d"
        }
    }

    fun formatBitrate(kbps: Long): String = when {
        kbps >= 1000 -> String.format(Locale.US, "%.1f Mbps", kbps / 1000.0)
        kbps > 0 -> "$kbps kbps"
        else -> "Auto"
    }
}
