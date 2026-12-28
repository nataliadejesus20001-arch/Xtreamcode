package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Wifi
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.ChannelCategory
import com.example.data.ChannelStream
import com.example.data.M3uHelper
import com.example.data.NetworkHelper
import com.example.data.ParsedM3uEntry
import com.example.data.StreamProbeResult
import com.example.data.StreamResolution
import com.example.data.StreamStatus
import com.example.data.StreamType
import com.example.ui.UiState
import com.example.ui.components.EmptyPanelState
import com.example.ui.components.StreamStatusPill
import com.example.ui.theme.LocalBroadcastColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ChannelsScreen(
    channelsState: UiState<List<ChannelStream>>,
    categoriesState: UiState<List<ChannelCategory>>,
    probeResults: Map<String, StreamProbeResult>,
    probingChannelIds: Set<String>,
    isProbingAll: Boolean = false,
    probeProgress: Pair<Int, Int>? = null,
    isBusy: Boolean,
    showAddSheetInitially: Boolean = false,
    onAddSheetConsumed: () -> Unit = {},
    onPlayChannel: (ChannelStream) -> Unit,
    onSaveChannel: (ChannelStream, () -> Unit) -> Unit,
    onToggleStatus: (ChannelStream, StreamStatus) -> Unit,
    onDeleteChannel: (ChannelStream) -> Unit,
    onProbeChannel: (ChannelStream) -> Unit,
    onProbeAllChannels: () -> Unit = {},
    onRemoveDuplicates: () -> Unit = {},
    onImportEntries: (List<ParsedM3uEntry>, () -> Unit) -> Unit,
    onReorganizeCategories: () -> Unit,
    onLoadTestStreams: () -> Unit,
    onCopyText: (String, String) -> Unit
) {
    val context = LocalContext.current
    val broadcastColors = LocalBroadcastColors.current
    val networkStatus = remember(context) { NetworkHelper.getNetworkStatus(context) }
    val channels = (channelsState as? UiState.Success)?.data.orEmpty()
    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()

    val exportM3uLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        if (uri != null && channels.isNotEmpty()) {
            val content = M3uHelper.exportM3uPlaylist(channels)
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onCopyText(content, "Arquivo .m3u salvo (${channels.size} canais)!")
            }.onFailure {
                onCopyText(content, "Não foi possível salvar arquivo — playlist copiada.")
            }
        }
    }

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var editingChannel by remember { mutableStateOf<ChannelStream?>(null) }
    var showChannelSheet by remember(showAddSheetInitially) { mutableStateOf(showAddSheetInitially) }
    var showImportSheet by remember { mutableStateOf(false) }
    var channelToDelete by remember { mutableStateOf<ChannelStream?>(null) }

    if (showAddSheetInitially) {
        onAddSheetConsumed()
    }

    val filteredChannels = remember(channels, searchQuery, selectedCategory) {
        channels.filter { ch ->
            val matchesCat = selectedCategory == null || ch.categoryName.equals(selectedCategory, ignoreCase = true)
            val q = searchQuery.trim()
            val matchesSearch = q.isEmpty() ||
                ch.name.contains(q, ignoreCase = true) ||
                ch.categoryName.contains(q, ignoreCase = true) ||
                ch.streamType.contains(q, ignoreCase = true)
            matchesCat && matchesSearch
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Search & Action Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar canal, categoria ou protocolo...") },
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
                    .testTag("channels_search_input")
            )

            // Quick toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (networkStatus.isConnected) broadcastColors.liveGreenContainer else broadcastColors.offlineRedContainer,
                    border = BorderStroke(1.dp, (if (networkStatus.isConnected) broadcastColors.liveGreen else broadcastColors.offlineRed).copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Wifi,
                            contentDescription = null,
                            tint = if (networkStatus.isConnected) broadcastColors.liveGreen else broadcastColors.offlineRed,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = networkStatus.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (networkStatus.isConnected) broadcastColors.liveGreen else broadcastColors.offlineRed
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showImportSheet = true },
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("import_m3u_button")
                ) {
                    Icon(Icons.Filled.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importar M3U", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onProbeAllChannels,
                    enabled = channels.isNotEmpty() && !isProbingAll,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("probe_all_channels_button")
                ) {
                    if (isProbingAll) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(6.dp))
                        val prog = probeProgress
                        Text(
                            if (prog != null) "Testando ${prog.first}/${prog.second}" else "Testando...",
                            style = MaterialTheme.typography.labelLarge
                        )
                    } else {
                        Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Testar Todas", style = MaterialTheme.typography.labelLarge)
                    }
                }
                OutlinedButton(
                    onClick = onReorganizeCategories,
                    enabled = channels.isNotEmpty() && !isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("reorganize_categories_button")
                ) {
                    Icon(Icons.Filled.Sort, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Organizar Categorias", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = {
                        if (channels.isNotEmpty()) {
                            exportM3uLauncher.launch("xtream_core_lista.m3u")
                        }
                    },
                    enabled = channels.isNotEmpty(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("export_m3u_button")
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Exportar .M3U", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onRemoveDuplicates,
                    enabled = channels.size > 1 && !isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("remove_duplicates_button")
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Limpar Duplicados", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onLoadTestStreams,
                    enabled = !isBusy,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("load_test_hls_button")
                ) {
                    Icon(Icons.Outlined.PlaylistPlay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Streams HLS Teste", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Category Filter Chips
            val uniqueCatNames = remember(channels, categories) {
                (categories.map { it.name } + channels.map { it.categoryName })
                    .filter { it.isNotBlank() }
                    .distinct()
            }
            if (uniqueCatNames.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Todas (${channels.size})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    uniqueCatNames.forEach { catName ->
                        FilterChip(
                            selected = selectedCategory == catName,
                            onClick = {
                                selectedCategory = if (selectedCategory == catName) null else catName
                            },
                            label = { Text(catName) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.primary
                            )
                        )
                    }
                }
            }
        }

        // Content List
        when (channelsState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            is UiState.Error -> {
                Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyPanelState(
                        icon = Icons.Filled.LiveTv,
                        title = "Erro ao carregar canais",
                        description = channelsState.message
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
                    if (filteredChannels.isEmpty()) {
                        item {
                            EmptyPanelState(
                                icon = Icons.Filled.LiveTv,
                                title = if (channels.isEmpty()) "Nenhuma fonte de canal" else "Nenhum resultado",
                                description = if (channels.isEmpty()) {
                                    "Toque no botão + para cadastrar uma fonte ao vivo, importe uma lista M3U ou carregue streams públicos HLS."
                                } else {
                                    "Tente ajustar o termo de busca ou categoria selecionada."
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .widthIn(max = 720.dp),
                                action = if (channels.isEmpty()) {
                                    {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    editingChannel = null
                                                    showChannelSheet = true
                                                }
                                            ) {
                                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Nova Fonte")
                                            }
                                            OutlinedButton(onClick = onLoadTestStreams) {
                                                Text("Testes HLS")
                                            }
                                        }
                                    }
                                } else null
                            )
                        }
                    } else {
                        items(filteredChannels, key = { it.id }) { channel ->
                            ChannelSourceCard(
                                channel = channel,
                                probeResult = probeResults[channel.id],
                                isProbing = channel.id in probingChannelIds,
                                onPlay = { onPlayChannel(channel) },
                                onProbe = { onProbeChannel(channel) },
                                onOpenExternal = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW).apply {
                                            setDataAndType(Uri.parse(channel.streamUrl.trim()), "video/*")
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Abrir stream externo"))
                                    }.onFailure {
                                        onCopyText(channel.streamUrl, "Nenhum player externo encontrado; URL copiada!")
                                    }
                                },
                                onEdit = {
                                    editingChannel = channel
                                    showChannelSheet = true
                                },
                                onToggleStatus = { nextStatus -> onToggleStatus(channel, nextStatus) },
                                onCopyUrl = { onCopyText(channel.streamUrl, "URL externa da fonte copiada!") },
                                onDelete = { channelToDelete = channel },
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

    if (showChannelSheet) {
        ChannelEditorSheet(
            existing = editingChannel,
            categories = categories,
            isBusy = isBusy,
            onDismiss = {
                showChannelSheet = false
                editingChannel = null
            },
            onSave = { channel ->
                onSaveChannel(channel) {
                    showChannelSheet = false
                    editingChannel = null
                }
            }
        )
    }

    if (showImportSheet) {
        val existingUrls = remember(channels) { channels.map { it.streamUrl.trim() }.toSet() }
        ImportM3uOrganizerSheet(
            existingUrls = existingUrls,
            isBusy = isBusy,
            onDismiss = { showImportSheet = false },
            onConfirmImport = { selectedEntries ->
                onImportEntries(selectedEntries) {
                    showImportSheet = false
                }
            }
        )
    }

    channelToDelete?.let { ch ->
        AlertDialog(
            onDismissRequest = { channelToDelete = null },
            title = { Text("Excluir fonte de canal?") },
            text = { Text("O canal \"${ch.name}\" será removido permanentemente do painel.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteChannel(ch)
                        channelToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = broadcastColors.offlineRed)
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { channelToDelete = null }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun ChannelSourceCard(
    channel: ChannelStream,
    probeResult: StreamProbeResult?,
    isProbing: Boolean,
    onPlay: () -> Unit,
    onProbe: () -> Unit,
    onOpenExternal: () -> Unit,
    onEdit: () -> Unit,
    onToggleStatus: (StreamStatus) -> Unit,
    onCopyUrl: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalBroadcastColors.current
    val status = StreamStatus.safeValueOf(channel.status)
    val nextStatus = when (status) {
        StreamStatus.ONLINE -> StreamStatus.STANDBY
        StreamStatus.STANDBY -> StreamStatus.OFFLINE
        StreamStatus.OFFLINE -> StreamStatus.ONLINE
    }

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onPlay)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (!channel.logoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = channel.logoUrl,
                                contentDescription = channel.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = "Reproduzir ${channel.name}",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = channel.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        StreamStatusPill(status)
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${channel.categoryName} • ${channel.streamType} • ${channel.resolution} • ${M3uHelper.formatBitrate(channel.bitrateKbps)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // URL preview bar
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = channel.streamUrl,
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }

            if (probeResult != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (probeResult.reachable) colors.liveGreenContainer else colors.warningAmberContainer,
                    border = BorderStroke(
                        1.dp,
                        (if (probeResult.reachable) colors.liveGreen else colors.warningAmber).copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = probeResult.message,
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (probeResult.reachable) colors.liveGreen else colors.warningAmber,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // Action bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState())
                ) {
                    Button(
                        onClick = onPlay,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .height(36.dp)
                            .testTag("play_channel_${channel.id}")
                    ) {
                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ao Vivo", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = onProbe,
                        enabled = !isProbing,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        if (isProbing) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Filled.NetworkCheck, contentDescription = null, modifier = Modifier.size(15.dp))
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Testar", style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = { onToggleStatus(nextStatus) },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) {
                        Text(nextStatus.label, style = MaterialTheme.typography.labelMedium)
                    }
                }

                Row {
                    IconButton(onClick = onOpenExternal) {
                        Icon(
                            Icons.Filled.OpenInNew,
                            contentDescription = "Abrir em player externo",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onCopyUrl) {
                        Icon(
                            Icons.Outlined.ContentCopy,
                            contentDescription = "Copiar URL",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onEdit) {
                        Icon(
                            Icons.Filled.Edit,
                            contentDescription = "Editar canal",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Excluir canal",
                            tint = colors.offlineRed,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChannelEditorSheet(
    existing: ChannelStream?,
    categories: List<ChannelCategory>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (ChannelStream) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var streamUrl by remember { mutableStateOf(existing?.streamUrl.orEmpty()) }
    var backupUrl by remember { mutableStateOf(existing?.backupUrl.orEmpty()) }
    var logoUrl by remember { mutableStateOf(existing?.logoUrl.orEmpty()) }
    var epgId by remember { mutableStateOf(existing?.epgChannelId.orEmpty()) }
    var categoryName by remember {
        mutableStateOf(existing?.categoryName?.ifBlank { "Geral" } ?: categories.firstOrNull()?.name ?: "Ao Vivo")
    }
    var streamType by remember {
        mutableStateOf(StreamType.safeValueOf(existing?.streamType))
    }
    var status by remember {
        mutableStateOf(StreamStatus.safeValueOf(existing?.status))
    }
    var resolution by remember {
        mutableStateOf(StreamResolution.safeFromRule(existing?.resolution))
    }
    var bitrateText by remember { mutableStateOf((existing?.bitrateKbps ?: 4500L).toString()) }
    var transcodeEnabled by remember { mutableStateOf(existing?.transcodeEnabled ?: false) }
    var recordEnabled by remember { mutableStateOf(existing?.recordEnabled ?: false) }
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
            Text(
                text = if (existing == null) "Nova Fonte de Canal" else "Editar Fonte de Canal",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do canal *") },
                placeholder = { Text("Ex: Esportes HD 01") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("channel_name_input")
            )

            OutlinedTextField(
                value = streamUrl,
                onValueChange = {
                    streamUrl = it
                    if (existing == null && it.length > 8) {
                        streamType = StreamType.safeValueOf(M3uHelper.detectStreamType(it))
                    }
                },
                label = { Text("URL da fonte (HLS, TS, RTMP, DASH) *") },
                placeholder = { Text("https://.../master.m3u8") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("channel_url_input")
            )

            OutlinedTextField(
                value = categoryName,
                onValueChange = { categoryName = it },
                label = { Text("Categoria") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (categories.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { cat ->
                        FilterChip(
                            selected = categoryName == cat.name,
                            onClick = { categoryName = cat.name },
                            label = { Text(cat.name) }
                        )
                    }
                }
            }

            // Protocol chips
            Text("Protocolo", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                StreamType.entries.forEach { type ->
                    FilterChip(
                        selected = streamType == type,
                        onClick = { streamType = type },
                        label = { Text(type.name) }
                    )
                }
            }

            // Resolution & Status
            Text("Resolução", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StreamResolution.entries.forEach { res ->
                    FilterChip(
                        selected = resolution == res,
                        onClick = { resolution = res },
                        label = { Text(res.ruleValue) }
                    )
                }
            }

            Text("Status", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StreamStatus.entries.forEach { st ->
                    FilterChip(
                        selected = status == st,
                        onClick = { status = st },
                        label = { Text(st.label) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = bitrateText,
                    onValueChange = { bitrateText = it.filter(Char::isDigit) },
                    label = { Text("Bitrate (kbps)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = epgId,
                    onValueChange = { epgId = it },
                    label = { Text("EPG ID (opcional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = backupUrl,
                onValueChange = { backupUrl = it },
                label = { Text("URL de backup (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = logoUrl,
                onValueChange = { logoUrl = it },
                label = { Text("URL do logotipo (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Transcodificação adaptativa", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = transcodeEnabled, onCheckedChange = { transcodeEnabled = it })
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Gravação DVR / Timeshift", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = recordEnabled, onCheckedChange = { recordEnabled = it })
            }

            if (localError != null) {
                Text(
                    text = localError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Cancelar") }
                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            localError = "Informe o nome do canal."
                            return@Button
                        }
                        if (streamUrl.trim().length < 5) {
                            localError = "Informe uma URL de stream válida."
                            return@Button
                        }
                        localError = null
                        val catClean = categoryName.trim().ifBlank { "Geral" }
                        val catId = categories.firstOrNull {
                            it.name.equals(catClean, ignoreCase = true)
                        }?.id ?: catClean.lowercase().replace(Regex("[^a-z0-9]+"), "_").ifBlank { "geral" }
                        onSave(
                            ChannelStream(
                                id = existing?.id.orEmpty(),
                                name = name.trim(),
                                streamUrl = streamUrl.trim(),
                                backupUrl = backupUrl.trim().ifBlank { null },
                                logoUrl = logoUrl.trim().ifBlank { null },
                                categoryId = catId,
                                categoryName = catClean,
                                epgChannelId = epgId.trim().ifBlank { null },
                                streamType = streamType.name,
                                status = status.name,
                                bitrateKbps = bitrateText.toLongOrNull() ?: 4500L,
                                resolution = resolution.ruleValue,
                                activeViewers = existing?.activeViewers ?: 0L,
                                transcodeEnabled = transcodeEnabled,
                                recordEnabled = recordEnabled
                            )
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_channel_button")
                ) {
                    Text(if (isBusy) "Salvando..." else "Salvar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

