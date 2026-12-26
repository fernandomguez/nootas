package com.fernandomguez.nootas

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fernandomguez.nootas.ui.screens.AfterRecordingDialog
import com.fernandomguez.nootas.ui.screens.HistoryScreen
import com.fernandomguez.nootas.ui.screens.NoteDetailScreen
import com.fernandomguez.nootas.ui.screens.NoteEditScreen
import com.fernandomguez.nootas.ui.screens.RecorderScreen
import com.fernandomguez.nootas.ui.screens.SettingsScreen
import com.fernandomguez.nootas.ui.theme.AuroraBackground
import com.fernandomguez.nootas.ui.theme.FloatingCapsuleHeight
import com.fernandomguez.nootas.ui.theme.FloatingGlassCapsule
import com.fernandomguez.nootas.ui.theme.LocalFloatingBarInset
import com.fernandomguez.nootas.ui.theme.LocalGlass
import com.fernandomguez.nootas.ui.theme.NootasTheme
import com.fernandomguez.nootas.ui.viewmodel.NotesViewModel
import com.fernandomguez.nootas.ui.viewmodel.UiState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Un único ViewModel compartido por todas las pantallas (ámbito de la Activity).
            val viewModel: NotesViewModel = viewModel(factory = NotesViewModel.Factory)
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val dark = state.themeMode.isDark(isSystemInDarkTheme())
            // Los iconos de las barras del sistema siguen el tema elegido, no el del teléfono.
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            NootasTheme(darkTheme = dark) {
                NootasApp(viewModel, state)
            }
        }
    }
}

private object Routes {
    const val RECORDER = "recorder"
    const val HISTORY = "history"
    const val DETAIL = "detail/{noteId}"
    const val EDIT = "edit/{noteId}"
    const val SETTINGS = "settings"
    fun detail(id: Long) = "detail/$id"
    fun edit(id: Long) = "edit/$id"
}

private data class TopLevel(val route: String, val label: String, val icon: ImageVector)

private val topLevelDestinations = listOf(
    TopLevel(Routes.RECORDER, "Grabar", Icons.Rounded.Mic),
    TopLevel(Routes.HISTORY, "Notas", Icons.Rounded.Description),
    TopLevel(Routes.SETTINGS, "Ajustes", Icons.Rounded.Settings),
)

