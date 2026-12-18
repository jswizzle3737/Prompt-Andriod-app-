package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.outlined.Insights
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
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
import com.example.firebase.FirestoreSyncRepository
import com.example.firebase.authStateFlow
import com.example.firebase.configureAppCheck
import com.example.firebase.signOutFromGoogle
import com.example.model.AppSettings
import com.example.model.EngineType
import com.example.ui.components.HistoryDialog
import com.example.ui.components.OnboardingGuideDialog
import com.example.ui.components.PromptAnalyticsDialog
import com.example.ui.components.StarterPacksDialog
import com.example.ui.components.ThemePickerDialog
import com.example.ui.components.ThemeSwatchDots
import com.example.ui.components.copyToClipboard
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EmailScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioScreen
import com.example.ui.theme.LocalExtendedColors
import com.example.ui.theme.PromptOptimizerTheme
import com.example.ui.theme.findPromptTheme
import com.example.viewmodel.AppViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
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

private val NAV_TABS = listOf(
    NavTab(StudioRoute, R.string.nav_studio, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_studio"),
    NavTab(LibraryRoute, R.string.nav_library, Icons.Filled.Bookmarks, Icons.Outlined.Bookmarks, "nav_library"),
    NavTab(MemoryRoute, R.string.nav_memory, Icons.Filled.Memory, Icons.Outlined.Memory, "nav_memory"),
    NavTab(EmailRoute, R.string.nav_email, Icons.Filled.Email, Icons.Outlined.Email, "nav_email"),
    NavTab(SettingsRoute, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
)

private data class IncomingSharePayload(
    val text: String,
    val subject: String
)

class MainActivity : ComponentActivity() {

    private val incomingShareFlow = MutableStateFlow<IncomingSharePayload?>(null)
    private val shortcutRouteFlow = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        captureIncomingIntent(intent)

        setContent {
            val auth = remember { Firebase.auth }
            val currentUser by auth.authStateFlow()
                .collectAsStateWithLifecycle(initialValue = auth.currentUser)

            val themeRepo = remember { PromptRepository(applicationContext) }
            val preAuthSettings by themeRepo.settingsFlow
                .collectAsStateWithLifecycle(initialValue = AppSettings())

            val pendingShare by incomingShareFlow.collectAsStateWithLifecycle()
            val pendingShortcut by shortcutRouteFlow.collectAsStateWithLifecycle()

            PromptOptimizerTheme(themeId = preAuthSettings.themeId) {
                val user = currentUser
                if (user == null) {
                    // Mandatory Auth Gating: Feature ViewModels & Firestore listeners never start unauthenticated
                    AuthScreen(onAuthSuccess = { /* authStateFlow updates automatically */ })
                } else {
                    key(user.uid) {
                        AuthenticatedPromptOptimizerShell(
                            currentUserId = user.uid,
                            userEmail = user.email,
                            incomingShare = pendingShare,
                            onConsumeIncomingShare = { incomingShareFlow.value = null },
                            shortcutRoute = pendingShortcut,
                            onConsumeShortcutRoute = { shortcutRouteFlow.value = null }
                        )
                    }
                }
            }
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
        private const val ACTION_OPEN_STUDIO = "com.example.action.OPEN_STUDIO"
        private const val ACTION_OPEN_EMAIL = "com.example.action.OPEN_EMAIL"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedPromptOptimizerShell(
    currentUserId: String,
    userEmail: String?,
    incomingShare: IncomingSharePayload?,
    onConsumeIncomingShare: () -> Unit,
    shortcutRoute: String?,
    onConsumeShortcutRoute: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AppViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY])
                val savedState = createSavedStateHandle()
                val databaseId = app.getString(R.string.firestore_database_id)
                val firestore = FirebaseFirestore.getInstance(databaseId)
                AppViewModel(
                    repository = PromptRepository(app.applicationContext),
                    firestoreSync = FirestoreSyncRepository(firestore),
                    currentUserId = currentUserId,
                    savedStateHandle = savedState
                )
            }
        }
    )

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val apiKeys by viewModel.apiKeys.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val studioState by viewModel.studio.collectAsStateWithLifecycle()
    val emailState by viewModel.email.collectAsStateWithLifecycle()
    val frameworks by viewModel.frameworks.collectAsStateWithLifecycle()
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
    val analytics by viewModel.analytics.collectAsStateWithLifecycle()

    var showThemePicker by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showStarterPacks by remember { mutableStateOf(false) }
    var showAnalytics by remember { mutableStateOf(false) }
    var showOnboarding by remember { mutableStateOf(false) }
    var checkedInitialOnboarding by remember(currentUserId) { mutableStateOf(false) }
    val latestSettings by rememberUpdatedState(settings)

    LaunchedEffect(currentUserId) {
        if (!checkedInitialOnboarding) {
            delay(450L)
            checkedInitialOnboarding = true
            if (!latestSettings.hasCompletedOnboarding) {
                showOnboarding = true
            }
        }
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

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val activeThemeSpec = findPromptTheme(settings.themeId)
    val activeEngine = EngineType.fromId(settings.engineId)
    val ext = LocalExtendedColors.current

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
                            onClick = { showAnalytics = true },
                            modifier = Modifier.testTag("topbar_insights_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Insights,
                                contentDescription = stringResource(R.string.cd_insights),
                                modifier = Modifier.size(22.dp)
                            )
                        }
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
                            val attachable = remember(allMemories) { allMemories.filter { !it.isPrivate && !it.isArchived } }
                            StudioScreen(
                                state = studioState,
                                settings = settings,
                                frameworks = frameworks,
                                attachableMemories = attachable,
                                smartShareBanner = smartShareBanner,
                                onDraftChange = viewModel::updateDraft,
                                onRedactSecrets = viewModel::redactDraftSecrets,
                                onClear = viewModel::clearStudio,
                                onSelectFramework = viewModel::selectFramework,
                                onSelectMode = viewModel::selectMode,
                                onSelectIntensity = viewModel::selectIntensity,
                                onSelectTargetProfile = viewModel::selectTargetProfile,
                                onSelectProfile = viewModel::selectProfile,
                                onSelectDiffViewMode = viewModel::setDiffViewMode,
                                onAcceptResult = viewModel::acceptOptimizedResult,
                                onRevertResult = viewModel::revertToOriginalDraft,
                                onSelectVersion = viewModel::selectVersion,
                                onToggleMemory = viewModel::toggleAttachedMemory,
                                onOptimize = { quickAction -> viewModel.runOptimize(quickAction) },
                                onCancelStream = viewModel::cancelStudioStream,
                                onOfflineFallback = viewModel::runOfflineFallback,
                                onRunWorkflow = viewModel::runWorkflow,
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
                                userEmail = userEmail,
                                cloudSyncState = cloudSyncState,
                                settings = settings,
                                apiKeys = apiKeys,
                                frameworks = frameworks,
                                connectionTestStatus = connectionTestStatus,
                                onSignOut = {
                                    signOutFromGoogle(
                                        credentialManager = credentialManager,
                                        scope = scope
                                    )
                                },
                                onSelectTheme = viewModel::setTheme,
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
                                onExportBackupJson = viewModel::exportBackupJson,
                                onIsEncryptedBackup = viewModel::isEncryptedBackup,
                                onImportBackupJson = viewModel::importBackupJson,
                                onOpenInsights = { showAnalytics = true },
                                onOpenOnboarding = { showOnboarding = true },
                                onToast = viewModel::showToast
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
                copyToClipboard(context, "History Prompt", text, isSensitive = true)
                viewModel.showToast("Copied from history")
            },
            onClear = viewModel::clearHistory,
            onDismiss = { showHistory = false }
        )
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
