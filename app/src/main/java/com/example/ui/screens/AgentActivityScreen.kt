package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentWorkflowRun
import com.example.data.WorkflowRunStatus
import com.example.ui.components.AgentActivityPanel
import com.example.ui.components.AgentStepRow
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.WorkflowStatusChip
import com.example.ui.components.iconForAgent
import com.example.ui.theme.Lavender100
import com.example.ui.theme.Lavender50
import com.example.ui.theme.Lavender600
import com.example.ui.theme.Navy800
import com.example.ui.theme.PureWhite

private data class AgentProfile(
    val name: String,
    val role: String
)

private val specialisedAgents = listOf(
    AgentProfile("Image Analysis Agent", "Extracts category, main colour, brand/markings & distinctive visual features from photos."),
    AgentProfile("Matching Agent", "Searches opposite-type reports and ranks the top 3 potential matches with uncertainties."),
    AgentProfile("Verification Agent", "Creates 3 distinctive ownership questions and seals hidden reference answers from claimants."),
    AgentProfile("Notification Agent", "Dispatches alerts for potential matches, verification progress, and recovery updates.")
)

@Composable
fun AgentActivityScreen(
    activeRun: AgentWorkflowRun?,
    workflowRuns: List<AgentWorkflowRun>,
    isBusy: Boolean,
    onBack: () -> Unit,
    onRunWorkflow: () -> Unit,
    onRetryWorkflow: (AgentWorkflowRun) -> Unit,
    onOpenMatch: (String) -> Unit,
    onOpenVerification: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val displayedLatestRun = remember(activeRun, workflowRuns) {
        if (activeRun != null && activeRun.parsedOverallStatus == WorkflowRunStatus.RUNNING) {
            activeRun
        } else {
            workflowRuns.firstOrNull() ?: activeRun
        }
    }

    val historyRuns = remember(displayedLatestRun, workflowRuns) {
        val topId = displayedLatestRun?.id.orEmpty()
        if (topId.isBlank()) workflowRuns else workflowRuns.filterNot { it.id == topId }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("agent_activity_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back to Home",
                                tint = Navy800
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column {
                            Text(
                                text = "Agent Activity",
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Sequential Coordinator & Persisted Workflow Log",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Button(
                        onClick = onRunWorkflow,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Navy800, contentColor = PureWhite),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("agent_screen_run_button")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = PureWhite,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Running")
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Run")
                        }
                    }
                }
            }

            // Active / Most Recent Workflow Run Panel
            item {
                AgentActivityPanel(
                    run = displayedLatestRun,
                    totalSavedRuns = workflowRuns.size,
                    isBusy = isBusy,
                    onRunWorkflow = onRunWorkflow,
                    onRetryWorkflow = onRetryWorkflow,
                    onOpenFullLog = {},
                    onOpenMatch = onOpenMatch,
                    onOpenVerification = onOpenVerification
                )
            }

            // Four Specialised Agents Directory
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Specialised Logical Agents",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    specialisedAgents.forEach { profile ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Lavender50,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = iconForAgent(profile.name),
                                            contentDescription = profile.name,
                                            tint = Lavender600,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = profile.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = Navy800
                                    )
                                    Text(
                                        text = profile.role,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Persisted Workflow History
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Stored Workflow Runs",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${workflowRuns.size} saved",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (historyRuns.isEmpty() && displayedLatestRun == null) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Hub,
                        title = "No workflow runs recorded yet",
                        subtitle = "Submit a report or tap Run to see live sequential agent execution and stored results.",
                        actionLabel = "Run Workflow",
                        onAction = onRunWorkflow
                    )
                }
            } else if (historyRuns.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Lavender50,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "The most recent workflow run is expanded above. Additional runs appear here automatically as you submit reports, scan matches, or complete verifications.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(historyRuns, key = { it.id.ifBlank { it.triggerTitle + it.hashCode() } }) { run ->
                    ExpandableWorkflowHistoryCard(
                        run = run,
                        isBusy = isBusy,
                        onRetry = { onRetryWorkflow(run) },
                        onOpenMatch = onOpenMatch,
                        onOpenVerification = onOpenVerification
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun ExpandableWorkflowHistoryCard(
    run: AgentWorkflowRun,
    isBusy: Boolean,
    onRetry: () -> Unit,
    onOpenMatch: (String) -> Unit,
    onOpenVerification: (String) -> Unit
) {
    var expanded by remember(run.id) { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workflow_history_${run.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = run.triggerTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = Navy800,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${run.parsedTriggerType.label} • ${run.steps.size} steps",
                        style = MaterialTheme.typography.labelSmall,
                        color = Lavender600
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                WorkflowStatusChip(status = run.parsedOverallStatus)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (run.recoveryStatusSummary.isNotBlank()) {
                Text(
                    text = run.recoveryStatusSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    run.steps.forEach { step ->
                        AgentStepRow(step = step)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (run.parsedOverallStatus == WorkflowRunStatus.FAILED ||
                            run.parsedOverallStatus == WorkflowRunStatus.PARTIAL_FAILURE
                        ) {
                            OutlinedButton(
                                onClick = onRetry,
                                enabled = !isBusy,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Retry")
                            }
                        }
                        if (run.relatedMatchId.isNotBlank()) {
                            TextButton(onClick = { onOpenMatch(run.relatedMatchId) }) {
                                Text("View Match")
                            }
                            TextButton(onClick = { onOpenVerification(run.relatedMatchId) }) {
                                Text("Verify")
                            }
                        }
                    }
                }
            }
        }
    }
}
