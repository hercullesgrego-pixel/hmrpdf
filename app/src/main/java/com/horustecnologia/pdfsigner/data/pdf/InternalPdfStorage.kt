/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.pdf

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Gerencia cópias privadas e estáveis de PDFs importados de origens temporárias
 * (WhatsApp, Telegram, e-mail, Compartilhar ou provedores SAF sem persistência),
 * utilizando URIs estáveis via FileProvider sob filesDir/imports.
 */
object InternalPdfStorage {

    private const val IMPORTS_DIR_NAME = "imports"
    private const val SAMPLES_DIR_NAME = "samples"
    private const val IMPORTED_PATH_SEGMENT = "imported_pdfs"
    private const val SAMPLE_PATH_SEGMENT = "sample_pdfs"
    private const val STREAM_BUFFER_BYTES = 64 * 1024
    private const val MAX_DISPLAY_NAME_LENGTH = 110
    private const val PDF_HEADER_SCAN_BYTES = 1024

    fun fileProviderAuthority(context: Context): String = "${context.packageName}.fileprovider"

    fun getImportsRootDir(context: Context): File =
        File(context.filesDir, IMPORTS_DIR_NAME).apply { mkdirs() }

    fun toStableFileProviderUri(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, fileProviderAuthority(context), file)

    /**
     * Verifica se o URI pertence ao armazenamento privado do próprio aplicativo
     * (via FileProvider interno ou file:// confinado em filesDir).
     */
    fun isInternalAppUri(context: Context, uri: Uri): Boolean =
        resolveOwnedInternalFile(context, uri) != null

    /**
     * Resolve URIs pertencentes ao próprio app (nosso FileProvider ou file:// dentro de filesDir)
     * para o File subjacente, garantindo confinamento estrito por canonicalPath.
     */
    fun resolveOwnedInternalFile(context: Context, uri: Uri): File? {
        return when (uri.scheme?.lowercase()) {
            "file" -> {
                val path = uri.path ?: return null
                val candidate = File(path)
                if (isStrictlyInside(candidate, context.filesDir)) candidate else null
            }
            "content" -> {
                if (uri.authority != fileProviderAuthority(context)) return null
                val segments = uri.pathSegments
                if (segments.size < 2) return null

                val baseDir = when (segments.first()) {
                    IMPORTED_PATH_SEGMENT -> File(context.filesDir, IMPORTS_DIR_NAME)
                    SAMPLE_PATH_SEGMENT -> File(context.filesDir, SAMPLES_DIR_NAME)
                    else -> return null
                }

                val relativePath = segments.drop(1).joinToString(File.separator)
                if (relativePath.isBlank()) return null

                val candidate = File(baseDir, relativePath)
                if (isStrictlyInside(candidate, baseDir)) candidate else null
            }
            else -> null
        }
    }

