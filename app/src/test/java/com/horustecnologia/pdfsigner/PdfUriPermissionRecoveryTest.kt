/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.horustecnologia.pdfsigner.data.local.AppDatabase
import com.horustecnologia.pdfsigner.data.local.PdfDocumentEntity
import com.horustecnologia.pdfsigner.data.pdf.InternalPdfStorage
import com.horustecnologia.pdfsigner.data.pdf.PdfEngine
import com.horustecnologia.pdfsigner.data.pdf.PdfTextSearcher
import com.horustecnologia.pdfsigner.data.repository.DocumentAccessCheck
import com.horustecnologia.pdfsigner.data.repository.DocumentOpenOrigin
import com.horustecnologia.pdfsigner.data.repository.DocumentRepository
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

class RevokedPermissionTestProvider : ContentProvider() {
    override fun onCreate(): Boolean = true
    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = throw SecurityException("Permissão revogada pelo provedor.")

    override fun getType(uri: Uri): String = "application/pdf"
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        throw SecurityException("Sem permissão persistente para este URI.")
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PdfUriPermissionRecoveryTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var repository: DocumentRepository
    private lateinit var tempSourceDir: File

    @Before
    fun setup() {
        clearFileProviderCache()
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = DocumentRepository(
            context = context,
            dao = database.documentDao(),
            pdfEngine = PdfEngine(context),
            textSearcher = PdfTextSearcher(context)
        )
        tempSourceDir = File(context.cacheDir, "external_source_${System.nanoTime()}").apply { mkdirs() }
        Robolectric.buildContentProvider(RevokedPermissionTestProvider::class.java)
            .create("com.test.revoked.provider")
    }

    @After
    fun tearDown() {
        database.close()
        tempSourceDir.deleteRecursively()
        File(context.filesDir, "imports").deleteRecursively()
    }

    private fun clearFileProviderCache() {
        runCatching {
            val field = androidx.core.content.FileProvider::class.java.getDeclaredField("sCache")
            field.isAccessible = true
            val cache = field.get(null) as? MutableMap<*, *>
            cache?.clear()
        }
    }

    private fun createValidPdf(fileName: String, bodyText: String = "HMRreader PDF Horus"): File {
        val file = File(tempSourceDir, fileName)
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { stream ->
                stream.beginText()
                stream.setFont(PDType1Font.HELVETICA, 12f)
                stream.newLineAtOffset(72f, 740f)
                stream.showText(bodyText)
                stream.endText()
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun externalIntentImportCopiesToPrivateFileProviderAndSurvivesSourceDeletion() = runTest {
        val whatsappTempFile = createValidPdf("Boleto_WhatsApp.pdf")
        val tempUri = Uri.fromFile(whatsappTempFile)

        val result = repository.prepareDocumentForOpening(
            uri = tempUri,
            origin = DocumentOpenOrigin.EXTERNAL_INTENT
        )
        assertTrue(result.isSuccess)
        val stableUri = result.getOrThrow()

        assertEquals("content", stableUri.scheme)
        assertEquals("${context.packageName}.fileprovider", stableUri.authority)
        assertTrue(InternalPdfStorage.isInternalAppUri(context, stableUri))

        // Simula o app de origem (WhatsApp) revogando/apagando o arquivo temporário
        assertTrue(whatsappTempFile.delete())

        // A cópia privada continua totalmente acessível e editável
        val access = repository.validateDocumentAccess(stableUri)
        assertEquals(DocumentAccessCheck.Accessible, access)

        val caps = repository.inspectCapabilities(stableUri)
        assertTrue(caps.isLocalFile)
        assertTrue(caps.canWrite)
        assertTrue(caps.canRename)
        assertTrue(caps.canDelete)
    }

    @Test
    fun externalIntentImportDeduplicatesIdenticalPdfContent() = runTest {
        val source1 = createValidPdf("Contrato_A.pdf", "Conteudo identico Horus")
        val source2 = File(tempSourceDir, "Contrato_A_copia.pdf")
        source1.copyTo(source2, overwrite = true)

        val firstUri = repository.prepareDocumentForOpening(
            uri = Uri.fromFile(source1),
            origin = DocumentOpenOrigin.EXTERNAL_INTENT
        ).getOrThrow()

        val secondUri = repository.prepareDocumentForOpening(
            uri = Uri.fromFile(source2),
            origin = DocumentOpenOrigin.EXTERNAL_INTENT
        ).getOrThrow()

        assertEquals(firstUri.toString(), secondUri.toString())
    }

    @Test
    fun sanitizeFileNameBlocksPathTraversalAndInvalidPdfIsRejected() = runTest {
        val safe = InternalPdfStorage.buildSafePdfFileName("../../etc/passwd")
        assertFalse(safe.contains(".."))
        assertFalse(safe.contains("/"))
        assertTrue(safe.endsWith(".pdf"))

        val fakePdf = File(tempSourceDir, "not_a_pdf.pdf").apply {
            writeText("Texto simples sem cabecalho PDF")
        }
        val importResult = repository.prepareDocumentForOpening(
            uri = Uri.fromFile(fakePdf),
            origin = DocumentOpenOrigin.EXTERNAL_INTENT
        )
        assertTrue(importResult.isFailure)
    }

    @Test
    fun revokedUriIsMarkedAsPermissionLostAndRelinkMigratesReadingProgress() = runTest {
        val revokedUri = Uri.parse("content://com.test.revoked.provider/documents/contrato_antigo.pdf")
        database.documentDao().upsertDocument(
            PdfDocumentEntity(
                uriString = revokedUri.toString(),
                displayName = "Contrato_Antigo.pdf",
                sizeBytes = 2048L,
                pageCount = 12,
                lastOpenedAt = 1_000L,
                lastReadPage = 7,
                lastZoomScale = 1.8f,
                isFavorite = true,
                hasLostPermission = false
            )
        )

        // 1. Validação na biblioteca detecta SecurityException e marca permissão perdida no Room
        val access = repository.validateDocumentAccess(revokedUri)
        assertTrue(access is DocumentAccessCheck.PermissionLost)

        val markedEntity = database.documentDao().getDocumentByUri(revokedUri.toString())
        assertNotNull(markedEntity)
        assertTrue(markedEntity!!.hasLostPermission)

        // 2. Usuário escolhe o arquivo novamente pelo seletor: progresso e favorito são migrados
        val replacementFile = createValidPdf("Contrato_Antigo.pdf", "Contrato restaurado")
        val replacementUri = Uri.fromFile(replacementFile)
        val relinkedUri = repository.prepareDocumentForOpening(
            uri = replacementUri,
            origin = DocumentOpenOrigin.PICKER,
            relinkFromUri = revokedUri.toString()
        ).getOrThrow()

        assertNull(database.documentDao().getDocumentByUri(revokedUri.toString()))
        val migrated = database.documentDao().getDocumentByUri(relinkedUri.toString())
        assertNotNull(migrated)
        assertFalse(migrated!!.hasLostPermission)
        assertEquals(7, migrated.lastReadPage)
        assertEquals(1.8f, migrated.lastZoomScale, 0.01f)
        assertTrue(migrated.isFavorite)
    }
}
