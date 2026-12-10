package com.example.data

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val AI_TAG = "FindMateAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

data class ItemVisionAnalysis(
    val suggestedName: String,
    val category: String,
    val primaryColor: String,
    val brandOrMarkings: String,
    val visibleFeatures: List<String>,
    val suggestedDescription: String
)

data class AiMatchCandidate(
    val lostReportId: String,
    val foundReportId: String,
    val rank: Int,
    val matchScore: Int,
    val matchExplanation: String,
    val matchedSignals: List<String>,
    val differencesOrUncertainties: List<String>
)

data class AiVerificationReview(
    val approved: Boolean,
    val confidenceScore: Int,
    val summaryNote: String
)

data class GeneratedVerificationChallenge(
    val questions: List<String>,
    val hiddenAnswerRubric: List<String>
)

class FindMateAiService {

    private val cautiousMatchingSystemInstruction = content {
        text(
            "You are FindMate AI, a careful lost-and-found item matching assistant. " +
                "Never claim that two items are identical just because they look similar. " +
                "Every candidate is only a potential match that requires human ownership verification. " +
                "Always report both matching reasons and concrete differences or uncertainties."
        )
    }

    private val visionResponseSchema = Schema.obj(
        properties = mapOf(
            "suggestedName" to Schema.string(description = "Concise 2-5 word name for the item shown in the image"),
            "category" to Schema.enumeration(
                values = ItemCategories.all,
                description = "Best matching object category for this item"
            ),
            "primaryColor" to Schema.string(description = "Main colour (and accent colour if clearly visible), e.g. Dark Navy or Matte Black"),
            "brandOrMarkings" to Schema.string(
                description = "Readable brand name, logo text, engraving, or visible markings if clearly legible; return empty string if not readable or not present"
            ),
            "visibleFeatures" to Schema.array(
                items = Schema.string(),
                description = "3 to 5 distinctive visible features such as materials, zippers, stitching, straps, cases, stickers, or wear marks"
            ),
            "suggestedDescription" to Schema.string(description = "Clear, objective 1-2 sentence general item description summarizing appearance and visible features without guessing hidden details")
        )
    )

    private val matchResponseSchema = Schema.obj(
        properties = mapOf(
            "matches" to Schema.array(
                description = "Top 3 ranked potential lost-and-found matches sorted from highest confidence (rank 1) to lowest (rank 3)",
                items = Schema.obj(
                    properties = mapOf(
                        "rank" to Schema.integer(description = "Rank position from 1 to 3"),
                        "lostReportId" to Schema.string(description = "Exact Item ID of the lost report"),
                        "foundReportId" to Schema.string(description = "Exact Item ID of the found report"),
                        "matchScore" to Schema.integer(description = "Conservative potential-match likelihood score from 0 to 100"),
                        "matchExplanation" to Schema.string(
                            description = "Balanced 2-sentence summary noting why these items may be related without claiming they are identical"
                        ),
                        "matchedSignals" to Schema.array(
                            items = Schema.string(),
                            description = "2 to 5 concise matching reasons referencing image characteristics, category, description similarity, colour, location proximity, or date/time proximity"
                        ),
                        "differencesOrUncertainties" to Schema.array(
                            items = Schema.string(),
                            description = "1 to 4 concrete differences, missing details, or uncertainties explaining why visual or text similarity does not confirm the items are identical"
                        )
                    )
                )
            )
        )
    )

    private val strictVerificationSystemInstruction = content {
        text(
            "You are FindMate AI's Verification Agent. " +
                "Generate exactly 3 ownership verification questions grounded in distinctive item details. " +
                "CRITICAL SECURITY RULE: Never include, quote, hint at, or reveal any hidden answer, secret marking, tag wording, or interior item inside the question text shown to the claimant. " +
                "Store private expected details exclusively in hiddenAnswerRubric for internal verification."
        )
    }

