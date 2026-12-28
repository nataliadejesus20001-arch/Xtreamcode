package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.M3uHelper
import com.example.data.NetworkHelper
import com.example.data.ParsedM3uEntry
import com.example.ui.theme.LocalBroadcastColors
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportM3uOrganizerSheet(
    existingUrls: Set<String>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirmImport: (List<ParsedM3uEntry>) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colors = LocalBroadcastColors.current

    var sourceTab by remember { mutableIntStateOf(0) } // 0=URL, 1=Arquivo, 2=Colar
    var remoteUrl by remember { mutableStateOf("") }
    var rawText by remember { mutableStateOf("") }
    var defaultCategory by remember { mutableStateOf("Importados") }
    var selectedFileName by remember { mutableStateOf<String?>(null) }

    var isExtracting by remember { mutableStateOf(false) }
    var extractError by remember { mutableStateOf<String?>(null) }
    var extractedEntries by remember { mutableStateOf<List<ParsedM3uEntry>>(emptyList()) }
    var selectedCategories by remember { mutableStateOf<Set<String>>(emptySet()) }
    var categoryFilterText by remember { mutableStateOf("") }

    fun applyExtracted(text: String) {
        val parsed = M3uHelper.parseM3uPlaylist(text, defaultCategory.ifBlank { "Importados" })
        if (parsed.isEmpty()) {
            extractError = "Nenhum canal válido encontrado (#EXTINF + URL HTTP/HTTPS/RTMP)."
            extractedEntries = emptyList()
            selectedCategories = emptySet()
        } else {
            extractError = null
            extractedEntries = parsed
            selectedCategories = parsed.map { it.categoryName }.toSet()
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        selectedFileName = uri.lastPathSegment ?: "lista.m3u"
        scope.launch {
            isExtracting = true
            extractError = null
            val textResult = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Não foi possível ler o arquivo.")
                }
            }
            isExtracting = false
            textResult.onSuccess { text ->
                rawText = text.take(200_000)
                applyExtracted(text)
            }.onFailure { err ->
                extractError = err.localizedMessage ?: "Falha ao abrir arquivo."
            }
        }
    }

    val groupedByCategory = remember(extractedEntries, existingUrls) {
        extractedEntries.groupBy { it.categoryName }
            .mapValues { (_, list) ->
                val newCount = list.count { it.streamUrl.trim() !in existingUrls }
                list.size to newCount
            }
            .toList()
            .sortedByDescending { it.second.second }
    }

    val filteredCategories = remember(groupedByCategory, categoryFilterText) {
        val q = categoryFilterText.trim()
        if (q.isEmpty()) groupedByCategory
        else groupedByCategory.filter { it.first.contains(q, ignoreCase = true) }
    }

    val selectedEntriesToImport = remember(extractedEntries, selectedCategories, existingUrls) {
        extractedEntries.filter {
            it.categoryName in selectedCategories && it.streamUrl.trim() !in existingUrls
        }
    }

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
                text = "Importar e Organizar Lista M3U",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Extraia canais por URL (4G/Wi-Fi), arquivo .m3u ou texto e escolha exatamente quais categorias deseja criar automaticamente.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            PrimaryTabRow(
                selectedTabIndex = sourceTab,
                containerColor = MaterialTheme.colorScheme.background,
                contentColor = MaterialTheme.colorScheme.primary
            ) {
                Tab(selected = sourceTab == 0, onClick = { sourceTab = 0 }, text = { Text("URL Remota") })
                Tab(selected = sourceTab == 1, onClick = { sourceTab = 1 }, text = { Text("Arquivo") })
                Tab(selected = sourceTab == 2, onClick = { sourceTab = 2 }, text = { Text("Colar M3U") })
            }

            OutlinedTextField(
                value = defaultCategory,
                onValueChange = { defaultCategory = it },
                label = { Text("Categoria padrão (quando ausente)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            when (sourceTab) {
                0 -> {
                    OutlinedTextField(
                        value = remoteUrl,
                        onValueChange = { remoteUrl = it },
                        label = { Text("URL da lista (.m3u / get.php)") },
                        placeholder = { Text("https://servidor.com/get.php?username=...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("m3u_remote_url_input")
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                isExtracting = true
                                extractError = null
                                val result = NetworkHelper.downloadRemoteM3u(remoteUrl)
                                isExtracting = false
                                result.onSuccess { text ->
                                    applyExtracted(text)
                                }.onFailure { err ->
                                    extractError = err.localizedMessage ?: "Falha ao baixar lista."
                                }
                            }
                        },
                        enabled = remoteUrl.isNotBlank() && !isExtracting,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("fetch_m3u_url_button")
                    ) {
                        if (isExtracting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Baixando e extraindo...")
                        } else {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Baixar e Extrair Canais")
                        }
                    }
                }
                1 -> {
                    OutlinedButton(
                        onClick = {
                            openDocumentLauncher.launch(arrayOf("audio/x-mpegurl", "application/vnd.apple.mpegurl", "text/plain", "*/*"))
                        },
                        enabled = !isExtracting,
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("pick_m3u_file_button")
                    ) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(selectedFileName ?: "Selecionar arquivo .m3u / .m3u8 / .txt")
                    }
                }
                2 -> {
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it },
                        label = { Text("Conteúdo M3U (#EXTINF + URL)") },
                        placeholder = {
                            Text("#EXTM3U\n#EXTINF:-1 group-title=\"Esportes\",Canal HD\nhttps://exemplo.com/stream.m3u8")
                        },
                        minLines = 5,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth().testTag("m3u_raw_input")
                    )
                    OutlinedButton(
                        onClick = { applyExtracted(rawText) },
                        enabled = rawText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("extract_m3u_text_button")
                    ) {
                        Text("Extrair e Organizar Categorias")
                    }
                }
            }

            if (extractError != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = extractError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            // Category Extraction Organizer Preview
            if (extractedEntries.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.background,
                    border = BorderStroke(1.dp, colors.borderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${extractedEntries.size} canais extraídos",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.liveGreen
                                )
                                Text(
                                    text = "${groupedByCategory.size} categorias detectadas • ${selectedEntriesToImport.size} novos",
                                    fontFamily = MonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                TextButton(onClick = {
                                    selectedCategories = groupedByCategory.map { it.first }.toSet()
                                }) { Text("Todas") }
                                TextButton(onClick = { selectedCategories = emptySet() }) {
                                    Text("Limpar")
                                }
                            }
                        }

                        if (groupedByCategory.size > 4) {
                            OutlinedTextField(
                                value = categoryFilterText,
                                onValueChange = { categoryFilterText = it },
                                placeholder = { Text("Filtrar categorias...") },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            filteredCategories.forEach { (catName, counts) ->
                                val (totalInCat, newInCat) = counts
                                val checked = catName in selectedCategories
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            selectedCategories = if (checked) {
                                                selectedCategories - catName
                                            } else {
                                                selectedCategories + catName
                                            }
                                        }
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        onCheckedChange = { isChecked ->
                                            selectedCategories = if (isChecked) {
                                                selectedCategories + catName
                                            } else {
                                                selectedCategories - catName
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = catName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$newInCat novo(s) de $totalInCat",
                                            fontFamily = MonoFontFamily,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (newInCat > 0) MaterialTheme.colorScheme.primary else colors.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Cancelar") }
                Button(
                    onClick = { onConfirmImport(selectedEntriesToImport) },
                    enabled = selectedEntriesToImport.isNotEmpty() && !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("confirm_import_m3u_button")
                ) {
                    Text(
                        if (isBusy) "Organizando..." else "Importar (${selectedEntriesToImport.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
