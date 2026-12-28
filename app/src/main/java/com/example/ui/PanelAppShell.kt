package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.example.R
import com.example.data.ExternalXtreamSession
import com.example.data.M3uHelper
import com.example.data.PanelConfig
import com.example.data.SubscriberLine
import com.example.data.XtreamRepository
import com.example.ui.auth.PanelUserLockScreen
import com.example.ui.auth.performSignOut
import com.example.ui.components.LiveStreamPlayerDialog
import com.example.ui.components.PulsingLiveDot
import com.example.ui.screens.BouquetsScreen
import com.example.ui.screens.ChannelsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.ExternalXtreamScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscribersScreen
import com.example.ui.theme.LocalBroadcastColors
import com.google.firebase.firestore.FirebaseFirestore

enum class PanelDestination(
    val route: String,
    val label: String,
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", "Painel", "Xtream Core", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
    CHANNELS("channels", "Canais", "Fontes & Canais", Icons.Filled.LiveTv, Icons.Outlined.LiveTv),
    SUBSCRIBERS("subscribers", "Assinantes", "Assinantes", Icons.Filled.Groups, Icons.Outlined.Groups),
    BOUQUETS("bouquets", "Buquês", "Buquês e Categorias", Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
    SETTINGS("settings", "Ajustes", "Configurações", Icons.Filled.Settings, Icons.Outlined.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PanelAppShell(
    currentUserId: String,
    userName: String?,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = LocalBroadcastColors.current
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: XtreamViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                XtreamViewModel(XtreamRepository(db), currentUserId)
            }
        }
    )

    val panelConfigState by viewModel.panelConfigState.collectAsStateWithLifecycle()
    val categoriesState by viewModel.categoriesState.collectAsStateWithLifecycle()
    val channelsState by viewModel.channelsState.collectAsStateWithLifecycle()
    val bouquetsState by viewModel.bouquetsState.collectAsStateWithLifecycle()
    val subscribersState by viewModel.subscribersState.collectAsStateWithLifecycle()
    val logsState by viewModel.logsState.collectAsStateWithLifecycle()
    val kpis by viewModel.kpis.collectAsStateWithLifecycle()
    val playingChannel by viewModel.playingChannel.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val probeResults by viewModel.probeResults.collectAsStateWithLifecycle()
    val probingChannelIds by viewModel.probingChannelIds.collectAsStateWithLifecycle()
    val publicIp by viewModel.publicIp.collectAsStateWithLifecycle()
    val isFetchingIp by viewModel.isFetchingIp.collectAsStateWithLifecycle()
    val isProbingAll by viewModel.isProbingAll.collectAsStateWithLifecycle()
    val probeProgress by viewModel.probeProgress.collectAsStateWithLifecycle()
    val isTestingWebhook by viewModel.isTestingWebhook.collectAsStateWithLifecycle()

    var currentDest by remember { mutableStateOf(PanelDestination.DASHBOARD) }
    var triggerAddSheet by remember { mutableStateOf(false) }

    // Panel operator/subscriber username/password lock state
    var hasAppliedInitialLock by remember { mutableStateOf(false) }
    var isPanelLocked by remember { mutableStateOf(false) }
    var subscriberSession by remember { mutableStateOf<SubscriberLine?>(null) }

    LaunchedEffect(panelConfigState) {
        val loaded = (panelConfigState as? UiState.Success)?.data
        if (loaded != null && !hasAppliedInitialLock) {
            hasAppliedInitialLock = true
            if (loaded.panelLoginRequired && loaded.hasPanelCredentials()) {
                isPanelLocked = true
            }
        }
    }

    BackHandler(enabled = currentDest != PanelDestination.DASHBOARD && !isPanelLocked && subscriberSession == null) {
        currentDest = PanelDestination.DASHBOARD
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun copyToClipboard(text: String, feedback: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Xtream Core", text))
        viewModel.notifyMessage(feedback)
    }

    val activeConfig = (panelConfigState as? UiState.Success)?.data ?: PanelConfig()
    val allChannels = (channelsState as? UiState.Success)?.data.orEmpty()
    val allCategories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val allBouquets = (bouquetsState as? UiState.Success)?.data.orEmpty()
    val allSubscribers = (subscribersState as? UiState.Success)?.data.orEmpty()

    if (subscriberSession != null) {
        val sub = subscriberSession!!
        val allowedChannelIds = remember(sub.bouquetIds, allBouquets) {
            if (sub.bouquetIds.isEmpty()) emptySet()
            else allBouquets.filter { it.id in sub.bouquetIds }.flatMap { it.channelIds }.toSet()
        }
        val visibleChannels = remember(allChannels, allowedChannelIds) {
            if (allowedChannelIds.isEmpty()) allChannels
            else allChannels.filter { it.id in allowedChannelIds }
        }
        val subSession = remember(sub, activeConfig, visibleChannels, allCategories) {
            ExternalXtreamSession(
                serverBaseUrl = M3uHelper.resolveActiveBaseUrl(activeConfig),
                username = sub.username,
                password = sub.password,
                status = sub.status,
                maxConnections = sub.maxConnections.toString(),
                expiresAtEpochMs = sub.expiresAtEpochMs,
                categories = allCategories,
                channels = visibleChannels
            )
        }
        ExternalXtreamScreen(
            session = subSession,
            onSignOut = {
                subscriberSession = null
                isPanelLocked = true
            }
        )
        return
    }

    if (isPanelLocked) {
        PanelUserLockScreen(
            config = activeConfig,
            subscribers = allSubscribers,
            onUnlockAdmin = { isPanelLocked = false },
            onUnlockSubscriber = { sub ->
                isPanelLocked = false
                subscriberSession = sub
            },
            onSignOutGoogle = {
                performSignOut(
                    context = context,
                    scope = scope
                )
            }
        )
        return
    }

    val logoPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.ic_xtream_logo_fg)
    } else null

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useRail = maxWidth >= 680.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxHeight()
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .windowInsetsPadding(WindowInsets.navigationBars)
                ) {
                    Spacer(Modifier.size(12.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                        modifier = Modifier.size(40.dp)
                    ) {
                        AsyncImage(
                            model = R.drawable.ic_xtream_logo_fg,
                            contentDescription = "Xtream Core",
                            placeholder = logoPainter,
                            error = logoPainter,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape)
                        )
                    }
                    Spacer(Modifier.size(20.dp))
                    PanelDestination.entries.forEach { dest ->
                        val selected = currentDest == dest
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentDest = dest },
                            icon = {
                                Icon(
                                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                    contentDescription = dest.label
                                )
                            },
                            label = { Text(dest.label, maxLines = 1) },
                            colors = NavigationRailItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            ),
                            modifier = Modifier.testTag("nav_${dest.route}")
                        )
                    }
                }
                VerticalDivider(color = colors.borderSubtle, thickness = 1.dp)
            }

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    Column {
                        TopAppBar(
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            title = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (!useRail) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MaterialTheme.colorScheme.background,
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            AsyncImage(
                                                model = R.drawable.ic_xtream_logo_fg,
                                                contentDescription = "Logotipo Xtream Core",
                                                placeholder = logoPainter,
                                                error = logoPainter,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                                            )
                                        }
                                    }
                                    Column {
                                        Text(
                                            text = currentDest.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            PulsingLiveDot(color = colors.liveGreen, sizeDp = 6)
                                            Text(
                                                text = "${kpis.onlineChannels} online • ${kpis.activeSubscribers} ativos",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            },
                            actions = {
                                Spacer(Modifier.width(8.dp))
                            }
                        )
                        HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        Column {
                            HorizontalDivider(color = colors.borderSubtle, thickness = 1.dp)
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                PanelDestination.entries.forEach { dest ->
                                    val selected = currentDest == dest
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { currentDest = dest },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                                contentDescription = dest.label
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = dest.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        ),
                                        modifier = Modifier.testTag("nav_${dest.route}")
                                    )
                                }
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (currentDest == PanelDestination.CHANNELS ||
                        currentDest == PanelDestination.SUBSCRIBERS ||
                        currentDest == PanelDestination.BOUQUETS
                    ) {
                        FloatingActionButton(
                            onClick = { triggerAddSheet = true },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_${currentDest.route}")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "Adicionar em ${currentDest.label}"
                            )
                        }
                    }
                },
                modifier = Modifier.weight(1f)
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentDest) {
                        PanelDestination.DASHBOARD -> DashboardScreen(
                            panelConfigState = panelConfigState,
                            channelsState = channelsState,
                            logsState = logsState,
                            kpis = kpis,
                            isBusy = isBusy,
                            onNavigateToChannels = { currentDest = PanelDestination.CHANNELS },
                            onNavigateToSubscribers = { currentDest = PanelDestination.SUBSCRIBERS },
                            onNavigateToBouquets = { currentDest = PanelDestination.BOUQUETS },
                            onNavigateToSettings = { currentDest = PanelDestination.SETTINGS },
                            onPlayChannel = viewModel::openLivePlayer,
                            onRunAutomationSweep = viewModel::runAutomationSweep,
                            onLoadTestStreams = viewModel::loadPublicTestStreams,
                            onClearLogs = viewModel::clearLogs
                        )

                        PanelDestination.CHANNELS -> ChannelsScreen(
                            channelsState = channelsState,
                            categoriesState = categoriesState,
                            probeResults = probeResults,
                            probingChannelIds = probingChannelIds,
                            isProbingAll = isProbingAll,
                            probeProgress = probeProgress,
                            isBusy = isBusy,
                            showAddSheetInitially = triggerAddSheet,
                            onAddSheetConsumed = { triggerAddSheet = false },
                            onPlayChannel = viewModel::openLivePlayer,
                            onSaveChannel = viewModel::saveChannel,
                            onToggleStatus = viewModel::toggleChannelStatus,
                            onDeleteChannel = viewModel::deleteChannel,
                            onProbeChannel = viewModel::probeChannel,
                            onProbeAllChannels = { viewModel.probeAllChannels(updateStatusInCloud = true) },
                            onRemoveDuplicates = viewModel::removeDuplicateChannels,
                            onImportEntries = viewModel::importEntries,
                            onReorganizeCategories = viewModel::reorganizeCategories,
                            onLoadTestStreams = viewModel::loadPublicTestStreams,
                            onCopyText = ::copyToClipboard
                        )

                        PanelDestination.SUBSCRIBERS -> SubscribersScreen(
                            subscribersState = subscribersState,
                            bouquetsState = bouquetsState,
                            panelConfigState = panelConfigState,
                            isBusy = isBusy,
                            showAddSheetInitially = triggerAddSheet,
                            onAddSheetConsumed = { triggerAddSheet = false },
                            onSaveSubscriber = viewModel::saveSubscriber,
                            onExtendDays = viewModel::extendSubscriber,
                            onSetStatus = viewModel::setSubscriberStatus,
                            onDeleteSubscriber = viewModel::deleteSubscriber,
                            onRunAutomationSweep = viewModel::runAutomationSweep,
                            onCreateQuickTrial = viewModel::createQuickTrialSubscriber,
                            onCopyText = ::copyToClipboard
                        )

                        PanelDestination.BOUQUETS -> BouquetsScreen(
                            bouquetsState = bouquetsState,
                            categoriesState = categoriesState,
                            channelsState = channelsState,
                            isBusy = isBusy,
                            showAddSheetInitially = triggerAddSheet,
                            onAddSheetConsumed = { triggerAddSheet = false },
                            onSaveBouquet = viewModel::saveBouquet,
                            onToggleBouquetActive = viewModel::toggleBouquetActive,
                            onDeleteBouquet = viewModel::deleteBouquet,
                            onSaveCategory = viewModel::saveCategory,
                            onDeleteCategory = viewModel::deleteCategory
                        )

                        PanelDestination.SETTINGS -> SettingsScreen(
                            panelConfigState = panelConfigState,
                            userName = userName,
                            userEmail = userEmail,
                            userId = currentUserId,
                            publicIp = publicIp,
                            isFetchingIp = isFetchingIp,
                            isTestingWebhook = isTestingWebhook,
                            isBusy = isBusy,
                            onDetectPublicIp = viewModel::detectPublicIp,
                            onTestWebhook = viewModel::testWebhook,
                            onBuildBackupJson = viewModel::buildBackupJson,
                            onSaveConfig = { cfg -> viewModel.savePanelConfig(cfg) },
                            onLockPanel = {
                                if (activeConfig.hasPanelCredentials()) {
                                    isPanelLocked = true
                                    subscriberSession = null
                                } else {
                                    viewModel.notifyMessage("Defina usuário e senha do painel antes de bloquear.")
                                }
                            },
                            onCopyText = ::copyToClipboard,
                            onSignOut = {
                                performSignOut(
                                    context = context,
                                    scope = scope
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    playingChannel?.let { channel ->
        LiveStreamPlayerDialog(
            channel = channel,
            onDismiss = viewModel::closeLivePlayer,
            onCopyUrl = { url -> copyToClipboard(url, "URL do stream copiada!") }
        )
    }
}
