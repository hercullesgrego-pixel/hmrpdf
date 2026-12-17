/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.reader

import android.graphics.Bitmap
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FilterNone
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.pdfsigner.model.PendingNoteDialog
import com.horustecnologia.pdfsigner.data.local.PdfDocumentEntity
import com.horustecnologia.pdfsigner.data.pdf.DocumentCapabilities
import com.horustecnologia.pdfsigner.data.pdf.PdfDocumentOperations

/**
 * Opções de compartilhamento nativo (A: Original, B: Cópia Modificada, C: Páginas Selecionadas).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareOptionsBottomSheet(
    hasModifications: Boolean,
    pageCount: Int,
    onDismiss: () -> Unit,
    onShareOriginal: () -> Unit,
    onShareModified: () -> Unit,
    onShareSelectedPages: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("share_options_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text(
                text = "Compartilhar PDF",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Envie via WhatsApp, Gmail, Google Drive, Bluetooth ou outro aplicativo",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider()

            ListItem(
                headlineContent = { Text("Compartilhar original", fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("Envia o arquivo original sem nenhuma alteração.") },
                leadingContent = {
                    Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onShareOriginal()
                    }
                    .testTag("share_option_original")
            )

            ListItem(
                headlineContent = { Text("Compartilhar cópia modificada", fontWeight = FontWeight.SemiBold) },
                supportingContent = {
                    Text(
                        if (hasModifications) {
                            "Gera cópia com suas marcações, assinaturas e alterações preservando o texto."
                        } else {
                            "Gera uma cópia independente pronta para envio."
                        }
                    )
                },
                leadingContent = {
                    Icon(Icons.Default.EditNote, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                },
                modifier = Modifier
                    .clickable {
                        onDismiss()
                        onShareModified()
                    }
                    .testTag("share_option_modified")
            )

            if (pageCount > 1) {
                ListItem(
                    headlineContent = { Text("Compartilhar páginas selecionadas", fontWeight = FontWeight.SemiBold) },
                    supportingContent = { Text("Escolha exatamente quais páginas incluir em um novo PDF.") },
                    leadingContent = {
                        Icon(Icons.Default.FilterNone, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                    },
                    modifier = Modifier
                        .clickable {
                            onDismiss()
                            onShareSelectedPages()
                        }
                        .testTag("share_option_selected_pages")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/**
 * Diálogo para Selecionar páginas (exportar/compartilhar subconjunto) e Organizar páginas
 * (reordenar, girar individualmente ou filtrar).
 */
