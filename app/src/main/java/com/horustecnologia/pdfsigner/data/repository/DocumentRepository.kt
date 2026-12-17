/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.repository

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.pdfsigner.data.SamplePdfGenerator
import com.example.pdfsigner.model.PageAnnotations
import com.example.pdfsigner.model.SavedSignature
import com.horustecnologia.pdfsigner.data.local.AppDatabase
import com.horustecnologia.pdfsigner.data.local.DocumentDao
import com.horustecnologia.pdfsigner.data.local.PdfDocumentEntity
import com.horustecnologia.pdfsigner.data.local.UserPreferences
import com.horustecnologia.pdfsigner.data.pdf.DocumentCapabilities
import com.horustecnologia.pdfsigner.data.pdf.InternalPdfStorage
import com.horustecnologia.pdfsigner.data.pdf.PdfDocumentOperations
import com.horustecnologia.pdfsigner.data.pdf.PdfEngine
import com.horustecnologia.pdfsigner.data.pdf.PdfErrorType
import com.horustecnologia.pdfsigner.data.pdf.PdfExportOptions
import com.horustecnologia.pdfsigner.data.pdf.PdfOpenResult
import com.horustecnologia.pdfsigner.data.pdf.PdfSearchSummary
import com.horustecnologia.pdfsigner.data.pdf.PdfTextSearcher
import com.horustecnologia.pdfsigner.data.pdf.SafDocumentManager
import com.horustecnologia.pdfsigner.data.pdf.SafOperationResult
import com.horustecnologia.pdfsigner.data.pdf.SaveOutcome
import com.horustecnologia.pdfsigner.data.pdf.SearchProgressEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class DocumentOpenOrigin {
    PICKER,
    EXTERNAL_INTENT,
    LIBRARY
}

sealed class DocumentAccessCheck {
    data object Accessible : DocumentAccessCheck()
    data class PermissionLost(val message: String) : DocumentAccessCheck()
    data class FileUnavailable(val message: String) : DocumentAccessCheck()
}

