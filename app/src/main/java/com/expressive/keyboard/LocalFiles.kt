package com.expressive.keyboard

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.DocumentsContract
import android.util.AtomicFile
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream

internal enum class Document(val mime: String) {
    PHOTO("image/*"), OPEN("application/json"), SAVE("application/json");

    fun intent(): Intent {
        val create = this == SAVE
        return Intent(if (create) Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            if (create) putExtra(Intent.EXTRA_TITLE, "Expressive-Offline.json")
        }
    }
}

internal fun isLocalProvider(scheme: String?, authority: String?) =
    scheme == "content" && authority in setOf("com.android.externalstorage.documents",
        "com.android.providers.media.documents", "com.android.providers.downloads.documents")

internal fun InputStream.bounded(limit: Int): ByteArray {
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        require(n > 0 && result.size() + n <= limit)
        result.write(buffer, 0, n)
    }
    return result.toByteArray()
}

/** Called only from the settings Activity after a system document picker result. */
internal class LocalFiles(private val context: Context) {
    private val photo = AtomicFile(File(context.noBackupFilesDir, "background.jpg"))

    private fun checkDocument(uri: Uri) {
        require(isLocalProvider(uri.scheme, uri.authority))
        require(DocumentsContract.isDocumentUri(context, uri))
    }

    private fun read(uri: Uri, limit: Int): ByteArray {
        checkDocument(uri)
        return requireNotNull(context.contentResolver.openInputStream(uri)).use { it.bounded(limit) }
    }

    fun importTheme(uri: Uri) = ThemeFormat.decode(read(uri, ThemeFormat.LIMIT).toString(Charsets.UTF_8))

    fun exportTheme(uri: Uri, values: Map<Option, Int>) {
        checkDocument(uri)
        val bytes = ThemeFormat.encode(values).toByteArray()
        requireNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
    }

    fun loadBackground() = synchronized(lock) {
        if (!photo.baseFile.exists()) null
        else photo.openRead().use { BitmapFactory.decodeStream(it)?.asImageBitmap() }
    }

    fun removeBackground() = synchronized(lock) { photo.delete() }

    fun importBackground(uri: Uri) {
        val bytes = read(uri, 12 * 1024 * 1024)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        require(options.outMimeType in setOf("image/jpeg", "image/png", "image/webp"))
        require(options.outWidth in 1..12000 && options.outHeight in 1..12000)
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize.coerceAtLeast(1) > 2048) {
            options.inSampleSize = options.inSampleSize.coerceAtLeast(1) * 2
        }
        options.inJustDecodeBounds = false
        options.inPreferredConfig = Bitmap.Config.ARGB_8888
        val source = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options))
        val orientation = runCatching {
            bytes.inputStream().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
        }.getOrDefault(1)
        val transform = Matrix().apply {
            when (orientation) {
                3, 4 -> setRotate(180f)
                5, 6 -> setRotate(90f)
                7, 8 -> setRotate(270f)
            }
            if (orientation in listOf(2, 4, 5, 7)) postScale(-1f, 1f)
        }
        val bitmap = Bitmap.createBitmap(source, 0, 0, source.width, source.height, transform, true)
        try {
            synchronized(lock) {
                val stream = photo.startWrite()
                try {
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, stream))
                    photo.finishWrite(stream)
                } catch (failure: Throwable) {
                    photo.failWrite(stream)
                    throw failure
                }
            }
        } finally {
            if (bitmap !== source) bitmap.recycle()
            source.recycle()
        }
    }

    private companion object { val lock = Any() }
}
