package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiMatch
import com.example.data.ItemReport
import com.example.data.VerificationStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.FullScreenImagePreviewDialog
import com.example.ui.components.InlineAiLoadingCard
import com.example.ui.components.ItemPhoto
import com.example.ui.components.MatchScanSkeletonCard
import com.example.ui.components.MatchScoreMeter
import com.example.ui.components.SmoothAnimatedBanner
import com.example.ui.components.VerificationStatusBadge
import com.example.ui.theme.Lavender100
import com.example.ui.theme.Lavender200
import com.example.ui.theme.Lavender50
import com.example.ui.theme.Lavender500
import com.example.ui.theme.Lavender600
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberContainer
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusTeal

private data class ZoomedPhotoRequest(
    val imageKey: String,
    val title: String,
    val subtitle: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiMatchesScreen(
    matches: List<AiMatch>,
    reports: List<ItemReport>,
    isScanning: Boolean,
    scanMessage: String?,
    aiError: String?,
    initialDetailMatchId: String?,
    onClearInitialDetail: () -> Unit,
    onDismissError: () -> Unit,
    onRunAiScan: () -> Unit,
    onOpenVerification: (matchId: String) -> Unit,
    onNavigateReportLost: () -> Unit,
    modifier: Modifier = Modifier
) {
    var detailMatch by remember { mutableStateOf<AiMatch?>(null) }
    var zoomedPhoto by remember { mutableStateOf<ZoomedPhotoRequest?>(null) }

    LaunchedEffect(initialDetailMatchId, matches) {
        if (!initialDetailMatchId.isNullOrBlank()) {
            val target = matches.firstOrNull { it.id == initialDetailMatchId }
            if (target != null) {
                detailMatch = target
                onClearInitialDetail()
            }
        }
    }

    val reportsById = remember(reports) { reports.associateBy { it.id } }
    val rankedMatches = remember(matches) {
        matches.sortedByDescending { it.matchScore }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 920.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "AI Match Results",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (rankedMatches.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = Lavender100
                                ) {
                                    Text(
                                        text = "${rankedMatches.size}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Lavender600,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = "Top 3 potential matches ranked by Gemini vision & text analysis.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Button(
                        onClick = onRunAiScan,
                        enabled = !isScanning,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Navy800,
                            contentColor = PureWhite
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("run_ai_scan_button")
                    ) {
                        if (isScanning) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = PureWhite,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Scanning", maxLines = 1)
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI Scan", maxLines = 1)
                        }
                    }
                }
            }

            if (isScanning) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        InlineAiLoadingCard(
                            title = "Matching Agent Scanning Reports",
                            subtitle = scanMessage ?: "Comparing photos, colors, categories, locations, and descriptions...",
                            modifier = Modifier.testTag("ai_matches_loading_card")
                        )
                        if (rankedMatches.isEmpty()) {
                            MatchScanSkeletonCard()
                        }
                    }
                }
            }

            item {
                SmoothAnimatedBanner(visible = aiError != null) {
                    if (aiError != null) {
                        ErrorBannerCard(
                            title = "Gemini AI Temporarily Unavailable",
                            message = aiError,
                            primaryActionLabel = "Retry Scan",
                            onPrimaryAction = {
                                onDismissError()
                                onRunAiScan()
                            },
                            primaryActionTestTag = "retry_ai_scan_button",
                            onDismiss = onDismissError,
                            modifier = Modifier.testTag("ai_matches_error_card")
                        )
                    }
                }
            }

            if (rankedMatches.isEmpty() && !isScanning) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "No AI matches yet",
                        subtitle = "Submit a lost or found item report, then run an AI Scan to rank your top 3 potential matches.",
                        actionLabel = "Report Lost Item",
                        onAction = onNavigateReportLost
                    )
                }
            } else {
                items(
                    count = rankedMatches.size,
                    key = { idx -> rankedMatches[idx].id }
                ) { index ->
                    val match = rankedMatches[index]
                    AiMatchCard(
                        match = match,
                        rankPosition = if (index < 3) index + 1 else null,
                        onZoomPhoto = { zoomedPhoto = it },
                        onViewDetails = { detailMatch = match },
                        onOpenVerification = { onOpenVerification(match.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (detailMatch != null) {
        val current = detailMatch!!
        val lostReport = reportsById[current.lostReportId]
        val foundReport = reportsById[current.foundReportId]
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { detailMatch = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            MatchDetailsSheetContent(
                match = current,
                lostReport = lostReport,
                foundReport = foundReport,
                onZoomPhoto = { zoomedPhoto = it },
                onProceedVerification = {
                    detailMatch = null
                    onOpenVerification(current.id)
                },
                onClose = { detailMatch = null }
            )
        }
    }

    if (zoomedPhoto != null) {
        val req = zoomedPhoto!!
        FullScreenImagePreviewDialog(
            imageKey = req.imageKey,
            title = req.title,
            subtitle = req.subtitle,
            onDismiss = { zoomedPhoto = null }
        )
    }
}

@Composable
private fun AiMatchCard(
    match: AiMatch,
    rankPosition: Int?,
    onZoomPhoto: (ZoomedPhotoRequest) -> Unit,
    onViewDetails: () -> Unit,
    onOpenVerification: () -> Unit
) {
    val isTopMatch = rankPosition == 1
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (isTopMatch) 1.5.dp else 1.dp,
            color = if (isTopMatch) Lavender500.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isTopMatch) 3.dp else 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("ai_match_card_${match.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top rank + category + verification status row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (rankPosition != null) {
                        Surface(
                            shape = CircleShape,
                            color = if (isTopMatch) Navy800 else Lavender100
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isTopMatch) {
                                    Icon(
                                        imageVector = Icons.Rounded.EmojiEvents,
                                        contentDescription = null,
                                        tint = Color(0xFFFDE047),
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                }
                                Text(
                                    text = "#$rankPosition Top Match",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTopMatch) PureWhite else Navy800,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = match.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                VerificationStatusBadge(status = match.parsedVerificationStatus)
            }

            MatchScoreMeter(score = match.matchScore)

            // Visual Side-by-Side Comparison Deck
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ComparisonItemColumn(
                            tagLabel = "LOST",
                            tagColor = StatusCoral,
                            itemId = match.lostReportId,
                            title = match.lostItemName,
                            location = match.lostLocation,
                            imageKey = match.lostImageKey,
                            onZoomPhoto = {
                                onZoomPhoto(
                                    ZoomedPhotoRequest(
                                        imageKey = match.lostImageKey,
                                        title = match.lostItemName,
                                        subtitle = "Lost Item • ${match.lostLocation}"
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )

                        ComparisonItemColumn(
                            tagLabel = "FOUND",
                            tagColor = StatusTeal,
                            itemId = match.foundReportId,
                            title = match.foundItemName,
                            location = match.foundLocation,
                            imageKey = match.foundImageKey,
                            onZoomPhoto = {
                                onZoomPhoto(
                                    ZoomedPhotoRequest(
                                        imageKey = match.foundImageKey,
                                        title = match.foundItemName,
                                        subtitle = "Found Item • ${match.foundLocation}"
                                    )
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Centered bridge badge overlapping photo boundary
                    Surface(
                        shape = CircleShape,
                        color = PureWhite,
                        border = BorderStroke(1.5.dp, Lavender200),
                        shadowElevation = 3.dp,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 46.dp)
                            .size(34.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.CompareArrows,
                                contentDescription = "Potential match pair",
                                tint = Lavender600,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Matching Reasons panel
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Lavender50,
                border = BorderStroke(1.dp, Lavender100),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Lavender600,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Matching Reasons",
                            style = MaterialTheme.typography.labelLarge,
                            color = Navy800
                        )
                    }
                    Text(
                        text = match.matchExplanation,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (match.matchedSignals.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            match.matchedSignals.forEach { signal ->
                                Surface(
                                    shape = CircleShape,
                                    color = PureWhite,
                                    border = BorderStroke(1.dp, Lavender200)
                                ) {
                                    Text(
                                        text = signal,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        color = Lavender600,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Differences or Uncertainties panel (prevents assuming similar items are identical)
            val uncertainties = match.differencesOrUncertainties.ifEmpty {
                listOf("Visual or text similarity does not confirm these items are identical; verify ownership details.")
            }
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = StatusAmberContainer.copy(alpha = 0.34f),
                border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.28f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("differences_panel_${match.id}")
            ) {
                Column(
                    modifier = Modifier.padding(13.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = StatusAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Differences & Uncertainties",
                            style = MaterialTheme.typography.labelLarge,
                            color = Navy800
                        )
                    }
                    uncertainties.forEach { uncertainty ->
                        Text(
                            text = "• $uncertainty",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        text = "Potential match only — confirm ownership before handoff.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Action Buttons (48dp touch height for crisp mobile ergonomics)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onViewDetails,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("view_details_button_${match.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Visibility,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("View Details", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                Button(
                    onClick = onOpenVerification,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Navy800,
                        contentColor = PureWhite
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("verify_match_button_${match.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when (match.parsedVerificationStatus) {
                            VerificationStatus.UNVERIFIED -> "Verify Owner"
                            VerificationStatus.PENDING -> "Pending"
                            VerificationStatus.VERIFIED -> "Verified"
                            VerificationStatus.RECOVERED -> "Recovered"
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ComparisonItemColumn(
    tagLabel: String,
    tagColor: Color,
    itemId: String,
    title: String,
    location: String,
    imageKey: String,
    onZoomPhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        ItemPhoto(
            imageKey = imageKey,
            contentDescription = title,
            cornerRadius = 14.dp,
            badgeText = tagLabel,
            badgeColor = tagColor,
            onExpandClick = onZoomPhoto,
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "ID: ${itemId.take(16)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = Lavender600,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(2.dp))
            Text(
                text = location,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MatchDetailsSheetContent(
    match: AiMatch,
    lostReport: ItemReport?,
    foundReport: ItemReport?,
    onZoomPhoto: (ZoomedPhotoRequest) -> Unit,
    onProceedVerification: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Match Details",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Navy900
                )
                Text(
                    text = "Tap either photo to inspect full screen",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            VerificationStatusBadge(status = match.parsedVerificationStatus)
        }

        MatchScoreMeter(score = match.matchScore)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ItemPhoto(
                imageKey = match.lostImageKey,
                contentDescription = match.lostItemName,
                cornerRadius = 16.dp,
                badgeText = "LOST",
                badgeColor = StatusCoral,
                onExpandClick = {
                    onZoomPhoto(
                        ZoomedPhotoRequest(
                            imageKey = match.lostImageKey,
                            title = match.lostItemName,
                            subtitle = "Lost Report • ${match.lostLocation}"
                        )
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(148.dp)
            )
            ItemPhoto(
                imageKey = match.foundImageKey,
                contentDescription = match.foundItemName,
                cornerRadius = 16.dp,
                badgeText = "FOUND",
                badgeColor = StatusTeal,
                onExpandClick = {
                    onZoomPhoto(
                        ZoomedPhotoRequest(
                            imageKey = match.foundImageKey,
                            title = match.foundItemName,
                            subtitle = "Found Report • ${match.foundLocation}"
                        )
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(148.dp)
            )
        }

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Lavender50,
            border = BorderStroke(1.dp, Lavender100),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Matching Reasons",
                    style = MaterialTheme.typography.titleSmall,
                    color = Navy800
                )
                Text(
                    text = match.matchExplanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                match.matchedSignals.forEach { reason ->
                    Text(
                        text = "• $reason",
                        style = MaterialTheme.typography.bodySmall,
                        color = Lavender600
                    )
                }
            }
        }

        val sheetUncertainties = match.differencesOrUncertainties.ifEmpty {
            listOf("Similar appearance does not guarantee the two items are identical. Ownership verification is required.")
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = StatusAmberContainer.copy(alpha = 0.34f),
            border = BorderStroke(1.dp, StatusAmber.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = StatusAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Differences or Uncertainties",
                        style = MaterialTheme.typography.titleSmall,
                        color = Navy800
                    )
                }
                sheetUncertainties.forEach { item ->
                    Text(
                        text = "• $item",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        DetailReportBlock(
            badge = "LOST REPORT",
            badgeColor = StatusCoral,
            itemId = match.lostReportId,
            title = match.lostItemName,
            location = match.lostLocation,
            dateTime = lostReport?.dateTimeText ?: "Reported recently",
            colorText = lostReport?.detectedColor.orEmpty(),
            brandText = lostReport?.detectedBrandOrMarkings.orEmpty(),
            description = lostReport?.description ?: "Submitted lost item report."
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DetailReportBlock(
            badge = "FOUND REPORT",
            badgeColor = StatusTeal,
            itemId = match.foundReportId,
            title = match.foundItemName,
            location = match.foundLocation,
            dateTime = foundReport?.dateTimeText ?: "Reported recently",
            colorText = foundReport?.detectedColor.orEmpty(),
            brandText = foundReport?.detectedBrandOrMarkings.orEmpty(),
            description = foundReport?.description ?: "Submitted found item report."
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = onClose,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
            ) {
                Text("Close")
            }
            Button(
                onClick = onProceedVerification,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Navy800, contentColor = PureWhite),
                modifier = Modifier
                    .weight(1.4f)
                    .height(50.dp)
                    .testTag("sheet_start_verification_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (match.parsedVerificationStatus == VerificationStatus.UNVERIFIED) {
                        "Verify Ownership"
                    } else {
                        "View Verification"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun DetailReportBlock(
    badge: String,
    badgeColor: Color,
    itemId: String,
    title: String,
    location: String,
    dateTime: String,
    colorText: String,
    brandText: String,
    description: String
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeColor
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = "ID: ${itemId.take(20)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "$location • $dateTime",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        val metaParts = buildList {
            if (colorText.isNotBlank()) add("Colour: $colorText")
            if (brandText.isNotBlank()) add("Brand/Markings: $brandText")
        }
        if (metaParts.isNotEmpty()) {
            Text(
                text = metaParts.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = Lavender600
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
