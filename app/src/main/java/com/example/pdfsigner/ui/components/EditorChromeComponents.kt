package com.example.pdfsigner.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.pdfsigner.model.EditorMode
import com.example.ui.theme.BannerDarkScrim
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.EmeraldSave
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InkBlue
import com.example.ui.theme.InkCrimson
import com.example.ui.theme.InkEmerald
import com.example.ui.theme.InkHighlighterYellow
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SlateTopBar
import com.example.ui.theme.SlateTopBarElevated
import kotlin.math.roundToInt

@Composable
fun PdfTopBar(
    hasDocument: Boolean,
    currentPageIndex: Int,
    pageCount: Int,
    canGoPrev: Boolean,
    canGoNext: Boolean,
    canUndo: Boolean,
    zoomScale: Float,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onUndo: () -> Unit,
    onResetZoom: () -> Unit,
    onAboutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = SlateTopBar,
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .height(60.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = onPrevPage,
                enabled = canGoPrev,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color.White,
                    disabledContentColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier.testTag("btn_prev_page")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_prev_page),
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.action_prev_page),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (hasDocument) {
                        stringResource(R.string.page_indicator_format, currentPageIndex + 1, pageCount)
                    } else {
                        stringResource(R.string.page_indicator_empty)
                    },
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontFamily = if (hasDocument) JetBrainsMonoFamily else MaterialTheme.typography.titleSmall.fontFamily
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("tv_page_indicator")
                )
                if (hasDocument && zoomScale > 1.03f) {
                    Surface(
                        color = SlateTopBarElevated,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .padding(top = 2.dp)
                            .clickable(onClick = onResetZoom)
                            .testTag("btn_reset_zoom")
                    ) {
                        Text(
                            text = "${(zoomScale * 100).roundToInt()}% • 1x",
                            color = Color(0xFF93C5FD),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            TextButton(
                onClick = onNextPage,
                enabled = canGoNext,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                colors = ButtonDefaults.textButtonColors(
                    contentColor = Color.White,
                    disabledContentColor = Color.White.copy(alpha = 0.35f)
                ),
                modifier = Modifier.testTag("btn_next_page")
            ) {
                Text(
                    text = stringResource(R.string.action_next_page),
                    style = MaterialTheme.typography.labelLarge
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.cd_next_page),
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = onUndo,
                enabled = canUndo,
                modifier = Modifier.testTag("btn_undo")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Undo,
                    contentDescription = stringResource(R.string.cd_undo),
                    tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onAboutClick,
                modifier = Modifier.testTag("btn_about")
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = stringResource(R.string.cd_about_app),
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun ModeHintBanner(
    editorMode: EditorMode,
    onReturnToRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    val label = when (editorMode) {
        EditorMode.READ -> stringResource(R.string.mode_read_banner)
        EditorMode.HIGHLIGHTER -> "Modo: Marca-texto (Deslize sobre o texto)"
        EditorMode.PEN, EditorMode.DRAW -> stringResource(R.string.mode_draw_banner)
        EditorMode.SIGN -> stringResource(R.string.mode_sign_banner)
        EditorMode.UNDERLINE -> "Modo: Sublinhado (Arraste sob o texto)"
        EditorMode.STRIKETHROUGH -> "Modo: Tachado (Arraste sobre o texto)"
        EditorMode.COMMENT -> "Modo: Comentário (Toque na página)"
        EditorMode.STICKY_NOTE -> "Modo: Nota adesiva (Toque na página)"
        EditorMode.ERASER -> "Modo: Borracha (Toque em uma marcação)"
        EditorMode.ADD_TEXT -> stringResource(R.string.mode_text_banner)
        EditorMode.FILL_FORM -> "Modo: Formulário (Toque no campo para preencher)"
    }

    val icon = when (editorMode) {
        EditorMode.READ -> Icons.Default.TouchApp
        EditorMode.HIGHLIGHTER -> Icons.Default.Highlight
        EditorMode.SIGN -> Icons.Default.Draw
        EditorMode.ADD_TEXT, EditorMode.FILL_FORM -> Icons.Default.TextFields
        else -> Icons.Default.Brush
    }

    Surface(
        color = BannerDarkScrim,
        shape = RoundedCornerShape(999.dp),
        shadowElevation = 4.dp,
        modifier = modifier.testTag("tv_mode_banner")
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = if (editorMode != EditorMode.READ) 6.dp else 14.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (editorMode == EditorMode.READ) Color(0xFF93C5FD) else Color(0xFF4ADE80),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium
            )
            if (editorMode != EditorMode.READ) {
                Surface(
                    color = Color.White.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(999.dp),
                    modifier = Modifier
                        .clickable(onClick = onReturnToRead)
                        .testTag("btn_mode_done")
                ) {
                    Text(
                        text = stringResource(R.string.draw_done),
                        color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DrawOptionsToolbar(
    visible: Boolean,
    selectedColorArgb: Int,
    strokeWidthFraction: Float,
    isHighlighter: Boolean,
    onSelectStyle: (Int, Float, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val penColors = listOf(
                    InkBlack to "Preto",
                    InkBlue to "Azul",
                    InkCrimson to "Vermelho",
                    InkEmerald to "Verde"
                )
                penColors.forEach { (color, name) ->
                    val argb = color.toArgb()
                    val selected = !isHighlighter && selectedColorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable {
                                onSelectStyle(
                                    argb,
                                    if (isHighlighter) 0.0055f else strokeWidthFraction,
                                    false
                                )
                            }
                            .testTag("draw_color_$name"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .background(color, CircleShape)
                                .then(
                                    if (selected) {
                                        Modifier.border(2.5.dp, CobaltAccent, CircleShape)
                                    } else {
                                        Modifier.border(1.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = name,
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                // Highlighter toggle
                val highlighterArgb = InkHighlighterYellow.toArgb()
                IconButton(
                    onClick = {
                        if (isHighlighter) {
                            onSelectStyle(InkBlue.toArgb(), 0.0055f, false)
                        } else {
                            onSelectStyle(highlighterArgb, 0.028f, true)
                        }
                    },
                    modifier = Modifier.testTag("btn_highlighter_toggle")
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .background(
                                color = if (isHighlighter) Color(0xFFFEF08A) else MaterialTheme.colorScheme.surfaceVariant,
                                shape = CircleShape
                            )
                            .then(
                                if (isHighlighter) Modifier.border(2.dp, CobaltAccent, CircleShape)
                                else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Highlight,
                            contentDescription = stringResource(R.string.draw_highlighter),
                            tint = Color(0xFF854D0E),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Divider
                Box(
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .width(1.dp)
                        .height(24.dp)
                        .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                )

                // Stroke widths (when pen active)
                if (!isHighlighter) {
                    val widths = listOf(
                        0.0032f to 6.dp,
                        0.0055f to 10.dp,
                        0.0105f to 15.dp
                    )
                    widths.forEachIndexed { idx, (widthFrac, dotSize) ->
                        val active = kotlin.math.abs(strokeWidthFraction - widthFrac) < 0.001f
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (active) MaterialTheme.colorScheme.primaryContainer
                                    else Color.Transparent
                                )
                                .clickable { onSelectStyle(selectedColorArgb, widthFrac, false) }
                                .testTag("draw_width_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(dotSize)
                                    .background(Color(selectedColorArgb), CircleShape)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PdfBottomActionBar(
    hasDocument: Boolean,
    editorMode: EditorMode,
    onOpenPdf: () -> Unit,
    onSign: () -> Unit,
    onAddText: () -> Unit,
    onDraw: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 10.dp,
        tonalElevation = 2.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ActionToolButton(
                label = stringResource(R.string.action_open_pdf),
                icon = Icons.Default.FolderOpen,
                isActive = false,
                enabled = true,
                testTag = "btn_open_pdf",
                onClick = onOpenPdf
            )

            ActionToolButton(
                label = stringResource(R.string.action_sign),
                icon = Icons.Default.Draw,
                isActive = editorMode == EditorMode.SIGN,
                enabled = hasDocument,
                testTag = "btn_sign",
                onClick = onSign
            )

            ActionToolButton(
                label = stringResource(R.string.action_add_text),
                icon = Icons.Default.TextFields,
                isActive = editorMode == EditorMode.ADD_TEXT,
                enabled = hasDocument,
                testTag = "btn_add_text",
                onClick = onAddText
            )

            ActionToolButton(
                label = stringResource(R.string.action_draw),
                icon = Icons.Default.Brush,
                isActive = editorMode == EditorMode.DRAW,
                enabled = hasDocument,
                testTag = "btn_draw",
                onClick = onDraw
            )

            Button(
                onClick = onSave,
                enabled = hasDocument,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EmeraldSave,
                    contentColor = Color.White,
                    disabledContainerColor = EmeraldSave.copy(alpha = 0.35f),
                    disabledContentColor = Color.White.copy(alpha = 0.7f)
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                modifier = Modifier.testTag("btn_save")
            ) {
                Icon(
                    imageVector = Icons.Default.Save,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ActionToolButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    isActive: Boolean,
    enabled: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = if (isActive) {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = CobaltAccent,
                contentColor = Color.White
            )
        } else {
            ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
        },
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

@Composable
fun EmptyPdfWorkspace(
    onOpenPdf: () -> Unit,
    onOpenSamplePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 6.dp,
            modifier = Modifier.widthIn(max = 440.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_empty_pdf_1797454714508),
                    contentDescription = stringResource(R.string.cd_empty_illustration),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(188.dp)
                        .clip(RoundedCornerShape(16.dp))
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.empty_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = stringResource(R.string.empty_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onOpenPdf,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SlateTopBar,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(vertical = 14.dp, horizontal = 20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_open_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_open_pdf),
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onOpenSamplePdf,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    contentPadding = PaddingValues(vertical = 13.dp, horizontal = 20.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("empty_sample_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = EmeraldSave,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_open_sample),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
fun LoadingScrimOverlay(
    visible: Boolean,
    message: String,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.52f))
                .clickable(enabled = false, onClick = {})
                .testTag("loading_overlay"),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = SlateTopBar,
                shadowElevation = 12.dp
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp)
                    )
                    if (message.isNotBlank()) {
                        Text(
                            text = message,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AboutAppDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                tint = EmeraldSave,
                modifier = Modifier.size(28.dp)
            )
        },
        title = {
            Text(
                text = stringResource(R.string.about_title),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stringResource(
                                R.string.about_version_format,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.VERSION_CODE
                            ),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFamily
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${stringResource(R.string.about_creator_label)}: ${BuildConfig.COMPANY_NAME}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.about_cnpj_format, BuildConfig.COMPANY_CNPJ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.about_phone_format, BuildConfig.COMPANY_PHONE),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.about_city_format, BuildConfig.COMPANY_CITY),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.about_copyright_format, BuildConfig.COMPANY_NAME),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("about_close_button")
            ) {
                Text(text = stringResource(R.string.cd_close))
            }
        },
        modifier = Modifier.testTag("about_app_dialog")
    )
}
