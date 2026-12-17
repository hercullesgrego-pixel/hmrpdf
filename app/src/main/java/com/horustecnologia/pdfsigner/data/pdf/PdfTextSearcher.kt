/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.Normalizer
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class SearchMatch(
    val pageIndex: Int,
    val snippet: String,
    val occurrenceInPage: Int,
    val fromOcr: Boolean = false
)

data class PdfSearchSummary(
    val matches: List<SearchMatch>,
    val hasExtractableText: Boolean,
    val usedOcr: Boolean = false
)

data class SearchProgressEvent(
    val matchesSoFar: List<SearchMatch>,
    val currentPage: Int,
    val totalPages: Int,
    val isFinished: Boolean,
    val hasExtractableText: Boolean = true,
    val statusText: String? = null
)

private data class NormalizedToken(
    val text: String,
    val origStart: Int,
    val origEndInclusive: Int
)

private data class CachedNormalizedPage(
    val originalText: String,
    val normalizedText: String,
    val indexMap: List<Int>,
    val tokens: List<NormalizedToken>
)

class PdfTextSearcher(private val context: Context) {

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val uriLock = Any()

    // Cache em memória por página com texto já normalizado e tokenizado (case-insensitive)
    @Volatile
    private var cachedUri: Uri? = null
    private val cachedNativePages = ConcurrentHashMap<Int, CachedNormalizedPage>()
    private val cachedOcrPages = ConcurrentHashMap<Int, CachedNormalizedPage>()

    private fun ensureCacheForUri(uri: Uri) {
        if (cachedUri == uri) return
        synchronized(uriLock) {
            if (cachedUri != uri) {
                cachedUri = uri
                cachedNativePages.clear()
                cachedOcrPages.clear()
            }
        }
    }

    /**
     * Pré-carrega o texto nativo página a página em segundo plano sem bloquear
     * buscas interativas simultâneas, reutilizando o mesmo cache pré-normalizado.
     */
    suspend fun preloadNativeText(uri: Uri) = withContext(Dispatchers.IO) {
        PdfDocumentOperations.ensurePdfBoxInitialized(context)
        ensureCacheForUri(uri)
        val localFile = resolveSeekableFile(uri) ?: return@withContext
        try {
            PDDocument.load(localFile, MemoryUsageSetting.setupTempFileOnly()).use { document ->
                val totalPages = document.numberOfPages
                val stripper = PDFTextStripper()
                for (pageIdx in 0 until totalPages) {
                    currentCoroutineContext().ensureActive()
                    if (cachedUri != uri) return@withContext
                    if (cachedNativePages.containsKey(pageIdx)) continue

                    stripper.startPage = pageIdx + 1
                    stripper.endPage = pageIdx + 1
                    val extracted = stripper.getText(document).orEmpty()
                    cachedNativePages.putIfAbsent(pageIdx, buildCachedPage(extracted))
                }
            }
        } catch (_: Exception) {
        }
    }