@Composable
fun PageOrganizerDialog(
    pageCount: Int,
    initialRotations: Map<Int, Int>,
    primaryActionLabel: String,
    secondaryActionLabel: String?,
    onDismiss: () -> Unit,
    onPrimaryAction: (selectedOrderedPages: List<Int>, rotations: Map<Int, Int>) -> Unit,
    onSecondaryAction: ((selectedOrderedPages: List<Int>, rotations: Map<Int, Int>) -> Unit)? = null
) {
    val orderedPages = remember(pageCount) {
        mutableStateListOf<Int>().apply { addAll(0 until pageCount) }
    }
    val selectedSet = remember(pageCount) {
        mutableStateMapOf<Int, Boolean>().apply {
            for (i in 0 until pageCount) put(i, true)
        }
    }
    val localRotations = remember(initialRotations) {
        mutableStateMapOf<Int, Int>().apply { putAll(initialRotations) }
    }
    var rangeText by remember { mutableStateOf("1-$pageCount") }
    var rangeError by remember { mutableStateOf<String?>(null) }

    val selectedOrdered = orderedPages.filter { selectedSet[it] == true }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Selecionar e Organizar Páginas") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = rangeText,
                        onValueChange = {
                            rangeText = it
                            rangeError = null
                        },
                        label = { Text("Intervalo (ex: 1, 3-5)") },
                        singleLine = true,
                        isError = rangeError != null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("page_range_input")
                    )
                    TextButton(
                        onClick = {
                            val parsed = PdfDocumentOperations.parsePageSelection(rangeText, pageCount).toSet()
                            if (parsed.isEmpty()) {
                                rangeError = "Intervalo inválido. Use números entre 1 e $pageCount."
                            } else {
                                rangeError = null
                                for (i in 0 until pageCount) {
                                    selectedSet[i] = i in parsed
                                }
                            }
                        }
                    ) {
                        Text("Aplicar")
                    }
                }
                rangeError?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${selectedOrdered.size} de $pageCount selecionada(s)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row {
                        TextButton(onClick = { for (i in 0 until pageCount) selectedSet[i] = true }) {
                            Text("Todas")
                        }
                        TextButton(onClick = { for (i in 0 until pageCount) selectedSet[i] = false }) {
                            Text("Nenhuma")
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(orderedPages, key = { _, pageIdx -> pageIdx }) { pos, pageIdx ->
                        val isChecked = selectedSet[pageIdx] == true
                        val rot = (localRotations[pageIdx] ?: 0) % 360
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    onCheckedChange = { checked -> selectedSet[pageIdx] = checked }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Página ${pageIdx + 1}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (rot != 0) {
                                        Text(
                                            text = "Girada ${rot}°",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { localRotations[pageIdx] = (rot + 90) % 360 }
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Girar página ${pageIdx + 1}")
                                }
                                IconButton(
                                    onClick = {
                                        if (pos > 0) {
                                            val item = orderedPages.removeAt(pos)
                                            orderedPages.add(pos - 1, item)
                                        }
                                    },
                                    enabled = pos > 0
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Mover para cima")
                                }
                                IconButton(
                                    onClick = {
                                        if (pos < orderedPages.lastIndex) {
                                            val item = orderedPages.removeAt(pos)
                                            orderedPages.add(pos + 1, item)
                                        }
                                    },
                                    enabled = pos < orderedPages.lastIndex
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Mover para baixo")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (secondaryActionLabel != null && onSecondaryAction != null) {
                    OutlinedButton(
                        onClick = { onSecondaryAction(selectedOrdered, localRotations.toMap()) },
                        enabled = selectedOrdered.isNotEmpty()
                    ) {
                        Text(secondaryActionLabel)
                    }
                }
                Button(
                    onClick = { onPrimaryAction(selectedOrdered, localRotations.toMap()) },
                    enabled = selectedOrdered.isNotEmpty(),
                    modifier = Modifier.testTag("btn_confirm_page_organizer")
                ) {
                    Text(primaryActionLabel)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

/**
 * Painel de miniaturas para navegação rápida entre páginas do PDF.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThumbnailsBottomSheet(
    pageCount: Int,
    currentPage: Int,
    pageRotations: Map<Int, Int>,
    renderThumb: suspend (Int) -> Bitmap?,
    onSelectPage: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.testTag("thumbnails_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Miniaturas ($pageCount páginas)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
            ) {
                items(pageCount) { pageIdx ->
                    var bmp by remember(pageIdx) { mutableStateOf<Bitmap?>(null) }
                    LaunchedEffect(pageIdx) {
                        bmp = renderThumb(pageIdx)
                    }
                    val isCurrent = pageIdx == currentPage
                    val rotation = (pageRotations[pageIdx] ?: 0).toFloat()

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                onSelectPage(pageIdx)
                                onDismiss()
                            }
                            .padding(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(
                                    width = if (isCurrent) 2.5.dp else 1.dp,
                                    color = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(8.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            val currentBmp = bmp
                            if (currentBmp != null && !currentBmp.isRecycled) {
                                Image(
                                    bitmap = currentBmp.asImageBitmap(),
                                    contentDescription = "Miniatura página ${pageIdx + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { rotationZ = rotation }
                                )
                            } else {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Pág. ${pageIdx + 1}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                            color = if (isCurrent) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

/**
 * Diálogo de proteção de cópia PDF por senha AES-128 (sem armazenar senha em texto puro).
 */
@Composable
fun ProtectPdfDialog(
    onDismiss: () -> Unit,
    onSaveProtectedCopy: (CharArray) -> Unit,
    onShareProtectedCopy: (CharArray) -> Unit
) {
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val tooShort = password.isNotEmpty() && password.length < 4
    val mismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    val isValid = password.length >= 4 && password == confirmPassword

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Proteger Cópia com Senha") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Gera uma nova cópia criptografada (AES-128) sem alterar o documento original. A senha não é armazenada pelo aplicativo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text("Definir senha (mín. 4 caracteres)") },
                    singleLine = true,
                    isError = tooShort,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Mostrar ou ocultar senha"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protect_password_input")
                )
                OutlinedTextField(
                    value = confirmPassword,
                    onValueChange = { confirmPassword = it },
                    label = { Text("Confirmar senha") },
                    singleLine = true,
                    isError = mismatch,
                    supportingText = {
                        when {
                            tooShort -> Text("Use pelo menos 4 caracteres.")
                            mismatch -> Text("As senhas não coincidem.")
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("protect_confirm_password_input")
                )
                Text(
                    text = "Aviso: Proteção por senha restringe a abertura do PDF, mas é diferente de uma assinatura digital certificada (ICP-Brasil).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val chars = password.toCharArray()
                        password = ""
                        confirmPassword = ""
                        onShareProtectedCopy(chars)
                    },
                    enabled = isValid
                ) {
                    Text("Compartilhar")
                }
                Button(
                    onClick = {
                        val chars = password.toCharArray()
                        password = ""
                        confirmPassword = ""
                        onSaveProtectedCopy(chars)
                    },
                    enabled = isValid,
                    modifier = Modifier.testTag("btn_save_protected_pdf")
                ) {
                    Text("Salvar cópia")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                password = ""
                confirmPassword = ""
                onDismiss()
            }) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
fun StickyNoteDialog(
    pending: PendingNoteDialog,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var content by remember(pending) { mutableStateOf(pending.initialContent) }
    val title = if (pending.isComment) "Adicionar Comentário" else "Nota Adesiva"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                placeholder = { Text("Digite sua observação...") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sticky_note_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(content) },
                enabled = content.isNotBlank()
            ) {
                Text("Salvar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
fun ReaderDocumentInfoDialog(
    document: PdfDocumentEntity?,
    pageCount: Int,
    currentPage: Int,
    capabilities: DocumentCapabilities?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Informações do Documento") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Nome: ${document?.displayName ?: "Documento PDF"}", fontWeight = FontWeight.Medium)
                Text("Páginas: $pageCount")
                if (document != null && document.sizeBytes > 0) {
                    Text("Tamanho: ${Formatter.formatShortFileSize(context, document.sizeBytes)}")
                }
                Text("Página atual: ${currentPage + 1} de $pageCount")
                if (document != null) {
                    Text("Último acesso: ${DateUtils.getRelativeTimeSpanString(document.lastOpenedAt)}")
                }
                if (capabilities != null) {
                    val writeStatus = if (capabilities.canWrite) "Leitura e escrita" else "Somente leitura (salva como cópia)"
                    Text("Permissão do provedor: $writeStatus", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fechar") }
        }
    )
}
