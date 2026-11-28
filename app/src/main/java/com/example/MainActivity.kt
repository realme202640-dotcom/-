package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.GeminiPrivacyAnalyzer
import com.example.auth.signOutUser
import com.example.firebase.configureAppCheck
import com.example.model.IdentifierType
import com.example.network.DigitalFootprintScanner
import com.example.repository.ScanRepository
import com.example.ui.screens.AiPrivacyGuardScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScannerScreen
import com.example.ui.screens.ScanDetailScreen
import com.example.ui.theme.DigitalFootprintTheme
import com.example.viewmodel.FootprintViewModel
import com.example.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private const val ROUTE_HOME = "home"
private const val ROUTE_HISTORY = "history"
private const val ROUTE_COMPARE = "compare"
private const val ROUTE_AI_GUARD = "ai_guard"
private const val ROUTE_DETAIL = "detail"

private data class NavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainTabs = listOf(
    NavTab(ROUTE_HOME, "الرئيسية", Icons.Filled.Radar, Icons.Outlined.Radar),
    NavTab(ROUTE_HISTORY, "السجل", Icons.Filled.History, Icons.Outlined.History),
    NavTab(ROUTE_COMPARE, "المقارنة", Icons.Filled.CompareArrows, Icons.Outlined.CompareArrows),
    NavTab(ROUTE_AI_GUARD, "حارس AI", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure App Check with launch intent before setContent, ViewModels, or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            DigitalFootprintTheme {
                AppContent()
            }
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        key(user.uid) {
            AuthenticatedAppShell(
                currentUserId = user.uid,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun AuthenticatedAppShell(
    currentUserId: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: FootprintViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FootprintViewModel(
                    repository = ScanRepository(db),
                    scanner = DigitalFootprintScanner(),
                    analyzer = GeminiPrivacyAnalyzer(),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val scansState by viewModel.scansUiState.collectAsStateWithLifecycle()
    val scanProgress by viewModel.scanProgress.collectAsStateWithLifecycle()
    val selectedScanId by viewModel.selectedScanId.collectAsStateWithLifecycle()
    val activeLocalScan by viewModel.activeLocalScan.collectAsStateWithLifecycle()
    val categoryFilter by viewModel.categoryFilter.collectAsStateWithLifecycle()
    val sensitivityFilter by viewModel.sensitivityFilter.collectAsStateWithLifecycle()
    val onlyFoundFilter by viewModel.onlyFoundFilter.collectAsStateWithLifecycle()
    val aiLoadingScanId by viewModel.aiLoadingScanId.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val historyQuery by viewModel.historyQuery.collectAsStateWithLifecycle()
    val historyTypeFilter by viewModel.historyTypeFilter.collectAsStateWithLifecycle()
    val compareOlderId by viewModel.compareOlderId.collectAsStateWithLifecycle()
    val compareNewerId by viewModel.compareNewerId.collectAsStateWithLifecycle()
    val aiGuardState by viewModel.aiGuardState.collectAsStateWithLifecycle()
    val actionMessage by viewModel.actionMessage.collectAsStateWithLifecycle()
    val safeBrowsingState by viewModel.safeBrowsingState.collectAsStateWithLifecycle()
    val aiSearchAssistState by viewModel.aiSearchAssistState.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(actionMessage) {
        val msg = actionMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearActionMessage()
        }
    }

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showNavigationChrome = currentRoute != ROUTE_DETAIL

    val allScans = (scansState as? UiState.Success)?.data.orEmpty()
    val activeDetailScan = allScans.firstOrNull { it.id == selectedScanId } ?: activeLocalScan

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showNavigationChrome && !useNavRail) {
                    NavigationBar {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("nav_${tab.route}")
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
                if (showNavigationChrome && useNavRail) {
                    NavigationRail {
                        mainTabs.forEach { tab ->
                            val selected = currentRoute == tab.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    navController.navigate(tab.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag("rail_${tab.route}")
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = ROUTE_HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(ROUTE_HOME) {
                        HomeScannerScreen(
                            scansState = scansState,
                            scanProgress = scanProgress,
                            safeBrowsingState = safeBrowsingState,
                            aiSearchAssistState = aiSearchAssistState,
                            userEmail = userEmail,
                            onStartScan = { idInput, idType ->
                                viewModel.startRealScan(idInput, idType) {
                                    navController.navigate(ROUTE_DETAIL)
                                }
                            },
                            onRequestAiSearchAssist = viewModel::requestAiSearchAssist,
                            onClearAiSearchAssist = viewModel::clearAiSearchAssist,
                            onOpenScanDetail = { scan ->
                                viewModel.selectScan(scan)
                                navController.navigate(ROUTE_DETAIL)
                            },
                            onToggleSafeBrowsing = viewModel::toggleOneTapSafeBrowsing,
                            onTogglePlatformHardening = viewModel::togglePlatformHardening,
                            onSignOut = {
                                signOutUser(credentialManager, scope)
                            }
                        )
                    }

                    composable(ROUTE_HISTORY) {
                        HistoryScreen(
                            scansState = scansState,
                            searchQuery = historyQuery,
                            typeFilter = historyTypeFilter,
                            onSearchQueryChange = viewModel::setHistoryQuery,
                            onTypeFilterChange = viewModel::setHistoryTypeFilter,
                            onOpenScan = { scan ->
                                viewModel.selectScan(scan)
                                navController.navigate(ROUTE_DETAIL)
                            },
                            onDeleteScan = viewModel::deleteScan
                        )
                    }

                    composable(ROUTE_COMPARE) {
                        CompareScreen(
                            scansState = scansState,
                            selectedOlderId = compareOlderId,
                            selectedNewerId = compareNewerId,
                            onSelectPair = viewModel::selectComparisonPair,
                            buildComparison = viewModel::buildComparison
                        )
                    }

                    composable(ROUTE_AI_GUARD) {
                        AiPrivacyGuardScreen(
                            scansState = scansState,
                            aiGuardState = aiGuardState,
                            onCheckPostText = viewModel::checkPostPrivacy
                        )
                    }

                    composable(ROUTE_DETAIL) {
                        val detail = activeDetailScan
                        if (detail == null) {
                            LaunchedEffect(Unit) {
                                navController.popBackStack()
                            }
                        } else {
                            val sameIdScans = allScans.filter {
                                it.identifier.equals(detail.identifier, ignoreCase = true)
                            }
                            ScanDetailScreen(
                                scan = detail,
                                hasSameIdentifierHistory = sameIdScans.size >= 2,
                                categoryFilter = categoryFilter,
                                sensitivityFilter = sensitivityFilter,
                                onlyFoundFilter = onlyFoundFilter,
                                isAiLoading = aiLoadingScanId == detail.id,
                                aiError = aiError,
                                onBack = { navController.popBackStack() },
                                onCategoryFilterChange = viewModel::setCategoryFilter,
                                onSensitivityFilterChange = viewModel::setSensitivityFilter,
                                onOnlyFoundChange = viewModel::setOnlyFoundFilter,
                                onExportPdf = {
                                    viewModel.exportPdf(context, detail) { intent ->
                                        context.startActivity(intent)
                                    }
                                },
                                onRegenerateAi = { viewModel.regenerateAiForScan(detail) },
                                onCompareSameIdentifier = {
                                    val older = sameIdScans.getOrNull(1)
                                    val newer = sameIdScans.firstOrNull()
                                    if (older != null && newer != null) {
                                        viewModel.selectComparisonPair(older.id, newer.id)
                                    }
                                    navController.navigate(ROUTE_COMPARE) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                    }
                                },
                                onDeepScanUsername = { username ->
                                    navController.popBackStack()
                                    viewModel.startRealScan(username, IdentifierType.USERNAME) {
                                        navController.navigate(ROUTE_DETAIL)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
