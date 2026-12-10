package com.example.agents

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiMatch
import com.example.data.FindMateAiService
import com.example.data.FindMateRepository
import com.example.data.ImageStorageHelper
import com.example.data.ItemReport
import com.example.data.ReportType
import com.example.data.VerificationStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

private const val TAG = "MatchingAgent"

data class SearchExistingReportsResult(
    val lostReports: List<ItemReport>,
    val foundReports: List<ItemReport>,
    val oppositeCandidates: List<ItemReport>,
    val summary: String
)

data class PersistedMatchOutcome(
    val matchId: String,
    val lostReport: ItemReport,
    val foundReport: ItemReport,
    val matchScore: Int,
    val matchExplanation: String,
    val isNewlyCreated: Boolean
)

data class MatchingAgentResult(
    val rankedMatches: List<PersistedMatchOutcome> = emptyList(),
    val summary: String,
    val succeeded: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Specialised Logical Agent #2: Matching Agent.
 * Searches existing opposite-type reports, compares item reports across visual traits,
 * category, description, colour, location proximity, and date/time proximity, and persists
 * the top 3 ranked potential matches.
 */
class MatchingAgent(
    private val appContext: Context,
    private val aiService: FindMateAiService,
    private val repository: FindMateRepository
) {
    val agentName: String = "Matching Agent"

    /**
     * Stage 2: Search existing reports in the workspace to collect comparison candidates.
     */
    fun searchExistingReports(
        allReports: List<ItemReport>,
        focusReport: ItemReport? = null
    ): SearchExistingReportsResult {
        val lostReports = allReports.filter { it.parsedType == ReportType.LOST }
        val foundReports = allReports.filter { it.parsedType == ReportType.FOUND }
        val opposite = when {
            focusReport == null -> if (lostReports.size <= foundReports.size) foundReports else lostReports
            focusReport.parsedType == ReportType.LOST -> foundReports
            else -> lostReports
        }.sortedByDescending { candidate ->
            if (focusReport != null && candidate.category == focusReport.category) 1 else 0
        }

        val summary = when {
            focusReport != null && opposite.isEmpty() -> {
                val targetLabel = if (focusReport.parsedType == ReportType.LOST) "found" else "lost"
                "Indexed report (${focusReport.id.take(10)}); no $targetLabel reports exist yet to compare."
            }
            focusReport != null -> {
                val sameCategory = opposite.count { it.category == focusReport.category }
                val targetLabel = if (focusReport.parsedType == ReportType.LOST) "found" else "lost"
                "Found ${opposite.size} existing $targetLabel report${if (opposite.size == 1) "" else "s"} ($sameCategory in ${focusReport.category})."
            }
            lostReports.isEmpty() || foundReports.isEmpty() -> {
                "Found ${lostReports.size} lost and ${foundReports.size} found reports; need at least one of each to rank matches."
            }
            else -> {
                "Loaded ${lostReports.size} lost and ${foundReports.size} found reports for cross-comparison."
            }
        }

        return SearchExistingReportsResult(
            lostReports = lostReports,
            foundReports = foundReports,
            oppositeCandidates = opposite,
            summary = summary
        )
    }

    /**
     * Stage 3: Compare reports via Gemini AI and persist top 3 ranked potential matches.
     * Notifications are intentionally delegated to NotificationAgent.
     */
    suspend fun rankAndPersistMatches(
        searchResult: SearchExistingReportsResult,
        existingMatches: List<AiMatch>,
        focusReport: ItemReport? = null
    ): MatchingAgentResult {
        val lostReports = searchResult.lostReports
        val foundReports = searchResult.foundReports
        if (lostReports.isEmpty() || foundReports.isEmpty()) {
            return MatchingAgentResult(
                rankedMatches = emptyList(),
                summary = "No opposite-type reports available yet for match ranking.",
                succeeded = true
            )
        }

        val bitmaps = mutableMapOf<String, Bitmap>()
        return try {
            if (focusReport != null) {
                ImageStorageHelper.loadBitmapForAi(appContext, focusReport.imageKey)?.let {
                    bitmaps[focusReport.id] = it
                }
                searchResult.oppositeCandidates.take(2).forEach { candidate ->
                    ImageStorageHelper.loadBitmapForAi(appContext, candidate.imageKey)?.let {
                        bitmaps[candidate.id] = it
                    }
                }
            } else {
                (lostReports.take(2) + foundReports.take(2)).forEach { rep ->
                    ImageStorageHelper.loadBitmapForAi(appContext, rep.imageKey)?.let {
                        bitmaps[rep.id] = it
                    }
                }
            }

            val rawCandidates = aiService.analyzeMatches(
                lostReports = lostReports,
                foundReports = foundReports,
                focusReport = focusReport,
                imageBitmapsByReportId = bitmaps
            )

            val rankedTop3 = if (focusReport != null) {
                rawCandidates
                    .filter { it.lostReportId == focusReport.id || it.foundReportId == focusReport.id }
                    .ifEmpty { rawCandidates }
                    .take(3)
            } else {
                rawCandidates.take(3)
            }

            val allReportsById = (lostReports + foundReports).associateBy { it.id }
            val persisted = mutableListOf<PersistedMatchOutcome>()

            for (candidate in rankedTop3) {
                val lost = allReportsById[candidate.lostReportId] ?: continue
                val found = allReportsById[candidate.foundReportId] ?: continue
                val existing = existingMatches.firstOrNull {
                    it.lostReportId == lost.id && it.foundReportId == found.id
                }
                if (existing != null && existing.parsedVerificationStatus == VerificationStatus.RECOVERED) {
                    continue
                }
                val saveRes = repository.upsertAiMatch(
                    lostReport = lost,
                    foundReport = found,
                    matchScore = candidate.matchScore,
                    matchExplanation = candidate.matchExplanation,
                    matchedSignals = candidate.matchedSignals,
                    differencesOrUncertainties = candidate.differencesOrUncertainties,
                    existingMatchId = existing?.id,
                    createNotification = false
                )
                saveRes.onSuccess { matchId ->
                    persisted.add(
                        PersistedMatchOutcome(
                            matchId = matchId,
                            lostReport = lost,
                            foundReport = found,
                            matchScore = candidate.matchScore,
                            matchExplanation = candidate.matchExplanation,
                            isNewlyCreated = existing == null
                        )
                    )
                }.onFailure { err ->
                    Log.e(TAG, "Failed to persist ranked match for ${lost.id} <-> ${found.id}", err)
                }
            }

            val summary = if (persisted.isEmpty()) {
                "Evaluated all candidates; no potential matches met the confidence threshold."
            } else {
                val top = persisted.maxBy { it.matchScore }
                val newCount = persisted.count { it.isNewlyCreated }
                "Ranked ${persisted.size} potential match${if (persisted.size == 1) "" else "es"} (top score ${top.matchScore}% for \"${top.lostReport.itemName}\", $newCount new)."
            }

            MatchingAgentResult(
                rankedMatches = persisted,
                summary = summary,
                succeeded = true
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Matching Agent timed out", e)
            MatchingAgentResult(
                summary = "Gemini matching timed out before ranking completed.",
                succeeded = false,
                errorMessage = "Gemini matching timed out. Tap Retry when the service is responsive."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Matching Agent failed", e)
            MatchingAgentResult(
                summary = "Gemini matching service unavailable.",
                succeeded = false,
                errorMessage = e.localizedMessage ?: "Gemini matching service could not be reached."
            )
        } finally {
            bitmaps.values.forEach { it.recycle() }
        }
    }
}
