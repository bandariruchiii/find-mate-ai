package com.example

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import com.example.data.ImageStorageHelper
import com.example.data.ImageValidationResult
import com.example.data.ReportType
import com.example.ui.VisionUiState
import com.example.ui.screens.ReportItemScreen
import com.example.ui.theme.FindMateTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UploadPhotoFlowTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private fun createTempImageFile(name: String, format: Bitmap.CompressFormat): File {
        val dir = File(context.cacheDir, "test_uploads").apply { mkdirs() }
        val file = File(dir, name)
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(20, 45, 110))
        }
        FileOutputStream(file).use { out ->
            bitmap.compress(format, 90, out)
        }
        bitmap.recycle()
        return file
    }

    @Test
    fun `validateSelectedImage accepts jpg, jpeg, png, and webp and loads bitmap for Gemini`() = runBlocking {
        val jpgFile = createTempImageFile("backpack.jpg", Bitmap.CompressFormat.JPEG)
        val jpegFile = createTempImageFile("wallet.jpeg", Bitmap.CompressFormat.JPEG)
        val pngFile = createTempImageFile("headphones.png", Bitmap.CompressFormat.PNG)
        val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val webpFile = createTempImageFile("keys.webp", webpFormat)

        listOf(jpgFile, jpegFile, pngFile, webpFile).forEach { file ->
            val uri = Uri.fromFile(file)
            val validation = ImageStorageHelper.validateSelectedImage(context, uri)
            assertTrue("Expected valid for ${file.name}, got $validation", validation is ImageValidationResult.Valid)

            val bitmapForGemini = ImageStorageHelper.loadBitmapFromUri(context, uri)
            assertNotNull("Expected decodable bitmap for ${file.name}", bitmapForGemini)
            bitmapForGemini?.recycle()
        }
    }

    @Test
    fun `validateSelectedImage rejects unsupported and empty files with helpful error`() = runBlocking {
        val dir = File(context.cacheDir, "test_uploads").apply { mkdirs() }
        val pdfFile = File(dir, "receipt.pdf").apply { writeText("%PDF-1.4 sample") }
        val emptyJpg = File(dir, "empty.jpg").apply { writeBytes(ByteArray(0)) }

        val pdfResult = ImageStorageHelper.validateSelectedImage(context, Uri.fromFile(pdfFile))
        assertTrue(pdfResult is ImageValidationResult.Invalid)
        assertTrue((pdfResult as ImageValidationResult.Invalid).errorMessage.contains("JPG"))

        val emptyResult = ImageStorageHelper.validateSelectedImage(context, Uri.fromFile(emptyJpg))
        assertTrue(emptyResult is ImageValidationResult.Invalid)
        assertTrue((emptyResult as ImageValidationResult.Invalid).errorMessage.contains("empty", ignoreCase = true))
    }

    @Test
    fun `complete upload photo UI flow opens native file picker, previews, changes, removes, and hands off to Gemini`() {
        val firstPhoto = createTempImageFile("lost_backpack.png", Bitmap.CompressFormat.PNG)
        val secondPhoto = createTempImageFile("found_wallet.jpg", Bitmap.CompressFormat.JPEG)
        val invalidFile = File(context.cacheDir, "test_uploads/notes.txt").apply {
            parentFile?.mkdirs()
            writeText("not an image")
        }

        val uriQueue = ArrayDeque<Uri>(
            listOf(Uri.fromFile(firstPhoto), Uri.fromFile(secondPhoto), Uri.fromFile(invalidFile))
        )
        val launchedIntents = mutableListOf<Intent>()
        val analyzedUris = mutableListOf<Uri>()
        var visionClearedCount = 0

        val fakeRegistryOwner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(
                    requestCode: Int,
                    contract: ActivityResultContract<I, O>,
                    input: I,
                    options: ActivityOptionsCompat?
                ) {
                    val intent = contract.createIntent(context, input)
                    launchedIntents.add(intent)
                    val nextUri = uriQueue.removeFirstOrNull()
                    @Suppress("UNCHECKED_CAST")
                    dispatchResult(requestCode, nextUri as O)
                }
            }
        }

        composeTestRule.setContent {
            FindMateTheme {
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides fakeRegistryOwner) {
                    ReportItemScreen(
                        reportType = ReportType.LOST,
                        isSubmitting = false,
                        busyMessage = null,
                        visionState = VisionUiState.Idle,
                        onAnalyzePhoto = { analyzedUris.add(it) },
                        onClearVision = { visionClearedCount++ },
                        onBack = {},
                        onSwitchMode = {},
                        onSubmit = { _, _, _, _, _, _, _, _, _ -> }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()

        // 1. Both Upload Photo and Take Photo buttons are displayed
        composeTestRule.onNodeWithTag("upload_image_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("take_photo_button").assertIsDisplayed()

        // 2. Click Upload Photo -> opens native ACTION_OPEN_DOCUMENT file picker with JPG/JPEG/PNG/WEBP
        composeTestRule.onNodeWithTag("upload_image_button").performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) { analyzedUris.size == 1 }
        composeTestRule.waitForIdle()

        assertEquals(1, launchedIntents.size)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, launchedIntents.first().action)
        val mimeTypes = launchedIntents.first().getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toSet().orEmpty()
        assertTrue(mimeTypes.containsAll(setOf("image/jpeg", "image/png", "image/webp")))

        // 3. Preview, Change Photo, Remove Photo, and Take Photo are displayed; Gemini received the URI
        composeTestRule.onNodeWithTag("selected_photo_preview").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("lost_backpack.png").assertIsDisplayed()
        composeTestRule.onNodeWithTag("change_photo_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("remove_photo_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("take_photo_button").performScrollTo().assertIsDisplayed()
        assertEquals(Uri.fromFile(firstPhoto), analyzedUris[0])

        // 4. Click Change Photo -> selects second JPG image and passes it to Gemini
        composeTestRule.onNodeWithTag("change_photo_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) { analyzedUris.size == 2 }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("found_wallet.jpg").performScrollTo().assertIsDisplayed()
        assertEquals(Uri.fromFile(secondPhoto), analyzedUris[1])

        // 5. Click Remove Photo -> clears preview, clears Gemini vision, restores Upload Photo button
        composeTestRule.onNodeWithTag("remove_photo_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, visionClearedCount)
        composeTestRule.onNodeWithTag("upload_image_button").performScrollTo().assertIsDisplayed()

        // 6. Selecting an invalid file shows helpful error banner and does NOT invoke Gemini
        composeTestRule.onNodeWithTag("upload_image_button").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 3_000L) {
            composeTestRule.onAllNodes(androidx.compose.ui.test.hasTestTag("photo_upload_error_banner"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("photo_upload_error_banner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("retry_upload_photo_button").performScrollTo().assertIsDisplayed()
        assertEquals(2, analyzedUris.size)
    }
}
