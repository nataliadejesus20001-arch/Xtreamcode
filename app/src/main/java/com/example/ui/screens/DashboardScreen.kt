package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ActivityLog
import com.example.data.ChannelStream
import com.example.data.LogSeverity
import com.example.data.M3uHelper
import com.example.data.PanelConfig
import com.example.data.StreamStatus
import com.example.ui.PanelKpis
import com.example.ui.UiState
import com.example.ui.components.EmptyPanelState
import com.example.ui.components.MetricCard
import com.example.ui.components.PulsingLiveDot
import com.example.ui.components.SectionHeader
import com.example.ui.components.StreamStatusPill
import com.example.ui.theme.LocalBroadcastColors
import com.example.ui.theme.MonoFontFamily
import java.util.Locale

@Composable
fun DashboardScreen(
    panelConfigState: UiState<PanelConfig>,
    channelsState: UiState<List<ChannelStream>>,
    logsState: UiState<List<ActivityLog>>,
    kpis: PanelKpis,
    isBusy: Boolean,
    onNavigateToChannels: () -> Unit,
    onNavigateToSubscribers: () -> Unit,
    onNavigateToBouquets: () -> Unit = {},
    onNavigateToSettings: () -> Unit,
    onPlayChannel: (ChannelStream) -> Unit,
    onRunAutomationSweep: () -> Unit,
    onLoadTestStreams: () -> Unit,
    onClearLogs: () -> Unit = {}
) {
    val broadcastColors = LocalBroadcastColors.current
    val config = (panelConfigState as? UiState.Success)?.data ?: PanelConfig()
    val channels = (channelsState as? UiState.Success)?.data.orEmpty()
    val logs = (logsState as? UiState.Success)?.data.orEmpty()
    val heroPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_broadcast_hero)
    } else null

    val isLoading = channelsState is UiState.Loading && panelConfigState is UiState.Loading

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Hero NOC Card
        item {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, broadcastColors.borderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    AsyncImage(
                        model = R.drawable.img_broadcast_hero,
                        contentDescription = "Painel NOC Xtream Core",
                        placeholder = heroPainter,
                        error = heroPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.94f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.72f),
                                        MaterialTheme.colorScheme.background.copy(alpha = 0.45f)
                                    )
                                )
                            )
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                PulsingLiveDot(color = broadcastColors.liveGreen, sizeDp = 8)
                                Text(
                                    text = "SERVIDOR OPERACIONAL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = broadcastColors.liveGreen
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, broadcastColors.borderStrong)
                            ) {
                                Text(
                                    text = config.defaultOutputFormat.uppercase(),
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = config.serverName,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = M3uHelper.resolveActiveBaseUrl(config),
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (config.externalAccessEnabled && !config.externalHost.isNullOrBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = broadcastColors.liveGreenContainer,
                                    border = BorderStroke(1.dp, broadcastColors.liveGreen.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = "4G / EXTERNO",
                                        fontFamily = MonoFontFamily,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = broadcastColors.liveGreen,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            Button(
                                onClick = onRunAutomationSweep,
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier.testTag("dashboard_sweep_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(
                                        Icons.Filled.AutoFixHigh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text("Varredura Auto", style = MaterialTheme.typography.labelLarge)
                            }
                            OutlinedButton(
                                onClick = onNavigateToSettings,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("dashboard_config_button")
                            ) {
                                Text(
                                    "Configurar Host",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
        } else {
            // 2. KPI 2x2 Grid
            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = "Canais Online",
                            value = "${kpis.onlineChannels}/${kpis.totalChannels}",
                            subtitle = "${kpis.totalBouquets} buquê(s) ativo(s)",
                            icon = Icons.Filled.LiveTv,
                            accent = broadcastColors.liveGreen,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateToChannels
                        )
                        MetricCard(
                            title = "Assinantes Ativos",
                            value = "${kpis.activeSubscribers}",
                            subtitle = "${kpis.trialSubscribers} em teste • ${kpis.expiredSubscribers} exp.",
                            icon = Icons.Filled.Groups,
                            accent = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateToSubscribers
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MetricCard(
                            title = "Conexões Ativas",
                            value = "${kpis.activeConnections}",
                            subtitle = "Limite: ${kpis.maxConnections}",
                            icon = Icons.Filled.Router,
                            accent = broadcastColors.warningAmber,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateToSubscribers
                        )
                        MetricCard(
                            title = "Banda Online",
                            value = String.format(Locale.US, "%.1f", kpis.totalBitrateMbps),
                            subtitle = "Mbps estimados",
                            icon = Icons.Filled.Speed,
                            accent = broadcastColors.accentViolet,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateToChannels
                        )
                    }
                }
            }

            // 3. Distribution Telemetry Chart (Real Firestore Data)
            item {
                TelemetryBreakdownCard(
                    kpis = kpis,
                    channels = channels,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                )
            }

            // 3.5 Operational Readiness Checklist
            item {
                ReadinessChecklistCard(
                    config = config,
                    kpis = kpis,
                    onNavigateToChannels = onNavigateToChannels,
                    onNavigateToBouquets = onNavigateToBouquets,
                    onNavigateToSubscribers = onNavigateToSubscribers,
                    onNavigateToSettings = onNavigateToSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                )
            }

            // 4. Quick Action Shortcuts
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SectionHeader(title = "Ações Rápidas")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickShortcutChip(
                            icon = Icons.Filled.PersonAdd,
                            label = "Assinantes",
                            tint = MaterialTheme.colorScheme.primary,
                            onClick = onNavigateToSubscribers,
                            testTag = "quick_subscribers"
                        )
                        QuickShortcutChip(
                            icon = Icons.Filled.AddCircleOutline,
                            label = "Gerenciar Fontes",
                            tint = broadcastColors.liveGreen,
                            onClick = onNavigateToChannels,
                            testTag = "quick_channels"
                        )
                        QuickShortcutChip(
                            icon = Icons.Filled.FileUpload,
                            label = "Carregar HLS Teste",
                            tint = broadcastColors.warningAmber,
                            onClick = onLoadTestStreams,
                            testTag = "quick_load_hls"
                        )
                    }
                }
            }

            // 5. Live Channels Preview
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SectionHeader(
                        title = "Monitor de Canais ao Vivo",
                        actionLabel = "Ver todos",
                        onActionClick = onNavigateToChannels
                    )
                    if (channels.isEmpty()) {
                        EmptyPanelState(
                            icon = Icons.Filled.LiveTv,
                            title = "Nenhuma fonte configurada",
                            description = "Cadastre suas URLs HLS/MPEG-TS/RTMP, importe uma lista M3U ou carregue 3 streams públicos HLS para testar o player agora.",
                            action = {
                                Button(
                                    onClick = onLoadTestStreams,
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("empty_load_hls_button")
                                ) {
                                    Text("Carregar Streams HLS de Teste")
                                }
                            }
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            channels.take(4).forEach { ch ->
                                CompactLiveChannelRow(
                                    channel = ch,
                                    onPlay = { onPlayChannel(ch) }
                                )
                            }
                        }
                    }
                }
            }

            // 6. Recent Activity Logs
            item {
                SectionHeader(
                    title = "Log de Automação e Auditoria",
                    actionLabel = if (logs.isNotEmpty()) "Limpar logs" else null,
                    onActionClick = if (logs.isNotEmpty()) onClearLogs else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                )
            }

            if (logs.isEmpty()) {
                item {
                    EmptyPanelState(
                        icon = Icons.Outlined.Info,
                        title = "Sem eventos registrados",
                        description = "Cada criação de assinante, renovação, importação M3U ou varredura aparecerá aqui em tempo real.",
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    )
                }
            } else {
                items(logs.take(10), key = { it.id }) { log ->
                    ActivityLogRow(
                        log = log,
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadinessChecklistCard(
    config: PanelConfig,
    kpis: PanelKpis,
    onNavigateToChannels: () -> Unit,
    onNavigateToBouquets: () -> Unit,
    onNavigateToSubscribers: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalBroadcastColors.current
    data class CheckItem(val title: String, val done: Boolean, val onClick: () -> Unit)
    val items = listOf(
        CheckItem("Canais cadastrados (${kpis.totalChannels})", kpis.totalChannels > 0, onNavigateToChannels),
        CheckItem("Buquês configurados (${kpis.totalBouquets})", kpis.totalBouquets > 0, onNavigateToBouquets),
        CheckItem("Assinantes ativos (${kpis.activeSubscribers + kpis.trialSubscribers})", (kpis.activeSubscribers + kpis.trialSubscribers) > 0, onNavigateToSubscribers),
        CheckItem("Acesso externo 4G / DDNS", config.externalAccessEnabled && !config.externalHost.isNullOrBlank(), onNavigateToSettings),
        CheckItem("Login por usuário do painel", config.panelLoginRequired && config.hasPanelCredentials(), onNavigateToSettings),
        CheckItem("Webhook de automação", !config.webhookUrl.isNullOrBlank(), onNavigateToSettings)
    )
    val doneCount = items.count { it.done }
    val allReady = doneCount == items.size

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (allReady) colors.liveGreen.copy(alpha = 0.45f) else colors.borderSubtle
        ),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Prontidão Operacional",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = if (allReady) colors.liveGreenContainer else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "$doneCount/${items.size} prontos",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (allReady) colors.liveGreen else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            items.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = item.onClick)
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (item.done) Icons.Outlined.CheckCircle else Icons.Outlined.WarningAmber,
                        contentDescription = null,
                        tint = if (item.done) colors.liveGreen else colors.warningAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (!item.done) {
                        Text(
                            text = "Configurar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryBreakdownCard(
    kpis: PanelKpis,
    channels: List<ChannelStream>,
    modifier: Modifier = Modifier
) {
    val colors = LocalBroadcastColors.current
    val onlineCount = channels.count { it.status == StreamStatus.ONLINE.name }
    val standbyCount = channels.count { it.status == StreamStatus.STANDBY.name }
    val offlineCount = channels.count { it.status == StreamStatus.OFFLINE.name }
    val totalCh = (onlineCount + standbyCount + offlineCount).coerceAtLeast(1)

    val subTotal = (kpis.activeSubscribers + kpis.trialSubscribers + kpis.expiredSubscribers).coerceAtLeast(1)

    val green = colors.liveGreen
    val amber = colors.warningAmber
    val red = colors.offlineRed
    val cyan = MaterialTheme.colorScheme.primary
    val trackBg = MaterialTheme.colorScheme.surfaceVariant

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Saúde do Painel em Tempo Real",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            // Streams distribution bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Fontes de Canais", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "$onlineCount On • $standbyCount Stb • $offlineCount Off",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StackedBarCanvas(
                    segments = listOf(
                        onlineCount.toFloat() / totalCh to green,
                        standbyCount.toFloat() / totalCh to amber,
                        offlineCount.toFloat() / totalCh to red
                    ),
                    hasData = channels.isNotEmpty(),
                    trackColor = trackBg
                )
            }

            // Subscribers distribution bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Status de Assinantes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        "${kpis.activeSubscribers} Ativos • ${kpis.trialSubscribers} Teste • ${kpis.expiredSubscribers} Exp.",
                        fontFamily = MonoFontFamily,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                StackedBarCanvas(
                    segments = listOf(
                        kpis.activeSubscribers.toFloat() / subTotal to green,
                        kpis.trialSubscribers.toFloat() / subTotal to cyan,
                        kpis.expiredSubscribers.toFloat() / subTotal to amber
                    ),
                    hasData = kpis.totalSubscribers > 0,
                    trackColor = trackBg
                )
            }
        }
    }
}

