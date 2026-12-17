/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.reader

import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pdfsigner.model.EditorMode
import com.example.pdfsigner.model.PageAnnotations
import com.example.pdfsigner.ui.components.LoadingScrimOverlay
import com.example.pdfsigner.ui.components.ModeHintBanner
import com.example.pdfsigner.ui.components.PdfEditorCanvas
import com.example.pdfsigner.ui.components.SignaturePadDialog
import com.example.pdfsigner.ui.components.TextAnnotationDialog
import com.example.pdfsigner.ui.components.drawNormalizedStroke
import com.horustecnologia.pdfsigner.data.pdf.PdfErrorType
import com.horustecnologia.pdfsigner.data.pdf.PdfFilePrintDocumentAdapter
import com.horustecnologia.pdfsigner.data.pdf.PdfWordBox
import com.horustecnologia.pdfsigner.data.pdf.PdfWordExtractor
import com.horustecnologia.pdfsigner.data.pdf.SearchMatch
import com.horustecnologia.pdfsigner.data.pdf.findNormalizedMatchRanges
import com.horustecnologia.pdfsigner.ui.theme.HorusNavy
import kotlinx.coroutines.launch
import java.util.Arrays
import kotlin.math.roundToInt

private sealed class PendingExportRequest {
    data object SaveCopy : PendingExportRequest()
    data class SelectedPages(
        val pages: List<Int>,
        val rotations: Map<Int, Int>
    ) : PendingExportRequest()

    data class ProtectedCopy(val password: CharArray) : PendingExportRequest()
}

private enum class PageOrganizerIntent {
    SHARE_SELECTED,
    ORGANIZE_AND_EXPORT
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ReaderScreen(
    uri: Uri,
    viewModel: ReaderViewModel,
    saveToHistory: Boolean = true,
    onBack: () -> Unit,
    onPickDocumentAgain: (Uri) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isHorizontal by viewModel.isHorizontalReading.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val listState = rememberLazyListState()
    val wordExtractor = remember(context) { PdfWordExtractor(context) }
    var isTextSelectionActive by remember { mutableStateOf(false) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var zoomResetTrigger by remember { mutableIntStateOf(0) }

    // Modals & bottom sheets
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var showShareSheet by remember { mutableStateOf(false) }
    var showThumbnailsSheet by remember { mutableStateOf(false) }
    var showProtectDialog by remember { mutableStateOf(false) }
    var showDocInfoDialog by remember { mutableStateOf(false) }
    var pageOrganizerIntent by remember { mutableStateOf<PageOrganizerIntent?>(null) }
    var pendingExportRequest by remember { mutableStateOf<PendingExportRequest?>(null) }

    // SAF ACTION_CREATE_DOCUMENT launcher (Downloads, Google Drive, armazenamento interno, etc.)
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val req = pendingExportRequest
        pendingExportRequest = null
        if (destUri != null) {
            when (req) {
                is PendingExportRequest.SelectedPages -> {
                    viewModel.exportToDestinationUri(
                        destinationUri = destUri,
                        selectedPageIndices = req.pages,
                        customRotations = req.rotations
                    )
                }
                is PendingExportRequest.ProtectedCopy -> {
                    viewModel.exportToDestinationUri(
                        destinationUri = destUri,
                        password = req.password
                    )
                }
                else -> {
                    viewModel.exportToDestinationUri(destinationUri = destUri)
                }
            }
        } else {
            if (req is PendingExportRequest.ProtectedCopy) {
                Arrays.fill(req.password, '\u0000')
            }
        }
    }

    LaunchedEffect(uri, saveToHistory) {
        viewModel.loadDocument(uri, saveToHistory = saveToHistory)
    }

    DisposableEffect(uri) {
        onDispose { wordExtractor.clearCache() }
    }

    LaunchedEffect(state.editorMode) {
        if (state.editorMode != EditorMode.READ) {
            isTextSelectionActive = false
        }
    }

    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (state.pageCount > 0 && state.editorMode == EditorMode.READ) {
            viewModel.onPageChanged(listState.firstVisibleItemIndex)
        }
    }

    LaunchedEffect(state.scrollToPageEvent) {
        val target = state.scrollToPageEvent ?: return@LaunchedEffect
        if (target in 0 until state.pageCount) {
            listState.scrollToItem(target)
        }
        viewModel.consumeScrollToPageEvent()
    }

    LaunchedEffect(state.snackbarMessage) {
        val msg = state.snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeSnackbar()
    }

    BackHandler(enabled = true) {
        when {
            state.selectedAnnotation != null -> viewModel.selectAnnotation(null)
            state.editorMode != EditorMode.READ -> viewModel.activateMode(EditorMode.READ)
            isTextSelectionActive -> isTextSelectionActive = false
            state.isSearchBarVisible -> viewModel.toggleSearchBar(false)
            else -> onBack()
        }
    }

