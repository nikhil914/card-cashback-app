package com.nikhil914.cashback.app.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import androidx.core.content.FileProvider
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.nikhil914.cashback.app.ui.design.CardPhotos
import com.nikhil914.cashback.engine.model.CatalogCard
import com.nikhil914.cashback.parser.CardScan
import com.nikhil914.cashback.parser.CardScanResult
import com.nikhil914.cashback.parser.ScanCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Reads a photo of the front of a card on the phone with ML Kit text recognition.
 * The photo handed back has the card number covered except its last four digits.
 */
object CardScanner {
    data class Outcome(val photo: Bitmap, val result: CardScanResult)

    /** A file the camera app writes the photo to. Deleted after each scan. */
    fun cameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "scan").apply { mkdirs() }
        val file = File(dir, "card.jpg").apply { delete() }
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }

    fun clearCameraFile(context: Context) {
        File(context.cacheDir, "scan").listFiles()?.forEach { it.delete() }
    }

    suspend fun scan(context: Context, uri: Uri, catalog: List<CatalogCard>): Outcome? = withContext(Dispatchers.Default) {
        val src = runCatching { CardPhotos.decode(context, uri) }.getOrNull()
        clearCameraFile(context)
        src ?: return@withContext null
        val candidates = catalog.map { ScanCandidate(it.id, it.bank, it.name) }
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            var best: Triple<Bitmap, Text, CardScanResult>? = null
            // Upright first; turn the photo only when it reads poorly, since each pass costs time.
            for (angle in listOf(0f, 180f, 90f, 270f)) {
                val bmp = if (angle == 0f) src else rotate(src, angle)
                val text = recognizer.process(InputImage.fromBitmap(bmp, 0)).await()
                val result = CardScan.read(lines(text), candidates)
                if (best == null || score(result) > score(best.third)) best = Triple(bmp, text, result)
                if (result.best != null && result.last4 != null) break
                if (angle == 0f && result.best != null) break
            }
            val (bmp, text, result) = best ?: return@withContext null
            Outcome(coverNumber(bmp, text), result)
        } catch (e: Exception) {
            null
        } finally {
            recognizer.close()
        }
    }

    private fun score(r: CardScanResult): Int =
        (if (r.best != null) 10 else 0) + (if (r.last4 != null) 5 else 0) + (if (r.bank != null) 2 else 0) + (r.matches.firstOrNull()?.score ?: 0)

    private fun lines(text: Text): List<String> = text.textBlocks.flatMap { b -> b.lines.map { it.text } }

    private fun rotate(src: Bitmap, angle: Float): Bitmap =
        Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postRotate(angle) }, true)

    /** Paints over every group of the card number but the last, on a copy of [src]. */
    private fun coverNumber(src: Bitmap, text: Text): Bitmap {
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2A2A2E.toInt() }
        for (line in text.textBlocks.flatMap { it.lines }) {
            val fixed = CardScan.fixDigits(line.text)
            if (fixed.count(Char::isDigit) < 8) continue
            val groups = line.elements.filter { e -> CardScan.fixDigits(e.text).any(Char::isDigit) }
            groups.dropLast(1).forEach { e ->
                e.boundingBox?.let { r ->
                    val pad = r.height() * 0.2f
                    canvas.drawRoundRect(RectF(r.left - pad, r.top - pad, r.right + pad, r.bottom + pad), pad, pad, paint)
                }
            }
            // One run of digits with no spaces: keep only its last quarter visible.
            if (groups.size == 1) groups[0].boundingBox?.let { r ->
                val pad = r.height() * 0.2f
                canvas.drawRoundRect(RectF(r.left - pad, r.top - pad, r.right - r.width() / 4f, r.bottom + pad), pad, pad, paint)
            }
        }
        return out
    }

    private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { c ->
        addOnSuccessListener { c.resume(it) }
        addOnFailureListener { c.resumeWithException(it) }
        addOnCanceledListener { c.cancel() }
    }
}
