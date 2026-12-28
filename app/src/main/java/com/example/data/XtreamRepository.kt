package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.concurrent.TimeUnit

class XtreamRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Sessão expirada. Faça login com Google para continuar.")
        if (expectedUserId != null && expectedUserId != uid) {
            throw IllegalStateException("Conta alterada durante a operação.")
        }
        return uid
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    private fun <T> observeSubcollection(
        uid: String,
        subcollection: String,
        queryTransform: (Query) -> Query = { it },
        mapper: (List<DocumentSnapshot>) -> List<T>
    ): Flow<List<T>> = flow {
        val verifiedUid = requireUserId(uid)
        val path = "users/$verifiedUid/$subcollection"
        val baseRef = userRoot(verifiedUid).collection(subcollection)
        emitAll(
            queryTransform(baseRef)
                .snapshots()
                .map { snapshot -> mapper(snapshot.documents) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == verifiedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePanelConfig(uid: String): Flow<PanelConfig> = flow {
        val verifiedUid = requireUserId(uid)
        val docRef = userRoot(verifiedUid).collection("settings").document(PANEL_CONFIG_DOC_ID)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            PanelConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ) ?: PanelConfig(id = PANEL_CONFIG_DOC_ID)
                    } else {
                        PanelConfig(id = PANEL_CONFIG_DOC_ID)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == verifiedUid) {
                        handleFirestoreError(toLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    fun observeCategories(uid: String): Flow<List<ChannelCategory>> =
        observeSubcollection(uid, "categories") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(
                    ChannelCategory::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }.sortedWith(compareBy<ChannelCategory> { it.sortOrder }.thenBy { it.name.lowercase() })
        }

    fun observeChannels(uid: String): Flow<List<ChannelStream>> =
        observeSubcollection(uid, "channels") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(
                    ChannelStream::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }.sortedBy { it.name.lowercase() }
        }

    fun observeBouquets(uid: String): Flow<List<Bouquet>> =
        observeSubcollection(uid, "bouquets") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(
                    Bouquet::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }.sortedBy { it.name.lowercase() }
        }

    fun observeSubscribers(uid: String): Flow<List<SubscriberLine>> =
        observeSubcollection(uid, "subscribers") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(
                    SubscriberLine::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }
        }

    fun observeLogs(uid: String): Flow<List<ActivityLog>> =
        observeSubcollection(uid, "logs") { docs ->
            docs.mapNotNull { doc ->
                doc.toObject(
                    ActivityLog::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }.sortedByDescending { it.createdAt?.toDate()?.time ?: 0L }.take(40)
        }

    private suspend fun writeLogInternal(uid: String, action: String, detail: String, severity: LogSeverity) {
        try {
            val docRef = userRoot(uid).collection("logs").document()
            docRef.set(
                mapOf(
                    "action" to action.take(80),
                    "detail" to detail.take(300),
                    "severity" to severity.name,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "users/$uid/logs")
        }
    }

    // --- Panel Config ---
    suspend fun savePanelConfig(uid: String, config: PanelConfig): Result<Unit> {
        val path = "users/$uid/settings/$PANEL_CONFIG_DOC_ID"
        return try {
            val verifiedUid = requireUserId(uid)
            val serverName = config.serverName.trim()
            val serverHost = config.serverHost.trim()
            require(serverName.length in 2..60) { "Nome do servidor deve ter entre 2 e 60 caracteres." }
            require(serverHost.length in 4..200) { "Host do servidor deve ter entre 4 e 200 caracteres." }
            require(config.serverPort in 1..65535) { "Porta HTTP inválida (1–65535)." }
            require(config.rtmpPort in 1..65535) { "Porta RTMP inválida (1–65535)." }
            require(config.maxTotalConnections in 1..100000) { "Limite de conexões inválido." }
            require(config.defaultTrialHours in 1..168) { "Horas de teste devem estar entre 1 e 168." }

            val docRef = userRoot(verifiedUid).collection("settings").document(PANEL_CONFIG_DOC_ID)
            val exists = docRef.get().await().exists()
            val baseFields = mutableMapOf<String, Any?>(
                "serverName" to serverName,
                "serverHost" to serverHost,
                "serverPort" to config.serverPort,
                "rtmpPort" to config.rtmpPort,
                "defaultOutputFormat" to OutputFormat.safeFromValue(config.defaultOutputFormat).value,
                "maxTotalConnections" to config.maxTotalConnections,
                "autoExpireEnabled" to config.autoExpireEnabled,
                "defaultTrialHours" to config.defaultTrialHours,
                "webhookUrl" to config.webhookUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500),
                "externalAccessEnabled" to config.externalAccessEnabled,
                "externalHost" to config.externalHost?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                "externalPort" to config.externalPort?.takeIf { it in 1..65535 },
                "useHttpsExternal" to config.useHttpsExternal,
                "panelLoginRequired" to config.panelLoginRequired,
                "panelUsername" to config.panelUsername?.trim()?.takeIf { it.length in 3..40 },
                "panelPasswordHash" to config.panelPasswordHash?.takeIf { it.isNotBlank() }?.take(128),
                "panelPasswordSalt" to config.panelPasswordSalt?.takeIf { it.isNotBlank() }?.take(64),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                val updateMap = baseFields.filterValues { it != null }
                docRef.update(updateMap).await()
            } else {
                baseFields["createdAt"] = FieldValue.serverTimestamp()
                val createMap = baseFields.filterValues { it != null }
                docRef.set(createMap).await()
            }
            writeLogInternal(verifiedUid, "CONFIG_SERVIDOR", "Configuração '$serverName' atualizada", LogSeverity.INFO)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Categories ---
    suspend fun saveCategory(uid: String, category: ChannelCategory): Result<String> {
        val isCreate = category.id.isBlank()
        val path = "users/$uid/categories/${category.id.ifBlank { "new" }}"
        return try {
            val verifiedUid = requireUserId(uid)
            val cleanName = category.name.trim()
            require(cleanName.length in 1..60) { "Nome da categoria obrigatório (máx. 60 caracteres)." }
            val col = userRoot(verifiedUid).collection("categories")
            val docRef = if (isCreate) col.document() else col.document(category.id)
            val map = mutableMapOf<String, Any>(
                "name" to cleanName,
                "sortOrder" to category.sortOrder.coerceIn(0L, 9999L),
                "categoryType" to CategoryType.safeValueOf(category.categoryType).name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                map["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(map).await()
                writeLogInternal(verifiedUid, "CATEGORIA_CRIADA", "Categoria '$cleanName' criada", LogSeverity.SUCCESS)
            } else {
                docRef.update(map).await()
                writeLogInternal(verifiedUid, "CATEGORIA_EDITADA", "Categoria '$cleanName' atualizada", LogSeverity.INFO)
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(uid: String, category: ChannelCategory): Result<Unit> {
        val path = "users/$uid/categories/${category.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(category.id.isNotBlank())
            userRoot(verifiedUid).collection("categories").document(category.id).delete().await()
            writeLogInternal(verifiedUid, "CATEGORIA_EXCLUIDA", "Categoria '${category.name}' removida", LogSeverity.WARNING)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Channels ---
    suspend fun saveChannel(uid: String, channel: ChannelStream): Result<String> {
        val isCreate = channel.id.isBlank()
        val path = "users/$uid/channels/${channel.id.ifBlank { "new" }}"
        return try {
            val verifiedUid = requireUserId(uid)
            val cleanName = channel.name.trim()
            val cleanUrl = channel.streamUrl.trim()
            val cleanCatId = channel.categoryId.trim().ifBlank { "geral" }
            val cleanCatName = channel.categoryName.trim().ifBlank { "Geral" }
            require(cleanName.length in 1..80) { "Nome do canal obrigatório (máx. 80 caracteres)." }
            require(cleanUrl.length in 5..1000) { "URL da fonte de stream inválida." }

            val col = userRoot(verifiedUid).collection("channels")
            val docRef = if (isCreate) col.document() else col.document(channel.id)
            val rawMap = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "streamUrl" to cleanUrl,
                "backupUrl" to channel.backupUrl?.trim()?.takeIf { it.isNotBlank() }?.take(1000),
                "logoUrl" to channel.logoUrl?.trim()?.takeIf { it.isNotBlank() }?.take(1000),
                "categoryId" to cleanCatId.take(128),
                "categoryName" to cleanCatName.take(60),
                "epgChannelId" to channel.epgChannelId?.trim()?.takeIf { it.isNotBlank() }?.take(120),
                "streamType" to StreamType.safeValueOf(channel.streamType).name,
                "status" to StreamStatus.safeValueOf(channel.status).name,
                "bitrateKbps" to channel.bitrateKbps.coerceIn(0L, 100000L),
                "resolution" to StreamResolution.safeFromRule(channel.resolution).ruleValue,
                "activeViewers" to channel.activeViewers.coerceIn(0L, 100000L),
                "transcodeEnabled" to channel.transcodeEnabled,
                "recordEnabled" to channel.recordEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                rawMap["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(rawMap.filterValues { it != null }).await()
                writeLogInternal(verifiedUid, "FONTE_CRIADA", "Canal '$cleanName' adicionado", LogSeverity.SUCCESS)
            } else {
                docRef.update(rawMap.filterValues { it != null }).await()
                writeLogInternal(verifiedUid, "FONTE_ATUALIZADA", "Canal '$cleanName' atualizado", LogSeverity.INFO)
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleChannelStatus(uid: String, channel: ChannelStream, newStatus: StreamStatus): Result<Unit> {
        val path = "users/$uid/channels/${channel.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(channel.id.isNotBlank())
            userRoot(verifiedUid).collection("channels").document(channel.id)
                .update(
                    mapOf(
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            writeLogInternal(
                verifiedUid,
                "STATUS_CANAL",
                "'${channel.name}' alterado para ${newStatus.label}",
                if (newStatus == StreamStatus.OFFLINE) LogSeverity.WARNING else LogSeverity.INFO
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChannel(uid: String, channel: ChannelStream): Result<Unit> {
        val path = "users/$uid/channels/${channel.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(channel.id.isNotBlank())
            userRoot(verifiedUid).collection("channels").document(channel.id).delete().await()
            writeLogInternal(verifiedUid, "FONTE_EXCLUIDA", "Canal '${channel.name}' removido", LogSeverity.WARNING)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun importParsedChannels(
        uid: String,
        entries: List<ParsedM3uEntry>,
        existingCategories: List<ChannelCategory>,
        existingChannels: List<ChannelStream>,
        maxImportCount: Int = 300
    ): Result<Pair<Int, Int>> {
        val path = "users/$uid/channels"
        return try {
            val verifiedUid = requireUserId(uid)
            val validEntries = entries.take(maxImportCount)
            require(validEntries.isNotEmpty()) { "Nenhuma fonte válida encontrada na playlist." }

            val existingUrls = existingChannels.map { it.streamUrl.trim() }.toSet()
            val toImport = validEntries.filter { it.streamUrl.trim() !in existingUrls }
            if (toImport.isEmpty()) {
                return Result.success(0 to 0)
            }

            val categoryMap = existingCategories.associateBy { it.name.lowercase() }.toMutableMap()
            var nextSort = (existingCategories.maxOfOrNull { it.sortOrder } ?: 0L) + 1L
            var createdCategoriesCount = 0

            val pendingOps = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            toImport.forEach { entry ->
                val cleanCatName = entry.categoryName.trim().ifBlank { "Geral" }.take(60)
                val catKey = cleanCatName.lowercase()
                val category = categoryMap.getOrPut(catKey) {
                    val catRef = userRoot(verifiedUid).collection("categories").document()
                    val catPayload = mapOf<String, Any>(
                        "name" to cleanCatName,
                        "sortOrder" to nextSort++,
                        "categoryType" to CategoryType.LIVE.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    pendingOps.add(catRef to catPayload)
                    createdCategoriesCount++
                    ChannelCategory(
                        id = catRef.id,
                        name = cleanCatName,
                        sortOrder = nextSort - 1
                    )
                }

                val chRef = userRoot(verifiedUid).collection("channels").document()
                val chPayload = mutableMapOf<String, Any?>(
                    "name" to entry.name.take(80),
                    "streamUrl" to entry.streamUrl.take(1000),
                    "logoUrl" to entry.logoUrl?.takeIf { it.isNotBlank() }?.take(1000),
                    "categoryId" to category.id,
                    "categoryName" to category.name.take(60),
                    "epgChannelId" to entry.epgChannelId?.takeIf { it.isNotBlank() }?.take(120),
                    "streamType" to StreamType.safeValueOf(entry.streamType).name,
                    "status" to StreamStatus.ONLINE.name,
                    "bitrateKbps" to 4500L,
                    "resolution" to StreamResolution.FHD.ruleValue,
                    "activeViewers" to 0L,
                    "transcodeEnabled" to false,
                    "recordEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                pendingOps.add(chRef to chPayload)
            }

            // Commit in chunks of 400 to respect Firestore 500-op batch limit
            pendingOps.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.set(ref, payload) }
                batch.commit().await()
            }

            writeLogInternal(
                verifiedUid,
                "IMPORTACAO_M3U",
                "${toImport.size} canal(is) e $createdCategoriesCount categoria(s) organizados automaticamente",
                LogSeverity.SUCCESS
            )
            Result.success(toImport.size to createdCategoriesCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /** Automatically creates missing categories from existing channels and links channel.categoryId cleanly. */
    suspend fun reorganizeChannelsByCategory(
        uid: String,
        channels: List<ChannelStream>,
        existingCategories: List<ChannelCategory>
    ): Result<Pair<Int, Int>> {
        val path = "users/$uid/categories"
        return try {
            val verifiedUid = requireUserId(uid)
            if (channels.isEmpty()) return Result.success(0 to 0)

            val categoryMap = existingCategories.associateBy { it.name.lowercase() }.toMutableMap()
            var nextSort = (existingCategories.maxOfOrNull { it.sortOrder } ?: 0L) + 1L
            var createdCats = 0
            var linkedChannels = 0

            val writes = mutableListOf<Triple<Boolean, com.google.firebase.firestore.DocumentReference, Map<String, Any>>>()

            channels.forEach { ch ->
                val cleanCatName = ch.categoryName.trim().ifBlank { "Geral" }.take(60)
                val key = cleanCatName.lowercase()
                val category = categoryMap.getOrPut(key) {
                    val catRef = userRoot(verifiedUid).collection("categories").document()
                    writes.add(
                        Triple(
                            true,
                            catRef,
                            mapOf(
                                "name" to cleanCatName,
                                "sortOrder" to nextSort++,
                                "categoryType" to CategoryType.LIVE.name,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    )
                    createdCats++
                    ChannelCategory(id = catRef.id, name = cleanCatName, sortOrder = nextSort - 1)
                }

                if (ch.categoryId != category.id || ch.categoryName != category.name) {
                    val chRef = userRoot(verifiedUid).collection("channels").document(ch.id)
                    writes.add(
                        Triple(
                            false,
                            chRef,
                            mapOf(
                                "categoryId" to category.id,
                                "categoryName" to category.name,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    )
                    linkedChannels++
                }
            }

            if (writes.isEmpty()) return Result.success(0 to 0)

            writes.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { (isSet, ref, payload) ->
                    if (isSet) batch.set(ref, payload) else batch.update(ref, payload)
                }
                batch.commit().await()
            }

            writeLogInternal(
                verifiedUid,
                "REORGANIZAR_CATEGORIAS",
                "$createdCats categoria(s) criada(s), $linkedChannels canal(is) vinculado(s)",
                LogSeverity.SUCCESS
            )
            Result.success(createdCats to linkedChannels)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun batchUpdateChannelStatuses(
        uid: String,
        updates: Map<String, StreamStatus>
    ): Result<Int> {
        val path = "users/$uid/channels"
        return try {
            val verifiedUid = requireUserId(uid)
            if (updates.isEmpty()) return Result.success(0)
            val entries = updates.entries.toList()
            for (chunk in entries.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { (id, status) ->
                    val ref = userRoot(verifiedUid).collection("channels").document(id)
                    batch.update(
                        ref,
                        mapOf(
                            "status" to status.name,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                batch.commit().await()
            }
            val onlineCount = updates.values.count { it == StreamStatus.ONLINE }
            val offlineCount = updates.values.count { it == StreamStatus.OFFLINE }
            writeLogInternal(
                verifiedUid,
                "SAUDE_FONTES",
                "Varredura HTTP: $onlineCount online, $offlineCount offline",
                if (offlineCount > 0) LogSeverity.WARNING else LogSeverity.SUCCESS
            )
            Result.success(entries.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun removeDuplicateChannels(uid: String, channels: List<ChannelStream>): Result<Int> {
        val path = "users/$uid/channels"
        return try {
            val verifiedUid = requireUserId(uid)
            val seen = mutableSetOf<String>()
            val duplicates = mutableListOf<ChannelStream>()
            channels.forEach { ch ->
                val normalized = ch.streamUrl.trim().lowercase()
                if (!seen.add(normalized)) {
                    duplicates.add(ch)
                }
            }
            if (duplicates.isEmpty()) return Result.success(0)
            for (chunk in duplicates.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { dup ->
                    batch.delete(userRoot(verifiedUid).collection("channels").document(dup.id))
                }
                batch.commit().await()
            }
            writeLogInternal(
                verifiedUid,
                "LIMPEZA_DUPLICADOS",
                "${duplicates.size} fonte(s) duplicada(s) removida(s)",
                LogSeverity.INFO
            )
            Result.success(duplicates.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun clearLogs(uid: String, logs: List<ActivityLog>): Result<Int> {
        val path = "users/$uid/logs"
        return try {
            val verifiedUid = requireUserId(uid)
            val targetIds = logs.map { it.id }.filter { it.isNotBlank() }
            if (targetIds.isEmpty()) return Result.success(0)
            for (chunk in targetIds.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.delete(userRoot(verifiedUid).collection("logs").document(id))
                }
                batch.commit().await()
            }
            Result.success(targetIds.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Bouquets ---
    suspend fun saveBouquet(uid: String, bouquet: Bouquet): Result<String> {
        val isCreate = bouquet.id.isBlank()
        val path = "users/$uid/bouquets/${bouquet.id.ifBlank { "new" }}"
        return try {
            val verifiedUid = requireUserId(uid)
            val cleanName = bouquet.name.trim()
            require(cleanName.length in 1..80) { "Nome do buquê obrigatório (máx. 80 caracteres)." }
            val col = userRoot(verifiedUid).collection("bouquets")
            val docRef = if (isCreate) col.document() else col.document(bouquet.id)
            val rawMap = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "description" to bouquet.description?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                "channelIds" to bouquet.channelIds.distinct().take(500),
                "activeEnabled" to bouquet.activeEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                rawMap["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(rawMap.filterValues { it != null }).await()
                writeLogInternal(verifiedUid, "BUQUE_CRIADO", "Buquê '$cleanName' criado (${bouquet.channelIds.size} canais)", LogSeverity.SUCCESS)
            } else {
                docRef.update(rawMap.filterValues { it != null }).await()
                writeLogInternal(verifiedUid, "BUQUE_EDITADO", "Buquê '$cleanName' atualizado", LogSeverity.INFO)
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleBouquetActive(uid: String, bouquet: Bouquet, active: Boolean): Result<Unit> {
        val path = "users/$uid/bouquets/${bouquet.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(bouquet.id.isNotBlank())
            userRoot(verifiedUid).collection("bouquets").document(bouquet.id)
                .update(
                    mapOf(
                        "activeEnabled" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            writeLogInternal(
                verifiedUid,
                "BUQUE_STATUS",
                "Buquê '${bouquet.name}' ${if (active) "ativado" else "desativado"}",
                LogSeverity.INFO
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBouquet(uid: String, bouquet: Bouquet): Result<Unit> {
        val path = "users/$uid/bouquets/${bouquet.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(bouquet.id.isNotBlank())
            userRoot(verifiedUid).collection("bouquets").document(bouquet.id).delete().await()
            writeLogInternal(verifiedUid, "BUQUE_EXCLUIDO", "Buquê '${bouquet.name}' removido", LogSeverity.WARNING)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Subscribers ---
    suspend fun saveSubscriber(uid: String, subscriber: SubscriberLine): Result<String> {
        val isCreate = subscriber.id.isBlank()
        val path = "users/$uid/subscribers/${subscriber.id.ifBlank { "new" }}"
        return try {
            val verifiedUid = requireUserId(uid)
            val cleanUser = subscriber.username.trim()
            val cleanPass = subscriber.password.trim()
            require(cleanUser.length in 3..40 && cleanUser.matches(Regex("^[a-zA-Z0-9_.\\-]+$"))) {
                "Usuário inválido (3–40 chars: letras, números, _, ., -)."
            }
            require(cleanPass.length in 4..64) { "Senha deve ter entre 4 e 64 caracteres." }
            require(subscriber.maxConnections in 1..20) { "Conexões simultâneas entre 1 e 20." }

            val col = userRoot(verifiedUid).collection("subscribers")
            val docRef = if (isCreate) col.document() else col.document(subscriber.id)
            val rawMap = mutableMapOf<String, Any?>(
                "username" to cleanUser,
                "password" to cleanPass,
                "fullName" to subscriber.fullName?.trim()?.takeIf { it.isNotBlank() }?.take(100),
                "contactNote" to subscriber.contactNote?.trim()?.takeIf { it.isNotBlank() }?.take(200),
                "status" to SubscriberStatus.safeValueOf(subscriber.status).name,
                "maxConnections" to subscriber.maxConnections.coerceIn(1L, 20L),
                "activeConnections" to subscriber.activeConnections.coerceIn(0L, 20L),
                "expiresAtEpochMs" to subscriber.expiresAtEpochMs.coerceAtLeast(0L),
                "bouquetIds" to subscriber.bouquetIds.distinct().take(50),
                "outputFormat" to OutputFormat.safeFromValue(subscriber.outputFormat).value,
                "autoRenewEnabled" to subscriber.autoRenewEnabled,
                "allowedIps" to subscriber.allowedIps?.trim()?.takeIf { it.isNotBlank() }?.take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isCreate) {
                rawMap["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(rawMap.filterValues { it != null }).await()
                writeLogInternal(verifiedUid, "ASSINANTE_CRIADO", "Linha '$cleanUser' provisionada", LogSeverity.SUCCESS)
            } else {
                docRef.update(rawMap.filterValues { it != null }).await()
                writeLogInternal(verifiedUid, "ASSINANTE_EDITADO", "Linha '$cleanUser' atualizada", LogSeverity.INFO)
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun extendSubscriberDays(uid: String, subscriber: SubscriberLine, days: Long): Result<Unit> {
        val path = "users/$uid/subscribers/${subscriber.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(subscriber.id.isNotBlank())
            val now = System.currentTimeMillis()
            val base = if (subscriber.expiresAtEpochMs > now) subscriber.expiresAtEpochMs else now
            val newExpiry = base + TimeUnit.DAYS.toMillis(days)
            val newStatus = if (subscriber.status == SubscriberStatus.BANNED.name) {
                SubscriberStatus.BANNED.name
            } else {
                SubscriberStatus.ACTIVE.name
            }
            userRoot(verifiedUid).collection("subscribers").document(subscriber.id)
                .update(
                    mapOf(
                        "expiresAtEpochMs" to newExpiry,
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            writeLogInternal(
                verifiedUid,
                "LINHA_RENOVADA",
                "Assinante '${subscriber.username}' estendido em +${days} dias",
                LogSeverity.SUCCESS
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setSubscriberStatus(
        uid: String,
        subscriber: SubscriberLine,
        status: SubscriberStatus
    ): Result<Unit> {
        val path = "users/$uid/subscribers/${subscriber.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(subscriber.id.isNotBlank())
            userRoot(verifiedUid).collection("subscribers").document(subscriber.id)
                .update(
                    mapOf(
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            writeLogInternal(
                verifiedUid,
                "STATUS_ASSINANTE",
                "Linha '${subscriber.username}' marcada como ${status.label}",
                if (status == SubscriberStatus.BANNED || status == SubscriberStatus.EXPIRED) LogSeverity.WARNING else LogSeverity.INFO
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSubscriber(uid: String, subscriber: SubscriberLine): Result<Unit> {
        val path = "users/$uid/subscribers/${subscriber.id}"
        return try {
            val verifiedUid = requireUserId(uid)
            require(subscriber.id.isNotBlank())
            userRoot(verifiedUid).collection("subscribers").document(subscriber.id).delete().await()
            writeLogInternal(verifiedUid, "ASSINANTE_EXCLUIDO", "Linha '${subscriber.username}' excluída", LogSeverity.WARNING)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /** Automated sweep: marks overdue ACTIVE/TRIAL subscribers as EXPIRED or auto-renews those with autoRenewEnabled. */
    suspend fun runAutomationSweep(uid: String, subscribers: List<SubscriberLine>): Result<Pair<Int, Int>> {
        val path = "users/$uid/subscribers"
        return try {
            val verifiedUid = requireUserId(uid)
            val now = System.currentTimeMillis()
            val overdue = subscribers.filter {
                it.expiresAtEpochMs in 1..now &&
                    (it.status == SubscriberStatus.ACTIVE.name || it.status == SubscriberStatus.TRIAL.name)
            }
            if (overdue.isEmpty()) return Result.success(0 to 0)

            var expiredCount = 0
            var renewedCount = 0
            for (chunk in overdue.chunked(400)) {
                val batch = db.batch()
                chunk.forEach { sub ->
                    val ref = userRoot(verifiedUid).collection("subscribers").document(sub.id)
                    if (sub.autoRenewEnabled && sub.status == SubscriberStatus.ACTIVE.name) {
                        val newExpiry = now + TimeUnit.DAYS.toMillis(30L)
                        batch.update(
                            ref,
                            mapOf(
                                "expiresAtEpochMs" to newExpiry,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        renewedCount++
                    } else {
                        batch.update(
                            ref,
                            mapOf(
                                "status" to SubscriberStatus.EXPIRED.name,
                                "activeConnections" to 0L,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        expiredCount++
                    }
                }
                batch.commit().await()
            }
            writeLogInternal(
                verifiedUid,
                "AUTOMACAO_VARREDURA",
                "$renewedCount renovada(s), $expiredCount expirada(s) automaticamente",
                LogSeverity.INFO
            )
            Result.success(renewedCount to expiredCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val PANEL_CONFIG_DOC_ID = "panel"
    }
}
