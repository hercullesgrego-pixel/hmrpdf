/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia
 * CNPJ: 44.771.640/0001-95 | Telefone: (62) 99219-7070 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.horustecnologia.pdfsigner.data.cloud.GoogleDriveSyncManager
import com.horustecnologia.pdfsigner.data.local.AppDatabase
import com.horustecnologia.pdfsigner.data.local.AppThemeMode
import com.horustecnologia.pdfsigner.data.local.UserPreferences
import com.horustecnologia.pdfsigner.data.repository.DocumentOpenOrigin
import com.horustecnologia.pdfsigner.data.repository.DocumentRepository
import com.horustecnologia.pdfsigner.ui.components.DefaultPdfPromptDialog
import com.horustecnologia.pdfsigner.ui.library.LibraryScreen
import com.horustecnologia.pdfsigner.ui.library.LibraryViewModel
import com.horustecnologia.pdfsigner.ui.menu.AccountMenuScreen
import com.horustecnologia.pdfsigner.ui.onboarding.OnboardingTourOverlay
import com.horustecnologia.pdfsigner.ui.reader.ReaderScreen
import com.horustecnologia.pdfsigner.ui.reader.ReaderViewModel
import com.horustecnologia.pdfsigner.ui.settings.SettingsScreen
import com.horustecnologia.pdfsigner.ui.theme.HmrReaderTheme
import com.horustecnologia.pdfsigner.util.DefaultPdfHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class OpenPersistablePdfDocument : ActivityResultContracts.OpenDocument() {
    override fun createIntent(context: Context, input: Array<String>): Intent {
        return super.createIntent(context, input).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
        }
    }
}

private data class PendingRelinkRequest(
    val oldUriString: String,
    val replaceCurrentReaderRoute: Boolean
)

class MainActivity : ComponentActivity() {

    // Inicialização estritamente preguiçosa para evitar qualquer bloqueio no cold start (UI thread)
    private val database by lazy { AppDatabase.getInstance(applicationContext) }
    private val preferences by lazy { UserPreferences(applicationContext) }
    private val driveSyncManager by lazy { GoogleDriveSyncManager(applicationContext, preferences) }
    private val repository by lazy { DocumentRepository.getInstance(applicationContext) }

    // Indica sessão aberta diretamente por app externo (WhatsApp, Gmail, Gerenciador)
    private var isExternalSession by mutableStateOf(false)

    // Atualizado somente por onNewIntent quando o app já está aberto
    private var externalIncomingUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val initialExternalUri = extractPdfUriFromIntent(intent)
        if (initialExternalUri != null) {
            isExternalSession = true
        }

