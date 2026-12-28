package com.example.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.Bouquet
import com.example.data.CategoryType
import com.example.data.ChannelCategory
import com.example.data.ChannelStream
import com.example.ui.UiState
import com.example.ui.components.EmptyPanelState
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalBroadcastColors

@Composable
fun BouquetsScreen(
    bouquetsState: UiState<List<Bouquet>>,
    categoriesState: UiState<List<ChannelCategory>>,
    channelsState: UiState<List<ChannelStream>>,
    isBusy: Boolean,
    showAddSheetInitially: Boolean = false,
    onAddSheetConsumed: () -> Unit = {},
    onSaveBouquet: (Bouquet, () -> Unit) -> Unit,
    onToggleBouquetActive: (Bouquet, Boolean) -> Unit = { _, _ -> },
    onDeleteBouquet: (Bouquet) -> Unit,
    onSaveCategory: (ChannelCategory, () -> Unit) -> Unit,
    onDeleteCategory: (ChannelCategory) -> Unit
) {
    val colors = LocalBroadcastColors.current
    val bouquets = (bouquetsState as? UiState.Success)?.data.orEmpty()
    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val channels = (channelsState as? UiState.Success)?.data.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }
    var editingBouquet by remember { mutableStateOf<Bouquet?>(null) }
    var showBouquetSheet by remember(showAddSheetInitially) { mutableStateOf(showAddSheetInitially && selectedTab == 0) }
    var editingCategory by remember { mutableStateOf<ChannelCategory?>(null) }
    var showCategorySheet by remember(showAddSheetInitially) { mutableStateOf(showAddSheetInitially && selectedTab == 1) }

    var bouquetToDelete by remember { mutableStateOf<Bouquet?>(null) }
    var categoryToDelete by remember { mutableStateOf<ChannelCategory?>(null) }

    if (showAddSheetInitially) {
        onAddSheetConsumed()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("Buquês (${bouquets.size})") }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("Categorias (${categories.size})") }
            )
        }

        if (selectedTab == 0) {
            when (bouquetsState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyPanelState(Icons.Filled.Inventory2, "Erro ao carregar buquês", bouquetsState.message)
                }
                is UiState.Success -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (bouquets.isEmpty()) {
                            item {
                                EmptyPanelState(
                                    icon = Icons.Filled.Inventory2,
                                    title = "Nenhum buquê criado",
                                    description = "Agrupe canais em pacotes (ex: Esportes Premium, Full HD) para atribuir facilmente aos assinantes.",
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                                    action = {
                                        Button(
                                            onClick = {
                                                editingBouquet = null
                                                showBouquetSheet = true
                                            }
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Criar Buquê")
                                        }
                                    }
                                )
                            }
                        } else {
                            items(bouquets, key = { it.id }) { bq ->
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, colors.borderSubtle),
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = bq.name,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                StatusPill(
                                                    text = if (bq.activeEnabled) "Ativo" else "Inativo",
                                                    color = if (bq.activeEnabled) colors.liveGreen else colors.warningAmber,
                                                    containerColor = if (bq.activeEnabled) colors.liveGreenContainer else colors.warningAmberContainer
                                                )
                                            }
                                            if (!bq.description.isNullOrBlank()) {
                                                Text(
                                                    text = bq.description.orEmpty(),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = "${bq.channelIds.size} canal(is) incluído(s)",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Switch(
                                                checked = bq.activeEnabled,
                                                onCheckedChange = { active -> onToggleBouquetActive(bq, active) },
                                                modifier = Modifier.testTag("toggle_bouquet_${bq.id}")
                                            )
                                            IconButton(onClick = {
                                                editingBouquet = bq
                                                showBouquetSheet = true
                                            }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Editar buquê", tint = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(onClick = { bouquetToDelete = bq }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Excluir buquê", tint = colors.offlineRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            when (categoriesState) {
                is UiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
                is UiState.Error -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                    EmptyPanelState(Icons.Filled.Category, "Erro ao carregar categorias", categoriesState.message)
                }
                is UiState.Success -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (categories.isEmpty()) {
                            item {
                                EmptyPanelState(
                                    icon = Icons.Filled.Category,
                                    title = "Nenhuma categoria criada",
                                    description = "Organize seus canais por Live, Filmes/VOD ou Séries.",
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                                    action = {
                                        Button(
                                            onClick = {
                                                editingCategory = null
                                                showCategorySheet = true
                                            }
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Nova Categoria")
                                        }
                                    }
                                )
                            }
                        } else {
                            items(categories, key = { it.id }) { cat ->
                                val count = channels.count { it.categoryName.equals(cat.name, ignoreCase = true) }
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, colors.borderSubtle),
                                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = cat.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "${CategoryType.safeValueOf(cat.categoryType).label} • Ordem ${cat.sortOrder} • $count canal(is)",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Row {
                                            IconButton(onClick = {
                                                editingCategory = cat
                                                showCategorySheet = true
                                            }) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Editar categoria", tint = MaterialTheme.colorScheme.primary)
                                            }
                                            IconButton(onClick = { categoryToDelete = cat }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Excluir categoria", tint = colors.offlineRed)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBouquetSheet) {
        BouquetEditorSheet(
            existing = editingBouquet,
            channels = channels,
            isBusy = isBusy,
            onDismiss = {
                showBouquetSheet = false
                editingBouquet = null
            },
            onSave = { bq ->
                onSaveBouquet(bq) {
                    showBouquetSheet = false
                    editingBouquet = null
                }
            }
        )
    }

    if (showCategorySheet) {
        CategoryEditorSheet(
            existing = editingCategory,
            isBusy = isBusy,
            onDismiss = {
                showCategorySheet = false
                editingCategory = null
            },
            onSave = { cat ->
                onSaveCategory(cat) {
                    showCategorySheet = false
                    editingCategory = null
                }
            }
        )
    }

    bouquetToDelete?.let { bq ->
        AlertDialog(
            onDismissRequest = { bouquetToDelete = null },
            title = { Text("Excluir buquê?") },
            text = { Text("O pacote \"${bq.name}\" será removido.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteBouquet(bq)
                        bouquetToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.offlineRed)
                ) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { bouquetToDelete = null }) { Text("Cancelar") } }
        )
    }

    categoryToDelete?.let { cat ->
        AlertDialog(
            onDismissRequest = { categoryToDelete = null },
            title = { Text("Excluir categoria?") },
            text = { Text("A categoria \"${cat.name}\" será removida.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteCategory(cat)
                        categoryToDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = colors.offlineRed)
                ) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { categoryToDelete = null }) { Text("Cancelar") } }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BouquetEditorSheet(
    existing: Bouquet?,
    channels: List<ChannelStream>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Bouquet) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var activeEnabled by remember { mutableStateOf(existing?.activeEnabled ?: true) }
    var selectedChannelIds by remember { mutableStateOf(existing?.channelIds?.toSet() ?: emptySet()) }
    var error by remember { mutableStateOf<String?>(null) }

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
                text = if (existing == null) "Novo Buquê" else "Editar Buquê",
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome do pacote *") },
                placeholder = { Text("Ex: Pacote Full HD + Esportes") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("bouquet_name_input")
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Descrição (opcional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Buquê ativo", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = activeEnabled, onCheckedChange = { activeEnabled = it })
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Canais (${selectedChannelIds.size}/${channels.size})", style = MaterialTheme.typography.labelLarge)
                Row {
                    TextButton(onClick = { selectedChannelIds = channels.map { it.id }.toSet() }) {
                        Text("Todos")
                    }
                    TextButton(onClick = { selectedChannelIds = emptySet() }) {
                        Text("Limpar")
                    }
                }
            }

            if (channels.isEmpty()) {
                Text(
                    "Nenhum canal disponível ainda. Cadastre canais na aba Canais.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                var catFilter by remember { mutableStateOf<String?>(null) }
                val catNames = remember(channels) {
                    channels.map { it.categoryName }.filter { it.isNotBlank() }.distinct().sorted()
                }
                val visibleChannels = remember(channels, catFilter) {
                    if (catFilter == null) channels
                    else channels.filter { it.categoryName == catFilter }
                }
                if (catNames.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = catFilter == null,
                            onClick = { catFilter = null },
                            label = { Text("Todas") }
                        )
                        catNames.forEach { cat ->
                            FilterChip(
                                selected = catFilter == cat,
                                onClick = { catFilter = if (catFilter == cat) null else cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                    if (catFilter != null) {
                        TextButton(
                            onClick = {
                                val ids = visibleChannels.map { it.id }.toSet()
                                selectedChannelIds = selectedChannelIds + ids
                            }
                        ) {
                            Text("Marcar todos de \"$catFilter\" (${visibleChannels.size})")
                        }
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    visibleChannels.forEach { ch ->
                        val checked = ch.id in selectedChannelIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedChannelIds = if (checked) {
                                        selectedChannelIds - ch.id
                                    } else {
                                        selectedChannelIds + ch.id
                                    }
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedChannelIds = if (isChecked) {
                                        selectedChannelIds + ch.id
                                    } else {
                                        selectedChannelIds - ch.id
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(ch.categoryName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }

            if (error != null) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Cancelar") }
                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            error = "Informe o nome do buquê."
                            return@Button
                        }
                        error = null
                        onSave(
                            Bouquet(
                                id = existing?.id.orEmpty(),
                                name = name.trim(),
                                description = description.trim().ifBlank { null },
                                channelIds = selectedChannelIds.toList(),
                                activeEnabled = activeEnabled
                            )
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_bouquet_button")
                ) {
                    Text(if (isBusy) "Salvando..." else "Salvar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryEditorSheet(
    existing: ChannelCategory?,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (ChannelCategory) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var sortOrderText by remember { mutableStateOf((existing?.sortOrder ?: 1L).toString()) }
    var type by remember { mutableStateOf(CategoryType.safeValueOf(existing?.categoryType)) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "Nova Categoria" else "Editar Categoria",
                style = MaterialTheme.typography.headlineSmall
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Nome da categoria *") },
                placeholder = { Text("Ex: Esportes HD") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("category_name_input")
            )
            OutlinedTextField(
                value = sortOrderText,
                onValueChange = { sortOrderText = it.filter(Char::isDigit) },
                label = { Text("Ordem de exibição") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("Tipo de conteúdo", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CategoryType.entries.forEach { t ->
                    FilterChip(
                        selected = type == t,
                        onClick = { type = t },
                        label = { Text(t.label) }
                    )
                }
            }
            if (error != null) {
                Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) { Text("Cancelar") }
                Button(
                    onClick = {
                        if (name.trim().isEmpty()) {
                            error = "Informe o nome da categoria."
                            return@Button
                        }
                        error = null
                        onSave(
                            ChannelCategory(
                                id = existing?.id.orEmpty(),
                                name = name.trim(),
                                sortOrder = sortOrderText.toLongOrNull() ?: 1L,
                                categoryType = type.name
                            )
                        )
                    },
                    enabled = !isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("save_category_button")
                ) {
                    Text(if (isBusy) "Salvando..." else "Salvar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
