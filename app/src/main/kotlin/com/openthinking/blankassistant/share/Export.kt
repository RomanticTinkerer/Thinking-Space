package com.openthinking.blankassistant.share

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.text.StaticLayout
import android.text.TextPaint
import com.openthinking.blankassistant.storage.CaptureStore
import com.openthinking.blankassistant.storage.CaptureStore.Shot
import com.openthinking.blankassistant.text.Titles
import timber.log.Timber
import java.io.BufferedOutputStream
import java.io.BufferedWriter
import java.io.IOException
import java.io.OutputStreamWriter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exports chosen memories as a Markdown zip (with images and voice notes) or a PDF.
 * Call from a background thread.
 */
object Export {

    private const val PAGE_W = 595 // A4 at 72 dpi
    private const val PAGE_H = 842
    private const val MARGIN = 36f
    private const val MAX_IMAGE_H = 440f
    private const val MAX_DECODE_PX = 1600

    private val DATE_FMT = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault())

    private data class MediaInfo(val displayName: String?, val dateMs: Long)

    private data class ZipPlan(
        val shot: Shot,
        val info: MediaInfo,
        val imageName: String,
        val noteName: String?,
    )

    /** Streams `index.md`, the original image bytes, and any voice notes into [outputUri]. */
    fun markdownZip(context: Context, outputUri: Uri, shots: List<Shot>): Result<Int> = runCatching {
        if (shots.isEmpty()) return@runCatching 0
        val resolver = context.contentResolver
        val plans = shots.map { shot ->
            val info = queryInfo(resolver, shot.uri)
            val imageName = imageFileName(resolver, shot.uri, shot.baseName, info.displayName)
            val noteName = shot.noteUri?.let { noteUri ->
                CaptureStore.displayName(context, noteUri)?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
                    ?: "${shot.baseName}_Note.m4a"
            }
            ZipPlan(shot, info, imageName, noteName)
        }

        val out = resolver.openOutputStream(outputUri) ?: throw IOException("Could not open destination file")
        out.use { raw ->
            ZipOutputStream(BufferedOutputStream(raw)).use { zip ->
                zip.putNextEntry(ZipEntry("index.md"))
                val writer = BufferedWriter(OutputStreamWriter(zip, Charsets.UTF_8))
                plans.forEachIndexed { index, plan ->
                    if (index > 0) writer.append("\n---\n\n")
                    writeSection(writer, plan)
                }
                writer.flush() // do not close writer, or it closes the zip stream
                zip.closeEntry()

                for (plan in plans) {
                    val img = resolver.openInputStream(plan.shot.uri)
                        ?: throw IOException("Could not read ${plan.shot.uri}")
                    zip.putNextEntry(ZipEntry("images/${plan.imageName}"))
                    img.use { it.copyTo(zip) }
                    zip.closeEntry()

                    val noteUri = plan.shot.noteUri
                    val noteName = plan.noteName
                    if (noteUri != null && noteName != null) {
                        val note = runCatching { resolver.openInputStream(noteUri) }.getOrNull()
                        if (note == null) {
                            Timber.w("Skipping unreadable voice note $noteUri")
                        } else {
                            zip.putNextEntry(ZipEntry("notes/$noteName"))
                            note.use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }
        }
        plans.size
    }.onFailure {
        Timber.e(it, "Markdown zip export failed")
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, outputUri) }
    }

    /** Writes one A4 page per memory into [outputUri]. */
    fun pdf(context: Context, outputUri: Uri, shots: List<Shot>): Result<Int> = runCatching {
        if (shots.isEmpty()) return@runCatching 0
        val resolver = context.contentResolver
        val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 15f
            color = Color.BLACK
            typeface = Typeface.DEFAULT_BOLD
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11.5f
            color = Color.DKGRAY
        }
        val todoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 11f
            color = Color.BLACK
        }

        val doc = PdfDocument()
        try {
            shots.forEachIndexed { index, shot ->
                val info = PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, index + 1).create()
                val page = doc.startPage(info)
                val bitmap = decodeSampled(resolver, shot.uri, MAX_DECODE_PX)
                try {
                    drawPage(page.canvas, shot, bitmap, bitmapPaint, titlePaint, bodyPaint, todoPaint)
                    doc.finishPage(page)
                } finally {
                    bitmap?.recycle()
                }
            }
            val out = resolver.openOutputStream(outputUri) ?: throw IOException("Could not open destination file")
            out.use { raw -> BufferedOutputStream(raw).use { doc.writeTo(it) } }
        } finally {
            doc.close()
        }
        shots.size
    }.onFailure {
        Timber.e(it, "PDF export failed")
        runCatching { DocumentsContract.deleteDocument(context.contentResolver, outputUri) }
    }

    private fun writeSection(out: BufferedWriter, plan: ZipPlan) {
        val shot = plan.shot
        val title = Titles.of(shot.caption, shot.ocrText) ?: shot.baseName
        out.append("## ").append(title).append('\n')
        if (plan.info.dateMs > 0L) {
            val date = Instant.ofEpochMilli(plan.info.dateMs).atZone(ZoneId.systemDefault()).format(DATE_FMT)
            out.append(date).append("\n\n")
        } else {
            out.append('\n')
        }
        out.append("![](images/").append(plan.imageName).append(")\n")
        val caption = shot.caption.trim()
        if (caption.isNotEmpty()) {
            out.append('\n').append(caption).append('\n')
        }
        if (shot.todos.isNotEmpty()) {
            out.append("\n### To-dos\n")
            for (item in shot.todos) {
                val mark = if (item in shot.doneTodos) "x" else " "
                out.append("- [").append(mark).append("] ").append(item).append('\n')
            }
        }
        val transcript = shot.transcript.trim()
        if (transcript.isNotEmpty()) {
            out.append("\n### Transcript\n").append(transcript).append('\n')
        }
        if (plan.noteName != null) {
            out.append("\n[Voice note](notes/").append(plan.noteName).append(")\n")
        }
    }

    private fun drawPage(
        canvas: Canvas,
        shot: Shot,
        bitmap: Bitmap?,
        bitmapPaint: Paint,
        titlePaint: TextPaint,
        bodyPaint: TextPaint,
        todoPaint: TextPaint,
    ) {
        canvas.drawColor(Color.WHITE)
        val contentW = PAGE_W - MARGIN * 2f
        val maxBottom = PAGE_H - MARGIN
        var y = MARGIN

        if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
            val scale = minOf(contentW / bitmap.width, MAX_IMAGE_H / bitmap.height)
            val drawW = bitmap.width * scale
            val drawH = bitmap.height * scale
            val left = MARGIN + (contentW - drawW) / 2f
            canvas.drawBitmap(bitmap, null, RectF(left, y, left + drawW, y + drawH), bitmapPaint)
            y += drawH + 18f
        }

        val textW = contentW.toInt()
        val title = Titles.of(shot.caption, shot.ocrText) ?: shot.baseName
        y = drawLayout(canvas, layoutOf(title, titlePaint, textW), MARGIN, y, textW, maxBottom) + 6f

        val openTodos = shot.todos.filter { it !in shot.doneTodos }
        val todosLayout = if (openTodos.isNotEmpty()) {
            val text = "To-dos:\n" + openTodos.joinToString("\n") { "[ ] $it" }
            layoutOf(text, todoPaint, textW)
        } else null

        val caption = shot.caption.trim()
        if (caption.isNotEmpty()) {
            val reserve = if (todosLayout != null) minOf(todosLayout.height.toFloat() + 10f, 180f) else 0f
            y = drawLayout(canvas, layoutOf(caption, bodyPaint, textW), MARGIN, y, textW, maxBottom - reserve) + 10f
        }

        if (todosLayout != null) {
            drawLayout(canvas, todosLayout, MARGIN, y, textW, maxBottom)
        }
    }

    private fun layoutOf(text: CharSequence, paint: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width).build()

    private fun drawLayout(
        canvas: Canvas,
        layout: StaticLayout,
        x: Float,
        y: Float,
        width: Int,
        maxBottom: Float,
    ): Float {
        if (y >= maxBottom) return y
        canvas.save()
        canvas.clipRect(x, y, x + width, maxBottom)
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return minOf(maxBottom, y + layout.height)
    }

    private fun decodeSampled(resolver: ContentResolver, uri: Uri, maxEdge: Int): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxEdge || bounds.outHeight / sample > maxEdge) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }.onFailure { Timber.w(it, "Could not decode $uri for PDF") }.getOrNull()

    private fun queryInfo(resolver: ContentResolver, uri: Uri): MediaInfo = runCatching {
        resolver.query(
            uri,
            arrayOf(MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.DATE_ADDED),
            null,
            null,
            null,
        )?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0)
                val sec = if (c.isNull(1)) 0L else c.getLong(1)
                MediaInfo(name, if (sec > 0L) sec * 1000L else 0L)
            } else null
        }
    }.getOrNull() ?: MediaInfo(null, 0L)

    private fun imageFileName(resolver: ContentResolver, uri: Uri, baseName: String, displayName: String?): String {
        val ext = displayName?.substringAfterLast('.', "")?.lowercase()?.takeIf { it.isNotEmpty() }
            ?: if (resolver.getType(uri) == "image/webp") "webp" else "png"
        return "$baseName.$ext"
    }
}