@Composable
private fun StackedBarCanvas(
    segments: List<Pair<Float, Color>>,
    hasData: Boolean,
    trackColor: Color
) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(10.dp)
            .clip(RoundedCornerShape(999.dp))
    ) {
        drawRoundRect(
            color = trackColor,
            topLeft = Offset.Zero,
            size = size,
            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
        )
        if (!hasData) return@Canvas
        var startX = 0f
        segments.forEach { (fraction, color) ->
            val segWidth = size.width * fraction.coerceIn(0f, 1f)
            if (segWidth > 0.5f) {
                drawRect(
                    color = color,
                    topLeft = Offset(startX, 0f),
                    size = Size(segWidth, size.height)
                )
                startX += segWidth
            }
        }
    }
}

@Composable
private fun QuickShortcutChip(
    icon: ImageVector,
    label: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String
) {
    val colors = LocalBroadcastColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier
            .height(48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CompactLiveChannelRow(
    channel: ChannelStream,
    onPlay: () -> Unit
) {
    val colors = LocalBroadcastColors.current
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPlay)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = "Assistir ${channel.name}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${channel.categoryName} • ${channel.streamType} • ${channel.resolution}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StreamStatusPill(StreamStatus.safeValueOf(channel.status))
        }
    }
}

@Composable
private fun ActivityLogRow(
    log: ActivityLog,
    modifier: Modifier = Modifier
) {
    val colors = LocalBroadcastColors.current
    val (icon, tint) = when (LogSeverity.safeValueOf(log.severity)) {
        LogSeverity.SUCCESS -> Icons.Outlined.CheckCircle to colors.liveGreen
        LogSeverity.WARNING -> Icons.Outlined.WarningAmber to colors.warningAmber
        LogSeverity.ERROR -> Icons.Outlined.ErrorOutline to colors.offlineRed
        LogSeverity.INFO -> Icons.Outlined.Info to MaterialTheme.colorScheme.primary
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, colors.borderSubtle),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = log.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${log.action} • ${M3uHelper.formatRelativeTime(log.createdAt?.toDate())}",
                    fontFamily = MonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }
        }
    }
}
