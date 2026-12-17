package com.example.pdfsigner.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.pdfsigner.model.PendingTextDialog
import com.example.ui.theme.CobaltAccent
import com.example.ui.theme.InkBlack
import com.example.ui.theme.InkBlue
import com.example.ui.theme.InkCrimson
import com.example.ui.theme.InkEmerald
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun TextAnnotationDialog(
    pending: PendingTextDialog,
    onDismiss: () -> Unit,
    onConfirm: (text: String, fontSizePt: Float, colorArgb: Int, isBold: Boolean) -> Unit
) {
    var textValue by remember(pending) { mutableStateOf(pending.initialText) }
    var fontSizePt by remember(pending) { mutableFloatStateOf(pending.fontSizePt) }
    var colorArgb by remember(pending) { mutableIntStateOf(pending.colorArgb) }
    var isBold by remember(pending) { mutableStateOf(pending.isBold) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .testTag("text_annotation_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = if (pending.existingId == null) {
                        stringResource(R.string.text_dialog_title_new)
                    } else {
                        stringResource(R.string.text_dialog_title_edit)
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = textValue,
                    onValueChange = { textValue = it },
                    placeholder = {
                        Text(text = stringResource(R.string.text_dialog_placeholder))
                    },
                    minLines = 2,
                    maxLines = 5,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("text_annotation_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Quick insert today's date
                AssistChip(
                    onClick = {
                        val today = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR")).format(Date())
                        textValue = if (textValue.isBlank()) today else "$textValue $today"
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = { Text(text = stringResource(R.string.text_quick_date)) },
                    modifier = Modifier.testTag("btn_quick_insert_date")
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Font size slider
                Text(
                    text = stringResource(R.string.text_dialog_size, fontSizePt.roundToInt()),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Slider(
                    value = fontSizePt,
                    onValueChange = { fontSizePt = it },
                    valueRange = 10f..32f,
                    modifier = Modifier.fillMaxWidth()
                )

                // Color & Bold row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        val colors = listOf(
                            InkBlack to "Preto",
                            InkBlue to "Azul",
                            InkCrimson to "Vermelho",
                            InkEmerald to "Verde"
                        )
                        colors.forEach { (color, label) ->
                            val argb = color.toArgb()
                            val selected = colorArgb == argb
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .clickable { colorArgb = argb }
                                    .testTag("text_color_$label"),
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .background(color, CircleShape)
                                        .then(
                                            if (selected) Modifier.border(2.5.dp, CobaltAccent, CircleShape)
                                            else Modifier.border(1.dp, Color.Black.copy(alpha = 0.15f), CircleShape)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = label,
                                            tint = Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    FilterChip(
                        selected = isBold,
                        onClick = { isBold = !isBold },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.FormatBold,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        label = { Text(text = stringResource(R.string.text_dialog_bold)) },
                        modifier = Modifier.testTag("text_bold_chip")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("text_cancel_button")
                    ) {
                        Text(text = stringResource(R.string.text_dialog_cancel))
                    }
                    Button(
                        onClick = { onConfirm(textValue, fontSizePt, colorArgb, isBold) },
                        enabled = textValue.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = CobaltAccent,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.testTag("text_confirm_button")
                    ) {
                        Text(text = stringResource(R.string.text_dialog_confirm))
                    }
                }
            }
        }
    }
}
