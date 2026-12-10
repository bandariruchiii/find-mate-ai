package com.example.agents

import android.util.Log
import com.example.data.AgentStepRecord
import com.example.data.AgentStepStatus
import com.example.data.AgentWorkflowRun
import com.example.data.AiMatch
import com.example.data.FindMateRepository
import com.example.data.ItemReport
import com.example.data.NotificationType
import com.example.data.VerificationStatus
import com.example.data.WorkflowRunStatus
import com.example.data.WorkflowTriggerType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val TAG = "AgentWorkflowCoordinator"

data class CoordinatorExecutionSummary(
    val workflowId: String,
    val overallStatus: WorkflowRunStatus,
    val newMatchesCount: Int = 0,
    val topMatchId: String = "",
    val matchingError: String? = null,
    val verificationError: String? = null,
    val userMessage: String
)

/**
 * Sequential Multi-Agent Workflow Coordinator.
 *
 * Orchestrates the four specialised logical agents in strict sequence:
 * 1. Image Analysis Agent   -> Image analysis (extract item features)
 * 2. Matching Agent         -> Search existing reports & Match ranking
 * 3. Verification Agent     -> Ownership verification (3 questions; hidden answers never revealed)
 * 4. Notification Agent     -> Potential match alerts & Recovery status update
 *
 * Live step state is emitted via [activeRun] and durably persisted to Firestore.
 */
