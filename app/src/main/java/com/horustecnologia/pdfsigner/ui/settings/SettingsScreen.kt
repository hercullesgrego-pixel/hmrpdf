/*
 * Projeto: PDF Reader Pro
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.horustecnologia.pdfsigner.data.local.AppThemeMode
import com.horustecnologia.pdfsigner.data.local.UserPreferences
import com.horustecnologia.pdfsigner.util.DefaultPdfHelper
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    preferences: UserPreferences,
    onBack: () -> Unit,
    onReplayTour: () -> Unit = {}
) {
    val themeMode by preferences.themeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Configurações e Sobre") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("btn_settings_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Aparência",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("theme_segmented_row")
            ) {
                AppThemeMode.entries.forEachIndexed { index, mode ->
                    SegmentedButton(
                        selected = themeMode == mode,
                        onClick = { scope.launch { preferences.setThemeMode(mode) } },
                        shape = SegmentedButtonDefaults.itemShape(index, AppThemeMode.entries.size),
                        modifier = Modifier.testTag("btn_theme_${mode.name.lowercase()}")
                    ) {
                        Text(
                            when (mode) {
                                AppThemeMode.SYSTEM -> "Automático"
                                AppThemeMode.LIGHT -> "Claro"
                                AppThemeMode.DARK -> "Escuro"
                            }
                        )
                    }
                }
            }

            HorizontalDivider()

            Text(
                text = "Privacidade e Segurança",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "• Operação 100% offline: seus documentos PDF nunca são enviados para servidores externos.\n" +
                    "• Nenhum conteúdo de arquivo é coletado ou registrado em logs.\n" +
                    "• Acesso restrito exclusivamente aos arquivos autorizados por você.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            Text(
                text = "Guia Interativo",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedButton(
                onClick = onReplayTour,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("btn_replay_tour_settings")
            ) {
                Icon(Icons.Default.School, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Rever tour guiado com a Helen")
            }

            OutlinedButton(
                onClick = { DefaultPdfHelper.openDefaultAppSettings(context) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("btn_default_pdf_settings")
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Definir como leitor padrão de PDF")
            }

            HorizontalDivider()

            Text(
                text = "Desenvolvedor",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(BuildConfig.APP_BRAND_NAME, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(BuildConfig.COMPANY_NAME, fontWeight = FontWeight.SemiBold)
                    Text("CNPJ: ${BuildConfig.COMPANY_CNPJ}", style = MaterialTheme.typography.bodySmall)
                    Text("Telefone: ${BuildConfig.COMPANY_PHONE}", style = MaterialTheme.typography.bodySmall)
                    Text("Localização: ${BuildConfig.COMPANY_CITY}", style = MaterialTheme.typography.bodySmall)
                    Text("Versão do Aplicativo: ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "© 2026 ${BuildConfig.COMPANY_NAME}. Todos os direitos reservados.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
