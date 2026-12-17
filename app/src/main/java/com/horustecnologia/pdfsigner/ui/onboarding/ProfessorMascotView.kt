/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.onboarding

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.horustecnologia.pdfsigner.ui.theme.HorusBlueAccent
import com.horustecnologia.pdfsigner.ui.theme.HorusNavy
import com.horustecnologia.pdfsigner.ui.theme.HorusPdfRed

private object MascotPalette {
    val Blazer = HorusNavy
    val Collar = Color.White
    val Skin = Color(0xFFFCD5B5)
    val Hair = Color(0xFF3E2723)
    val Glasses = HorusBlueAccent
    val Pen = HorusPdfRed
    val PenTip = Color(0xFFFDE047)
    val Blush = Color(0xFFFDA4AF)
}

/**
 * Mascote animada: Professora Helen do HMRreader PDF com caneta apontadora.
 * 100% vetorial e nativa em Compose (zero dependências externas).
 */
@Composable
fun ProfessorMascotView(
    modifier: Modifier = Modifier,
    size: Dp = 136.dp,
    pointRight: Boolean = true
) {
    val infiniteTransition = rememberInfiniteTransition(label = "mascot_anim")

    // Movimento suave de respiração/flutuação
    val bobOffset by infiniteTransition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bob"
    )

    // Movimento do braço apontando a caneta
    val armAngle by infiniteTransition.animateFloat(
        initialValue = if (pointRight) -10f else 10f,
        targetValue = if (pointRight) 8f else -8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "arm_point"
    )

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val yShift = bobOffset * (h / 150f)

        // Sombra suave na base
        drawOval(
            color = Color.Black.copy(alpha = 0.14f),
            topLeft = Offset(w * 0.22f, h * 0.90f),
            size = Size(w * 0.56f, h * 0.08f)
        )

        // Coque do cabelo (atrás da cabeça)
        drawCircle(
            color = MascotPalette.Hair,
            radius = w * 0.11f,
            center = Offset(w * 0.50f, h * 0.15f + yShift)
        )

        // Corpo / Blazer de professora
        drawRoundRect(
            color = MascotPalette.Blazer,
            topLeft = Offset(w * 0.26f, h * 0.50f + yShift),
            size = Size(w * 0.48f, h * 0.38f),
            cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
        )

        // Gola / Blusa branca em V
        val collarPath = Path().apply {
            moveTo(w * 0.41f, h * 0.50f + yShift)
            lineTo(w * 0.59f, h * 0.50f + yShift)
            lineTo(w * 0.50f, h * 0.68f + yShift)
            close()
        }
        drawPath(path = collarPath, color = MascotPalette.Collar)

        // Cabelo lateral / franja
        drawCircle(
            color = MascotPalette.Hair,
            radius = w * 0.21f,
            center = Offset(w * 0.50f, h * 0.33f + yShift)
        )

        // Rosto
        drawCircle(
            color = MascotPalette.Skin,
            radius = w * 0.175f,
            center = Offset(w * 0.50f, h * 0.35f + yShift)
        )

        // Bochechas coradas
        drawCircle(
            color = MascotPalette.Blush.copy(alpha = 0.5f),
            radius = w * 0.032f,
            center = Offset(w * 0.39f, h * 0.39f + yShift)
        )
        drawCircle(
            color = MascotPalette.Blush.copy(alpha = 0.5f),
            radius = w * 0.032f,
            center = Offset(w * 0.61f, h * 0.39f + yShift)
        )

        // Óculos de professora (ciano HMRreader)
        val glassRadius = w * 0.052f
        val glassY = h * 0.34f + yShift
        drawCircle(
            color = MascotPalette.Glasses,
            radius = glassRadius,
            center = Offset(w * 0.43f, glassY),
            style = Stroke(width = w * 0.018f)
        )
        drawCircle(
            color = MascotPalette.Glasses,
            radius = glassRadius,
            center = Offset(w * 0.57f, glassY),
            style = Stroke(width = w * 0.018f)
        )
        // Ponte dos óculos
        drawLine(
            color = MascotPalette.Glasses,
            start = Offset(w * 0.48f, glassY),
            end = Offset(w * 0.52f, glassY),
            strokeWidth = w * 0.016f
        )

        // Olhos
        drawCircle(color = MascotPalette.Blazer, radius = w * 0.018f, center = Offset(w * 0.43f, glassY))
        drawCircle(color = MascotPalette.Blazer, radius = w * 0.018f, center = Offset(w * 0.57f, glassY))

        // Sorriso simpático
        drawArc(
            color = MascotPalette.Blazer,
            startAngle = 15f,
            sweepAngle = 150f,
            useCenter = false,
            topLeft = Offset(w * 0.44f, h * 0.38f + yShift),
            size = Size(w * 0.12f, h * 0.06f),
            style = Stroke(width = w * 0.016f, cap = StrokeCap.Round)
        )

        // Braço animado segurando e apontando a caneta
        val pivot = if (pointRight) {
            Offset(w * 0.70f, h * 0.58f + yShift)
        } else {
            Offset(w * 0.30f, h * 0.58f + yShift)
        }

        rotate(degrees = armAngle, pivot = pivot) {
            val handEnd = if (pointRight) {
                Offset(w * 0.88f, h * 0.44f + yShift)
            } else {
                Offset(w * 0.12f, h * 0.44f + yShift)
            }

            // Manga do blazer
            drawLine(
                color = MascotPalette.Blazer,
                start = pivot,
                end = handEnd,
                strokeWidth = w * 0.085f,
                cap = StrokeCap.Round
            )

            // Mão
            drawCircle(
                color = MascotPalette.Skin,
                radius = w * 0.042f,
                center = handEnd
            )

            // Caneta apontadora (Coral com ponta amarela)
            val penTip = if (pointRight) {
                Offset(w * 0.96f, h * 0.25f + yShift)
            } else {
                Offset(w * 0.04f, h * 0.25f + yShift)
            }
            val penBase = if (pointRight) {
                Offset(w * 0.84f, h * 0.54f + yShift)
            } else {
                Offset(w * 0.16f, h * 0.54f + yShift)
            }

            drawLine(
                color = MascotPalette.Pen,
                start = penBase,
                end = penTip,
                strokeWidth = w * 0.032f,
                cap = StrokeCap.Round
            )
            // Ponta da caneta
            drawCircle(
                color = MascotPalette.PenTip,
                radius = w * 0.018f,
                center = penTip
            )
        }
    }
}