class AgentWorkflowCoordinator(
    private val imageAnalysisAgent: ImageAnalysisAgent,
    private val matchingAgent: MatchingAgent,
    private val verificationAgent: VerificationAgent,
    private val notificationAgent: NotificationAgent,
    private val repository: FindMateRepository
) {
    private val _activeRun = MutableStateFlow<AgentWorkflowRun?>(null)
    val activeRun: StateFlow<AgentWorkflowRun?> = _activeRun.asStateFlow()

    private fun buildNewReportSteps(report: ItemReport): MutableList<AgentStepRecord> = mutableListOf(
        AgentStepRecord(
            stepId = "image_analysis",
            stageName = "Image Analysis",
            agentName = imageAnalysisAgent.agentName,
            currentTask = "Extract category, colour, markings & visible features for \"${report.itemName}\"",
            status = AgentStepStatus.PENDING.name
        ),
        AgentStepRecord(
            stepId = "search_reports",
            stageName = "Search Existing Reports",
            agentName = matchingAgent.agentName,
            currentTask = "Search opposite-type reports in FindMate workspace",
            status = AgentStepStatus.PENDING.name
        ),
        AgentStepRecord(
            stepId = "match_ranking",
            stageName = "Match Ranking",
            agentName = matchingAgent.agentName,
            currentTask = "Compare image traits, category, colour, location & time to rank top 3 matches",
            status = AgentStepStatus.PENDING.name
        ),
        AgentStepRecord(
            stepId = "ownership_verification",
            stageName = "Ownership Verification",
            agentName = verificationAgent.agentName,
            currentTask = "Generate 3 distinctive ownership questions (sealing hidden answers)",
            status = AgentStepStatus.PENDING.name
        ),
        AgentStepRecord(
            stepId = "notification_recovery",
            stageName = "Notification & Recovery Status",
            agentName = notificationAgent.agentName,
            currentTask = "Dispatch match notifications & record recovery status",
            status = AgentStepStatus.PENDING.name
        )
    )

    private fun buildMatchScanSteps(): MutableList<AgentStepRecord> = mutableListOf(
        AgentStepRecord(
            stepId = "search_reports",
            stageName = "Search Existing Reports",
            agentName = matchingAgent.agentName,
            currentTask = "Collect lost and found reports for cross-comparison",
            status = AgentStepStatus.PENDING.name
        ),
        AgentStepRecord(
            stepId = "match_ranking",
            stageName = "Match Ranking",
            agentName = matchingAgent.agentName,
            currentTask = "Compare images and descriptions to rank top 3 potential matches",
            status = AgentStepStatus.PENDING.name
        ),
        AgentStepRecord(
            stepId = "ownership_verification",
            stageName = "Ownership Verification",
            agentName = verificationAgent.agentName,
            currentTask = "Prepare 3 ownership verification questions (hidden answers sealed)",
            status = AgentStepStatus.PENDING.name
        ),
        AgentStepRecord(
            stepId = "notification_recovery",
            stageName = "Notification & Recovery Status",
            agentName = notificationAgent.agentName,
            currentTask = "Notify user of potential matches & update recovery status",
            status = AgentStepStatus.PENDING.name
        )
    )

    private suspend fun persistProgress(
        workflowId: String,
        run: AgentWorkflowRun
    ) {
        _activeRun.value = run
        if (workflowId.isNotBlank()) {
            repository.updateWorkflowRun(
                workflowId = workflowId,
                overallStatus = run.parsedOverallStatus,
                currentStage = run.currentStage,
                recoveryStatusSummary = run.recoveryStatusSummary,
                relatedMatchId = run.relatedMatchId,
                steps = run.steps
            )
        }
    }

    /**
     * Full end-to-end sequential workflow when a new Lost or Found report is submitted:
     * New report submitted -> Image analysis -> Search existing reports -> Match ranking
     * -> Ownership verification -> Notification & Recovery status update.
     */
    suspend fun executeNewReportWorkflow(
        createdReport: ItemReport,
        hasUserUploadedPhoto: Boolean,
        existingReports: List<ItemReport>,
        existingMatches: List<AiMatch>,
        onBusyMessage: (String) -> Unit
    ): CoordinatorExecutionSummary {
        val steps = buildNewReportSteps(createdReport)
        val triggerTitle = "${createdReport.parsedType.label}: ${createdReport.itemName}".take(160)

        var currentRun = AgentWorkflowRun(
            triggerType = WorkflowTriggerType.NEW_REPORT.name,
            triggerTitle = triggerTitle,
            relatedReportId = createdReport.id,
            relatedMatchId = "",
            overallStatus = WorkflowRunStatus.RUNNING.name,
            currentStage = "Image Analysis",
            recoveryStatusSummary = "Report submitted; starting sequential agent pipeline.",
            steps = steps.toList()
        )
        _activeRun.value = currentRun

        val workflowId = repository.createWorkflowRun(
            triggerType = WorkflowTriggerType.NEW_REPORT,
            triggerTitle = triggerTitle,
            relatedReportId = createdReport.id,
            relatedMatchId = "",
            overallStatus = WorkflowRunStatus.RUNNING,
            currentStage = "Image Analysis",
            recoveryStatusSummary = currentRun.recoveryStatusSummary,
            steps = steps.toList()
        ).getOrElse { err ->
            Log.w(TAG, "Could not create workflow document in Firestore; continuing in-memory", err)
            ""
        }
        currentRun = currentRun.copy(id = workflowId)
        _activeRun.value = currentRun

        var workingReport = createdReport
        var hadNonFatalFailure = false
        var matchingError: String? = null
        var verificationError: String? = null

        try {
            // ── STAGE 1: Image Analysis Agent ─────────────────────────────────────────
            onBusyMessage("Image Analysis Agent: extracting visual features...")
            steps[0] = steps[0].copy(status = AgentStepStatus.RUNNING.name)
            currentRun = currentRun.copy(currentStage = "Image Analysis", steps = steps.toList())
            persistProgress(workflowId, currentRun)

            val imageResult = imageAnalysisAgent.executeForReport(workingReport, hasUserUploadedPhoto)
            if (imageResult.succeeded) {
                if (imageResult.analysis != null) {
                    repository.updateReportVisualFeatures(
                        reportId = workingReport.id,
                        reportType = workingReport.parsedType,
                        detectedColor = imageResult.extractedColor,
                        detectedBrandOrMarkings = imageResult.extractedBrand,
                        visibleFeatures = imageResult.extractedFeatures
                    )
                    workingReport = workingReport.copy(
                        detectedColor = imageResult.extractedColor.ifBlank { workingReport.detectedColor },
                        detectedBrandOrMarkings = imageResult.extractedBrand.ifBlank { workingReport.detectedBrandOrMarkings },
                        visibleFeatures = imageResult.extractedFeatures.ifEmpty { workingReport.visibleFeatures }
                    )
                }
                steps[0] = steps[0].copy(
                    status = AgentStepStatus.COMPLETED.name,
                    resultSummary = imageResult.summary
                )
            } else {
                hadNonFatalFailure = true
                steps[0] = steps[0].copy(
                    status = AgentStepStatus.FAILED.name,
                    resultSummary = imageResult.summary,
                    errorMessage = imageResult.errorMessage.orEmpty()
                )
            }
            currentRun = currentRun.copy(steps = steps.toList())
            persistProgress(workflowId, currentRun)

            // ── STAGE 2: Matching Agent (Search Existing Reports in Firestore) ────────
            onBusyMessage("Matching Agent: querying lostItems & foundItems from Firestore...")
            steps[1] = steps[1].copy(status = AgentStepStatus.RUNNING.name)
            currentRun = currentRun.copy(currentStage = "Search Existing Reports", steps = steps.toList())
            persistProgress(workflowId, currentRun)

            val freshFirestoreReports = repository.fetchReportsForMatching()
                .getOrNull()
                ?.let { (lost, found) -> lost + found }
                ?: existingReports
            val allReports = (freshFirestoreReports.filterNot { it.id == workingReport.id } + workingReport)
            val searchResult = matchingAgent.searchExistingReports(
                allReports = allReports,
                focusReport = workingReport
            )
            steps[1] = steps[1].copy(
                status = AgentStepStatus.COMPLETED.name,
                resultSummary = searchResult.summary
            )
            currentRun = currentRun.copy(steps = steps.toList())
            persistProgress(workflowId, currentRun)

            // ── STAGE 3: Matching Agent (Match Ranking) ───────────────────────────────
            if (searchResult.lostReports.isEmpty() || searchResult.foundReports.isEmpty()) {
                steps[2] = steps[2].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "No opposite-type reports exist yet to compare."
                )
                steps[3] = steps[3].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "Waiting for a potential match before generating ownership questions."
                )
                steps[4] = steps[4].copy(
                    status = AgentStepStatus.COMPLETED.name,
                    resultSummary = "Report indexed in Open status; monitoring for future matches."
                )
                val finalStatus = if (hadNonFatalFailure) WorkflowRunStatus.PARTIAL_FAILURE else WorkflowRunStatus.COMPLETED
                val recoverySummary = "Report saved (Open) — awaiting opposite-type reports for matching."
                currentRun = currentRun.copy(
                    overallStatus = finalStatus.name,
                    currentStage = "Recovery Status Update",
                    recoveryStatusSummary = recoverySummary,
                    steps = steps.toList()
                )
                persistProgress(workflowId, currentRun)
                return CoordinatorExecutionSummary(
                    workflowId = workflowId,
                    overallStatus = finalStatus,
                    userMessage = "${workingReport.parsedType.label} report saved and indexed by FindMate agents."
                )
            }

            onBusyMessage("Matching Agent: ranking top 3 potential matches...")
            steps[2] = steps[2].copy(status = AgentStepStatus.RUNNING.name)
            currentRun = currentRun.copy(currentStage = "Match Ranking", steps = steps.toList())
            persistProgress(workflowId, currentRun)

            val matchResult = matchingAgent.rankAndPersistMatches(
                searchResult = searchResult,
                existingMatches = existingMatches,
                focusReport = workingReport
            )

            if (!matchResult.succeeded) {
                matchingError = matchResult.errorMessage ?: "Gemini matching service unavailable."
                steps[2] = steps[2].copy(
                    status = AgentStepStatus.FAILED.name,
                    resultSummary = matchResult.summary,
                    errorMessage = matchingError
                )
                steps[3] = steps[3].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "Skipped because Match Ranking failed."
                )
                steps[4] = steps[4].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "No match alert sent; report remains safely saved as Open."
                )
                val recoverySummary = "Report saved (Open), but Match Ranking failed — tap Retry when Gemini is available."
                currentRun = currentRun.copy(
                    overallStatus = WorkflowRunStatus.PARTIAL_FAILURE.name,
                    currentStage = "Match Ranking Failed",
                    recoveryStatusSummary = recoverySummary,
                    steps = steps.toList()
                )
                persistProgress(workflowId, currentRun)
                return CoordinatorExecutionSummary(
                    workflowId = workflowId,
                    overallStatus = WorkflowRunStatus.PARTIAL_FAILURE,
                    matchingError = matchingError,
                    userMessage = "Report saved! Matching Agent could not reach Gemini — tap Retry in Agent Activity or Matches."
                )
            }

            steps[2] = steps[2].copy(
                status = AgentStepStatus.COMPLETED.name,
                resultSummary = matchResult.summary
            )
            val topOutcome = matchResult.rankedMatches.firstOrNull()
            currentRun = currentRun.copy(
                relatedMatchId = topOutcome?.matchId.orEmpty(),
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)

            // ── STAGE 4: Verification Agent (Generate 3 Questions, Sealed Answers) ────
            var questionsReadyMatchId: String? = null
            if (topOutcome == null) {
                steps[3] = steps[3].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "No potential matches above threshold; ownership verification not triggered."
                )
            } else {
                val existingForTop = existingMatches.firstOrNull { it.id == topOutcome.matchId }
                val alreadyHas3Questions = (existingForTop?.aiQuestions?.size ?: 0) >= 3
                if (alreadyHas3Questions) {
                    questionsReadyMatchId = topOutcome.matchId
                    steps[3] = steps[3].copy(
                        status = AgentStepStatus.COMPLETED.name,
                        resultSummary = "Ownership verification questions already prepared for top match (hidden answers sealed)."
                    )
                } else {
                    onBusyMessage("Verification Agent: creating 3 ownership questions...")
                    steps[3] = steps[3].copy(status = AgentStepStatus.RUNNING.name)
                    currentRun = currentRun.copy(currentStage = "Ownership Verification", steps = steps.toList())
                    persistProgress(workflowId, currentRun)

                    val syntheticMatch = AiMatch(
                        id = topOutcome.matchId,
                        lostReportId = topOutcome.lostReport.id,
                        foundReportId = topOutcome.foundReport.id,
                        lostItemName = topOutcome.lostReport.itemName,
                        foundItemName = topOutcome.foundReport.itemName,
                        lostLocation = topOutcome.lostReport.location,
                        foundLocation = topOutcome.foundReport.location,
                        category = topOutcome.lostReport.category,
                        matchScore = topOutcome.matchScore,
                        matchExplanation = topOutcome.matchExplanation
                    )
                    val verifyResult = verificationAgent.generateThreeQuestionsForMatch(
                        match = syntheticMatch,
                        lostReport = topOutcome.lostReport,
                        foundReport = topOutcome.foundReport
                    )
                    if (verifyResult.succeeded) {
                        questionsReadyMatchId = topOutcome.matchId
                        steps[3] = steps[3].copy(
                            status = AgentStepStatus.COMPLETED.name,
                            resultSummary = verifyResult.summary
                        )
                    } else {
                        hadNonFatalFailure = true
                        verificationError = verifyResult.errorMessage
                        steps[3] = steps[3].copy(
                            status = AgentStepStatus.FAILED.name,
                            resultSummary = verifyResult.summary,
                            errorMessage = verifyResult.errorMessage.orEmpty()
                        )
                    }
                }
            }
            currentRun = currentRun.copy(steps = steps.toList())
            persistProgress(workflowId, currentRun)

            // ── STAGE 5: Notification Agent & Recovery Status Update ──────────────────
            onBusyMessage("Notification Agent: sending alerts & updating recovery status...")
            steps[4] = steps[4].copy(status = AgentStepStatus.RUNNING.name)
            currentRun = currentRun.copy(currentStage = "Recovery Status Update", steps = steps.toList())
            persistProgress(workflowId, currentRun)

            val notifResult = notificationAgent.notifyPotentialMatches(
                matches = matchResult.rankedMatches,
                questionsReadyMatchId = questionsReadyMatchId
            )
            if (notifResult.succeeded) {
                steps[4] = steps[4].copy(
                    status = AgentStepStatus.COMPLETED.name,
                    resultSummary = notifResult.summary
                )
            } else {
                hadNonFatalFailure = true
                steps[4] = steps[4].copy(
                    status = AgentStepStatus.FAILED.name,
                    resultSummary = notifResult.summary,
                    errorMessage = notifResult.errorMessage.orEmpty()
                )
            }

            val finalStatus = if (hadNonFatalFailure) WorkflowRunStatus.PARTIAL_FAILURE else WorkflowRunStatus.COMPLETED
            val newMatchesCount = matchResult.rankedMatches.count { it.isNewlyCreated }
            val recoverySummary = when {
                topOutcome != null && questionsReadyMatchId != null ->
                    "Matched (${topOutcome.matchScore}%) — 3 verification questions ready; awaiting claimant answers before recovery."
                topOutcome != null ->
                    "Matched (${topOutcome.matchScore}%) — open Verification tab to prepare ownership questions."
                else ->
                    "Report Open — indexed for automatic matching as new reports arrive."
            }

            currentRun = currentRun.copy(
                overallStatus = finalStatus.name,
                currentStage = "Recovery Status Update",
                recoveryStatusSummary = recoverySummary,
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)

            val msg = when {
                matchResult.rankedMatches.isNotEmpty() ->
                    "Agents completed workflow: ranked ${matchResult.rankedMatches.size} potential match${if (matchResult.rankedMatches.size == 1) "" else "es"} & prepared verification."
                else ->
                    "Agents indexed your ${workingReport.parsedType.label.lowercase()} report; monitoring for future matches."
            }

            return CoordinatorExecutionSummary(
                workflowId = workflowId,
                overallStatus = finalStatus,
                newMatchesCount = newMatchesCount,
                topMatchId = topOutcome?.matchId.orEmpty(),
                verificationError = verificationError,
                userMessage = msg
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected Coordinator failure during new report workflow", e)
            val errMsg = e.localizedMessage ?: "Workflow interrupted unexpectedly."
            val failedIndex = steps.indexOfFirst { it.parsedStatus == AgentStepStatus.RUNNING }
                .takeIf { it >= 0 } ?: 0
            steps[failedIndex] = steps[failedIndex].copy(
                status = AgentStepStatus.FAILED.name,
                errorMessage = errMsg,
                resultSummary = "Step failed unexpectedly."
            )
            currentRun = currentRun.copy(
                overallStatus = WorkflowRunStatus.FAILED.name,
                currentStage = "Workflow Failed",
                recoveryStatusSummary = "Workflow failed: $errMsg".take(300),
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)
            return CoordinatorExecutionSummary(
                workflowId = workflowId,
                overallStatus = WorkflowRunStatus.FAILED,
                matchingError = errMsg,
                userMessage = "Agent workflow encountered an error: $errMsg"
            )
        }
    }

    /**
     * Runs the Matching -> Verification -> Notification sequential workflow across all workspace reports.
     */
    suspend fun executeMatchScanWorkflow(
        allReports: List<ItemReport>,
        existingMatches: List<AiMatch>,
        onBusyMessage: (String) -> Unit
    ): CoordinatorExecutionSummary {
        val steps = buildMatchScanSteps()
        val triggerTitle = "Workspace Match Scan (${allReports.size} reports)"

        var currentRun = AgentWorkflowRun(
            triggerType = WorkflowTriggerType.MATCH_SCAN.name,
            triggerTitle = triggerTitle,
            relatedReportId = "",
            relatedMatchId = "",
            overallStatus = WorkflowRunStatus.RUNNING.name,
            currentStage = "Search Existing Reports",
            recoveryStatusSummary = "Scanning all lost and found reports...",
            steps = steps.toList()
        )
        _activeRun.value = currentRun

        val workflowId = repository.createWorkflowRun(
            triggerType = WorkflowTriggerType.MATCH_SCAN,
            triggerTitle = triggerTitle,
            relatedReportId = "",
            relatedMatchId = "",
            overallStatus = WorkflowRunStatus.RUNNING,
            currentStage = "Search Existing Reports",
            recoveryStatusSummary = currentRun.recoveryStatusSummary,
            steps = steps.toList()
        ).getOrElse { "" }
        currentRun = currentRun.copy(id = workflowId)
        _activeRun.value = currentRun

        var hadNonFatalFailure = false

        try {
            // Stage 1: Search Existing Reports
            onBusyMessage("Matching Agent: searching lost & found reports...")
            steps[0] = steps[0].copy(status = AgentStepStatus.RUNNING.name)
            currentRun = currentRun.copy(steps = steps.toList())
            persistProgress(workflowId, currentRun)

            val searchResult = matchingAgent.searchExistingReports(allReports = allReports)
            steps[0] = steps[0].copy(
                status = AgentStepStatus.COMPLETED.name,
                resultSummary = searchResult.summary
            )
            currentRun = currentRun.copy(steps = steps.toList())
            persistProgress(workflowId, currentRun)

            // Stage 2: Match Ranking
            onBusyMessage("Matching Agent: ranking top 3 potential matches...")
            steps[1] = steps[1].copy(status = AgentStepStatus.RUNNING.name)
            currentRun = currentRun.copy(currentStage = "Match Ranking", steps = steps.toList())
            persistProgress(workflowId, currentRun)

            val matchResult = matchingAgent.rankAndPersistMatches(
                searchResult = searchResult,
                existingMatches = existingMatches
            )
            if (!matchResult.succeeded) {
                val err = matchResult.errorMessage ?: "Gemini matching unavailable."
                steps[1] = steps[1].copy(
                    status = AgentStepStatus.FAILED.name,
                    resultSummary = matchResult.summary,
                    errorMessage = err
                )
                steps[2] = steps[2].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "Skipped because Match Ranking failed."
                )
                steps[3] = steps[3].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "No new alerts dispatched."
                )
                currentRun = currentRun.copy(
                    overallStatus = WorkflowRunStatus.FAILED.name,
                    currentStage = "Match Ranking Failed",
                    recoveryStatusSummary = "Match scan failed: $err".take(300),
                    steps = steps.toList()
                )
                persistProgress(workflowId, currentRun)
                return CoordinatorExecutionSummary(
                    workflowId = workflowId,
                    overallStatus = WorkflowRunStatus.FAILED,
                    matchingError = err,
                    userMessage = err
                )
            }

            steps[1] = steps[1].copy(
                status = AgentStepStatus.COMPLETED.name,
                resultSummary = matchResult.summary
            )
            val topOutcome = matchResult.rankedMatches.firstOrNull()
            currentRun = currentRun.copy(
                relatedMatchId = topOutcome?.matchId.orEmpty(),
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)

            // Stage 3: Verification Agent
            var questionsReadyMatchId: String? = null
            if (topOutcome == null) {
                steps[2] = steps[2].copy(
                    status = AgentStepStatus.SKIPPED.name,
                    resultSummary = "No candidate matches exceeded threshold."
                )
            } else {
                val existingTop = existingMatches.firstOrNull { it.id == topOutcome.matchId }
                if ((existingTop?.aiQuestions?.size ?: 0) >= 3) {
                    questionsReadyMatchId = topOutcome.matchId
                    steps[2] = steps[2].copy(
                        status = AgentStepStatus.COMPLETED.name,
                        resultSummary = "Top match already has 3 verification questions prepared (hidden answers sealed)."
                    )
                } else {
                    onBusyMessage("Verification Agent: generating 3 ownership questions...")
                    steps[2] = steps[2].copy(status = AgentStepStatus.RUNNING.name)
                    currentRun = currentRun.copy(currentStage = "Ownership Verification", steps = steps.toList())
                    persistProgress(workflowId, currentRun)

                    val syntheticMatch = AiMatch(
                        id = topOutcome.matchId,
                        lostReportId = topOutcome.lostReport.id,
                        foundReportId = topOutcome.foundReport.id,
                        lostItemName = topOutcome.lostReport.itemName,
                        foundItemName = topOutcome.foundReport.itemName,
                        lostLocation = topOutcome.lostReport.location,
                        foundLocation = topOutcome.foundReport.location,
                        category = topOutcome.lostReport.category,
                        matchScore = topOutcome.matchScore,
                        matchExplanation = topOutcome.matchExplanation
                    )
                    val verifyResult = verificationAgent.generateThreeQuestionsForMatch(
                        match = syntheticMatch,
                        lostReport = topOutcome.lostReport,
                        foundReport = topOutcome.foundReport
                    )
                    if (verifyResult.succeeded) {
                        questionsReadyMatchId = topOutcome.matchId
                        steps[2] = steps[2].copy(
                            status = AgentStepStatus.COMPLETED.name,
                            resultSummary = verifyResult.summary
                        )
                    } else {
                        hadNonFatalFailure = true
                        steps[2] = steps[2].copy(
                            status = AgentStepStatus.FAILED.name,
                            resultSummary = verifyResult.summary,
                            errorMessage = verifyResult.errorMessage.orEmpty()
                        )
                    }
                }
            }
            currentRun = currentRun.copy(steps = steps.toList())
            persistProgress(workflowId, currentRun)

            // Stage 4: Notification Agent & Recovery Status
            onBusyMessage("Notification Agent: updating alerts & recovery status...")
            steps[3] = steps[3].copy(status = AgentStepStatus.RUNNING.name)
            currentRun = currentRun.copy(currentStage = "Recovery Status Update", steps = steps.toList())
            persistProgress(workflowId, currentRun)

            val notifResult = notificationAgent.notifyPotentialMatches(
                matches = matchResult.rankedMatches,
                questionsReadyMatchId = questionsReadyMatchId
            )
            if (notifResult.succeeded) {
                steps[3] = steps[3].copy(
                    status = AgentStepStatus.COMPLETED.name,
                    resultSummary = notifResult.summary
                )
            } else {
                hadNonFatalFailure = true
                steps[3] = steps[3].copy(
                    status = AgentStepStatus.FAILED.name,
                    resultSummary = notifResult.summary,
                    errorMessage = notifResult.errorMessage.orEmpty()
                )
            }

            val finalStatus = if (hadNonFatalFailure) WorkflowRunStatus.PARTIAL_FAILURE else WorkflowRunStatus.COMPLETED
            val recoverySummary = if (topOutcome != null) {
                "Top match ${topOutcome.matchScore}% (\"${topOutcome.lostReport.itemName}\") — awaiting ownership verification."
            } else {
                "Scan complete — no new potential matches above confidence threshold."
            }
            currentRun = currentRun.copy(
                overallStatus = finalStatus.name,
                currentStage = "Recovery Status Update",
                recoveryStatusSummary = recoverySummary,
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)

            return CoordinatorExecutionSummary(
                workflowId = workflowId,
                overallStatus = finalStatus,
                newMatchesCount = matchResult.rankedMatches.size,
                topMatchId = topOutcome?.matchId.orEmpty(),
                userMessage = if (matchResult.rankedMatches.isNotEmpty()) {
                    "Agent workflow ranked ${matchResult.rankedMatches.size} potential match${if (matchResult.rankedMatches.size == 1) "" else "es"}."
                } else {
                    "Agent scan complete — no new potential matches above confidence threshold."
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Unexpected Coordinator failure during match scan", e)
            val errMsg = e.localizedMessage ?: "Match scan workflow failed."
            currentRun = currentRun.copy(
                overallStatus = WorkflowRunStatus.FAILED.name,
                currentStage = "Workflow Failed",
                recoveryStatusSummary = errMsg.take(300),
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)
            return CoordinatorExecutionSummary(
                workflowId = workflowId,
                overallStatus = WorkflowRunStatus.FAILED,
                matchingError = errMsg,
                userMessage = errMsg
            )
        }
    }

    /**
     * Orchestrates Verification Agent (evaluating claimant answers against sealed reference rubric)
     * followed by Notification Agent (updating verification / recovery status).
     */
    suspend fun executeVerificationReviewWorkflow(
        match: AiMatch,
        foundReport: ItemReport?
    ): CoordinatorExecutionSummary {
        val steps = mutableListOf(
            AgentStepRecord(
                stepId = "ownership_verification",
                stageName = "Ownership Verification",
                agentName = verificationAgent.agentName,
                currentTask = "Evaluate claimant answers for \"${match.lostItemName}\" against sealed rubric",
                status = AgentStepStatus.RUNNING.name
            ),
            AgentStepRecord(
                stepId = "notification_recovery",
                stageName = "Recovery Status Update",
                agentName = notificationAgent.agentName,
                currentTask = "Update verification state & dispatch status notification",
                status = AgentStepStatus.PENDING.name
            )
        )

        val triggerTitle = "Verify Ownership: ${match.lostItemName}".take(160)
        var currentRun = AgentWorkflowRun(
            triggerType = WorkflowTriggerType.VERIFICATION.name,
            triggerTitle = triggerTitle,
            relatedReportId = match.lostReportId,
            relatedMatchId = match.id,
            overallStatus = WorkflowRunStatus.RUNNING.name,
            currentStage = "Ownership Verification",
            recoveryStatusSummary = "Reviewing claimant ownership answers...",
            steps = steps.toList()
        )
        _activeRun.value = currentRun

        val workflowId = repository.createWorkflowRun(
            triggerType = WorkflowTriggerType.VERIFICATION,
            triggerTitle = triggerTitle,
            relatedReportId = match.lostReportId,
            relatedMatchId = match.id,
            overallStatus = WorkflowRunStatus.RUNNING,
            currentStage = "Ownership Verification",
            recoveryStatusSummary = currentRun.recoveryStatusSummary,
            steps = steps.toList()
        ).getOrElse { "" }
        currentRun = currentRun.copy(id = workflowId)

        val reviewRes = verificationAgent.reviewClaimantAnswers(match, foundReport)
        if (!reviewRes.succeeded || reviewRes.review == null) {
            val err = reviewRes.errorMessage ?: "Verification review failed."
            steps[0] = steps[0].copy(
                status = AgentStepStatus.FAILED.name,
                resultSummary = reviewRes.summary,
                errorMessage = err
            )
            steps[1] = steps[1].copy(
                status = AgentStepStatus.SKIPPED.name,
                resultSummary = "Verification status unchanged (Pending Verification)."
            )
            currentRun = currentRun.copy(
                overallStatus = WorkflowRunStatus.FAILED.name,
                currentStage = "Ownership Verification Failed",
                recoveryStatusSummary = "Review failed: $err".take(300),
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)
            return CoordinatorExecutionSummary(
                workflowId = workflowId,
                overallStatus = WorkflowRunStatus.FAILED,
                verificationError = err,
                userMessage = err
            )
        }

        val review = reviewRes.review
        steps[0] = steps[0].copy(
            status = AgentStepStatus.COMPLETED.name,
            resultSummary = reviewRes.summary
        )
        steps[1] = steps[1].copy(status = AgentStepStatus.RUNNING.name)
        currentRun = currentRun.copy(currentStage = "Recovery Status Update", steps = steps.toList())
        persistProgress(workflowId, currentRun)

        val targetStatus = if (review.approved) VerificationStatus.VERIFIED else VerificationStatus.PENDING
        val note = "AI Confidence ${review.confidenceScore}%: ${review.summaryNote}"
        val updateRes = repository.updateVerificationStatus(
            match = match,
            newStatus = targetStatus,
            note = note,
            createNotification = false
        )
        if (updateRes.isFailure) {
            val err = updateRes.exceptionOrNull()?.localizedMessage ?: "Failed to update verification status."
            steps[1] = steps[1].copy(
                status = AgentStepStatus.FAILED.name,
                resultSummary = "Could not persist status update.",
                errorMessage = err
            )
            currentRun = currentRun.copy(
                overallStatus = WorkflowRunStatus.PARTIAL_FAILURE.name,
                recoveryStatusSummary = "Review succeeded, but saving status failed.",
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)
            return CoordinatorExecutionSummary(
                workflowId = workflowId,
                overallStatus = WorkflowRunStatus.PARTIAL_FAILURE,
                verificationError = err,
                userMessage = err
            )
        }

        val notifRes = notificationAgent.notifyStatusUpdate(
            type = NotificationType.VERIFICATION_UPDATE,
            title = "${targetStatus.label}: ${match.lostItemName}",
            message = note,
            relatedMatchId = match.id
        )
        steps[1] = steps[1].copy(
            status = if (notifRes.succeeded) AgentStepStatus.COMPLETED.name else AgentStepStatus.FAILED.name,
            resultSummary = notifRes.summary,
            errorMessage = notifRes.errorMessage.orEmpty()
        )

        val finalStatus = if (notifRes.succeeded) WorkflowRunStatus.COMPLETED else WorkflowRunStatus.PARTIAL_FAILURE
        val recoverySummary = if (review.approved) {
            "Ownership verified (${review.confidenceScore}%) — ready for final item recovery handoff."
        } else {
            "Kept in Pending Verification (${review.confidenceScore}%) for manual review."
        }
        currentRun = currentRun.copy(
            overallStatus = finalStatus.name,
            currentStage = "Recovery Status Update",
            recoveryStatusSummary = recoverySummary,
            steps = steps.toList()
        )
        persistProgress(workflowId, currentRun)

        return CoordinatorExecutionSummary(
            workflowId = workflowId,
            overallStatus = finalStatus,
            topMatchId = match.id,
            userMessage = if (review.approved) {
                "Verification Agent approved ownership (${review.confidenceScore}% confidence)!"
            } else {
                "Verification Agent kept item in Pending Verification for manual check."
            }
        )
    }

    /**
     * Orchestrates Recovery Status Update & Notification Agent when a verified match is marked Recovered.
     */
    suspend fun executeRecoveryStatusWorkflow(match: AiMatch): CoordinatorExecutionSummary {
        val steps = mutableListOf(
            AgentStepRecord(
                stepId = "recovery_update",
                stageName = "Recovery Status Update",
                agentName = "Workflow Coordinator",
                currentTask = "Mark lost & found reports for \"${match.lostItemName}\" as Recovered",
                status = AgentStepStatus.RUNNING.name
            ),
            AgentStepRecord(
                stepId = "recovery_notification",
                stageName = "Recovery Notification",
                agentName = notificationAgent.agentName,
                currentTask = "Dispatch recovery confirmation alert to user",
                status = AgentStepStatus.PENDING.name
            )
        )

        val triggerTitle = "Recovered: ${match.lostItemName}".take(160)
        var currentRun = AgentWorkflowRun(
            triggerType = WorkflowTriggerType.RECOVERY_UPDATE.name,
            triggerTitle = triggerTitle,
            relatedReportId = match.lostReportId,
            relatedMatchId = match.id,
            overallStatus = WorkflowRunStatus.RUNNING.name,
            currentStage = "Recovery Status Update",
            recoveryStatusSummary = "Finalizing recovery status...",
            steps = steps.toList()
        )
        _activeRun.value = currentRun

        val workflowId = repository.createWorkflowRun(
            triggerType = WorkflowTriggerType.RECOVERY_UPDATE,
            triggerTitle = triggerTitle,
            relatedReportId = match.lostReportId,
            relatedMatchId = match.id,
            overallStatus = WorkflowRunStatus.RUNNING,
            currentStage = "Recovery Status Update",
            recoveryStatusSummary = currentRun.recoveryStatusSummary,
            steps = steps.toList()
        ).getOrElse { "" }
        currentRun = currentRun.copy(id = workflowId)

        val updateRes = repository.updateVerificationStatus(
            match = match,
            newStatus = VerificationStatus.RECOVERED,
            note = "Ownership verified and belonging confirmed recovered.",
            createNotification = false
        )
        if (updateRes.isFailure) {
            val err = updateRes.exceptionOrNull()?.localizedMessage ?: "Could not mark item as recovered."
            steps[0] = steps[0].copy(
                status = AgentStepStatus.FAILED.name,
                resultSummary = "Failed updating recovery records.",
                errorMessage = err
            )
            steps[1] = steps[1].copy(
                status = AgentStepStatus.SKIPPED.name,
                resultSummary = "Skipped because recovery update failed."
            )
            currentRun = currentRun.copy(
                overallStatus = WorkflowRunStatus.FAILED.name,
                recoveryStatusSummary = err.take(300),
                steps = steps.toList()
            )
            persistProgress(workflowId, currentRun)
            return CoordinatorExecutionSummary(
                workflowId = workflowId,
                overallStatus = WorkflowRunStatus.FAILED,
                verificationError = err,
                userMessage = err
            )
        }

        steps[0] = steps[0].copy(
            status = AgentStepStatus.COMPLETED.name,
            resultSummary = "Updated match and both lost/found reports to Recovered."
        )
        steps[1] = steps[1].copy(status = AgentStepStatus.RUNNING.name)
        currentRun = currentRun.copy(steps = steps.toList())
        persistProgress(workflowId, currentRun)

        val notifRes = notificationAgent.notifyStatusUpdate(
            type = NotificationType.RECOVERY_STATUS,
            title = "Recovered: ${match.lostItemName}",
            message = "Great news! Ownership verified and \"${match.lostItemName}\" is now marked as successfully recovered.",
            relatedMatchId = match.id
        )
        steps[1] = steps[1].copy(
            status = if (notifRes.succeeded) AgentStepStatus.COMPLETED.name else AgentStepStatus.FAILED.name,
            resultSummary = notifRes.summary,
            errorMessage = notifRes.errorMessage.orEmpty()
        )
        val finalStatus = if (notifRes.succeeded) WorkflowRunStatus.COMPLETED else WorkflowRunStatus.PARTIAL_FAILURE
        currentRun = currentRun.copy(
            overallStatus = finalStatus.name,
            currentStage = "Recovered",
            recoveryStatusSummary = "Item \"${match.lostItemName}\" confirmed recovered and closed.",
            steps = steps.toList()
        )
        persistProgress(workflowId, currentRun)

        return CoordinatorExecutionSummary(
            workflowId = workflowId,
            overallStatus = finalStatus,
            topMatchId = match.id,
            userMessage = "\"${match.lostItemName}\" marked as Recovered!"
        )
    }

    /**
     * Records a standalone Verification Agent question generation run in Firestore.
     */
    suspend fun executeQuestionGenerationWorkflow(
        match: AiMatch,
        lostReport: ItemReport?,
        foundReport: ItemReport?
    ): CoordinatorExecutionSummary {
        val steps = mutableListOf(
            AgentStepRecord(
                stepId = "ownership_verification",
                stageName = "Ownership Verification",
                agentName = verificationAgent.agentName,
                currentTask = "Generate 3 distinctive ownership questions for \"${match.lostItemName}\"",
                status = AgentStepStatus.RUNNING.name
            )
        )
        val triggerTitle = "Generate Questions: ${match.lostItemName}".take(160)
        var currentRun = AgentWorkflowRun(
            triggerType = WorkflowTriggerType.VERIFICATION.name,
            triggerTitle = triggerTitle,
            relatedReportId = match.lostReportId,
            relatedMatchId = match.id,
            overallStatus = WorkflowRunStatus.RUNNING.name,
            currentStage = "Ownership Verification",
            recoveryStatusSummary = "Generating 3 ownership verification questions...",
            steps = steps.toList()
        )
        _activeRun.value = currentRun

        val workflowId = repository.createWorkflowRun(
            triggerType = WorkflowTriggerType.VERIFICATION,
            triggerTitle = triggerTitle,
            relatedReportId = match.lostReportId,
            relatedMatchId = match.id,
            overallStatus = WorkflowRunStatus.RUNNING,
            currentStage = "Ownership Verification",
            recoveryStatusSummary = currentRun.recoveryStatusSummary,
            steps = steps.toList()
        ).getOrElse { "" }
        currentRun = currentRun.copy(id = workflowId)

        val res = verificationAgent.generateThreeQuestionsForMatch(match, lostReport, foundReport)
        steps[0] = steps[0].copy(
            status = if (res.succeeded) AgentStepStatus.COMPLETED.name else AgentStepStatus.FAILED.name,
            resultSummary = res.summary,
            errorMessage = res.errorMessage.orEmpty()
        )
        val finalStatus = if (res.succeeded) WorkflowRunStatus.COMPLETED else WorkflowRunStatus.FAILED
        currentRun = currentRun.copy(
            overallStatus = finalStatus.name,
            currentStage = "Ownership Verification",
            recoveryStatusSummary = if (res.succeeded) {
                "3 ownership questions ready (hidden answers sealed); awaiting claimant responses."
            } else {
                res.errorMessage ?: "Failed to generate ownership questions."
            }.take(300),
            steps = steps.toList()
        )
        persistProgress(workflowId, currentRun)

        return CoordinatorExecutionSummary(
            workflowId = workflowId,
            overallStatus = finalStatus,
            topMatchId = match.id,
            verificationError = res.errorMessage,
            userMessage = if (res.succeeded) {
                "Verification Agent created ${res.questionsCount} ownership questions (hidden answers sealed)."
            } else {
                res.errorMessage ?: "Could not generate ownership questions."
            }
        )
    }
}
