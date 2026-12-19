package com.glitchbeat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlin.math.min

object Fonts {
    val names = listOf("Жирный", "Узкий", "Классика", "Машинка", "Рукопись")
    fun typeface(i: Int): Typeface = when (i) {
        0 -> Typeface.create("sans-serif-black", Typeface.NORMAL)
        1 -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
        2 -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
        3 -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        else -> Typeface.create("cursive", Typeface.NORMAL)
    }
}

/**
 * Рисует титры в прозрачный кадр размера w×h. Размеры шрифта — доли высоты/ширины, поэтому
 * картинка в предпросмотре и в экспорте выглядит одинаково при любом разрешении.
 */
object TitleRenderer {
    fun render(ctx: Context, ov: Overlay, w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        if (ov.kind == OvKind.IMAGE) {
            try {
                val texture = ctx.assets.open("overlays/${ov.asset}").use { BitmapFactory.decodeStream(it) }
                if (texture != null) {
                    cv.drawBitmap(texture, null, Rect(0, 0, w, h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                    texture.recycle()
                }
            } catch (_: Exception) { }
            return bmp
        }
        val short = min(w, h).toFloat()
        val (size, cy, maxW) = when (ov.kind) {
            OvKind.TITLE -> Triple(short * 0.11f, h * 0.42f, w * 0.84f)
            OvKind.CAPTION -> Triple(short * 0.05f, h * 0.86f, w * 0.88f)
            OvKind.STICKER -> Triple(short * 0.32f, h * 0.5f, w * 0.9f)
            OvKind.IMAGE -> Triple(short, h * 0.5f, w.toFloat())
        }
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Fonts.typeface(ov.font); textSize = size }
        fun layout(p: TextPaint): StaticLayout =
            StaticLayout.Builder.obtain(ov.text, 0, ov.text.length, p, maxW.toInt().coerceAtLeast(1))
                .setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val l0 = layout(tp)
        cv.save()
        cv.translate((w - maxW) / 2f, cy - l0.height / 2f)
        if (ov.kind != OvKind.STICKER) {
            val sp = TextPaint(tp).apply {
                style = Paint.Style.STROKE; strokeWidth = size * 0.14f; color = 0xE6000000.toInt(); strokeJoin = Paint.Join.ROUND
            }
            layout(sp).draw(cv)
        }
        tp.color = ov.color.toInt()
        layout(tp).draw(cv)
        cv.restore()
        return bmp
    }

    /** Подпись в конце ролика («Outro»). */
    fun outro(w: Int, h: Int): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val size = min(w, h) * 0.045f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Fonts.typeface(0); textSize = size; letterSpacing = 0.3f; textAlign = Paint.Align.CENTER
        }
        val y = h * 0.93f
        p.style = Paint.Style.STROKE; p.strokeWidth = size * 0.2f; p.color = 0xE6000000.toInt()
        cv.drawText("GLITCHBEAT", w / 2f, y, p)
        p.style = Paint.Style.FILL; p.color = 0xFFD7141F.toInt()
        cv.drawText("GLITCHBEAT", w / 2f, y, p)
        return bmp
    }
}
