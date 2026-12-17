/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable
fun DefaultPdfPromptDialog(
    onDefineNow: () -> Unit,
    onRemindLater: () -> Unit,
    onNeverAskAgain: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onRemindLater,
        icon = {
            Icon(
                imageVector = Icons.Default.PictureAsPdf,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
        },
        title = { Text("Definir como leitor padrão?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Defina o HMRreader PDF como seu aplicativo padrão para abrir documentos PDF automaticamente ao tocar neles em qualquer app."
                )
                Text(
                    text = "Na próxima tela, toque em \"Abrir por padrão\" e selecione \"Sempre\" quando abrir um arquivo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDefineNow,
                modifier = Modifier.testTag("btn_default_pdf_configure")
            ) {
                Text("Configurar agora")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = onNeverAskAgain,
                    modifier = Modifier.testTag("btn_default_pdf_never")
                ) {
                    Text("Não mostrar")
                }
                TextButton(
                    onClick = onRemindLater,
                    modifier = Modifier.testTag("btn_default_pdf_later")
                ) {
                    Text("Depois")
                }
            }
        }
    )
}
