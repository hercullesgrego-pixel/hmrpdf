/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.WavingHand
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.horustecnologia.pdfsigner.ui.theme.HorusNavy

data class TourStep(
    val title: String,
    val description: String,
    val icon: ImageVector,
    val badge: String,
    val alignment: Alignment,
    val pointRight: Boolean
)

@Composable
fun OnboardingTourOverlay(
    onFinishTour: () -> Unit
) {
    val steps = remember {
        listOf(
            TourStep(
                title = "Olá! Eu sou a Helen, sua guia",
                description = "Bem-vindo ao HMRreader PDF da Horus Tecnologia! Vou te mostrar rapidinho como aproveitar cada ferramenta do aplicativo.",
                icon = Icons.Default.WavingHand,
                badge = "Boas-vindas",
                alignment = Alignment.Center,
                pointRight = true
            ),
            TourStep(
                title = "Abra qualquer PDF em segundos",
                description = "Toque em \"Abrir PDF\" para escolher arquivos do celular, cartão SD ou anexos do WhatsApp. Tudo fica salvo nos Recentes e Favoritos.",
                icon = Icons.Default.FolderOpen,
                badge = "Passo 1 de 4",
                alignment = Alignment.BottomCenter,
                pointRight = true
            ),
            TourStep(
                title = "Pesquise em texto e imagens",
                description = "Use a lupa para achar qualquer palavra. O PDF é uma foto ou escaneamento? Ative \"Buscar em imagens (OCR)\" e eu listo cada página encontrada!",
                icon = Icons.Default.ImageSearch,
                badge = "Passo 2 de 4",
                alignment = Alignment.TopCenter,
                pointRight = false
            ),
            TourStep(
                title = "Assine, grife e compartilhe",
                description = "Na barra inferior do leitor você tem Compartilhar, Salvar como, Marca-texto, Caneta e Assinatura manuscrita com poucos toques.",
                icon = Icons.Default.Draw,
                badge = "Passo 3 de 4",
                alignment = Alignment.BottomCenter,
                pointRight = true
            ),
            TourStep(
                title = "Tudo pronto para ler!",
                description = "Suas configurações, tema escuro e este guia ficam sempre acessíveis no ícone de Menu/Configurações.",
                icon = Icons.Default.CheckCircle,
                badge = "Passo 4 de 4",
                alignment = Alignment.Center,
                pointRight = false
            )
        )
    }

    var currentStepIndex by remember { mutableIntStateOf(0) }
    val step = steps[currentStepIndex]
    val isLastStep = currentStepIndex == steps.lastIndex
    val scrimInteractionSource = remember { MutableInteractionSource() }

    BackHandler(onBack = onFinishTour)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(HorusNavy.copy(alpha = 0.72f))
            .clickable(
                interactionSource = scrimInteractionSource,
                indication = null,
                onClick = {}
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(20.dp)
            .testTag("onboarding_tour_overlay")
    ) {
        // Botão Pular no topo direito
        TextButton(
            onClick = onFinishTour,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .testTag("btn_skip_onboarding")
        ) {
            Text(
                text = "Pular tour",
                color = Color.White.copy(alpha = 0.90f),
                fontWeight = FontWeight.Medium
            )
        }

        // Card dinâmico posicionado conforme o passo
        AnimatedContent(
            targetState = step,
            modifier = Modifier
                .align(step.alignment)
                .widthIn(max = 520.dp)
                .padding(vertical = 48.dp),
            label = "tour_step_transition"
        ) { current ->
            Column(
                horizontalAlignment = if (current.pointRight) Alignment.Start else Alignment.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                // Mascote professora apontando a caneta
                ProfessorMascotView(
                    size = 120.dp,
                    pointRight = current.pointRight,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                // Balão / Card de explicação
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = current.icon,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = current.badge,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }

                            // Indicador de bolinhas (progresso)
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                steps.indices.forEach { idx ->
                                    Box(
                                        modifier = Modifier
                                            .height(6.dp)
                                            .width(if (idx == currentStepIndex) 18.dp else 6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (idx == currentStepIndex) {
                                                    MaterialTheme.colorScheme.secondary
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant
                                                }
                                            )
                                    )
                                }
                            }
                        }

                        Text(
                            text = current.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = current.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (currentStepIndex > 0) {
                                TextButton(
                                    onClick = { currentStepIndex-- },
                                    modifier = Modifier.testTag("btn_onboarding_prev")
                                ) {
                                    Text("Anterior")
                                }
                            } else {
                                Spacer(modifier = Modifier.width(1.dp))
                            }

                            Button(
                                onClick = {
                                    if (isLastStep) {
                                        onFinishTour()
                                    } else {
                                        currentStepIndex++
                                    }
                                },
                                shape = CircleShape,
                                modifier = Modifier.testTag("btn_onboarding_next")
                            ) {
                                Text(if (isLastStep) "Começar a usar" else "Próximo")
                            }
                        }
                    }
                }
            }
        }
    }
}
