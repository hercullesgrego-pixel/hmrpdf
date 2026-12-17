/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.library

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.horustecnologia.pdfsigner.data.local.PdfDocumentEntity
import com.horustecnologia.pdfsigner.data.local.SortOption
import com.horustecnologia.pdfsigner.data.local.UserPreferences
import com.horustecnologia.pdfsigner.data.pdf.DocumentCapabilities
import com.horustecnologia.pdfsigner.data.pdf.PdfDocumentOperations
import com.horustecnologia.pdfsigner.data.pdf.SafOperationResult
import com.horustecnologia.pdfsigner.data.repository.DocumentAccessCheck
import com.horustecnologia.pdfsigner.data.repository.DocumentRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class LibraryUiState(
    val searchQuery: String = "",
    val recentDocuments: List<PdfDocumentEntity> = emptyList(),
    val favoriteDocuments: List<PdfDocumentEntity> = emptyList(),
    val isGridView: Boolean = false,
    val sortOption: SortOption = SortOption.DATE_DESC
)

data class PermissionRecoveryRequest(
    val document: PdfDocumentEntity,
    val isFileMissing: Boolean,
    val message: String
)

class LibraryViewModel(
    private val repository: DocumentRepository,
    private val preferences: UserPreferences
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _permissionRecoveryRequest = MutableStateFlow<PermissionRecoveryRequest?>(null)
    val permissionRecoveryRequest: StateFlow<PermissionRecoveryRequest?> = _permissionRecoveryRequest.asStateFlow()

    val uiState: StateFlow<LibraryUiState> = combine(
        _searchQuery,
        repository.allDocuments,
        repository.favoriteDocuments,
        preferences.isGridViewFlow,
        preferences.sortOptionFlow
    ) { query, allDocs, favDocs, isGrid, sort ->
        val filtered = if (query.isBlank()) {
            allDocs
        } else {
            allDocs.filter { it.displayName.contains(query, ignoreCase = true) }
        }

        val sorted = when (sort) {
            SortOption.DATE_DESC -> filtered.sortedByDescending { it.lastOpenedAt }
            SortOption.NAME_ASC -> filtered.sortedBy { it.displayName.lowercase() }
            SortOption.SIZE_DESC -> filtered.sortedByDescending { it.sizeBytes }
        }

        LibraryUiState(
            searchQuery = query,
            recentDocuments = sorted,
            favoriteDocuments = favDocs,
            isGridView = isGrid,
            sortOption = sort
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    fun onSearchQueryChange(newQuery: String) {
        _searchQuery.value = newQuery
    }

    fun toggleGridView(isGrid: Boolean) {
        viewModelScope.launch { preferences.setGridView(isGrid) }
    }

    fun changeSortOption(option: SortOption) {
        viewModelScope.launch { preferences.setSortOption(option) }
    }

    fun toggleFavorite(doc: PdfDocumentEntity) {
        viewModelScope.launch { repository.toggleFavorite(doc.uriString, doc.isFavorite) }
    }

    fun removeFromRecents(uriString: String) {
        viewModelScope.launch {
            repository.removeFromHistory(uriString)
            _snackbarMessage.value = "Removido dos recentes (arquivo original mantido)."
        }
    }

    fun validateAndOpenDocument(
        doc: PdfDocumentEntity,
        onReadyToOpen: (Uri) -> Unit
    ) {
        viewModelScope.launch {
            val uri = Uri.parse(doc.uriString)
            when (val access = repository.validateDocumentAccess(uri)) {
                is DocumentAccessCheck.Accessible -> {
                    onReadyToOpen(uri)
                }
                is DocumentAccessCheck.PermissionLost -> {
                    _permissionRecoveryRequest.value = PermissionRecoveryRequest(
                        document = doc.copy(hasLostPermission = true),
                        isFileMissing = false,
                        message = access.message
                    )
                }
                is DocumentAccessCheck.FileUnavailable -> {
                    _permissionRecoveryRequest.value = PermissionRecoveryRequest(
                        document = doc.copy(hasLostPermission = true),
                        isFileMissing = true,
                        message = access.message
                    )
                }
            }
        }
    }

    fun dismissPermissionRecovery() {
        _permissionRecoveryRequest.value = null
    }

    fun inspectCapabilities(doc: PdfDocumentEntity): DocumentCapabilities {
        return repository.inspectCapabilities(Uri.parse(doc.uriString))
    }

    fun shareDocumentOriginal(doc: PdfDocumentEntity, onShareIntentReady: (Intent) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repository.prepareOriginalForSharing(Uri.parse(doc.uriString), doc.displayName)
            }.onSuccess { shareUri ->
                _isBusy.value = false
                onShareIntentReady(PdfDocumentOperations.buildShareChooserIntent(shareUri, doc.displayName))
            }.onFailure { err ->
                _isBusy.value = false
                _snackbarMessage.value = "Erro ao compartilhar: ${err.localizedMessage ?: "arquivo indisponível."}"
            }
        }
    }

    fun saveCopyToUri(doc: PdfDocumentEntity, destinationUri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.copyDocumentToUri(Uri.parse(doc.uriString), destinationUri)
            _isBusy.value = false
            _snackbarMessage.value = when (result) {
                is SafOperationResult.Success -> result.message
                is SafOperationResult.Unsupported -> result.reason
                is SafOperationResult.Error -> result.message
            }
        }
    }

    fun moveDocumentToUri(doc: PdfDocumentEntity, destinationUri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.moveDocumentToUri(doc, destinationUri)
            _isBusy.value = false
            _snackbarMessage.value = when (result) {
                is SafOperationResult.Success -> result.message
                is SafOperationResult.Unsupported -> result.reason
                is SafOperationResult.Error -> result.message
            }
        }
    }

    fun renameDocument(doc: PdfDocumentEntity, newName: String) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.renameDocument(doc, newName)
            _isBusy.value = false
            _snackbarMessage.value = when (result) {
                is SafOperationResult.Success -> result.message
                is SafOperationResult.Unsupported -> result.reason
                is SafOperationResult.Error -> result.message
            }
        }
    }

    fun deleteDocumentFromStorage(doc: PdfDocumentEntity) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteDocumentFromStorage(doc)
            _isBusy.value = false
            _snackbarMessage.value = when (result) {
                is SafOperationResult.Success -> result.message
                is SafOperationResult.Unsupported -> result.reason
                is SafOperationResult.Error -> result.message
            }
        }
    }

    fun loadSampleContract(onImported: (String) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repository.importSampleContract()
            }.onSuccess { entity ->
                _isBusy.value = false
                onImported(entity.uriString)
            }.onFailure {
                _isBusy.value = false
                _snackbarMessage.value = "Erro ao preparar o contrato de exemplo."
            }
        }
    }

    fun importPdfsFromFolder(treeUri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            runCatching {
                repository.importPdfsFromFolderTree(treeUri)
            }.onSuccess { count ->
                _isBusy.value = false
                _snackbarMessage.value = if (count > 0) {
                    "$count PDF(s) importado(s) da pasta selecionada."
                } else {
                    "Nenhum arquivo PDF encontrado nessa pasta."
                }
            }.onFailure {
                _isBusy.value = false
                _snackbarMessage.value = "Não foi possível ler a pasta selecionada."
            }
        }
    }

    fun consumeSnackbar() {
        _snackbarMessage.value = null
    }

    suspend fun getThumbnail(uriString: String): Bitmap? {
        return repository.loadThumbnail(Uri.parse(uriString))
    }

    class Factory(
        private val repository: DocumentRepository,
        private val preferences: UserPreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LibraryViewModel(repository, preferences) as T
        }
    }
}