    private val questionsResponseSchema = Schema.obj(
        properties = mapOf(
            "questions" to Schema.array(
                items = Schema.string(),
                description = "Exactly 3 specific ownership verification questions only the true owner could answer, without revealing or hinting at any hidden answers"
            ),
            "hiddenAnswerRubric" to Schema.array(
                items = Schema.string(),
                description = "Exactly 3 concise private reference answers aligned 1:1 with questions, derived from distinctive report details and kept strictly sealed from claimants"
            )
        )
    )

    private val verificationReviewSchema = Schema.obj(
        properties = mapOf(
            "approved" to Schema.boolean(description = "True if the answers plausibly confirm ownership"),
            "confidenceScore" to Schema.integer(description = "Verification confidence score 0 to 100"),
            "summaryNote" to Schema.string(description = "Concise 1-2 sentence assessment explaining the verification result")
        )
    )

    private fun structuredConfig(schema: Schema, level: ThinkingLevel, maxTokens: Int) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Lazy initialization ensures Firebase.ai is evaluated only upon first inference.
    private val primaryVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(visionResponseSchema, ThinkingLevel.LOW, 4096)
        )
    }

    private val fallbackVisionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(visionResponseSchema, ThinkingLevel.MINIMAL, 4096)
        )
    }

    private val primaryMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(matchResponseSchema, ThinkingLevel.LOW, 8192),
            systemInstruction = cautiousMatchingSystemInstruction
        )
    }

    private val fallbackMatchModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(matchResponseSchema, ThinkingLevel.MINIMAL, 8192),
            systemInstruction = cautiousMatchingSystemInstruction
        )
    }

    private val primaryQuestionsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(questionsResponseSchema, ThinkingLevel.LOW, 4096),
            systemInstruction = strictVerificationSystemInstruction
        )
    }

    private val fallbackQuestionsModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(questionsResponseSchema, ThinkingLevel.MINIMAL, 4096),
            systemInstruction = strictVerificationSystemInstruction
        )
    }

    private val primaryReviewModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = structuredConfig(verificationReviewSchema, ThinkingLevel.LOW, 4096)
        )
    }

    private val fallbackReviewModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = structuredConfig(verificationReviewSchema, ThinkingLevel.MINIMAL, 4096)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(AI_TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(AI_TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    /**
     * Multimodal Gemini image understanding: identifies object category, main colour,
     * readable brand or visible markings, distinctive visible features, and a general description.
     */
    suspend fun analyzeItemImage(
        bitmap: Bitmap,
        reportType: ReportType
    ): ItemVisionAnalysis {
        val inputContent = content {
            image(bitmap)
            text(
                "You are FindMate AI's visual item inspector. " +
                    "Inspect this ${reportType.label.lowercase()} item photo carefully and identify: " +
                    "1) a concise item name, " +
                    "2) the best matching object category from ${ItemCategories.all.joinToString()}, " +
                    "3) the main colour, " +
                    "4) the brand or visible markings ONLY if clearly readable (return an empty string if no brand/text is legible; never guess or fabricate), " +
                    "5) 3 to 5 distinctive visible features (materials, zippers, stitching, straps, cases, accessories, wear marks), and " +
                    "6) a clear, objective 1-2 sentence general item description."
            )
        }

        val rawJson = runWithFallback(primaryVisionModel, fallbackVisionModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty image analysis.")
        }

        val json = JSONObject(rawJson)
        val rawCategory = json.optString("category").trim()
        val validCategory = if (rawCategory in ItemCategories.all) rawCategory else "Other"
        val rawBrand = json.optString("brandOrMarkings").trim().let { value ->
            if (value.equals("none", ignoreCase = true) ||
                value.equals("n/a", ignoreCase = true) ||
                value.equals("not readable", ignoreCase = true) ||
                value.equals("unknown", ignoreCase = true)
            ) "" else value.take(80)
        }
        val featuresJson = json.optJSONArray("visibleFeatures")
        val features = mutableListOf<String>()
        if (featuresJson != null) {
            for (i in 0 until featuresJson.length()) {
                val feat = featuresJson.optString(i).trim()
                if (feat.isNotEmpty()) features.add(feat.take(60))
            }
        }

        return ItemVisionAnalysis(
            suggestedName = json.optString("suggestedName").trim().take(120),
            category = validCategory,
            primaryColor = json.optString("primaryColor").trim().take(60),
            brandOrMarkings = rawBrand,
            visibleFeatures = features.take(5),
            suggestedDescription = json.optString("suggestedDescription").trim().take(600)
        )
    }

    /**
     * Compares lost and found reports across image characteristics, item category, description similarity,
     * colour, location proximity, and date/time proximity. Returns the top 3 potential matches with
     * exact item IDs, conservative match scores, matching reasons, and differences or uncertainties.
     */
    suspend fun analyzeMatches(
        lostReports: List<ItemReport>,
        foundReports: List<ItemReport>,
        focusReport: ItemReport? = null,
        imageBitmapsByReportId: Map<String, Bitmap> = emptyMap()
    ): List<AiMatchCandidate> {
        if (lostReports.isEmpty() || foundReports.isEmpty()) return emptyList()

        val promptBuilder = StringBuilder().apply {
            appendLine("Compare the LOST and FOUND reports below using ALL six criteria:")
            appendLine("1. Image characteristics (reference photos, visible features, and readable brand/markings)")
            appendLine("2. Item category")
            appendLine("3. Description similarity")
            appendLine("4. Main colour")
            appendLine("5. Location proximity")
            appendLine("6. Date and time proximity")
            appendLine()
            appendLine("Return the TOP 3 potential matches (rank 1 = highest likelihood, up to 3 pairs, matchScore >= 35).")
            appendLine("IMPORTANT RULES:")
            appendLine("- NEVER claim that two items are identical just because they look similar.")
            appendLine("- Treat every candidate strictly as a potential match pending ownership verification.")
            appendLine("- For EVERY match, include concrete 'matchedSignals' (matching reasons) AND 'differencesOrUncertainties' (differences, unverified details, lighting/angle uncertainty, common mass-produced style, or location/time gaps).")
            appendLine("- Use exact report IDs from the lists below.")
            if (focusReport != null) {
                appendLine("Prioritize finding the top 3 potential matches involving newly reported Item ID: ${focusReport.id} (${focusReport.reportType}: ${focusReport.itemName}).")
            }
            appendLine()
            appendLine("LOST REPORTS:")
            lostReports.forEach { r ->
                val colorPart = if (r.detectedColor.isNotBlank()) " | Colour: ${r.detectedColor}" else ""
                val brandPart = if (r.detectedBrandOrMarkings.isNotBlank()) " | Brand/Markings: ${r.detectedBrandOrMarkings}" else ""
                val featPart = if (r.visibleFeatures.isNotEmpty()) " | Visible Features: ${r.visibleFeatures.joinToString(", ")}" else ""
                appendLine("- Item ID: ${r.id} | Name: ${r.itemName} | Category: ${r.category}$colorPart$brandPart$featPart | Location: ${r.location} | Date/Time: ${r.dateTimeText} | Description: ${r.description}")
            }
            appendLine()
            appendLine("FOUND REPORTS:")
            foundReports.forEach { r ->
                val colorPart = if (r.detectedColor.isNotBlank()) " | Colour: ${r.detectedColor}" else ""
                val brandPart = if (r.detectedBrandOrMarkings.isNotBlank()) " | Brand/Markings: ${r.detectedBrandOrMarkings}" else ""
                val featPart = if (r.visibleFeatures.isNotEmpty()) " | Visible Features: ${r.visibleFeatures.joinToString(", ")}" else ""
                appendLine("- Item ID: ${r.id} | Name: ${r.itemName} | Category: ${r.category}$colorPart$brandPart$featPart | Location: ${r.location} | Date/Time: ${r.dateTimeText} | Description: ${r.description}")
            }
        }

        val inputContent = content {
            text(promptBuilder.toString())
            imageBitmapsByReportId.entries.take(4).forEach { (reportId, bmp) ->
                text("Reference photo for Item ID $reportId:")
                image(bmp)
            }
        }

        val rawJson = runWithFallback(primaryMatchModel, fallbackMatchModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(inputContent).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty match analysis.")
        }

        val validLostIds = lostReports.map { it.id }.toSet()
        val validFoundIds = foundReports.map { it.id }.toSet()
        val json = JSONObject(rawJson)
        val matchesArray = json.optJSONArray("matches") ?: return emptyList()

        val seenPairs = mutableSetOf<Pair<String, String>>()
        val results = mutableListOf<AiMatchCandidate>()
        for (i in 0 until matchesArray.length()) {
            val item = matchesArray.optJSONObject(i) ?: continue
            val lostId = item.optString("lostReportId").trim()
            val foundId = item.optString("foundReportId").trim()
            if (lostId !in validLostIds || foundId !in validFoundIds) continue
            if (!seenPairs.add(lostId to foundId)) continue

            val score = item.optInt("matchScore", 0).coerceIn(0, 99)
            if (score < 35) continue
            val explanation = item.optString("matchExplanation").trim()

            val signalsJson = item.optJSONArray("matchedSignals")
            val signals = mutableListOf<String>()
            if (signalsJson != null) {
                for (j in 0 until signalsJson.length()) {
                    val sig = signalsJson.optString(j).trim()
                    if (sig.isNotEmpty()) signals.add(sig.take(120))
                }
            }

            val diffsJson = item.optJSONArray("differencesOrUncertainties")
            val differences = mutableListOf<String>()
            if (diffsJson != null) {
                for (j in 0 until diffsJson.length()) {
                    val diff = diffsJson.optString(j).trim()
                    if (diff.isNotEmpty()) differences.add(diff.take(160))
                }
            }
            if (differences.isEmpty()) {
                differences.add("Visual and text similarities alone cannot confirm these items are identical; verify unique markings or contents.")
            }

            results.add(
                AiMatchCandidate(
                    lostReportId = lostId,
                    foundReportId = foundId,
                    rank = item.optInt("rank", i + 1).coerceIn(1, 3),
                    matchScore = score,
                    matchExplanation = explanation.ifBlank {
                        "Potential match based on category, colour, visible characteristics, and nearby location/time; ownership verification is still required."
                    },
                    matchedSignals = signals.take(5),
                    differencesOrUncertainties = differences.take(4)
                )
            )
        }
        return results
            .sortedByDescending { it.matchScore }
            .take(3)
            .mapIndexed { idx, candidate -> candidate.copy(rank = idx + 1) }
    }

    suspend fun generateOwnershipChallenge(
        match: AiMatch,
        lostReport: ItemReport?,
        foundReport: ItemReport?
    ): GeneratedVerificationChallenge {
        val prompt = buildString {
            appendLine("You are FindMate AI's Verification Agent.")
            appendLine("Generate EXACTLY 3 clear, concise ownership verification questions based on distinctive item details so a claimant can prove ownership.")
            appendLine("STRICT RULE: NEVER reveal, quote, or hint at the expected hidden answers inside the questions themselves.")
            appendLine("Put the private expected proof details only inside hiddenAnswerRubric (3 entries matching questions 1-3).")
            appendLine()
            appendLine("Category: ${match.category}")
            appendLine("Lost Item: ${match.lostItemName} (ID: ${match.lostReportId}, Location: ${match.lostLocation})")
            if (lostReport != null) {
                appendLine("Lost Description: ${lostReport.description}")
                if (lostReport.detectedColor.isNotBlank()) appendLine("Lost Colour: ${lostReport.detectedColor}")
                if (lostReport.detectedBrandOrMarkings.isNotBlank()) appendLine("Lost Brand/Markings: ${lostReport.detectedBrandOrMarkings}")
                if (lostReport.visibleFeatures.isNotEmpty()) appendLine("Lost Features: ${lostReport.visibleFeatures.joinToString(", ")}")
            }
            appendLine("Found Item: ${match.foundItemName} (ID: ${match.foundReportId}, Location: ${match.foundLocation})")
            if (foundReport != null) {
                appendLine("Found Description: ${foundReport.description}")
                if (foundReport.detectedColor.isNotBlank()) appendLine("Found Colour: ${foundReport.detectedColor}")
                if (foundReport.detectedBrandOrMarkings.isNotBlank()) appendLine("Found Brand/Markings: ${foundReport.detectedBrandOrMarkings}")
                if (foundReport.visibleFeatures.isNotEmpty()) appendLine("Found Features: ${foundReport.visibleFeatures.joinToString(", ")}")
            }
            appendLine("AI Match Context: ${match.matchExplanation}")
            if (match.differencesOrUncertainties.isNotEmpty()) {
                appendLine("Uncertainties to clarify: ${match.differencesOrUncertainties.joinToString("; ")}")
            }
        }

        val rawJson = runWithFallback(primaryQuestionsModel, fallbackQuestionsModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned empty verification questions.")
        }

        val json = JSONObject(rawJson)
        val arr = json.optJSONArray("questions") ?: throw IllegalStateException("Missing questions field.")
        val questions = (0 until arr.length())
            .map { arr.optString(it).trim().take(240) }
            .filter { it.isNotEmpty() }
            .take(3)
            .toMutableList()

        // Ensure strictly 3 questions are returned
        val genericPrompts = listOf(
            "What distinctive brand marking, tag, or inscription appears on this item?",
            "Can you describe a specific accessory, pocket item, or interior detail associated with it?",
            "Are there any unique signs of wear, stickers, or custom details only the owner would know?"
        )
        while (questions.size < 3) {
            questions.add(genericPrompts[questions.size])
        }

        val rubricArr = json.optJSONArray("hiddenAnswerRubric")
        val rubric = if (rubricArr != null) {
            (0 until rubricArr.length())
                .map { rubricArr.optString(it).trim().take(200) }
                .filter { it.isNotEmpty() }
                .take(3)
        } else {
            emptyList()
        }

        return GeneratedVerificationChallenge(
            questions = questions.take(3),
            hiddenAnswerRubric = rubric
        )
    }

    suspend fun evaluateOwnershipAnswers(
        match: AiMatch,
        foundReport: ItemReport?,
        questions: List<String>,
        answers: List<String>,
        hiddenAnswerRubric: List<String> = emptyList()
    ): AiVerificationReview {
        val prompt = buildString {
            appendLine("You are FindMate AI's Verification Agent reviewing a claimant's ownership verification answers.")
            appendLine("Evaluate whether the claimant's answers are specific and consistent with the found item report and sealed reference key.")
            appendLine("IMPORTANT: In summaryNote, explain the verdict clearly WITHOUT revealing or leaking any hidden reference answers to the claimant.")
            appendLine("Found Item: ${match.foundItemName} at ${match.foundLocation}")
            if (foundReport != null) {
                appendLine("Found Description: ${foundReport.description}")
                if (foundReport.detectedBrandOrMarkings.isNotBlank()) {
                    appendLine("Found Brand/Markings: ${foundReport.detectedBrandOrMarkings}")
                }
                if (foundReport.visibleFeatures.isNotEmpty()) {
                    appendLine("Found Visible Features: ${foundReport.visibleFeatures.joinToString(", ")}")
                }
            }
            appendLine("Match Explanation: ${match.matchExplanation}")
            appendLine()
            appendLine("Questions, Sealed Reference Keys (DO NOT REVEAL), & Claimant Answers:")
            questions.forEachIndexed { idx, q ->
                val a = answers.getOrElse(idx) { "" }
                val sealed = hiddenAnswerRubric.getOrElse(idx) { "" }
                appendLine("${idx + 1}. Q: $q")
                if (sealed.isNotBlank()) {
                    appendLine("   Sealed Reference Key: $sealed")
                }
                appendLine("   Claimant Answer: $a")
            }
        }

        val rawJson = runWithFallback(primaryReviewModel, fallbackReviewModel) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Gemini returned an empty verification review.")
        }

        val json = JSONObject(rawJson)
        return AiVerificationReview(
            approved = json.optBoolean("approved", true),
            confidenceScore = json.optInt("confidenceScore", 85).coerceIn(0, 100),
            summaryNote = json.optString("summaryNote").trim().ifBlank {
                "Claimant responses align closely with the found item details."
            }
        )
    }
}
