package com.oilfield.fibertrace.data.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.oilfield.fibertrace.domain.GeoMath
import com.oilfield.fibertrace.domain.LatLng
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID

object ShareHelper {

    private fun authority(context: Context): String = "${context.packageName}.fileprovider"

    fun uriForFile(context: Context, file: File): Uri =
        FileProvider.getUriForFile(context, authority(context), file)

    fun writeExportFile(context: Context, fileName: String, content: String): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(content, Charsets.UTF_8)
        return file
    }

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = uriForFile(context, file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun shareText(context: Context, text: String, chooserTitle: String = "مشاركة") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun copyToClipboard(context: Context, label: String, text: String, toastMessage: String = "تم النسخ") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, toastMessage, Toast.LENGTH_SHORT).show()
    }

    fun openInExternalMap(context: Context, point: LatLng, label: String) {
        val encodedLabel = Uri.encode(label)
        val uri = Uri.parse(
            String.format(
                Locale.US,
                "geo:%.6f,%.6f?q=%.6f,%.6f(%s)",
                point.latitude,
                point.longitude,
                point.latitude,
                point.longitude,
                encodedLabel
            )
        )
        val intent = Intent(Intent.ACTION_VIEW, uri)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            copyToClipboard(
                context,
                "GPS",
                GeoMath.formatLatLng(point),
                "لا يوجد تطبيق خرائط مثبت — تم نسخ الإحداثيات"
            )
        }
    }

    fun createCameraTempUri(context: Context): Pair<File, Uri> {
        val dir = File(context.cacheDir, "camera_tmp").apply { mkdirs() }
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        return file to uriForFile(context, file)
    }

    /**
     * Copies and compresses an image from a content URI into internal app storage.
     */
    fun savePhotoFromUri(context: Context, sourceUri: Uri, folderName: String = "fault_photos"): String? {
        return try {
            val dir = File(context.filesDir, folderName).apply { mkdirs() }
            val destFile = File(dir, "${UUID.randomUUID()}.jpg")

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, boundsOpts)
            }
            val maxDim = 1600
            var sample = 1
            while (boundsOpts.outWidth / sample > maxDim || boundsOpts.outHeight / sample > maxDim) {
                sample *= 2
            }

            val bitmap = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply { inSampleSize = sample })
            } ?: return null

            FileOutputStream(destFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 82, fos)
            }
            bitmap.recycle()
            destFile.absolutePath
        } catch (_: Exception) {
            null
        }
    }

    fun saveCameraFile(context: Context, tempFile: File, folderName: String = "fault_photos"): String? {
        val saved = savePhotoFromUri(context, Uri.fromFile(tempFile), folderName)
        runCatching { tempFile.delete() }
        return saved
    }
}
