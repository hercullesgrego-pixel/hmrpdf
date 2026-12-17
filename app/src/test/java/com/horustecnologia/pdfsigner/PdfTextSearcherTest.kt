/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner

import com.horustecnologia.pdfsigner.data.pdf.findNormalizedMatchRanges
import com.horustecnologia.pdfsigner.data.pdf.normalizeWithIndexMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfTextSearcherTest {

    @Test
    fun normalizeWithIndexMap_stripsAccentsPunctuationOrdinalsAndCollapsesSpaces() {
        val (normalized, indexMap) = normalizeWithIndexMap("Art. 5º — da Constituição,  2ª ed.", caseSensitive = false)
        assertEquals("art 5 da constituicao 2 ed", normalized)
        assertEquals(normalized.length, indexMap.size)
    }

    @Test
    fun findNormalizedMatchRanges_matchesArt5InArtDot5Ordinal() {
        val text = "Conforme o art. 5º da CF, todos são iguais perante a lei."
        val ranges = findNormalizedMatchRanges(text, "art 5", caseSensitive = false)
        assertEquals(1, ranges.size)
        assertEquals("art. 5", text.substring(ranges[0].first, ranges[0].last + 1))
    }

    @Test
    fun findNormalizedMatchRanges_matchesArtDot5AndArt5InCapitalizedArtOrdinal() {
        val text = "Art. 5º - Direitos e Garantias Fundamentais."
        val r1 = findNormalizedMatchRanges(text, "art. 5", caseSensitive = false)
        val r2 = findNormalizedMatchRanges(text, "art 5", caseSensitive = false)
        assertEquals(1, r1.size)
        assertEquals(1, r2.size)
        assertEquals("Art. 5", text.substring(r1[0].first, r1[0].last + 1))
    }

    @Test
    fun findNormalizedMatchRanges_matchesArt37InArtigo37() {
        val text = "Nos termos do artigo 37 da Constituição Federal."
        val ranges = findNormalizedMatchRanges(text, "art 37", caseSensitive = false)
        assertEquals(1, ranges.size)
        assertEquals("artigo 37", text.substring(ranges[0].first, ranges[0].last + 1))
    }

    @Test
    fun findNormalizedMatchRanges_doesNotFalseMatchArt5InArt50() {
        val text = "Art. 50 da Lei Complementar."
        val ranges = findNormalizedMatchRanges(text, "art 5", caseSensitive = false)
        assertTrue(ranges.isEmpty())
    }

    @Test
    fun findNormalizedMatchRanges_respectsCaseSensitiveOption() {
        val text = "Art. 5º da Constituição"
        assertTrue(findNormalizedMatchRanges(text, "art 5", caseSensitive = true).isEmpty())
        assertEquals(1, findNormalizedMatchRanges(text, "Art 5", caseSensitive = true).size)
    }

    @Test
    fun findNormalizedMatchRanges_handlesCnpjAndPunctuationOnlyQueriesSafely() {
        val text = "Horus Tecnologia — CNPJ: 44.771.640/0001-95"
        val cnpjMatches = findNormalizedMatchRanges(text, "44 771 640", caseSensitive = false)
        assertEquals(1, cnpjMatches.size)
        assertEquals("44.771.640", text.substring(cnpjMatches[0].first, cnpjMatches[0].last + 1))

        assertTrue(findNormalizedMatchRanges(text, "...---ºª", caseSensitive = false).isEmpty())
    }
}
