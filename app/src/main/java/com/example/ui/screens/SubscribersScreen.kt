package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.Bouquet
import com.example.data.M3uHelper
import com.example.data.OutputFormat
import com.example.data.PanelConfig
import com.example.data.SubscriberLine
import com.example.data.SubscriberStatus
import com.example.ui.UiState
import com.example.ui.components.EmptyPanelState
import com.example.ui.components.MonoCopyBox
import com.example.ui.components.SubscriberStatusPill
import com.example.ui.theme.LocalBroadcastColors
import com.example.ui.theme.MonoFontFamily
import java.util.concurrent.TimeUnit

@Composable
fun SubscribersScreen(
    subscribersState: UiState<List<SubscriberLine>>,
    bouquetsState: UiState<List<Bouquet>>,
    panelConfigState: UiState<PanelConfig>,
    isBusy: Boolean,
    showAddSheetInitially: Boolean = false,
    onAddSheetConsumed: () -> Unit = {},
    onSaveSubscriber: (SubscriberLine, () -> Unit) -> Unit,
    onExtendDays: (SubscriberLine, Long) -> Unit,
    onSetStatus: (SubscriberLine, SubscriberStatus) -> Unit,
    onDeleteSubscriber: (SubscriberLine) -> Unit,
    onRunAutomationSweep: () -> Unit,
    onCreateQuickTrial: ((SubscriberLine) -> Unit) -> Unit = {},
    onCopyText: (String, String) -> Unit
) {
    val broadcastColors = LocalBroadcastColors.current
    val subscribers = (subscribersState as? UiState.Success)?.data.orEmpty()
    val bouquets = (bouquetsState as? UiState.Success)?.data.orEmpty()
    val config = (panelConfigState as? UiState.Success)?.data ?: PanelConfig()

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf<SubscriberStatus?>(null) }
    var editingSubscriber by remember { mutableStateOf<SubscriberLine?>(null) }
    var showEditorSheet by remember(showAddSheetInitially) { mutableStateOf(showAddSheetInitially) }
    var credentialsSubscriber by remember { mutableStateOf<SubscriberLine?>(null) }
    var subscriberToDelete by remember { mutableStateOf<SubscriberLine?>(null) }

    if (showAddSheetInitially) {
        onAddSheetConsumed()
    }

    val filteredSubscribers = remember(subscribers, searchQuery, statusFilter) {
        val now = System.currentTimeMillis()
        subscribers.filter { sub ->
            val effectiveExpired = sub.isEffectivelyExpired(now)
            val effectiveStatus = if (effectiveExpired && sub.status != SubscriberStatus.BANNED.name) {
                SubscriberStatus.EXPIRED
            } else {
                SubscriberStatus.safeValueOf(sub.status)
            }
            val matchesStatus = statusFilter == null || effectiveStatus == statusFilter
            val q = searchQuery.trim()
            val matchesSearch = q.isEmpty() ||
                sub.username.contains(q, ignoreCase = true) ||
                sub.fullName.orEmpty().contains(q, ignoreCase = true) ||
                sub.contactNote.orEmpty().contains(q, ignoreCase = true)
            matchesStatus && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar por usuário, nome ou contato...") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Limpar busca")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscribers_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        onCreateQuickTrial { created ->
                            credentialsSubscriber = created
                        }
                    },
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("quick_trial_button")
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Teste ${config.defaultTrialHours}h", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onRunAutomationSweep,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("subscribers_sweep_button")
                ) {
                    Icon(Icons.Filled.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Varredura Auto", style = MaterialTheme.typography.labelLarge)
                }
                FilterChip(
                    selected = statusFilter == null,
                    onClick = { statusFilter = null },
                    label = { Text("Todos (${subscribers.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    )
                )
                SubscriberStatus.entries.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = if (statusFilter == st) null else st },
                        label = { Text(st.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                }
            }
        }

        when (subscribersState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyPanelState(
                        icon = Icons.Filled.Groups,
                        title = "Erro ao carregar assinantes",
                        description = subscribersState.message
                    )
                }
            }
            is UiState.Success -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp, top = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (filteredSubscribers.isEmpty()) {
                        item {
                            EmptyPanelState(
                                icon = Icons.Filled.Groups,
                                title = if (subscribers.isEmpty()) "Nenhum assinante cadastrado" else "Nenhum assinante encontrado",
                                description = if (subscribers.isEmpty()) {
                                    "Crie sua primeira linha Xtream Codes com geração automática de usuário, senha, URL M3U Plus e validade."
                                } else {
                                    "Ajuste a busca ou o filtro de status."
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp),
                                action = if (subscribers.isEmpty()) {
                                    {
                                        Button(
                                            onClick = {
                                                editingSubscriber = null
                                                showEditorSheet = true
                                            }
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Criar Assinante")
                                        }
                                    }
                                } else null
                            )
                        }
                    } else {
                        items(filteredSubscribers, key = { it.id }) { sub ->
                            SubscriberCard(
                                subscriber = sub,
                                onOpenCredentials = { credentialsSubscriber = sub },
                                onExtend30Days = { onExtendDays(sub, 30L) },
                                onToggleBan = {
                                    val next = if (sub.status == SubscriberStatus.BANNED.name) {
                                        SubscriberStatus.ACTIVE
                                    } else {
                                        SubscriberStatus.BANNED
                                    }
                                    onSetStatus(sub, next)
                                },
                                onEdit = {
                                    editingSubscriber = sub
                                    showEditorSheet = true
                                },
                                onDelete = { subscriberToDelete = sub },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        SubscriberEditorSheet(
            existing = editingSubscriber,
            bouquets = bouquets,
            defaultConfig = config,
            isBusy = isBusy,
            onDismiss = {
                showEditorSheet = false
                editingSubscriber = null
            },
            onSave = { sub ->
                onSaveSubscriber(sub) {
                    showEditorSheet = false
                    editingSubscriber = null
                }
            }
        )
    }

    credentialsSubscriber?.let { sub ->
        SubscriberCredentialsDialog(
            subscriber = sub,
            config = config,
            onDismiss = { credentialsSubscriber = null },
            onCopy = onCopyText
        )
    }

    subscriberToDelete?.let { sub ->
        AlertDialog(
            onDismissRequest = { subscriberToDelete = null },
            title = { Text("Excluir linha de assinante?") },
            text = { Text("A linha \"${sub.username}\" perderá acesso e será removida permanentemente.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSubscriber(sub)
                        subscriberToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = broadcastColors.offlineRed)
                ) { Text("Excluir") }
            },
            dismissButton = {
                TextButton(onClick = { subscriberToDelete = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun SubscriberCard(
    subscriber: SubscriberLine,
    onOpenCredentials: () -> Unit,
    onExtend30Days: () -> Unit,
    onToggleBan: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalBroadcastColors.current
    val expired = subscriber.isEffectivelyExpired()
    val status = SubscriberStatus.safeValueOf(subscriber.status)
    val daysLeft = M3uHelper.daysRemaining(subscriber.expiresAtEpochMs)
    val isBanned = status == SubscriberStatus.BANNED

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = subscriber.username,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subscriber.fullName.isNullOrBlank()) {
                        Text(
                            text = subscriber.fullName.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                SubscriberStatusPill(status = status, expired = expired)
            }

            // Metadata chips row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                MiniMetaBadge(
                    label = "${subscriber.activeConnections}/${subscriber.maxConnections} telas"
                )
                MiniMetaBadge(
                    label = if (daysLeft > 0) "${daysLeft}d restantes" else "Vencido",
                    tint = when {
                        daysLeft == 0L -> colors.warningAmber
                        daysLeft <= 5L -> colors.warningAmber
                        else -> colors.liveGreen
                    }
                )
                MiniMetaBadge(label = subscriber.outputFormat.uppercase())
                MiniMetaBadge(label = "${subscriber.bouquetIds.size} buquê(s)")
                if (subscriber.autoRenewEnabled) {
                    MiniMetaBadge(label = "AUTO-RENOVAR", tint = MaterialTheme.colorScheme.primary)
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    Icons.Outlined.Schedule,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Expira: ${M3uHelper.formatEpochDate(subscriber.expiresAtEpochMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(
                        onClick = onOpenCredentials,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("credentials_sub_${subscriber.id}")
                    ) {
                        Icon(Icons.Filled.Key, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("M3U / API", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onExtend30Days,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text("+30d", style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row {
                    IconButton(onClick = onToggleBan) {
                        Icon(
                            imageVector = if (isBanned) Icons.Filled.CheckCircle else Icons.Filled.Block,
                            contentDescription = if (isBanned) "Reativar" else "Bloquear",
                            tint = if (isBanned) colors.liveGreen else colors.warningAmber,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Editar assinante",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Excluir assinante",
                            tint = colors.offlineRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMetaBadge(
    label: String,
    tint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.background
    ) {
        Text(
            text = label,
            fontFamily = MonoFontFamily,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubscriberEditorSheet(
    existing: SubscriberLine?,
    bouquets: List<Bouquet>,
    defaultConfig: PanelConfig,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (SubscriberLine) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var username by remember { mutableStateOf(existing?.username ?: M3uHelper.generateUsername("xc")) }
    var password by remember { mutableStateOf(existing?.password ?: M3uHelper.generatePassword(10)) }
    var fullName by remember { mutableStateOf(existing?.fullName.orEmpty()) }
    var contactNote by remember { mutableStateOf(existing?.contactNote.orEmpty()) }
    var status by remember { mutableStateOf(SubscriberStatus.safeValueOf(existing?.status)) }
    var maxConnections by remember { mutableLongStateOf(existing?.maxConnections ?: 1L) }
    var outputFormat by remember {
        mutableStateOf(OutputFormat.safeFromValue(existing?.outputFormat ?: defaultConfig.defaultOutputFormat))
    }
    var expiresAtEpochMs by remember {
        mutableLongStateOf(
            existing?.expiresAtEpochMs?.takeIf { it > 0L }
                ?: (System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30L))
        )
    }
    var selectedBouquetIds by remember { mutableStateOf(existing?.bouquetIds?.toSet() ?: bouquets.map { it.id }.toSet()) }
    var autoRenewEnabled by remember { mutableStateOf(existing?.autoRenewEnabled ?: false) }
    var allowedIps by remember { mutableStateOf(existing?.allowedIps.orEmpty()) }
    var localError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (existing == null) "Novo Assinante" else "Editar Assinante",
                    style = MaterialTheme.typography.headlineSmall
                )
                TextButton(
                    onClick = {
                        username = M3uHelper.generateUsername("xc")
                        password = M3uHelper.generatePassword(10)
                    },
                    modifier = Modifier.testTag("generate_credentials_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Gerar")
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim() },
                    label = { Text("Usuário *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("subscriber_username_input")
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it.trim() },
                    label = { Text("Senha *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("subscriber_password_input")
                )
            }

            OutlinedTextField(
                value = fullName,
                onValueChange = { fullName = it },
                label = { Text("Nome completo (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = contactNote,
                onValueChange = { contactNote = it },
                label = { Text("Contato / Observação (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Quick expiration presets
            Text(
                text = "Validade: ${M3uHelper.formatEpochDate(expiresAtEpochMs)}",
                style = MaterialTheme.typography.labelLarge
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        status = SubscriberStatus.TRIAL
                        expiresAtEpochMs = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(defaultConfig.defaultTrialHours)
                    },
                    label = { Text("Teste ${defaultConfig.defaultTrialHours}h") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        status = SubscriberStatus.ACTIVE
                        expiresAtEpochMs = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(30L)
                    },
                    label = { Text("+30 dias") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        status = SubscriberStatus.ACTIVE
                        expiresAtEpochMs = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(90L)
                    },
                    label = { Text("+90 dias") }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        status = SubscriberStatus.ACTIVE
                        expiresAtEpochMs = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(365L)
                    },
                    label = { Text("+1 ano") }
                )
            }

            // Connections Stepper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Conexões simultâneas", style = MaterialTheme.typography.bodyMedium)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (maxConnections > 1) maxConnections-- },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(48.dp)
                    ) { Text("-", style = MaterialTheme.typography.titleLarge) }
                    Text(
                        text = "$maxConnections",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedButton(
                        onClick = { if (maxConnections < 20) maxConnections++ },
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.size(48.dp)
                    ) { Text("+", style = MaterialTheme.typography.titleLarge) }
                }
            }

            // Status & Output format
            Text("Status da linha", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SubscriberStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st },
                        label = { Text(st.label) }
                    )
                }
            }

            Text("Formato de saída padrão", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutputFormat.entries.forEach { fmt ->
                    FilterChip(
                        selected = outputFormat == fmt,
                        onClick = { outputFormat = fmt },
                        label = { Text(fmt.label) }
                    )
                }
            }

            // Bouquets assignment
            if (bouquets.isNotEmpty()) {
                Text("Buquês atribuídos", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bouquets.forEach { bq ->
                        val selected = bq.id in selectedBouquetIds
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedBouquetIds = if (selected) {
                                    selectedBouquetIds - bq.id
                                } else {
                                    selectedBouquetIds + bq.id
                                }
                            },
                            label = { Text("${bq.name} (${bq.channelIds.size})") }
                        )
                    }
                }
            }

            OutlinedTextField(
                value = allowedIps,
                onValueChange = { allowedIps = it },
                label = { Text("IPs permitidos (opcional, separados por vírgula)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Renovação automática (+30d)", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Aplicado na varredura automática para linhas ativas",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoRenewEnabled, onCheckedChange = { autoRenewEnabled = it })
            }

            if (localError != null) {
                Text(localError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Cancelar") }
                Button(
                    onClick = {
                        val u = username.trim()
                        val p = password.trim()
                        if (u.length !in 3..40 || !u.matches(Regex("^[a-zA-Z0-9_.\\-]+$"))) {
                            localError = "Usuário inválido (3–40 chars: letras, números, _, ., -)."
                            return@Button
                        }
                        if (p.length !in 4..64) {
                            localError = "Senha deve ter entre 4 e 64 caracteres."
                            return@Button
                        }
                        localError = null
                        onSave(
                            SubscriberLine(
                                id = existing?.id.orEmpty(),
                                username = u,
                                password = p,
                                fullName = fullName.trim().ifBlank { null },
                                contactNote = contactNote.trim().ifBlank { null },
                                status = status.name,
                                maxConnections = maxConnections,
                                activeConnections = existing?.activeConnections ?: 0L,
                                expiresAtEpochMs = expiresAtEpochMs,
                                bouquetIds = selectedBouquetIds.toList(),
                                outputFormat = outputFormat.value,
                                autoRenewEnabled = autoRenewEnabled,
                                allowedIps = allowedIps.trim().ifBlank { null }
                            )
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_subscriber_button")
                ) {
                    Text(if (isBusy) "Salvando..." else "Salvar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SubscriberCredentialsDialog(
    subscriber: SubscriberLine,
    config: PanelConfig,
    onDismiss: () -> Unit,
    onCopy: (String, String) -> Unit
) {
    val context = LocalContext.current
    val hostUrl = M3uHelper.resolveActiveBaseUrl(config)
    val m3uUrl = M3uHelper.buildM3uPlusUrl(config, subscriber)
    val apiUrl = M3uHelper.buildPlayerApiUrl(config, subscriber)
    val directUrl = M3uHelper.buildDirectStreamUrl(config, subscriber, "101")

    val shareText = """
        Acesso Xtream Core
        Servidor: $hostUrl
        Usuário: ${subscriber.username}
        Senha: ${subscriber.password}
        Conexões: ${subscriber.maxConnections}
        Validade: ${M3uHelper.formatEpochDate(subscriber.expiresAtEpochMs)}
        
        Playlist M3U Plus:
        $m3uUrl
    """.trimIndent()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, LocalBroadcastColors.current.borderStrong),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Credenciais Xtream Codes",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Envie os dados abaixo para configurar o player IPTV do assinante.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                MonoCopyBox("Servidor / Host", hostUrl, onCopy = { onCopy(hostUrl, "Host copiado!") })
                MonoCopyBox("Usuário", subscriber.username, onCopy = { onCopy(subscriber.username, "Usuário copiado!") })
                MonoCopyBox("Senha", subscriber.password, onCopy = { onCopy(subscriber.password, "Senha copiada!") })
                MonoCopyBox("Playlist M3U Plus", m3uUrl, onCopy = { onCopy(m3uUrl, "URL M3U copiada!") })
                MonoCopyBox("Player API (JSON)", apiUrl, onCopy = { onCopy(apiUrl, "URL Player API copiada!") })
                MonoCopyBox("Exemplo Live Direct", directUrl, onCopy = { onCopy(directUrl, "URL direta copiada!") })

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text("Fechar") }
                    Button(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Enviar credenciais"))
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("share_credentials_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Compartilhar")
                    }
                }
            }
        }
    }
}
