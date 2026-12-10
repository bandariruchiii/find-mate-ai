package com.example.agents

import android.util.Log
import com.example.data.FindMateRepository
import com.example.data.NotificationType
import kotlinx.coroutines.CancellationException

private const val TAG = "NotificationAgent"

data class NotificationAgentResult(
    val sentCount: Int = 0,
    val summary: String,
    val succeeded: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Specialised Logical Agent #4: Notification Agent.
 * Dispatches durable user notifications when potential matches are discovered,
 * ownership verification progresses, or recovery status updates occur.
 */
class NotificationAgent(
    private val repository: FindMateRepository
) {
    val agentName: String = "Notification Agent"

    suspend fun notifyPotentialMatches(
        matches: List<PersistedMatchOutcome>,
        questionsReadyMatchId: String? = null
    ): NotificationAgentResult {
        if (matches.isEmpty()) {
            return NotificationAgentResult(
                sentCount = 0,
                summary = "No potential matches to alert; standing by for incoming reports.",
                succeeded = true
            )
        }

        val matchesToNotify = matches.filter { it.isNewlyCreated }.ifEmpty { matches.take(1) }
        var sent = 0
        var lastError: String? = null

        for (outcome in matchesToNotify) {
            try {
                val hasQuestions = questionsReadyMatchId == outcome.matchId
                val title = "${outcome.matchScore}% Potential Match: ${outcome.lostReport.itemName}".take(140)
                val body = buildString {
                    append("Matched with \"${outcome.foundReport.itemName}\" near ${outcome.foundReport.location}.")
                    if (hasQuestions) {
                        append(" 3 ownership verification questions are ready to answer.")
                    } else {
                        append(" Tap to review details and verify ownership.")
                    }
                }.take(600)

                val res = repository.createNotification(
                    type = NotificationType.POTENTIAL_MATCH,
                    title = title,
                    message = body,
                    relatedMatchId = outcome.matchId
                )
                if (res.isSuccess) {
                    sent++
                } else {
                    lastError = res.exceptionOrNull()?.localizedMessage ?: "Failed to save notification."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed dispatching potential match notification", e)
                lastError = e.localizedMessage ?: "Notification dispatch failed."
            }
        }

        return if (sent > 0) {
            NotificationAgentResult(
                sentCount = sent,
                summary = "Dispatched $sent potential match alert${if (sent == 1) "" else "s"} to user inbox.",
                succeeded = true
            )
        } else {
            NotificationAgentResult(
                sentCount = 0,
                summary = "Could not deliver match notification.",
                succeeded = false,
                errorMessage = lastError ?: "Failed to write notification to Firestore."
            )
        }
    }

    suspend fun notifyStatusUpdate(
        type: NotificationType,
        title: String,
        message: String,
        relatedMatchId: String
    ): NotificationAgentResult {
        return try {
            val res = repository.createNotification(
                type = type,
                title = title.take(140),
                message = message.take(600),
                relatedMatchId = relatedMatchId
            )
            res.fold(
                onSuccess = {
                    NotificationAgentResult(
                        sentCount = 1,
                        summary = "Sent ${type.label.lowercase()} alert: \"${title.take(70)}\".",
                        succeeded = true
                    )
                },
                onFailure = { err ->
                    NotificationAgentResult(
                        sentCount = 0,
                        summary = "Failed to send ${type.label.lowercase()} alert.",
                        succeeded = false,
                        errorMessage = err.localizedMessage ?: "Failed to dispatch notification."
                    )
                }
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Status notification failed", e)
            NotificationAgentResult(
                sentCount = 0,
                summary = "Notification delivery encountered an error.",
                succeeded = false,
                errorMessage = e.localizedMessage ?: "Notification error."
            )
        }
    }
}