    /**
     * Copia um PDF de origem temporária ou externa para filesDir/imports/<sha256>/<nome>.pdf
     * e retorna um URI estável de FileProvider. Reutiliza cópias idênticas (mesmo SHA-256)
     * para evitar duplicação em disco e preservar progresso de leitura/favoritos.
     */
    suspend fun importPdfToPrivateStorage(
        context: Context,
        sourceUri: Uri,
        preferredDisplayName: String? = null
    ): Uri = withContext(Dispatchers.IO) {
        val scheme = sourceUri.scheme?.lowercase()
        if (scheme != "content" && scheme != "file") {
            throw SecurityException("Esquema de URI não suportado para importação de PDF.")
        }

        // Se já for um arquivo privado estável do próprio app e existir em disco, não duplica
        resolveOwnedInternalFile(context, sourceUri)?.let { existingInternal ->
            if (existingInternal.exists() && existingInternal.isFile && existingInternal.canRead()) {
                return@withContext if (sourceUri.scheme == "content") {
                    sourceUri
                } else {
                    toStableFileProviderUri(context, existingInternal)
                }
            }
        }

        val importsRoot = getImportsRootDir(context)
        val safeName = buildSafePdfFileName(
            preferredDisplayName ?: queryDisplayName(context, sourceUri)
        )
        val tempFile = File(importsRoot, ".tmp_${UUID.randomUUID()}.pdf")
        if (!isStrictlyInside(tempFile, importsRoot)) {
            throw SecurityException("Caminho temporário fora do diretório privado de importação.")
        }

        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L

            openReadableStream(context, sourceUri).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(STREAM_BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        totalBytes += read
                    }
                    output.flush()
                }
            }

            if (totalBytes < 5L || !hasPdfMagicHeader(tempFile)) {
                throw IOException("O arquivo recebido não é um documento PDF válido.")
            }

            val hashFolderName = digest.digest()
                .take(8)
                .joinToString("") { byte -> "%02x".format(byte) }

            val targetDir = File(importsRoot, hashFolderName)
            if (!isStrictlyInside(targetDir, importsRoot)) {
                throw SecurityException("Diretório de destino inválido.")
            }
            targetDir.mkdirs()

            // Reaproveita cópia idêntica já existente (evita duplicação quando o mesmo anexo é reaberto)
            val existingSameHash = targetDir.listFiles { file ->
                file.isFile && file.name.endsWith(".pdf", ignoreCase = true) && file.length() > 0L
            }?.firstOrNull()

            if (existingSameHash != null && isStrictlyInside(existingSameHash, importsRoot)) {
                tempFile.delete()
                return@withContext toStableFileProviderUri(context, existingSameHash)
            }

            val finalFile = File(targetDir, safeName)
            if (!isStrictlyInside(finalFile, targetDir)) {
                throw SecurityException("Nome de arquivo inválido após sanitização.")
            }

            if (!tempFile.renameTo(finalFile)) {
                FileInputStream(tempFile).use { input ->
                    FileOutputStream(finalFile, false).use { output ->
                        PdfDocumentOperations.copyStreamBuffered(input, output)
                    }
                }
                tempFile.delete()
            }

            toStableFileProviderUri(context, finalFile)
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    private fun openReadableStream(context: Context, uri: Uri): InputStream {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: throw IOException("Caminho de arquivo inválido.")
            return FileInputStream(File(path))
        }
        return context.contentResolver.openInputStream(uri)
            ?: throw IOException("Não foi possível ler o arquivo de origem.")
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme.equals("file", ignoreCase = true)) {
            return uri.path?.let { File(it).name }
        }
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && !cursor.isNull(idx)) {
                        return cursor.getString(idx)
                    }
                }
            }
        } catch (_: Exception) {
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    internal fun buildSafePdfFileName(rawName: String?): String {
        val base = (rawName ?: "")
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .replace("..", "_")
            .replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_")
            .trim()
            .trimStart('.')

        val cleaned = base.ifBlank { "Documento_Importado.pdf" }
        val withoutExt = cleaned.removeSuffix(".pdf").removeSuffix(".PDF").trim().ifBlank {
            "Documento_Importado"
        }
        val truncated = withoutExt.take(MAX_DISPLAY_NAME_LENGTH)
        return "$truncated.pdf"
    }

    internal fun hasPdfMagicHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 5L) return false
        val scanLen = minOf(file.length().toInt(), PDF_HEADER_SCAN_BYTES)
        val header = ByteArray(scanLen)
        FileInputStream(file).use { fis ->
            val read = fis.read(header)
            if (read < 5) return false
            val text = String(header, 0, read, Charsets.ISO_8859_1)
            return text.contains("%PDF-")
        }
    }

    private fun isStrictlyInside(candidate: File, baseDir: File): Boolean {
        val baseCanonical = runCatching { baseDir.canonicalPath }.getOrNull() ?: return false
        val candidateCanonical = runCatching { candidate.canonicalPath }.getOrNull() ?: return false
        return candidateCanonical.startsWith(baseCanonical + File.separator)
    }
}
