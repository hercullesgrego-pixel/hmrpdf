/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.library

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.HistoryToggleOff
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.pdfsigner.ui.components.LoadingScrimOverlay
import com.horustecnologia.pdfsigner.data.local.PdfDocumentEntity
import com.horustecnologia.pdfsigner.data.local.SortOption
import com.horustecnologia.pdfsigner.data.pdf.DocumentCapabilities
import com.horustecnologia.pdfsigner.ui.theme.HmrBrandHeader

private enum class PendingSafTargetAction { COPY, MOVE }

private class OpenPersistableFolderTree : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent {
        return super.createIntent(context, input).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    onOpenDocumentPicker: () -> Unit,
    onRelinkDocumentPicker: (PdfDocumentEntity) -> Unit,
    onOpenDocumentUri: (Uri) -> Unit,
    onOpenMenu: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()
    val permissionRecovery by viewModel.permissionRecoveryRequest.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showSortMenu by remember { mutableStateOf(false) }
    var infoDocument by remember { mutableStateOf<PdfDocumentEntity?>(null) }
    var renameDocument by remember { mutableStateOf<PdfDocumentEntity?>(null) }
    var deleteConfirmDocument by remember { mutableStateOf<PdfDocumentEntity?>(null) }
    var pendingSafDoc by remember { mutableStateOf<Pair<PdfDocumentEntity, PendingSafTargetAction>?>(null) }

