/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.data.pdf

import android.content.Context
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Adaptador nativo do Android Print Framework que transmite o PDF em streaming
 * sem carregar o documento inteiro na memória, respeitando intervalo de páginas,
 * cópias, cor e orientação escolhidos pelo usuário na tela do sistema.
 */
class PdfFilePrintDocumentAdapter(
    private val pdfFile: File,
    private val documentName: String,
    private val pageCount: Int,
    private val deleteAfterFinish: Boolean = true
) : PrintDocumentAdapter() {

    internal fun buildPrintDocumentInfo(): PrintDocumentInfo {
        return PrintDocumentInfo.Builder(
            PdfDocumentOperations.ensurePdfExtension(documentName)
        )
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(if (pageCount > 0) pageCount else PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
            .build()
    }

    internal fun writeToOutputStream(
        output: java.io.OutputStream,
        cancellationSignal: CancellationSignal? = null
    ): Boolean {
        FileInputStream(pdfFile).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                if (cancellationSignal?.isCanceled == true) {
                    return false
                }
                val read = input.read(buffer)
                if (read <= 0) break
                output.write(buffer, 0, read)
            }
            output.flush()
        }
        return true
    }

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }

        callback.onLayoutFinished(buildPrintDocumentInfo(), oldAttributes != newAttributes)
    }

    override fun onWrite(
        pages: Array<out PageRange>,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }

        try {
            val completed = FileOutputStream(destination.fileDescriptor).use { output ->
                writeToOutputStream(output, cancellationSignal)
            }
            if (completed) {
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } else {
                callback.onWriteCancelled()
            }
        } catch (e: Exception) {
            callback.onWriteFailed(e.localizedMessage ?: "Falha ao enviar documento para impressão.")
        }
    }

    override fun onFinish() {
        super.onFinish()
        if (deleteAfterFinish && pdfFile.exists()) {
            pdfFile.delete()
        }
    }

    companion object {
        fun launchNativePrint(
            context: Context,
            pdfFile: File,
            jobName: String,
            pageCount: Int,
            deleteAfterFinish: Boolean = true
        ): Boolean {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                ?: return false
            val adapter = PdfFilePrintDocumentAdapter(
                pdfFile = pdfFile,
                documentName = jobName,
                pageCount = pageCount,
                deleteAfterFinish = deleteAfterFinish
            )
            val attributes = PrintAttributes.Builder()
                .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                .build()
            printManager.print(jobName, adapter, attributes)
            return true
        }
    }
}
