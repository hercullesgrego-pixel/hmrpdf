/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.reader

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Size
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.pdfsigner.model.DrawingStroke
import com.example.pdfsigner.model.EditorMode
import com.example.pdfsigner.model.PageAnnotations
import com.example.pdfsigner.model.PendingNoteDialog
import com.example.pdfsigner.model.PendingTextDialog
import com.example.pdfsigner.model.RenderedPage
import com.example.pdfsigner.model.SavedSignature
import com.example.pdfsigner.model.SelectedAnnotation
import com.example.pdfsigner.model.SignatureAnnotation
import com.example.pdfsigner.model.StickyNoteAnnotation
import com.example.pdfsigner.model.TextAnnotation
import com.horustecnologia.pdfsigner.data.local.PdfDocumentEntity
import com.horustecnologia.pdfsigner.data.local.UserPreferences
import com.horustecnologia.pdfsigner.data.pdf.DocumentCapabilities
import com.horustecnologia.pdfsigner.data.pdf.PdfDocumentOperations
import com.horustecnologia.pdfsigner.data.pdf.PdfErrorType
import com.horustecnologia.pdfsigner.data.pdf.PdfExportOptions
import com.horustecnologia.pdfsigner.data.pdf.PdfOpenResult
import com.horustecnologia.pdfsigner.data.pdf.SaveOutcome
import com.horustecnologia.pdfsigner.data.pdf.SearchMatch
import com.horustecnologia.pdfsigner.data.repository.DocumentRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.hypot

data class ReaderUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val errorType: PdfErrorType? = null,
    val isPasswordRequired: Boolean = false,
    val passwordError: String? = null,
    val document: PdfDocumentEntity? = null,
    val contentUriString: String? = null,
    val pageCount: Int = 0,
    val pageDimensions: List<Size> = emptyList(),
    val currentPage: Int = 0,
    val zoomScale: Float = 1f,
    val resumePromptPage: Int? = null,
    // Pesquisa interna (texto nativo + OCR offline opcional em imagens)
    val isSearchBarVisible: Boolean = false,
    val searchQuery: String = "",
    val caseSensitive: Boolean = false,
    val includeImageOcr: Boolean = false,
    val isSearching: Boolean = false,
    val ocrProgressText: String? = null,
    val searchMatches: List<SearchMatch> = emptyList(),
    val currentMatchIndex: Int = -1,
    val searchNotice: String? = null,
    // Produtividade, edição, assinatura, rotação e exportação
    val activeEditPage: RenderedPage? = null,
    val editorMode: EditorMode = EditorMode.READ,
    val annotationsByPage: Map<Int, PageAnnotations> = emptyMap(),
    val pageRotations: Map<Int, Int> = emptyMap(),
    val selectedAnnotation: SelectedAnnotation? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val capabilities: DocumentCapabilities? = null,
    val showSignatureSheet: Boolean = false,
    val savedSignatures: List<SavedSignature> = emptyList(),
    val pendingTextDialog: PendingTextDialog? = null,
    val pendingNoteDialog: PendingNoteDialog? = null,
    val drawColorArgb: Int = 0xFF1D4ED8.toInt(),
    val drawStrokeWidthFraction: Float = 0.0055f,
    val isHighlighter: Boolean = false,
    val loadingMessage: String = "Abrindo documento PDF…",
    val snackbarMessage: String? = null,
    val scrollToPageEvent: Int? = null
) {
    val currentPageAnnotations: PageAnnotations
        get() = annotationsByPage[currentPage] ?: PageAnnotations()

    val currentPageRotation: Int
        get() = (pageRotations[currentPage] ?: 0) % 360

    val hasModifications: Boolean
        get() = annotationsByPage.values.any { !it.isEmpty } ||
            pageRotations.values.any { (it % 360) != 0 }

    val canGoPrev: Boolean get() = pageCount > 0 && currentPage > 0
    val canGoNext: Boolean get() = pageCount > 0 && currentPage < pageCount - 1

    fun suggestedFileName(suffix: String = "_editado"): String {
        val base = (document?.displayName ?: "documento")
            .removeSuffix(".pdf")
            .removeSuffix(".PDF")
            .ifBlank { "documento" }
        return "$base$suffix.pdf"
    }
}

