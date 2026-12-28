package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.M3uHelper
import com.example.data.NetworkHelper
import com.example.data.OutputFormat
import com.example.data.PanelConfig
import com.example.ui.UiState
import com.example.ui.components.MonoCopyBox
import com.example.ui.theme.LocalBroadcastColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun SettingsScreen(
    panelConfigState: UiState<PanelConfig>,
    userName: String?,
    userEmail: String?,
    userId: String,
    publicIp: String?,
    isFetchingIp: Boolean,
    isTestingWebhook: Boolean = false,
    isBusy: Boolean,
    onDetectPublicIp: ((String) -> Unit) -> Unit,
    onTestWebhook: (String) -> Unit = {},
    onBuildBackupJson: () -> String = { "{}" },
    onSaveConfig: (PanelConfig) -> Unit,
    onLockPanel: () -> Unit,
    onCopyText: (String, String) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalBroadcastColors.current
    val networkStatus = remember(context) { NetworkHelper.getNetworkStatus(context) }
    val remoteConfig = (panelConfigState as? UiState.Success)?.data ?: PanelConfig()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val json = onBuildBackupJson()
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onCopyText(json, "Backup JSON salvo com sucesso!")
            }.onFailure {
                onCopyText(json, "Erro ao salvar arquivo — backup copiado.")
            }
        }
    }

    var serverName by remember { mutableStateOf(remoteConfig.serverName) }
    var serverHost by remember { mutableStateOf(remoteConfig.serverHost) }
    var serverPort by remember { mutableStateOf(remoteConfig.serverPort.toString()) }
    var rtmpPort by remember { mutableStateOf(remoteConfig.rtmpPort.toString()) }
    var maxConnections by remember { mutableStateOf(remoteConfig.maxTotalConnections.toString()) }
    var defaultTrialHours by remember { mutableStateOf(remoteConfig.defaultTrialHours.toString()) }
    var outputFormat by remember { mutableStateOf(OutputFormat.safeFromValue(remoteConfig.defaultOutputFormat)) }
    var autoExpireEnabled by remember { mutableStateOf(remoteConfig.autoExpireEnabled) }
    var webhookUrl by remember { mutableStateOf(remoteConfig.webhookUrl.orEmpty()) }

    // External Access (4G / External Wi-Fi)
    var externalAccessEnabled by remember { mutableStateOf(remoteConfig.externalAccessEnabled) }
    var externalHost by remember { mutableStateOf(remoteConfig.externalHost.orEmpty()) }
    var externalPort by remember { mutableStateOf((remoteConfig.externalPort ?: remoteConfig.serverPort).toString()) }
    var useHttpsExternal by remember { mutableStateOf(remoteConfig.useHttpsExternal) }

    // Panel Username/Password Login
    var panelLoginRequired by remember { mutableStateOf(remoteConfig.panelLoginRequired) }
    var panelUsername by remember { mutableStateOf(remoteConfig.panelUsername.orEmpty()) }
    var newPanelPassword by remember { mutableStateOf("") }

    var localError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(
        remoteConfig.updatedAt,
        remoteConfig.serverHost,
        remoteConfig.serverName,
        remoteConfig.externalAccessEnabled,
        remoteConfig.panelLoginRequired
    ) {
        serverName = remoteConfig.serverName
        serverHost = remoteConfig.serverHost
        serverPort = remoteConfig.serverPort.toString()
        rtmpPort = remoteConfig.rtmpPort.toString()
        maxConnections = remoteConfig.maxTotalConnections.toString()
        defaultTrialHours = remoteConfig.defaultTrialHours.toString()
        outputFormat = OutputFormat.safeFromValue(remoteConfig.defaultOutputFormat)
        autoExpireEnabled = remoteConfig.autoExpireEnabled
        webhookUrl = remoteConfig.webhookUrl.orEmpty()
        externalAccessEnabled = remoteConfig.externalAccessEnabled
        externalHost = remoteConfig.externalHost.orEmpty()
        externalPort = (remoteConfig.externalPort ?: remoteConfig.serverPort).toString()
        useHttpsExternal = remoteConfig.useHttpsExternal
        panelLoginRequired = remoteConfig.panelLoginRequired
        panelUsername = remoteConfig.panelUsername.orEmpty()
    }

    val previewConfig = PanelConfig(
        serverHost = serverHost,
        serverPort = serverPort.toLongOrNull() ?: 8080L,
        externalAccessEnabled = externalAccessEnabled,
        externalHost = externalHost.ifBlank { null },
        externalPort = externalPort.toLongOrNull() ?: 8080L,
        useHttpsExternal = useHttpsExternal,
        defaultOutputFormat = outputFormat.value
    )
    val activeBaseUrl = M3uHelper.resolveActiveBaseUrl(previewConfig, preferExternal = externalAccessEnabled)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Account card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(50.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Filled.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userName?.takeIf { it.isNotBlank() } ?: "Administrador",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = userEmail.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "ID: ${userId.take(12)}...",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    if (remoteConfig.hasPanelCredentials()) {
                        OutlinedButton(
                            onClick = onLockPanel,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(48.dp).testTag("lock_panel_button")
                        ) {
                            Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Bloquear", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // External Access Card (4G / External Wi-Fi)
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Filled.Public,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Acesso Externo (4G / Wi-Fi Externo)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (networkStatus.isConnected) colors.liveGreenContainer else colors.offlineRedContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Wifi,
                                    contentDescription = null,
                                    tint = if (networkStatus.isConnected) colors.liveGreen else colors.offlineRed,
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = networkStatus.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (networkStatus.isConnected) colors.liveGreen else colors.offlineRed
                                )
                            }
                        }
                    }

                    Text(
                        text = "Configure um domínio DDNS, proxy reverso HTTPS ou seu IP público para que clientes e você acessem as fontes via 4G/5G ou Wi-Fi fora da rede local.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ativar links externos por padrão", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = externalAccessEnabled,
                            onCheckedChange = { externalAccessEnabled = it }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = externalHost,
                            onValueChange = { externalHost = it },
                            label = { Text("Domínio DDNS ou IP Público") },
                            placeholder = { Text("meu-painel.ddns.net") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("settings_external_host")
                        )
                        OutlinedButton(
                            onClick = {
                                onDetectPublicIp { ip ->
                                    if (externalHost.isBlank()) externalHost = ip
                                }
                            },
                            enabled = !isFetchingIp,
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            modifier = Modifier.height(54.dp).testTag("detect_public_ip_button")
                        ) {
                            if (isFetchingIp) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text("IP\nAtual", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    if (!publicIp.isNullOrBlank()) {
                        Text(
                            text = "IP público detectado agora: $publicIp",
                            fontFamily = MonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.liveGreen
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = externalPort,
                            onValueChange = { externalPort = it.filter(Char::isDigit) },
                            label = { Text("Porta externa") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Usar HTTPS", style = MaterialTheme.typography.bodyMedium)
                            Switch(checked = useHttpsExternal, onCheckedChange = { useHttpsExternal = it })
                        }
                    }

                    MonoCopyBox(
                        label = "Endpoint Externo Ativo",
                        value = activeBaseUrl,
                        onCopy = { onCopyText(activeBaseUrl, "URL externa copiada!") },
                        testTag = "copy_external_endpoint_button"
                    )
                }
            }
        }

        // Panel User Login Card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Filled.Lock,
                            contentDescription = null,
                            tint = colors.warningAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Login via Usuário do Painel",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Defina um usuário e senha de operador (armazenada com hash SHA-256 + salt) para bloquear o acesso ao painel ou alternar entre administrador e assinante.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = panelUsername,
                        onValueChange = { panelUsername = it.trim() },
                        label = { Text("Usuário do painel (3–40 chars)") },
                        placeholder = { Text("admin_core") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_panel_username")
                    )
                    OutlinedTextField(
                        value = newPanelPassword,
                        onValueChange = { newPanelPassword = it },
                        label = {
                            Text(
                                if (remoteConfig.hasPanelCredentials()) "Nova senha (deixe vazio para manter)"
                                else "Senha do painel (mín. 4 chars)"
                            )
                        },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_panel_password")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Exigir login por usuário ao abrir", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Solicita usuário/senha do painel antes de exibir o dashboard",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = panelLoginRequired,
                            onCheckedChange = { panelLoginRequired = it }
                        )
                    }
                }
            }
        }

        // Server config card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Configuração Local do Servidor Xtream Codes",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    OutlinedTextField(
                        value = serverName,
                        onValueChange = { serverName = it },
                        label = { Text("Nome do servidor") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_server_name")
                    )
                    OutlinedTextField(
                        value = serverHost,
                        onValueChange = { serverHost = it },
                        label = { Text("Host / Domínio Base") },
                        placeholder = { Text("https://painel.seudominio.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_server_host")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = serverPort,
                            onValueChange = { serverPort = it.filter(Char::isDigit) },
                            label = { Text("Porta HTTP") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rtmpPort,
                            onValueChange = { rtmpPort = it.filter(Char::isDigit) },
                            label = { Text("Porta RTMP") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = maxConnections,
                            onValueChange = { maxConnections = it.filter(Char::isDigit) },
                            label = { Text("Máx. conexões") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = defaultTrialHours,
                            onValueChange = { defaultTrialHours = it.filter(Char::isDigit) },
                            label = { Text("Teste padrão (h)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text("Formato de saída padrão", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutputFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = outputFormat == fmt,
                                onClick = { outputFormat = fmt },
                                label = { Text(fmt.label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = webhookUrl,
                            onValueChange = { webhookUrl = it },
                            label = { Text("Webhook de notificação (opcional)") },
                            placeholder = { Text("https://api.seusistema.com/webhook") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = { onTestWebhook(webhookUrl) },
                            enabled = webhookUrl.isNotBlank() && !isTestingWebhook,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(52.dp).testTag("test_webhook_button")
                        ) {
                            if (isTestingWebhook) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Filled.Send, contentDescription = "Testar webhook", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Testar", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Expiração automática", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "Marca assinantes vencidos durante varreduras",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoExpireEnabled, onCheckedChange = { autoExpireEnabled = it })
                    }
                }
            }
        }

        if (localError != null) {
            item {
                Text(
                    localError.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                )
            }
        }

        // Save button
        item {
            Button(
                onClick = {
                    val port = serverPort.toLongOrNull() ?: 0L
                    val rtmp = rtmpPort.toLongOrNull() ?: 0L
                    val maxC = maxConnections.toLongOrNull() ?: 0L
                    val trialH = defaultTrialHours.toLongOrNull() ?: 0L
                    val extPort = externalPort.toLongOrNull()?.takeIf { it in 1..65535 }
                    if (serverName.trim().length < 2) {
                        localError = "Informe o nome do servidor."
                        return@Button
                    }
                    if (serverHost.trim().length < 4) {
                        localError = "Informe o host base."
                        return@Button
                    }
                    if (port !in 1..65535 || rtmp !in 1..65535) {
                        localError = "As portas devem estar entre 1 e 65535."
                        return@Button
                    }
                    if (maxC !in 1..100000) {
                        localError = "Limite de conexões entre 1 e 100000."
                        return@Button
                    }
                    if (trialH !in 1..168) {
                        localError = "Horas de teste entre 1 e 168."
                        return@Button
                    }

                    // Validate / hash operator panel credentials
                    val cleanPanelUser = panelUsername.trim().takeIf { it.isNotBlank() }
                    var finalSalt = remoteConfig.panelPasswordSalt
                    var finalHash = remoteConfig.panelPasswordHash
                    if (panelLoginRequired && cleanPanelUser == null) {
                        localError = "Informe um usuário do painel para ativar o login."
                        return@Button
                    }
                    if (cleanPanelUser != null && cleanPanelUser.length !in 3..40) {
                        localError = "Usuário do painel deve ter entre 3 e 40 caracteres."
                        return@Button
                    }
                    if (newPanelPassword.isNotBlank()) {
                        if (newPanelPassword.length < 4) {
                            localError = "A senha do painel deve ter pelo menos 4 caracteres."
                            return@Button
                        }
                        val salt = NetworkHelper.generateSalt()
                        finalSalt = salt
                        finalHash = NetworkHelper.hashPanelPassword(newPanelPassword, salt)
                    } else if (panelLoginRequired && finalHash.isNullOrBlank()) {
                        localError = "Defina uma senha para ativar o login por usuário."
                        return@Button
                    }

                    localError = null
                    onSaveConfig(
                        PanelConfig(
                            id = "panel",
                            serverName = serverName.trim(),
                            serverHost = serverHost.trim(),
                            serverPort = port,
                            rtmpPort = rtmp,
                            defaultOutputFormat = outputFormat.value,
                            maxTotalConnections = maxC,
                            autoExpireEnabled = autoExpireEnabled,
                            defaultTrialHours = trialH,
                            webhookUrl = webhookUrl.trim().ifBlank { null },
                            externalAccessEnabled = externalAccessEnabled,
                            externalHost = externalHost.trim().ifBlank { null },
                            externalPort = extPort ?: port,
                            useHttpsExternal = useHttpsExternal,
                            panelLoginRequired = panelLoginRequired,
                            panelUsername = cleanPanelUser,
                            panelPasswordHash = finalHash,
                            panelPasswordSalt = finalSalt
                        )
                    )
                    newPanelPassword = ""
                },
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .height(52.dp)
                    .testTag("save_settings_button")
            ) {
                Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (isBusy) "Salvando..." else "Salvar Todas as Configurações", fontWeight = FontWeight.Bold)
            }
        }

        // API Templates
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Endpoints Compatíveis Xtream Codes (4G / Wi-Fi)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val getPhp = "$activeBaseUrl/get.php?username=USER&password=PASS&type=m3u_plus&output=${outputFormat.value}"
                    val apiPhp = "$activeBaseUrl/player_api.php?username=USER&password=PASS"
                    MonoCopyBox("Playlist M3U Plus", getPhp, onCopy = { onCopyText(getPhp, "Template get.php copiado!") })
                    MonoCopyBox("Player API JSON", apiPhp, onCopy = { onCopyText(apiPhp, "Template player_api.php copiado!") })
                }
            }
        }

        // Backup & Export card
        item {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, colors.borderSubtle),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Backup e Exportação do Painel",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Salve um arquivo JSON completo com configurações, categorias, canais, buquês e assinantes (senhas e hashes ficam protegidos e fora do arquivo).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { exportBackupLauncher.launch("xtream_core_backup.json") },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("export_backup_json_button")
                    ) {
                        Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Exportar Backup JSON", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Sign out button
        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.offlineRed),
                border = BorderStroke(1.dp, colors.offlineRed.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .height(50.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sair da Conta Google", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
