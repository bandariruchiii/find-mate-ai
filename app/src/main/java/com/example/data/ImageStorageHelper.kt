package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import androidx.annotation.DrawableRes
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

sealed interface ImageValidationResult {
    data class Valid(val displayName: String, val mimeType: String) : ImageValidationResult
    data class Invalid(val errorMessage: String) : ImageValidationResult
}

object ImageStorageHelper {
    private const val TAG = "ImageStorageHelper"
    private const val MAX_IMAGE_BYTES = 20L * 1024L * 1024L // 20 MB

    /**
     * MIME types passed to the native Android file picker (Storage Access Framework).
     * Covers JPG, JPEG, PNG, and WEBP across Android phones, tablets, and ChromeOS laptops.
     */
    val SUPPORTED_IMAGE_MIME_TYPES: Array<String> = arrayOf(
        "image/jpeg",
        "image/jpg",
        "image/png",
        "image/webp"
    )

    private val SUPPORTED_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

    const val SAMPLE_BACKPACK = "sample_backpack"
    const val SAMPLE_HEADPHONES = "sample_headphones"
    const val SAMPLE_WALLET = "sample_wallet"
    const val SAMPLE_KEYS = "sample_keys"

    @DrawableRes
    fun sampleDrawableForKey(imageKey: String): Int? = when (imageKey) {
        SAMPLE_BACKPACK -> R.drawable.img_item_backpack_1796885693924
        SAMPLE_HEADPHONES -> R.drawable.img_item_headphones_1796885692494
        SAMPLE_WALLET -> R.drawable.img_item_wallet_1796885695415
        SAMPLE_KEYS -> R.drawable.img_item_keys_1796885694845
        else -> null
    }

    fun defaultSampleKeyForCategory(category: String): String = when (category) {
        "Bags" -> SAMPLE_BACKPACK
        "Electronics" -> SAMPLE_HEADPHONES
        "Wallets & IDs", "Documents" -> SAMPLE_WALLET
        "Keys", "Accessories" -> SAMPLE_KEYS
        else -> SAMPLE_BACKPACK
    }

    /**
     * Validates a file selected via the native file picker:
     * ensures the file is readable, non-empty, <= 20 MB, in JPG/JPEG/PNG/WEBP format,
     * and decodes as a valid image.
     */
    suspend fun validateSelectedImage(context: Context, uri: Uri): ImageValidationResult =
        withContext(Dispatchers.IO) {
            try {
                val displayName = readDisplayName(context, uri) ?: "Selected Photo"
                val detectedMime = context.contentResolver.getType(uri)?.lowercase(Locale.US)
                val extension = displayName.substringAfterLast('.', "").lowercase(Locale.US)

                val mimeSupported = detectedMime != null && detectedMime in SUPPORTED_IMAGE_MIME_TYPES
                val extSupported = extension in SUPPORTED_EXTENSIONS

                if (detectedMime != null && !mimeSupported && !extSupported) {
                    return@withContext ImageValidationResult.Invalid(
                        "Unsupported file format. Please select a JPG, JPEG, PNG, or WEBP image."
                    )
                }
                if (detectedMime == null && extension.isNotBlank() && !extSupported) {
                    return@withContext ImageValidationResult.Invalid(
                        "Unsupported file format (.$extension). Please select a JPG, JPEG, PNG, or WEBP image."
                    )
                }

                // Check file size if available
                val fileSize = readFileSize(context, uri)
                if (fileSize != null && fileSize == 0L) {
                    return@withContext ImageValidationResult.Invalid(
                        "The selected file is empty. Please choose another image."
                    )
                }
                if (fileSize != null && fileSize > MAX_IMAGE_BYTES) {
                    return@withContext ImageValidationResult.Invalid(
                        "Image is too large (max 20 MB). Please choose a smaller JPG, PNG, or WEBP photo."
                    )
                }

                // Verify the stream actually contains decodable image bounds
                val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                val opened = if (uri.scheme == "file") {
                    val path = uri.path
                    if (path != null && File(path).canRead()) {
                        BitmapFactory.decodeFile(path, boundsOptions)
                        true
                    } else {
                        false
                    }
                } else {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, boundsOptions)
                        true
                    } ?: false
                }

                if (!opened || boundsOptions.outWidth <= 0 || boundsOptions.outHeight <= 0) {
                    return@withContext ImageValidationResult.Invalid(
                        "Unable to open this image file. It may be corrupted or unsupported—please choose another JPG, PNG, or WEBP photo."
                    )
                }

                val decodedMime = boundsOptions.outMimeType?.lowercase(Locale.US)
                if (decodedMime != null && decodedMime !in SUPPORTED_IMAGE_MIME_TYPES) {
                    return@withContext ImageValidationResult.Invalid(
                        "Unsupported image format ($decodedMime). Please select a JPG, JPEG, PNG, or WEBP image."
                    )
                }

