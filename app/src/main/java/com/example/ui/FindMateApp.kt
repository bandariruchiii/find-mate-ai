package com.example.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.NotificationType
import com.example.data.ReportType
import com.example.ui.components.DashboardLoadingSkeleton
import com.example.ui.components.ErrorBannerCard
import com.example.ui.screens.AgentActivityScreen
import com.example.ui.screens.AiMatchesScreen
import com.example.ui.screens.HomeDashboardScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.ReportItemScreen
import com.example.ui.screens.VerificationScreen
import com.example.ui.theme.Lavender100
import com.example.ui.theme.Lavender300
import com.example.ui.theme.Lavender500
import com.example.ui.theme.Navy700
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusCoral

const val ROUTE_HOME = "home"
const val ROUTE_REPORT_LOST = "report_lost"
const val ROUTE_REPORT_FOUND = "report_found"
const val ROUTE_MATCHES = "matches"
const val ROUTE_VERIFICATION = "verification"
const val ROUTE_NOTIFICATIONS = "notifications"
const val ROUTE_AGENTS = "agents"

private data class NavDestination(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val primaryDestinations = listOf(
    NavDestination(ROUTE_HOME, "Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    NavDestination(ROUTE_REPORT_LOST, "Report", Icons.Rounded.AddCircle, Icons.Rounded.AddCircle, "nav_report"),
    NavDestination(ROUTE_MATCHES, "Matches", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_matches"),
    NavDestination(ROUTE_VERIFICATION, "Verify", Icons.Rounded.VerifiedUser, Icons.Outlined.VerifiedUser, "nav_verify"),
    NavDestination(ROUTE_NOTIFICATIONS, "Alerts", Icons.Rounded.Notifications, Icons.Outlined.Notifications, "nav_alerts")
)

@Composable
fun FindMateApp(
    viewModel: FindMateViewModel,
    userDisplayName: String,
    onSignOutClick: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: ROUTE_HOME

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val feedback by viewModel.feedback.collectAsStateWithLifecycle()
    val visionState by viewModel.visionState.collectAsStateWithLifecycle()
    val aiMatchError by viewModel.aiMatchError.collectAsStateWithLifecycle()
    val aiVerificationError by viewModel.aiVerificationError.collectAsStateWithLifecycle()
    val aiBusyMatchId by viewModel.aiActionBusyMatchId.collectAsStateWithLifecycle()
    val activeWorkflowRun by viewModel.activeWorkflowRun.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var lastSnackbarWasError by remember { mutableStateOf(false) }
    var selectedVerificationMatchId by remember { mutableStateOf<String?>(null) }
    var pendingMatchDetailId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(feedback.snackbarMessage, feedback.errorMessage) {
        val isError = !feedback.errorMessage.isNullOrBlank()
        val msg = feedback.errorMessage ?: feedback.snackbarMessage
        if (!msg.isNullOrBlank()) {
            lastSnackbarWasError = isError
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    fun navigateTopLevel(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val unreadCount = (dashboardState as? DataUiState.Success)?.data?.unreadNotifications ?: 0

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (lastSnackbarWasError) StatusCoral else Navy900,
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                            .widthIn(max = 560.dp)
                            .fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (lastSnackbarWasError) Icons.Rounded.ErrorOutline else Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (lastSnackbarWasError) PureWhite else Lavender300,
                                modifier = Modifier.size(19.dp)
                            )
                            Text(
                                text = data.visuals.message,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = PureWhite,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            bottomBar = {
                if (!useNavRail) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            primaryDestinations.forEach { dest ->
                                val selected = currentRoute == dest.route ||
                                    (dest.route == ROUTE_REPORT_LOST && currentRoute == ROUTE_REPORT_FOUND) ||
                                    (dest.route == ROUTE_HOME && currentRoute == ROUTE_AGENTS)
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { navigateTopLevel(dest.route) },
                                    icon = {
                                        NavItemIcon(
                                            dest = dest,
                                            selected = selected,
                                            unreadCount = unreadCount
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Navy800,
                                        selectedTextColor = Navy800,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = Lavender100
                                    ),
                                    modifier = Modifier.testTag(dest.testTag)
                                )
                            }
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
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .padding(top = 12.dp, bottom = 10.dp)
                                    .size(44.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(colors = listOf(Navy900, Navy700))
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = "FindMate AI",
                                        tint = Lavender300,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    ) {
                        Spacer(modifier = Modifier.height(6.dp))
                        primaryDestinations.forEach { dest ->
                            val selected = currentRoute == dest.route ||
                                (dest.route == ROUTE_REPORT_LOST && currentRoute == ROUTE_REPORT_FOUND) ||
                                (dest.route == ROUTE_HOME && currentRoute == ROUTE_AGENTS)
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(dest.route) },
                                icon = {
                                    NavItemIcon(
                                        dest = dest,
                                        selected = selected,
                                        unreadCount = unreadCount
                                    )
                                },
                                label = {
                                    Text(
                                        text = dest.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = Navy800,
                                    selectedTextColor = Navy800,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    indicatorColor = Lavender100
                                ),
                                modifier = Modifier.testTag(dest.testTag)
                            )
                        }
                    }
                    VerticalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier.fillMaxHeight()
                    )
                }

                when (val state = dashboardState) {
                    is DataUiState.Loading -> {
                        DashboardLoadingSkeleton()
                    }

                    is DataUiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ErrorBannerCard(
                                title = "Unable to sync FindMate workspace",
                                message = state.message,
                                primaryActionLabel = "Retry Sync",
                                onPrimaryAction = { viewModel.refreshWorkspace() },
                                primaryActionTestTag = "workspace_retry_button",
                                modifier = Modifier.widthIn(max = 520.dp)
                            )
                        }
                    }

                    is DataUiState.Success -> {
                        val data = state.data
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_HOME,
                            enterTransition = { fadeIn(animationSpec = tween(180)) },
                            exitTransition = { fadeOut(animationSpec = tween(140)) },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            composable(ROUTE_HOME) {
                                HomeDashboardScreen(
                                    userDisplayName = userDisplayName,
                                    data = data,
                                    activeWorkflowRun = activeWorkflowRun,
                                    isWorkflowBusy = feedback.isBusy,
                                    isRefreshing = isRefreshing,
                                    onRefreshCloud = { viewModel.refreshWorkspace() },
                                    onRunWorkflow = { viewModel.runAiMatchScan() },
                                    onRetryWorkflow = { viewModel.retryWorkflowRun(it) },
                                    onOpenAgentHistory = { navController.navigate(ROUTE_AGENTS) },
                                    onNavigateReportLost = { navController.navigate(ROUTE_REPORT_LOST) },
                                    onNavigateReportFound = { navController.navigate(ROUTE_REPORT_FOUND) },
                                    onNavigateMatches = { navigateTopLevel(ROUTE_MATCHES) },
                                    onNavigateVerification = { navigateTopLevel(ROUTE_VERIFICATION) },
                                    onNavigateNotifications = { navigateTopLevel(ROUTE_NOTIFICATIONS) },
                                    onOpenMatchByReport = { matchId ->
                                        pendingMatchDetailId = matchId
                                        navigateTopLevel(ROUTE_MATCHES)
                                    },
                                    onOpenVerificationForMatch = { matchId ->
                                        selectedVerificationMatchId = matchId
                                        navigateTopLevel(ROUTE_VERIFICATION)
                                    },
                                    onSignOutClick = onSignOutClick
                                )
                            }

                            composable(ROUTE_AGENTS) {
                                AgentActivityScreen(
                                    activeRun = activeWorkflowRun,
                                    workflowRuns = data.workflowRuns,
                                    isBusy = feedback.isBusy,
                                    onBack = { navigateTopLevel(ROUTE_HOME) },
                                    onRunWorkflow = { viewModel.runAiMatchScan() },
                                    onRetryWorkflow = { viewModel.retryWorkflowRun(it) },
                                    onOpenMatch = { matchId ->
                                        pendingMatchDetailId = matchId
                                        navigateTopLevel(ROUTE_MATCHES)
                                    },
                                    onOpenVerification = { matchId ->
                                        selectedVerificationMatchId = matchId
                                        navigateTopLevel(ROUTE_VERIFICATION)
                                    }
                                )
                            }

                            composable(ROUTE_REPORT_LOST) {
                                ReportItemScreen(
                                    reportType = ReportType.LOST,
                                    isSubmitting = feedback.isBusy,
                                    busyMessage = feedback.busyMessage,
                                    visionState = visionState,
                                    onAnalyzePhoto = { uri -> viewModel.analyzeUploadedPhoto(uri, ReportType.LOST) },
                                    onClearVision = { viewModel.clearVisionState() },
                                    onBack = { navigateTopLevel(ROUTE_HOME) },
                                    onSwitchMode = { mode ->
                                        if (mode == ReportType.FOUND) {
                                            navController.navigate(ROUTE_REPORT_FOUND) {
                                                popUpTo(ROUTE_REPORT_LOST) { inclusive = true }
                                            }
                                        }
                                    },
                                    onSubmit = { name, desc, cat, loc, dt, uri, color, brand, features ->
                                        viewModel.submitReport(
                                            reportType = ReportType.LOST,
                                            itemName = name,
                                            description = desc,
                                            category = cat,
                                            location = loc,
                                            dateTimeText = dt,
                                            pickedPhotoUri = uri,
                                            detectedColor = color,
                                            detectedBrandOrMarkings = brand,
                                            visibleFeatures = features,
                                            onSubmitted = { navigateTopLevel(ROUTE_MATCHES) }
                                        )
                                    }
                                )
                            }

                            composable(ROUTE_REPORT_FOUND) {
                                ReportItemScreen(
                                    reportType = ReportType.FOUND,
                                    isSubmitting = feedback.isBusy,
                                    busyMessage = feedback.busyMessage,
                                    visionState = visionState,
                                    onAnalyzePhoto = { uri -> viewModel.analyzeUploadedPhoto(uri, ReportType.FOUND) },
                                    onClearVision = { viewModel.clearVisionState() },
                                    onBack = { navigateTopLevel(ROUTE_HOME) },
                                    onSwitchMode = { mode ->
                                        if (mode == ReportType.LOST) {
                                            navController.navigate(ROUTE_REPORT_LOST) {
                                                popUpTo(ROUTE_REPORT_FOUND) { inclusive = true }
                                            }
                                        }
                                    },
                                    onSubmit = { name, desc, cat, loc, dt, uri, color, brand, features ->
                                        viewModel.submitReport(
                                            reportType = ReportType.FOUND,
                                            itemName = name,
                                            description = desc,
                                            category = cat,
                                            location = loc,
                                            dateTimeText = dt,
                                            pickedPhotoUri = uri,
                                            detectedColor = color,
                                            detectedBrandOrMarkings = brand,
                                            visibleFeatures = features,
                                            onSubmitted = { navigateTopLevel(ROUTE_MATCHES) }
                                        )
                                    }
                                )
                            }

                            composable(ROUTE_MATCHES) {
                                AiMatchesScreen(
                                    matches = data.matches,
                                    reports = data.reports,
                                    isScanning = feedback.isBusy,
                                    scanMessage = feedback.busyMessage,
                                    aiError = aiMatchError,
                                    initialDetailMatchId = pendingMatchDetailId,
                                    onClearInitialDetail = { pendingMatchDetailId = null },
                                    onDismissError = { viewModel.dismissMatchError() },
                                    onRunAiScan = { viewModel.runAiMatchScan() },
                                    onOpenVerification = { matchId ->
                                        selectedVerificationMatchId = matchId
                                        navigateTopLevel(ROUTE_VERIFICATION)
                                    },
                                    onNavigateReportLost = { navController.navigate(ROUTE_REPORT_LOST) }
                                )
                            }

                            composable(ROUTE_VERIFICATION) {
                                VerificationScreen(
                                    matches = data.matches,
                                    selectedMatchId = selectedVerificationMatchId,
                                    aiBusyMatchId = aiBusyMatchId,
                                    aiError = aiVerificationError,
                                    onDismissError = { viewModel.dismissVerificationError() },
                                    onSelectMatch = { selectedVerificationMatchId = it },
                                    onGenerateQuestions = { viewModel.generateQuestionsForMatch(it) },
                                    onSubmitAnswers = { match, answers ->
                                        viewModel.submitOwnershipAnswers(match, answers)
                                    },
                                    onRunAiReview = { viewModel.runAiVerificationReview(it) },
                                    onMarkRecovered = { viewModel.markMatchRecovered(it) },
                                    onNavigateMatches = { navigateTopLevel(ROUTE_MATCHES) }
                                )
                            }

                            composable(ROUTE_NOTIFICATIONS) {
                                NotificationsScreen(
                                    notifications = data.notifications,
                                    onNotificationClick = { notif ->
                                        if (!notif.readStatus) {
                                            viewModel.markNotificationRead(notif.id)
                                        }
                                        if (notif.relatedMatchId.isNotBlank()) {
                                            when (notif.parsedType) {
                                                NotificationType.POTENTIAL_MATCH -> {
                                                    pendingMatchDetailId = notif.relatedMatchId
                                                    navigateTopLevel(ROUTE_MATCHES)
                                                }
                                                NotificationType.VERIFICATION_UPDATE,
                                                NotificationType.RECOVERY_STATUS -> {
                                                    selectedVerificationMatchId = notif.relatedMatchId
                                                    navigateTopLevel(ROUTE_VERIFICATION)
                                                }
                                            }
                                        }
                                    },
                                    onMarkAllRead = { viewModel.markAllNotificationsRead() }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NavItemIcon(
    dest: NavDestination,
    selected: Boolean,
    unreadCount: Int
) {
    val icon = if (selected) dest.selectedIcon else dest.unselectedIcon
    if (dest.route == ROUTE_NOTIFICATIONS && unreadCount > 0) {
        BadgedBox(
            badge = {
                Badge(containerColor = Lavender500, contentColor = PureWhite) {
                    Text(text = if (unreadCount > 9) "9+" else unreadCount.toString())
                }
            }
        ) {
            Icon(
                imageVector = icon,
                contentDescription = dest.label,
                modifier = Modifier.size(22.dp)
            )
        }
    } else {
        Icon(
            imageVector = icon,
            contentDescription = dest.label,
            modifier = Modifier.size(22.dp)
        )
    }
}
