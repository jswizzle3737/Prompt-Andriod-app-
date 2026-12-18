package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.EngineType
import com.example.ui.components.HistoryDialog
import com.example.ui.components.ThemePickerDialog
import com.example.ui.components.ThemeSwatchDots
import com.example.ui.components.copyToClipboard
import com.example.ui.screens.EmailScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme
import com.example.ui.theme.findPromptTheme
import com.example.viewmodel.AppViewModel
import kotlinx.serialization.Serializable

@Serializable object StudioRoute
@Serializable object LibraryRoute
@Serializable object MemoryRoute
@Serializable object EmailRoute
@Serializable object SettingsRoute

private data class NavTab(
    val route: Any,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_TABS = listOf(
    NavTab(StudioRoute, R.string.nav_studio, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_studio"),
    NavTab(LibraryRoute, R.string.nav_library, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks, "nav_library"),
    NavTab(MemoryRoute, R.string.nav_memory, Icons.Filled.Memory, Icons.Outlined.Memory, "nav_memory"),
    NavTab(EmailRoute, R.string.nav_email, Icons.Filled.Email, Icons.Outlined.Email, "nav_email"),
    NavTab(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

class MainActivity : ComponentActivity() {

    private val appViewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        setContent {
            val settings by appViewModel.settings.collectAsStateWithLifecycle()
            PromptOptimizerTheme(themeId = settings.themeId) {
                PromptOptimizerApp(viewModel = appViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
            if (!shared.isNullOrEmpty()) {
                appViewModel.loadTextIntoStudio(shared)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PromptOptimizerApp(viewModel: AppViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val studioState by viewModel.studio.collectAsStateWithLifecycle()
    val emailState by viewModel.email.collectAsStateWithLifecycle()
    val frameworks by viewModel.frameworks.collectAsStateWithLifecycle()
    val library by viewModel.library.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val memories by viewModel.memories.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val emailStyles by viewModel.emailStyles.collectAsStateWithLifecycle()
    val connectionTestStatus by viewModel.connectionTestStatus.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()

    var showThemePicker by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val activeThemeSpec = findPromptTheme(settings.themeId)
    val activeEngine = EngineType.fromId(settings.engineId)
    val ext = LocalExtendedColors.current

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = ext.accentSoft,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = activeEngine.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.accentFg,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showHistory = true },
                            modifier = Modifier.testTag("topbar_history_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.History,
                                contentDescription = stringResource(R.string.cd_history),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(
                            onClick = { showThemePicker = true },
                            modifier = Modifier.testTag("topbar_theme_button")
                        ) {
                            ThemeSwatchDots(activeThemeSpec)
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        NAV_TABS.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = StudioRoute,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable<StudioRoute> {
                            val attachable = remember(memories) { memories.filter { !it.isPrivate && !it.isArchived } }
                            StudioScreen(
                                state = studioState,
                                settings = settings,
                                frameworks = frameworks,
                                attachableMemories = attachable,
                                onDraftChange = viewModel::updateDraft,
                                onRedactSecrets = viewModel::redactDraftSecrets,
                                onClear = viewModel::clearStudio,
                                onSelectFramework = viewModel::selectFramework,
                                onSelectMode = viewModel::selectMode,
                                onSelectIntensity = viewModel::selectIntensity,
                                onSelectTargetProfile = viewModel::selectTargetProfile,
                                onSelectProfile = viewModel::selectProfile,
                                onToggleAdvanced = viewModel::setAdvancedMode,
                                onToggleDiff = viewModel::toggleDiffView,
                                onSelectVersion = viewModel::selectVersion,
                                onToggleMemory = viewModel::toggleAttachedMemory,
                                onOptimize = { quickAction -> viewModel.runOptimize(quickAction) },
                                onRunWorkflow = viewModel::runWorkflow,
                                onSaveToLibrary = viewModel::saveCurrentToLibrary,
                                onToast = viewModel::showToast
                            )
                        }
                        composable<LibraryRoute> {
                            LibraryScreen(
                                entries = library,
                                onAddPrompt = viewModel::addLibraryPrompt,
                                onUpdatePrompt = viewModel::updateLibraryPrompt,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onDeletePrompt = viewModel::deleteLibraryPrompt,
                                onLoadInStudio = { text ->
                                    viewModel.loadTextIntoStudio(text)
                                    navigateToTab(StudioRoute)
                                },
                                onToast = viewModel::showToast
                            )
                        }
                        composable<MemoryRoute> {
                            MemoryScreen(
                                projects = projects,
                                memories = memories,
                                attachedMemoryIds = studioState.attachedMemoryIds,
                                onCreateProject = viewModel::createProject,
                                onDeleteProject = viewModel::deleteProject,
                                onAddMemory = viewModel::addMemory,
                                onTogglePrivacy = viewModel::toggleMemoryPrivacy,
                                onToggleAttach = viewModel::toggleAttachedMemory,
                                onDeleteMemory = viewModel::deleteMemory
                            )
                        }
                        composable<EmailRoute> {
                            EmailScreen(
                                state = emailState,
                                styles = emailStyles,
                                onSelectStyle = viewModel::selectEmailStyle,
                                onIncomingChange = viewModel::updateEmailIncoming,
                                onNotesChange = viewModel::updateEmailNotes,
                                onDraftChange = viewModel::updateEmailDraft,
                                onSaveStyleInstructions = viewModel::saveEmailStyleInstructions,
                                onApplyLearnedTrait = viewModel::applyLearnedEmailTrait,
                                onRunTask = viewModel::runEmailTask,
                                onClear = viewModel::clearEmailWorkspace,
                                onToast = viewModel::showToast
                            )
                        }
                        composable<SettingsRoute> {
                            SettingsScreen(
                                settings = settings,
                                frameworks = frameworks,
                                connectionTestStatus = connectionTestStatus,
                                onSelectTheme = viewModel::setTheme,
                                onSelectEngine = viewModel::setEngine,
                                onSaveProvider = viewModel::saveProviderSettings,
                                onTestConnection = viewModel::testProviderConnection,
                                onToggleSaveHistory = viewModel::setSaveHistory,
                                onToggleMaskPii = viewModel::setMaskPii,
                                onClearHistory = viewModel::clearHistory,
                                onSaveFramework = viewModel::upsertCustomFramework,
                                onDeleteFramework = viewModel::deleteFramework,
                                onResetFrameworks = viewModel::resetDefaultFrameworks
                            )
                        }
                    }
                }
            }
        }
    }

    if (showThemePicker) {
        ThemePickerDialog(
            currentThemeId = settings.themeId,
            onSelect = viewModel::setTheme,
            onDismiss = { showThemePicker = false }
        )
    }

    if (showHistory) {
        HistoryDialog(
            history = history,
            onLoad = { text ->
                viewModel.loadTextIntoStudio(text)
                navigateToTab(StudioRoute)
            },
            onCopy = { text ->
                copyToClipboard(context, "History Prompt", text)
                viewModel.showToast("Copied from history")
            },
            onClear = viewModel::clearHistory,
            onDismiss = { showHistory = false }
        )
    }
}