    val createCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val pending = pendingSafDoc
        pendingSafDoc = null
        if (destUri != null && pending != null) {
            when (pending.second) {
                PendingSafTargetAction.COPY -> viewModel.saveCopyToUri(pending.first, destUri)
                PendingSafTargetAction.MOVE -> viewModel.moveDocumentToUri(pending.first, destUri)
            }
        }
    }

    val openFolderLauncher = rememberLauncherForActivityResult(
        contract = OpenPersistableFolderTree()
    ) { treeUri ->
        if (treeUri != null) {
            viewModel.importPdfsFromFolder(treeUri)
        }
    }

    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    fun requestCopyOrMove(doc: PdfDocumentEntity, action: PendingSafTargetAction) {
        val base = doc.displayName.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "documento" }
        val suggested = if (action == PendingSafTargetAction.COPY) "${base}_copia.pdf" else doc.displayName
        pendingSafDoc = doc to action
        createCopyLauncher.launch(suggested)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onOpenMenu,
                            modifier = Modifier.testTag("btn_open_menu")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Menu e conta"
                            )
                        }
                    },
                    title = { HmrBrandHeader() },
                    actions = {
                        IconButton(
                            onClick = { viewModel.toggleGridView(!state.isGridView) },
                            modifier = Modifier.testTag("btn_toggle_layout")
                        ) {
                            Icon(
                                imageVector = if (state.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Default.GridView,
                                contentDescription = if (state.isGridView) "Visualizar em lista" else "Visualizar em grade"
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showSortMenu = true },
                                modifier = Modifier.testTag("btn_sort_documents")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Ordenar documentos")
                            }
                            DropdownMenu(
                                expanded = showSortMenu,
                                onDismissRequest = { showSortMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Mais recentes") },
                                    onClick = {
                                        viewModel.changeSortOption(SortOption.DATE_DESC)
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Nome (A-Z)") },
                                    onClick = {
                                        viewModel.changeSortOption(SortOption.NAME_ASC)
                                        showSortMenu = false
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Tamanho") },
                                    onClick = {
                                        viewModel.changeSortOption(SortOption.SIZE_DESC)
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier.testTag("btn_open_settings")
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = "Configurações")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            floatingActionButton = {
                ExtendedFloatingActionButton(
                    onClick = onOpenDocumentPicker,
                    shape = CircleShape,
                    icon = { Icon(Icons.Default.Add, contentDescription = null) },
                    text = { Text("Abrir PDF", fontWeight = FontWeight.SemiBold) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("fab_open_pdf")
                )
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "${BuildConfig.APP_BRAND_NAME} • ${BuildConfig.COMPANY_NAME}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(vertical = 6.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = 16.dp)
            ) {
                // Barra de pesquisa contemporânea em formato pílula
                TextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                        .testTag("library_search_input"),
                    placeholder = { Text("Buscar documentos...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.onSearchQueryChange("") }) {
                                Icon(Icons.Default.Close, contentDescription = "Limpar pesquisa")
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                )

                if (state.favoriteDocuments.isNotEmpty() && state.searchQuery.isBlank()) {
                    Text(
                        text = "Favoritos",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        items(state.favoriteDocuments, key = { "fav_${it.uriString}" }) { fav ->
                            FilterChip(
                                selected = true,
                                onClick = {
                                    viewModel.validateAndOpenDocument(fav) { validUri ->
                                        onOpenDocumentUri(validUri)
                                    }
                                },
                                label = {
                                    Text(
                                        text = fav.displayName,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 140.dp)
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                shape = CircleShape
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Recentes (${state.recentDocuments.size})",
                        style = MaterialTheme.typography.titleSmall
                    )
                    TextButton(
                        onClick = { openFolderLauncher.launch(null) },
                        modifier = Modifier.testTag("btn_browse_device")
                    ) {
                        Text("Explorar pastas", color = MaterialTheme.colorScheme.secondary)
                    }
                }

                if (state.recentDocuments.isEmpty()) {
                    EmptyLibraryState(
                        isSearching = state.searchQuery.isNotBlank(),
                        onOpenDocumentPicker = onOpenDocumentPicker,
                        onOpenSampleContract = {
                            viewModel.loadSampleContract { sampleUri ->
                                onOpenDocumentUri(Uri.parse(sampleUri))
                            }
                        }
                    )
                } else if (state.isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(state.recentDocuments, key = { it.uriString }) { doc ->
                            DocumentGridItem(
                                doc = doc,
                                viewModel = viewModel,
                                onOpen = {
                                    viewModel.validateAndOpenDocument(doc) { validUri ->
                                        onOpenDocumentUri(validUri)
                                    }
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(doc) },
                                onRemoveFromRecents = { viewModel.removeFromRecents(doc.uriString) },
                                onShare = {
                                    viewModel.shareDocumentOriginal(doc) { intent ->
                                        context.startActivity(intent)
                                    }
                                },
                                onSaveCopy = { requestCopyOrMove(doc, PendingSafTargetAction.COPY) },
                                onRename = { renameDocument = doc },
                                onMove = { requestCopyOrMove(doc, PendingSafTargetAction.MOVE) },
                                onDelete = { deleteConfirmDocument = doc },
                                onInfo = { infoDocument = doc }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(state.recentDocuments, key = { it.uriString }) { doc ->
                            DocumentListItem(
                                doc = doc,
                                viewModel = viewModel,
                                onOpen = {
                                    viewModel.validateAndOpenDocument(doc) { validUri ->
                                        onOpenDocumentUri(validUri)
                                    }
                                },
                                onToggleFavorite = { viewModel.toggleFavorite(doc) },
                                onRemoveFromRecents = { viewModel.removeFromRecents(doc.uriString) },
                                onShare = {
                                    viewModel.shareDocumentOriginal(doc) { intent ->
                                        context.startActivity(intent)
                                    }
                                },
                                onSaveCopy = { requestCopyOrMove(doc, PendingSafTargetAction.COPY) },
                                onRename = { renameDocument = doc },
                                onMove = { requestCopyOrMove(doc, PendingSafTargetAction.MOVE) },
                                onDelete = { deleteConfirmDocument = doc },
                                onInfo = { infoDocument = doc }
                            )
                        }
                    }
                }
            }
        }

        LoadingScrimOverlay(visible = isBusy, message = "Processando documento…")
    }

    // Diálogo de Informações do Arquivo
    infoDocument?.let { doc ->
        val caps = remember(doc.uriString) { viewModel.inspectCapabilities(doc) }
        AlertDialog(
            onDismissRequest = { infoDocument = null },
            title = { Text("Informações do Arquivo") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nome: ${doc.displayName}", fontWeight = FontWeight.Medium)
                    Text("Páginas: ${doc.pageCount}")
                    Text("Tamanho: ${Formatter.formatShortFileSize(context, doc.sizeBytes)}")
                    Text("Último acesso: ${DateUtils.getRelativeTimeSpanString(doc.lastOpenedAt)}")
                    Text("Progresso: Página ${doc.lastReadPage + 1} de ${doc.pageCount}")
                    Text(
                        text = if (caps.canWrite) "Permissão: Leitura e escrita" else "Permissão: Somente leitura",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { infoDocument = null }) { Text("Fechar") }
            }
        )
    }

    // Diálogo de Renomear Documento
    renameDocument?.let { doc ->
        var newName by remember(doc.uriString) {
            mutableStateOf(doc.displayName.removeSuffix(".pdf").removeSuffix(".PDF"))
        }
        AlertDialog(
            onDismissRequest = { renameDocument = null },
            title = { Text("Renomear Documento") },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Novo nome do PDF") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameDocument(doc, newName)
                        renameDocument = null
                    },
                    enabled = newName.isNotBlank()
                ) {
                    Text("Renomear")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameDocument = null }) { Text("Cancelar") }
            }
        )
    }

    // Diálogo de Confirmação de Exclusão (sempre obrigatório)
    deleteConfirmDocument?.let { doc ->
        AlertDialog(
            onDismissRequest = { deleteConfirmDocument = null },
            icon = {
                Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
            },
            title = { Text("Excluir documento permanentemente?") },
            text = {
                Text(
                    "O arquivo \"${doc.displayName}\" será removido do armazenamento do dispositivo (se permitido pelo provedor). " +
                        "Para retirar apenas da lista do aplicativo sem apagar o arquivo, use \"Remover dos recentes\"."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDocumentFromStorage(doc)
                        deleteConfirmDocument = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary
                    ),
                    modifier = Modifier.testTag("btn_confirm_delete_doc")
                ) {
                    Text("Excluir")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmDocument = null }) { Text("Cancelar") }
            }
        )
    }

    // Diálogo de Recuperação de Permissão Perdida (Biblioteca / Recentes)
    permissionRecovery?.let { req ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPermissionRecovery() },
            modifier = Modifier.testTag("dialog_permission_lost"),
            icon = {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = if (req.isFileMissing) {
                        "Arquivo indisponível"
                    } else {
                        "Permissão de acesso perdida"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = req.document.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${req.message} Ao escolher o arquivo novamente, seu progresso de leitura e favorito serão mantidos.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissPermissionRecovery()
                        onRelinkDocumentPicker(req.document)
                    },
                    modifier = Modifier.testTag("btn_relink_document")
                ) {
                    Text("Escolher arquivo novamente")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            viewModel.dismissPermissionRecovery()
                            viewModel.removeFromRecents(req.document.uriString)
                        },
                        modifier = Modifier.testTag("btn_remove_broken_document")
                    ) {
                        Text("Remover")
                    }
                    TextButton(onClick = { viewModel.dismissPermissionRecovery() }) {
                        Text("Fechar")
                    }
                }
            }
        )
    }
}

