package com.example.data.local

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class SavedChatImage(
    val filePath: String,
    val mimeType: String
)

class ChatImageManager(private val context: Context) {

    private val imageDir: File
        get() = File(context.filesDir, "chat_images").apply {
            if (!exists()) mkdirs()
        }

    /**
     * Persists a downscaled JPEG copy of a Photo Picker URI into internal storage
     * so chat history thumbnails and Vision API calls remain reliable after restart.
     */
    suspend fun persistPickedImage(uri: Uri): SavedChatImage? = withContext(Dispatchers.IO) {
        try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }

            val maxDimension = 1536
            var sampleSize = 1
            val longestEdge = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (longestEdge > maxDimension) {
                while ((longestEdge / sampleSize) > maxDimension) {
                    sampleSize *= 2
                }
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@withContext null

            val outFile = File(imageDir, "att_${UUID.randomUUID()}.jpg")
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            bitmap.recycle()

            SavedChatImage(
                filePath = outFile.absolutePath,
                mimeType = "image/jpeg"
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Decodes a Base64 image returned by gemini-nano-banana-3 and saves it locally.
     */
    suspend fun saveGeneratedBase64Image(
        base64Data: String,
        mimeType: String
    ): SavedChatImage? = withContext(Dispatchers.IO) {
        try {
            val cleanBase64 = base64Data.substringAfter("base64,", base64Data).trim()
            val bytes = Base64.decode(cleanBase64, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null

            val ext = when {
                mimeType.contains("png", ignoreCase = true) -> "png"
                mimeType.contains("webp", ignoreCase = true) -> "webp"
                else -> "jpg"
            }
            val outFile = File(imageDir, "gen_${UUID.randomUUID()}.$ext")
            FileOutputStream(outFile).use { fos ->
                fos.write(bytes)
            }

            SavedChatImage(
                filePath = outFile.absolutePath,
                mimeType = mimeType.ifBlank { "image/png" }
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads a persisted chat image file as Base64 for Gemini Vision inline_data.
     */
    fun readImageAsBase64(filePath: String): String? {
        return try {
            val file = File(filePath)
            if (!file.exists()) return null
            val bytes = file.readBytes()
            if (bytes.isEmpty()) return null
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Saves a generated chat image to the user's Pictures/NexusAI gallery
     * without requiring legacy storage permissions.
     */
    suspend fun downloadToGallery(
        filePath: String,
        mimeType: String?
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val srcFile = File(filePath)
            if (!srcFile.exists()) {
                return@withContext Result.failure(IllegalStateException("Image file no longer exists"))
            }

            val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "image/png"
            val ext = when {
                resolvedMime.contains("png", ignoreCase = true) -> "png"
                resolvedMime.contains("webp", ignoreCase = true) -> "webp"
                else -> "jpg"
            }
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val displayName = "MAXA_AI_$timestamp.$ext"

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                    put(MediaStore.Images.Media.MIME_TYPE, resolvedMime)
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/MAXA_AI"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }

                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@withContext Result.failure(IllegalStateException("Unable to create gallery entry"))

                resolver.openOutputStream(uri)?.use { out ->
                    srcFile.inputStream().use { input -> input.copyTo(out) }
                } ?: return@withContext Result.failure(IllegalStateException("Unable to write gallery image"))

                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                Result.success("Saved to Pictures/MAXA_AI/$displayName")
            } else {
                val picturesDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES)
                    ?: context.filesDir
                val targetDir = File(picturesDir, "MAXA_AI").apply { if (!exists()) mkdirs() }
                val destFile = File(targetDir, displayName)
                srcFile.copyTo(destFile, overwrite = true)
                Result.success("Saved to ${destFile.name}")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