class DocumentRepository(
    private val context: Context,
    private val dao: DocumentDao,
    val pdfEngine: PdfEngine,
    private val textSearcher: PdfTextSearcher
) {
    val userPreferences: UserPreferences by lazy { UserPreferences(context) }
    val safManager: SafDocumentManager by lazy { SafDocumentManager(context) }
    val documentOperations: PdfDocumentOperations by lazy { PdfDocumentOperations(context, safManager) }
    val allDocuments: Flow<List<PdfDocumentEntity>> = dao.observeAllDocuments()
    val favoriteDocuments: Flow<List<PdfDocumentEntity>> = dao.observeFavorites()

    /**
     * Tenta persistir a permissão de leitura/escrita via SAF (DocumentsUI).
     * Retorna true se o URI já for interno do app ou se a permissão persistente
     * foi concedida/confirmada pelo ContentResolver; retorna false graciosamente
     * quando o provedor não suporta persistência (ex: WhatsApp, Telegram, e-mail).
     */
    fun persistUriPermissionIfPossible(uri: Uri): Boolean {
        if (InternalPdfStorage.isInternalAppUri(context, uri)) {
            return true
        }
        if (!uri.scheme.equals("content", ignoreCase = true)) {
            return uri.scheme.equals("file", ignoreCase = true)
        }

        val rwFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val readOnlyFlag = Intent.FLAG_GRANT_READ_URI_PERMISSION

        val granted = try {
            context.contentResolver.takePersistableUriPermission(uri, rwFlags)
            true
        } catch (_: SecurityException) {
            try {
                context.contentResolver.takePersistableUriPermission(uri, readOnlyFlag)
                true
            } catch (_: Exception) {
                false
            }
        } catch (_: UnsupportedOperationException) {
            false
        } catch (_: IllegalArgumentException) {
            false
        }

        return granted || hasPersistedReadPermission(uri)
    }

    fun hasPersistedReadPermission(uri: Uri): Boolean {
        if (InternalPdfStorage.isInternalAppUri(context, uri)) return true
        return runCatching {
            context.contentResolver.persistedUriPermissions.any { perm ->
                perm.uri == uri && perm.isReadPermission
            }
        }.getOrDefault(false)
    }

    /**
     * Prepara um URI para abertura segura e duradoura:
     * - Origens externas (ACTION_VIEW / ACTION_SEND / WhatsApp / Telegram / E-mail):
     *   sempre copia para filesDir/imports/<hash>/<nome>.pdf e retorna URI estável de FileProvider.
     * - Seletor SAF (DocumentsUI): tenta takePersistableUriPermission; se o provedor não suportar
     *   persistência, faz fallback gracioso copiando para filesDir/imports para evitar perda futura.
     * - Se relinkFromUri for informado (recuperação de permissão perdida), migra progresso e favorito
     *   do registro antigo e remove a entrada quebrada da biblioteca.
     */
    suspend fun prepareDocumentForOpening(
        uri: Uri,
        origin: DocumentOpenOrigin,
        relinkFromUri: String? = null
    ): Result<Uri> = withContext(Dispatchers.IO) {
        runCatching {
            val resolvedUri = when (origin) {
                DocumentOpenOrigin.EXTERNAL_INTENT -> {
                    InternalPdfStorage.importPdfToPrivateStorage(context, uri)
                }
                DocumentOpenOrigin.PICKER -> {
                    val persisted = persistUriPermissionIfPossible(uri)
                    if (persisted) {
                        uri
                    } else {
                        // Provedor do seletor não aceitou permissão persistente: copia para armazenamento privado
                        runCatching {
                            InternalPdfStorage.importPdfToPrivateStorage(context, uri)
                        }.getOrElse { uri }
                    }
                }
                DocumentOpenOrigin.LIBRARY -> {
                    persistUriPermissionIfPossible(uri)
                    uri
                }
            }

            if (relinkFromUri != null && relinkFromUri != resolvedUri.toString()) {
                migrateRelinkedDocumentMetadata(
                    oldUriString = relinkFromUri,
                    newUri = resolvedUri
                )
            }

            resolvedUri
        }
    }

    /**
     * Valida acesso de leitura ao URI antes de navegar da Biblioteca para o Leitor.
     * Em caso de perda de permissão ou indisponibilidade, marca o documento no Room.
     */
    suspend fun validateDocumentAccess(uri: Uri): DocumentAccessCheck = withContext(Dispatchers.IO) {
        val uriString = uri.toString()
        when (pdfEngine.verifyReadableAccess(uri)) {
            null -> {
                dao.updatePermissionStatus(uriString, hasLostPermission = false)
                DocumentAccessCheck.Accessible
            }
            PdfErrorType.PERMISSION_DENIED -> {
                dao.updatePermissionStatus(uriString, hasLostPermission = true)
                DocumentAccessCheck.PermissionLost(
                    "Sem permissão para acessar este arquivo. Escolha o arquivo novamente pelo seletor."
                )
            }
            else -> {
                dao.updatePermissionStatus(uriString, hasLostPermission = true)
                DocumentAccessCheck.FileUnavailable(
                    "O arquivo foi movido, removido ou não está mais acessível. Escolha o arquivo novamente pelo seletor."
                )
            }
        }
    }

    suspend fun markDocumentPermissionLost(uriString: String) {
        dao.updatePermissionStatus(uriString, hasLostPermission = true)
    }

    private suspend fun copyToPrivateCache(
        uri: Uri,
        originalName: String,
        targetDirName: String = "recent_pdfs"
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            val cacheDir = File(context.filesDir, targetDirName).apply { mkdirs() }
            val cleanBase = originalName
                .substringAfterLast('/')
                .substringAfterLast('\\')
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .ifBlank { "documento.pdf" }
                .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }
            val safeName = "${uri.toString().hashCode().toUInt()}_$cleanBase"
            val destFile = File(cacheDir, safeName)

            val canonicalDir = cacheDir.canonicalPath
            val canonicalDest = destFile.canonicalPath
            if (!canonicalDest.startsWith(canonicalDir + File.separator)) {
                return@withContext null
            }

            if (!destFile.exists() || destFile.length() == 0L) {
                val tempFile = File(cacheDir, ".tmp_${UUID.randomUUID()}.pdf")
                try {
                    val input = context.contentResolver.openInputStream(uri) ?: return@withContext null
                    var copiedBytes = 0L
                    input.use { stream ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(PRIVATE_COPY_BUFFER_BYTES)
                            while (true) {
                                val read = stream.read(buffer)
                                if (read <= 0) break
                                output.write(buffer, 0, read)
                                copiedBytes += read
                            }
                            output.flush()
                        }
                    }
                    if (copiedBytes < 5L) {
                        tempFile.delete()
                        return@withContext null
                    }
                    if (destFile.exists()) destFile.delete()
                    if (!tempFile.renameTo(destFile)) {
                        tempFile.copyTo(destFile, overwrite = true)
                        tempFile.delete()
                    }
                } catch (_: Exception) {
                    runCatching { if (tempFile.exists()) tempFile.delete() }
                    return@withContext null
                }
            }
            Uri.fromFile(destFile)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Remove arquivos temporários criados em sessões externas efêmeras (ex: WhatsApp)
     * para não deixar nenhum rastro no armazenamento do dispositivo.
     */
    suspend fun cleanupExternalTempFiles() = withContext(Dispatchers.IO) {
        runCatching {
            val ephemeralDir = File(context.filesDir, EXTERNAL_EPHEMERAL_DIR)
            if (ephemeralDir.exists()) {
                ephemeralDir.listFiles()?.forEach { file ->
                    runCatching { file.delete() }
                }
            }
        }
    }

    suspend fun openAndRegisterDocument(
        uri: Uri,
        password: String? = null,
        saveToHistory: Boolean = true
    ): Pair<PdfOpenResult, PdfDocumentEntity?> = withContext(Dispatchers.IO) {
        val initialMetadata = extractFileMetadata(uri)

        if (!saveToHistory) {
            // Sessão externa efêmera (ex: WhatsApp): não persiste permissão, não grava no Room
            // e abre diretamente a URI recebida (usando cópia efêmera só se o provedor for stream-only)
            var usableUri = uri
            var result = pdfEngine.openDocument(usableUri, password)
            if (result is PdfOpenResult.Error &&
                uri.scheme.equals("content", ignoreCase = true) &&
                (result.type == PdfErrorType.FILE_NOT_FOUND || result.type == PdfErrorType.CORRUPTED_OR_INVALID)
            ) {
                val ephemeralUri = copyToPrivateCache(
                    uri = uri,
                    originalName = initialMetadata.first,
                    targetDirName = EXTERNAL_EPHEMERAL_DIR
                )
                if (ephemeralUri != null) {
                    usableUri = ephemeralUri
                    result = pdfEngine.openDocument(usableUri, password)
                }
            }

            if (result is PdfOpenResult.Success) {
                val finalMetadata = if (usableUri != uri) extractFileMetadata(usableUri) else initialMetadata
                val displayName = finalMetadata.first.ifBlank { initialMetadata.first }
                val sizeBytes = if (finalMetadata.second > 0L) finalMetadata.second else initialMetadata.second
                val ephemeralEntity = PdfDocumentEntity(
                    uriString = usableUri.toString(),
                    displayName = displayName,
                    sizeBytes = sizeBytes,
                    pageCount = result.pageCount,
                    lastOpenedAt = System.currentTimeMillis(),
                    lastReadPage = 0,
                    lastZoomScale = 1f,
                    isFavorite = false,
                    hasLostPermission = false
                )
                return@withContext Pair(result, ephemeralEntity)
            }
            return@withContext Pair(result, null)
        }

        val isPersisted = persistUriPermissionIfPossible(uri)

        // Se o provedor não permitir permissão persistente (ex: gerenciador temporário),
        // copia imediatamente com buffer de 64 KB para filesDir/recent_pdfs/ e salva URI file:// no Room
        val usableUri = if (!isPersisted && uri.scheme.equals("content", ignoreCase = true)) {
            copyToPrivateCache(uri, initialMetadata.first) ?: uri
        } else {
            uri
        }

        val result = pdfEngine.openDocument(usableUri, password)

        if (result is PdfOpenResult.Success) {
            val usableUriStr = usableUri.toString()
            val originalUriStr = uri.toString()
            val existing = dao.getDocumentByUri(usableUriStr)
                ?: if (usableUriStr != originalUriStr) dao.getDocumentByUri(originalUriStr) else null
            val finalMetadata = if (usableUri != uri) extractFileMetadata(usableUri) else initialMetadata
            val displayName = finalMetadata.first.ifBlank { initialMetadata.first }
            val sizeBytes = if (finalMetadata.second > 0L) finalMetadata.second else initialMetadata.second

            val entity = PdfDocumentEntity(
                uriString = usableUriStr,
                displayName = displayName,
                sizeBytes = sizeBytes,
                pageCount = result.pageCount,
                lastOpenedAt = System.currentTimeMillis(),
                lastReadPage = existing?.lastReadPage?.coerceIn(0, result.pageCount - 1) ?: 0,
                lastZoomScale = existing?.lastZoomScale ?: 1f,
                isFavorite = existing?.isFavorite ?: false,
                hasLostPermission = false
            )
            dao.upsertDocument(entity)
            if (usableUriStr != originalUriStr) {
                dao.removeFromHistory(originalUriStr)
            }
            return@withContext Pair(result, entity)
        } else if (result is PdfOpenResult.Error &&
            (result.type == PdfErrorType.PERMISSION_DENIED || result.type == PdfErrorType.FILE_NOT_FOUND)
        ) {
            dao.updatePermissionStatus(uri.toString(), hasLostPermission = true)
        }
        Pair(result, null)
    }

    private suspend fun migrateRelinkedDocumentMetadata(oldUriString: String, newUri: Uri) {
        val oldDoc = dao.getDocumentByUri(oldUriString) ?: return
        val newUriString = newUri.toString()
        val existingNew = dao.getDocumentByUri(newUriString)
        val metadata = extractFileMetadata(newUri)

        dao.upsertDocument(
            PdfDocumentEntity(
                uriString = newUriString,
                displayName = metadata.first.ifBlank { oldDoc.displayName },
                sizeBytes = if (metadata.second > 0L) metadata.second else oldDoc.sizeBytes,
                pageCount = existingNew?.pageCount?.takeIf { it > 0 } ?: oldDoc.pageCount,
                lastOpenedAt = System.currentTimeMillis(),
                lastReadPage = existingNew?.lastReadPage?.takeIf { it > 0 } ?: oldDoc.lastReadPage,
                lastZoomScale = existingNew?.lastZoomScale ?: oldDoc.lastZoomScale,
                isFavorite = (existingNew?.isFavorite == true) || oldDoc.isFavorite,
                hasLostPermission = false
            )
        )
        dao.removeFromHistory(oldUriString)
    }

    suspend fun importSampleContract(): PdfDocumentEntity = withContext(Dispatchers.IO) {
        val sampleFile = SamplePdfGenerator.createSampleContractPdf(context)
        val stableDir = File(context.filesDir, "samples").apply { mkdirs() }
        val stableFile = File(stableDir, "Contrato_Servicos_Horus.pdf")
        sampleFile.copyTo(stableFile, overwrite = true)

        val uri = InternalPdfStorage.toStableFileProviderUri(context, stableFile)
        val existing = dao.getDocumentByUri(uri.toString())
        val entity = PdfDocumentEntity(
            uriString = uri.toString(),
            displayName = "Contrato_Servicos_Horus.pdf",
            sizeBytes = stableFile.length(),
            pageCount = 3,
            lastOpenedAt = System.currentTimeMillis(),
            lastReadPage = existing?.lastReadPage ?: 0,
            lastZoomScale = existing?.lastZoomScale ?: 1f,
            isFavorite = existing?.isFavorite ?: false,
            hasLostPermission = false
        )
        dao.upsertDocument(entity)
        entity
    }

    /**
     * Importa todos os arquivos PDF de uma pasta autorizada pelo usuário via SAF
     * (ACTION_OPEN_DOCUMENT_TREE), mantendo acesso persistente de leitura e escrita
     * sem exigir permissões amplas de armazenamento.
     */
    suspend fun importPdfsFromFolderTree(treeUri: Uri): Int = withContext(Dispatchers.IO) {
        persistUriPermissionIfPossible(treeUri)
        val rootDir = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext 0
        var importedCount = 0
        val now = System.currentTimeMillis()

        for (child in rootDir.listFiles()) {
            if (!child.isFile) continue
            val name = child.name ?: continue
            val isPdf = child.type.equals("application/pdf", ignoreCase = true) ||
                name.endsWith(".pdf", ignoreCase = true)
            if (!isPdf) continue

            val childUri = child.uri
            val existing = dao.getDocumentByUri(childUri.toString())
            val entity = PdfDocumentEntity(
                uriString = childUri.toString(),
                displayName = name,
                sizeBytes = child.length().coerceAtLeast(0L),
                pageCount = existing?.pageCount ?: 0,
                lastOpenedAt = existing?.lastOpenedAt ?: (now - importedCount),
                lastReadPage = existing?.lastReadPage ?: 0,
                lastZoomScale = existing?.lastZoomScale ?: 1f,
                isFavorite = existing?.isFavorite ?: false
            )
            dao.upsertDocument(entity)
            importedCount++
        }
        importedCount
    }

    suspend fun getSavedProgress(uriString: String): PdfDocumentEntity? = withContext(Dispatchers.IO) {
        dao.getDocumentByUri(uriString)
    }

    suspend fun saveReadingProgress(uriString: String, pageIndex: Int, zoomScale: Float) = withContext(Dispatchers.IO) {
        dao.updateReadingProgress(
            uriString = uriString,
            page = pageIndex,
            zoom = zoomScale.coerceIn(1f, 4f),
            timestamp = System.currentTimeMillis()
        )
    }

    suspend fun toggleFavorite(uriString: String, currentFavorite: Boolean) {
        dao.updateFavorite(uriString, !currentFavorite)
    }

    suspend fun removeFromRecents(uriString: String) {
        dao.removeFromHistory(uriString)
    }

    suspend fun removeFromHistory(uriString: String) {
        dao.removeFromHistory(uriString)
    }

    suspend fun clearLibraryHistory() {
        dao.clearAll()
    }

    suspend fun loadThumbnail(uri: Uri): Bitmap? = pdfEngine.renderThumbnail(uri)

    suspend fun preloadSearchText(uri: Uri) {
        textSearcher.preloadNativeText(uri)
    }

    fun searchTextFlow(
        uri: Uri,
        query: String,
        caseSensitive: Boolean,
        includeImageOcr: Boolean = false,
        startPageIndex: Int = 0
    ): Flow<SearchProgressEvent> = textSearcher.searchInPdfFlow(
        uri = uri,
        query = query,
        caseSensitive = caseSensitive,
        includeImageOcr = includeImageOcr,
        startPageIndex = startPageIndex
    )

    suspend fun searchText(
        uri: Uri,
        query: String,
        caseSensitive: Boolean,
        includeImageOcr: Boolean = false,
        onOcrProgress: ((currentPage: Int, totalPages: Int) -> Unit)? = null
    ): PdfSearchSummary = textSearcher.searchInPdf(
        uri = uri,
        query = query,
        caseSensitive = caseSensitive,
        includeImageOcr = includeImageOcr,
        onOcrProgress = onOcrProgress
    )

    fun inspectCapabilities(uri: Uri): DocumentCapabilities =
        safManager.inspectCapabilities(uri)

    suspend fun prepareOriginalForSharing(sourceUri: Uri, displayName: String): Uri =
        documentOperations.prepareOriginalForSharing(sourceUri, displayName)

    suspend fun exportForSharing(
        sourceUri: Uri,
        suggestedFileName: String,
        options: PdfExportOptions
    ): Uri = documentOperations.exportForSharing(sourceUri, suggestedFileName, options)

    suspend fun exportToUri(
        sourceUri: Uri,
        destinationUri: Uri,
        options: PdfExportOptions
    ) = documentOperations.exportToUri(sourceUri, destinationUri, options)

    suspend fun saveInPlace(
        sourceUri: Uri,
        options: PdfExportOptions
    ): SaveOutcome = documentOperations.saveInPlace(sourceUri, options)

    suspend fun preparePrintFile(
        sourceUri: Uri,
        options: PdfExportOptions
    ): File = documentOperations.preparePrintFile(sourceUri, options)

    suspend fun renameDocument(doc: PdfDocumentEntity, newName: String): SafOperationResult {
        val result = safManager.renameDocument(Uri.parse(doc.uriString), newName)
        if (result is SafOperationResult.Success) {
            val updatedUri = result.newUri?.toString() ?: doc.uriString
            val updatedName = result.newDisplayName ?: doc.displayName
            if (updatedUri != doc.uriString) {
                dao.removeFromHistory(doc.uriString)
            }
            dao.upsertDocument(doc.copy(uriString = updatedUri, displayName = updatedName))
        }
        return result
    }

    suspend fun deleteDocumentFromStorage(doc: PdfDocumentEntity): SafOperationResult {
        val result = safManager.deleteDocument(Uri.parse(doc.uriString))
        if (result is SafOperationResult.Success) {
            dao.removeFromHistory(doc.uriString)
        }
        return result
    }

    suspend fun copyDocumentToUri(sourceUri: Uri, destinationUri: Uri): SafOperationResult =
        safManager.copyDocumentToUri(sourceUri, destinationUri)

    suspend fun moveDocumentToUri(doc: PdfDocumentEntity, destinationUri: Uri): SafOperationResult {
        val result = safManager.moveDocumentToUri(Uri.parse(doc.uriString), destinationUri)
        if (result is SafOperationResult.Success && result.newUri != null) {
            val newMeta = extractFileMetadata(result.newUri)
            dao.removeFromHistory(doc.uriString)
            dao.upsertDocument(
                doc.copy(
                    uriString = result.newUri.toString(),
                    displayName = newMeta.first,
                    sizeBytes = if (newMeta.second > 0) newMeta.second else doc.sizeBytes,
                    lastOpenedAt = System.currentTimeMillis()
                )
            )
        }
        return result
    }

    suspend fun exportSignedPdf(
        destinationUri: Uri,
        annotationsByPage: Map<Int, PageAnnotations>
    ) {
        pdfEngine.exportToUri(destinationUri, annotationsByPage)
    }

    suspend fun exportSignedPdfForSharing(
        suggestedFileName: String,
        annotationsByPage: Map<Int, PageAnnotations>
    ): Uri = pdfEngine.exportForSharing(suggestedFileName, annotationsByPage)

    suspend fun loadSavedSignatures(): List<SavedSignature> = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "signatures").apply { mkdirs() }
        val files = dir.listFiles { f -> f.extension.equals("png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()

        files.take(6).mapNotNull { file ->
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return@mapNotNull null
            SavedSignature(
                id = file.nameWithoutExtension,
                bitmap = bitmap,
                fileName = file.name
            )
        }
    }

    suspend fun saveSignature(bitmap: Bitmap): SavedSignature = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "signatures").apply { mkdirs() }
        val id = UUID.randomUUID().toString()
        val fileName = "sig_$id.png"
        val outFile = File(dir, fileName)
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        val all = dir.listFiles { f -> f.extension.equals("png", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
        all.drop(6).forEach { it.delete() }
        SavedSignature(id = id, bitmap = bitmap, fileName = fileName)
    }

    suspend fun deleteSavedSignature(fileName: String) = withContext(Dispatchers.IO) {
        val file = File(File(context.filesDir, "signatures"), fileName)
        if (file.exists()) file.delete()
    }

    private suspend fun extractFileMetadata(uri: Uri): Pair<String, Long> = withContext(Dispatchers.IO) {
        InternalPdfStorage.resolveOwnedInternalFile(context, uri)?.let { internalFile ->
            if (internalFile.exists()) {
                return@withContext Pair(internalFile.name, internalFile.length())
            }
        }
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) }
            if (file != null && file.exists()) {
                return@withContext Pair(file.name, file.length())
            }
        }

        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "Documento.pdf"
        var size = 0L

        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        } catch (_: Exception) {
        }
        Pair(name, size)
    }

    companion object {
        private const val PRIVATE_COPY_BUFFER_BYTES = 64 * 1024
        private const val EXTERNAL_EPHEMERAL_DIR = "external_ephemeral"

        @SuppressLint("StaticFieldLeak")
        @Volatile
        private var INSTANCE: DocumentRepository? = null

        fun getInstance(context: Context): DocumentRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: run {
                    val appContext = context.applicationContext
                    val db = AppDatabase.getInstance(appContext)
                    DocumentRepository(
                        context = appContext,
                        dao = db.documentDao(),
                        pdfEngine = PdfEngine(appContext),
                        textSearcher = PdfTextSearcher(appContext)
                    ).also { INSTANCE = it }
                }
            }
        }
    }
}