    val transformableState = rememberTransformableState { zoomChange, panChange, _ ->
        val oldScale = scale
        val newScale = (oldScale * zoomChange).coerceIn(1f, 4.5f)
        val scaleFactor = newScale / oldScale

        scale = newScale
        offset = if (newScale > 1f) {
            // Mantém o ponto sob os dois dedos ancorado durante a pinça
            (offset + panChange) * scaleFactor
        } else {
            Offset.Zero
        }
        viewModel.onZoomChanged(newScale)
    }

    fun launchSaveAs(request: PendingExportRequest, suggestedName: String) {
        pendingExportRequest = request
        createDocumentLauncher.launch(suggestedName)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                Column {
                    TopAppBar(
                        title = {
                            Column {
                                Text(
                                    text = state.document?.displayName
                                        ?: if (state.isPasswordRequired) "PDF Protegido" else "Carregando...",
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (state.pageCount > 0) {
                                    Text(
                                        text = "Página ${state.currentPage + 1} de ${state.pageCount}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.testTag("tv_page_indicator")
                                    )
                                }
                            }
                        },
                        navigationIcon = {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("btn_reader_back")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                            }
                        },
                        actions = {
                            if (state.canUndo) {
                                IconButton(
                                    onClick = viewModel::undo,
                                    modifier = Modifier.testTag("btn_undo")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Desfazer")
                                }
                            }
                            if (state.hasModifications) {
                                IconButton(
                                    onClick = {
                                        viewModel.saveInPlaceOrFallback {
                                            launchSaveAs(
                                                PendingExportRequest.SaveCopy,
                                                state.suggestedFileName("_editado")
                                            )
                                        }
                                    },
                                    modifier = Modifier.testTag("btn_quick_save")
                                ) {
                                    Icon(
                                        Icons.Default.Save,
                                        contentDescription = "Salvar alterações",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            if (state.pageCount > 0 && state.editorMode == EditorMode.READ) {
                                IconButton(
                                    onClick = {
                                        isTextSelectionActive = !isTextSelectionActive
                                        if (isTextSelectionActive) {
                                            viewModel.showMessage("Seleção de texto ativa: toque na primeira e na última palavra.")
                                        }
                                    },
                                    modifier = Modifier.testTag("btn_toggle_text_selection")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SelectAll,
                                        contentDescription = if (isTextSelectionActive) {
                                            "Desativar seleção de texto"
                                        } else {
                                            "Selecionar texto"
                                        },
                                        tint = if (isTextSelectionActive) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                            IconButton(
                                onClick = { viewModel.toggleHorizontalReading(!isHorizontal) },
                                modifier = Modifier.testTag("btn_reading_orientation")
                            ) {
                                Icon(
                                    imageVector = if (isHorizontal) Icons.Default.SwapVert else Icons.Default.SwapHoriz,
                                    contentDescription = "Alternar direção de rolagem"
                                )
                            }
                            IconButton(
                                onClick = { showGoToPageDialog = true },
                                modifier = Modifier.testTag("btn_go_to_page")
                            ) {
                                Icon(Icons.Default.FormatListNumbered, contentDescription = "Ir para página")
                            }
                        }
                    )

                    if (state.isSearchBarVisible) {
                        SearchOverlayBar(
                            state = state,
                            onQueryChange = viewModel::updateSearchQuery,
                            onToggleCase = viewModel::toggleCaseSensitive,
                            onToggleOcr = viewModel::toggleImageOcr,
                            onPrev = {
                                viewModel.previousSearchMatch()?.let { targetPage ->
                                    coroutineScope.launch { listState.scrollToItem(targetPage) }
                                }
                            },
                            onNext = {
                                viewModel.nextSearchMatch()?.let { targetPage ->
                                    coroutineScope.launch { listState.scrollToItem(targetPage) }
                                }
                            },
                            onSelectMatch = { index ->
                                viewModel.selectSearchMatch(index)?.let { targetPage ->
                                    coroutineScope.launch { listState.scrollToItem(targetPage) }
                                }
                            },
                            onClose = { viewModel.toggleSearchBar(false) }
                        )
                    }
                }
            },
            bottomBar = {
                if (state.pageCount > 0 && state.errorMessage == null) {
                    ReaderProductivityBottomBar(
                        currentPage = state.currentPage,
                        pageCount = state.pageCount,
                        editorMode = state.editorMode,
                        selectedColorArgb = state.drawColorArgb,
                        canUndo = state.canUndo,
                        canRedo = state.canRedo,
                        isSearchVisible = state.isSearchBarVisible,
                        hasUnsavedChanges = state.hasModifications,
                        onChangeColor = viewModel::updateDrawColor,
                        onCycleStrokeWidth = viewModel::cycleStrokeWidth,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onFinishEditing = { viewModel.activateMode(EditorMode.READ) },
                        onPrevPage = {
                            val prev = (state.currentPage - 1).coerceAtLeast(0)
                            if (state.editorMode == EditorMode.READ) {
                                coroutineScope.launch { listState.scrollToItem(prev) }
                            } else {
                                viewModel.onPageChanged(prev)
                                viewModel.activateMode(EditorMode.READ)
                                coroutineScope.launch { listState.scrollToItem(prev) }
                            }
                        },
                        onNextPage = {
                            val next = (state.currentPage + 1).coerceAtMost(state.pageCount - 1)
                            if (state.editorMode == EditorMode.READ) {
                                coroutineScope.launch { listState.scrollToItem(next) }
                            } else {
                                viewModel.onPageChanged(next)
                                viewModel.activateMode(EditorMode.READ)
                                coroutineScope.launch { listState.scrollToItem(next) }
                            }
                        },
                        onShare = { showShareSheet = true },
                        onSaveAs = {
                            launchSaveAs(
                                PendingExportRequest.SaveCopy,
                                state.suggestedFileName(if (state.hasModifications) "_editado" else "_copia")
                            )
                        },
                        onHighlighter = { viewModel.activateMode(EditorMode.HIGHLIGHTER) },
                        onPen = { viewModel.activateMode(EditorMode.PEN) },
                        onSignature = { viewModel.openSignaturePad() },
                        onSearch = { viewModel.toggleSearchBar(!state.isSearchBarVisible) },
                        onToolAction = { action ->
                            when (action) {
                                ReaderToolAction.SAVE -> {
                                    viewModel.saveInPlaceOrFallback {
                                        launchSaveAs(
                                            PendingExportRequest.SaveCopy,
                                            state.suggestedFileName("_editado")
                                        )
                                    }
                                }
                                ReaderToolAction.UNDERLINE -> viewModel.activateMode(EditorMode.UNDERLINE)
                                ReaderToolAction.STRIKETHROUGH -> viewModel.activateMode(EditorMode.STRIKETHROUGH)
                                ReaderToolAction.COMMENT -> viewModel.activateMode(EditorMode.COMMENT)
                                ReaderToolAction.STICKY_NOTE -> viewModel.activateMode(EditorMode.STICKY_NOTE)
                                ReaderToolAction.ERASER -> viewModel.activateMode(EditorMode.ERASER)
                                ReaderToolAction.ADD_TEXT -> viewModel.activateMode(EditorMode.ADD_TEXT)
                                ReaderToolAction.FILL_FORM -> viewModel.activateMode(EditorMode.FILL_FORM)
                                ReaderToolAction.ROTATE_PAGE -> viewModel.rotateCurrentPage()
                                ReaderToolAction.THUMBNAILS -> showThumbnailsSheet = true
                                ReaderToolAction.DOCUMENT_INFO -> showDocInfoDialog = true
                                ReaderToolAction.PRINT -> {
                                    viewModel.preparePrint { printFile, docName, pageCount ->
                                        val started = PdfFilePrintDocumentAdapter.launchNativePrint(
                                            context = context,
                                            pdfFile = printFile,
                                            jobName = docName,
                                            pageCount = pageCount,
                                            deleteAfterFinish = true
                                        )
                                        if (!started) {
                                            viewModel.showMessage("Serviço de impressão indisponível neste dispositivo.")
                                        }
                                    }
                                }
                                ReaderToolAction.PROTECT_PDF -> showProtectDialog = true
                                ReaderToolAction.ORGANIZE_PAGES -> {
                                    pageOrganizerIntent = PageOrganizerIntent.ORGANIZE_AND_EXPORT
                                }
                            }
                        }
                    )
                }
            }
        ) { padding ->
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                val containerWidthPx = constraints.maxWidth.coerceAtLeast(360)

                when {
                    state.isLoading && state.pageCount == 0 -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }
                    state.isPasswordRequired && state.pageCount == 0 -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Documento protegido por senha",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                    state.errorMessage != null -> {
                        val isPermissionOrMissing = state.errorType == PdfErrorType.PERMISSION_DENIED ||
                            state.errorType == PdfErrorType.FILE_NOT_FOUND
                        val errorTitle = when (state.errorType) {
                            PdfErrorType.PERMISSION_DENIED -> "Permissão de acesso perdida"
                            PdfErrorType.FILE_NOT_FOUND -> "Arquivo indisponível"
                            PdfErrorType.PASSWORD_REQUIRED,
                            PdfErrorType.INVALID_PASSWORD -> "Documento protegido por senha"
                            else -> "Não foi possível abrir o PDF"
                        }
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (state.errorType == PdfErrorType.PERMISSION_DENIED) {
                                    Icons.Default.Lock
                                } else {
                                    Icons.Default.ErrorOutline
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = errorTitle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = state.errorMessage ?: "Erro ao abrir PDF",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = { onPickDocumentAgain(uri) },
                                modifier = Modifier.testTag("btn_reader_pick_again")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    if (isPermissionOrMissing) {
                                        "Escolher arquivo novamente"
                                    } else {
                                        "Escolher outro arquivo"
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = onBack,
                                modifier = Modifier.testTag("btn_reader_back_to_library")
                            ) {
                                Text(if (saveToHistory) "Voltar para Biblioteca" else "Fechar")
                            }
                        }
                    }
                    state.editorMode != EditorMode.READ && state.activeEditPage != null -> {
                        PdfEditorCanvas(
                            renderedPage = state.activeEditPage!!,
                            annotations = state.currentPageAnnotations,
                            editorMode = state.editorMode,
                            selectedAnnotation = state.selectedAnnotation,
                            drawColorArgb = state.drawColorArgb,
                            drawStrokeWidthFraction = state.drawStrokeWidthFraction,
                            isHighlighter = state.isHighlighter,
                            zoomResetTrigger = zoomResetTrigger,
                            pageRotationDegrees = state.currentPageRotation.toFloat(),
                            onScaleChanged = viewModel::onZoomChanged,
                            onSelectAnnotation = viewModel::selectAnnotation,
                            onTapToAddText = viewModel::requestNewTextAt,
                            onEditText = viewModel::requestEditText,
                            onTapToAddNote = viewModel::requestNewNoteAt,
                            onEditNote = viewModel::requestEditNote,
                            onEraseAt = viewModel::eraseAt,
                            onAddStroke = viewModel::addDrawingStroke,
                            onBeginTransform = viewModel::beginAnnotationTransform,
                            onMoveSignature = viewModel::moveSignature,
                            onResizeSignature = viewModel::resizeSignature,
                            onMoveText = viewModel::moveText,
                            onDeleteSelected = viewModel::deleteSelectedAnnotation
                        )

                        ModeHintBanner(
                            editorMode = state.editorMode,
                            onReturnToRead = { viewModel.activateMode(EditorMode.READ) },
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .padding(top = 8.dp)
                        )
                    }
                    else -> {
                        val viewerModifier = Modifier
                            .fillMaxSize()
                            .pointerInput(isTextSelectionActive) {
                                if (!isTextSelectionActive) {
                                    detectTapGestures(
                                        onDoubleTap = { tapOffset ->
                                            if (scale > 1.1f) {
                                                // Volta ao tamanho original
                                                scale = 1f
                                                offset = Offset.Zero
                                            } else {
                                                // Dá zoom de 2.4x focado exatamente no local clicado
                                                val targetScale = 2.4f
                                                val centerX = size.width / 2f
                                                val centerY = size.height / 2f
                                                offset = Offset(
                                                    x = (centerX - tapOffset.x) * (targetScale - 1f),
                                                    y = (centerY - tapOffset.y) * (targetScale - 1f)
                                                )
                                                scale = targetScale
                                            }
                                            viewModel.onZoomChanged(scale)
                                        }
                                    )
                                }
                            }
                            .transformable(
                                state = transformableState,
                                canPan = { scale > 1.02f && !isTextSelectionActive && state.editorMode == EditorMode.READ }
                            )
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                                translationX = offset.x
                                translationY = offset.y
                            }

                        val effectiveUri = remember(state.contentUriString, state.document?.uriString, uri) {
                            state.contentUriString?.let(Uri::parse)
                                ?: state.document?.uriString?.let(Uri::parse)
                                ?: uri
                        }

                        if (isHorizontal) {
                            LazyRow(
                                state = listState,
                                modifier = viewerModifier.testTag("horizontal_pdf_viewer"),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                contentPadding = PaddingValues(12.dp)
                            ) {
                                items(state.pageCount, key = { it }) { pageIdx ->
                                    InteractiveSelectablePdfPage(
                                        uri = effectiveUri,
                                        pageIndex = pageIdx,
                                        pageDimension = state.pageDimensions.getOrElse(pageIdx) { Size(595, 842) },
                                        containerWidthPx = containerWidthPx,
                                        currentZoom = scale,
                                        rotationDegrees = state.pageRotations[pageIdx] ?: 0,
                                        isTextSelectionActive = isTextSelectionActive,
                                        annotations = state.annotationsByPage[pageIdx] ?: PageAnnotations(),
                                        wordExtractor = wordExtractor,
                                        viewModel = viewModel
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = viewerModifier.testTag("continuous_pdf_viewer"),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(10.dp)
                            ) {
                                items(state.pageCount, key = { it }) { pageIdx ->
                                    InteractiveSelectablePdfPage(
                                        uri = effectiveUri,
                                        pageIndex = pageIdx,
                                        pageDimension = state.pageDimensions.getOrElse(pageIdx) { Size(595, 842) },
                                        containerWidthPx = containerWidthPx,
                                        currentZoom = scale,
                                        rotationDegrees = state.pageRotations[pageIdx] ?: 0,
                                        isTextSelectionActive = isTextSelectionActive,
                                        annotations = state.annotationsByPage[pageIdx] ?: PageAnnotations(),
                                        wordExtractor = wordExtractor,
                                        viewModel = viewModel
                                    )
                                }
                            }
                        }

                        if (isTextSelectionActive) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.secondary,
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 8.dp)
                                    .testTag("banner_text_selection_active")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                                ) {
                                    Text(
                                        text = "Seleção de texto ativa",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSecondary
                                    )
                                    TextButton(
                                        onClick = { isTextSelectionActive = false },
                                        modifier = Modifier.testTag("btn_done_text_selection")
                                    ) {
                                        Text(
                                            text = "Concluir",
                                            color = MaterialTheme.colorScheme.onSecondary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }

                        // Banner de continuidade de leitura
                        state.resumePromptPage?.let { savedPage ->
                            Snackbar(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(12.dp)
                                    .testTag("resume_reading_banner"),
                                action = {
                                    TextButton(onClick = {
                                        coroutineScope.launch { listState.scrollToItem(savedPage) }
                                        viewModel.dismissResumePrompt()
                                    }) {
                                        Text("Ir para pág. ${savedPage + 1}", color = Color.White)
                                    }
                                },
                                dismissAction = {
                                    IconButton(onClick = viewModel::dismissResumePrompt) {
                                        Icon(Icons.Default.Close, contentDescription = "Dispensar", tint = Color.White)
                                    }
                                }
                            ) {
                                Text("Continuar de onde você parou?")
                            }
                        }
                    }
                }
            }
        }

        LoadingScrimOverlay(
            visible = state.isLoading && state.pageCount > 0,
            message = state.loadingMessage
        )
    }

    // --- Modais e Folhas Expansíveis ---

    if (showShareSheet) {
        ShareOptionsBottomSheet(
            hasModifications = state.hasModifications,
            pageCount = state.pageCount,
            onDismiss = { showShareSheet = false },
            onShareOriginal = {
                viewModel.shareOriginal { intent ->
                    context.startActivity(intent)
                }
            },
            onShareModified = {
                viewModel.shareModified { intent ->
                    context.startActivity(intent)
                }
            },
            onShareSelectedPages = {
                pageOrganizerIntent = PageOrganizerIntent.SHARE_SELECTED
            }
        )
    }

    pageOrganizerIntent?.let { intentMode ->
        PageOrganizerDialog(
            pageCount = state.pageCount,
            initialRotations = state.pageRotations,
            primaryActionLabel = if (intentMode == PageOrganizerIntent.SHARE_SELECTED) "Compartilhar" else "Exportar PDF",
            secondaryActionLabel = if (intentMode == PageOrganizerIntent.ORGANIZE_AND_EXPORT) "Compartilhar" else null,
            onDismiss = { pageOrganizerIntent = null },
            onPrimaryAction = { selectedPages, rotations ->
                pageOrganizerIntent = null
                viewModel.applyPageRotations(rotations)
                if (intentMode == PageOrganizerIntent.SHARE_SELECTED) {
                    viewModel.shareModified(
                        selectedPageIndices = selectedPages,
                        customRotations = rotations
                    ) { shareIntent -> context.startActivity(shareIntent) }
                } else {
                    launchSaveAs(
                        PendingExportRequest.SelectedPages(selectedPages, rotations),
                        state.suggestedFileName("_organizado")
                    )
                }
            },
            onSecondaryAction = { selectedPages, rotations ->
                pageOrganizerIntent = null
                viewModel.applyPageRotations(rotations)
                viewModel.shareModified(
                    selectedPageIndices = selectedPages,
                    customRotations = rotations
                ) { shareIntent -> context.startActivity(shareIntent) }
            }
        )
    }

    if (showThumbnailsSheet) {
        ThumbnailsBottomSheet(
            pageCount = state.pageCount,
            currentPage = state.currentPage,
            pageRotations = state.pageRotations,
            renderThumb = { idx -> viewModel.renderPageBitmap(idx, 240) },
            onSelectPage = { pageIdx ->
                viewModel.activateMode(EditorMode.READ)
                coroutineScope.launch { listState.scrollToItem(pageIdx) }
            },
            onDismiss = { showThumbnailsSheet = false }
        )
    }

    if (showProtectDialog) {
        ProtectPdfDialog(
            onDismiss = { showProtectDialog = false },
            onSaveProtectedCopy = { passwordChars ->
                showProtectDialog = false
                launchSaveAs(
                    PendingExportRequest.ProtectedCopy(passwordChars),
                    state.suggestedFileName("_protegido")
                )
            },
            onShareProtectedCopy = { passwordChars ->
                showProtectDialog = false
                viewModel.shareModified(password = passwordChars) { shareIntent ->
                    context.startActivity(shareIntent)
                }
            }
        )
    }

    if (showDocInfoDialog) {
        ReaderDocumentInfoDialog(
            document = state.document,
            pageCount = state.pageCount,
            currentPage = state.currentPage,
            capabilities = state.capabilities,
            onDismiss = { showDocInfoDialog = false }
        )
    }

    if (state.showSignatureSheet) {
        SignaturePadDialog(
            savedSignatures = state.savedSignatures,
            onDismiss = viewModel::dismissSignaturePad,
            onInsertNewSignature = { bmp -> viewModel.insertSignature(bmp, persistForReuse = true) },
            onSelectSavedSignature = { saved ->
                viewModel.insertSignature(saved.bitmap, persistForReuse = false)
            },
            onDeleteSavedSignature = viewModel::deleteSavedSignature
        )
    }

    state.pendingTextDialog?.let { pending ->
        TextAnnotationDialog(
            pending = pending,
            onDismiss = viewModel::dismissTextDialog,
            onConfirm = viewModel::confirmTextAnnotation
        )
    }

    state.pendingNoteDialog?.let { pending ->
        StickyNoteDialog(
            pending = pending,
            onDismiss = viewModel::dismissNoteDialog,
            onConfirm = viewModel::confirmNote
        )
    }

    if (showGoToPageDialog) {
        var pageInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGoToPageDialog = false },
            title = { Text("Ir para Página (1 - ${state.pageCount})") },
            text = {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { pageInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Número da página") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.testTag("go_to_page_input")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = pageInput.toIntOrNull()
                    if (target != null && target in 1..state.pageCount) {
                        viewModel.activateMode(EditorMode.READ)
                        coroutineScope.launch { listState.scrollToItem(target - 1) }
                    }
                    showGoToPageDialog = false
                }) { Text("Ir") }
            },
            dismissButton = {
                TextButton(onClick = { showGoToPageDialog = false }) { Text("Cancelar") }
            }
        )
    }

    if (state.isPasswordRequired) {
        var passwordInput by remember { mutableStateOf("") }
        var passwordVisible by remember { mutableStateOf(false) }

        val submitPassword = {
            if (passwordInput.isNotEmpty()) {
                viewModel.loadDocument(uri, password = passwordInput, saveToHistory = saveToHistory)
            }
        }

        AlertDialog(
            onDismissRequest = onBack,
            modifier = Modifier.testTag("dialog_pdf_password"),
            icon = {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = "PDF Protegido por Senha",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column {
                    Text(
                        text = "Este documento é criptografado. Digite a senha para desbloqueá-lo e visualizar seu conteúdo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text("Senha do documento") },
                        singleLine = true,
                        isError = state.passwordError != null,
                        visualTransformation = if (passwordVisible) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { submitPassword() }
                        ),
                        trailingIcon = {
                            IconButton(
                                onClick = { passwordVisible = !passwordVisible },
                                modifier = Modifier.testTag("btn_toggle_password_visibility")
                            ) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Default.VisibilityOff
                                    } else {
                                        Icons.Default.Visibility
                                    },
                                    contentDescription = if (passwordVisible) {
                                        "Ocultar senha"
                                    } else {
                                        "Mostrar senha"
                                    }
                                )
                            }
                        },
                        supportingText = state.passwordError?.let { err ->
                            { Text(text = err, color = MaterialTheme.colorScheme.error) }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_pdf_password")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = submitPassword,
                    enabled = passwordInput.isNotEmpty(),
                    modifier = Modifier.testTag("btn_unlock_pdf")
                ) {
                    Text("Desbloquear")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("btn_cancel_password")
                ) {
                    Text("Cancelar")
                }
            }
        )
    }
}

