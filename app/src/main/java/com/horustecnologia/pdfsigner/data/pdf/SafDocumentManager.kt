/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.pdf

import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission

data class DocumentCapabilities(
    val canWrite: Boolean,
    val canRename: Boolean,
    val canDelete: Boolean,
    val isLocalFile: Boolean
)

sealed class SafOperationResult {
    data class Success(val newUri: Uri? = null, val newDisplayName: String? = null, val message: String) : SafOperationResult()
    data class Unsupported(val reason: String) : SafOperationResult()
    data class Error(val message: String) : SafOperationResult()
}

class SafDocumentManager(private val context: Context) {

    private fun resolveLocalWritableFile(uri: Uri): File? {
        InternalPdfStorage.resolveOwnedInternalFile(context, uri)?.let { return it }
        if (uri.scheme == "file") {
            return uri.path?.let { File(it) }
        }
        return null
    }

    fun inspectCapabilities(uri: Uri): DocumentCapabilities {
        val localFile = resolveLocalWritableFile(uri)
        if (localFile != null) {
            val exists = localFile.exists()
            val hasPosixWriteBit = if (exists && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching {
                    val perms = Files.getPosixFilePermissions(localFile.toPath())
                    perms.contains(PosixFilePermission.OWNER_WRITE) ||
                        perms.contains(PosixFilePermission.GROUP_WRITE) ||
                        perms.contains(PosixFilePermission.OTHERS_WRITE)
                }.getOrDefault(true)
            } else {
                true
            }
            val writable = exists && localFile.canWrite() && hasPosixWriteBit
            val parentWritable = exists && (localFile.parentFile?.canWrite() == true)
            return DocumentCapabilities(
                canWrite = writable,
                canRename = parentWritable,
                canDelete = parentWritable,
                isLocalFile = true
            )
        }

        var flags = 0
        var hasFlagsColumn = false
        try {
            context.contentResolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_FLAGS)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        flags = cursor.getInt(idx)
                        hasFlagsColumn = true
                    }
                }
            }
        } catch (_: Exception) {
        }

        if (hasFlagsColumn) {
            return DocumentCapabilities(
                canWrite = (flags and DocumentsContract.Document.FLAG_SUPPORTS_WRITE) != 0,
                canRename = (flags and DocumentsContract.Document.FLAG_SUPPORTS_RENAME) != 0,
                canDelete = (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE) != 0,
                isLocalFile = false
            )
        }

        val docFile = runCatching { DocumentFile.fromSingleUri(context, uri) }.getOrNull()
        return DocumentCapabilities(
            canWrite = docFile?.canWrite() == true,
            canRename = false,
            canDelete = false,
            isLocalFile = false
        )
    }

    suspend fun renameDocument(uri: Uri, requestedNewName: String): SafOperationResult = withContext(Dispatchers.IO) {
        val caps = inspectCapabilities(uri)
        if (!caps.canRename) {
            return@withContext SafOperationResult.Unsupported(
                "O provedor de armazenamento não oferece suporte para renomear este arquivo."
            )
        }

        val finalName = PdfDocumentOperations.ensurePdfExtension(
            PdfDocumentOperations.sanitizeFileName(requestedNewName)
        )

        try {
            val localFile = resolveLocalWritableFile(uri)
            if (localFile != null) {
                val parent = localFile.parentFile
                    ?: return@withContext SafOperationResult.Error("Diretório do arquivo indisponível.")
                val targetFile = PdfDocumentOperations.resolveUniqueFile(parent, finalName)
                if (localFile.renameTo(targetFile)) {
                    val newUri = if (uri.scheme == "content") {
                        InternalPdfStorage.toStableFileProviderUri(context, targetFile)
                    } else {
                        Uri.fromFile(targetFile)
                    }
                    SafOperationResult.Success(
                        newUri = newUri,
                        newDisplayName = targetFile.name,
                        message = "Arquivo renomeado para ${targetFile.name}."
                    )
                } else {
                    SafOperationResult.Error("Não foi possível renomear o arquivo.")
                }
            } else {
                val renamedUri = DocumentsContract.renameDocument(context.contentResolver, uri, finalName)
                if (renamedUri != null) {
                    SafOperationResult.Success(
                        newUri = renamedUri,
                        newDisplayName = finalName,
                        message = "Documento renomeado para $finalName."
                    )
                } else {
                    SafOperationResult.Unsupported("Este provedor não permitiu renomear o documento.")
                }
            }
        } catch (e: UnsupportedOperationException) {
            SafOperationResult.Unsupported("Renomeação não suportada por este provedor de arquivos.")
        } catch (e: SecurityException) {
            SafOperationResult.Unsupported("Sem permissão de escrita para renomear este arquivo.")
        } catch (e: Exception) {
            SafOperationResult.Error("Erro ao renomear: ${e.localizedMessage ?: "tente novamente."}")
        }
    }

    suspend fun deleteDocument(uri: Uri): SafOperationResult = withContext(Dispatchers.IO) {
        val caps = inspectCapabilities(uri)
        if (!caps.canDelete) {
            return@withContext SafOperationResult.Unsupported(
                "O provedor de armazenamento não permite excluir este arquivo diretamente."
            )
        }

        try {
            val localFile = resolveLocalWritableFile(uri)
            val deleted = if (localFile != null) {
                val parentDir = localFile.parentFile
                val removed = localFile.exists() && localFile.delete()
                // Limpa subpasta de hash vazia dentro de filesDir/imports
                if (removed && parentDir != null &&
                    parentDir.parentFile?.name == "imports" &&
                    parentDir.listFiles().isNullOrEmpty()
                ) {
                    parentDir.delete()
                }
                removed
            } else {
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            }
            if (deleted) {
                SafOperationResult.Success(message = "Documento excluído do armazenamento.")
            } else {
                SafOperationResult.Error("Não foi possível excluir o arquivo.")
            }
        } catch (e: UnsupportedOperationException) {
            SafOperationResult.Unsupported("Exclusão não suportada por este provedor.")
        } catch (e: SecurityException) {
            SafOperationResult.Unsupported("Sem permissão para excluir este documento.")
        } catch (e: Exception) {
            SafOperationResult.Error("Erro ao excluir: ${e.localizedMessage ?: "tente novamente."}")
        }
    }

    suspend fun copyDocumentToUri(sourceUri: Uri, destinationUri: Uri): SafOperationResult = withContext(Dispatchers.IO) {
        try {
            val localSource = resolveLocalWritableFile(sourceUri)
            val input = if (localSource != null) {
                FileInputStream(localSource)
            } else {
                context.contentResolver.openInputStream(sourceUri)
                    ?: throw IOException("Não foi possível ler o arquivo de origem.")
            }
            val localDest = resolveLocalWritableFile(destinationUri)
            val output = if (localDest != null) {
                FileOutputStream(localDest)
            } else {
                context.contentResolver.openOutputStream(destinationUri, "wt")
                    ?: context.contentResolver.openOutputStream(destinationUri)
                    ?: throw IOException("Não foi possível gravar no destino selecionado.")
            }
            input.use { inp ->
                output.use { out ->
                    PdfDocumentOperations.copyStreamBuffered(inp, out)
                }
            }
            SafOperationResult.Success(
                newUri = destinationUri,
                message = "Cópia salva com sucesso!"
            )
        } catch (e: Exception) {
            SafOperationResult.Error("Falha ao copiar arquivo: ${e.localizedMessage ?: "erro de E/S."}")
        }
    }

    /**
     * Move o documento copiando para o destino escolhido pelo usuário e removendo o original
     * SOMENTE se a cópia for bem-sucedida e o provedor de origem suportar exclusão.
     */
    suspend fun moveDocumentToUri(sourceUri: Uri, destinationUri: Uri): SafOperationResult = withContext(Dispatchers.IO) {
        val caps = inspectCapabilities(sourceUri)
        if (!caps.canDelete) {
            return@withContext SafOperationResult.Unsupported(
                "Este provedor não permite mover o arquivo original. Use 'Salvar cópia' ou 'Copiar'."
            )
        }

        val copyResult = copyDocumentToUri(sourceUri, destinationUri)
        if (copyResult !is SafOperationResult.Success) {
            return@withContext copyResult
        }

        val deleteResult = deleteDocument(sourceUri)
        if (deleteResult is SafOperationResult.Success) {
            SafOperationResult.Success(
                newUri = destinationUri,
                message = "Documento movido com sucesso!"
            )
        } else {
            SafOperationResult.Success(
                newUri = destinationUri,
                message = "Cópia criada no novo local, mas o provedor impediu a remoção do original."
            )
        }
    }
}
