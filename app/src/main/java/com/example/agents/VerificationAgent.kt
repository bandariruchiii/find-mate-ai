package com.example.agents

import android.util.Log
import com.example.data.AiMatch
import com.example.data.AiVerificationReview
import com.example.data.FindMateAiService
import com.example.data.FindMateRepository
import com.example.data.ItemReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

private const val TAG = "VerificationAgent"

data class VerificationQuestionAgentResult(
    val matchId: String = "",
    val questionsCount: Int = 0,
    val summary: String,
    val succeeded: Boolean = true,
    val errorMessage: String? = null
)

data class VerificationReviewAgentResult(
    val review: AiVerificationReview? = null,
    val summary: String,
    val succeeded: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Specialised Logical Agent #3: Verification Agent.
 * Generates strictly 3 ownership verification questions based on distinctive item details
 * while sealing the hidden reference answer rubric so hidden answers are never revealed
 * to the claimant. Also reviews claimant answers against the sealed rubric.
 */
class VerificationAgent(
    private val aiService: FindMateAiService,
    private val repository: FindMateRepository
) {
    val agentName: String = "Verification Agent"

    suspend fun generateThreeQuestionsForMatch(
        match: AiMatch,
        lostReport: ItemReport?,
        foundReport: ItemReport?
    ): VerificationQuestionAgentResult {
        return try {
            val challenge = aiService.generateOwnershipChallenge(
                match = match,
                lostReport = lostReport,
                foundReport = foundReport
            )
            val saveRes = repository.saveAiVerificationQuestions(
                match = match,
                questions = challenge.questions,
                hiddenAnswerRubric = challenge.hiddenAnswerRubric
            )
            saveRes.fold(
                onSuccess = {
                    // Never include hiddenAnswerRubric content in result summaries or logs
                    VerificationQuestionAgentResult(
                        matchId = match.id,
                        questionsCount = challenge.questions.size,
                        summary = "Generated ${challenge.questions.size} distinctive ownership questions for \"${match.lostItemName}\" (hidden reference answers sealed).",
                        succeeded = true
                    )
                },
                onFailure = { err ->
                    Log.e(TAG, "Failed saving generated ownership questions", err)
                    VerificationQuestionAgentResult(
                        matchId = match.id,
                        summary = "Questions generated but could not be saved to Firestore.",
                        succeeded = false,
                        errorMessage = err.localizedMessage ?: "Failed to save verification questions."
                    )
                }
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Verification Agent question generation timed out", e)
            VerificationQuestionAgentResult(
                matchId = match.id,
                summary = "Timed out while generating ownership verification questions.",
                succeeded = false,
                errorMessage = "Gemini verification timed out. Tap Retry to generate questions."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Verification Agent question generation failed", e)
            VerificationQuestionAgentResult(
                matchId = match.id,
                summary = "Could not generate ownership questions right now.",
                succeeded = false,
                errorMessage = e.localizedMessage ?: "Gemini verification service is unavailable."
            )
        }
    }

    suspend fun reviewClaimantAnswers(
        match: AiMatch,
        foundReport: ItemReport?
    ): VerificationReviewAgentResult {
        return try {
            val review = aiService.evaluateOwnershipAnswers(
                match = match,
                foundReport = foundReport,
                questions = match.aiQuestions,
                answers = match.userAnswers,
                hiddenAnswerRubric = match.hiddenAnswerRubric
            )
            val verdictLabel = if (review.approved) "Approved" else "Needs Manual Check"
            VerificationReviewAgentResult(
                review = review,
                summary = "$verdictLabel (${review.confidenceScore}% confidence) — hidden key remained sealed.",
                succeeded = true
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Verification Agent review timed out", e)
            VerificationReviewAgentResult(
                summary = "Timed out while reviewing claimant answers.",
                succeeded = false,
                errorMessage = "Gemini verification review timed out. Tap Retry."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Verification Agent review failed", e)
            VerificationReviewAgentResult(
                summary = "Verification review failed because Gemini is unavailable.",
                succeeded = false,
                errorMessage = e.localizedMessage ?: "Gemini verification service is unavailable."
            )
        }
    }
}
