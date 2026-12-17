/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.core.app.ApplicationProvider
import com.example.pdfsigner.model.DrawingStroke
import com.example.pdfsigner.model.NormalizedPoint
import com.example.pdfsigner.model.PageAnnotations
import com.example.pdfsigner.model.SignatureAnnotation
import com.example.pdfsigner.model.StickyNoteAnnotation
import com.example.pdfsigner.model.StrokeKind
import com.example.pdfsigner.model.TextAnnotation
import com.horustecnologia.pdfsigner.data.pdf.PdfDocumentOperations
import com.horustecnologia.pdfsigner.data.pdf.PdfExportOptions
import com.horustecnologia.pdfsigner.data.pdf.PdfFilePrintDocumentAdapter
import com.horustecnologia.pdfsigner.data.pdf.SafDocumentManager
import com.horustecnologia.pdfsigner.data.pdf.SafOperationResult
import com.horustecnologia.pdfsigner.data.pdf.SaveOutcome
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.security.MessageDigest

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfProductivityOperationsTest {

    private lateinit var context: Context
    private lateinit var operations: PdfDocumentOperations
    private lateinit var safManager: SafDocumentManager
    private lateinit var workDir: File

    @Before
    fun setup() {
        clearFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        safManager = SafDocumentManager(context)
        operations = PdfDocumentOperations(context, safManager)
        workDir = File(context.cacheDir, "test_suite_${System.nanoTime()}").apply { mkdirs() }
    }

    private fun clearFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            val cache = field.get(null) as? MutableMap<*, *>
            cache?.clear()
        }
    }

    private fun createSamplePdf(fileName: String, pageCount: Int): File {
        val file = File(workDir, fileName)
        PDDocument().use { doc ->
            for (i in 1..pageCount) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { stream ->
                    stream.beginText()
                    stream.setFont(PDType1Font.HELVETICA, 14f)
                    stream.newLineAtOffset(72f, 750f)
                    stream.showText("Horus Tecnologia - Documento Teste Pagina $i")
                    stream.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    private fun sha256(file: File): ByteArray {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { inp ->
            val buf = ByteArray(8192)
            while (true) {
                val n = inp.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest()
    }

    // 1. Compartilhamento de PDF original
    @Test
    fun test01_compartilhamentoPdfOriginal() = runTest {
        val sourceFile = createSamplePdf("contrato_original.pdf", 3)
        val shareUri = operations.prepareOriginalForSharing(Uri.fromFile(sourceFile), "contrato_original.pdf")

        assertEquals("content", shareUri.scheme)
        assertTrue(shareUri.authority?.endsWith(".fileprovider") == true)
        assertFalse(shareUri.toString().startsWith("file://"))
    }

    // 2. Compartilhamento de PDF modificado (com preservação de texto pesquisável)
    @Test
    fun test02_compartilhamentoPdfModificado() = runTest {
        val sourceFile = createSamplePdf("contrato_para_assinar.pdf", 2)
        val sigBitmap = Bitmap.createBitmap(120, 40, Bitmap.Config.ARGB_8888)
        val annotations = mapOf(
            0 to PageAnnotations(
                strokes = listOf(
                    DrawingStroke(
                        points = listOf(NormalizedPoint(0.1f, 0.2f), NormalizedPoint(0.5f, 0.2f)),
                        colorArgb = 0x66FACC15,
                        strokeWidthFraction = 0.025f,
                        isHighlighter = true,
                        kind = StrokeKind.HIGHLIGHTER
                    )
                ),
                texts = listOf(
                    TextAnnotation(
                        text = "Aprovado Horus 2026",
                        xFraction = 0.15f,
                        yFraction = 0.4f,
                        fontSizePt = 14f,
                        colorArgb = 0xFF0F172A.toInt(),
                        isBold = true
                    )
                ),
                signatures = listOf(
                    SignatureAnnotation(
                        id = "sig-1",
                        bitmap = sigBitmap,
                        xFraction = 0.2f,
                        yFraction = 0.7f,
                        widthFraction = 0.3f,
                        heightFraction = 0.1f
                    )
                ),
                notes = listOf(
                    StickyNoteAnnotation(
                        content = "Revisado pelo juridico",
                        xFraction = 0.8f,
                        yFraction = 0.2f
                    )
                )
            )
        )

        val outFile = File(workDir, "contrato_modificado.pdf")
        operations.buildVerifiedPdfToFile(
            sourceUri = Uri.fromFile(sourceFile),
            destinationFile = outFile,
            options = PdfExportOptions(annotationsByPage = annotations)
        )

        PDDocument.load(outFile).use { loaded ->
            assertEquals(2, loaded.numberOfPages)
            val extracted = PDFTextStripper().getText(loaded)
            // Texto original preservado (não rasterizado!)
            assertTrue(extracted.contains("Horus Tecnologia - Documento Teste Pagina 1"))
            assertTrue(extracted.contains("Horus Tecnologia - Documento Teste Pagina 2"))
            // Novo texto vetorial pesquisável incorporado
            assertTrue(extracted.contains("Aprovado Horus 2026"))
            // Nota adesiva incorporada como anotação nativa
            assertTrue(loaded.getPage(0).annotations.any { it.contents == "Revisado pelo juridico" })
        }

        val shareUri = operations.exportForSharing(
            sourceUri = Uri.fromFile(sourceFile),
            suggestedFileName = "contrato_assinado.pdf",
            options = PdfExportOptions(annotationsByPage = annotations)
        )
        assertEquals("content", shareUri.scheme)
    }

    // 3. Compartilhamento pelo WhatsApp (Sharesheet ACTION_SEND + MIME + ClipData + Grant URI)
    @Test
    fun test03_compartilhamentoWhatsAppIntent() = runTest {
        val sourceFile = createSamplePdf("whatsapp_doc.pdf", 1)
        val shareUri = operations.prepareOriginalForSharing(Uri.fromFile(sourceFile), "whatsapp_doc.pdf")
        val chooserIntent = PdfDocumentOperations.buildShareChooserIntent(shareUri, "whatsapp_doc.pdf")

        assertEquals(Intent.ACTION_CHOOSER, chooserIntent.action)
        assertTrue((chooserIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)

        @Suppress("DEPRECATION")
        val targetIntent = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertNotNull(targetIntent)
        assertEquals(Intent.ACTION_SEND, targetIntent!!.action)
        assertEquals("application/pdf", targetIntent.type)
        assertNotNull(targetIntent.clipData)
        assertEquals(shareUri, targetIntent.clipData!!.getItemAt(0).uri)
        assertTrue((targetIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
    }

    // 4. Compartilhamento pelo Gmail (EXTRA_SUBJECT + EXTRA_STREAM + application/pdf)
    @Test
    fun test04_compartilhamentoGmailIntent() = runTest {
        val sourceFile = createSamplePdf("proposta_gmail.pdf", 1)
        val shareUri = operations.prepareOriginalForSharing(Uri.fromFile(sourceFile), "proposta_gmail.pdf")
        val chooserIntent = PdfDocumentOperations.buildShareChooserIntent(shareUri, "proposta_gmail.pdf")

        @Suppress("DEPRECATION")
        val targetIntent = chooserIntent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("proposta_gmail.pdf", targetIntent.getStringExtra(Intent.EXTRA_SUBJECT))
        @Suppress("DEPRECATION")
        val streamUri = targetIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals(shareUri, streamUri)
        assertEquals("application/pdf", targetIntent.type)
    }

    // 5. Salvamento em Downloads
    @Test
    fun test05_salvamentoEmDownloads() = runTest {
        val sourceFile = createSamplePdf("fatura.pdf", 2)
        val downloadsDir = File(workDir, "Downloads").apply { mkdirs() }
        val destinationFile = File(downloadsDir, "fatura_salva.pdf")

        operations.exportToUri(
            sourceUri = Uri.fromFile(sourceFile),
            destinationUri = Uri.fromFile(destinationFile),
            options = PdfExportOptions(pageRotations = mapOf(0 to 90))
        )

        assertTrue(destinationFile.exists())
        operations.verifyPdfIntegrity(destinationFile, expectedPageCount = 2)
        PDDocument.load(destinationFile).use { doc ->
            assertEquals(90, doc.getPage(0).rotation)
        }
    }

    // 6. Salvamento no Google Drive por meio do seletor do Android (ACTION_CREATE_DOCUMENT)
    @Test
    fun test06_salvamentoGoogleDriveViaSeletorAndroid() = runTest {
        val contract = ActivityResultContracts.CreateDocument("application/pdf")
        val createIntent = contract.createIntent(context, "relatorio_drive.pdf")

        assertEquals(Intent.ACTION_CREATE_DOCUMENT, createIntent.action)
        assertEquals("application/pdf", createIntent.type)
        assertEquals("relatorio_drive.pdf", createIntent.getStringExtra(Intent.EXTRA_TITLE))

        val sourceFile = createSamplePdf("relatorio_drive_src.pdf", 2)
        val simulatedDriveOutput = File(workDir, "drive_output.pdf")
        operations.exportToUri(
            sourceUri = Uri.fromFile(sourceFile),
            destinationUri = Uri.fromFile(simulatedDriveOutput),
            options = PdfExportOptions()
        )
        operations.verifyPdfIntegrity(simulatedDriveOutput, expectedPageCount = 2)
    }

    // 7. Salvamento com nome diferente
    @Test
    fun test07_salvamentoComNomeDiferente() = runTest {
        val sourceFile = createSamplePdf("minuta_v1.pdf", 2)
        val finalName = PdfDocumentOperations.ensurePdfExtension("minuta_final_assinada")
        assertEquals("minuta_final_assinada.pdf", finalName)

        val destFile = File(workDir, finalName)
        val copyResult = safManager.copyDocumentToUri(Uri.fromFile(sourceFile), Uri.fromFile(destFile))
        assertTrue(copyResult is SafOperationResult.Success)
        assertTrue(destFile.exists())
        assertTrue(sourceFile.exists())
        assertArrayEquals(sha256(sourceFile), sha256(destFile))
    }

    // 8. Arquivos com nomes duplicados (evita substituição acidental)
    @Test
    fun test08_arquivosComNomesDuplicados() {
        val dir = File(workDir, "duplicados").apply { mkdirs() }
        val first = PdfDocumentOperations.resolveUniqueFile(dir, "contrato.pdf")
        first.writeText("v1")

        val second = PdfDocumentOperations.resolveUniqueFile(dir, "contrato.pdf")
        second.writeText("v2")

        val third = PdfDocumentOperations.resolveUniqueFile(dir, "contrato")
        assertEquals("contrato.pdf", first.name)
        assertEquals("contrato (1).pdf", second.name)
        assertEquals("contrato (2).pdf", third.name)
        assertEquals("v1", first.readText())
        assertEquals("v2", second.readText())
    }

    // 9. Documentos grandes (60 páginas em streaming / temp-file-only)
    @Test
    fun test09_documentosGrandes() = runTest {
        val largePdf = createSamplePdf("documento_grande_60p.pdf", 60)
        val outFile = File(workDir, "documento_grande_exportado.pdf")

        operations.exportToUri(
            sourceUri = Uri.fromFile(largePdf),
            destinationUri = Uri.fromFile(outFile),
            options = PdfExportOptions(
                annotationsByPage = mapOf(
                    59 to PageAnnotations(
                        texts = listOf(
                            TextAnnotation(
                                text = "Assinado na pagina 60",
                                xFraction = 0.1f,
                                yFraction = 0.8f,
                                colorArgb = 0xFF1E293B.toInt()
                            )
                        )
                    )
                )
            )
        )

        operations.verifyPdfIntegrity(outFile, expectedPageCount = 60)
    }

    // 10. Documentos somente leitura (oferece fallback automático para cópia sem alterar original)
    @Test
    fun test10_documentosSomenteLeitura() = runTest {
        val readOnlyFile = createSamplePdf("somente_leitura.pdf", 2)
        val originalHash = sha256(readOnlyFile)
        assertTrue(readOnlyFile.setReadOnly())

        try {
            val outcome = operations.saveInPlace(
                sourceUri = Uri.fromFile(readOnlyFile),
                options = PdfExportOptions(pageRotations = mapOf(0 to 90))
            )
            assertTrue(outcome is SaveOutcome.ReadOnlyFallbackRequired)
            assertArrayEquals(originalHash, sha256(readOnlyFile))

            // Também valida URI content:// sem permissão FLAG_SUPPORTS_WRITE
            val readOnlyContentUri = Uri.parse("content://com.horustecnologia.readonly/doc/1")
            val contentOutcome = operations.saveInPlace(
                sourceUri = readOnlyContentUri,
                options = PdfExportOptions(pageRotations = mapOf(0 to 90))
            )
            assertTrue(contentOutcome is SaveOutcome.ReadOnlyFallbackRequired)
        } finally {
            readOnlyFile.setWritable(true)
        }
    }

    // 11. Exportação de páginas selecionadas
    @Test
    fun test11_exportacaoPaginasSelecionadas() = runTest {
        val sourceFile = createSamplePdf("cinco_paginas.pdf", 5)
        val selected = PdfDocumentOperations.parsePageSelection("1, 3-4", totalPages = 5)
        assertEquals(listOf(0, 2, 3), selected)

        val subsetFile = File(workDir, "paginas_1_3_4.pdf")
        operations.exportToUri(
            sourceUri = Uri.fromFile(sourceFile),
            destinationUri = Uri.fromFile(subsetFile),
            options = PdfExportOptions(selectedPageIndices = selected)
        )

        PDDocument.load(subsetFile).use { doc ->
            assertEquals(3, doc.numberOfPages)
            val text = PDFTextStripper().getText(doc)
            assertTrue(text.contains("Pagina 1"))
            assertFalse(text.contains("Pagina 2"))
            assertTrue(text.contains("Pagina 3"))
            assertTrue(text.contains("Pagina 4"))
            assertFalse(text.contains("Pagina 5"))
        }
    }

    // 12. Impressão via Android Print Framework
    @Test
    fun test12_impressaoAndroidPrintFramework() = runTest {
        val sourceFile = createSamplePdf("documento_impressao.pdf", 3)
        val printStagingFile = operations.preparePrintFile(Uri.fromFile(sourceFile), PdfExportOptions())
        assertTrue(printStagingFile.exists())

        val adapter = PdfFilePrintDocumentAdapter(
            pdfFile = printStagingFile,
            documentName = "documento_impressao",
            pageCount = 3,
            deleteAfterFinish = true
        )

        val info = adapter.buildPrintDocumentInfo()
        assertEquals("documento_impressao.pdf", info.name)
        assertEquals(3, info.pageCount)
        assertEquals(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT, info.contentType)

        val printedOutput = File(workDir, "spool_impresso.pdf")
        val completed = printedOutput.outputStream().use { out ->
            adapter.writeToOutputStream(out, CancellationSignal())
        }
        adapter.onFinish()

        assertTrue(completed)
        operations.verifyPdfIntegrity(printedOutput, expectedPageCount = 3)
        assertFalse(printStagingFile.exists())
    }

    // 13. Recuperação após falha durante salvamento (arquivo original intacto)
    @Test
    fun test13_recuperacaoAposFalhaDuranteSalvamento() = runTest {
        val originalFile = createSamplePdf("original_protegido_contra_falha.pdf", 2)
        val originalHash = sha256(originalFile)

        // Simula falha lógica (lista de páginas vazia) durante tentativa de salvamento in-place
        val outcome = operations.saveInPlace(
            sourceUri = Uri.fromFile(originalFile),
            options = PdfExportOptions(selectedPageIndices = emptyList())
        )

        assertTrue(outcome is SaveOutcome.Error)
        assertArrayEquals(originalHash, sha256(originalFile))
        operations.verifyPdfIntegrity(originalFile, expectedPageCount = 2)
    }

    // 14. Preservação do arquivo original após múltiplas operações de cópia/exportação/compartilhamento
    @Test
    fun test14_preservacaoDoArquivoOriginal() = runTest {
        val originalFile = createSamplePdf("original_intocado.pdf", 4)
        val originalHash = sha256(originalFile)

        operations.prepareOriginalForSharing(Uri.fromFile(originalFile), "original_intocado.pdf")
        operations.exportForSharing(
            Uri.fromFile(originalFile),
            "copia_editada.pdf",
            PdfExportOptions(pageRotations = mapOf(0 to 180))
        )
        operations.exportToUri(
            Uri.fromFile(originalFile),
            Uri.fromFile(File(workDir, "copia_parcial.pdf")),
            PdfExportOptions(selectedPageIndices = listOf(0, 1))
        )

        assertArrayEquals(originalHash, sha256(originalFile))
    }

    // 15. Proteção de cópia por senha AES-128 (sem reter senha em texto puro)
    @Test
    fun test15_protecaoPorSenhaAes128() = runTest {
        val originalFile = createSamplePdf("confidencial.pdf", 2)
        val protectedFile = File(workDir, "confidencial_protegido.pdf")
        val passwordChars = "Horus#2026".toCharArray()

        operations.exportToUri(
            sourceUri = Uri.fromFile(originalFile),
            destinationUri = Uri.fromFile(protectedFile),
            options = PdfExportOptions(userPassword = passwordChars)
        )

        // Verifica que o CharArray foi zerado após a operação
        assertTrue(passwordChars.all { it == '\u0000' })

        // Abrir sem senha deve falhar com InvalidPasswordException
        try {
            PDDocument.load(protectedFile).use {
                fail("Esperava InvalidPasswordException ao abrir PDF protegido sem senha.")
            }
        } catch (_: InvalidPasswordException) {
            // Esperado
        }

        // Abrir com a senha correta deve funcionar e preservar todas as páginas
        PDDocument.load(protectedFile, "Horus#2026").use { unlocked ->
            assertEquals(2, unlocked.numberOfPages)
            assertTrue(unlocked.isEncrypted)
        }
    }

    // 16. Busca textual nativa via PDFBox com cache por documento e case sensitivity
    @Test
    fun test16_buscaTextoNativoPdfBoxECache() = runTest {
        val sample = createSamplePdf("busca_nativa.pdf", 3)
        val searcher = com.horustecnologia.pdfsigner.data.pdf.PdfTextSearcher(context)

        val insensitive = searcher.searchInPdf(
            uri = Uri.fromFile(sample),
            query = "horus tecnologia",
            caseSensitive = false,
            includeImageOcr = false
        )
        assertTrue(insensitive.hasExtractableText)
        assertFalse(insensitive.usedOcr)
        assertEquals(3, insensitive.matches.size)
        assertTrue(insensitive.matches.all { !it.fromOcr })

        val sensitiveMiss = searcher.searchInPdf(
            uri = Uri.fromFile(sample),
            query = "horus tecnologia",
            caseSensitive = true,
            includeImageOcr = false
        )
        assertTrue(sensitiveMiss.matches.isEmpty())
    }
}
