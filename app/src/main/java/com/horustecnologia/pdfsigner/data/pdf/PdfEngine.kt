/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.util.Size
import androidx.core.content.FileProvider
import com.example.pdfsigner.model.DrawingStroke
import com.example.pdfsigner.model.PageAnnotations
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import kotlin.math.max

sealed class PdfOpenResult {
    data class Success(
        val pageCount: Int,
        val pageDimensions: List<Size>
    ) : PdfOpenResult()

    data class Error(val type: PdfErrorType, val message: String) : PdfOpenResult()
}

enum class PdfErrorType {
    FILE_NOT_FOUND,
    PERMISSION_DENIED,
    PASSWORD_REQUIRED,
    INVALID_PASSWORD,
    CORRUPTED_OR_INVALID,
    EMPTY_DOCUMENT,
    OUT_OF_MEMORY
}

class PdfEngine(private val context: Context) {

    private val mutex = Mutex()
    private var fileDescriptor: ParcelFileDescriptor? = null
    private var pdfRenderer: PdfRenderer? = null
    private var currentUri: Uri? = null
    private var tempDecryptedFile: File? = null

    val activeContentUri: Uri?
        get() = tempDecryptedFile?.takeIf { it.exists() }?.let { Uri.fromFile(it) } ?: currentUri

    val isUnlockedFromPassword: Boolean
        get() = tempDecryptedFile != null

