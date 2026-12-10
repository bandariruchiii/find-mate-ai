package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.AgentStepRecord
import com.example.data.AgentStepStatus
import com.example.data.AgentWorkflowRun
import com.example.data.WorkflowRunStatus
import com.example.ui.theme.Lavender100
import com.example.ui.theme.Lavender50
import com.example.ui.theme.Lavender500
import com.example.ui.theme.Lavender600
import com.example.ui.theme.Navy800
import com.example.ui.theme.PureWhite
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusAmberContainer
import com.example.ui.theme.StatusCoral
import com.example.ui.theme.StatusCoralContainer
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenContainer
import com.example.ui.theme.StatusTeal
import com.example.ui.theme.StatusTealContainer

/**
 * Interactive Agent Activity Panel displaying the live or latest persisted coordinator run:
 * - Agent name
 * - Current task
 * - Processing status
 * - Concrete result (or failure reason)
 */
@Composable
fun AgentActivityPanel(
    run: AgentWorkflowRun?,
    totalSavedRuns: Int,
    isBusy: Boolean,
    onRunWorkflow: () -> Unit,
    onRetryWorkflow: (AgentWorkflowRun) -> Unit,
    onOpenFullLog: () -> Unit,
    onOpenMatch: (String) -> Unit,
    onOpenVerification: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_activity_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Lavender100,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Hub,
                                contentDescription = "Agent Coordinator",
                                tint = Navy800,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Agent Activity",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "4 Specialised Agents • Coordinator",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (run != null) {
                    WorkflowStatusChip(status = run.parsedOverallStatus)
                }
            }

            // Action strip: Run Workflow + History
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onRunWorkflow,
                    enabled = !isBusy,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Navy800,
                        contentColor = PureWhite
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("agent_panel_run_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            color = PureWhite,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Running...", style = MaterialTheme.typography.labelMedium)
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Run Workflow", style = MaterialTheme.typography.labelMedium)
                    }
                }

                OutlinedButton(
                    onClick = onOpenFullLog,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("agent_panel_history_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (totalSavedRuns > 0) "History ($totalSavedRuns)" else "Full Log",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }

            if (run == null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Lavender50,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Coordinator ready",
                            style = MaterialTheme.typography.titleSmall,
                            color = Navy800
                        )
                        Text(
                            text = "Submit a lost or found report—or tap Run Workflow—to execute Image Analysis, Matching, Verification, and Notification agents in sequence.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                // Run trigger & pipeline strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Lavender50,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = run.triggerTitle,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Navy800,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = run.parsedTriggerType.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = Lavender600
                            )
                        }

                        // Visual sequential stage pipeline strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            run.steps.forEachIndexed { idx, step ->
                                PipelineStagePill(stageName = step.stageName, status = step.parsedStatus)
                                if (idx < run.steps.lastIndex) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                        contentDescription = null,
                                        tint = Lavender500,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Detailed agent step rows
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    run.steps.forEach { step ->
                        AgentStepRow(step = step)
                    }
                }

                // Recovery Status & Contextual Actions Footer
                if (run.recoveryStatusSummary.isNotBlank()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Lavender600,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = run.recoveryStatusSummary,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                val showRetry = run.parsedOverallStatus == WorkflowRunStatus.FAILED ||
                    run.parsedOverallStatus == WorkflowRunStatus.PARTIAL_FAILURE
                val hasMatch = run.relatedMatchId.isNotBlank()

                AnimatedVisibility(visible = showRetry || hasMatch) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (showRetry) {
                            OutlinedButton(
                                onClick = { onRetryWorkflow(run) },
                                enabled = !isBusy,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("agent_panel_retry_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry Failed Step", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (hasMatch) {
                            TextButton(
                                onClick = { onOpenMatch(run.relatedMatchId) },
                                modifier = Modifier.testTag("agent_panel_open_match_button")
                            ) {
                                Text("View Match")
                            }
                            TextButton(
                                onClick = { onOpenVerification(run.relatedMatchId) },
                                modifier = Modifier.testTag("agent_panel_verify_button")
                            ) {
                                Text("Verify")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AgentStepRow(
    step: AgentStepRecord,
    modifier: Modifier = Modifier
) {
    val status = step.parsedStatus
    val agentIcon = iconForAgent(step.agentName)
    val borderColor = when (status) {
        AgentStepStatus.RUNNING -> Lavender500
        AgentStepStatus.FAILED -> StatusCoral.copy(alpha = 0.6f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = when (status) {
            AgentStepStatus.RUNNING -> Lavender50
            AgentStepStatus.FAILED -> StatusCoralContainer.copy(alpha = 0.45f)
            else -> MaterialTheme.colorScheme.surface
        },
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .fillMaxWidth()
            .testTag("agent_step_${step.stepId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Lavender100,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = agentIcon,
                                contentDescription = step.agentName,
                                tint = Navy800,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = step.agentName,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = Navy800,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (step.stageName.isNotBlank()) {
                            Text(
                                text = step.stageName,
                                style = MaterialTheme.typography.labelSmall,
                                color = Lavender600
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
                AgentStepStatusBadge(status = status)
            }

            // Current task
            Text(
                text = "Task: ${step.currentTask}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Concrete Result
            if (step.resultSummary.isNotBlank()) {
                Text(
                    text = "Result: ${step.resultSummary}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // Failure detail
            if (step.errorMessage.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = StatusCoral,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(14.dp)
                    )
                    Text(
                        text = step.errorMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = StatusCoral
                    )
                }
            }
        }
    }
}

@Composable
fun WorkflowStatusChip(status: WorkflowRunStatus) {
    val (bg, fg) = when (status) {
        WorkflowRunStatus.RUNNING -> Lavender100 to Lavender600
        WorkflowRunStatus.COMPLETED -> StatusGreenContainer to StatusGreen
        WorkflowRunStatus.PARTIAL_FAILURE -> StatusAmberContainer to StatusAmber
        WorkflowRunStatus.FAILED -> StatusCoralContainer to StatusCoral
    }
    Surface(
        shape = CircleShape,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (status == WorkflowRunStatus.RUNNING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    color = fg,
                    strokeWidth = 1.8.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .background(fg, CircleShape)
                )
            }
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
fun AgentStepStatusBadge(status: AgentStepStatus) {
    val (bg, fg, icon) = when (status) {
        AgentStepStatus.PENDING -> Triple(Lavender50, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Rounded.Schedule)
        AgentStepStatus.RUNNING -> Triple(Lavender100, Lavender600, Icons.Rounded.AutoAwesome)
        AgentStepStatus.COMPLETED -> Triple(StatusGreenContainer, StatusGreen, Icons.Rounded.CheckCircle)
        AgentStepStatus.FAILED -> Triple(StatusCoralContainer, StatusCoral, Icons.Rounded.ErrorOutline)
        AgentStepStatus.SKIPPED -> Triple(StatusAmberContainer, StatusAmber, Icons.Rounded.RemoveCircleOutline)
    }

    Surface(
        shape = CircleShape,
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (status == AgentStepStatus.RUNNING) {
                CircularProgressIndicator(
                    modifier = Modifier.size(10.dp),
                    color = fg,
                    strokeWidth = 1.6.dp
                )
            } else {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(12.dp)
                )
            }
            Text(
                text = status.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = fg
            )
        }
    }
}

@Composable
private fun PipelineStagePill(
    stageName: String,
    status: AgentStepStatus
) {
    val (bg, fg) = when (status) {
        AgentStepStatus.COMPLETED -> StatusTealContainer to StatusTeal
        AgentStepStatus.RUNNING -> Navy800 to PureWhite
        AgentStepStatus.FAILED -> StatusCoralContainer to StatusCoral
        AgentStepStatus.SKIPPED -> StatusAmberContainer to StatusAmber
        AgentStepStatus.PENDING -> PureWhite to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        shape = CircleShape,
        color = bg,
        border = if (status == AgentStepStatus.PENDING) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        } else null
    ) {
        Text(
            text = stageName,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1
        )
    }
}

fun iconForAgent(agentName: String): ImageVector = when {
    agentName.contains("Image", ignoreCase = true) -> Icons.Rounded.ImageSearch
    agentName.contains("Matching", ignoreCase = true) -> Icons.AutoMirrored.Rounded.CompareArrows
    agentName.contains("Verification", ignoreCase = true) -> Icons.Rounded.VerifiedUser
    agentName.contains("Notification", ignoreCase = true) -> Icons.Rounded.NotificationsActive
    else -> Icons.Rounded.Hub
}