class ReaderViewModel(
    private val repository: DocumentRepository,
    private val preferences: UserPreferences
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReaderUiState())
    val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

    val isHorizontalReading: StateFlow<Boolean> = preferences.horizontalReadingFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = false
    )

    private var activeUri: Uri? = null
    private var activeContentUri: Uri? = null
    private var searchJob: Job? = null
    private var preloadSearchJob: Job? = null
    private var pageDimensionsJob: Job? = null
    private val undoStacks = mutableMapOf<Int, ArrayDeque<PageAnnotations>>()
    private val redoStacks = mutableMapOf<Int, ArrayDeque<PageAnnotations>>()

    init {
        loadSavedSignatures()
    }

    private fun loadSavedSignatures() {
        viewModelScope.launch {
            val loaded = runCatching { repository.loadSavedSignatures() }.getOrDefault(emptyList())
            _uiState.update { it.copy(savedSignatures = loaded) }
        }
    }

    private var requestedUri: Uri? = null
    private var currentSaveToHistory: Boolean = true

    fun loadDocument(
        uri: Uri,
        password: String? = null,
        saveToHistory: Boolean = true
    ) {
        if (password == null &&
            (requestedUri == uri || activeUri == uri) &&
            currentSaveToHistory == saveToHistory &&
            _uiState.value.pageCount > 0 &&
            _uiState.value.errorMessage == null &&
            !_uiState.value.isPasswordRequired
        ) {
            return
        }
        requestedUri = uri
        activeUri = uri
        activeContentUri = null
        currentSaveToHistory = saveToHistory
        searchJob?.cancel()
        preloadSearchJob?.cancel()
        pageDimensionsJob?.cancel()
        undoStacks.clear()
        redoStacks.clear()
        val preservedSignatures = _uiState.value.savedSignatures
        val preservedDoc = if (password != null) _uiState.value.document else null
        _uiState.value = ReaderUiState(
            isLoading = true,
            loadingMessage = if (password != null) "Desbloqueando PDF…" else "Abrindo documento PDF…",
            document = preservedDoc,
            isPasswordRequired = false,
            passwordError = null,
            savedSignatures = preservedSignatures
        )

        viewModelScope.launch {
            val savedBeforeOriginal = if (saveToHistory) {
                repository.getSavedProgress(uri.toString())
            } else {
                null
            }
            val (result, entity) = repository.openAndRegisterDocument(
                uri = uri,
                password = password,
                saveToHistory = saveToHistory
            )

            when (result) {
                is PdfOpenResult.Success -> {
                    val resolvedUri = entity?.uriString?.let(Uri::parse) ?: uri
                    val unlockedContentUri = repository.pdfEngine.activeContentUri ?: resolvedUri
                    activeUri = resolvedUri
                    activeContentUri = unlockedContentUri
                    val baseCapabilities = withContext(Dispatchers.IO) {
                        repository.inspectCapabilities(resolvedUri)
                    }
                    val resolvedCapabilities = if (repository.pdfEngine.isUnlockedFromPassword) {
                        baseCapabilities.copy(canWrite = false)
                    } else {
                        baseCapabilities
                    }
                    val savedBefore = savedBeforeOriginal ?: entity
                    val resumePage = savedBefore?.lastReadPage
                        ?.takeIf { it > 0 }
                        ?.coerceIn(0, (result.pageCount - 1).coerceAtLeast(0))

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadingMessage = "",
                            errorMessage = null,
                            errorType = null,
                            isPasswordRequired = false,
                            passwordError = null,
                            document = entity,
                            contentUriString = unlockedContentUri.toString(),
                            capabilities = resolvedCapabilities,
                            pageCount = result.pageCount,
                            pageDimensions = result.pageDimensions,
                            currentPage = 0,
                            zoomScale = savedBefore?.lastZoomScale ?: 1f,
                            resumePromptPage = resumePage
                        )
                    }

                    // Carrega dimensões exatas das páginas 1..N-1 em segundo plano após a página 1 renderizar
                    if (result.pageCount > 1) {
                        pageDimensionsJob = viewModelScope.launch(Dispatchers.IO) {
                            delay(150L)
                            val updatedDims = repository.pdfEngine.loadAllPageDimensions(resolvedUri)
                            if (updatedDims != null && activeUri == resolvedUri) {
                                _uiState.update { state ->
                                    if (state.pageCount == updatedDims.size) {
                                        state.copy(pageDimensions = updatedDims)
                                    } else {
                                        state
                                    }
                                }
                            }
                        }
                    }
                }
                is PdfOpenResult.Error -> {
                    when (result.type) {
                        PdfErrorType.PASSWORD_REQUIRED -> {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    loadingMessage = "",
                                    isPasswordRequired = true,
                                    passwordError = null,
                                    errorMessage = null,
                                    errorType = null
                                )
                            }
                        }
                        PdfErrorType.INVALID_PASSWORD -> {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    loadingMessage = "",
                                    isPasswordRequired = true,
                                    passwordError = "Senha incorreta. Tente novamente.",
                                    errorMessage = null,
                                    errorType = null
                                )
                            }
                        }
                        else -> {
                            _uiState.update {
                                it.copy(
                                    isLoading = false,
                                    loadingMessage = "",
                                    isPasswordRequired = false,
                                    passwordError = null,
                                    errorMessage = result.message,
                                    errorType = result.type
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun dismissResumePrompt() {
        _uiState.update { it.copy(resumePromptPage = null) }
    }

    fun onPageChanged(newPage: Int) {
        val total = _uiState.value.pageCount
        if (newPage !in 0 until total) return
        val canUndoPage = undoStacks[newPage]?.isNotEmpty() == true
        val canRedoPage = redoStacks[newPage]?.isNotEmpty() == true
        _uiState.update { it.copy(currentPage = newPage, canUndo = canUndoPage, canRedo = canRedoPage) }
        persistProgress()
    }

    fun onZoomChanged(newZoom: Float) {
        val clamped = newZoom.coerceIn(1f, 4.5f)
        _uiState.update { it.copy(zoomScale = clamped) }
        persistProgress()
    }

    fun toggleHorizontalReading(horizontal: Boolean) {
        viewModelScope.launch { preferences.setHorizontalReading(horizontal) }
    }

    fun toggleSearchBar(visible: Boolean) {
        if (!visible) {
            searchJob?.cancel()
        } else {
            // Inicializa e aquece o índice de texto sob demanda apenas quando o usuário abre a busca
            val searchUri = activeContentUri ?: activeUri
            if (searchUri != null && preloadSearchJob?.isActive != true) {
                preloadSearchJob = viewModelScope.launch(Dispatchers.IO) {
                    runCatching { repository.preloadSearchText(searchUri) }
                }
            }
        }
        _uiState.update {
            it.copy(
                isSearchBarVisible = visible,
                editorMode = if (visible) EditorMode.READ else it.editorMode,
                selectedAnnotation = if (visible) null else it.selectedAnnotation,
                searchQuery = if (!visible) "" else it.searchQuery,
                searchMatches = if (!visible) emptyList() else it.searchMatches,
                currentMatchIndex = if (!visible) -1 else it.currentMatchIndex,
                searchNotice = if (!visible) null else it.searchNotice,
                ocrProgressText = if (!visible) null else it.ocrProgressText,
                isSearching = if (!visible) false else it.isSearching
            )
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
        executeSearch()
    }

    fun toggleCaseSensitive() {
        _uiState.update { it.copy(caseSensitive = !it.caseSensitive) }
        executeSearch()
    }

    fun toggleImageOcr() {
        _uiState.update { it.copy(includeImageOcr = !it.includeImageOcr) }
        executeSearch()
    }

    private fun executeSearch() {
        val uri = activeContentUri ?: activeUri ?: return
        val state = _uiState.value
        val query = state.searchQuery
        val caseSensitive = state.caseSensitive
        val includeOcr = state.includeImageOcr
        val currentPage = state.currentPage

        searchJob?.cancel()
        if (query.isBlank()) {
            _uiState.update {
                it.copy(
                    searchMatches = emptyList(),
                    currentMatchIndex = -1,
                    searchNotice = null,
                    isSearching = false,
                    ocrProgressText = null
                )
            }
            return
        }

        searchJob = viewModelScope.launch {
            // Evita reiniciar a busca a cada tecla digitada
            delay(SEARCH_DEBOUNCE_MS)

            _uiState.update {
                it.copy(
                    isSearching = true,
                    searchNotice = null,
                    searchMatches = emptyList(),
                    currentMatchIndex = -1,
                    ocrProgressText = "Iniciando busca..."
                )
            }

            var hasScrolledToFirstMatch = false
            repository.searchTextFlow(
                uri = uri,
                query = query,
                caseSensitive = caseSensitive,
                includeImageOcr = includeOcr,
                startPageIndex = currentPage
            ).collectLatest { event ->
                val notice = if (event.isFinished) {
                    when {
                        !event.hasExtractableText && !includeOcr ->
                            "PDF sem texto nativo. Ative \"Buscar em imagens (OCR)\"."
                        event.matchesSoFar.isEmpty() ->
                            "Nenhuma ocorrência encontrada."
                        else -> null
                    }
                } else {
                    null
                }

                val newMatches = event.matchesSoFar
                val autoScrollTarget = if (!hasScrolledToFirstMatch && newMatches.isNotEmpty()) {
                    hasScrolledToFirstMatch = true
                    newMatches.first().pageIndex
                } else {
                    null
                }

                _uiState.update { prev ->
                    prev.copy(
                        isSearching = !event.isFinished,
                        ocrProgressText = event.statusText,
                        searchMatches = newMatches,
                        currentMatchIndex = when {
                            newMatches.isEmpty() -> -1
                            prev.currentMatchIndex in newMatches.indices -> prev.currentMatchIndex
                            else -> 0
                        },
                        searchNotice = notice,
                        scrollToPageEvent = autoScrollTarget ?: prev.scrollToPageEvent
                    )
                }
            }
        }
    }

    fun nextSearchMatch(): Int? {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return null
        val nextIdx = (_uiState.value.currentMatchIndex + 1) % matches.size
        val target = matches[nextIdx].pageIndex
        _uiState.update { it.copy(currentMatchIndex = nextIdx, scrollToPageEvent = target) }
        return target
    }

    fun previousSearchMatch(): Int? {
        val matches = _uiState.value.searchMatches
        if (matches.isEmpty()) return null
        val prevIdx = if (_uiState.value.currentMatchIndex - 1 < 0) matches.lastIndex else _uiState.value.currentMatchIndex - 1
        val target = matches[prevIdx].pageIndex
        _uiState.update { it.copy(currentMatchIndex = prevIdx, scrollToPageEvent = target) }
        return target
    }

    fun selectSearchMatch(index: Int): Int? {
        val matches = _uiState.value.searchMatches
        if (index !in matches.indices) return null
        val target = matches[index].pageIndex
        _uiState.update { it.copy(currentMatchIndex = index, scrollToPageEvent = target) }
        return target
    }

    fun consumeScrollToPageEvent() {
        _uiState.update { it.copy(scrollToPageEvent = null) }
    }

    suspend fun renderPageBitmap(pageIndex: Int, widthPx: Int): Bitmap? {
        return repository.pdfEngine.renderPage(pageIndex, widthPx)
    }

    // --- Produtividade e Ferramentas de Marcação ---

    fun activateMode(mode: EditorMode) {
        val current = _uiState.value.editorMode
        val nextMode = if (current == mode && mode != EditorMode.READ) EditorMode.READ else mode
        val (color, width, highlighter) = when (nextMode) {
            EditorMode.HIGHLIGHTER -> Triple(0x66FACC15, 0.028f, true)
            EditorMode.PEN, EditorMode.DRAW -> Triple(0xFF1D4ED8.toInt(), 0.0055f, false)
            EditorMode.UNDERLINE -> Triple(0xFF2563EB.toInt(), 0.0042f, false)
            EditorMode.STRIKETHROUGH -> Triple(0xFFDC2626.toInt(), 0.0042f, false)
            else -> Triple(_uiState.value.drawColorArgb, _uiState.value.drawStrokeWidthFraction, _uiState.value.isHighlighter)
        }

        _uiState.update {
            it.copy(
                editorMode = nextMode,
                drawColorArgb = color,
                drawStrokeWidthFraction = width,
                isHighlighter = highlighter,
                selectedAnnotation = if (nextMode == EditorMode.READ) null else it.selectedAnnotation,
                scrollToPageEvent = if (nextMode == EditorMode.READ) it.currentPage else null
            )
        }
        if (nextMode != EditorMode.READ) {
            loadEditPageBitmap(_uiState.value.currentPage)
        }
    }

    fun rotateCurrentPage() {
        val page = _uiState.value.currentPage
        _uiState.update { state ->
            val currentRot = state.pageRotations[page] ?: 0
            val updated = state.pageRotations.toMutableMap().apply {
                put(page, (currentRot + 90) % 360)
            }
            state.copy(
                pageRotations = updated,
                snackbarMessage = "Página ${page + 1} girada para ${(currentRot + 90) % 360}°."
            )
        }
    }

    fun applyPageRotations(rotations: Map<Int, Int>) {
        _uiState.update { it.copy(pageRotations = rotations) }
    }

    private fun loadEditPageBitmap(pageIndex: Int) {
        val dim = _uiState.value.pageDimensions.getOrNull(pageIndex) ?: return
        viewModelScope.launch {
            val bmp = repository.pdfEngine.renderPage(pageIndex, targetWidthPx = 1440) ?: return@launch
            _uiState.update {
                it.copy(
                    activeEditPage = RenderedPage(
                        pageIndex = pageIndex,
                        bitmap = bmp,
                        pdfWidthPt = dim.width,
                        pdfHeightPt = dim.height
                    )
                )
            }
        }
    }

    fun openSignaturePad() {
        if (_uiState.value.pageCount <= 0) return
        loadEditPageBitmap(_uiState.value.currentPage)
        _uiState.update { it.copy(showSignatureSheet = true, selectedAnnotation = null) }
    }

    fun dismissSignaturePad() {
        _uiState.update { it.copy(showSignatureSheet = false) }
    }

    fun insertSignature(bitmap: Bitmap, persistForReuse: Boolean = true) {
        val state = _uiState.value
        val dim = state.pageDimensions.getOrNull(state.currentPage) ?: return
        val pageAspect = dim.width.toFloat() / dim.height.toFloat().coerceAtLeast(1f)
        val sigAspect = bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)
        val widthFraction = 0.36f
        val heightFraction = ((widthFraction * pageAspect) / sigAspect).coerceIn(0.06f, 0.28f)

        val newSig = SignatureAnnotation(
            id = UUID.randomUUID().toString(),
            bitmap = bitmap,
            xFraction = (0.5f - widthFraction / 2f).coerceIn(0.05f, 0.9f),
            yFraction = (0.68f - heightFraction / 2f).coerceIn(0.05f, 0.85f),
            widthFraction = widthFraction,
            heightFraction = heightFraction
        )

        mutateCurrentPage(recordUndo = true) { current ->
            current.copy(signatures = current.signatures + newSig)
        }

        _uiState.update {
            it.copy(
                showSignatureSheet = false,
                editorMode = EditorMode.SIGN,
                selectedAnnotation = SelectedAnnotation.Signature(newSig.id)
            )
        }
        loadEditPageBitmap(state.currentPage)

        if (persistForReuse) {
            viewModelScope.launch {
                runCatching { repository.saveSignature(bitmap) }
                loadSavedSignatures()
            }
        }
    }

    fun deleteSavedSignature(saved: SavedSignature) {
        viewModelScope.launch {
            runCatching { repository.deleteSavedSignature(saved.fileName) }
            loadSavedSignatures()
        }
    }

    fun requestNewTextAt(xFraction: Float, yFraction: Float) {
        val isForm = _uiState.value.editorMode == EditorMode.FILL_FORM
        _uiState.update {
            it.copy(
                pendingTextDialog = PendingTextDialog(
                    existingId = null,
                    initialText = "",
                    xFraction = xFraction.coerceIn(0.04f, 0.82f),
                    yFraction = yFraction.coerceIn(0.04f, 0.90f),
                    fontSizePt = if (isForm) 12f else 15f,
                    colorArgb = 0xFF0F172A.toInt(),
                    isBold = false,
                    isFormField = isForm
                )
            )
        }
    }

    fun requestEditText(annotation: TextAnnotation) {
        _uiState.update {
            it.copy(
                pendingTextDialog = PendingTextDialog(
                    existingId = annotation.id,
                    initialText = annotation.text,
                    xFraction = annotation.xFraction,
                    yFraction = annotation.yFraction,
                    fontSizePt = annotation.fontSizePt,
                    colorArgb = annotation.colorArgb,
                    isBold = annotation.isBold,
                    isFormField = annotation.isFormField
                )
            )
        }
    }

    fun dismissTextDialog() {
        _uiState.update { it.copy(pendingTextDialog = null) }
    }

    fun confirmTextAnnotation(text: String, fontSizePt: Float, colorArgb: Int, isBold: Boolean) {
        val pending = _uiState.value.pendingTextDialog ?: return
        val trimmed = text.trimEnd()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(pendingTextDialog = null) }
            return
        }

        val targetId = pending.existingId ?: UUID.randomUUID().toString()
        mutateCurrentPage(recordUndo = true) { current ->
            if (pending.existingId != null) {
                current.copy(
                    texts = current.texts.map { item ->
                        if (item.id == pending.existingId) {
                            item.copy(text = trimmed, fontSizePt = fontSizePt, colorArgb = colorArgb, isBold = isBold)
                        } else item
                    }
                )
            } else {
                current.copy(
                    texts = current.texts + TextAnnotation(
                        id = targetId,
                        text = trimmed,
                        xFraction = pending.xFraction,
                        yFraction = pending.yFraction,
                        fontSizePt = fontSizePt,
                        colorArgb = colorArgb,
                        isBold = isBold,
                        isFormField = pending.isFormField
                    )
                )
            }
        }
        _uiState.update {
            it.copy(pendingTextDialog = null, selectedAnnotation = SelectedAnnotation.Text(targetId))
        }
    }

    fun requestNewNoteAt(xFraction: Float, yFraction: Float, isComment: Boolean) {
        _uiState.update {
            it.copy(
                pendingNoteDialog = PendingNoteDialog(
                    existingId = null,
                    initialContent = "",
                    xFraction = xFraction.coerceIn(0.04f, 0.90f),
                    yFraction = yFraction.coerceIn(0.04f, 0.90f),
                    isComment = isComment
                )
            )
        }
    }

    fun requestEditNote(note: StickyNoteAnnotation) {
        _uiState.update {
            it.copy(
                pendingNoteDialog = PendingNoteDialog(
                    existingId = note.id,
                    initialContent = note.content,
                    xFraction = note.xFraction,
                    yFraction = note.yFraction,
                    isComment = note.isComment
                )
            )
        }
    }

    fun dismissNoteDialog() {
        _uiState.update { it.copy(pendingNoteDialog = null) }
    }

    fun confirmNote(content: String) {
        val pending = _uiState.value.pendingNoteDialog ?: return
        val trimmed = content.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(pendingNoteDialog = null) }
            return
        }
        mutateCurrentPage(recordUndo = true) { current ->
            if (pending.existingId != null) {
                current.copy(
                    notes = current.notes.map { n ->
                        if (n.id == pending.existingId) n.copy(content = trimmed) else n
                    }
                )
            } else {
                current.copy(
                    notes = current.notes + StickyNoteAnnotation(
                        content = trimmed,
                        xFraction = pending.xFraction,
                        yFraction = pending.yFraction,
                        colorArgb = if (pending.isComment) 0xFF93C5FD.toInt() else 0xFFFACC15.toInt(),
                        isComment = pending.isComment
                    )
                )
            }
        }
        _uiState.update { it.copy(pendingNoteDialog = null) }
    }

    fun addDrawingStroke(stroke: DrawingStroke) {
        if (stroke.points.isEmpty()) return
        mutateCurrentPage(recordUndo = true) { current ->
            current.copy(strokes = current.strokes + stroke)
        }
    }

    fun setDrawStyle(colorArgb: Int, strokeWidthFraction: Float, isHighlighter: Boolean) {
        _uiState.update {
            it.copy(
                drawColorArgb = colorArgb,
                drawStrokeWidthFraction = strokeWidthFraction,
                isHighlighter = isHighlighter,
                editorMode = if (isHighlighter) EditorMode.HIGHLIGHTER else EditorMode.PEN
            )
        }
    }

    fun updateDrawColor(rgbColorArgb: Int) {
        _uiState.update { state ->
            val adjustedColor = if (state.editorMode == EditorMode.HIGHLIGHTER || state.isHighlighter) {
                (0x66 shl 24) or (rgbColorArgb and 0x00FFFFFF)
            } else {
                (0xFF shl 24) or (rgbColorArgb and 0x00FFFFFF)
            }
            state.copy(drawColorArgb = adjustedColor)
        }
    }

    fun cycleStrokeWidth() {
        _uiState.update { state ->
            val nextWidth = if (state.editorMode == EditorMode.HIGHLIGHTER || state.isHighlighter) {
                when {
                    state.drawStrokeWidthFraction < 0.024f -> 0.028f
                    state.drawStrokeWidthFraction < 0.036f -> 0.040f
                    else -> 0.020f
                }
            } else {
                when {
                    state.drawStrokeWidthFraction < 0.005f -> 0.0055f
                    state.drawStrokeWidthFraction < 0.009f -> 0.010f
                    else -> 0.0032f
                }
            }
            state.copy(drawStrokeWidthFraction = nextWidth)
        }
    }

    fun eraseAt(xFraction: Float, yFraction: Float) {
        val current = _uiState.value.currentPageAnnotations
        val tolerance = 0.08f

        val hitStroke = current.strokes.lastOrNull { stroke ->
            stroke.points.any { pt -> hypot(pt.x - xFraction, pt.y - yFraction) <= tolerance }
        }
        if (hitStroke != null) {
            mutateCurrentPage(recordUndo = true) { page ->
                page.copy(strokes = page.strokes.filterNot { it.id == hitStroke.id })
            }
            return
        }

        val hitNote = current.notes.lastOrNull { note ->
            hypot(note.xFraction - xFraction, note.yFraction - yFraction) <= tolerance
        }
        if (hitNote != null) {
            mutateCurrentPage(recordUndo = true) { page ->
                page.copy(notes = page.notes.filterNot { it.id == hitNote.id })
            }
            return
        }

        val hitText = current.texts.lastOrNull { txt ->
            hypot(txt.xFraction - xFraction, txt.yFraction - yFraction) <= 0.12f
        }
        if (hitText != null) {
            mutateCurrentPage(recordUndo = true) { page ->
                page.copy(texts = page.texts.filterNot { it.id == hitText.id })
            }
            return
        }

        val hitSig = current.signatures.lastOrNull { sig ->
            xFraction in sig.xFraction..(sig.xFraction + sig.widthFraction) &&
                yFraction in sig.yFraction..(sig.yFraction + sig.heightFraction)
        }
        if (hitSig != null) {
            mutateCurrentPage(recordUndo = true) { page ->
                page.copy(signatures = page.signatures.filterNot { it.id == hitSig.id })
            }
        }
    }

    fun selectAnnotation(selected: SelectedAnnotation?) {
        _uiState.update { it.copy(selectedAnnotation = selected) }
    }

    fun beginAnnotationTransform() {
        val pageIndex = _uiState.value.currentPage
        pushUndoSnapshot(pageIndex, _uiState.value.currentPageAnnotations)
    }

    fun moveSignature(id: String, deltaXFraction: Float, deltaYFraction: Float) {
        mutateCurrentPage(recordUndo = false) { current ->
            current.copy(
                signatures = current.signatures.map { sig ->
                    if (sig.id == id) {
                        sig.copy(
                            xFraction = (sig.xFraction + deltaXFraction).coerceIn(0f, (1f - sig.widthFraction).coerceAtLeast(0f)),
                            yFraction = (sig.yFraction + deltaYFraction).coerceIn(0f, (1f - sig.heightFraction).coerceAtLeast(0f))
                        )
                    } else sig
                }
            )
        }
    }

    fun resizeSignature(id: String, deltaWidthFraction: Float) {
        mutateCurrentPage(recordUndo = false) { current ->
            current.copy(
                signatures = current.signatures.map { sig ->
                    if (sig.id == id) {
                        val ratio = sig.heightFraction / sig.widthFraction.coerceAtLeast(0.01f)
                        val maxWidth = (1f - sig.xFraction).coerceAtLeast(0.14f)
                        val newWidth = (sig.widthFraction + deltaWidthFraction).coerceIn(0.14f, maxWidth.coerceAtMost(0.85f))
                        val newHeight = (newWidth * ratio).coerceIn(0.04f, (1f - sig.yFraction).coerceAtLeast(0.05f))
                        sig.copy(widthFraction = newWidth, heightFraction = newHeight)
                    } else sig
                }
            )
        }
    }

    fun moveText(id: String, deltaXFraction: Float, deltaYFraction: Float) {
        mutateCurrentPage(recordUndo = false) { current ->
            current.copy(
                texts = current.texts.map { txt ->
                    if (txt.id == id) {
                        txt.copy(
                            xFraction = (txt.xFraction + deltaXFraction).coerceIn(0.01f, 0.90f),
                            yFraction = (txt.yFraction + deltaYFraction).coerceIn(0.01f, 0.94f)
                        )
                    } else txt
                }
            )
        }
    }

    fun deleteSelectedAnnotation() {
        val selected = _uiState.value.selectedAnnotation ?: return
        mutateCurrentPage(recordUndo = true) { current ->
            when (selected) {
                is SelectedAnnotation.Signature -> current.copy(signatures = current.signatures.filterNot { it.id == selected.id })
                is SelectedAnnotation.Text -> current.copy(texts = current.texts.filterNot { it.id == selected.id })
                is SelectedAnnotation.Note -> current.copy(notes = current.notes.filterNot { it.id == selected.id })
            }
        }
        _uiState.update { it.copy(selectedAnnotation = null) }
    }

    fun undo() {
        val pageIndex = _uiState.value.currentPage
        val stack = undoStacks[pageIndex] ?: return
        if (stack.isEmpty()) return
        val current = _uiState.value.currentPageAnnotations
        val previous = stack.removeLast()
        val redoStack = redoStacks.getOrPut(pageIndex) { ArrayDeque() }
        if (redoStack.size >= 30) redoStack.removeFirst()
        redoStack.addLast(current)

        _uiState.update { state ->
            val updatedMap = state.annotationsByPage.toMutableMap().apply { put(pageIndex, previous) }
            state.copy(
                annotationsByPage = updatedMap,
                selectedAnnotation = null,
                canUndo = stack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    fun redo() {
        val pageIndex = _uiState.value.currentPage
        val redoStack = redoStacks[pageIndex] ?: return
        if (redoStack.isEmpty()) return
        val current = _uiState.value.currentPageAnnotations
        val next = redoStack.removeLast()
        val undoStack = undoStacks.getOrPut(pageIndex) { ArrayDeque() }
        if (undoStack.size >= 30) undoStack.removeFirst()
        undoStack.addLast(current)

        _uiState.update { state ->
            val updatedMap = state.annotationsByPage.toMutableMap().apply { put(pageIndex, next) }
            state.copy(
                annotationsByPage = updatedMap,
                selectedAnnotation = null,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    // --- Compartilhamento, Salvamento, Exportação, Impressão e Proteção ---

    fun shareOriginal(onShareIntentReady: (Intent) -> Unit) {
        val uri = activeUri ?: return
        val name = _uiState.value.document?.displayName ?: "documento.pdf"
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadingMessage = "Preparando documento original…") }
            runCatching {
                repository.prepareOriginalForSharing(uri, name)
            }.onSuccess { shareUri ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = "",
                        snackbarMessage = "PDF original pronto para compartilhamento."
                    )
                }
                onShareIntentReady(PdfDocumentOperations.buildShareChooserIntent(shareUri, name))
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = "",
                        snackbarMessage = "Erro ao preparar compartilhamento: ${err.localizedMessage ?: "tente novamente."}"
                    )
                }
            }
        }
    }

    fun shareModified(
        selectedPageIndices: List<Int>? = null,
        customRotations: Map<Int, Int>? = null,
        password: CharArray? = null,
        onShareIntentReady: (Intent) -> Unit
    ) {
        val uri = activeContentUri ?: activeUri ?: return
        val state = _uiState.value
        val suffix = when {
            password != null -> "_protegido"
            selectedPageIndices != null -> "_paginas"
            else -> "_editado"
        }
        val fileName = state.suggestedFileName(suffix)
        val options = PdfExportOptions(
            annotationsByPage = state.annotationsByPage,
            pageRotations = customRotations ?: state.pageRotations,
            selectedPageIndices = selectedPageIndices,
            userPassword = password
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadingMessage = "Gerando e verificando PDF…") }
            runCatching {
                repository.exportForSharing(uri, fileName, options)
            }.onSuccess { shareUri ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = "",
                        snackbarMessage = "Exportação verificada com sucesso!"
                    )
                }
                onShareIntentReady(PdfDocumentOperations.buildShareChooserIntent(shareUri, fileName))
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = "",
                        snackbarMessage = "Falha ao exportar PDF: ${err.localizedMessage ?: "verifique espaço livre."}"
                    )
                }
            }
        }
    }

    fun saveInPlaceOrFallback(onRequireSaveAs: () -> Unit) {
        val uri = activeUri ?: return
        if (repository.pdfEngine.isUnlockedFromPassword) {
            _uiState.update {
                it.copy(
                    snackbarMessage = "Documento protegido por senha. Escolha onde salvar a cópia modificada."
                )
            }
            onRequireSaveAs()
            return
        }
        val state = _uiState.value
        val options = PdfExportOptions(
            annotationsByPage = state.annotationsByPage,
            pageRotations = state.pageRotations
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadingMessage = "Salvando alterações com segurança…") }
            when (val outcome = repository.saveInPlace(uri, options)) {
                is SaveOutcome.SavedInPlace -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadingMessage = "",
                            snackbarMessage = outcome.message
                        )
                    }
                }
                is SaveOutcome.ReadOnlyFallbackRequired -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadingMessage = "",
                            snackbarMessage = outcome.reason
                        )
                    }
                    onRequireSaveAs()
                }
                is SaveOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            loadingMessage = "",
                            snackbarMessage = outcome.message
                        )
                    }
                }
            }
        }
    }

    fun exportToDestinationUri(
        destinationUri: Uri,
        selectedPageIndices: List<Int>? = null,
        customRotations: Map<Int, Int>? = null,
        password: CharArray? = null
    ) {
        val uri = activeContentUri ?: activeUri ?: return
        val state = _uiState.value
        val options = PdfExportOptions(
            annotationsByPage = state.annotationsByPage,
            pageRotations = customRotations ?: state.pageRotations,
            selectedPageIndices = selectedPageIndices,
            userPassword = password
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadingMessage = "Salvando e verificando PDF…") }
            runCatching {
                repository.exportToUri(uri, destinationUri, options)
            }.onSuccess {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = "",
                        snackbarMessage = when {
                            password != null -> "Cópia protegida por senha salva e verificada!"
                            selectedPageIndices != null -> "Páginas selecionadas exportadas com sucesso!"
                            else -> "Documento PDF salvo e verificado com sucesso!"
                        }
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = "",
                        snackbarMessage = "Erro ao salvar PDF: ${err.localizedMessage ?: "tente novamente."}"
                    )
                }
            }
        }
    }

    fun preparePrint(onPrintFileReady: (File, String, Int) -> Unit) {
        val uri = activeContentUri ?: activeUri ?: return
        val state = _uiState.value
        val options = PdfExportOptions(
            annotationsByPage = state.annotationsByPage,
            pageRotations = state.pageRotations
        )

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, loadingMessage = "Preparando documento para impressão…") }
            runCatching {
                repository.preparePrintFile(uri, options)
            }.onSuccess { printFile ->
                _uiState.update { it.copy(isLoading = false, loadingMessage = "") }
                onPrintFileReady(printFile, state.document?.displayName ?: "Documento.pdf", state.pageCount)
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        loadingMessage = "",
                        snackbarMessage = "Erro ao preparar impressão: ${err.localizedMessage ?: "tente novamente."}"
                    )
                }
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    private fun mutateCurrentPage(
        recordUndo: Boolean,
        transform: (PageAnnotations) -> PageAnnotations
    ) {
        val pageIndex = _uiState.value.currentPage
        val current = _uiState.value.currentPageAnnotations
        if (recordUndo) {
            pushUndoSnapshot(pageIndex, current)
        }
        val updated = transform(current)
        _uiState.update { state ->
            val updatedMap = state.annotationsByPage.toMutableMap().apply { put(pageIndex, updated) }
            state.copy(
                annotationsByPage = updatedMap,
                canUndo = undoStacks[pageIndex]?.isNotEmpty() == true,
                canRedo = redoStacks[pageIndex]?.isNotEmpty() == true
            )
        }
    }

    private fun pushUndoSnapshot(pageIndex: Int, snapshot: PageAnnotations) {
        val stack = undoStacks.getOrPut(pageIndex) { ArrayDeque() }
        if (stack.size >= 30) stack.removeFirst()
        stack.addLast(snapshot)
        redoStacks[pageIndex]?.clear()
    }

    private fun persistProgress() {
        if (!currentSaveToHistory) return
        val uriStr = activeUri?.toString() ?: return
        val state = _uiState.value
        viewModelScope.launch {
            repository.saveReadingProgress(uriStr, state.currentPage, state.zoomScale)
        }
    }

    fun cleanupExternalSessionIfNeeded() {
        if (!currentSaveToHistory) {
            CoroutineScope(Dispatchers.IO).launch {
                repository.pdfEngine.close()
                repository.cleanupExternalTempFiles()
            }
        }
    }

    override fun onCleared() {
        searchJob?.cancel()
        preloadSearchJob?.cancel()
        pageDimensionsJob?.cancel()
        val shouldCleanExternal = !currentSaveToHistory
        CoroutineScope(Dispatchers.IO).launch {
            repository.pdfEngine.close()
            if (shouldCleanExternal) {
                repository.cleanupExternalTempFiles()
            }
        }
        super.onCleared()
    }

    class Factory(
        private val repository: DocumentRepository,
        private val preferences: UserPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ReaderViewModel(repository, preferences) as T
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 350L
    }
}