    // Limita o cache de bitmaps a 1/8 da memória máxima da VM para evitar OOM em intermediários
    private val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024).toInt().coerceAtLeast(1024)
    private val bitmapCache = object : LruCache<String, Bitmap>(maxMemoryKb / 8) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.byteCount / 1024).coerceAtLeast(1)
    }

    private fun openReadableDescriptor(uri: Uri): ParcelFileDescriptor? {
        InternalPdfStorage.resolveOwnedInternalFile(context, uri)?.let { internalFile ->
            if (!internalFile.exists()) throw FileNotFoundException("Arquivo interno não encontrado.")
            return ParcelFileDescriptor.open(internalFile, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) } ?: return null
            if (!file.exists()) throw FileNotFoundException("Arquivo não encontrado.")
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        return context.contentResolver.openFileDescriptor(uri, "r")
    }

    /**
     * Valida rapidamente se o URI ainda pode ser aberto para leitura sem carregar
     * o documento inteiro. Retorna null quando o acesso está OK, ou o tipo de erro.
     */
    suspend fun verifyReadableAccess(uri: Uri): PdfErrorType? = withContext(Dispatchers.IO) {
        try {
            val pfd = openReadableDescriptor(uri)
                ?: return@withContext PdfErrorType.FILE_NOT_FOUND
            pfd.use { null }
        } catch (_: SecurityException) {
            PdfErrorType.PERMISSION_DENIED
        } catch (_: FileNotFoundException) {
            PdfErrorType.FILE_NOT_FOUND
        } catch (_: IllegalArgumentException) {
            PdfErrorType.PERMISSION_DENIED
        } catch (_: Exception) {
            PdfErrorType.FILE_NOT_FOUND
        }
    }

    suspend fun openDocument(uri: Uri, password: String? = null): PdfOpenResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                closeInternal()
                bitmapCache.evictAll()

                // Se uma senha foi informada, descriptografa com PDFBox para arquivo temporário privado
                if (!password.isNullOrEmpty()) {
                    val decryptedFile = decryptPdfToTempFile(uri, password)
                    tempDecryptedFile = decryptedFile
                    val pfd = ParcelFileDescriptor.open(decryptedFile, ParcelFileDescriptor.MODE_READ_ONLY)
                    val openResult = openFromParcelFileDescriptor(logicalUri = uri, pfd = pfd)
                    if (openResult is PdfOpenResult.Error) {
                        tempDecryptedFile?.delete()
                        tempDecryptedFile = null
                    }
                    return@withLock openResult
                }

                // Abertura padrão via PdfRenderer nativo (rápido e baixo consumo de memória)
                val pfd = openReadableDescriptor(uri)
                    ?: return@withLock PdfOpenResult.Error(
                        PdfErrorType.FILE_NOT_FOUND,
                        "O arquivo não foi encontrado ou não está mais disponível."
                    )

                openFromParcelFileDescriptor(logicalUri = uri, pfd = pfd)
            } catch (_: InvalidPasswordException) {
                PdfOpenResult.Error(
                    PdfErrorType.INVALID_PASSWORD,
                    "Senha incorreta. Verifique e tente novamente."
                )
            } catch (_: FileNotFoundException) {
                PdfOpenResult.Error(
                    PdfErrorType.FILE_NOT_FOUND,
                    "Arquivo inexistente ou removido do dispositivo."
                )
            } catch (_: SecurityException) {
                PdfOpenResult.Error(
                    PdfErrorType.PERMISSION_DENIED,
                    "Sem permissão para acessar este arquivo. Abra-o novamente pelo seletor."
                )
            } catch (_: OutOfMemoryError) {
                bitmapCache.evictAll()
                PdfOpenResult.Error(
                    PdfErrorType.OUT_OF_MEMORY,
                    "Memória insuficiente para carregar este documento."
                )
            } catch (e: Exception) {
                PdfOpenResult.Error(
                    PdfErrorType.CORRUPTED_OR_INVALID,
                    "Não foi possível abrir o documento: ${e.localizedMessage ?: "erro desconhecido"}"
                )
            }
        }
    }

    private fun openFromParcelFileDescriptor(
        logicalUri: Uri,
        pfd: ParcelFileDescriptor
    ): PdfOpenResult {
        val renderer = try {
            PdfRenderer(pfd)
        } catch (_: SecurityException) {
            pfd.close()
            return PdfOpenResult.Error(
                PdfErrorType.PASSWORD_REQUIRED,
                "Este PDF está protegido por senha."
            )
        } catch (_: IOException) {
            pfd.close()
            return PdfOpenResult.Error(
                PdfErrorType.CORRUPTED_OR_INVALID,
                "O arquivo PDF está corrompido, incompleto ou em formato inválido."
            )
        }

        val count = renderer.pageCount
        if (count <= 0) {
            renderer.close()
            pfd.close()
            return PdfOpenResult.Error(
                PdfErrorType.EMPTY_DOCUMENT,
                "O documento PDF não possui páginas."
            )
        }

        // Lê apenas a dimensão da página 0 para renderização instantânea (< 1s)
        // As demais páginas são inspecionadas em segundo plano via loadAllPageDimensions()
        val firstPageSize = renderer.openPage(0).use { page ->
            Size(max(1, page.width), max(1, page.height))
        }
        val initialDimensions = List(count) { firstPageSize }

        fileDescriptor = pfd
        pdfRenderer = renderer
        currentUri = logicalUri

        return PdfOpenResult.Success(pageCount = count, pageDimensions = initialDimensions)
    }

    /**
     * Carrega em segundo plano as dimensões exatas das demais páginas (1..N-1),
     * liberando o lock entre páginas (yield) para nunca atrasar renderPage(0).
     */
    suspend fun loadAllPageDimensions(expectedUri: Uri): List<Size>? = withContext(Dispatchers.IO) {
        val totalPages = mutex.withLock {
            if (currentUri != expectedUri) return@withContext null
            pdfRenderer?.pageCount ?: return@withContext null
        }
        if (totalPages <= 1) return@withContext null

        val result = ArrayList<Size>(totalPages)
        var hasDifferentSize = false
        var firstSize: Size? = null

        for (index in 0 until totalPages) {
            yield()
            val pageSize = mutex.withLock {
                val renderer = pdfRenderer
                if (currentUri != expectedUri || renderer == null || index >= renderer.pageCount) {
                    return@withContext null
                }
                renderer.openPage(index).use { page ->
                    Size(max(1, page.width), max(1, page.height))
                }
            }
            if (index == 0) {
                firstSize = pageSize
            } else if (pageSize != firstSize) {
                hasDifferentSize = true
            }
            result.add(pageSize)
        }

        if (hasDifferentSize) result else null
    }

    /**
     * Descriptografa um PDF protegido com a senha fornecida em arquivo temporário
     * no cache privado do app (excluído automaticamente em closeInternal()).
     * Inicializa o PDFBox sob demanda apenas quando realmente necessário.
     */
    private fun decryptPdfToTempFile(uri: Uri, password: String): File {
        PdfDocumentOperations.ensurePdfBoxInitialized(context)
        val outFile = File(context.cacheDir, "unlocked_${UUID.randomUUID()}.pdf")
        try {
            val localFile = InternalPdfStorage.resolveOwnedInternalFile(context, uri)
                ?: if (uri.scheme == "file") uri.path?.let { File(it) } else null

            val document = if (localFile != null) {
                if (!localFile.exists()) throw FileNotFoundException("Arquivo não encontrado.")
                PDDocument.load(localFile, password, MemoryUsageSetting.setupTempFileOnly())
            } else {
                val inputStream = context.contentResolver.openInputStream(uri)
                    ?: throw FileNotFoundException("Não foi possível ler o arquivo selecionado.")
                inputStream.use { input ->
                    PDDocument.load(input, password, MemoryUsageSetting.setupTempFileOnly())
                }
            }

            document.use { doc ->
                doc.isAllSecurityToBeRemoved = true
                doc.save(outFile)
            }
            return outFile
        } catch (e: Exception) {
            runCatching { if (outFile.exists()) outFile.delete() }
            throw e
        }
    }

    suspend fun inspectPageCount(uri: Uri): Int = withContext(Dispatchers.IO) {
        try {
            openReadableDescriptor(uri)?.use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            } ?: 0
        } catch (_: Exception) {
            0
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        val cacheKey = "${currentUri}_p${pageIndex}_w${targetWidthPx}"
        bitmapCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }

        mutex.withLock {
            val renderer = pdfRenderer ?: return@withLock null
            if (pageIndex !in 0 until renderer.pageCount) return@withLock null

            // Dupla verificação após adquirir o lock
            bitmapCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@withLock cached
            }

            try {
                renderer.openPage(pageIndex).use { page ->
                    val safeWidth = targetWidthPx.coerceIn(120, 2400)
                    val aspectRatio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val targetHeight = (safeWidth * aspectRatio).toInt().coerceAtLeast(120)

                    val bitmap = Bitmap.createBitmap(safeWidth, targetHeight, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.drawColor(Color.WHITE)

                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmapCache.put(cacheKey, bitmap)
                    bitmap
                }
            } catch (_: OutOfMemoryError) {
                bitmapCache.evictAll()
                null
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun renderThumbnail(uri: Uri, maxWidthPx: Int = 220): Bitmap? = withContext(Dispatchers.IO) {
        val thumbKey = "thumb_${uri}"
        bitmapCache.get(thumbKey)?.let { if (!it.isRecycled) return@withContext it }

        try {
            openReadableDescriptor(uri)?.use { pfd ->
                PdfRenderer(pfd).use { tempRenderer ->
                    if (tempRenderer.pageCount <= 0) return@withContext null
                    tempRenderer.openPage(0).use { page ->
                        val ratio = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                        val height = (maxWidthPx * ratio).toInt().coerceAtLeast(80)
                        val bmp = Bitmap.createBitmap(maxWidthPx, height, Bitmap.Config.ARGB_8888)
                        Canvas(bmp).drawColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        bitmapCache.put(thumbKey, bmp)
                        bmp
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun exportToUri(
        destinationUri: Uri,
        annotationsByPage: Map<Int, PageAnnotations>
    ) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destinationUri)?.use { outputStream ->
            exportToStream(outputStream, annotationsByPage)
        } ?: throw IOException("Não foi possível gravar no destino selecionado.")
    }

    suspend fun exportForSharing(
        suggestedFileName: String,
        annotationsByPage: Map<Int, PageAnnotations>
    ): Uri = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exported").apply { mkdirs() }
        val cleanName = suggestedFileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val outFile = File(exportDir, cleanName)
        FileOutputStream(outFile).use { outputStream ->
            exportToStream(outputStream, annotationsByPage)
        }
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
    }

    private suspend fun exportToStream(
        outputStream: OutputStream,
        annotationsByPage: Map<Int, PageAnnotations>
    ) {
        mutex.withLock {
            val renderer = pdfRenderer ?: throw IllegalStateException("Nenhum PDF aberto.")
            val document = PdfDocument()

            try {
                for (index in 0 until renderer.pageCount) {
                    renderer.openPage(index).use { sourcePage ->
                        val pageWidthPt = max(1, sourcePage.width)
                        val pageHeightPt = max(1, sourcePage.height)
                        val renderScale = 2f
                        val bmpWidth = (pageWidthPt * renderScale).toInt().coerceAtMost(2200)
                        val bmpHeight = (pageHeightPt * renderScale).toInt().coerceAtMost(3200)

                        val renderedBitmap =
                            Bitmap.createBitmap(bmpWidth, bmpHeight, Bitmap.Config.ARGB_8888)
                        try {
                            Canvas(renderedBitmap).drawColor(Color.WHITE)
                            sourcePage.render(
                                renderedBitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_PRINT
                            )

                            val pageInfo = PdfDocument.PageInfo.Builder(
                                pageWidthPt,
                                pageHeightPt,
                                index + 1
                            ).create()
                            val outPage = document.startPage(pageInfo)
                            val canvas = outPage.canvas

                            canvas.drawBitmap(
                                renderedBitmap,
                                null,
                                Rect(0, 0, pageWidthPt, pageHeightPt),
                                Paint(Paint.FILTER_BITMAP_FLAG)
                            )

                            annotationsByPage[index]?.let { annotations ->
                                drawAnnotationsOnPdfCanvas(
                                    canvas = canvas,
                                    pageWidth = pageWidthPt.toFloat(),
                                    pageHeight = pageHeightPt.toFloat(),
                                    annotations = annotations
                                )
                            }

                            document.finishPage(outPage)
                        } finally {
                            renderedBitmap.recycle()
                        }
                    }
                }
                document.writeTo(outputStream)
                outputStream.flush()
            } finally {
                document.close()
            }
        }
    }

    private fun drawAnnotationsOnPdfCanvas(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        annotations: PageAnnotations
    ) {
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in annotations.strokes) {
            drawStrokeOnCanvas(canvas, pageWidth, pageHeight, stroke, strokePaint)
        }

        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        for (sig in annotations.signatures) {
            val left = sig.xFraction * pageWidth
            val top = sig.yFraction * pageHeight
            val right = left + sig.widthFraction * pageWidth
            val bottom = top + sig.heightFraction * pageHeight
            canvas.drawBitmap(sig.bitmap, null, RectF(left, top, right, bottom), bitmapPaint)
        }

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        for (annotation in annotations.texts) {
            textPaint.color = annotation.colorArgb
            textPaint.textSize = annotation.fontSizePt
            textPaint.typeface = if (annotation.isBold) {
                Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            } else {
                Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }

            val startX = annotation.xFraction * pageWidth
            val fm = textPaint.fontMetrics
            val lineHeight = (fm.descent - fm.ascent) * 1.2f
            var baselineY = annotation.yFraction * pageHeight - fm.ascent

            annotation.text.split("\n").forEach { line ->
                canvas.drawText(line, startX, baselineY, textPaint)
                baselineY += lineHeight
            }
        }
    }

    private fun drawStrokeOnCanvas(
        canvas: Canvas,
        pageWidth: Float,
        pageHeight: Float,
        stroke: DrawingStroke,
        paint: Paint
    ) {
        if (stroke.points.isEmpty()) return
        paint.color = stroke.colorArgb
        paint.strokeWidth = max(1f, stroke.strokeWidthFraction * pageWidth)

        if (stroke.points.size == 1) {
            val p = stroke.points.first()
            val dotPaint = Paint(paint).apply { style = Paint.Style.FILL }
            canvas.drawCircle(p.x * pageWidth, p.y * pageHeight, paint.strokeWidth / 2f, dotPaint)
            return
        }

        val path = Path()
        val first = stroke.points.first()
        path.moveTo(first.x * pageWidth, first.y * pageHeight)
        for (i in 1 until stroke.points.size) {
            val prev = stroke.points[i - 1]
            val curr = stroke.points[i]
            val midX = (prev.x + curr.x) * 0.5f * pageWidth
            val midY = (prev.y + curr.y) * 0.5f * pageHeight
            path.quadTo(prev.x * pageWidth, prev.y * pageHeight, midX, midY)
        }
        val last = stroke.points.last()
        path.lineTo(last.x * pageWidth, last.y * pageHeight)
        canvas.drawPath(path, paint)
    }

    suspend fun close() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closeInternal()
        }
    }

    private fun closeInternal() {
        try {
            pdfRenderer?.close()
            fileDescriptor?.close()
        } catch (_: Exception) {
        } finally {
            pdfRenderer = null
            fileDescriptor = null
            currentUri = null
            runCatching {
                tempDecryptedFile?.let { file ->
                    if (file.exists()) file.delete()
                }
            }
            tempDecryptedFile = null
        }
    }
}
