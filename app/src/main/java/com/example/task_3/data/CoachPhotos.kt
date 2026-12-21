package com.example.task_3.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class CoachPhotos @Inject constructor(@param:ApplicationContext private val context: Context) {
    // Re-encode only pixels. Do not retain picker permissions, original EXIF or full-size photos.
    suspend fun importPhoto(uri: Uri): String =
        withContext(Dispatchers.IO) {
            require(uri.scheme == "content")
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            val bitmap =
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val size = info.size
                    val factor = 640.0 / maxOf(size.width, size.height)
                    if (factor < 1)
                        decoder.setTargetSize(
                            (size.width * factor).toInt().coerceAtLeast(1),
                            (size.height * factor).toInt().coerceAtLeast(1),
                        )
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            val name = newId() + ".jpg"
            val target = file(name)
            try {
                target.outputStream().use {
                    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
                }
                name
            } catch (error: Exception) {
                target.delete()
                throw error
            } finally {
                bitmap.recycle()
            }
        }

    fun file(name: String): File {
        require(name.matches(Regex("[a-f0-9-]{36}[.]jpg")))
        return File(context.filesDir, name)
    }

    suspend fun remove(name: String?) =
        withContext(Dispatchers.IO) { if (name != null) file(name).delete() }
}
