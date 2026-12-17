package com.example.pdfsigner.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Creates a realistic 3-page Brazilian Portuguese service contract PDF locally
 * so users can immediately test signing, adding text, drawing, zooming, and exporting.
 */
object SamplePdfGenerator {

    private const val PAGE_WIDTH = 595   // A4 at 72 dpi
    private const val PAGE_HEIGHT = 842

    suspend fun createSampleContractPdf(context: Context): File = withContext(Dispatchers.IO) {
        val file = File(context.cacheDir, "Contrato_Servicos_Exemplo.pdf")
        val document = PdfDocument()

        try {
            drawPage1(document)
            drawPage2(document)
            drawPage3(document)

            FileOutputStream(file).use { fos ->
                document.writeTo(fos)
            }
        } finally {
            document.close()
        }

        file
    }

    private fun drawPage1(document: PdfDocument) {
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 1).create()
        val page = document.startPage(pageInfo)
        val c = page.canvas

        drawHeader(c, "CONTRATO DE PRESTAÇÃO DE SERVIÇOS", "Documento Modelo • Ref. Nº 2026/084")

        var y = 148f
        y = drawSectionTitle(c, "IDENTIFICAÇÃO DAS PARTES", y)
        y = drawParagraph(
            c,
            "CONTRATANTE: Empresa Horizonte Digital Ltda., pessoa jurídica de direito privado, " +
                "inscrita no CNPJ sob o nº 12.345.678/0001-90, com sede na Av. Paulista, 1450, " +
                "Bela Vista, São Paulo - SP, doravante denominada simplesmente CONTRATANTE.",
            y
        )
        y += 10f
        y = drawParagraph(
            c,
            "CONTRATADA: Studio Criativo Sul Serviços Técnicos ME, inscrita no CNPJ sob o nº " +
                "98.765.432/0001-10, representada na forma de seu contrato social, doravante " +
                "denominada simplesmente CONTRATADA.",
            y
        )

        y += 22f
        y = drawSectionTitle(c, "CLÁUSULA 1ª — DO OBJETO", y)
        y = drawParagraph(
            c,
            "O presente instrumento tem por objeto a prestação de serviços especializados de " +
                "consultoria em design de produto, arquitetura de interfaces móveis e revisão " +
                "técnica de documentação digital, conforme cronograma acordado entre as partes.",
            y
        )
        y += 8f
        y = drawParagraph(
            c,
            "Parágrafo Único: Quaisquer demandas adicionais não previstas no escopo inicial " +
                "deverão ser formalizadas mediante termo aditivo assinado por ambos os representantes.",
            y
        )

        y += 22f
        y = drawSectionTitle(c, "CLÁUSULA 2ª — DO PRAZO E ENTREGAS", y)
        y = drawParagraph(
            c,
            "Este contrato vigorará pelo prazo determinado de 90 (noventa) dias corridos, " +
                "contados a partir da data de sua assinatura eletrônica ou manuscrita, podendo ser " +
                "prorrogado por comum acordo.",
            y
        )
        y += 8f
        y = drawParagraph(
            c,
            "As entregas intermediárias serão disponibilizadas quinzenalmente em formato digital " +
                "para validação da CONTRATANTE em até 5 (cinco) dias úteis.",
            y
        )