        setContent {
            val themeMode by preferences.themeModeFlow.collectAsStateWithLifecycle(initialValue = AppThemeMode.SYSTEM)
            val onboardingCompleted by preferences.onboardingCompletedFlow.collectAsStateWithLifecycle(initialValue = null)
            val shouldPromptDefault by preferences.shouldPromptDefaultPdfFlow.collectAsStateWithLifecycle(initialValue = false)
            var showManualTour by remember { mutableStateOf(false) }
            var showDefaultDialog by remember { mutableStateOf(false) }
            var pendingRelink by remember { mutableStateOf<PendingRelinkRequest?>(null) }

            // Estado compartilhado de URI para navegação limpa na rota "reader" (sem encoding na rota)
            var selectedPdfUri by rememberSaveable { mutableStateOf(initialExternalUri) }
            val startDestination = remember { if (initialExternalUri != null) "reader" else "library" }

            val appScope = rememberCoroutineScope()
            val navController = rememberNavController()
            val currentBackStackEntry by navController.currentBackStackEntryAsState()
            val currentRoute = currentBackStackEntry?.destination?.route

            fun openReaderFromApp(uri: Uri) {
                isExternalSession = false
                selectedPdfUri = uri
                navController.navigate("reader") {
                    launchSingleTop = true
                }
            }

            val openDocumentLauncher = rememberLauncherForActivityResult(
                contract = OpenPersistablePdfDocument()
            ) { uri: Uri? ->
                val relink = pendingRelink
                pendingRelink = null
                if (uri == null) return@rememberLauncherForActivityResult

                appScope.launch {
                    repository.prepareDocumentForOpening(
                        uri = uri,
                        origin = DocumentOpenOrigin.PICKER,
                        relinkFromUri = relink?.oldUriString
                    ).onSuccess { stableUri ->
                        openReaderFromApp(uri = stableUri)
                    }.onFailure { err ->
                        Toast.makeText(
                            this@MainActivity,
                            err.localizedMessage ?: "Não foi possível abrir o arquivo selecionado.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }

            // Reage a novos PDFs recebidos via onNewIntent (WhatsApp, Gmail, Gerenciador de Arquivos):
            // limpa a pilha de navegação para que a Biblioteca nunca apareça ao pressionar Voltar
            LaunchedEffect(externalIncomingUri) {
                val incoming = externalIncomingUri ?: return@LaunchedEffect
                externalIncomingUri = null
                isExternalSession = true
                selectedPdfUri = incoming
                navController.navigate("reader") {
                    popUpTo(0) { inclusive = true }
                    launchSingleTop = true
                }
            }

            // Sugere definir como leitor padrão apenas na tela da Biblioteca e fora da Main Thread
            LaunchedEffect(onboardingCompleted, shouldPromptDefault, showManualTour, currentRoute, isExternalSession) {
                if (!isExternalSession &&
                    currentRoute == "library" &&
                    onboardingCompleted == true &&
                    !showManualTour &&
                    shouldPromptDefault
                ) {
                    val isAlreadyDefault = withContext(Dispatchers.IO) {
                        DefaultPdfHelper.isDefaultPdfReader(this@MainActivity)
                    }
                    if (!isAlreadyDefault) {
                        showDefaultDialog = true
                    }
                }
            }

            HmrReaderTheme(themeMode = themeMode) {
                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = startDestination
                    ) {
                        composable("library") {
                            val libraryViewModel: LibraryViewModel = viewModel(
                                factory = LibraryViewModel.Factory(repository, preferences)
                            )
                            LibraryScreen(
                                viewModel = libraryViewModel,
                                onOpenDocumentPicker = {
                                    pendingRelink = null
                                    openDocumentLauncher.launch(arrayOf("application/pdf"))
                                },
                                onRelinkDocumentPicker = { brokenDoc ->
                                    pendingRelink = PendingRelinkRequest(
                                        oldUriString = brokenDoc.uriString,
                                        replaceCurrentReaderRoute = false
                                    )
                                    openDocumentLauncher.launch(arrayOf("application/pdf"))
                                },
                                onOpenDocumentUri = { uri ->
                                    openReaderFromApp(uri)
                                },
                                onOpenMenu = {
                                    navController.navigate("menu")
                                },
                                onOpenSettings = {
                                    navController.navigate("settings")
                                }
                            )
                        }

                        composable("reader") {
                            val pdfUri = selectedPdfUri
                            if (pdfUri == null) {
                                LaunchedEffect(Unit) {
                                    if (isExternalSession) {
                                        finish()
                                    } else {
                                        navController.popBackStack()
                                    }
                                }
                                return@composable
                            }
                            val readerViewModel: ReaderViewModel = viewModel(
                                factory = ReaderViewModel.Factory(repository, preferences)
                            )
                            ReaderScreen(
                                uri = pdfUri,
                                viewModel = readerViewModel,
                                saveToHistory = !isExternalSession,
                                onBack = {
                                    if (isExternalSession) {
                                        readerViewModel.cleanupExternalSessionIfNeeded()
                                        finish()
                                    } else {
                                        navController.popBackStack()
                                    }
                                },
                                onPickDocumentAgain = { failedUri ->
                                    pendingRelink = PendingRelinkRequest(
                                        oldUriString = failedUri.toString(),
                                        replaceCurrentReaderRoute = true
                                    )
                                    openDocumentLauncher.launch(arrayOf("application/pdf"))
                                }
                            )
                        }

                        composable("menu") {
                            AccountMenuScreen(
                                preferences = preferences,
                                driveSyncManager = driveSyncManager,
                                documentDao = database.documentDao(),
                                onClose = { navController.popBackStack() },
                                onOpenSettings = { navController.navigate("settings") },
                                onReplayTour = {
                                    navController.popBackStack("library", inclusive = false)
                                    showManualTour = true
                                }
                            )
                        }

                        composable("settings") {
                            SettingsScreen(
                                preferences = preferences,
                                onBack = { navController.popBackStack() },
                                onReplayTour = {
                                    navController.popBackStack("library", inclusive = false)
                                    showManualTour = true
                                }
                            )
                        }
                    }

                    if ((!isExternalSession && currentRoute == "library" && onboardingCompleted == false) || showManualTour) {
                        OnboardingTourOverlay(
                            onFinishTour = {
                                showManualTour = false
                                appScope.launch {
                                    preferences.setOnboardingCompleted(true)
                                }
                            }
                        )
                    }

                    if (!isExternalSession && showDefaultDialog && currentRoute == "library") {
                        DefaultPdfPromptDialog(
                            onDefineNow = {
                                showDefaultDialog = false
                                appScope.launch { preferences.markDefaultPromptShown() }
                                DefaultPdfHelper.openDefaultAppSettings(this@MainActivity)
                            },
                            onRemindLater = {
                                showDefaultDialog = false
                                appScope.launch { preferences.markDefaultPromptShown() }
                            },
                            onNeverAskAgain = {
                                showDefaultDialog = false
                                appScope.launch { preferences.setNeverAskDefaultPdf(true) }
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val incoming = extractPdfUriFromIntent(intent)
        if (incoming != null) {
            isExternalSession = true
            externalIncomingUri = incoming
        }
    }

    private fun extractPdfUriFromIntent(intent: Intent?): Uri? {
        if (intent == null) return null
        return when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            Intent.ACTION_SEND -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                } ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }
            else -> null
        }
    }
}