@Composable
private fun DocumentContextMenu(
    expanded: Boolean,
    doc: PdfDocumentEntity,
    capabilities: DocumentCapabilities,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveFromRecents: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss
    ) {
        DropdownMenuItem(
            text = { Text("Abrir") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
            onClick = { onDismiss(); onOpen() }
        )
        DropdownMenuItem(
            text = { Text("Compartilhar") },
            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
            onClick = { onDismiss(); onShare() }
        )
        DropdownMenuItem(
            text = { Text("Salvar cópia") },
            leadingIcon = { Icon(Icons.Default.SaveAs, contentDescription = null) },
            onClick = { onDismiss(); onSaveCopy() }
        )
        DropdownMenuItem(
            text = { Text("Copiar") },
            leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
            onClick = { onDismiss(); onSaveCopy() }
        )
        if (capabilities.canRename) {
            DropdownMenuItem(
                text = { Text("Renomear") },
                leadingIcon = { Icon(Icons.Default.DriveFileRenameOutline, contentDescription = null) },
                onClick = { onDismiss(); onRename() }
            )
        }
        if (capabilities.canDelete) {
            DropdownMenuItem(
                text = { Text("Mover") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.DriveFileMove, contentDescription = null) },
                onClick = { onDismiss(); onMove() }
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text(if (doc.isFavorite) "Remover dos favoritos" else "Adicionar aos favoritos") },
            leadingIcon = {
                Icon(if (doc.isFavorite) Icons.Default.Star else Icons.Default.StarBorder, contentDescription = null)
            },
            onClick = { onDismiss(); onToggleFavorite() }
        )
        DropdownMenuItem(
            text = { Text("Remover dos recentes") },
            leadingIcon = { Icon(Icons.Default.HistoryToggleOff, contentDescription = null) },
            onClick = { onDismiss(); onRemoveFromRecents() }
        )
        if (capabilities.canDelete) {
            DropdownMenuItem(
                text = { Text("Excluir", color = MaterialTheme.colorScheme.tertiary) },
                leadingIcon = {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                },
                onClick = { onDismiss(); onDelete() }
            )
        }
        HorizontalDivider()
        DropdownMenuItem(
            text = { Text("Informações") },
            leadingIcon = { Icon(Icons.Default.Info, contentDescription = null) },
            onClick = { onDismiss(); onInfo() }
        )
    }
}

