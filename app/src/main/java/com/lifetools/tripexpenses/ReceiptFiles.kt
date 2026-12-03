package com.lifetools.tripexpenses

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.TimeUnit

class ReceiptCameraProvider : FileProvider()

// Room stores only the attachment ID. Camera output, editor drafts, and saved receipts have
// separate directories so the camera can access only its own output file.
internal class ReceiptFiles(private val context: Context) {
    private val camera = File(context.filesDir, "receipt-camera")
    private val drafts = File(context.filesDir, "receipt-drafts")
    private val saved = File(context.filesDir, "receipts")

    fun cameraUri(id: String): Uri {
        camera.mkdirs()
        return FileProvider.getUriForFile(context, "${context.packageName}.receipt-camera", File(camera, "$id.jpg"))
    }

    fun finishCamera(id: String, accepted: Boolean): String? {
        val capture = File(camera, "$id.jpg")
        return try {
            if (!accepted) null else importDraft { capture.inputStream() }
        } finally {
            capture.delete()
        }
    }

    fun importPhoto(uri: Uri): String =
        importDraft { context.contentResolver.openInputStream(uri) ?: throw IOException("Photo unavailable") }

    private fun importDraft(open: () -> InputStream): String {
        drafts.mkdirs()
        pruneOldDrafts()
        val id = UUID.randomUUID().toString()
        val file = File(drafts, id)
        try {
            open().use { input ->
                file.outputStream().use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_BYTES) throw IOException("Photo is too large")
                        output.write(buffer, 0, count)
                    }
                }
            }
            // Decode a small sample to catch unsupported or corrupt images before enabling Save.
            val sample = decode(file, 64) ?: throw IOException("Couldn't read photo")
            sample.recycle()
            return id
        } catch (error: Exception) {
            file.delete()
            throw error
        }
    }

    fun preview(id: String, maxEdge: Int): Bitmap? {
        val draft = File(drafts, id)
        return decode(if (draft.isFile) draft else File(saved, id), maxEdge)
    }

    fun discardDraft(id: String) { File(drafts, id).delete() }

    fun publish(id: String) {
        saved.mkdirs()
        val destination = File(saved, id)
        try {
            File(drafts, id).copyTo(destination, overwrite = true)
        } catch (error: Exception) {
            destination.delete()
            throw error
        }
    }

    fun removeSaved(id: String) { File(saved, id).delete() }

    fun prune(referenced: Set<String>) {
        saved.listFiles()?.filter { it.name !in referenced }?.forEach { it.delete() }
        pruneOldDrafts()
    }

    private fun pruneOldDrafts() {
        // Keep recent drafts available across activity recreation or process death.
        val cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(2)
        for (directory in listOf(drafts, camera)) {
            directory.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
        }
    }

    private fun decode(file: File, maxEdge: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                val edge = maxOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize((edge - 1) / maxEdge + 1)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val edge = maxOf(bounds.outWidth, bounds.outHeight)
        if (edge <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = Integer.highestOneBit(maxOf(1, edge / maxEdge))
        }
        val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null
        val orientation = runCatching {
            ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.setRotate(90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.setRotate(-90f); matrix.postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
        }
        if (matrix.isIdentity) return bitmap
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also { bitmap.recycle() }
    }

    companion object {
        private const val MAX_BYTES = 24 * 1024 * 1024
    }
}
