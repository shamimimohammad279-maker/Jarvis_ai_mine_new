package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.AttachedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

object FileAttachmentHelper {
    private const val MAX_INLINE_BYTES = 18 * 1024 * 1024 // Stay safely under Gemini 20MB limit
    private const val MAX_TEXT_CHARS = 80_000
    private const val MAX_IMAGE_DIM = 1440

    private val TEXT_EXTENSIONS = setOf(
        "txt", "md", "csv", "tsv", "json", "xml", "html", "htm", "css",
        "js", "ts", "jsx", "tsx", "kt", "java", "py", "cpp", "c", "h",
        "rs", "go", "sh", "sql", "yaml", "yml", "toml", "ini", "gradle", "log"
    )

    suspend fun loadFromUri(context: Context, uri: Uri): Result<AttachedFile> = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            var displayName = "attachment"
            var reportedSize = -1L
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                            displayName = cursor.getString(nameIdx)
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

            val mimeType = resolver.getType(uri) ?: guessMime(displayName)
            if (reportedSize > MAX_INLINE_BYTES) {
                return@withContext Result.failure(
                    IllegalArgumentException("حجم فایل بیش از ۱۸ مگابایت است. لطفاً فایل کوچک‌تری انتخاب کنید.")
                )
            }

            val bytes = resolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("خواندن فایل امکان‌پذیر نبود."))

            if (bytes.size > MAX_INLINE_BYTES) {
                return@withContext Result.failure(
                    IllegalArgumentException("حجم فایل بیش از ۱۸ مگابایت است.")
                )
            }

            val ext = displayName.substringAfterLast('.', "").lowercase()
            when {
                mimeType.startsWith("image/") -> {
                    val bitmap = decodeScaledBitmap(bytes, MAX_IMAGE_DIM)
                        ?: return@withContext Result.failure(IllegalStateException("فرمت تصویر پشتیبانی نمی‌شود."))
                    val compressed = ByteArrayOutputStream().use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                        out.toByteArray()
                    }
                    Result.success(
                        AttachedFile(
                            name = displayName,
                            mimeType = "image/jpeg",
                            sizeBytes = compressed.size.toLong(),
                            rawBytes = compressed,
                            previewBitmap = bitmap
                        )
                    )
                }

                mimeType.startsWith("text/") ||
                    mimeType == "application/json" ||
                    mimeType == "application/xml" ||
                    ext in TEXT_EXTENSIONS -> {
                    val text = bytes.toString(Charsets.UTF_8).take(MAX_TEXT_CHARS)
                    Result.success(
                        AttachedFile(
                            name = displayName,
                            mimeType = if (mimeType.isBlank()) "text/plain" else mimeType,
                            sizeBytes = bytes.size.toLong(),
                            rawBytes = bytes,
                            textContent = text
                        )
                    )
                }

                else -> {
                    // PDF, audio, or other binary documents sent as inlineData to Gemini multimodal
                    Result.success(
                        AttachedFile(
                            name = displayName,
                            mimeType = mimeType,
                            sizeBytes = bytes.size.toLong(),
                            rawBytes = bytes
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun fromBitmap(bitmap: Bitmap, name: String = "screen_capture.jpg"): AttachedFile {
        val scaled = scaleBitmap(bitmap, MAX_IMAGE_DIM)
        val compressed = ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
            out.toByteArray()
        }
        return AttachedFile(
            name = name,
            mimeType = "image/jpeg",
            sizeBytes = compressed.size.toLong(),
            rawBytes = compressed,
            previewBitmap = scaled
        )
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        return scaleBitmap(raw, maxDim)
    }

    private fun scaleBitmap(src: Bitmap, maxDim: Int): Bitmap {
        val longest = max(src.width, src.height)
        if (longest <= maxDim) return src
        val ratio = maxDim.toFloat() / longest.toFloat()
        val w = (src.width * ratio).toInt().coerceAtLeast(1)
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "m4a", "mp4" -> "audio/mp4"
        "json" -> "application/json"
        "csv" -> "text/csv"
        "md" -> "text/markdown"
        else -> "application/octet-stream"
    }
}
