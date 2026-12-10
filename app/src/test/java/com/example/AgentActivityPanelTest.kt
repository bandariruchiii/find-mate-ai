package com.example

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.data.AgentStepRecord
import com.example.data.AgentStepStatus
import com.example.data.AgentWorkflowRun
import com.example.data.AiMatch
import com.example.data.VerificationStatus
import com.example.data.WorkflowRunStatus
import com.example.data.WorkflowTriggerType
import com.example.ui.components.AgentActivityPanel
import com.example.ui.screens.VerificationScreen
import com.example.ui.theme.FindMateTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AgentActivityPanelTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun agentActivityPanel_displaysAllFourAgentsTasksStatusesResultsAndRetryOnFailure() {
        var retried = false
        val failedRun = AgentWorkflowRun(
            id = "wf_test_1",
            triggerType = WorkflowTriggerType.NEW_REPORT.name,
            triggerTitle = "Lost: Silver Smart Watch",
            relatedReportId = "rep_1",
            relatedMatchId = "match_1",
            overallStatus = WorkflowRunStatus.PARTIAL_FAILURE.name,
            currentStage = "Ownership Verification",
            recoveryStatusSummary = "Matched (86%) — verification step failed; tap Retry.",
            steps = listOf(
                AgentStepRecord(
                    stepId = "image_analysis",
                    stageName = "Image Analysis",
                    agentName = "Image Analysis Agent",
                    currentTask = "Extract visual features from watch photo",
                    status = AgentStepStatus.COMPLETED.name,
                    resultSummary = "Category: Accessories • Colour: Silver"
                ),
                AgentStepRecord(
                    stepId = "match_ranking",
                    stageName = "Match Ranking",
                    agentName = "Matching Agent",
                    currentTask = "Rank top 3 potential matches",
                    status = AgentStepStatus.COMPLETED.name,
                    resultSummary = "Ranked 1 potential match (86%)"
                ),
                AgentStepRecord(
                    stepId = "ownership_verification",
                    stageName = "Ownership Verification",
                    agentName = "Verification Agent",
                    currentTask = "Generate 3 ownership questions",
                    status = AgentStepStatus.FAILED.name,
                    resultSummary = "Could not generate ownership questions right now.",
                    errorMessage = "Gemini verification timed out."
                ),
                AgentStepRecord(
                    stepId = "notification_recovery",
                    stageName = "Notification & Recovery Status",
                    agentName = "Notification Agent",
                    currentTask = "Dispatch match notifications",
                    status = AgentStepStatus.COMPLETED.name,
                    resultSummary = "Dispatched 1 potential match alert to user inbox."
                )
            )
        )

        composeRule.setContent {
            FindMateTheme {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    AgentActivityPanel(
                        run = failedRun,
                        totalSavedRuns = 2,
                        isBusy = false,
                        onRunWorkflow = {},
                        onRetryWorkflow = { retried = true },
                        onOpenFullLog = {},
                        onOpenMatch = {},
                        onOpenVerification = {}
                    )
                }
            }
        }

        composeRule.onNodeWithTag("agent_activity_panel").assertIsDisplayed()
        composeRule.onNodeWithText("Image Analysis Agent").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Matching Agent").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Verification Agent").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Notification Agent").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Gemini verification timed out.").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("agent_panel_retry_button").performScrollTo().performClick()
        assertTrue("Retry button should trigger retry callback", retried)
    }

    @Test
    fun verificationScreen_neverRevealsHiddenAnswerRubricToClaimant() {
        val secretAnswerToken = "SECRET_SERIAL_XYZ_999"
        val match = AiMatch(
            id = "match_secret_test",
            lostReportId = "lost_1",
            foundReportId = "found_1",
            lostItemName = "Navy Commuter Backpack",
            foundItemName = "Dark Blue Backpack",
            lostLocation = "3rd St",
            foundLocation = "3rd St Cafe",
            category = "Bags",
            matchScore = 91,
            matchExplanation = "Similar navy backpack found nearby.",
            verificationStatus = VerificationStatus.UNVERIFIED.name,
            aiQuestions = listOf(
                "What text is printed on the attached luggage tag?",
                "What items were inside the front pocket?",
                "What size laptop fits inside the interior sleeve?"
            ),
            hiddenAnswerRubric = listOf(
                secretAnswerToken,
                "USB-C charger and spiral notebook",
                "15-inch laptop"
            )
        )

        composeRule.setContent {
            FindMateTheme {
                VerificationScreen(
                    matches = listOf(match),
                    selectedMatchId = match.id,
                    aiBusyMatchId = null,
                    aiError = null,
                    onDismissError = {},
                    onSelectMatch = {},
                    onGenerateQuestions = {},
                    onSubmitAnswers = { _, _ -> },
                    onRunAiReview = {},
                    onMarkRecovered = {},
                    onNavigateMatches = {}
                )
            }
        }

        composeRule.onNodeWithTag("verification_sealed_answers_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("What text is printed on the attached luggage tag?").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(secretAnswerToken, substring = true).assertDoesNotExist()
    }
}