    /**
     * Emite resultados progressivamente página a página, priorizando a página atual.
     * Usa arquivo seekable + MemoryUsageSetting.setupTempFileOnly() para não estourar RAM
     * em PDFs grandes e aplica busca tolerante a acentos, pontuação, ordinais e abreviações.
     */
    fun searchInPdfFlow(
        uri: Uri,
        query: String,
        caseSensitive: Boolean,
        includeImageOcr: Boolean,
        startPageIndex: Int = 0
    ): Flow<SearchProgressEvent> = flow {
        val trimmedQuery = query.trim()
        if (trimmedQuery.isEmpty()) {
            emit(SearchProgressEvent(emptyList(), 0, 0, isFinished = true))
            return@flow
        }

        ensureCacheForUri(uri)

        val (normQuery, _) = normalizeWithIndexMap(trimmedQuery, caseSensitive)
        val queryTokens = normQuery.split(' ').filter { it.isNotEmpty() }
        if (queryTokens.isEmpty()) {
            emit(SearchProgressEvent(emptyList(), 0, 0, isFinished = true))
            return@flow
        }

        val allMatches = mutableListOf<SearchMatch>()
        val pagesWithNativeMatch = mutableSetOf<Int>()
        var foundAnyNativeText = false

        // 1. Busca progressiva no texto nativo via arquivo seekable + setupTempFileOnly()
        val localFile = resolveSeekableFile(uri)
        if (localFile != null) {
            PdfDocumentOperations.ensurePdfBoxInitialized(context)
            try {
                PDDocument.load(localFile, MemoryUsageSetting.setupTempFileOnly()).use { document ->
                    val totalPages = document.numberOfPages
                    val orderedPages = buildPageOrder(totalPages, startPageIndex)
                    val stripper = PDFTextStripper()

                    for ((step, pageIdx) in orderedPages.withIndex()) {
                        currentCoroutineContext().ensureActive()

                        val cached = cachedNativePages[pageIdx]
                        val pageData = if (cached != null) {
                            cached
                        } else {
                            stripper.startPage = pageIdx + 1
                            stripper.endPage = pageIdx + 1
                            val extracted = stripper.getText(document).orEmpty()
                            buildCachedPage(extracted).also {
                                if (cachedUri == uri) {
                                    cachedNativePages.putIfAbsent(pageIdx, it)
                                }
                            }
                        }

                        var foundOnThisPage = false
                        if (pageData.originalText.isNotBlank()) {
                            foundAnyNativeText = true
                            val pageMatches = findMatchesForPage(
                                pageIndex = pageIdx,
                                pageData = pageData,
                                queryTokens = queryTokens,
                                caseSensitive = caseSensitive,
                                fromOcr = false
                            )
                            if (pageMatches.isNotEmpty()) {
                                pagesWithNativeMatch.add(pageIdx)
                                allMatches.addAll(pageMatches)
                                foundOnThisPage = true
                            }
                        }

                        // Emite imediatamente na primeira página, quando encontra ocorrências ou a cada 5 páginas
                        if (step == 0 || foundOnThisPage || step % 5 == 0 || step == orderedPages.lastIndex) {
                            emit(
                                SearchProgressEvent(
                                    matchesSoFar = allMatches.sortedBy { it.pageIndex },
                                    currentPage = step + 1,
                                    totalPages = totalPages,
                                    isFinished = false,
                                    hasExtractableText = foundAnyNativeText,
                                    statusText = "Buscando: ${step + 1}/$totalPages págs..."
                                )
                            )
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 2. Busca opcional em imagens via ML Kit OCR 100% offline (também progressiva)
        if (includeImageOcr) {
            try {
                openUriFileDescriptor(uri)?.use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val total = renderer.pageCount
                        val orderedPages = buildPageOrder(total, startPageIndex)

                        for ((step, pageIdx) in orderedPages.withIndex()) {
                            currentCoroutineContext().ensureActive()

                            val cached = cachedOcrPages[pageIdx]
                            val ocrPageData = if (cached != null) {
                                cached
                            } else {
                                emit(
                                    SearchProgressEvent(
                                        matchesSoFar = allMatches.sortedBy { it.pageIndex },
                                        currentPage = step + 1,
                                        totalPages = total,
                                        isFinished = false,
                                        hasExtractableText = true,
                                        statusText = "Lendo imagem (OCR): ${step + 1}/$total..."
                                    )
                                )
                                val recognized = recognizePageWithOcr(renderer, pageIdx)
                                buildCachedPage(recognized).also {
                                    if (cachedUri == uri) {
                                        cachedOcrPages.putIfAbsent(pageIdx, it)
                                    }
                                }
                            }

                            if (ocrPageData.originalText.isNotBlank()) {
                                val ocrMatches = findMatchesForPage(
                                    pageIndex = pageIdx,
                                    pageData = ocrPageData,
                                    queryTokens = queryTokens,
                                    caseSensitive = caseSensitive,
                                    fromOcr = true
                                )
                                var addedOcr = false
                                if (ocrMatches.isNotEmpty()) {
                                    if (pageIdx !in pagesWithNativeMatch) {
                                        allMatches.addAll(ocrMatches)
                                        addedOcr = true
                                    } else {
                                        val nativeCount = allMatches.count { it.pageIndex == pageIdx && !it.fromOcr }
                                        if (ocrMatches.size > nativeCount) {
                                            allMatches.addAll(ocrMatches.drop(nativeCount))
                                            addedOcr = true
                                        }
                                    }
                                }
                                if (addedOcr) {
                                    emit(
                                        SearchProgressEvent(
                                            matchesSoFar = allMatches.sortedBy { it.pageIndex },
                                            currentPage = step + 1,
                                            totalPages = total,
                                            isFinished = false,
                                            hasExtractableText = true,
                                            statusText = "Lendo imagem (OCR): ${step + 1}/$total..."
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        emit(
            SearchProgressEvent(
                matchesSoFar = allMatches.sortedBy { it.pageIndex },
                currentPage = 0,
                totalPages = 0,
                isFinished = true,
                hasExtractableText = foundAnyNativeText || includeImageOcr,
                statusText = null
            )
        )
    }.flowOn(Dispatchers.IO)

    suspend fun searchInPdf(
        uri: Uri,
        query: String,
        caseSensitive: Boolean,
        includeImageOcr: Boolean = false,
        onOcrProgress: ((currentPage: Int, totalPages: Int) -> Unit)? = null
    ): PdfSearchSummary {
        var finalEvent = SearchProgressEvent(emptyList(), 0, 0, isFinished = true)
        searchInPdfFlow(
            uri = uri,
            query = query,
            caseSensitive = caseSensitive,
            includeImageOcr = includeImageOcr
        ).collect { event ->
            if (!event.isFinished && includeImageOcr && event.totalPages > 0) {
                onOcrProgress?.invoke(event.currentPage, event.totalPages)
            }
            finalEvent = event
        }
        return PdfSearchSummary(
            matches = finalEvent.matchesSoFar,
            hasExtractableText = finalEvent.hasExtractableText,
            usedOcr = includeImageOcr
        )
    }

    /**
     * Prioriza a página em que o usuário está lendo e as seguintes antes de voltar ao início.
     */
    internal fun buildPageOrder(totalPages: Int, startPageIndex: Int): List<Int> {
        if (totalPages <= 0) return emptyList()
        val safeStart = startPageIndex.coerceIn(0, totalPages - 1)
        return (safeStart until totalPages).toList() + (0 until safeStart).toList()
    }

    private fun buildCachedPage(originalText: String): CachedNormalizedPage {
        val (normText, indexMap) = normalizeWithIndexMap(originalText, caseSensitive = false)
        val tokens = tokenizeNormalized(normText, indexMap)
        return CachedNormalizedPage(
            originalText = originalText,
            normalizedText = normText,
            indexMap = indexMap,
            tokens = tokens
        )
    }

    private fun resolveSeekableFile(uri: Uri): File? {
        InternalPdfStorage.resolveOwnedInternalFile(context, uri)?.let { internalFile ->
            if (internalFile.exists() && internalFile.length() > 0L) return internalFile
        }
        if (uri.scheme == "file" && uri.path != null) {
            return File(uri.path!!).takeIf { it.exists() && it.length() > 0L }
        }
        return try {
            val cacheFile = File(context.cacheDir, "search_tmp_${uri.toString().hashCode()}.pdf")
            if (cacheFile.exists() && cacheFile.length() > 0L) {
                return cacheFile
            }
            val tmpFile = File(context.cacheDir, "search_tmp_${UUID.randomUUID()}.part")
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        input.copyTo(output, bufferSize = 64 * 1024)
                        output.flush()
                    }
                } ?: return null
                if (tmpFile.length() <= 0L) {
                    tmpFile.delete()
                    return null
                }
                if (!tmpFile.renameTo(cacheFile)) {
                    tmpFile.copyTo(cacheFile, overwrite = true)
                    tmpFile.delete()
                }
                cacheFile.takeIf { it.exists() && it.length() > 0L }
            } catch (_: Exception) {
                tmpFile.delete()
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun recognizePageWithOcr(renderer: PdfRenderer, pageIndex: Int): String {
        var renderedBitmap: Bitmap? = null
        return try {
            val bmp = renderer.openPage(pageIndex).use { page ->
                val pageW = page.width.coerceAtLeast(1)
                val pageH = page.height.coerceAtLeast(1)
                // Escala 1.2x (~2x mais rápido no ML Kit mantendo boa precisão em documentos)
                val targetWidth = (pageW * 1.2f).toInt().coerceIn(720, 1280)
                val scale = targetWidth.toFloat() / pageW.toFloat()
                val targetHeight = (pageH * scale).toInt().coerceAtLeast(720)
                Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888).also { created ->
                    renderedBitmap = created
                    Canvas(created).drawColor(Color.WHITE)
                    page.render(created, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                }
            }
            val result = textRecognizer.process(InputImage.fromBitmap(bmp, 0)).await()
            result.text
        } catch (_: Exception) {
            ""
        } finally {
            renderedBitmap?.recycle()
        }
    }

    private fun openUriFileDescriptor(uri: Uri): ParcelFileDescriptor? {
        InternalPdfStorage.resolveOwnedInternalFile(context, uri)?.let { internalFile ->
            return if (internalFile.exists()) {
                ParcelFileDescriptor.open(internalFile, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                null
            }
        }
        if (uri.scheme == "file") {
            val file = uri.path?.let { File(it) } ?: return null
            if (!file.exists()) return null
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        return context.contentResolver.openFileDescriptor(uri, "r")
    }

    private fun findMatchesForPage(
        pageIndex: Int,
        pageData: CachedNormalizedPage,
        queryTokens: List<String>,
        caseSensitive: Boolean,
        fromOcr: Boolean
    ): List<SearchMatch> {
        val ranges = if (!caseSensitive) {
            findMatchRangesFromNormalized(
                normalizedText = pageData.normalizedText,
                indexMap = pageData.indexMap,
                preTokenized = pageData.tokens,
                queryTokens = queryTokens
            )
        } else {
            val (csNorm, csMap) = normalizeWithIndexMap(pageData.originalText, caseSensitive = true)
            findMatchRangesFromNormalized(
                normalizedText = csNorm,
                indexMap = csMap,
                preTokenized = null,
                queryTokens = queryTokens
            )
        }
        return buildSearchMatches(pageIndex, pageData.originalText, ranges, fromOcr)
    }

    internal fun findMatchesInText(
        pageIndex: Int,
        pageText: String,
        query: String,
        caseSensitive: Boolean,
        fromOcr: Boolean
    ): List<SearchMatch> {
        val ranges = findNormalizedMatchRanges(
            text = pageText,
            query = query,
            caseSensitive = caseSensitive
        )
        return buildSearchMatches(pageIndex, pageText, ranges, fromOcr)
    }

    private fun buildSearchMatches(
        pageIndex: Int,
        pageText: String,
        ranges: List<IntRange>,
        fromOcr: Boolean
    ): List<SearchMatch> {
        if (ranges.isEmpty()) return emptyList()
        return ranges.mapIndexed { idx, range ->
            val origStart = range.first
            val origEnd = (range.last + 1).coerceAtMost(pageText.length)

            val snippetStart = (origStart - 25).coerceAtLeast(0)
            val snippetEnd = (origEnd + 25).coerceAtMost(pageText.length)
            val snippet = "..." + pageText.substring(snippetStart, snippetEnd)
                .replace(Regex("\\s+"), " ")
                .trim() + "..."

            SearchMatch(
                pageIndex = pageIndex,
                snippet = snippet,
                occurrenceInPage = idx + 1,
                fromOcr = fromOcr
            )
        }
    }

    fun clearCache() {
        synchronized(uriLock) {
            cachedUri = null
            cachedNativePages.clear()
            cachedOcrPages.clear()
        }
    }
}

private fun isOrdinalOrDegreeSymbol(ch: Char): Boolean {
    return ch == '\u00BA' || // º indicador ordinal masculino
        ch == '\u00AA' ||    // ª indicador ordinal feminino
        ch == '\u00B0'       // ° símbolo de grau frequentemente usado como ordinal
}

/**
 * Normaliza texto para busca tolerante em PDFs:
 * - Remove acentos e marcas diacríticas (NFD)
 * - Trata pontuação, hífens, travessões, símbolos e ordinais (º, ª, °) como separadores
 * - Mantém apenas letras e números separados por um único espaço
 * - Preserva maiúsculas/minúsculas quando [caseSensitive] = true
 * - Retorna também o mapa de índices ligando cada caractere normalizado ao índice original
 */
fun normalizeWithIndexMap(text: String, caseSensitive: Boolean): Pair<String, List<Int>> {
    val normalizedBuilder = StringBuilder(text.length)
    val indexMap = ArrayList<Int>(text.length)
    var lastWasSpace = true

    for (origIndex in text.indices) {
        val originalChar = text[origIndex]
        val decomposed = Normalizer.normalize(originalChar.toString(), Normalizer.Form.NFD)

        for (ch in decomposed) {
            if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt()) continue

            if (!isOrdinalOrDegreeSymbol(ch) && ch.isLetterOrDigit()) {
                val finalChar = if (caseSensitive) ch else ch.lowercaseChar()
                normalizedBuilder.append(finalChar)
                indexMap.add(origIndex)
                lastWasSpace = false
            } else if (!lastWasSpace) {
                normalizedBuilder.append(' ')
                indexMap.add(origIndex)
                lastWasSpace = true
            }
        }
    }

    if (normalizedBuilder.isNotEmpty() && normalizedBuilder.last() == ' ') {
        normalizedBuilder.deleteCharAt(normalizedBuilder.lastIndex)
        indexMap.removeAt(indexMap.lastIndex)
    }

    return Pair(normalizedBuilder.toString(), indexMap)
}

private fun tokenizeNormalized(
    normalized: String,
    indexMap: List<Int>
): List<NormalizedToken> {
    if (normalized.isEmpty()) return emptyList()
    val tokens = mutableListOf<NormalizedToken>()
    var tokenStart = -1

    for (i in normalized.indices) {
        if (normalized[i] != ' ') {
            if (tokenStart < 0) tokenStart = i
        } else if (tokenStart >= 0) {
            tokens.add(
                NormalizedToken(
                    text = normalized.substring(tokenStart, i),
                    origStart = indexMap[tokenStart],
                    origEndInclusive = indexMap[i - 1]
                )
            )
            tokenStart = -1
        }
    }

    if (tokenStart >= 0) {
        tokens.add(
            NormalizedToken(
                text = normalized.substring(tokenStart),
                origStart = indexMap[tokenStart],
                origEndInclusive = indexMap[normalized.lastIndex]
            )
        )
    }

    return tokens
}

private fun matchesToken(
    pageToken: String,
    queryToken: String,
    isLastQueryToken: Boolean
): Boolean {
    if (pageToken == queryToken) return true

    // Tokens puramente numéricos exigem igualdade exata (evita "art 5" bater em "art 50")
    if (queryToken.all { it.isDigit() }) return false

    // Permite correspondência por prefixo para abreviações (ex: "art" -> "artigo")
    // ou no último token enquanto o usuário digita (ex: "da const" -> "da Constituição")
    val allowPrefix = queryToken.length >= 3 || (isLastQueryToken && queryToken.length >= 2)
    return allowPrefix && pageToken.startsWith(queryToken)
}

private fun findMatchRangesFromNormalized(
    normalizedText: String,
    indexMap: List<Int>,
    preTokenized: List<NormalizedToken>?,
    queryTokens: List<String>
): List<IntRange> {
    if (normalizedText.isEmpty() || queryTokens.isEmpty()) return emptyList()

    // Consulta de token único: busca por substring normalizada (cobre acentos e termos parciais)
    if (queryTokens.size == 1) {
        val singleQuery = queryTokens[0]
        val ranges = mutableListOf<IntRange>()
        var searchFrom = 0
        while (true) {
            val foundNormIdx = normalizedText.indexOf(singleQuery, startIndex = searchFrom)
            if (foundNormIdx < 0) break
            val foundNormEnd = foundNormIdx + singleQuery.length - 1
            val origStart = indexMap[foundNormIdx]
            val origEndInclusive = indexMap[foundNormEnd].coerceAtLeast(origStart)
            ranges.add(origStart..origEndInclusive)
            searchFrom = foundNormIdx + singleQuery.length
        }
        return ranges
    }

    // Consulta com múltiplos tokens: casamento sequencial tolerante a pontuação/ordinais/abreviações
    val pageTokens = preTokenized ?: tokenizeNormalized(normalizedText, indexMap)
    if (pageTokens.size < queryTokens.size) return emptyList()

    val ranges = mutableListOf<IntRange>()
    var i = 0
    val maxStart = pageTokens.size - queryTokens.size
    while (i <= maxStart) {
        var allMatched = true
        for (j in queryTokens.indices) {
            val isLast = j == queryTokens.lastIndex
            if (!matchesToken(pageTokens[i + j].text, queryTokens[j], isLastQueryToken = isLast)) {
                allMatched = false
                break
            }
        }
        if (allMatched) {
            val firstToken = pageTokens[i]
            val lastToken = pageTokens[i + queryTokens.lastIndex]
            ranges.add(firstToken.origStart..lastToken.origEndInclusive)
            i += queryTokens.size
        } else {
            i++
        }
    }

    return ranges
}

/**
 * Localiza todos os intervalos [IntRange] (índices inclusivos no texto original) que
 * correspondem à [query] após normalização robusta e casamento sequencial de tokens.
 * Compartilhado entre a busca do PDF e o destaque visual nos snippets.
 */
fun findNormalizedMatchRanges(
    text: String,
    query: String,
    caseSensitive: Boolean
): List<IntRange> {
    if (query.isBlank() || text.isBlank()) return emptyList()

    val (normalizedText, indexMap) = normalizeWithIndexMap(text, caseSensitive)
    val (normalizedQuery, _) = normalizeWithIndexMap(query, caseSensitive)

    if (normalizedQuery.isEmpty() || normalizedText.isEmpty()) return emptyList()

    val queryTokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }
    return findMatchRangesFromNormalized(
        normalizedText = normalizedText,
        indexMap = indexMap,
        preTokenized = null,
        queryTokens = queryTokens
    )
}