/** Cambia de pestaña sin apilar pantallas: Atrás desde cualquier pestaña vuelve a Grabar y sale. */
private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun NootasApp(viewModel: NotesViewModel, state: UiState) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val hazeState = rememberHazeState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isEditing = currentRoute == Routes.EDIT
    val showNavBar = currentRoute != Routes.DETAIL && !isEditing

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Hueco que el contenido deja libre al final para no quedar tapado por la cápsula flotante.
    val floatingInset = FloatingCapsuleHeight + 16.dp + navBarBottom + 16.dp

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.consumeMessage()
    }

    // Aquí y no en una pantalla: se pregunta esté donde esté el usuario al parar.
    state.pendingQuestion?.let { question ->
        AfterRecordingDialog(
            question = question,
            onCreateNote = { viewModel.createNote(question.noteId) },
            onKeepAudio = { viewModel.keepAudioOnly(question.noteId) },
            onConfirmDiscard = { viewModel.confirmDiscard(question.noteId, it) },
            onDiscard = { viewModel.discardRecording(question.noteId) },
        )
    }

    CompositionLocalProvider(LocalFloatingBarInset provides floatingInset) {
        Box(Modifier.fillMaxSize()) {
            AuroraBackground(Modifier.hazeSource(hazeState)) {
                NavHost(navController = navController, startDestination = Routes.RECORDER) {
                    composable(Routes.RECORDER) {
                        RecorderScreen(
                            state = state,
                            micLevel = viewModel.micLevel,
                            onSelectTemplate = viewModel::selectTemplate,
                            onStartRecording = viewModel::startRecording,
                            onStopRecording = viewModel::stopRecording,
                            onMarkImportant = viewModel::markImportant,
                            onUndoMark = viewModel::undoMark,
                            onPermissionDenied = viewModel::showMessage,
                            onOpenSettings = { navController.navigateTopLevel(Routes.SETTINGS) },
                        )
                    }
                    composable(Routes.HISTORY) {
                        HistoryScreen(
                            notes = state.notes,
                            processingIds = state.processingIds,
                            searchQuery = viewModel.searchQuery,
                            modeFilter = state.modeFilter,
                            searchResult = state.searchResult,
                            onSelectMode = viewModel::selectModeFilter,
                            onClearSearch = viewModel::clearSearch,
                            onOpenNote = { id -> navController.navigate(Routes.detail(id)) },
                            onStartRecording = { navController.navigateTopLevel(Routes.RECORDER) },
                            onRetry = viewModel::retry,
                            onDelete = viewModel::deleteNote,
                        )
                    }
                    composable(
                        route = Routes.DETAIL,
                        arguments = listOf(navArgument("noteId") { type = NavType.LongType }),
                    ) { entry ->
                        val noteId = entry.arguments?.getLong("noteId") ?: -1L
                        NoteDetailScreen(
                            note = state.notes.firstOrNull { it.id == noteId },
                            isProcessing = noteId in state.processingIds,
                            onBack = { navController.popBackStack() },
                            onEdit = { id ->
                                // Solo desde el detalle ya asentado: un doble toque no reinicia el borrador.
                                if (navController.currentDestination?.route == Routes.DETAIL) {
                                    viewModel.openEditor(id)
                                    navController.navigate(Routes.edit(id))
                                }
                            },
                            onRetry = viewModel::retry,
                            onReprocess = viewModel::reprocess,
                            onExport = viewModel::exportMarkdown,
                            onExportAudio = viewModel::exportAudio,
                            onMessage = viewModel::showMessage,
                        )
                    }
                    composable(
                        route = Routes.EDIT,
                        arguments = listOf(navArgument("noteId") { type = NavType.LongType }),
                    ) { entry ->
                        val noteId = entry.arguments?.getLong("noteId") ?: -1L
                        val noteLoaded = state.notes.any { it.id == noteId }
                        LaunchedEffect(noteId, noteLoaded) { viewModel.ensureEditor(noteId) }
                        NoteEditScreen(
                            editor = state.editor?.takeIf { it.noteId == noteId },
                            onSave = viewModel::saveEditor,
                            onClose = {
                                // Dos toques seguidos no deben sacar también del detalle.
                                if (navController.currentDestination?.route == Routes.EDIT) navController.popBackStack()
                            },
                        )
                    }
                    composable(Routes.SETTINGS) {
                        SettingsScreen(
                            hasApiKey = state.hasApiKey,
                            maskedApiKey = state.maskedApiKey,
                            themeMode = state.themeMode,
                            onSelectTheme = viewModel::selectTheme,
                            onSave = viewModel::saveApiKey,
                            onClear = viewModel::clearApiKey,
                        )
                    }
                }
            }

            if (showNavBar) {
                FloatingGlassCapsule(
                    hazeState = hazeState,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = navBarBottom + 16.dp)
                        .widthIn(max = 360.dp)
                        .padding(horizontal = 24.dp),
                ) {
                    topLevelDestinations.forEach { dest ->
                        val selected = currentRoute == dest.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateTopLevel(dest.route) },
                            icon = {
                                val processing = state.processingIds.size
                                if (dest.route == Routes.HISTORY && processing > 0) {
                                    BadgedBox(badge = { Badge { Text("$processing") } }) {
                                        Icon(dest.icon, contentDescription = null)
                                    }
                                } else {
                                    Icon(dest.icon, contentDescription = null)
                                }
                            },
                            label = { Text(dest.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.onSurface,
                                selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                indicatorColor = LocalGlass.current.selected,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .then(
                        // Editando, el aviso va justo encima del teclado.
                        if (isEditing) {
                            Modifier.navigationBarsPadding().imePadding().padding(bottom = 16.dp)
                        } else {
                            Modifier.padding(
                                bottom = if (showNavBar) floatingInset else navBarBottom + FloatingCapsuleHeight + 32.dp,
                            )
                        },
                    )
                    .padding(horizontal = 16.dp),
            )
        }
    }
}
