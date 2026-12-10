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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AiMatch
import com.example.data.VerificationStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorBannerCard
import com.example.ui.components.FullScreenImagePreviewDialog
import com.example.ui.components.InlineAiLoadingCard
import com.example.ui.components.ItemPhoto
import com.example.ui.components.SmoothAnimatedBanner
import com.example.ui.components.VerificationStatusBadge
import com.example.ui.theme.Lavender100
import com.example.ui.theme.Lavender50
import com.example.ui.theme.Lavender500
import com.example.ui.theme.Lavender600
import com.example.ui.theme.Navy800
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberContainer
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenContainer
import com.example.ui.theme.StatusTeal
import com.example.ui.theme.StatusTealContainer

@Composable
fun VerificationScreen(
    matches: List<AiMatch>,
    selectedMatchId: String?,
    aiBusyMatchId: String?,
    aiError: String?,
    onDismissError: () -> Unit,
    onSelectMatch: (String) -> Unit,
    onGenerateQuestions: (AiMatch) -> Unit,
    onSubmitAnswers: (AiMatch, List<String>) -> Unit,
    onRunAiReview: (AiMatch) -> Unit,
    onMarkRecovered: (AiMatch) -> Unit,
    onNavigateMatches: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeMatch = remember(matches, selectedMatchId) {
        matches.firstOrNull { it.id == selectedMatchId }
            ?: matches.firstOrNull { it.parsedVerificationStatus == VerificationStatus.UNVERIFIED }
            ?: matches.firstOrNull { it.parsedVerificationStatus == VerificationStatus.PENDING }
            ?: matches.firstOrNull()
    }

    val isBusy = activeMatch != null && aiBusyMatchId == activeMatch.id

    // Editable answers synced to the active match's questions
    val answerDrafts = remember(activeMatch?.id, activeMatch?.aiQuestions) {
        mutableStateListOf<String>().apply {
            val qCount = activeMatch?.aiQuestions?.size ?: 0
            for (i in 0 until qCount) {
                add(activeMatch?.userAnswers?.getOrElse(i) { "" } ?: "")
            }
        }
    }
    var formError by remember(activeMatch?.id) { mutableStateOf<String?>(null) }
    var showZoomedItemPhoto by remember { mutableStateOf(false) }

    // Automatically request AI questions if an unverified match has none yet
    LaunchedEffect(activeMatch?.id, activeMatch?.aiQuestions?.size) {
        if (activeMatch != null &&
            activeMatch.aiQuestions.isEmpty() &&
            activeMatch.parsedVerificationStatus == VerificationStatus.UNVERIFIED &&
            aiBusyMatchId == null
        ) {
            onGenerateQuestions(activeMatch)
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Ownership Verification",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Answer Gemini AI-generated questions to prove ownership securely.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (aiError != null && activeMatch != null) {
                item {
                    ErrorBannerCard(
                        title = "Verification Agent Temporarily Unavailable",
                        message = aiError,
                        primaryActionLabel = "Retry",
                        onPrimaryAction = {
                            onDismissError()
                            if (activeMatch.parsedVerificationStatus == VerificationStatus.PENDING) {
                                onRunAiReview(activeMatch)
                            } else {
                                onGenerateQuestions(activeMatch)
                            }
                        },
                        primaryActionTestTag = "retry_verification_ai_button",
                        onDismiss = onDismissError,
                        modifier = Modifier.testTag("verification_error_banner")
                    )
                }
            }

            if (activeMatch == null) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.VerifiedUser,
                        title = "No matches to verify",
                        subtitle = "Once FindMate AI matches a lost and found item, ownership verification questions appear here.",
                        actionLabel = "View AI Matches",
                        onAction = onNavigateMatches
                    )
                }
            } else {
                // Match selector strip
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        matches.forEach { m ->
                            FilterChip(
                                selected = m.id == activeMatch.id,
                                onClick = { onSelectMatch(m.id) },
                                label = {
                                    Text(
                                        text = "${m.lostItemName} (${m.matchScore}%)",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Navy800,
                                    selectedLabelColor = PureWhite
                                ),
                                modifier = Modifier.testTag("verification_match_chip_${m.id}")
                            )
                        }
                    }
                }

                // Selected Match Summary Card
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ItemPhoto(
                                imageKey = activeMatch.lostImageKey,
                                contentDescription = activeMatch.lostItemName,
                                cornerRadius = 14.dp,
                                onExpandClick = { showZoomedItemPhoto = true },
                                modifier = Modifier.size(78.dp)
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                VerificationStatusBadge(status = activeMatch.parsedVerificationStatus)
                                Text(
                                    text = activeMatch.lostItemName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Matched with ${activeMatch.foundItemName} • ${activeMatch.matchScore}%",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Status Banner for Pending / Verified / Recovered
                if (activeMatch.parsedVerificationStatus != VerificationStatus.UNVERIFIED) {
                    item {
                        VerificationStatusCard(
                            match = activeMatch,
                            isBusy = isBusy,
                            onRunAiReview = { onRunAiReview(activeMatch) },
                            onMarkRecovered = { onMarkRecovered(activeMatch) }
                        )
                    }
                }

                // AI Ownership Questions Card
                item {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = Lavender500,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "AI Ownership Questions",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                if (activeMatch.parsedVerificationStatus == VerificationStatus.UNVERIFIED) {
                                    OutlinedButton(
                                        onClick = { onGenerateQuestions(activeMatch) },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("generate_ai_questions_button")
                                    ) {
                                        Text(
                                            text = if (activeMatch.aiQuestions.isEmpty()) "Generate" else "Refresh",
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Lavender50,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("verification_sealed_answers_banner")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = Lavender600,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "Verification Agent generated 3 distinctive questions. Expected reference answers stay sealed and are never revealed to claimants.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Navy800
                                    )
                                }
                            }

                            if (isBusy && activeMatch.aiQuestions.isEmpty()) {
                                InlineAiLoadingCard(
                                    title = "Crafting Ownership Questions",
                                    subtitle = "Verification Agent is creating 3 distinctive questions while keeping reference answers sealed."
                                )
                            } else if (activeMatch.aiQuestions.isEmpty()) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = Lavender50,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.QuestionAnswer,
                                            contentDescription = null,
                                            tint = Lavender600
                                        )
                                        Text(
                                            text = "Tap Generate to create tailored Gemini ownership verification questions for this item.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                val editable = activeMatch.parsedVerificationStatus == VerificationStatus.UNVERIFIED
                                activeMatch.aiQuestions.forEachIndexed { index, question ->
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "Question ${index + 1}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = Lavender600
                                        )
                                        Text(
                                            text = question,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (editable) {
                                            OutlinedTextField(
                                                value = answerDrafts.getOrElse(index) { "" },
                                                onValueChange = { value ->
                                                    if (index < answerDrafts.size) {
                                                        answerDrafts[index] = value.take(300)
                                                    }
                                                    formError = null
                                                },
                                                placeholder = { Text("Enter your answer...") },
                                                minLines = 2,
                                                maxLines = 3,
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("verification_answer_input_$index")
                                            )
                                        } else {
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = Lavender50,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = activeMatch.userAnswers.getOrElse(index) { "No answer recorded" },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    modifier = Modifier.padding(12.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                SmoothAnimatedBanner(visible = formError != null) {
                                    if (formError != null) {
                                        ErrorBannerCard(
                                            title = "Incomplete Answers",
                                            message = formError!!
                                        )
                                    }
                                }

                                if (editable) {
                                    Button(
                                        onClick = {
                                            if (answerDrafts.any { it.isBlank() }) {
                                                formError = "Please answer every question to submit ownership verification."
                                            } else {
                                                formError = null
                                                onSubmitAnswers(activeMatch, answerDrafts.toList())
                                            }
                                        },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Navy800,
                                            contentColor = PureWhite
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("submit_verification_button")
                                    ) {
                                        if (isBusy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(20.dp),
                                                color = PureWhite,
                                                strokeWidth = 2.dp
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text("Submitting...")
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.VerifiedUser,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Submit Ownership Answers")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }

    if (showZoomedItemPhoto && activeMatch != null) {
        FullScreenImagePreviewDialog(
            imageKey = activeMatch.lostImageKey,
            title = activeMatch.lostItemName,
            subtitle = "Matched with ${activeMatch.foundItemName} • ${activeMatch.matchScore}%",
            onDismiss = { showZoomedItemPhoto = false }
        )
    }
}

@Composable
private fun VerificationStatusCard(
    match: AiMatch,
    isBusy: Boolean,
    onRunAiReview: () -> Unit,
    onMarkRecovered: () -> Unit
) {
    val status = match.parsedVerificationStatus
    val (bg, fg, icon, headline) = when (status) {
        VerificationStatus.PENDING -> Quad(
            StatusAmberContainer,
            StatusAmber,
            Icons.Rounded.HourglassTop,
            "Pending Verification"
        )
        VerificationStatus.VERIFIED -> Quad(
            StatusGreenContainer,
            StatusGreen,
            Icons.Rounded.VerifiedUser,
            "Ownership Verified"
        )
        VerificationStatus.RECOVERED -> Quad(
            StatusTealContainer,
            StatusTeal,
            Icons.Rounded.CheckCircle,
            "Item Successfully Recovered"
        )
        VerificationStatus.UNVERIFIED -> Quad(
            Lavender100,
            Lavender600,
            Icons.Rounded.AutoAwesome,
            "Ready for Verification"
        )
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("verification_status_banner")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleMedium,
                    color = fg
                )
            }

            if (match.aiVerificationNote.isNotBlank()) {
                Text(
                    text = match.aiVerificationNote,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (status == VerificationStatus.PENDING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRunAiReview,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy800, contentColor = PureWhite),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("run_ai_verification_review_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = PureWhite,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Reviewing...")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("AI Review")
                        }
                    }

                    OutlinedButton(
                        onClick = onMarkRecovered,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mark_recovered_button")
                    ) {
                        Text("Mark Recovered")
                    }
                }
            } else if (status == VerificationStatus.VERIFIED) {
                Button(
                    onClick = onMarkRecovered,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = StatusGreen, contentColor = PureWhite),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confirm_recovered_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Confirm Item Recovered")
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
