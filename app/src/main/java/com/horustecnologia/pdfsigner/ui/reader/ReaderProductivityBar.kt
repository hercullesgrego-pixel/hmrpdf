/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.reader

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LineWeight
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SaveAs
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pdfsigner.model.EditorMode

enum class ReaderToolAction {
    SAVE,
    UNDERLINE,
    STRIKETHROUGH,
    COMMENT,
    STICKY_NOTE,
    ERASER,
    ADD_TEXT,
    FILL_FORM,
    ROTATE_PAGE,
    THUMBNAILS,
    DOCUMENT_INFO,
    PRINT,
    PROTECT_PDF,
    ORGANIZE_PAGES
}

private data class DrawerToolItem(
    val action: ReaderToolAction,
    val label: String,
    val icon: ImageVector,
    val isActive: Boolean = false
)

/**
 * Barra inferior fixa do leitor com:
 * - Sub-barra contextual de cores, espessura, Desfazer/Refazer e Concluir edição;
 * - Área expansível "FERRAMENTAS" em grade de 4 colunas + "Salvar no original";
 * - 6 ferramentas prioritárias (Compartilhar, Salvar como, Marca-texto, Caneta, Assinatura, Pesquisar)
 *   e o botão adicional FERRAMENTAS.
 */
@Composable
fun ReaderProductivityBottomBar(
    currentPage: Int,
    pageCount: Int,
    editorMode: EditorMode,
    selectedColorArgb: Int,
    canUndo: Boolean,
    canRedo: Boolean,
    isSearchVisible: Boolean,
    hasUnsavedChanges: Boolean,
    onChangeColor: (Int) -> Unit,
    onCycleStrokeWidth: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onFinishEditing: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onShare: () -> Unit,
    onSaveAs: () -> Unit,
    onHighlighter: () -> Unit,
    onPen: () -> Unit,
    onSignature: () -> Unit,
    onSearch: () -> Unit,
    onToolAction: (ReaderToolAction) -> Unit,
    modifier: Modifier = Modifier
) {
    var toolsExpanded by remember { mutableStateOf(false) }

    BackHandler(enabled = toolsExpanded) {
        toolsExpanded = false
    }

    val availableColors = remember {
        listOf(
            android.graphics.Color.rgb(220, 38, 38),   // Vermelho
            android.graphics.Color.rgb(37, 99, 235),   // Azul
            android.graphics.Color.rgb(250, 204, 21),  // Amarelo Marca-texto
            android.graphics.Color.rgb(22, 163, 74),   // Verde
            android.graphics.Color.rgb(15, 23, 42)     // Grafite
        )
    }

    val extraTools = listOf(
        DrawerToolItem(ReaderToolAction.UNDERLINE, "Sublinhado", Icons.Default.FormatUnderlined, editorMode == EditorMode.UNDERLINE),
        DrawerToolItem(ReaderToolAction.STRIKETHROUGH, "Tachado", Icons.Default.FormatStrikethrough, editorMode == EditorMode.STRIKETHROUGH),
        DrawerToolItem(ReaderToolAction.COMMENT, "Comentários", Icons.AutoMirrored.Filled.Comment, editorMode == EditorMode.COMMENT),
        DrawerToolItem(ReaderToolAction.STICKY_NOTE, "Notas adesivas", Icons.AutoMirrored.Filled.StickyNote2, editorMode == EditorMode.STICKY_NOTE),
        DrawerToolItem(ReaderToolAction.ERASER, "Borracha", Icons.Default.AutoFixNormal, editorMode == EditorMode.ERASER),
        DrawerToolItem(ReaderToolAction.ADD_TEXT, "Inserir texto", Icons.Default.TextFields, editorMode == EditorMode.ADD_TEXT),
        DrawerToolItem(ReaderToolAction.FILL_FORM, "Formulário", Icons.Default.EditNote, editorMode == EditorMode.FILL_FORM),
        DrawerToolItem(ReaderToolAction.ROTATE_PAGE, "Girar página", Icons.AutoMirrored.Filled.RotateRight),
        DrawerToolItem(ReaderToolAction.THUMBNAILS, "Miniaturas", Icons.Default.GridView),
        DrawerToolItem(ReaderToolAction.DOCUMENT_INFO, "Informações", Icons.Default.Info),
        DrawerToolItem(ReaderToolAction.PRINT, "Imprimir", Icons.Default.Print),
        DrawerToolItem(ReaderToolAction.PROTECT_PDF, "Proteger PDF", Icons.Default.Lock),
        DrawerToolItem(ReaderToolAction.ORGANIZE_PAGES, "Organizar págs.", Icons.Default.ContentCopy)
    )

    val selectedRgb = selectedColorArgb and 0x00FFFFFF

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Sub-barra contextual de cor, espessura e Desfazer/Refazer quando uma ferramenta está ativa
            AnimatedVisibility(visible = editorMode != EditorMode.READ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                        .testTag("contextual_edit_subbar"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        availableColors.forEachIndexed { idx, argb ->
                            val isSelected = (argb and 0x00FFFFFF) == selectedRgb
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { onChangeColor(argb) }
                                    .padding(3.dp)
                                    .testTag("color_swatch_$idx")
                            ) {
                                if (isSelected) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.4f))
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onUndo,
                            enabled = canUndo,
                            modifier = Modifier.testTag("subbar_undo")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Undo,
                                contentDescription = "Desfazer",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onRedo,
                            enabled = canRedo,
                            modifier = Modifier.testTag("subbar_redo")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Redo,
                                contentDescription = "Refazer",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onCycleStrokeWidth,
                            modifier = Modifier.testTag("subbar_stroke_width")
                        ) {
                            Icon(
                                Icons.Default.LineWeight,
                                contentDescription = "Espessura do traço",
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onFinishEditing,
                            modifier = Modifier.testTag("subbar_finish_edit")
                        ) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = "Concluir edição",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Área expansível "FERRAMENTAS" em grade de 4 colunas
            AnimatedVisibility(visible = toolsExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .testTag("reader_tools_drawer")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Todas as Ferramentas",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        TextButton(
                            onClick = {
                                toolsExpanded = false
                                onToolAction(ReaderToolAction.SAVE)
                            },
                            modifier = Modifier.testTag("drawer_save_direct")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Salvar no original")
                        }
                    }

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(4),
                        modifier = Modifier.heightIn(max = 240.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(extraTools, key = { it.action.name }) { item ->
                            val bgColor = if (item.isActive) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                Color.Transparent
                            }
                            Column(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bgColor)
                                    .clickable {
                                        toolsExpanded = false
                                        onToolAction(item.action)
                                    }
                                    .padding(vertical = 8.dp, horizontal = 4.dp)
                                    .testTag("sheet_tool_${item.action.name.lowercase()}"),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = item.label,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            if (pageCount > 0) {
                LinearProgressIndicator(
                    progress = { (currentPage + 1).toFloat() / pageCount.toFloat().coerceAtLeast(1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            // Barra Inferior Fixa com as 6 ferramentas prioritárias + Botão FERRAMENTAS
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // 1. Compartilhar
                QuickToolButton(
                    label = "Compartilhar",
                    icon = Icons.Default.Share,
                    active = false,
                    testTag = "tool_share",
                    onClick = {
                        toolsExpanded = false
                        onShare()
                    }
                )

                // 2. Salvar como
                QuickToolButton(
                    label = "Salvar como",
                    icon = Icons.Default.SaveAs,
                    active = hasUnsavedChanges,
                    accentDot = hasUnsavedChanges,
                    testTag = "tool_save_as",
                    onClick = {
                        toolsExpanded = false
                        onSaveAs()
                    }
                )

                // 3. Marca-texto
                QuickToolButton(
                    label = "Marca-texto",
                    icon = Icons.Default.BorderColor,
                    active = editorMode == EditorMode.HIGHLIGHTER,
                    testTag = "tool_highlighter",
                    onClick = {
                        toolsExpanded = false
                        onHighlighter()
                    }
                )

                // 4. Caneta
                QuickToolButton(
                    label = "Caneta",
                    icon = Icons.Default.Draw,
                    active = editorMode == EditorMode.PEN || editorMode == EditorMode.DRAW,
                    testTag = "tool_pen",
                    onClick = {
                        toolsExpanded = false
                        onPen()
                    }
                )

                // 5. Assinatura
                QuickToolButton(
                    label = "Assinatura",
                    icon = Icons.Default.Gesture,
                    active = editorMode == EditorMode.SIGN,
                    testTag = "tool_signature",
                    onClick = {
                        toolsExpanded = false
                        onSignature()
                    }
                )

                // 6. Pesquisar
                QuickToolButton(
                    label = "Pesquisar",
                    icon = Icons.Default.Search,
                    active = isSearchVisible,
                    testTag = "tool_search",
                    onClick = {
                        toolsExpanded = false
                        onSearch()
                    }
                )

                // Botão adicional FERRAMENTAS
                QuickToolButton(
                    label = "FERRAMENTAS",
                    icon = if (toolsExpanded) Icons.Default.ExpandMore else Icons.Default.Apps,
                    active = toolsExpanded || editorMode in setOf(
                        EditorMode.UNDERLINE,
                        EditorMode.STRIKETHROUGH,
                        EditorMode.COMMENT,
                        EditorMode.STICKY_NOTE,
                        EditorMode.ERASER,
                        EditorMode.ADD_TEXT,
                        EditorMode.FILL_FORM
                    ),
                    testTag = "tool_more_tools",
                    onClick = { toolsExpanded = !toolsExpanded }
                )

                if (pageCount > 1) {
                    IconButton(
                        onClick = onPrevPage,
                        enabled = currentPage > 0,
                        modifier = Modifier.testTag("btn_prev_page")
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Página anterior")
                    }
                    IconButton(
                        onClick = onNextPage,
                        enabled = currentPage < pageCount - 1,
                        modifier = Modifier.testTag("btn_next_page")
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Próxima página")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickToolButton(
    label: String,
    icon: ImageVector,
    active: Boolean,
    testTag: String,
    accentDot: Boolean = false,
    onClick: () -> Unit
) {
    val containerColor = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val contentColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .widthIn(min = 66.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp)
            .testTag(testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(21.dp)
            )
            if (accentDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(7.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.tertiary)
                )
            }
        }
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