@Composable
private fun LazyItemScope.InteractiveSelectablePdfPage(
    uri: Uri,
    pageIndex: Int,
    pageDimension: Size,
    containerWidthPx: Int,
    currentZoom: Float,
    rotationDegrees: Int,
    isTextSelectionActive: Boolean,
    annotations: PageAnnotations,
    wordExtractor: PdfWordExtractor,
    viewModel: ReaderViewModel
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    val desiredWidthPx = (containerWidthPx * if (currentZoom > 1.6f) 1.8f else 1.2f).toInt()
    val highlightColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.28f)

    var bitmap by remember(pageIndex, desiredWidthPx) { mutableStateOf<Bitmap?>(null) }
    var words by remember(uri, pageIndex) { mutableStateOf<List<PdfWordBox>>(emptyList()) }
    var selectionStartIdx by remember(uri, pageIndex) { mutableStateOf<Int?>(null) }
    var selectionEndIdx by remember(uri, pageIndex) { mutableStateOf<Int?>(null) }

    LaunchedEffect(pageIndex, desiredWidthPx) {
        bitmap = viewModel.renderPageBitmap(pageIndex, desiredWidthPx)
    }

    // Carrega as coordenadas das palavras sob demanda quando a seleção de texto está ativa
    LaunchedEffect(uri, pageIndex, isTextSelectionActive) {
        if (isTextSelectionActive && words.isEmpty()) {
            words = wordExtractor.getWordsForPage(uri, pageIndex)
        }
        if (!isTextSelectionActive) {
            selectionStartIdx = null
            selectionEndIdx = null
        }
    }

    val selectedIndices: Set<Int> = remember(selectionStartIdx, selectionEndIdx) {
        val s = selectionStartIdx
        val e = selectionEndIdx
        if (s != null && e != null) (minOf(s, e)..maxOf(s, e)).toSet() else emptySet()
    }

    val selectedText = remember(selectedIndices, words) {
        selectedIndices.sorted()
            .mapNotNull { words.getOrNull(it)?.text }
            .joinToString(" ")
    }

    val aspectRatio = pageDimension.width.toFloat() / pageDimension.height.toFloat().coerceAtLeast(1f)

    BoxWithConstraints(
        modifier = Modifier
            .fillParentMaxWidth()
            .aspectRatio(aspectRatio)
            .graphicsLayer { rotationZ = rotationDegrees.toFloat() }
            .background(Color.White)
            .pointerInput(words, isTextSelectionActive) {
                if (isTextSelectionActive) {
                    detectTapGestures(
                        onTap = { tapOffset ->
                            val normX = tapOffset.x / size.width.toFloat().coerceAtLeast(1f)
                            val normY = tapOffset.y / size.height.toFloat().coerceAtLeast(1f)
                            val hitIdx = words.indexOfFirst {
                                normX in (it.left - 0.01f)..(it.right + 0.01f) &&
                                    normY in (it.top - 0.01f)..(it.bottom + 0.01f)
                            }
                            if (hitIdx >= 0) {
                                if (selectionStartIdx == null) {
                                    selectionStartIdx = hitIdx
                                    selectionEndIdx = hitIdx
                                } else {
                                    selectionEndIdx = hitIdx
                                }
                            } else {
                                selectionStartIdx = null
                                selectionEndIdx = null
                            }
                        }
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val pageW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val pageH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        val currentBmp = bitmap
        if (currentBmp != null && !currentBmp.isRecycled) {
            Image(
                bitmap = currentBmp.asImageBitmap(),
                contentDescription = "Página ${pageIndex + 1}",
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            CircularProgressIndicator(modifier = Modifier.size(28.dp))
        }

        // Destaque visual das palavras selecionadas
        if (selectedIndices.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                selectedIndices.forEach { idx ->
                    val word = words.getOrNull(idx) ?: return@forEach
                    drawRect(
                        color = highlightColor,
                        topLeft = Offset(word.left * size.width, word.top * size.height),
                        size = androidx.compose.ui.geometry.Size(
                            width = ((word.right - word.left).coerceAtLeast(0f)) * size.width,
                            height = ((word.bottom - word.top).coerceAtLeast(0f)) * size.height
                        )
                    )
                }
            }
        }

        // Sobreposição vetorial de marcações em modo leitura
        if (!annotations.isEmpty) {
            if (annotations.strokes.isNotEmpty()) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    annotations.strokes.forEach { stroke -> drawNormalizedStroke(stroke) }
                }
            }
            annotations.signatures.forEach { sig ->
                val xPx = (sig.xFraction * pageW).roundToInt()
                val yPx = (sig.yFraction * pageH).roundToInt()
                val wDp = with(density) { (sig.widthFraction * pageW).toDp() }
                val hDp = with(density) { (sig.heightFraction * pageH).toDp() }
                Image(
                    bitmap = sig.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(xPx, yPx) }
                        .size(width = wDp, height = hDp)
                )
            }
            annotations.texts.forEach { txt ->
                val xPx = (txt.xFraction * pageW).roundToInt()
                val yPx = (txt.yFraction * pageH).roundToInt()
                val ptScale = pageW / pageDimension.width.toFloat().coerceAtLeast(1f)
                val fontSp = with(density) { (txt.fontSizePt * ptScale).toSp() }
                Text(
                    text = txt.text,
                    color = Color(txt.colorArgb),
                    fontSize = fontSp,
                    fontWeight = if (txt.isBold) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(xPx, yPx) }
                )
            }
            annotations.notes.forEach { note ->
                val xPx = (note.xFraction * pageW).roundToInt()
                val yPx = (note.yFraction * pageH).roundToInt()
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color(note.colorArgb),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .offset { IntOffset(xPx, yPx) }
                ) {
                    Icon(
                        imageVector = if (note.isComment) Icons.AutoMirrored.Filled.Comment else Icons.AutoMirrored.Filled.StickyNote2,
                        contentDescription = note.content,
                        tint = HorusNavy,
                        modifier = Modifier
                            .padding(3.dp)
                            .size(14.dp)
                    )
                }
            }
        }

        // Barra flutuante "Copiar / Limpar" ao selecionar texto
        if (selectedText.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = HorusNavy,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .testTag("floating_copy_bar")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    TextButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(selectedText))
                            Toast.makeText(context, "Texto copiado!", Toast.LENGTH_SHORT).show()
                            selectionStartIdx = null
                            selectionEndIdx = null
                        },
                        modifier = Modifier.testTag("btn_copy_selected_text")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copiar texto",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copiar", color = Color.White)
                    }
                    IconButton(
                        onClick = {
                            selectionStartIdx = null
                            selectionEndIdx = null
                        },
                        modifier = Modifier.testTag("btn_clear_selected_text")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Limpar seleção",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchOverlayBar(
    state: ReaderUiState,
    onQueryChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onToggleOcr: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelectMatch: (index: Int) -> Unit,
    onClose: () -> Unit
) {
    var showResultsList by remember { mutableStateOf(true) }

    // Reabre a lista automaticamente quando o usuário inicia uma nova busca
    LaunchedEffect(state.searchQuery, state.caseSensitive, state.includeImageOcr) {
        if (state.searchQuery.isNotBlank()) {
            showResultsList = true
        }
    }

    Surface(
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            // Campo de digitação e navegação rápida
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reader_search_input"),
                    placeholder = { Text("Buscar palavra...") },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp)
                )
                IconButton(
                    onClick = onToggleCase,
                    modifier = Modifier.testTag("reader_search_case_sensitive")
                ) {
                    Text(
                        text = "Aa",
                        fontWeight = if (state.caseSensitive) FontWeight.Bold else FontWeight.Normal,
                        color = if (state.caseSensitive) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                IconButton(
                    onClick = onPrev,
                    enabled = state.searchMatches.isNotEmpty(),
                    modifier = Modifier.testTag("btn_prev_match")
                ) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Ocorrência anterior")
                }
                IconButton(
                    onClick = onNext,
                    enabled = state.searchMatches.isNotEmpty(),
                    modifier = Modifier.testTag("btn_next_match")
                ) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Próxima ocorrência")
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("btn_close_search")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Fechar busca")
                }
            }

            // Linha de opção OCR e contador/botão da lista
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FilterChip(
                    selected = state.includeImageOcr,
                    onClick = onToggleOcr,
                    label = { Text("Buscar em imagens (OCR)") },
                    leadingIcon = {
                        Icon(
                            imageVector = if (state.includeImageOcr) Icons.Default.Check else Icons.Default.ImageSearch,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("chip_toggle_image_ocr")
                )

                when {
                    state.isSearching -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = state.ocrProgressText ?: "Buscando...",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    state.searchMatches.isNotEmpty() -> {
                        TextButton(
                            onClick = { showResultsList = !showResultsList },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("btn_toggle_search_results")
                        ) {
                            Text(
                                text = "${state.searchMatches.size} encontrados",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Icon(
                                imageVector = if (showResultsList) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (showResultsList) "Ocultar lista" else "Mostrar lista",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Aviso caso não encontre nada ou PDF seja imagem sem OCR
            if (!state.isSearching && state.searchMatches.isEmpty() && state.searchNotice != null) {
                Text(
                    text = state.searchNotice,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                )
            }

            // Lista clicável dos itens encontrados
            if (showResultsList && state.searchMatches.isNotEmpty()) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp)
                        .testTag("search_results_list"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(state.searchMatches) { index, match ->
                        val isSelected = index == state.currentMatchIndex
                        SearchResultRowItem(
                            match = match,
                            query = state.searchQuery,
                            caseSensitive = state.caseSensitive,
                            isSelected = isSelected,
                            testTagName = "search_result_item_$index",
                            onClick = {
                                onSelectMatch(index)
                                showResultsList = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRowItem(
    match: SearchMatch,
    query: String,
    caseSensitive: Boolean,
    isSelected: Boolean,
    testTagName: String,
    onClick: () -> Unit
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }
    val highlightColor = MaterialTheme.colorScheme.secondary

    val highlightedSnippet = remember(match.snippet, query, caseSensitive, highlightColor) {
        buildHighlightedText(
            text = match.snippet,
            query = query,
            caseSensitive = caseSensitive,
            highlightColor = highlightColor
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(testTagName)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Badge da página
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
            ) {
                Text(
                    text = "Pág. ${match.pageIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = highlightedSnippet,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (match.fromOcr) {
                    Text(
                        text = "Encontrado em imagem (OCR)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = "Ir para página ${match.pageIndex + 1}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

private fun buildHighlightedText(
    text: String,
    query: String,
    caseSensitive: Boolean,
    highlightColor: Color
) = buildAnnotatedString {
    if (query.isBlank() || text.isBlank()) {
        append(text)
        return@buildAnnotatedString
    }

    val ranges = findNormalizedMatchRanges(
        text = text,
        query = query,
        caseSensitive = caseSensitive
    )
    if (ranges.isEmpty()) {
        append(text)
        return@buildAnnotatedString
    }

    var cursor = 0
    for (range in ranges) {
        val start = range.first.coerceAtLeast(cursor)
        val endExclusive = (range.last + 1).coerceAtMost(text.length)
        if (start > cursor) {
            append(text.substring(cursor, start))
        }
        if (endExclusive > start) {
            withStyle(
                SpanStyle(
                    color = highlightColor,
                    fontWeight = FontWeight.Bold,
                    background = highlightColor.copy(alpha = 0.16f)
                )
            ) {
                append(text.substring(start, endExclusive))
            }
            cursor = endExclusive
        }
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
