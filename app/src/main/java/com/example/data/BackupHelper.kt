package com.example.data

import org.json.JSONArray
import org.json.JSONObject

object BackupHelper {

    fun buildPanelBackupJson(
        config: PanelConfig,
        categories: List<ChannelCategory>,
        channels: List<ChannelStream>,
        bouquets: List<Bouquet>,
        subscribers: List<SubscriberLine>
    ): String {
        val root = JSONObject()
        root.put("exportedAt", System.currentTimeMillis())
        root.put("format", "xtream-core-backup-v1")

        // Server config without sensitive password salt/hash
        val cfgObj = JSONObject().apply {
            put("serverName", config.serverName)
            put("serverHost", config.serverHost)
            put("serverPort", config.serverPort)
            put("rtmpPort", config.rtmpPort)
            put("defaultOutputFormat", config.defaultOutputFormat)
            put("maxTotalConnections", config.maxTotalConnections)
            put("autoExpireEnabled", config.autoExpireEnabled)
            put("defaultTrialHours", config.defaultTrialHours)
            put("webhookUrl", config.webhookUrl ?: "")
            put("externalAccessEnabled", config.externalAccessEnabled)
            put("externalHost", config.externalHost ?: "")
            put("externalPort", config.externalPort ?: config.serverPort)
            put("useHttpsExternal", config.useHttpsExternal)
        }
        root.put("config", cfgObj)

        val catsArr = JSONArray()
        categories.forEach { cat ->
            catsArr.put(
                JSONObject().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("sortOrder", cat.sortOrder)
                    put("categoryType", cat.categoryType)
                }
            )
        }
        root.put("categories", catsArr)

        val chArr = JSONArray()
        channels.forEach { ch ->
            chArr.put(
                JSONObject().apply {
                    put("id", ch.id)
                    put("name", ch.name)
                    put("streamUrl", ch.streamUrl)
                    put("backupUrl", ch.backupUrl ?: "")
                    put("logoUrl", ch.logoUrl ?: "")
                    put("categoryId", ch.categoryId)
                    put("categoryName", ch.categoryName)
                    put("epgChannelId", ch.epgChannelId ?: "")
                    put("streamType", ch.streamType)
                    put("status", ch.status)
                    put("bitrateKbps", ch.bitrateKbps)
                    put("resolution", ch.resolution)
                }
            )
        }
        root.put("channels", chArr)

        val bqArr = JSONArray()
        bouquets.forEach { bq ->
            bqArr.put(
                JSONObject().apply {
                    put("id", bq.id)
                    put("name", bq.name)
                    put("description", bq.description ?: "")
                    put("activeEnabled", bq.activeEnabled)
                    put("channelIds", JSONArray(bq.channelIds))
                }
            )
        }
        root.put("bouquets", bqArr)

        val subArr = JSONArray()
        subscribers.forEach { sub ->
            subArr.put(
                JSONObject().apply {
                    put("id", sub.id)
                    put("username", sub.username)
                    put("fullName", sub.fullName ?: "")
                    put("contactNote", sub.contactNote ?: "")
                    put("status", sub.status)
                    put("maxConnections", sub.maxConnections)
                    put("expiresAtEpochMs", sub.expiresAtEpochMs)
                    put("outputFormat", sub.outputFormat)
                    put("autoRenewEnabled", sub.autoRenewEnabled)
                    put("bouquetIds", JSONArray(sub.bouquetIds))
                }
            )
        }
        root.put("subscribers", subArr)

        return root.toString(2)
    }
}
