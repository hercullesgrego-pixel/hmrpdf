/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia
 * CNPJ: 44.771.640/0001-95 | Telefone: (62) 99219-7070 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.menu

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.horustecnologia.pdfsigner.data.cloud.DriveAuthOutcome
import com.horustecnologia.pdfsigner.data.cloud.DriveSyncResult
import com.horustecnologia.pdfsigner.data.cloud.GoogleDriveSyncManager
import com.horustecnologia.pdfsigner.data.local.DocumentDao
import com.horustecnologia.pdfsigner.data.local.UserPreferences
import com.horustecnologia.pdfsigner.ui.theme.HmrBrandHeader
import com.horustecnologia.pdfsigner.ui.theme.HmrPromoAiEnd
import com.horustecnologia.pdfsigner.ui.theme.HmrPromoAiStart
import com.horustecnologia.pdfsigner.ui.theme.HmrPromoProEnd
import com.horustecnologia.pdfsigner.ui.theme.HmrPromoProStart
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private enum class PromoPlanInfo(
    val title: String,
    val description: String
) {
    PRO(
        title = "HMRreader Pro",
        description = "Os planos comerciais via Google Play Billing serão liberados na Fase 3. " +
            "Por enquanto, todos os recursos de leitura, marcação, assinatura, proteção por senha e exportação vetorial já estão liberados localmente no seu dispositivo."
    ),
    AI_OCR(
        title = "HMR AI & OCR",
        description = "A busca textual em PDFs digitalizados (OCR offline com ML Kit) já está disponível diretamente na barra de pesquisa do leitor. " +
            "Recursos avançados adicionais chegarão na Fase 3."
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountMenuScreen(
    preferences: UserPreferences,
    driveSyncManager: GoogleDriveSyncManager,
    documentDao: DocumentDao,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit,
    onReplayTour: () -> Unit = {},
    onUpgradeProClick: () -> Unit = {},
    onUpgradeAiClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val connectedEmail by preferences.connectedEmailFlow.collectAsStateWithLifecycle(initialValue = null)
    val syncEnabled by preferences.syncEnabledFlow.collectAsStateWithLifecycle(initialValue = false)
    val syncWifiOnly by preferences.syncWifiOnlyFlow.collectAsStateWithLifecycle(initialValue = true)

    var isSyncBusy by remember { mutableStateOf(false) }
    var lastSyncStatus by remember { mutableStateOf<String?>(null) }
    var showRedeemDialog by remember { mutableStateOf(false) }
    var showGuideDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var selectedPromoInfo by remember { mutableStateOf<PromoPlanInfo?>(null) }

    val driveAuthLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { activityResult ->
        if (activityResult.resultCode == Activity.RESULT_OK) {
            scope.launch {
                isSyncBusy = true
                when (val outcome = driveSyncManager.handleAuthorizationIntent(activityResult.data)) {
                    is DriveAuthOutcome.Authorized -> {
                        Toast.makeText(
                            context,
                            "Google Drive conectado (${outcome.email}).",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    is DriveAuthOutcome.Error -> {
                        Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                    }
                    is DriveAuthOutcome.NeedsResolution -> {
                        Toast.makeText(
                            context,
                            "Autorização adicional necessária para o Google Drive.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                isSyncBusy = false
            }
        } else {
            Toast.makeText(context, "Conexão com o Google Drive cancelada.", Toast.LENGTH_SHORT).show()
        }
    }

    fun triggerSyncNow(wifiOnlyFlag: Boolean) {
        scope.launch {
            isSyncBusy = true
            val docs = runCatching { documentDao.observeAllDocuments().first() }.getOrDefault(emptyList())
            when (val res = driveSyncManager.syncLibraryMetadata(docs, wifiOnly = wifiOnlyFlag)) {
                is DriveSyncResult.Success -> {
                    val msg = "Sincronizado: ${res.totalDocuments} PDF(s), ${res.favoriteCount} favorito(s)."
                    lastSyncStatus = msg
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                DriveSyncResult.SkippedWifiOnly -> {
                    val msg = "Aguardando rede Wi-Fi para sincronizar."
                    lastSyncStatus = msg
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                DriveSyncResult.NoNetwork -> {
                    val msg = "Sem conexão com a internet no momento."
                    lastSyncStatus = msg
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                is DriveSyncResult.NeedsResolution -> {
                    driveAuthLauncher.launch(IntentSenderRequest.Builder(res.pendingIntent).build())
                }
                is DriveSyncResult.Error -> {
                    lastSyncStatus = res.message
                    Toast.makeText(context, res.message, Toast.LENGTH_LONG).show()
                }
            }
            isSyncBusy = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("btn_close_menu")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Fechar menu"
                        )
                    }
                },
                title = { HmrBrandHeader() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Cartão de conta local / sincronização opcional com Google Drive
            OptionalCloudSyncCard(
                connectedEmail = connectedEmail,
                syncEnabled = syncEnabled,
                syncWifiOnly = syncWifiOnly,
                isBusy = isSyncBusy,
                syncStatusMessage = lastSyncStatus,
                onConnectGoogleDrive = {
                    scope.launch {
                        isSyncBusy = true
                        when (val outcome = driveSyncManager.requestAuthorization()) {
                            is DriveAuthOutcome.Authorized -> {
                                Toast.makeText(
                                    context,
                                    "Google Drive conectado (${outcome.email}).",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            is DriveAuthOutcome.NeedsResolution -> {
                                driveAuthLauncher.launch(
                                    IntentSenderRequest.Builder(outcome.pendingIntent).build()
                                )
                            }
                            is DriveAuthOutcome.Error -> {
                                Toast.makeText(context, outcome.message, Toast.LENGTH_LONG).show()
                            }
                        }
                        isSyncBusy = false
                    }
                },
                onDisconnect = {
                    scope.launch {
                        driveSyncManager.disconnect()
                        lastSyncStatus = null
                        Toast.makeText(
                            context,
                            "Conta desconectada. Modo 100% offline ativo.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onToggleSync = { enabled ->
                    scope.launch {
                        preferences.setSyncEnabled(enabled)
                        if (enabled) {
                            triggerSyncNow(syncWifiOnly)
                        } else {
                            lastSyncStatus = null
                        }
                    }
                },
                onToggleWifiOnly = { wifiOnly ->
                    scope.launch {
                        preferences.setSyncWifiOnly(wifiOnly)
                    }
                },
                onSyncNow = { triggerSyncNow(syncWifiOnly) }
            )

            // Carrossel horizontal de planos e recursos
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 2.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item(key = "promo_pro") {
                    PromoBannerCard(
                        title = "HMRreader Pro",
                        subtitle = "Assinatura vetorial, proteção AES-128, organização de páginas e produtividade completa.",
                        badgeText = "PRODUTIVIDADE",
                        ctaText = "Conhecer Pro",
                        icon = Icons.Default.WorkspacePremium,
                        gradientColors = listOf(HmrPromoProStart, HmrPromoProEnd),
                        testTagName = "promo_card_pro",
                        onClick = {
                            selectedPromoInfo = PromoPlanInfo.PRO
                            onUpgradeProClick()
                        }
                    )
                }
                item(key = "promo_ai_ocr") {
                    PromoBannerCard(
                        title = "HMR AI & OCR",
                        subtitle = "Pesquisa inteligente em PDFs digitalizados com reconhecimento óptico de texto offline.",
                        badgeText = "OCR INTEGRADO",
                        ctaText = "Ver recursos",
                        icon = Icons.Default.AutoAwesome,
                        gradientColors = listOf(HmrPromoAiStart, HmrPromoAiEnd),
                        testTagName = "promo_card_ai_ocr",
                        onClick = {
                            selectedPromoInfo = PromoPlanInfo.AI_OCR
                            onUpgradeAiClick()
                        }
                    )
                }
            }

            // Grupo 1: Resgatar código
            MenuGroupCard {
                MenuOptionRow(
                    icon = Icons.Default.ConfirmationNumber,
                    title = "Resgatar código",
                    subtitle = "Ative licenças promocionais ou corporativas",
                    testTagName = "menu_option_redeem",
                    onClick = { showRedeemDialog = true }
                )
            }

            // Grupo 2: Avaliação, Guia, Feedback e Sobre
            MenuGroupCard {
                MenuOptionRow(
                    icon = Icons.Default.StarRate,
                    title = "Avalie nosso Aplicativo",
                    subtitle = "Compartilhe sua experiência na Google Play",
                    testTagName = "menu_option_rate",
                    onClick = { openPlayStore(context) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                MenuOptionRow(
                    icon = Icons.AutoMirrored.Filled.MenuBook,
                    title = "Guia do Usuário",
                    subtitle = "Dicas rápidas de leitura, assinatura e OCR",
                    testTagName = "menu_option_guide",
                    onClick = { showGuideDialog = true }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                MenuOptionRow(
                    icon = Icons.AutoMirrored.Filled.Chat,
                    title = "Feedback",
                    subtitle = "Fale com a Horus Tecnologia pelo WhatsApp",
                    testTagName = "menu_option_feedback",
                    onClick = { openWhatsAppFeedback(context) }
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                MenuOptionRow(
                    icon = Icons.Default.Info,
                    title = "Sobre",
                    subtitle = "${BuildConfig.COMPANY_NAME} • v${BuildConfig.VERSION_NAME}",
                    testTagName = "menu_option_about",
                    onClick = { showAboutDialog = true }
                )
            }

            // Grupo 3: Configuração
            MenuGroupCard {
                MenuOptionRow(
                    icon = Icons.Default.Settings,
                    title = "Configuração",
                    subtitle = "Tema visual, leitura padrão e preferências",
                    testTagName = "menu_option_settings",
                    onClick = onOpenSettings
                )
            }

            // Rodapé institucional Horus Tecnologia
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${BuildConfig.COMPANY_NAME} • CNPJ ${BuildConfig.COMPANY_CNPJ} • ${BuildConfig.COMPANY_CITY}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${BuildConfig.APP_BRAND_NAME} v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center
                )
            }
        }
    }

    // Diálogo: Detalhes dos planos Pro / AI & OCR
    selectedPromoInfo?.let { info ->
        AlertDialog(
            onDismissRequest = { selectedPromoInfo = null },
            icon = {
                Icon(
                    imageVector = if (info == PromoPlanInfo.PRO) Icons.Default.WorkspacePremium else Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            title = { Text(info.title) },
            text = { Text(info.description) },
            confirmButton = {
                Button(onClick = { selectedPromoInfo = null }) {
                    Text("Entendi")
                }
            }
        )
    }

    // Diálogo: Resgatar código promocional
    if (showRedeemDialog) {
        var promoCode by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRedeemDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.ConfirmationNumber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            title = { Text("Resgatar código") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Digite o código promocional ou chave corporativa fornecida pela ${BuildConfig.COMPANY_NAME}.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = promoCode,
                        onValueChange = { promoCode = it.uppercase() },
                        label = { Text("Código") },
                        placeholder = { Text("EX: HMR-2026-PRO") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_redeem_code")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRedeemDialog = false
                        Toast.makeText(
                            context,
                            "O resgate de licenças via Google Play Billing estará disponível na Fase 3. Todos os recursos offline já estão ativos!",
                            Toast.LENGTH_LONG
                        ).show()
                    },
                    enabled = promoCode.isNotBlank(),
                    modifier = Modifier.testTag("btn_confirm_redeem")
                ) {
                    Text("Resgatar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRedeemDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Diálogo: Guia do Usuário
    if (showGuideDialog) {
        AlertDialog(
            onDismissRequest = { showGuideDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            title = { Text("Guia do Usuário") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "• Abrir PDFs: toque em \"Abrir PDF\" ou use \"Explorar pastas\" para importar diretórios com segurança.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• Anotar e Assinar: na barra inferior do leitor, use Marca-texto, Caneta e Assinatura. Ajuste cor e espessura na barra contextual.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• Pesquisar e OCR: toque na lupa para localizar termos no documento e ative \"Buscar em imagens (OCR)\" para PDFs digitalizados.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "• Ferramentas extras: toque em \"Ferramentas\" para organizar páginas, girar, imprimir, inserir texto ou proteger o PDF com senha AES-128.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showGuideDialog = false }) {
                    Text("Fechar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showGuideDialog = false
                        onReplayTour()
                    },
                    modifier = Modifier.testTag("btn_replay_tour_menu")
                ) {
                    Text("Tour com a Helen")
                }
            }
        )
    }

    // Diálogo: Sobre a Horus Tecnologia
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            title = { Text("Sobre o ${BuildConfig.APP_BRAND_NAME}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Versão ${BuildConfig.VERSION_NAME}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Leitor e editor profissional de PDFs 100% offline, focado em privacidade, desempenho e produtividade.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Desenvolvedor: ${BuildConfig.COMPANY_NAME}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "CNPJ: ${BuildConfig.COMPANY_CNPJ}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Contato: ${BuildConfig.COMPANY_PHONE}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = "Cidade: ${BuildConfig.COMPANY_CITY}",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Copyright © 2026 ${BuildConfig.COMPANY_NAME}. Todos os direitos reservados.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showAboutDialog = false }) {
                    Text("Fechar")
                }
            }
        )
    }
}

@Composable
fun OptionalCloudSyncCard(
    connectedEmail: String?,
    syncEnabled: Boolean,
    syncWifiOnly: Boolean,
    onConnectGoogleDrive: () -> Unit,
    onDisconnect: () -> Unit,
    onToggleSync: (Boolean) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    isBusy: Boolean = false,
    syncStatusMessage: String? = null,
    onSyncNow: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("optional_cloud_sync_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = if (connectedEmail != null) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = if (connectedEmail != null) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (connectedEmail != null) "Google Drive Conectado" else "Modo Local (Offline)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = connectedEmail ?: "Sincronização opcional — use sem login",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (connectedEmail == null) {
                    FilledTonalButton(
                        onClick = onConnectGoogleDrive,
                        enabled = !isBusy,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("btn_connect_drive")
                    ) {
                        Text("Conectar")
                    }
                } else {
                    TextButton(
                        onClick = onDisconnect,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("btn_disconnect_drive")
                    ) {
                        Text("Sair", color = MaterialTheme.colorScheme.tertiary)
                    }
                }
            }

            // Controles exibidos somente se o usuário escolher conectar a conta
            if (connectedEmail != null) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Sincronizar automaticamente", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Favoritos, última página e cópias na pasta HMRreader PDF",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = syncEnabled,
                        onCheckedChange = onToggleSync,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("switch_cloud_sync")
                    )
                }

                if (syncEnabled) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sincronizar apenas no Wi-Fi", style = MaterialTheme.typography.bodySmall)
                        Checkbox(
                            checked = syncWifiOnly,
                            onCheckedChange = onToggleWifiOnly,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("checkbox_sync_wifi_only")
                        )
                    }

                    if (onSyncNow != null || !syncStatusMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = syncStatusMessage ?: "Pasta HMRreader PDF pronta",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            if (onSyncNow != null) {
                                TextButton(
                                    onClick = onSyncNow,
                                    enabled = !isBusy,
                                    modifier = Modifier.testTag("btn_sync_now_drive")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sincronizar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PromoBannerCard(
    title: String,
    subtitle: String,
    badgeText: String,
    ctaText: String,
    icon: ImageVector,
    gradientColors: List<Color>,
    testTagName: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        modifier = Modifier
            .width(280.dp)
            .testTag(testTagName)
    ) {
        Box(
            modifier = Modifier
                .background(Brush.linearGradient(gradientColors))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.18f)
                    ) {
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.90f),
                        minLines = 2,
                        maxLines = 3
                    )
                }

                Button(
                    onClick = onClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = gradientColors.first()
                    ),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = ctaText,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MenuGroupCard(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(content = content)
    }
}

@Composable
private fun MenuOptionRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    testTagName: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun openPlayStore(context: Context) {
    val pkg = context.packageName
    val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg"))
    try {
        context.startActivity(marketIntent)
    } catch (_: ActivityNotFoundException) {
        try {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
            )
            context.startActivity(webIntent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Não foi possível abrir a loja de aplicativos neste dispositivo.",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}

private fun openWhatsAppFeedback(context: Context) {
    val message = Uri.encode("Olá ${BuildConfig.COMPANY_NAME}! Gostaria de enviar um feedback sobre o ${BuildConfig.APP_BRAND_NAME} (v${BuildConfig.VERSION_NAME}).")
    val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/5562992197070?text=$message"))
    try {
        context.startActivity(waIntent)
    } catch (_: Exception) {
        try {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:+5562992197070"))
            context.startActivity(dialIntent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "Contato ${BuildConfig.COMPANY_NAME}: ${BuildConfig.COMPANY_PHONE}",
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
