/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.pdf

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.pdfsigner.model.DrawingStroke
import com.example.pdfsigner.model.PageAnnotations
import com.example.pdfsigner.model.StrokeKind
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.Arrays
import java.util.UUID
import kotlin.math.max

data class PdfExportOptions(
    val annotationsByPage: Map<Int, PageAnnotations> = emptyMap(),
    val pageRotations: Map<Int, Int> = emptyMap(),
    val selectedPageIndices: List<Int>? = null,
    val userPassword: CharArray? = null
) {
    fun hasVisualChanges(): Boolean {
        val hasAnnotations = annotationsByPage.values.any { !it.isEmpty }
        val hasRotations = pageRotations.values.any { (it % 360) != 0 }
        val hasSelection = selectedPageIndices != null
        val hasPassword = userPassword != null && userPassword.isNotEmpty()
        return hasAnnotations || hasRotations || hasSelection || hasPassword
    }
}

sealed class SaveOutcome {
    data class SavedInPlace(val message: String) : SaveOutcome()
    data class ReadOnlyFallbackRequired(val reason: String) : SaveOutcome()
    data class Error(val message: String) : SaveOutcome()
}

class PdfDocumentOperations(
    private val context: Context,
    private val safManager: SafDocumentManager = SafDocumentManager(context)
) {

    /**
     * Compartilha o arquivo original utilizando cópia em streaming (buffer de 16 KB)
     * para URI segura de FileProvider, evitando OOM em PDFs grandes e nunca expondo
     * caminhos privados diretamente.
     */
    suspend fun prepareOriginalForSharing(
        sourceUri: Uri,
        displayName: String
    ): Uri = withContext(Dispatchers.IO) {
        val shareDir = File(context.cacheDir, "shared").apply { mkdirs() }
        val safeName = ensurePdfExtension(sanitizeFileName(displayName))
        val targetFile = resolveUniqueFile(shareDir, safeName)

        try {
            openSourceInputStream(sourceUri).use { input ->
                FileOutputStream(targetFile).use { output ->
                    copyStreamBuffered(input, output)
                }
            }
            if (!hasPdfMagicHeader(targetFile)) {
                throw IOException("O arquivo selecionado não possui assinatura PDF válida.")
            }
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
        } catch (e: Exception) {
            targetFile.delete()
            throw e
        }
    }

    /**
     * Gera uma cópia modificada (anotações vetoriais, assinaturas, páginas selecionadas,
     * rotação e/ou proteção por senha AES-128), verifica a integridade e retorna URI segura
     * para o Android Sharesheet.
     */
    suspend fun exportForSharing(
        sourceUri: Uri,
        suggestedFileName: String,
        options: PdfExportOptions
    ): Uri = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exported").apply { mkdirs() }
        val safeName = ensurePdfExtension(sanitizeFileName(suggestedFileName))
        val targetFile = resolveUniqueFile(exportDir, safeName)

        try {
            buildVerifiedPdfToFile(sourceUri, targetFile, options)
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            )
        } catch (e: Exception) {
            targetFile.delete()
            throw e
        }
    }

    /**
     * Exporta um PDF (com alterações preservando texto pesquisável e conteúdo original)
     * para uma URI de destino obtida via ACTION_CREATE_DOCUMENT ou arquivo local.
     * Utiliza arquivo temporário de staging + verificação de integridade antes de gravar no destino.
     */
    suspend fun exportToUri(
        sourceUri: Uri,
        destinationUri: Uri,
        options: PdfExportOptions
    ) = withContext(Dispatchers.IO) {
        val stagingFile = createStagingFile("export")
        try {
            buildVerifiedPdfToFile(sourceUri, stagingFile, options)
            writeVerifiedStagingToUri(stagingFile, destinationUri)
        } finally {
            stagingFile.delete()
        }
    }

    /**
     * SALVAR no próprio documento quando o provedor permitir escrita.
     * Caso seja somente leitura, retorna ReadOnlyFallbackRequired para que a UI ofereça "Salvar como".
     * Se ocorrer erro durante geração ou gravação, o arquivo original permanece intacto.
     */
    suspend fun saveInPlace(
        sourceUri: Uri,
        options: PdfExportOptions
    ): SaveOutcome = withContext(Dispatchers.IO) {
        val caps = safManager.inspectCapabilities(sourceUri)
        if (!caps.canWrite) {
            return@withContext SaveOutcome.ReadOnlyFallbackRequired(
                "Este documento é somente leitura. Selecione um local para salvar uma cópia."
            )
        }

        val stagingFile = createStagingFile("save_inplace")
        try {
            buildVerifiedPdfToFile(sourceUri, stagingFile, options)

            val localTargetFile = InternalPdfStorage.resolveOwnedInternalFile(context, sourceUri)
                ?: if (sourceUri.scheme == "file") sourceUri.path?.let { File(it) } else null

            if (localTargetFile != null) {
                val backupFile = File(localTargetFile.parentFile, ".${localTargetFile.name}.bak_${UUID.randomUUID()}")
                try {
                    if (localTargetFile.exists()) {
                        FileInputStream(localTargetFile).use { inp ->
                            FileOutputStream(backupFile).use { out -> copyStreamBuffered(inp, out) }
                        }
                    }
                    FileInputStream(stagingFile).use { inp ->
                        FileOutputStream(localTargetFile, false).use { out -> copyStreamBuffered(inp, out) }
                    }
                    backupFile.delete()
                } catch (writeErr: Exception) {
                    if (backupFile.exists()) {
                        runCatching {
                            FileInputStream(backupFile).use { inp ->
                                FileOutputStream(localTargetFile, false).use { out -> copyStreamBuffered(inp, out) }
                            }
                        }
                        backupFile.delete()
                    }
                    return@withContext SaveOutcome.Error(
                        "Falha ao gravar alterações. O arquivo original foi preservado."
                    )
                }
            } else {
                try {
                    writeVerifiedStagingToUri(stagingFile, sourceUri)
                } catch (sec: SecurityException) {
                    return@withContext SaveOutcome.ReadOnlyFallbackRequired(
                        "O provedor não permitiu sobrescrever o arquivo original. Salve uma cópia."
                    )
                } catch (e: Exception) {
                    return@withContext SaveOutcome.Error(
                        "Erro ao gravar alterações: ${e.localizedMessage ?: "tente Salvar como."}"
                    )
                }
            }

            SaveOutcome.SavedInPlace("Alterações salvas com sucesso no documento.")
        } catch (e: Exception) {
            SaveOutcome.Error(
                "Não foi possível salvar: ${e.localizedMessage ?: "o arquivo original não foi alterado."}"
            )
        } finally {
            stagingFile.delete()
        }
    }

    /**
     * Gera um arquivo temporário verificado para impressão via Android Print Framework.
     */
    suspend fun preparePrintFile(
        sourceUri: Uri,
        options: PdfExportOptions
    ): File = withContext(Dispatchers.IO) {
        val printFile = createStagingFile("print")
        try {
            if (!options.hasVisualChanges()) {
                openSourceInputStream(sourceUri).use { input ->
                    FileOutputStream(printFile).use { output ->
                        copyStreamBuffered(input, output)
                    }
                }
                if (!hasPdfMagicHeader(printFile)) {
                    throw IOException("Documento PDF inválido para impressão.")
                }
            } else {
                buildVerifiedPdfToFile(sourceUri, printFile, options)
            }
            printFile
        } catch (e: Exception) {
            printFile.delete()
            throw e
        }
    }

    /**
     * Constrói o PDF de saída em vetor usando PDFBox-Android (sem rasterizar páginas originais),
     * preservando texto pesquisável, fontes, imagens e orientação, aplicando apenas anotações,
     * rotações, seleção de páginas e criptografia AES-128 solicitada, e verifica a integridade
     * antes de retornar.
     */
    internal fun buildVerifiedPdfToFile(
        sourceUri: Uri,
        destinationFile: File,
        options: PdfExportOptions
    ) {
        ensurePdfBoxInitialized(context)
        val tempInput = createStagingFile("src_in")
        val passwordCopy = options.userPassword?.copyOf()
        try {
            // 1. Copia a entrada via streaming (sem carregar todo o PDF na memória)
            openSourceInputStream(sourceUri).use { input ->
                FileOutputStream(tempInput).use { output ->
                    copyStreamBuffered(input, output)
                }
            }

            // Se não há modificações nem seleção nem senha, faz cópia fiel em streaming preservando 100% do arquivo
            if (!options.hasVisualChanges()) {
                FileInputStream(tempInput).use { input ->
                    FileOutputStream(destinationFile).use { output ->
                        copyStreamBuffered(input, output)
                    }
                }
                val expectedCount = countPagesSafely(tempInput)
                verifyPdfIntegrity(destinationFile, expectedCount, null)
                return
            }

            // 2. Carrega em modo temp-file-only para suportar documentos grandes com baixo uso de RAM
            val memorySetting = MemoryUsageSetting.setupTempFileOnly()
            var expectedPageCount = 0

            PDDocument.load(tempInput, memorySetting).use { sourceDoc ->
                val totalSourcePages = sourceDoc.numberOfPages
                if (totalSourcePages <= 0) {
                    throw IOException("O documento original não possui páginas válidas.")
                }

                val targetIndices = (options.selectedPageIndices ?: (0 until totalSourcePages).toList())
                    .filter { it in 0 until totalSourcePages }

                if (targetIndices.isEmpty()) {
                    throw IllegalArgumentException("Selecione ao menos uma página para exportar.")
                }

                // Aplica anotações vetoriais e rotação apenas nas páginas modificadas do documento fonte
                val touchedIndices = targetIndices.toSet()
                for (pageIndex in touchedIndices) {
                    val page = sourceDoc.getPage(pageIndex)
                    val extraRotation = options.pageRotations[pageIndex] ?: 0
                    if (extraRotation % 360 != 0) {
                        page.rotation = (page.rotation + extraRotation) % 360
                    }

                    val annotations = options.annotationsByPage[pageIndex]
                    if (annotations != null && !annotations.isEmpty) {
                        applyVectorAnnotationsToPage(sourceDoc, page, annotations)
                    }
                }

                expectedPageCount = targetIndices.size

                val isFullOriginalOrder =
                    targetIndices.size == totalSourcePages &&
                        targetIndices.indices.all { targetIndices[it] == it }

                if (isFullOriginalOrder) {
                    applyProtectionIfNeeded(sourceDoc, passwordCopy)
                    sourceDoc.save(destinationFile)
                } else {
                    PDDocument(MemoryUsageSetting.setupTempFileOnly()).use { subsetDoc ->
                        for (idx in targetIndices) {
                            val srcPage = sourceDoc.getPage(idx)
                            val imported = subsetDoc.importPage(srcPage)
                            imported.rotation = srcPage.rotation
                        }
                        applyProtectionIfNeeded(subsetDoc, passwordCopy)
                        subsetDoc.save(destinationFile)
                    }
                }
            }

            // 3. Verificação obrigatória de integridade antes de reportar sucesso
            val verifyPassword = passwordCopy?.let { String(it) }
            verifyPdfIntegrity(destinationFile, expectedPageCount, verifyPassword)
        } finally {
            tempInput.delete()
            if (passwordCopy != null) {
                Arrays.fill(passwordCopy, '\u0000')
            }
            if (options.userPassword != null) {
                Arrays.fill(options.userPassword, '\u0000')
            }
        }
    }

    private fun applyProtectionIfNeeded(document: PDDocument, passwordChars: CharArray?) {
        if (passwordChars == null || passwordChars.isEmpty()) return
        val passwordString = String(passwordChars)
        val accessPermission = AccessPermission().apply {
            setCanPrint(true)
            setCanExtractContent(true)
            setCanModify(false)
        }
        val policy = StandardProtectionPolicy(passwordString, passwordString, accessPermission).apply {
            encryptionKeyLength = 128
            permissions = accessPermission
        }
        document.protect(policy)
    }

    private fun applyVectorAnnotationsToPage(
        document: PDDocument,
        page: PDPage,
        annotations: PageAnnotations
    ) {
        val mediaBox = page.cropBox ?: page.mediaBox
        val pageWidth = max(1f, mediaBox.width)
        val pageHeight = max(1f, mediaBox.height)
        val originX = mediaBox.lowerLeftX
        val originY = mediaBox.lowerLeftY

        PDPageContentStream(
            document,
            page,
            PDPageContentStream.AppendMode.APPEND,
            true,
            true
        ).use { stream ->
            // 1. Traços vetoriais (Caneta, Marca-texto translúcido, Sublinhado, Tachado)
            for (stroke in annotations.strokes) {
                drawVectorStroke(stream, stroke, originX, originY, pageWidth, pageHeight)
            }

            // 2. Assinaturas visuais em PNG lossless sem rasterizar o restante da página
            for (sig in annotations.signatures) {
                val pdImage = LosslessFactory.createFromImage(document, sig.bitmap)
                val w = sig.widthFraction * pageWidth
                val h = sig.heightFraction * pageHeight
                val x = originX + sig.xFraction * pageWidth
                val y = originY + pageHeight - (sig.yFraction * pageHeight) - h
                stream.drawImage(pdImage, x, y, w, h)
            }

            // 3. Textos e preenchimento de formulário em vetor pesquisável
            for (txt in annotations.texts) {
                val font = if (txt.isBold) PDType1Font.HELVETICA_BOLD else PDType1Font.HELVETICA
                val fontSize = txt.fontSizePt.coerceIn(6f, 72f)
                val r = Color.red(txt.colorArgb) / 255f
                val g = Color.green(txt.colorArgb) / 255f
                val b = Color.blue(txt.colorArgb) / 255f

                stream.saveGraphicsState()
                stream.setNonStrokingColor(r, g, b)
                val startX = originX + txt.xFraction * pageWidth
                val lineHeight = fontSize * 1.2f
                var currentY = originY + pageHeight - (txt.yFraction * pageHeight) - fontSize

                for (rawLine in txt.text.split("\n")) {
                    val safeLine = sanitizeWinAnsiText(rawLine)
                    if (safeLine.isNotEmpty()) {
                        stream.beginText()
                        stream.setFont(font, fontSize)
                        stream.newLineAtOffset(startX, currentY)
                        stream.showText(safeLine)
                        stream.endText()
                    }
                    currentY -= lineHeight
                }
                stream.restoreGraphicsState()
            }

            // 4. Notas adesivas e comentários (marcador visual discreto + anotação PDF nativa)
            for (note in annotations.notes) {
                val badgeSize = 14f
                val nx = originX + note.xFraction * pageWidth
                val ny = originY + pageHeight - (note.yFraction * pageHeight) - badgeSize
                val r = Color.red(note.colorArgb) / 255f
                val g = Color.green(note.colorArgb) / 255f
                val b = Color.blue(note.colorArgb) / 255f

                stream.saveGraphicsState()
                stream.setNonStrokingColor(r, g, b)
                stream.addRect(nx, ny, badgeSize, badgeSize)
                stream.fill()
                stream.setStrokingColor(60f / 255f, 60f / 255f, 60f / 255f)
                stream.setLineWidth(0.8f)
                stream.addRect(nx, ny, badgeSize, badgeSize)
                stream.stroke()
                stream.restoreGraphicsState()

                val pdNote = PDAnnotationText().apply {
                    contents = note.content
                    titlePopup = note.author
                    name = if (note.isComment) PDAnnotationText.NAME_COMMENT else PDAnnotationText.NAME_NOTE
                    rectangle = PDRectangle(nx, ny, badgeSize, badgeSize)
                }
                page.annotations.add(pdNote)
            }
        }
    }

    private fun drawVectorStroke(
        stream: PDPageContentStream,
        stroke: DrawingStroke,
        originX: Float,
        originY: Float,
        pageWidth: Float,
        pageHeight: Float
    ) {
        if (stroke.points.isEmpty()) return
        val r = Color.red(stroke.colorArgb) / 255f
        val g = Color.green(stroke.colorArgb) / 255f
        val b = Color.blue(stroke.colorArgb) / 255f
        val alpha = Color.alpha(stroke.colorArgb) / 255f
        val lineWidth = max(1f, stroke.strokeWidthFraction * pageWidth)

        stream.saveGraphicsState()
        if (stroke.isHighlighter || stroke.kind == StrokeKind.HIGHLIGHTER || alpha < 0.99f) {
            val gs = PDExtendedGraphicsState().apply {
                strokingAlphaConstant = if (alpha < 0.99f) alpha else 0.35f
                nonStrokingAlphaConstant = if (alpha < 0.99f) alpha else 0.35f
            }
            stream.setGraphicsStateParameters(gs)
        }

        stream.setStrokingColor(r, g, b)
        stream.setLineWidth(lineWidth)
        stream.setLineCapStyle(1) // Round cap
        stream.setLineJoinStyle(1) // Round join

        val first = stroke.points.first()
        val startX = originX + first.x * pageWidth
        val startY = originY + pageHeight - (first.y * pageHeight)

        if (stroke.kind == StrokeKind.UNDERLINE || stroke.kind == StrokeKind.STRIKETHROUGH) {
            val last = stroke.points.last()
            val endX = originX + last.x * pageWidth
            stream.moveTo(startX, startY)
            stream.lineTo(endX, startY)
            stream.stroke()
        } else if (stroke.points.size == 1) {
            stream.moveTo(startX, startY)
            stream.lineTo(startX + 0.5f, startY)
            stream.stroke()
        } else {
            stream.moveTo(startX, startY)
            for (i in 1 until stroke.points.size) {
                val p = stroke.points[i]
                stream.lineTo(
                    originX + p.x * pageWidth,
                    originY + pageHeight - (p.y * pageHeight)
                )
            }
            stream.stroke()
        }

        stream.restoreGraphicsState()
    }

    /**
     * Verifica integridade estrutural do PDF gerado (assinatura %PDF-, tamanho > 0 e carregamento real).
     */
    fun verifyPdfIntegrity(
        pdfFile: File,
        expectedPageCount: Int,
        password: String? = null
    ) {
        if (!pdfFile.exists() || pdfFile.length() < 64L) {
            throw IOException("O arquivo PDF gerado está vazio ou incompleto.")
        }
        if (!hasPdfMagicHeader(pdfFile)) {
            throw IOException("Cabeçalho PDF inválido detectado na verificação de integridade.")
        }
        ensurePdfBoxInitialized(context)
        PDDocument.load(pdfFile, password ?: "", MemoryUsageSetting.setupTempFileOnly()).use { verifyDoc ->
            if (verifyDoc.numberOfPages != expectedPageCount) {
                throw IOException(
                    "Integridade comprometida: esperado $expectedPageCount página(s), encontrado ${verifyDoc.numberOfPages}."
                )
            }
        }
    }

    private fun countPagesSafely(pdfFile: File): Int {
        ensurePdfBoxInitialized(context)
        return PDDocument.load(pdfFile, MemoryUsageSetting.setupTempFileOnly()).use { it.numberOfPages }
    }

    private fun hasPdfMagicHeader(file: File): Boolean {
        if (!file.exists() || file.length() < 5) return false
        val header = ByteArray(5)
        FileInputStream(file).use { fis ->
            val read = fis.read(header)
            if (read < 5) return false
        }
        return String(header, Charsets.US_ASCII) == "%PDF-"
    }

    private fun openSourceInputStream(uri: Uri): InputStream {
        InternalPdfStorage.resolveOwnedInternalFile(context, uri)?.let { file ->
            return FileInputStream(file)
        }
        if (uri.scheme == "file") {
            val path = uri.path ?: throw IOException("Caminho de arquivo inválido.")
            return FileInputStream(File(path))
        }
        return context.contentResolver.openInputStream(uri)
            ?: throw IOException("Não foi possível ler o documento de origem.")
    }

    private fun writeVerifiedStagingToUri(stagingFile: File, destinationUri: Uri) {
        val localDest = InternalPdfStorage.resolveOwnedInternalFile(context, destinationUri)
            ?: if (destinationUri.scheme == "file") destinationUri.path?.let { File(it) } else null
        if (localDest != null) {
            localDest.parentFile?.mkdirs()
            FileInputStream(stagingFile).use { input ->
                FileOutputStream(localDest, false).use { output ->
                    copyStreamBuffered(input, output)
                }
            }
            return
        }

        val outStream = context.contentResolver.openOutputStream(destinationUri, "wt")
            ?: context.contentResolver.openOutputStream(destinationUri)
            ?: throw IOException("Não foi possível abrir o destino para gravação.")

        outStream.use { output ->
            FileInputStream(stagingFile).use { input ->
                copyStreamBuffered(input, output)
            }
        }
    }

    private fun createStagingFile(prefix: String): File {
        val dir = File(context.cacheDir, "staging").apply { mkdirs() }
        return File(dir, "${prefix}_${UUID.randomUUID()}.pdf")
    }

    companion object {
        private const val STREAM_BUFFER_BYTES = 16 * 1024

        @Volatile
        private var pdfBoxInitialized = false

        fun ensurePdfBoxInitialized(context: Context) {
            if (!pdfBoxInitialized) {
                synchronized(this) {
                    if (!pdfBoxInitialized) {
                        runCatching { PDFBoxResourceLoader.init(context.applicationContext) }
                        pdfBoxInitialized = true
                    }
                }
            }
        }

        fun copyStreamBuffered(input: InputStream, output: OutputStream) {
            val buffer = ByteArray(STREAM_BUFFER_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
            output.flush()
        }

        fun ensurePdfExtension(fileName: String): String {
            val trimmed = fileName.trim().ifBlank { "documento" }
            return if (trimmed.endsWith(".pdf", ignoreCase = true)) trimmed else "$trimmed.pdf"
        }

        fun sanitizeFileName(rawName: String): String {
            return rawName.trim()
                .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                .ifBlank { "documento.pdf" }
        }

        /**
         * Trata nomes duplicados gerando sufixo incremental (ex: arquivo (1).pdf) sem sobrescrever.
         */
        fun resolveUniqueFile(directory: File, desiredFileName: String): File {
            val clean = ensurePdfExtension(sanitizeFileName(desiredFileName))
            var candidate = File(directory, clean)
            if (!candidate.exists()) return candidate

            val base = clean.removeSuffix(".pdf").removeSuffix(".PDF")
            var index = 1
            while (candidate.exists()) {
                candidate = File(directory, "$base ($index).pdf")
                index++
            }
            return candidate
        }

        fun buildShareChooserIntent(
            shareUri: Uri,
            documentTitle: String,
            chooserTitle: String = "Compartilhar PDF"
        ): Intent {
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, documentTitle)
                clipData = ClipData.newRawUri(documentTitle, shareUri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            return Intent.createChooser(sendIntent, chooserTitle).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        fun parsePageSelection(input: String, totalPages: Int): List<Int> {
            if (totalPages <= 0) return emptyList()
            val result = LinkedHashSet<Int>()
            input.split(",", ";").forEach { rawToken ->
                val token = rawToken.trim()
                if (token.isEmpty()) return@forEach
                if (token.contains("-")) {
                    val parts = token.split("-")
                    if (parts.size == 2) {
                        val start = parts[0].trim().toIntOrNull()
                        val end = parts[1].trim().toIntOrNull()
                        if (start != null && end != null && start <= end) {
                            for (p in start..end) {
                                if (p in 1..totalPages) result.add(p - 1)
                            }
                        }
                    }
                } else {
                    val single = token.toIntOrNull()
                    if (single != null && single in 1..totalPages) {
                        result.add(single - 1)
                    }
                }
            }
            return result.toList()
        }

        private fun sanitizeWinAnsiText(text: String): String {
            val sb = StringBuilder(text.length)
            for (ch in text) {
                val code = ch.code
                if (code in 32..126 || code in 160..255) {
                    sb.append(ch)
                } else if (ch == '\t') {
                    sb.append("    ")
                } else {
                    sb.append(' ')
                }
            }
            return sb.toString()
        }
    }
}
