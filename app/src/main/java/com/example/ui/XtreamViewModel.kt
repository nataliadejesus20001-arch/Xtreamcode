package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ActivityLog
import com.example.data.Bouquet
import com.example.data.ChannelCategory
import com.example.data.ChannelStream
import com.example.data.M3uHelper
import com.example.data.NetworkHelper
import com.example.data.PanelConfig
import com.example.data.ParsedM3uEntry
import com.example.data.StreamProbeResult
import com.example.data.StreamStatus
import com.example.data.SubscriberLine
import com.example.data.SubscriberStatus
import com.example.data.XtreamRepository
import com.example.data.BackupHelper
import com.example.data.friendlyMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class PanelKpis(
    val totalChannels: Int = 0,
    val onlineChannels: Int = 0,
    val totalSubscribers: Int = 0,
    val activeSubscribers: Int = 0,
    val trialSubscribers: Int = 0,
    val expiredSubscribers: Int = 0,
    val activeConnections: Long = 0L,
    val maxConnections: Long = 5000L,
    val totalBitrateMbps: Double = 0.0,
    val totalBouquets: Int = 0
)

class XtreamViewModel(
    private val repository: XtreamRepository,
    val currentUserId: String
) : ViewModel() {

    private val _snackbarEvents = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<String> = _snackbarEvents.asSharedFlow()

    private val _playingChannel = MutableStateFlow<ChannelStream?>(null)
    val playingChannel: StateFlow<ChannelStream?> = _playingChannel.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _probeResults = MutableStateFlow<Map<String, StreamProbeResult>>(emptyMap())
    val probeResults: StateFlow<Map<String, StreamProbeResult>> = _probeResults.asStateFlow()

    private val _probingChannelIds = MutableStateFlow<Set<String>>(emptySet())
    val probingChannelIds: StateFlow<Set<String>> = _probingChannelIds.asStateFlow()

    private val _publicIp = MutableStateFlow<String?>(null)
    val publicIp: StateFlow<String?> = _publicIp.asStateFlow()

    private val _isFetchingIp = MutableStateFlow(false)
    val isFetchingIp: StateFlow<Boolean> = _isFetchingIp.asStateFlow()

    private val _isProbingAll = MutableStateFlow(false)
    val isProbingAll: StateFlow<Boolean> = _isProbingAll.asStateFlow()

    private val _probeProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val probeProgress: StateFlow<Pair<Int, Int>?> = _probeProgress.asStateFlow()

    private val _isTestingWebhook = MutableStateFlow(false)
    val isTestingWebhook: StateFlow<Boolean> = _isTestingWebhook.asStateFlow()

    private fun <T> Flow<T>.toUiState(tag: String, label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(tag, "Error observing $label", root)
                emit(UiState.Error(root.friendlyMessage()))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val panelConfigState: StateFlow<UiState<PanelConfig>> =
        repository.observePanelConfig(currentUserId).toUiState(TAG, "panelConfig")

    val categoriesState: StateFlow<UiState<List<ChannelCategory>>> =
        repository.observeCategories(currentUserId).toUiState(TAG, "categories")

    val channelsState: StateFlow<UiState<List<ChannelStream>>> =
        repository.observeChannels(currentUserId).toUiState(TAG, "channels")

    val bouquetsState: StateFlow<UiState<List<Bouquet>>> =
        repository.observeBouquets(currentUserId).toUiState(TAG, "bouquets")

    val subscribersState: StateFlow<UiState<List<SubscriberLine>>> =
        repository.observeSubscribers(currentUserId).toUiState(TAG, "subscribers")

    val logsState: StateFlow<UiState<List<ActivityLog>>> =
        repository.observeLogs(currentUserId).toUiState(TAG, "logs")

    val kpis: StateFlow<PanelKpis> = combine(
        channelsState,
        subscribersState,
        bouquetsState,
        panelConfigState
    ) { chState, subState, bqState, cfgState ->
        val channels = (chState as? UiState.Success)?.data.orEmpty()
        val subs = (subState as? UiState.Success)?.data.orEmpty()
        val bouquets = (bqState as? UiState.Success)?.data.orEmpty()
        val config = (cfgState as? UiState.Success)?.data ?: PanelConfig()
        val now = System.currentTimeMillis()

        val onlineCh = channels.filter { it.status == StreamStatus.ONLINE.name }
        val activeSubs = subs.count {
            it.status == SubscriberStatus.ACTIVE.name && !it.isEffectivelyExpired(now)
        }
        val trialSubs = subs.count {
            it.status == SubscriberStatus.TRIAL.name && !it.isEffectivelyExpired(now)
        }
        val expiredSubs = subs.count {
            it.status == SubscriberStatus.EXPIRED.name || it.isEffectivelyExpired(now)
        }
        val activeConns = subs.sumOf { it.activeConnections }
        val totalBitrateMbps = onlineCh.sumOf { it.bitrateKbps } / 1000.0

        PanelKpis(
            totalChannels = channels.size,
            onlineChannels = onlineCh.size,
            totalSubscribers = subs.size,
            activeSubscribers = activeSubs,
            trialSubscribers = trialSubs,
            expiredSubscribers = expiredSubs,
            activeConnections = activeConns,
            maxConnections = config.maxTotalConnections,
            totalBitrateMbps = totalBitrateMbps,
            totalBouquets = bouquets.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = PanelKpis()
    )

    fun openLivePlayer(channel: ChannelStream) {
        _playingChannel.value = channel
    }

    fun closeLivePlayer() {
        _playingChannel.value = null
    }

    fun notifyMessage(message: String) {
        _snackbarEvents.tryEmit(message)
    }

    fun savePanelConfig(config: PanelConfig, onSuccess: () -> Unit = {}) {
        runMutation("Configurações salvas no servidor.") {
            repository.savePanelConfig(currentUserId, config).also {
                if (it.isSuccess) onSuccess()
            }
        }
    }

    fun saveCategory(category: ChannelCategory, onSuccess: () -> Unit = {}) {
        runMutation(if (category.id.isBlank()) "Categoria criada." else "Categoria atualizada.") {
            repository.saveCategory(currentUserId, category).map { }.also {
                if (it.isSuccess) onSuccess()
            }
        }
    }

    fun deleteCategory(category: ChannelCategory) {
        runMutation("Categoria removida.") {
            repository.deleteCategory(currentUserId, category)
        }
    }

    fun saveChannel(channel: ChannelStream, onSuccess: () -> Unit = {}) {
        runMutation(if (channel.id.isBlank()) "Fonte de canal criada." else "Fonte atualizada.") {
            repository.saveChannel(currentUserId, channel).map { }.also {
                if (it.isSuccess) onSuccess()
            }
        }
    }

    fun toggleChannelStatus(channel: ChannelStream, newStatus: StreamStatus) {
        runMutation("Status alterado para ${newStatus.label}.") {
            repository.toggleChannelStatus(currentUserId, channel, newStatus)
        }
    }

    fun deleteChannel(channel: ChannelStream) {
        runMutation("Canal excluído.") {
            repository.deleteChannel(currentUserId, channel)
        }
    }

    fun importEntries(entries: List<ParsedM3uEntry>, onSuccess: () -> Unit = {}) {
        if (entries.isEmpty()) {
            notifyMessage("Nenhum canal selecionado para importação.")
            return
        }
        val categories = (categoriesState.value as? UiState.Success)?.data.orEmpty()
        val channels = (channelsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.importParsedChannels(currentUserId, entries, categories, channels)
            _isBusy.value = false
            result.onSuccess { (chCount, catCount) ->
                notifyMessage(
                    if (chCount > 0) "$chCount canal(is) importado(s) em $catCount nova(s) categoria(s)!"
                    else "Todos os canais selecionados já existem no painel."
                )
                onSuccess()
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    fun reorganizeCategories() {
        val categories = (categoriesState.value as? UiState.Success)?.data.orEmpty()
        val channels = (channelsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.reorganizeChannelsByCategory(currentUserId, channels, categories)
            _isBusy.value = false
            result.onSuccess { (cats, linked) ->
                notifyMessage(
                    if (cats == 0 && linked == 0) {
                        "Todas as categorias e canais já estão organizados!"
                    } else {
                        "Organização concluída: $cats categoria(s) criada(s), $linked canal(is) vinculado(s)."
                    }
                )
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    fun probeChannel(channel: ChannelStream) {
        if (channel.id in _probingChannelIds.value) return
        viewModelScope.launch {
            _probingChannelIds.value = _probingChannelIds.value + channel.id
            val result = NetworkHelper.probeStreamUrl(channel.streamUrl)
            _probeResults.value = _probeResults.value + (channel.id to result)
            _probingChannelIds.value = _probingChannelIds.value - channel.id
            notifyMessage("${channel.name}: ${result.message}")
        }
    }

    fun probeAllChannels(updateStatusInCloud: Boolean = true) {
        if (_isProbingAll.value) return
        val channels = (channelsState.value as? UiState.Success)?.data.orEmpty()
        if (channels.isEmpty()) {
            notifyMessage("Nenhum canal cadastrado para testar.")
            return
        }
        val targets = channels.filter { it.streamType != "RTMP" }.ifEmpty { channels }
        viewModelScope.launch {
            _isProbingAll.value = true
            _probeProgress.value = 0 to targets.size
            val done = AtomicInteger(0)
            val semaphore = Semaphore(4)
            val resultPairs = coroutineScope {
                targets.map { ch ->
                    async {
                        semaphore.withPermit {
                            val res = NetworkHelper.probeStreamUrl(ch.streamUrl)
                            _probeProgress.value = done.incrementAndGet() to targets.size
                            ch to res
                        }
                    }
                }.awaitAll()
            }
            val newMap = _probeResults.value.toMutableMap()
            val statusUpdates = mutableMapOf<String, StreamStatus>()
            var onlineCount = 0
            var offlineCount = 0
            resultPairs.forEach { (ch, res) ->
                newMap[ch.id] = res
                if (res.contentType != "RTMP") {
                    val targetStatus = if (res.reachable) StreamStatus.ONLINE else StreamStatus.OFFLINE
                    if (res.reachable) onlineCount++ else offlineCount++
                    if (updateStatusInCloud && ch.status != targetStatus.name) {
                        statusUpdates[ch.id] = targetStatus
                    }
                }
            }
            _probeResults.value = newMap
            if (statusUpdates.isNotEmpty()) {
                repository.batchUpdateChannelStatuses(currentUserId, statusUpdates)
            }
            _isProbingAll.value = false
            _probeProgress.value = null
            val summary = "Saúde verificada: $onlineCount online, $offlineCount offline" +
                if (statusUpdates.isNotEmpty()) " (${statusUpdates.size} status atualizado(s))." else "."
            notifyMessage(summary)
            if (offlineCount > 0) {
                fireWebhookIfConfigured("ALERTA_OFFLINE", summary)
            }
        }
    }

    fun removeDuplicateChannels() {
        val channels = (channelsState.value as? UiState.Success)?.data.orEmpty()
        if (channels.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.removeDuplicateChannels(currentUserId, channels)
            _isBusy.value = false
            result.onSuccess { count ->
                notifyMessage(
                    if (count > 0) "$count canal(is) duplicado(s) removido(s)."
                    else "Nenhuma fonte duplicada encontrada."
                )
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    fun clearLogs() {
        val logs = (logsState.value as? UiState.Success)?.data.orEmpty()
        if (logs.isEmpty()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.clearLogs(currentUserId, logs)
            _isBusy.value = false
            result.onSuccess { count ->
                notifyMessage("$count log(s) limpo(s).")
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    fun testWebhook(url: String) {
        val clean = url.trim()
        if (clean.isBlank()) {
            notifyMessage("Informe uma URL de webhook antes de testar.")
            return
        }
        val cfg = (panelConfigState.value as? UiState.Success)?.data ?: PanelConfig()
        viewModelScope.launch {
            _isTestingWebhook.value = true
            val res = NetworkHelper.sendWebhook(
                webhookUrl = clean,
                event = "TESTE_WEBHOOK",
                detail = "Teste de conectividade do painel ${cfg.serverName}.",
                serverName = cfg.serverName
            )
            _isTestingWebhook.value = false
            res.onSuccess { code ->
                notifyMessage("Webhook entregue com sucesso (HTTP $code)!")
            }.onFailure { err ->
                notifyMessage("Falha no webhook: ${err.localizedMessage ?: "erro de rede"}")
            }
        }
    }

    private suspend fun fireWebhookIfConfigured(event: String, detail: String) {
        val cfg = (panelConfigState.value as? UiState.Success)?.data ?: return
        val url = cfg.webhookUrl?.trim().orEmpty()
        if (url.isBlank()) return
        NetworkHelper.sendWebhook(url, event, detail, cfg.serverName)
    }

    fun buildBackupJson(): String {
        val cfg = (panelConfigState.value as? UiState.Success)?.data ?: PanelConfig()
        val cats = (categoriesState.value as? UiState.Success)?.data.orEmpty()
        val chs = (channelsState.value as? UiState.Success)?.data.orEmpty()
        val bqs = (bouquetsState.value as? UiState.Success)?.data.orEmpty()
        val subs = (subscribersState.value as? UiState.Success)?.data.orEmpty()
        return BackupHelper.buildPanelBackupJson(cfg, cats, chs, bqs, subs)
    }

    fun detectPublicIp(onDetected: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isFetchingIp.value = true
            val result = NetworkHelper.fetchPublicIp()
            _isFetchingIp.value = false
            result.onSuccess { ip ->
                _publicIp.value = ip
                notifyMessage("IP público detectado: $ip")
                onDetected(ip)
            }.onFailure { err ->
                notifyMessage("Não foi possível detectar IP público: ${err.localizedMessage ?: "erro de rede"}")
            }
        }
    }

    fun importM3uPlaylist(rawText: String, defaultCategory: String, onSuccess: () -> Unit = {}) {
        val entries = M3uHelper.parseM3uPlaylist(rawText, defaultCategory)
        if (entries.isEmpty()) {
            notifyMessage("Nenhum link válido encontrado no texto M3U.")
            return
        }
        importEntries(entries, onSuccess)
    }

    fun loadPublicTestStreams() {
        val categories = (categoriesState.value as? UiState.Success)?.data.orEmpty()
        val channels = (channelsState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.importParsedChannels(
                currentUserId,
                M3uHelper.publicTestStreams,
                categories,
                channels
            )
            _isBusy.value = false
            result.onSuccess { (count, _) ->
                notifyMessage(
                    if (count > 0) "$count streams HLS públicos adicionados para teste ao vivo!"
                    else "Os streams HLS de teste já estão no seu painel."
                )
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    fun saveBouquet(bouquet: Bouquet, onSuccess: () -> Unit = {}) {
        runMutation(if (bouquet.id.isBlank()) "Buquê criado." else "Buquê atualizado.") {
            repository.saveBouquet(currentUserId, bouquet).map { }.also {
                if (it.isSuccess) onSuccess()
            }
        }
    }

    fun toggleBouquetActive(bouquet: Bouquet, active: Boolean) {
        runMutation("Buquê ${if (active) "ativado" else "desativado"}.") {
            repository.toggleBouquetActive(currentUserId, bouquet, active)
        }
    }

    fun deleteBouquet(bouquet: Bouquet) {
        runMutation("Buquê removido.") {
            repository.deleteBouquet(currentUserId, bouquet)
        }
    }

    fun saveSubscriber(subscriber: SubscriberLine, onSuccess: () -> Unit = {}) {
        runMutation(if (subscriber.id.isBlank()) "Assinante criado!" else "Assinante atualizado.") {
            repository.saveSubscriber(currentUserId, subscriber).map { }.also {
                if (it.isSuccess) onSuccess()
            }
        }
    }

    fun extendSubscriber(subscriber: SubscriberLine, days: Long) {
        runMutation("Linha '${subscriber.username}' estendida em +${days} dias.") {
            repository.extendSubscriberDays(currentUserId, subscriber, days)
        }
    }

    fun setSubscriberStatus(subscriber: SubscriberLine, status: SubscriberStatus) {
        runMutation("Assinante marcado como ${status.label}.") {
            repository.setSubscriberStatus(currentUserId, subscriber, status)
        }
    }

    fun deleteSubscriber(subscriber: SubscriberLine) {
        runMutation("Assinante removido.") {
            repository.deleteSubscriber(currentUserId, subscriber)
        }
    }

    fun createQuickTrialSubscriber(onCreated: (SubscriberLine) -> Unit) {
        val cfg = (panelConfigState.value as? UiState.Success)?.data ?: PanelConfig()
        val activeBouquetIds = (bouquetsState.value as? UiState.Success)?.data.orEmpty()
            .filter { it.activeEnabled }
            .map { it.id }
        val trialHours = cfg.defaultTrialHours.coerceIn(1L, 168L)
        val draft = SubscriberLine(
            username = M3uHelper.generateUsername("teste"),
            password = M3uHelper.generatePassword(10),
            fullName = "Teste Rápido (${trialHours}h)",
            status = SubscriberStatus.TRIAL.name,
            maxConnections = 1L,
            expiresAtEpochMs = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(trialHours),
            bouquetIds = activeBouquetIds,
            outputFormat = cfg.defaultOutputFormat,
            autoRenewEnabled = false
        )
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveSubscriber(currentUserId, draft)
            _isBusy.value = false
            result.onSuccess { newId ->
                val created = draft.copy(id = newId)
                notifyMessage("Teste de ${trialHours}h gerado: ${created.username}")
                onCreated(created)
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    fun runAutomationSweep() {
        val subs = (subscribersState.value as? UiState.Success)?.data.orEmpty()
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.runAutomationSweep(currentUserId, subs)
            _isBusy.value = false
            result.onSuccess { (renewed, expired) ->
                val msg = if (renewed == 0 && expired == 0) {
                    "Automação executada: nenhuma linha vencida encontrada."
                } else {
                    "Automação concluída: $renewed renovada(s) e $expired expirada(s)."
                }
                notifyMessage(msg)
                if (renewed > 0 || expired > 0) {
                    fireWebhookIfConfigured("AUTOMACAO_VARREDURA", msg)
                }
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    private fun runMutation(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = block()
            _isBusy.value = false
            result.onSuccess {
                notifyMessage(successMessage)
            }.onFailure { err ->
                notifyMessage(err.friendlyMessage())
            }
        }
    }

    private companion object {
        const val TAG = "XtreamVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