@Composable
private fun DocumentListItem(
    doc: PdfDocumentEntity,
    viewModel: LibraryViewModel,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveFromRecents: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var thumbnail by remember(doc.uriString) { mutableStateOf<Bitmap?>(null) }
    val capabilities = remember(doc.uriString, menuExpanded) {
        if (menuExpanded) viewModel.inspectCapabilities(doc)
        else DocumentCapabilities(canWrite = false, canRename = false, canDelete = false, isLocalFile = false)
    }

    LaunchedEffect(doc.uriString) {
        thumbnail = viewModel.getThumbnail(doc.uriString)
    }

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 48.dp, height = 64.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = doc.displayName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${doc.pageCount} págs • ${Formatter.formatShortFileSize(context, doc.sizeBytes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = DateUtils.getRelativeTimeSpanString(doc.lastOpenedAt).toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (doc.hasLostPermission) {
                    Spacer(modifier = Modifier.height(4.dp))
                    PermissionLostBadge()
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (doc.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                    contentDescription = if (doc.isFavorite) "Remover favorito" else "Adicionar favorito",
                    tint = if (doc.isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Mais opções")
                }
                DocumentContextMenu(
                    expanded = menuExpanded,
                    doc = doc,
                    capabilities = capabilities,
                    onDismiss = { menuExpanded = false },
                    onOpen = onOpen,
                    onShare = onShare,
                    onSaveCopy = onSaveCopy,
                    onRename = onRename,
                    onMove = onMove,
                    onToggleFavorite = onToggleFavorite,
                    onRemoveFromRecents = onRemoveFromRecents,
                    onDelete = onDelete,
                    onInfo = onInfo
                )
            }
        }
    }
}

@Composable
private fun DocumentGridItem(
    doc: PdfDocumentEntity,
    viewModel: LibraryViewModel,
    onOpen: () -> Unit,
    onToggleFavorite: () -> Unit,
    onRemoveFromRecents: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onInfo: () -> Unit
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }
    var thumbnail by remember(doc.uriString) { mutableStateOf<Bitmap?>(null) }
    val capabilities = remember(doc.uriString, menuExpanded) {
        if (menuExpanded) viewModel.inspectCapabilities(doc)
        else DocumentCapabilities(canWrite = false, canRename = false, canDelete = false, isLocalFile = false)
    }

    LaunchedEffect(doc.uriString) {
        thumbnail = viewModel.getThumbnail(doc.uriString)
    }

    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnail
                if (bmp != null && !bmp.isRecycled) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = doc.displayName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${doc.pageCount} págs • ${Formatter.formatShortFileSize(context, doc.sizeBytes)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (doc.hasLostPermission) {
                Spacer(modifier = Modifier.height(4.dp))
                PermissionLostBadge()
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (doc.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                        contentDescription = "Favoritar",
                        tint = if (doc.isFavorite) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            Icons.Default.MoreVert,
                            contentDescription = "Opções",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    DocumentContextMenu(
                        expanded = menuExpanded,
                        doc = doc,
                        capabilities = capabilities,
                        onDismiss = { menuExpanded = false },
                        onOpen = onOpen,
                        onShare = onShare,
                        onSaveCopy = onSaveCopy,
                        onRename = onRename,
                        onMove = onMove,
                        onToggleFavorite = onToggleFavorite,
                        onRemoveFromRecents = onRemoveFromRecents,
                        onDelete = onDelete,
                        onInfo = onInfo
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionLostBadge() {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = "Permissão perdida",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyLibraryState(
    isSearching: Boolean,
    onOpenDocumentPicker: () -> Unit,
    onOpenSampleContract: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = if (isSearching) Icons.Default.SearchOff else Icons.Default.FolderOpen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(56.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = if (isSearching) "Nenhum PDF localizado" else "Comece sua leitura",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isSearching)
                "Nenhum arquivo corresponde ao filtro digitado."
            else
                "Abra documentos do armazenamento interno, cartão SD ou anexos.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (!isSearching) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onOpenDocumentPicker,
                shape = CircleShape,
                modifier = Modifier.testTag("btn_select_pdf_empty")
            ) {
                Text("Selecionar PDF")
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = onOpenSampleContract,
                shape = CircleShape,
                modifier = Modifier.testTag("btn_open_sample_pdf")
            ) {
                Text("Testar com Contrato de Exemplo")
            }
        }
    }
}
