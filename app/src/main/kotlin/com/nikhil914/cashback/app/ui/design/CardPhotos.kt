package com.nikhil914.cashback.app.ui.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

/**
 * Card photos live in no-backup app storage, one JPEG per card id, cropped to the card ratio.
 * [version] changes on every save or delete so chips reload.
 */
object CardPhotos {
    private const val RATIO = 1.586f
    private const val MAX_WIDTH = 1000
    val version = MutableStateFlow(0)
    private val cache = HashMap<String, ImageBitmap>()

    private fun dir(context: Context) = File(context.noBackupFilesDir, "card_photos").apply { mkdirs() }
    fun file(context: Context, id: Long) = File(dir(context), "$id.jpg")
    fun has(context: Context, id: Long) = id != 0L && file(context, id).exists()

    suspend fun save(context: Context, id: Long, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching { decode(context, uri) }.map { saveBitmap(context, id, it) }.getOrDefault(false)
    }

    /** Saves an already decoded photo, such as a scan with the card number covered. */
    suspend fun saveBitmap(context: Context, id: Long, src: Bitmap): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val cropped = cropToCard(src)
            val scaled = if (cropped.width > MAX_WIDTH) {
                Bitmap.createScaledBitmap(cropped, MAX_WIDTH, (MAX_WIDTH / RATIO).roundToInt(), true)
            } else cropped
            val tmp = File(dir(context), "$id.tmp")
            tmp.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            tmp.renameTo(file(context, id))
        }.getOrDefault(false).also { synchronized(cache) { cache.clear() }; version.value++ }
    }

    fun delete(context: Context, id: Long) {
        file(context, id).delete()
        synchronized(cache) { cache.clear() }
        version.value++
    }

    suspend fun load(context: Context, id: Long): ImageBitmap? = withContext(Dispatchers.IO) {
        val f = file(context, id)
        if (!f.exists()) return@withContext null
        val key = "$id:${f.lastModified()}"
        synchronized(cache) { cache[key] }?.let { return@withContext it }
        BitmapFactory.decodeFile(f.path)?.asImageBitmap()?.also { synchronized(cache) { cache[key] = it } }
    }

    fun decode(context: Context, uri: Uri): Bitmap =
        if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                if (w > MAX_WIDTH * 2) d.setTargetSampleSize(w / (MAX_WIDTH * 2))
            }
        } else {
            context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
                ?: error("Unreadable image")
        }

    /** Centre crop to the card ratio; portrait photos are turned to landscape first. */
    private fun cropToCard(src: Bitmap): Bitmap {
        val b = if (src.height > src.width) {
            val m = android.graphics.Matrix().apply { postRotate(-90f) }
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        } else src
        val target = b.width / b.height.toFloat()
        return if (target > RATIO) {
            val w = (b.height * RATIO).roundToInt()
            Bitmap.createBitmap(b, (b.width - w) / 2, 0, w, b.height)
        } else {
            val h = (b.width / RATIO).roundToInt()
            Bitmap.createBitmap(b, 0, (b.height - h) / 2, b.width, h)
        }
    }
}

@Composable
fun rememberCardPhoto(id: Long): ImageBitmap? {
    if (id == 0L) return null
    val context = LocalContext.current
    val v by CardPhotos.version.collectAsState()
    var image by remember(id) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(id, v) { image = CardPhotos.load(context, id) }
    return image
}
