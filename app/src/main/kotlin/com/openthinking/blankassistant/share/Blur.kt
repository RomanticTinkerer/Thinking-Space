package com.openthinking.blankassistant.share

import android.graphics.Bitmap
import android.graphics.Canvas
import kotlin.math.max
import kotlin.math.min

/** Pixelates the picked text lines of a screenshot before it is shared. */
object Blur {
    private const val PAD = 6 // px around each line, so letter edges don't peek out
    private const val BLOCK = 12 // each block is about 12x12 px of the original

    /** A copy of [src] with every box in [boxes] pixelated. [src] itself is left alone. */
    fun pixelate(src: Bitmap, boxes: Collection<Redact.Box>): Bitmap {
        val out = src.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        for (b in boxes) {
            val r = padded(b, src.width, src.height) ?: continue
            val w = r.right - r.left
            val h = r.bottom - r.top
            val crop = Bitmap.createBitmap(src, r.left, r.top, w, h)
            val small = Bitmap.createScaledBitmap(crop, max(1, w / BLOCK), max(1, h / BLOCK), true)
            val big = Bitmap.createScaledBitmap(small, w, h, false) // no filtering: hard square blocks
            canvas.drawBitmap(big, r.left.toFloat(), r.top.toFloat(), null)
            crop.recycle(); small.recycle(); big.recycle()
        }
        return out
    }

    /** [b] grown by [PAD] and clipped to a [w] x [h] image, or null when nothing is left. */
    fun padded(b: Redact.Box, w: Int, h: Int): Redact.Box? {
        val r = Redact.Box(max(0, b.left - PAD), max(0, b.top - PAD), min(w, b.right + PAD), min(h, b.bottom + PAD))
        return r.takeIf { it.right > it.left && it.bottom > it.top }
    }

    /** Tapping at image pixel ([x], [y]) blurs the line there, or unblurs it if it was blurred. */
    fun toggle(picked: Set<Redact.Box>, all: List<Redact.Box>, x: Int, y: Int): Set<Redact.Box> {
        val hit = all.firstOrNull { x in it.left - PAD..it.right + PAD && y in it.top - PAD..it.bottom + PAD } ?: return picked
        return if (hit in picked) picked - hit else picked + hit
    }
}
