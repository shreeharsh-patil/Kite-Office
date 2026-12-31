package com.kiteoffice.app

import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.tween
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kiteoffice.core.data.DocumentEntity
import com.kiteoffice.core.design.KiteTheme
import com.kiteoffice.core.design.ThemeMode
import com.kiteoffice.core.document.DocumentKind
import com.kiteoffice.core.document.MimeTypes
import com.kiteoffice.core.storage.OpenTabEntry
import com.kiteoffice.core.storage.OpenTabsRegistry
import com.kiteoffice.core.storage.TabNavAction
import com.kiteoffice.feature.home.PhoneStorage
import com.kiteoffice.feature.home.HomeScreen
import com.kiteoffice.feature.home.HomeViewModel
import com.kiteoffice.feature.pdf.PdfEditorScreen
import com.kiteoffice.feature.sheet.SheetEditorScreen
import com.kiteoffice.feature.slides.SlidesEditorScreen
import com.kiteoffice.feature.word.WordEditorScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private val pendingOpenUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        handleIncomingIntent(intent)

        val app = application as KiteApplication
        setContent {
            val prefs = remember { getSharedPreferences("kite_prefs", MODE_PRIVATE) }
            var themeMode by remember { mutableStateOf(app.preferences.loadThemeMode()) }

            DisposableEffect(prefs) {
                val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                    if (key == "theme_mode") {
                        themeMode = app.preferences.loadThemeMode()
                    }
                }
                prefs.registerOnSharedPreferenceChangeListener(listener)
                onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
            }

            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            KiteTheme(darkTheme = darkTheme) {
                Surface(Modifier.fillMaxSize()) {
                    KiteAppHost(
                        app = app,
                        pendingOpenUri = pendingOpenUri,
                        onShareFile = { file, mime -> shareFiles(app, listOf(file), mime) },
                        onShareDocuments = { docs ->
                            val files = docs.mapNotNull { runCatching { app.store.fileFor(it.fileName) }.getOrNull() }
                                .filter { it.isFile }
                            val mime = if (docs.size == 1) MimeTypes.mime(docs.first().extension) else "*/*"
                            shareFiles(app, files, mime)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_EDIT) {
            val uri = intent.data ?: return
            pendingOpenUri.value = uri
            intent.data = null
        }
    }

    private fun shareFiles(app: KiteApplication, files: List<File>, mimeType: String) {
        if (files.isEmpty()) {
            Toast.makeText(this, "No files available to share", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            val uris = ArrayList(files.map { app.store.shareUri(it) })
            val intent = if (uris.size == 1) {
                Intent(Intent.ACTION_SEND).apply {
                    type = mimeType
                    putExtra(Intent.EXTRA_STREAM, uris.first())
                }
            } else {
                Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                    type = mimeType
                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                }
            }.apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(intent, "Share via"))
        }.onFailure {
            Toast.makeText(this, it.message ?: "Could not share file", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
private fun KiteAppHost(
    app: KiteApplication,
    pendingOpenUri: MutableStateFlow<Uri?>,
    onShareFile: (File, String) -> Unit,
    onShareDocuments: (List<DocumentEntity>) -> Unit,
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(app, app.store, app.repository, app.preferences),
    )

    var pendingExportDoc by remember { mutableStateOf<DocumentEntity?>(null) }

    val showDoc: (DocumentEntity) -> Unit = { doc ->
        scope.launch { runCatching { app.repository.markOpened(doc) } }
        OpenTabsRegistry.openTab(OpenTabEntry(doc.id.toString(), doc.displayName, doc.extension))
        navController.navigate("editor/${doc.id}") {
            popUpTo("home") { saveState = false }
            launchSingleTop = true
        }
    }

    // The editors save over what they open, so an old .doc, .xls or .ppt is turned into a new copy before it gets there.
    val openDoc: (DocumentEntity) -> Unit = { doc ->
        if (doc.extension.lowercase() in PhoneStorage.legacy) homeViewModel.openLegacyDocument(doc, showDoc) else showDoc(doc)
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            homeViewModel.importUri(uri, openDoc)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val doc = pendingExportDoc
        pendingExportDoc = null
        if (uri != null && doc != null) {
            scope.launch {
                runCatching {
                    val ok = app.store.exportFileToUri(doc.fileName, uri)
                    if (!ok) error("Could not open destination for writing")
                    app.repository.recordExport(doc, uri.lastPathSegment ?: doc.displayName)
                }.onSuccess {
                    Toast.makeText(context, "Exported ${doc.displayName}", Toast.LENGTH_SHORT).show()
                }.onFailure { e ->
                    Toast.makeText(context, e.message ?: "Export failed", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            homeViewModel.setExternalTree(treeUri)
        }
    }

    LaunchedEffect(Unit) {
        pendingOpenUri.collect { uri ->
            if (uri != null) {
                pendingOpenUri.value = null
                homeViewModel.importUri(uri, openDoc)
            }
        }
    }

    LaunchedEffect(Unit) {
        OpenTabsRegistry.pendingNavAction.collect { action ->
            when (action) {
                is TabNavAction.SwitchTo -> {
                    OpenTabsRegistry.consumeNavAction()
                    val docId = action.documentId.toLongOrNull()
                    val doc = if (docId != null && docId >= 0) {
                        runCatching { app.repository.find(docId) }.getOrNull()
                    } else {
                        null
                    }
                    if (doc != null) {
                        openDoc(doc)
                    } else {
                        OpenTabsRegistry.closeTab(action.documentId)
                        Toast.makeText(context, "Document not found", Toast.LENGTH_SHORT).show()
                    }
                }

                TabNavAction.GoHome -> {
                    OpenTabsRegistry.consumeNavAction()
                    navController.popBackStack("home", inclusive = false)
                }

                TabNavAction.CreateNew -> {
                    OpenTabsRegistry.consumeNavAction()
                    navController.popBackStack("home", inclusive = false)
                }

                null -> Unit
            }
        }
    }

    // The library's own fade takes 0.7 seconds, which feels like waiting.
    NavHost(
        navController = navController,
        startDestination = "home",
        enterTransition = { fadeIn(tween(140)) },
        exitTransition = { fadeOut(tween(90)) },
        popEnterTransition = { fadeIn(tween(140)) },
        popExitTransition = { fadeOut(tween(90)) },
    ) {
        composable("home") {
            HomeScreen(
                viewModel = homeViewModel,
                onOpenDocument = openDoc,
                onImportDocument = { importLauncher.launch(arrayOf("*/*")) },
                onExportDocument = { doc ->
                    pendingExportDoc = doc
                    exportLauncher.launch("${doc.displayName}.${doc.extension}")
                },
                onShareDocuments = onShareDocuments,
                onPickExternalFolder = { folderPickerLauncher.launch(null) },
                onImportExternalEntry = { entry -> homeViewModel.importUri(entry.uri, openDoc) },
            )
        }

        composable(
            route = "editor/{docId}",
            arguments = listOf(navArgument("docId") { type = NavType.LongType }),
        ) { backStack ->
            val docId = backStack.arguments?.getLong("docId") ?: -1L
            var document by remember(docId) { mutableStateOf<DocumentEntity?>(null) }
            var loaded by remember(docId) { mutableStateOf(false) }

            LaunchedEffect(docId) {
                val found = if (docId >= 0) runCatching { app.repository.find(docId) }.getOrNull() else null
                if (found != null && found.extension.lowercase() in PhoneStorage.legacy) {
                    navController.popBackStack()
                    openDoc(found)
                    return@LaunchedEffect
                }
                document = found
                loaded = true
                if (document == null) {
                    Toast.makeText(context, "Document not found", Toast.LENGTH_SHORT).show()
                    navController.popBackStack()
                }
            }

            val doc = document
            if (!loaded || doc == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val file = remember(doc.fileName) { app.store.fileFor(doc.fileName) }
                val onBack: () -> Unit = { navController.popBackStack() }
                val onShare: (File, String) -> Unit = { shareFile, mime -> onShareFile(shareFile, mime) }

                when (MimeTypes.kindForExtension(doc.extension).takeIf { it != DocumentKind.UNKNOWN }
                    ?: runCatching { DocumentKind.valueOf(doc.kind) }.getOrDefault(DocumentKind.WORD)) {
                    DocumentKind.WORD -> WordEditorScreen(
                        documentId = doc.id.toString(),
                        displayName = doc.displayName,
                        extension = doc.extension,
                        file = file,
                        store = app.store,
                        repository = app.repository,
                        onBack = onBack,
                        onShare = onShare,
                    )

                    DocumentKind.SHEET -> SheetEditorScreen(
                        documentId = doc.id.toString(),
                        displayName = doc.displayName,
                        extension = doc.extension,
                        file = file,
                        store = app.store,
                        repository = app.repository,
                        onBack = onBack,
                        onShare = onShare,
                    )

                    DocumentKind.SLIDES -> SlidesEditorScreen(
                        documentId = doc.id.toString(),
                        displayName = doc.displayName,
                        extension = doc.extension,
                        file = file,
                        store = app.store,
                        repository = app.repository,
                        onBack = onBack,
                        onShare = onShare,
                    )

                    DocumentKind.PDF -> PdfEditorScreen(
                        documentId = doc.id.toString(),
                        displayName = doc.displayName,
                        extension = doc.extension,
                        file = file,
                        store = app.store,
                        repository = app.repository,
                        onBack = onBack,
                        onShare = onShare,
                    )

                    DocumentKind.UNKNOWN -> {
                        LaunchedEffect(doc.id) {
                            Toast.makeText(context, "Unsupported format: .${doc.extension}", Toast.LENGTH_SHORT).show()
                            navController.popBackStack()
                        }
                    }
                }
            }
        }
    }
}
