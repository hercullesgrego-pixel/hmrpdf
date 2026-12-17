/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.pdf

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream

data class PdfWordBox(
    val text: String,
    val left: Float,   // Coordenada normalizada 0..1
    val top: Float,
    val right: Float,
    val bottom: Float
)

class PdfWordExtractor(private val context: Context) {

    private var cachedUri: Uri? = null
    private val pageWordsCache = mutableMapOf<Int, List<PdfWordBox>>()

    suspend fun getWordsForPage(uri: Uri, pageIndex: Int): List<PdfWordBox> = withContext(Dispatchers.IO) {
        if (cachedUri != uri) {
            cachedUri = uri
            pageWordsCache.clear()
        }
        pageWordsCache[pageIndex]?.let { return@withContext it }

        PdfDocumentOperations.ensurePdfBoxInitialized(context)
        val extracted = try {
            openUriInputStream(uri)?.use { input ->
                PDDocument.load(input, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    val pageNum = pageIndex + 1
                    if (pageNum !in 1..doc.numberOfPages) return@use emptyList()

                    val page = doc.getPage(pageIndex)
                    val pageWidth = page.mediaBox.width.coerceAtLeast(1f)
                    val pageHeight = page.mediaBox.height.coerceAtLeast(1f)
                    val words = mutableListOf<PdfWordBox>()

                    val stripper = object : PDFTextStripper() {
                        @Throws(IOException::class)
                        override fun writeString(text: String?, textPositions: List<TextPosition>?) {
                            if (textPositions.isNullOrEmpty()) return

                            val currentWord = StringBuilder()
                            var minX = Float.MAX_VALUE
                            var minY = Float.MAX_VALUE
                            var maxX = Float.MIN_VALUE
                            var maxY = Float.MIN_VALUE

                            fun flushWord() {
                                if (currentWord.isNotEmpty() && minX <= maxX && minY <= maxY) {
                                    words.add(
                                        PdfWordBox(
                                            text = currentWord.toString(),
                                            left = (minX / pageWidth).coerceIn(0f, 1f),
                                            top = (minY / pageHeight).coerceIn(0f, 1f),
                                            right = (maxX / pageWidth).coerceIn(0f, 1f),
                                            bottom = (maxY / pageHeight).coerceIn(0f, 1f)
                                        )
                                    )
                                }
                                currentWord.clear()
                                minX = Float.MAX_VALUE
                                minY = Float.MAX_VALUE
                                maxX = Float.MIN_VALUE
                                maxY = Float.MIN_VALUE
                            }

                            for (pos in textPositions) {
                                val ch = pos.unicode
                                if (ch.isNullOrBlank()) {
                                    flushWord()
                                } else {
                                    currentWord.append(ch)
                                    minX = minOf(minX, pos.xDirAdj)
                                    minY = minOf(minY, pos.yDirAdj - pos.heightDir)
                                    maxX = maxOf(maxX, pos.xDirAdj + pos.widthDirAdj)
                                    maxY = maxOf(maxY, pos.yDirAdj)
                                }
                            }
                            flushWord()
                        }
                    }

                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    stripper.getText(doc)
                    words
                }
            } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        pageWordsCache[pageIndex] = extracted
        extracted
    }

    private fun openUriInputStream(uri: Uri): InputStream? {
        InternalPdfStorage.resolveOwnedInternalFile(context, uri)?.let { internalFile ->
            return if (internalFile.exists()) FileInputStream(internalFile) else null
        }
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) } ?: return null
            if (!file.exists()) return null
            return FileInputStream(file)
        }
        return context.contentResolver.openInputStream(uri)
    }

    fun clearCache() {
        cachedUri = null
        pageWordsCache.clear()
    }
}