        drawFooter(c, 1, 3)
        document.finishPage(page)
    }

    private fun drawPage2(document: PdfDocument) {
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 2).create()
        val page = document.startPage(pageInfo)
        val c = page.canvas

        drawMiniHeader(c, "Contrato de Prestação de Serviços • Ref. Nº 2026/084")

        var y = 104f
        y = drawSectionTitle(c, "CLÁUSULA 3ª — DA REMUNERAÇÃO E PAGAMENTO", y)
        y = drawParagraph(
            c,
            "Pelos serviços efetivamente prestados, a CONTRATANTE pagará à CONTRATADA o valor " +
                "global de R$ 18.000,00 (dezoito mil reais), dividido em 3 (três) parcelas mensais " +
                "iguais de R$ 6.000,00, mediante emissão de Nota Fiscal de Serviços.",
            y
        )

        y += 22f
        y = drawSectionTitle(c, "CLÁUSULA 4ª — DA CONFIDENCIALIDADE E LGPD", y)
        y = drawParagraph(
            c,
            "As partes comprometem-se a manter absoluto sigilo sobre dados estratégicos, código-" +
                "fonte, documentos comerciais e informações pessoais tratadas durante a execução " +
                "deste contrato, observando integralmente a Lei nº 13.709/2018 (LGPD).",
            y
        )

        y += 22f
        y = drawSectionTitle(c, "CLÁUSULA 5ª — DAS OBRIGAÇÕES DAS PARTES", y)
        y = drawParagraph(
            c,
            "I. Compete à CONTRATADA executar os trabalhos com rigor técnico, pontualidade e " +
                "transparência, comunicando eventuais impedimentos com antecedência mínima de 48h.",
            y
        )
        y += 8f
        y = drawParagraph(
            c,
            "II. Compete à CONTRATANTE fornecer acessos, materiais de referência e aprovações " +
                "necessárias dentro dos prazos previstos no cronograma.",
            y
        )

        y += 26f
        y = drawSectionTitle(c, "ANOTAÇÕES E OBSERVAÇÕES COMPLEMENTARES", y)
        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val boxStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val notesRect = RectF(48f, y + 6f, PAGE_WIDTH - 48f, y + 170f)
        c.drawRoundRect(notesRect, 8f, 8f, boxPaint)
        c.drawRoundRect(notesRect, 8f, 8f, boxStroke)

        val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }
        c.drawText("Espaço reservado para observações (use 'Adicionar Texto' ou 'Desenhar')", 62f, y + 28f, hintPaint)

        drawFooter(c, 2, 3)
        document.finishPage(page)
    }

    private fun drawPage3(document: PdfDocument) {
        val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, 3).create()
        val page = document.startPage(pageInfo)
        val c = page.canvas

        drawMiniHeader(c, "Contrato de Prestação de Serviços • Ref. Nº 2026/084")

        var y = 104f
        y = drawSectionTitle(c, "CLÁUSULA 6ª — DA RESCISÃO E DO FORO", y)
        y = drawParagraph(
            c,
            "O presente contrato poderá ser rescindido por qualquer das partes mediante aviso " +
                "prévio por escrito com antecedência mínima de 15 (quinze) dias, sem prejuízo do " +
                "pagamento proporcional aos serviços já executados até a data do encerramento.",
            y
        )
        y += 10f
        y = drawParagraph(
            c,
            "Fica eleito o Foro da Comarca de São Paulo - SP para dirimir quaisquer questões " +
                "oriundas deste instrumento, renunciando as partes a qualquer outro.",
            y
        )

        y += 28f
        y = drawParagraph(
            c,
            "E, por estarem assim justas e contratadas, as partes assinam o presente documento " +
                "em meio digital com plena validade jurídica.",
            y
        )

        y += 38f
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 12f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        c.drawText("São Paulo, ______ de ________________________ de 2026.", 48f, y, datePaint)

        // Signature zones
        val zoneFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val zoneStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            strokeWidth = 1.2f
        }
        val labelBold = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val labelSub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 10f
        }

        val sigBox1 = RectF(48f, y + 44f, PAGE_WIDTH - 48f, y + 186f)
        c.drawRoundRect(sigBox1, 8f, 8f, zoneFill)
        c.drawRoundRect(sigBox1, 8f, 8f, zoneStroke)
        c.drawLine(76f, sigBox1.bottom - 44f, PAGE_WIDTH - 76f, sigBox1.bottom - 44f, linePaint)
        c.drawText("CONTRATANTE — Empresa Horizonte Digital Ltda.", 76f, sigBox1.bottom - 26f, labelBold)
        c.drawText("Assine acima utilizando o botão 'Assinar'", 76f, sigBox1.bottom - 12f, labelSub)

        val sigBox2 = RectF(48f, sigBox1.bottom + 28f, PAGE_WIDTH - 48f, sigBox1.bottom + 170f)
        c.drawRoundRect(sigBox2, 8f, 8f, zoneFill)
        c.drawRoundRect(sigBox2, 8f, 8f, zoneStroke)
        c.drawLine(76f, sigBox2.bottom - 44f, PAGE_WIDTH - 76f, sigBox2.bottom - 44f, linePaint)
        c.drawText("CONTRATADA — Studio Criativo Sul Serviços Técnicos ME", 76f, sigBox2.bottom - 26f, labelBold)
        c.drawText("Assinatura do representante legal", 76f, sigBox2.bottom - 12f, labelSub)

        drawFooter(c, 3, 3)
        document.finishPage(page)
    }

    private fun drawHeader(c: Canvas, title: String, subtitle: String) {
        val bgPaint = Paint().apply { color = Color.parseColor("#1E293B") }
        c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 110f, bgPaint)

        val accentPaint = Paint().apply { color = Color.parseColor("#16A34A") }
        c.drawRect(0f, 105f, PAGE_WIDTH.toFloat(), 110f, accentPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 11f
        }
        c.drawText(title, 48f, 56f, titlePaint)
        c.drawText(subtitle, 48f, 80f, subPaint)
    }

    private fun drawMiniHeader(c: Canvas, text: String) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 10f
        }
        val rulePaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }
        c.drawText(text, 48f, 52f, paint)
        c.drawLine(48f, 64f, PAGE_WIDTH - 48f, 64f, rulePaint)
    }

    private fun drawSectionTitle(c: Canvas, title: String, y: Float): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        c.drawText(title, 48f, y, paint)
        return y + 20f
    }

    private fun drawParagraph(c: Canvas, text: String, startY: Float): Float {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val maxWidth = PAGE_WIDTH - 96f
        val words = text.split(" ")
        val lineBuilder = StringBuilder()
        var currentY = startY
        val lineHeight = 17f

        for (word in words) {
            val candidate = if (lineBuilder.isEmpty()) word else "$lineBuilder $word"
            if (paint.measureText(candidate) > maxWidth && lineBuilder.isNotEmpty()) {
                c.drawText(lineBuilder.toString(), 48f, currentY, paint)
                currentY += lineHeight
                lineBuilder.clear()
                lineBuilder.append(word)
            } else {
                lineBuilder.clear()
                lineBuilder.append(candidate)
            }
        }
        if (lineBuilder.isNotEmpty()) {
            c.drawText(lineBuilder.toString(), 48f, currentY, paint)
            currentY += lineHeight
        }
        return currentY
    }

    private fun drawFooter(c: Canvas, pageNum: Int, totalPages: Int) {
        val rulePaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#94A3B8")
            textSize = 9.5f
        }
        c.drawLine(48f, PAGE_HEIGHT - 54f, PAGE_WIDTH - 48f, PAGE_HEIGHT - 54f, rulePaint)
        c.drawText("AssinaPDF • Documento de Demonstração", 48f, PAGE_HEIGHT - 34f, textPaint)
        val pageLabel = "Página $pageNum de $totalPages"
        val textW = textPaint.measureText(pageLabel)
        c.drawText(pageLabel, PAGE_WIDTH - 48f - textW, PAGE_HEIGHT - 34f, textPaint)
    }
}
