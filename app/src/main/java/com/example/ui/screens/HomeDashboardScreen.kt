package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.FindInPage
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentWorkflowRun
import com.example.data.ItemReport
import com.example.data.ReportType
import com.example.data.WorkflowRunStatus
import com.example.ui.FindMateDashboardData
import com.example.ui.components.AgentActivityPanel
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FullScreenImagePreviewDialog
import com.example.ui.components.ItemPhoto
import com.example.ui.components.ReportStatusBadge
import com.example.ui.components.ReportTypeBadge
import com.example.ui.theme.Lavender100
import com.example.ui.theme.Lavender200
import com.example.ui.theme.Lavender300
import com.example.ui.theme.Lavender50
import com.example.ui.theme.Lavender500
import com.example.ui.theme.Lavender600
import com.example.ui.theme.Navy600
import com.example.ui.theme.Navy700
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCoralContainer
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenContainer
import com.example.ui.theme.StatusTeal
import com.example.ui.theme.StatusTealContainer

@Composable
fun HomeDashboardScreen(
    userDisplayName: String,
    data: FindMateDashboardData,
    activeWorkflowRun: AgentWorkflowRun?,
    isWorkflowBusy: Boolean,
    isRefreshing: Boolean = false,
    onRefreshCloud: () -> Unit = {},
    onRunWorkflow: () -> Unit,
    onRetryWorkflow: (AgentWorkflowRun) -> Unit,
    onOpenAgentHistory: () -> Unit,
    onNavigateReportLost: () -> Unit,
    onNavigateReportFound: () -> Unit,
    onNavigateMatches: () -> Unit,
    onNavigateVerification: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onOpenMatchByReport: (String) -> Unit,
    onOpenVerificationForMatch: (String) -> Unit,
    onSignOutClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedFilter by remember { mutableStateOf("ALL") }
    var zoomedReport by remember { mutableStateOf<ItemReport?>(null) }

    val filteredReports = remember(data.reports, selectedFilter) {
        when (selectedFilter) {
            "LOST" -> data.reports.filter { it.parsedType == ReportType.LOST }
            "FOUND" -> data.reports.filter { it.parsedType == ReportType.FOUND }
            else -> data.reports
        }
    }

    val latestWorkflowRun = remember(activeWorkflowRun, data.workflowRuns) {
        if (activeWorkflowRun != null && activeWorkflowRun.parsedOverallStatus == WorkflowRunStatus.RUNNING) {
            activeWorkflowRun
        } else {
            data.workflowRuns.firstOrNull() ?: activeWorkflowRun
        }
    }

    val firstName = userDisplayName.trim().split(" ").firstOrNull().takeIf { !it.isNullOrBlank() } ?: "there"

    BoxWithConstraints(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        val isWideLayout = maxWidth >= 680.dp
        val reportRows = remember(filteredReports, isWideLayout) {
            if (isWideLayout) filteredReports.chunked(2) else filteredReports.map { listOf(it) }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Executive Welcome Hero Card
            item {
                WelcomeHeroCard(
                    firstName = firstName,
                    totalReports = data.reports.size,
                    activeMatches = data.matches.size,
                    pendingVerifications = data.pendingVerifications,
                    unreadNotifications = data.unreadNotifications,
                    isRefreshing = isRefreshing,
                    onRefreshClick = onRefreshCloud,
                    onNotificationsClick = onNavigateNotifications,
                    onOpenMatches = onNavigateMatches,
                    onOpenVerification = onNavigateVerification,
                    onSignOutClick = onSignOutClick
                )
            }

            // Bento KPI Metrics Row (Lost / Found / Successful Matches)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMetricCard(
                        label = "Lost Items",
                        caption = "Active search",
                        value = data.totalLost,
                        icon = Icons.Rounded.SearchOff,
                        accentColor = StatusCoral,
                        iconBg = StatusCoralContainer,
                        selected = selectedFilter == "LOST",
                        onClick = {
                            selectedFilter = if (selectedFilter == "LOST") "ALL" else "LOST"
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_lost_items")
                    )
                    StatMetricCard(
                        label = "Found Items",
                        caption = "Ready to claim",
                        value = data.totalFound,
                        icon = Icons.Rounded.VolunteerActivism,
                        accentColor = StatusTeal,
                        iconBg = StatusTealContainer,
                        selected = selectedFilter == "FOUND",
                        onClick = {
                            selectedFilter = if (selectedFilter == "FOUND") "ALL" else "FOUND"
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_found_items")
                    )
                    StatMetricCard(
                        label = "Matches",
                        caption = "AI paired",
                        value = data.successfulMatches,
                        icon = Icons.Rounded.CheckCircle,
                        accentColor = StatusGreen,
                        iconBg = StatusGreenContainer,
                        selected = false,
                        onClick = onNavigateMatches,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("stat_successful_matches")
                    )
                }
            }

            // Responsive Quick Action Bento Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Quick Actions",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "AI-assisted workflow",
                            style = MaterialTheme.typography.labelSmall,
                            color = Lavender600
                        )
                    }

                    if (isWideLayout) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            QuickActionButton(
                                title = "Report Lost",
                                subtitle = "Missing an item?",
                                icon = Icons.Rounded.AddCircleOutline,
                                gradientColors = listOf(Navy900, Navy700),
                                contentColor = PureWhite,
                                onClick = onNavigateReportLost,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_action_report_lost")
                            )
                            QuickActionButton(
                                title = "Report Found",
                                subtitle = "Help return it",
                                icon = Icons.Rounded.VolunteerActivism,
                                gradientColors = listOf(Lavender600, Lavender500),
                                contentColor = PureWhite,
                                onClick = onNavigateReportFound,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_action_report_found")
                            )
                            QuickActionOutlineButton(
                                title = "AI Matches",
                                subtitle = "${data.matches.size} active",
                                icon = Icons.Rounded.AutoAwesome,
                                onClick = onNavigateMatches,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_action_ai_matches")
                            )
                            QuickActionOutlineButton(
                                title = "Verification",
                                subtitle = "${data.pendingVerifications} pending",
                                icon = Icons.Rounded.VerifiedUser,
                                onClick = onNavigateVerification,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("quick_action_verification")
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickActionButton(
                                    title = "Report Lost",
                                    subtitle = "Missing an item?",
                                    icon = Icons.Rounded.AddCircleOutline,
                                    gradientColors = listOf(Navy900, Navy700),
                                    contentColor = PureWhite,
                                    onClick = onNavigateReportLost,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_action_report_lost")
                                )
                                QuickActionButton(
                                    title = "Report Found",
                                    subtitle = "Help return it",
                                    icon = Icons.Rounded.VolunteerActivism,
                                    gradientColors = listOf(Lavender600, Lavender500),
                                    contentColor = PureWhite,
                                    onClick = onNavigateReportFound,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_action_report_found")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickActionOutlineButton(
                                    title = "AI Matches",
                                    subtitle = "${data.matches.size} active",
                                    icon = Icons.Rounded.AutoAwesome,
                                    onClick = onNavigateMatches,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_action_ai_matches")
                                )
                                QuickActionOutlineButton(
                                    title = "Verification",
                                    subtitle = "${data.pendingVerifications} pending",
                                    icon = Icons.Rounded.VerifiedUser,
                                    onClick = onNavigateVerification,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("quick_action_verification")
                                )
                            }
                        }
                    }
                }
            }

            // Agent Activity Panel (Sequential Multi-Agent Workflow)
            item {
                AgentActivityPanel(
                    run = latestWorkflowRun,
                    totalSavedRuns = data.workflowRuns.size,
                    isBusy = isWorkflowBusy,
                    onRunWorkflow = onRunWorkflow,
                    onRetryWorkflow = onRetryWorkflow,
                    onOpenFullLog = onOpenAgentHistory,
                    onOpenMatch = onOpenMatchByReport,
                    onOpenVerification = onOpenVerificationForMatch
                )
            }

            // Recent Reports Section Header & Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Recent Reports",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Tap a photo to inspect or open its AI match",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Lavender50,
                            border = BorderStroke(1.dp, Lavender100)
                        ) {
                            Text(
                                text = "${filteredReports.size} shown",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Lavender600,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("ALL" to "All", "LOST" to "Lost", "FOUND" to "Found").forEach { (key, label) ->
                            FilterChip(
                                selected = selectedFilter == key,
                                onClick = { selectedFilter = key },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Navy800,
                                    selectedLabelColor = PureWhite
                                ),
                                modifier = Modifier.testTag("filter_reports_${key.lowercase()}")
                            )
                        }
                    }
                }
            }

            if (filteredReports.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.FindInPage,
                        title = "No reports yet",
                        subtitle = "Report a lost or found belonging and let FindMate AI scan for matches automatically.",
                        actionLabel = "Report Lost Item",
                        onAction = onNavigateReportLost
                    )
                }
            } else {
                items(
                    items = reportRows,
                    key = { row -> row.joinToString("_") { it.id } }
                ) { rowItems ->
                    if (isWideLayout) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { report ->
                                val linkedMatch = data.matches.firstOrNull {
                                    it.lostReportId == report.id || it.foundReportId == report.id
                                }
                                RecentReportCard(
                                    report = report,
                                    matchScore = linkedMatch?.matchScore,
                                    onZoomPhoto = { zoomedReport = report },
                                    onClick = {
                                        if (linkedMatch != null) {
                                            onOpenMatchByReport(linkedMatch.id)
                                        } else {
                                            onNavigateMatches()
                                        }
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (rowItems.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    } else {
                        val report = rowItems.first()
                        val linkedMatch = data.matches.firstOrNull {
                            it.lostReportId == report.id || it.foundReportId == report.id
                        }
                        RecentReportCard(
                            report = report,
                            matchScore = linkedMatch?.matchScore,
                            onZoomPhoto = { zoomedReport = report },
                            onClick = {
                                if (linkedMatch != null) {
                                    onOpenMatchByReport(linkedMatch.id)
                                } else {
                                    onNavigateMatches()
                                }
                            }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (zoomedReport != null) {
        val target = zoomedReport!!
        FullScreenImagePreviewDialog(
            imageKey = target.imageKey,
            title = target.itemName,
            subtitle = "${target.parsedType.label} • ${target.category} • ${target.location}",
            onDismiss = { zoomedReport = null }
        )
    }
}

@Composable
private fun WelcomeHeroCard(
    firstName: String,
    totalReports: Int,
    activeMatches: Int,
    pendingVerifications: Int,
    unreadNotifications: Int,
    isRefreshing: Boolean,
    onRefreshClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onOpenMatches: () -> Unit,
    onOpenVerification: () -> Unit,
    onSignOutClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(Navy900, Navy800, Navy600)
                )
            )
            .drawBehind {
                // Atmospheric startup glow accents
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Lavender500.copy(alpha = 0.28f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.14f),
                        radius = size.width * 0.55f
                    ),
                    radius = size.width * 0.55f,
                    center = Offset(size.width * 0.88f, size.height * 0.14f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Lavender300.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.12f, size.height * 0.96f),
                        radius = size.width * 0.42f
                    ),
                    radius = size.width * 0.42f,
                    center = Offset(size.width * 0.12f, size.height * 0.96f)
                )
            }
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CircleShape,
                    color = PureWhite.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, Lavender300.copy(alpha = 0.28f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF4ADE80))
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "FindMate AI",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PureWhite
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = onRefreshClick,
                        enabled = !isRefreshing,
                        modifier = Modifier.testTag("dashboard_refresh_button")
                    ) {
                        if (isRefreshing) {
                            CircularProgressIndicator(
                                color = PureWhite,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh saved data from Firestore",
                                tint = PureWhite
                            )
                        }
                    }
                    IconButton(
                        onClick = onNotificationsClick,
                        modifier = Modifier.testTag("dashboard_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotifications > 0) {
                                    Badge(containerColor = Lavender500, contentColor = PureWhite) {
                                        Text(text = unreadNotifications.toString())
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Notifications,
                                contentDescription = "Open notifications",
                                tint = PureWhite
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = PureWhite.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.16f)),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onSignOutClick)
                            .testTag("sign_out_chip")
                    ) {
                        Text(
                            text = "Sign out",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Welcome back, $firstName",
                    style = MaterialTheme.typography.headlineMedium,
                    color = PureWhite
                )
                Text(
                    text = if (pendingVerifications > 0) {
                        "You have $pendingVerifications ownership verification${if (pendingVerifications > 1) "s" else ""} ready for review."
                    } else {
                        "AI vision & semantic matching are standing by to reunite belongings faster."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = Lavender100.copy(alpha = 0.88f)
                )
            }

            // Glass live status footer strip
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PureWhite.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.12f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = Lavender200,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "$totalReports synced • $activeMatches AI match${if (activeMatches == 1) "" else "es"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = Lavender500,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(
                                onClick = if (pendingVerifications > 0) onOpenVerification else onOpenMatches
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (pendingVerifications > 0) "Verify Now" else "View Matches",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = PureWhite
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = null,
                                tint = PureWhite,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    label: String,
    caption: String,
    value: Int,
    icon: ImageVector,
    accentColor: Color,
    iconBg: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (selected) 3.dp else 1.dp),
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Subtle top accent hairline
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(accentColor.copy(alpha = if (selected) 1f else 0.72f))
            )
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = iconBg,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
                AnimatedContent(targetState = value, label = "metric_count") { count ->
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = caption,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradientColors: List<Color>,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(colors = gradientColors))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = contentColor.copy(alpha = 0.18f),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(21.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun QuickActionOutlineButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .minimumInteractiveComponentSize()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(11.dp),
                color = Lavender50,
                border = BorderStroke(1.dp, Lavender100),
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = Lavender600,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = Lavender600,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun RecentReportCard(
    report: ItemReport,
    matchScore: Int?,
    onZoomPhoto: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("report_card_${report.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ItemPhoto(
                imageKey = report.imageKey,
                contentDescription = report.itemName,
                cornerRadius = 15.dp,
                onExpandClick = onZoomPhoto,
                modifier = Modifier.size(86.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReportTypeBadge(type = report.parsedType)
                        ReportStatusBadge(status = report.parsedStatus)
                    }
                    if (matchScore != null) {
                        Surface(
                            shape = CircleShape,
                            color = Lavender50,
                            border = BorderStroke(1.dp, Lavender100)
                        ) {
                            Text(
                                text = "$matchScore%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = Lavender600,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Text(
                    text = report.itemName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = Lavender600,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = report.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "${report.category} • ${report.dateTimeText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (report.detectedColor.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = Lavender500,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = report.detectedColor,
                                style = MaterialTheme.typography.labelSmall,
                                color = Lavender600,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