                ImageValidationResult.Valid(
                    displayName = displayName,
                    mimeType = decodedMime ?: detectedMime ?: "image/jpeg"
                )
            } catch (e: SecurityException) {
                Log.e(TAG, "Permission error reading selected image: $uri", e)
                ImageValidationResult.Invalid(
                    "Could not access the selected file. Please pick an image from your device storage or Downloads."
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to validate selected image: $uri", e)
                ImageValidationResult.Invalid(
                    "Failed to upload the selected photo. Please try choosing another JPG, PNG, or WEBP file."
                )
            }
        }

    fun readDisplayName(context: Context, uri: Uri): String? {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).name }
        }
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/')
        } catch (_: Exception) {
            uri.lastPathSegment?.substringAfterLast('/')
        }
    }

    private fun readFileSize(context: Context, uri: Uri): Long? {
        if (uri.scheme == "file") {
            return uri.path?.let { File(it).takeIf(File::exists)?.length() }
        }
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (idx >= 0 && cursor.moveToFirst() && !cursor.isNull(idx)) cursor.getLong(idx) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Creates a private cache file for a newly captured camera photo (no storage permission needed).
     */
    fun createTempCameraFile(context: Context): File {
        val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
        return File(dir, "capture_${UUID.randomUUID()}.jpg")
    }

    /**
     * Safely deletes a temporary captured photo file if it lives inside our app cache directory.
     */
    fun deleteTempCaptureUri(context: Context, uri: Uri?) {
        if (uri == null || uri.scheme != "file") return
        val path = uri.path ?: return
        val file = File(path)
        val cacheRoot = File(context.cacheDir, "camera_captures").canonicalPath
        try {
            if (file.canonicalPath.startsWith(cacheRoot) && file.exists()) {
                file.delete()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete temp camera capture: $uri", e)
        }
    }

    /**
     * Copies a photo selected via Photo Picker or captured via Camera into internal storage
     * as an upright compact JPEG so it persists across restarts without storage permissions.
     */
    suspend fun persistPickedPhoto(context: Context, sourceUri: Uri): String? =
        withContext(Dispatchers.IO) {
            try {
                val original = decodeOrientedBitmap(context, sourceUri) ?: return@withContext null
                val scaled = scaleDownBitmap(original, maxDimension = 960)
                val dir = File(context.filesDir, "item_photos").apply { mkdirs() }
                val outFile = File(dir, "item_${UUID.randomUUID()}.jpg")
                FileOutputStream(outFile).use { stream ->
                    scaled.compress(Bitmap.CompressFormat.JPEG, 82, stream)
                }
                if (scaled !== original) {
                    original.recycle()
                }
                scaled.recycle()
                outFile.toURI().toString()
            } catch (e: Exception) {
                Log.e(TAG, "Failed to persist picked photo", e)
                null
            }
        }

    /**
     * Loads a compact upright Bitmap (<= 512px) directly from a picked or captured URI for Gemini analysis.
     */
    suspend fun loadBitmapFromUri(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val raw = decodeOrientedBitmap(context, uri) ?: return@withContext null
                val scaled = scaleDownBitmap(raw, maxDimension = 512)
                if (scaled !== raw) raw.recycle()
                scaled
            } catch (e: Exception) {
                Log.w(TAG, "Unable to decode URI for AI: $uri", e)
                null
            }
        }

    /**
     * Loads a compact Bitmap (<= 512px) for optional multimodal Gemini visual comparison.
     */
    suspend fun loadBitmapForAi(context: Context, imageKey: String): Bitmap? =
        withContext(Dispatchers.IO) {
            try {
                val sampleRes = sampleDrawableForKey(imageKey)
                val rawBitmap = if (sampleRes != null) {
                    BitmapFactory.decodeResource(context.resources, sampleRes)
                } else if (imageKey.startsWith("file:")) {
                    val file = File(Uri.parse(imageKey).path ?: return@withContext null)
                    if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
                } else {
                    null
                } ?: return@withContext null

                val scaled = scaleDownBitmap(rawBitmap, maxDimension = 512)
                if (scaled !== rawBitmap) {
                    rawBitmap.recycle()
                }
                scaled
            } catch (e: Exception) {
                Log.w(TAG, "Unable to decode bitmap for AI: $imageKey", e)
                null
            }
        }

    private fun decodeOrientedBitmap(context: Context, uri: Uri): Bitmap? {
        val raw = if (uri.scheme == "file") {
            val path = uri.path ?: return null
            BitmapFactory.decodeFile(path)
        } else {
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        } ?: return null

        val rotationDegrees = readExifRotationDegrees(context, uri)
        if (rotationDegrees == 0) return raw

        val matrix = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        if (rotated !== raw) raw.recycle()
        return rotated
    }

    private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
        return try {
            val exif = if (uri.scheme == "file") {
                val path = uri.path ?: return 0
                ExifInterface(path)
            } else {
                context.contentResolver.openInputStream(uri)?.use { ExifInterface(it) } ?: return 0
            }
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun scaleDownBitmap(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDimension && height <= maxDimension) return bitmap
        val ratio = width.toFloat() / height.toFloat()
        val targetW: Int
        val targetH: Int
        if (width >= height) {
            targetW = maxDimension
            targetH = (maxDimension / ratio).toInt().coerceAtLeast(1)
        } else {
            targetH = maxDimension
            targetW = (maxDimension * ratio).toInt().coerceAtLeast(1)
        }
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
