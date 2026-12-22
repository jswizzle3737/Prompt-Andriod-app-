package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.model.HistoryEntry
import com.example.ui.screens.HistoryList
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Email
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.PromptRepository
import com.example.model.EngineType
import com.example.ui.components.OnboardingGuideDialog
import com.example.ui.components.PromptAnalyticsDialog
import com.example.ui.components.StarterPacksDialog
import com.example.ui.components.copyToClipboard
import com.example.ui.screens.EmailScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.review.InAppReviewManager
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme
import com.example.viewmodel.AppViewModel
import kotlinx.coroutines.flow.MutableStateFlow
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

private val STUDIO_TAB = NavTab(StudioRoute, R.string.nav_optimize, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_studio")
private val LIBRARY_TAB = NavTab(LibraryRoute, R.string.nav_library, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks, "nav_library")
private val EMAIL_TAB = NavTab(EmailRoute, R.string.nav_email, Icons.Filled.Email, Icons.Outlined.Email, "nav_email")
private val SETTINGS_TAB = NavTab(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")

/** Email only gets a tab once it's switched on in Settings → Features. Memory lives inside Settings. */
private fun navTabs(emailEnabled: Boolean): List<NavTab> =
    listOfNotNull(STUDIO_TAB, LIBRARY_TAB, EMAIL_TAB.takeIf { emailEnabled }, SETTINGS_TAB)

private data class IncomingSharePayload(
    val text: String,
    val subject: String
)

class MainActivity : ComponentActivity() {

    private val incomingShareFlow = MutableStateFlow<IncomingSharePayload?>(null)
    private val shortcutRouteFlow = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // A recreated activity (rotation, dark mode) keeps its old intent; reading it again would overwrite the draft.
        if (savedInstanceState == null) captureIncomingIntent(intent)

        setContent {
            val pendingShare by incomingShareFlow.collectAsStateWithLifecycle()
            val pendingShortcut by shortcutRouteFlow.collectAsStateWithLifecycle()

            PromptOptimizerShell(
                incomingShare = pendingShare,
                onConsumeIncomingShare = { incomingShareFlow.value = null },
                shortcutRoute = pendingShortcut,
                onConsumeShortcutRoute = { shortcutRouteFlow.value = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        captureIncomingIntent(intent)
    }

    private fun captureIncomingIntent(intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_SEND -> if (intent.type == "text/plain") {
                val shared = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim().orEmpty()
                if (shared.isNotEmpty()) {
                    incomingShareFlow.value = IncomingSharePayload(shared, subject)
                }
            }
            ACTION_OPEN_STUDIO -> shortcutRouteFlow.value = AppViewModel.ROUTE_STUDIO
            ACTION_OPEN_EMAIL -> shortcutRouteFlow.value = AppViewModel.ROUTE_EMAIL
        }
    }

    companion object {
        internal const val ACTION_OPEN_STUDIO = "com.example.action.OPEN_STUDIO"
        internal const val ACTION_OPEN_EMAIL = "com.example.action.OPEN_EMAIL"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PromptOptimizerShell(
    incomingShare: IncomingSharePayload?,
    onConsumeIncomingShare: () -> Unit,
    shortcutRoute: String?,
    onConsumeShortcutRoute: () -> Unit
) {
    val context = LocalContext.current

    val viewModel: AppViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val savedState = createSavedStateHandle()
                AppViewModel(
                    repository = PromptRepository.getInstance(app.applicationContext),
                    savedStateHandle = savedState
                )
            }
        }
    )

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val studioState by viewModel.studio.collectAsStateWithLifecycle()
    val emailState by viewModel.email.collectAsStateWithLifecycle()
    val frameworks by viewModel.frameworks.collectAsStateWithLifecycle()
    val workflows by viewModel.workflows.collectAsStateWithLifecycle()
    val allLibrary by viewModel.library.collectAsStateWithLifecycle()
    val filteredLibrary by viewModel.filteredLibrary.collectAsStateWithLifecycle()
    val libraryQuery by viewModel.libraryQuery.collectAsStateWithLifecycle()
    val libraryLabel by viewModel.libraryLabelFilter.collectAsStateWithLifecycle()
    val templateVarDrafts by viewModel.templateVarDrafts.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val allMemories by viewModel.memories.collectAsStateWithLifecycle()
    val filteredMemories by viewModel.filteredMemories.collectAsStateWithLifecycle()
    val selectedMemoryProject by viewModel.memoryProjectFilter.collectAsStateWithLifecycle()
    val memoryQuery by viewModel.memoryQuery.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val emailStyles by viewModel.emailStyles.collectAsStateWithLifecycle()
    val connectionTestStatus by viewModel.connectionTestStatus.collectAsStateWithLifecycle()
    val smartShareBanner by viewModel.smartShareBanner.collectAsStateWithLifecycle()
    val pendingNavRoute by viewModel.pendingNavRoute.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val draftReplaced by viewModel.draftReplaced.collectAsStateWithLifecycle()
    val pendingInAppReview by viewModel.pendingInAppReview.collectAsStateWithLifecycle()
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()

    var showStarterPacks by remember { mutableStateOf(false) }
    var showAnalytics by remember { mutableStateOf(false) }
    var showOnboarding by remember { mutableStateOf(false) }

    // Read persisted settings, not the StateFlow's placeholder default, so returning users never see it again.
    LaunchedEffect(Unit) {
        if (viewModel.needsOnboarding()) showOnboarding = true
    }

    fun navigateToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(incomingShare) {
        val share = incomingShare ?: return@LaunchedEffect
        viewModel.handleIncomingShare(share.text, share.subject)
        onConsumeIncomingShare()
    }

    LaunchedEffect(shortcutRoute) {
        val route = shortcutRoute ?: return@LaunchedEffect
        viewModel.openRouteFromShortcut(route)
        onConsumeShortcutRoute()
    }

    LaunchedEffect(pendingNavRoute) {
        when (pendingNavRoute) {
            AppViewModel.ROUTE_EMAIL -> {
                navigateToTab(EmailRoute)
                viewModel.consumePendingNavRoute()
            }
            AppViewModel.ROUTE_STUDIO -> {
                navigateToTab(StudioRoute)
                viewModel.consumePendingNavRoute()
            }
        }
    }

    LaunchedEffect(toastMessage) {
        val msg = toastMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.consumeToast()
    }

    LaunchedEffect(pendingInAppReview) {
        if (!pendingInAppReview) return@LaunchedEffect
        viewModel.consumePendingInAppReview()
        val launched = InAppReviewManager.requestAndLaunchInAppReview(context)
        if (launched) {
            viewModel.markInAppReviewPrompted()
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val activeEngine = EngineType.fromId(settings.engineId)
    val tabs = navTabs(settings.emailEnabled)
    val onMemoryScreen = currentDestination?.hasRoute(MemoryRoute::class) == true
    val currentTab = tabs.find { currentDestination?.hasRoute(it.route::class) == true }
    val scope = rememberCoroutineScope()
    val clearedMessage = stringResource(R.string.cleared_prompt)
    val replacedMessage = stringResource(R.string.replaced_prompt)
    val undoLabel = stringResource(R.string.action_undo)
    val reviewUnavailableMessage = stringResource(R.string.settings_rate_review_unavailable)

    suspend fun offerStudioUndo(message: String) {
        snackbarHostState.currentSnackbarData?.dismiss()
        val result = snackbarHostState.showSnackbar(message, actionLabel = undoLabel, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoClearStudio()
    }

    fun clearStudioWithUndo() {
        viewModel.clearStudio()
        scope.launch { offerStudioUndo(clearedMessage) }
    }

    LaunchedEffect(draftReplaced) {
        if (!draftReplaced) return@LaunchedEffect
        viewModel.consumeDraftReplaced()
        scope.launch { offerStudioUndo(replacedMessage) }
    }

    // Turning Email off while looking at it would leave a screen with no tab.
    LaunchedEffect(settings.emailEnabled, currentDestination) {
        if (!settings.emailEnabled && currentDestination?.hasRoute(EmailRoute::class) == true) navigateToTab(StudioRoute)
    }

    PromptOptimizerTheme(settings = settings) {
        val ext = LocalExtendedColors.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown && (event.isCtrlPressed || event.isMetaPressed)) {
                        val targetIndex = when (event.key) {
                            Key.One -> 0
                            Key.Two -> 1
                            Key.Three -> 2
                            Key.Four -> 3
                            else -> -1
                        }
                        if (targetIndex in tabs.indices) {
                            navigateToTab(tabs[targetIndex].route)
                            true
                        } else {
                            false
                        }
                    } else {
                        false
                    }
                }
        ) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                // Keep messages clear of the action bar pinned at the bottom of Optimize.
                SnackbarHost(snackbarHostState, Modifier.padding(bottom = if (currentTab == STUDIO_TAB) 68.dp else 0.dp))
            },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onSurface
                    ),
                    navigationIcon = {
                        if (onMemoryScreen) {
                            IconButton(onClick = { navController.popBackStack() }, modifier = Modifier.testTag("topbar_back_button")) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                            }
                        }
                    },
                    title = {
                        Text(
                            text = when {
                                onMemoryScreen -> stringResource(R.string.nav_memory)
                                currentTab == null || currentTab == STUDIO_TAB -> stringResource(R.string.app_name)
                                else -> stringResource(currentTab.labelRes)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    actions = {
                        // The active AI engine, one tap from changing it.
                        if (currentTab == STUDIO_TAB || currentTab == EMAIL_TAB) {
                            Surface(
                                onClick = { navigateToTab(SettingsRoute) },
                                shape = RoundedCornerShape(999.dp),
                                color = ext.accentSoft,
                                modifier = Modifier
                                    .padding(end = 12.dp)
                                    .testTag("topbar_engine_chip")
                            ) {
                                Text(
                                    text = activeEngine.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = ext.accentFg,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true ||
                                (tab == SETTINGS_TAB && onMemoryScreen)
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
                    // Otherwise imePadding() counts the tab bar twice and leaves a gap above the keyboard.
                    .consumeWindowInsets(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true ||
                                (tab == SETTINGS_TAB && onMemoryScreen)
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
                            val attachable = remember(allMemories) { allMemories.filter { !it.isPrivate && !it.isArchived } }
                            val privateCount = remember(allMemories) { allMemories.count { it.isPrivate && !it.isArchived } }
                            StudioScreen(
                                state = studioState,
                                settings = settings,
                                frameworks = frameworks,
                                workflows = workflows,
                                memoryProjects = projects,
                                attachableMemories = attachable,
                                privateMemoryCount = privateCount,
                                smartShareBanner = smartShareBanner,
                                onDraftChange = viewModel::updateDraft,
                                onRedactSecrets = viewModel::redactDraftSecrets,
                                onClear = ::clearStudioWithUndo,
                                onSelectFramework = viewModel::selectFramework,
                                onSelectMode = viewModel::selectMode,
                                onSelectIntensity = viewModel::selectIntensity,
                                onSelectTargetProfile = viewModel::selectTargetProfile,
                                onSelectProfile = viewModel::selectProfile,
                                onSelectOutputLanguage = viewModel::selectOutputLanguage,
                                onResetOptions = viewModel::resetOptimizeOptions,
                                onSelectDiffViewMode = viewModel::setDiffViewMode,
                                onAcceptResult = viewModel::acceptOptimizedResult,
                                onRevertResult = viewModel::revertToOriginalDraft,
                                onSelectVersion = viewModel::selectVersion,
                                onToggleMemory = viewModel::toggleAttachedMemory,
                                onQuickAddAndAttachMemory = viewModel::quickAddAndAttachMemory,
                                onOpenMemory = { navController.navigate(MemoryRoute) { launchSingleTop = true } },
                                onOptimize = { quickAction -> viewModel.runOptimize(quickAction) },
                                onCancelStream = viewModel::cancelStudioStream,
                                onOfflineFallback = viewModel::runOfflineFallback,
                                onRunWorkflow = viewModel::runWorkflow,
                                onManageWorkflows = { navigateToTab(SettingsRoute) },
                                onSaveToLibrary = viewModel::saveCurrentToLibrary,
                                onSwitchShareToEmail = viewModel::routeShareToEmail,
                                onDismissShareBanner = viewModel::dismissSmartShare,
                                onAppendVoiceText = viewModel::appendDictatedStudioDraft,
                                onRequestClarify = viewModel::requestClarifyingQuestions,
                                onSelectClarifyOption = viewModel::updateClarifySelection,
                                onClarifyCustomAnswerChange = viewModel::updateClarifyCustomAnswer,
                                onApplyClarifyAndOptimize = viewModel::applyClarifyAndOptimize,
                                onDismissClarify = viewModel::dismissClarify,
                                onGenerateVariants = viewModel::generateCompetingVariants,
                                onUseVariant = viewModel::applyVariant,
                                onDismissVariants = viewModel::clearVariants,
                                onApplyTraitFix = viewModel::applyTraitFix,
                                onToast = viewModel::showToast
                            )
                        }
                        composable<LibraryRoute> {
                            LibraryHub(
                                history = history,
                                onReuseHistory = { text ->
                                    viewModel.loadTextIntoStudio(text)
                                    navigateToTab(StudioRoute)
                                },
                                onCopyHistory = { text ->
                                    copyToClipboard(context, "History Prompt", text, isSensitive = true)
                                    viewModel.showToast("Copied")
                                },
                                onClearHistory = viewModel::clearHistory
                            ) {
                                LibraryScreen(
                                    allEntries = allLibrary,
                                    filteredEntries = filteredLibrary,
                                    searchQuery = libraryQuery,
                                    activeLabel = libraryLabel,
                                    templateVarDrafts = templateVarDrafts,
                                    onSearchChange = viewModel::updateLibrarySearch,
                                    onLabelFilterChange = viewModel::updateLibraryLabelFilter,
                                    onUpdateTemplateVar = viewModel::updateTemplateVariable,
                                    onClearTemplateVars = viewModel::clearTemplateVariables,
                                    onAddPrompt = viewModel::addLibraryPrompt,
                                    onUpdatePrompt = viewModel::updateLibraryPrompt,
                                    onToggleFavorite = viewModel::toggleFavorite,
                                    onDeletePrompt = viewModel::deleteLibraryPrompt,
                                    onLoadInStudio = { text ->
                                        viewModel.loadTextIntoStudio(text)
                                        navigateToTab(StudioRoute)
                                    },
                                    onOpenStarterPacks = { showStarterPacks = true },
                                    onToast = viewModel::showToast
                                )
                            }
                        }
                        composable<MemoryRoute> {
                            MemoryScreen(
                                projects = projects,
                                allMemories = allMemories,
                                filteredMemories = filteredMemories,
                                selectedProjectId = selectedMemoryProject,
                                searchQuery = memoryQuery,
                                attachedMemoryIds = studioState.attachedMemoryIds,
                                secureScreenEnabled = settings.securePrivateMemoryScreen,
                                onSelectProject = viewModel::updateMemoryProjectFilter,
                                onSearchChange = viewModel::updateMemorySearch,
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
                                settings = settings,
                                styles = emailStyles,
                                smartShareBanner = smartShareBanner,
                                onSelectStyle = viewModel::selectEmailStyle,
                                onIncomingChange = viewModel::updateEmailIncoming,
                                onNotesChange = viewModel::updateEmailNotes,
                                onDraftChange = viewModel::updateEmailDraft,
                                onSaveStyleInstructions = viewModel::saveEmailStyleInstructions,
                                onApplyLearnedTrait = viewModel::applyLearnedEmailTrait,
                                onRunTask = { task -> viewModel.runEmailTask(task) },
                                onCancelStream = viewModel::cancelEmailStream,
                                onOfflineFallback = viewModel::runEmailOfflineFallback,
                                onClear = viewModel::clearEmailWorkspace,
                                onSwitchShareToStudio = viewModel::routeShareToStudio,
                                onDismissShareBanner = viewModel::dismissSmartShare,
                                onAppendVoiceNotes = viewModel::appendDictatedEmailNotes,
                                onToast = viewModel::showToast
                            )
                        }
                        composable<SettingsRoute> {
                            SettingsScreen(
                                settings = settings,
                                apiKeys = apiKeys,
                                frameworks = frameworks,
                                workflows = workflows,
                                connectionTestStatus = connectionTestStatus,
                                memoryProjectCount = projects.size,
                                memoryNoteCount = allMemories.size,
                                onSelectTheme = viewModel::setTheme,
                                onSelectColorMode = viewModel::setColorMode,
                                onSelectFontStyle = viewModel::setFontStyle,
                                onSelectFontScale = viewModel::setFontScale,
                                onToggleCompactSpacing = viewModel::setCompactSpacing,
                                onToggleEmail = viewModel::setEmailEnabled,
                                onOpenMemory = { navController.navigate(MemoryRoute) { launchSingleTop = true } },
                                onOpenStarterPacks = { showStarterPacks = true },
                                onSelectEngine = viewModel::setEngine,
                                onSaveProviderAndKeys = viewModel::saveProviderAndKeys,
                                onTestConnection = viewModel::testProviderConnection,
                                onToggleSaveHistory = viewModel::setSaveHistory,
                                onToggleMaskPii = viewModel::setMaskPii,
                                onToggleSecureMemoryScreen = viewModel::setSecurePrivateMemoryScreen,
                                onClearHistory = viewModel::clearHistory,
                                onSaveFramework = viewModel::upsertCustomFramework,
                                onDeleteFramework = viewModel::deleteFramework,
                                onResetFrameworks = viewModel::resetDefaultFrameworks,
                                onSaveWorkflow = viewModel::upsertCustomWorkflow,
                                onDeleteWorkflow = viewModel::deleteWorkflow,
                                onResetWorkflows = viewModel::resetDefaultWorkflows,
                                onExportBackupJson = viewModel::exportBackupJson,
                                onIsEncryptedBackup = viewModel::isEncryptedBackup,
                                onPreviewBackupJson = viewModel::previewBackupImport,
                                onImportBackupJson = viewModel::importBackupJson,
                                onOpenInsights = { showAnalytics = true },
                                onOpenOnboarding = { showOnboarding = true },
                                onRateAndReview = {
                                    if (!InAppReviewManager.openPlayStoreListing(context)) {
                                        viewModel.showToast(reviewUnavailableMessage)
                                    }
                                },
                                onToast = viewModel::showToast
                            )
                        }
                    }
                }
            }
        }
    }

    if (showStarterPacks) {
        StarterPacksDialog(
            onAddTemplate = viewModel::importStarterTemplate,
            onAddPack = viewModel::importStarterPack,
            onUseTemplateInStudio = { tpl ->
                viewModel.loadTextIntoStudio(tpl.text)
                navigateToTab(StudioRoute)
            },
            onDismiss = { showStarterPacks = false }
        )
    }

    if (showAnalytics) {
        PromptAnalyticsDialog(
            summary = analytics,
            onDismiss = { showAnalytics = false }
        )
    }

    if (showOnboarding) {
        OnboardingGuideDialog(
            onOpenStarterPacks = {
                viewModel.completeOnboarding()
                showOnboarding = false
                showStarterPacks = true
            },
            onDismiss = {
                showOnboarding = false
                viewModel.completeOnboarding()
            }
        )
    }
    }
}

/** Library = saved prompts plus the history of everything optimized. */
@Composable
private fun LibraryHub(
    history: List<HistoryEntry>,
    onReuseHistory: (String) -> Unit,
    onCopyHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    savedContent: @Composable () -> Unit
) {
    var tabIndex by rememberSaveable { mutableStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tabIndex, containerColor = MaterialTheme.colorScheme.background) {
            listOf("Saved", "History").forEachIndexed { idx, label ->
                Tab(
                    selected = tabIndex == idx,
                    onClick = { tabIndex = idx },
                    text = { Text(label, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("library_tab_${label.lowercase()}")
                )
            }
        }
        Box(modifier = Modifier.weight(1f)) {
            if (tabIndex == 0) savedContent()
            else HistoryList(history = history, onReuse = onReuseHistory, onCopy = onCopyHistory, onClear = onClearHistory)
        }
    }
}
