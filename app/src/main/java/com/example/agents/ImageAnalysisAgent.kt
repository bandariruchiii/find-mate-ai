package com.example.agents

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import com.example.data.FindMateAiService
import com.example.data.ImageStorageHelper
import com.example.data.ItemReport
import com.example.data.ItemVisionAnalysis
import com.example.data.ReportType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

private const val TAG = "ImageAnalysisAgent"

data class ImageAnalysisAgentResult(
    val analysis: ItemVisionAnalysis? = null,
    val extractedColor: String = "",
    val extractedBrand: String = "",
    val extractedFeatures: List<String> = emptyList(),
    val summary: String,
    val succeeded: Boolean = true,
    val errorMessage: String? = null
)

/**
 * Specialised Logical Agent #1: Image Analysis Agent.
 * Uses Gemini multimodal image understanding to extract item category, main colour,
 * readable brand/markings, distinctive visible features, and general description.
 */
class ImageAnalysisAgent(
    private val appContext: Context,
    private val aiService: FindMateAiService
) {
    val agentName: String = "Image Analysis Agent"

    suspend fun analyzeDraftPhoto(
        photoUri: Uri,
        reportType: ReportType
    ): Result<ItemVisionAnalysis> {
        var bitmap: Bitmap? = null
        return try {
            bitmap = ImageStorageHelper.loadBitmapFromUri(appContext, photoUri)
            if (bitmap == null) {
                return Result.failure(IllegalStateException("Unable to read the selected image. Please try another photo."))
            }
            val analysis = aiService.analyzeItemImage(bitmap, reportType)
            Result.success(analysis)
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                Log.e(TAG, "Image analysis timed out", e)
                Result.failure(e)
            } else {
                throw e
            }
        } catch (e: Exception) {
            Log.e(TAG, "Image analysis failed", e)
            Result.failure(e)
        } finally {
            bitmap?.recycle()
        }
    }

    /**
     * Runs as Stage 1 of the sequential Coordinator workflow when a new report is submitted.
     * If visual features were already extracted on the report, validates them; otherwise runs
     * live Gemini image analysis on the report's photo to enrich item features.
     */
    suspend fun executeForReport(
        report: ItemReport,
        hasUserUploadedPhoto: Boolean
    ): ImageAnalysisAgentResult {
        val alreadyHasFeatures = report.detectedColor.isNotBlank() ||
            report.detectedBrandOrMarkings.isNotBlank() ||
            report.visibleFeatures.isNotEmpty()

        if (alreadyHasFeatures) {
            val parts = buildList {
                add("Category: ${report.category}")
                if (report.detectedColor.isNotBlank()) add("Colour: ${report.detectedColor}")
                if (report.detectedBrandOrMarkings.isNotBlank()) add("Markings: ${report.detectedBrandOrMarkings}")
                if (report.visibleFeatures.isNotEmpty()) add("${report.visibleFeatures.size} visible features")
            }
            return ImageAnalysisAgentResult(
                extractedColor = report.detectedColor,
                extractedBrand = report.detectedBrandOrMarkings,
                extractedFeatures = report.visibleFeatures,
                summary = "Verified extracted visual traits (${parts.joinToString(" • ")}).",
                succeeded = true
            )
        }

        var bitmap: Bitmap? = null
        return try {
            bitmap = ImageStorageHelper.loadBitmapForAi(appContext, report.imageKey)
            if (bitmap == null) {
                return ImageAnalysisAgentResult(
                    summary = if (hasUserUploadedPhoto) {
                        "Photo could not be decoded; continuing with text description and category."
                    } else {
                        "No photo attached; indexed text description and category (${report.category})."
                    },
                    succeeded = true
                )
            }
            val analysis = aiService.analyzeItemImage(bitmap, report.parsedType)
            val parts = buildList {
                add("Category: ${analysis.category}")
                if (analysis.primaryColor.isNotBlank()) add("Colour: ${analysis.primaryColor}")
                if (analysis.brandOrMarkings.isNotBlank()) add("Markings: ${analysis.brandOrMarkings}")
                if (analysis.visibleFeatures.isNotEmpty()) add("${analysis.visibleFeatures.size} visible features")
            }
            ImageAnalysisAgentResult(
                analysis = analysis,
                extractedColor = analysis.primaryColor,
                extractedBrand = analysis.brandOrMarkings,
                extractedFeatures = analysis.visibleFeatures,
                summary = "Extracted features via Gemini Vision (${parts.joinToString(" • ")}).",
                succeeded = true
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Image Analysis Agent timed out during workflow", e)
            ImageAnalysisAgentResult(
                summary = "Gemini Vision timed out — workflow continuing with manual report details.",
                succeeded = false,
                errorMessage = "Image analysis timed out. Manual details were preserved."
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image Analysis Agent failed during workflow", e)
            ImageAnalysisAgentResult(
                summary = "Gemini Vision unavailable — workflow continuing with manual report details.",
                succeeded = false,
                errorMessage = e.localizedMessage ?: "Gemini Vision service could not be reached."
            )
        } finally {
            bitmap?.recycle()
        }
    }
}
