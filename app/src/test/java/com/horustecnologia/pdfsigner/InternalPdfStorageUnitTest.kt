/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner

import com.horustecnologia.pdfsigner.data.pdf.InternalPdfStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class InternalPdfStorageUnitTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun buildSafePdfFileNameSanitizesTraversalAndEnsuresPdfExtension() {
        val traversal = InternalPdfStorage.buildSafePdfFileName("../../segredo/contrato")
        assertFalse(traversal.contains(".."))
        assertFalse(traversal.contains("/"))
        assertFalse(traversal.contains("\\"))
        assertEquals("contrato.pdf", traversal)

        val blank = InternalPdfStorage.buildSafePdfFileName("   ")
        assertEquals("Documento_Importado.pdf", blank)

        val valid = InternalPdfStorage.buildSafePdfFileName("Boleto_Abril_2026.PDF")
        assertEquals("Boleto_Abril_2026.pdf", valid)
    }

    @Test
    fun hasPdfMagicHeaderValidatesRealAndRejectsFakeFiles() {
        val validFile = tempFolder.newFile("real.pdf").apply {
            writeBytes("%PDF-1.7\n1 0 obj\n<<>>\nendobj\n".toByteArray(Charsets.US_ASCII))
        }
        assertTrue(InternalPdfStorage.hasPdfMagicHeader(validFile))

        val invalidFile = tempFolder.newFile("fake.pdf").apply {
            writeText("Arquivo texto comum sem assinatura PDF")
        }
        assertFalse(InternalPdfStorage.hasPdfMagicHeader(invalidFile))
    }
}
