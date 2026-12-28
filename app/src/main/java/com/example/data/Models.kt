package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CategoryType(val label: String) {
    LIVE("Ao Vivo"),
    VOD("Filmes / VOD"),
    SERIES("Séries");

    companion object {
        fun safeValueOf(raw: String?): CategoryType =
            entries.firstOrNull { it.name == raw } ?: LIVE
    }
}

enum class StreamType(val label: String) {
    HLS("HLS (.m3u8)"),
    MPEG_TS("MPEG-TS (.ts)"),
    RTMP("RTMP"),
    DASH("DASH (.mpd)"),
    MP4("MP4 / Direct");

    companion object {
        fun safeValueOf(raw: String?): StreamType =
            entries.firstOrNull { it.name == raw } ?: HLS
    }
}

enum class StreamStatus(val label: String) {
    ONLINE("Online"),
    STANDBY("Standby"),
    OFFLINE("Offline");

    companion object {
        fun safeValueOf(raw: String?): StreamStatus =
            entries.firstOrNull { it.name == raw } ?: ONLINE
    }
}

enum class StreamResolution(val label: String) {
    UHD_4K("4K"),
    FHD("FHD"),
    HD("HD"),
    SD("SD");

    val ruleValue: String
        get() = when (this) {
            UHD_4K -> "4K"
            FHD -> "FHD"
            HD -> "HD"
            SD -> "SD"
        }

    companion object {
        fun safeFromRule(raw: String?): StreamResolution =
            entries.firstOrNull { it.ruleValue == raw || it.name == raw } ?: FHD
    }
}

enum class SubscriberStatus(val label: String) {
    ACTIVE("Ativo"),
    TRIAL("Teste"),
    EXPIRED("Expirado"),
    BANNED("Bloqueado");

    companion object {
        fun safeValueOf(raw: String?): SubscriberStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class OutputFormat(val value: String, val label: String) {
    M3U8("m3u8", "HLS (.m3u8)"),
    TS("ts", "MPEG-TS (.ts)"),
    RTMP("rtmp", "RTMP");

    companion object {
        fun safeFromValue(raw: String?): OutputFormat =
            entries.firstOrNull { it.value == raw } ?: M3U8
    }
}

enum class LogSeverity {
    INFO, SUCCESS, WARNING, ERROR;

    companion object {
        fun safeValueOf(raw: String?): LogSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

@Keep
@IgnoreExtraProperties
data class PanelConfig(
    @DocumentId val id: String = "",
    val serverName: String = "Xtream Core BR-01",
    val serverHost: String = "https://panel.xtreamcore.tv",
    val serverPort: Long = 8080L,
    val rtmpPort: Long = 1935L,
    val defaultOutputFormat: String = "m3u8",
    val maxTotalConnections: Long = 5000L,
    val autoExpireEnabled: Boolean = true,
    val defaultTrialHours: Long = 24L,
    val webhookUrl: String? = null,
    val externalAccessEnabled: Boolean = false,
    val externalHost: String? = null,
    val externalPort: Long? = null,
    val useHttpsExternal: Boolean = true,
    val panelLoginRequired: Boolean = false,
    val panelUsername: String? = null,
    val panelPasswordHash: String? = null,
    val panelPasswordSalt: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasPanelCredentials(): Boolean =
        !panelUsername.isNullOrBlank() && !panelPasswordHash.isNullOrBlank() && !panelPasswordSalt.isNullOrBlank()
}

@Keep
@IgnoreExtraProperties
data class ChannelCategory(
    @DocumentId val id: String = "",
    val name: String = "",
    val sortOrder: Long = 0L,
    val categoryType: String = "LIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChannelStream(
    @DocumentId val id: String = "",
    val name: String = "",
    val streamUrl: String = "",
    val backupUrl: String? = null,
    val logoUrl: String? = null,
    val categoryId: String = "",
    val categoryName: String = "",
    val epgChannelId: String? = null,
    val streamType: String = "HLS",
    val status: String = "ONLINE",
    val bitrateKbps: Long = 4500L,
    val resolution: String = "FHD",
    val activeViewers: Long = 0L,
    val transcodeEnabled: Boolean = false,
    val recordEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Bouquet(
    @DocumentId val id: String = "",
    val name: String = "",
    val description: String? = null,
    val channelIds: List<String> = emptyList(),
    val activeEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SubscriberLine(
    @DocumentId val id: String = "",
    val username: String = "",
    val password: String = "",
    val fullName: String? = null,
    val contactNote: String? = null,
    val status: String = "ACTIVE",
    val maxConnections: Long = 1L,
    val activeConnections: Long = 0L,
    val expiresAtEpochMs: Long = 0L,
    val bouquetIds: List<String> = emptyList(),
    val outputFormat: String = "m3u8",
    val autoRenewEnabled: Boolean = false,
    val allowedIps: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isEffectivelyExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        expiresAtEpochMs in 1..nowMs && status != SubscriberStatus.BANNED.name
}

@Keep
@IgnoreExtraProperties
data class ActivityLog(
    @DocumentId val id: String = "",
    val action: String = "",
    val detail: String = "",
    val severity: String = "INFO",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class ParsedM3uEntry(
    val name: String,
    val streamUrl: String,
    val categoryName: String,
    val logoUrl: String?,
    val epgChannelId: String?,
    val streamType: String
)
