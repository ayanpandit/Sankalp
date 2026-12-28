package app.sankalp.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import app.sankalp.R
import app.sankalp.ui.*
import app.sankalp.usage.MINUTE

internal object ReportPanda {
    const val cx = 817f
    const val cy = 197f
    const val size = 365f
}

/** The preview puts a playable panda at the same coordinates as the one in the exported PNG. */
internal fun reportImage(context: Context, report: Report, hideNames: Boolean, preview: Boolean = false): Bitmap {
    val height = if (report.apps.isNullOrEmpty()) 1080 else 1350
    val image = createBitmap(1080, height)
    val canvas = Canvas(image)
    ReportCanvas(context, canvas).draw(report, hideNames)
    if (!preview) with(ReportPanda) { PandaPainter().draw(canvas, cx, cy, size) }
    return image
}

private class ReportCanvas(private val context: Context, private val canvas: Canvas) {
    private val ink = Ink.toArgb()
    private val pine = Pine.toArgb()
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        typeface = context.resources.getFont(R.font.nunito)
    }

    fun draw(report: Report, hideNames: Boolean) {
        canvas.drawColor(Paper.toArgb())
        val art = BitmapFactory.decodeResource(context.resources, R.drawable.valley)
        canvas.drawBitmap(art, null, RectF(0f, 0f, 1080f, 415f), paint)
        art.recycle()
        paint.shader = android.graphics.LinearGradient(0f, 0f, 720f, 0f,
            0xffddf8eb.toInt(), 0x00ddf8eb, android.graphics.Shader.TileMode.CLAMP)
        canvas.drawRect(0f, 0f, 1080f, 415f, paint)
        paint.shader = null
        context.getDrawable(R.drawable.ic_launcher)?.apply {
            setBounds(65, 62, 131, 128)
            draw(canvas)
        }
        text("Sankalp", 146, 109, 42, weight = 900)
        text(report.period, 64, 221, 80, 518, weight = 900)
        text(report.dates, 68, 282, 39, 555, pine)

        val apps = report.apps.orEmpty()
        val extra = if (apps.isEmpty()) 78 else 0
        card(48, 375, 984, 288 + extra)
        text("Tasks", 86, 454, 48, weight = 900)
        text("${report.due} due", 994, 451, 36, 570, pine, Paint.Align.RIGHT)
        fun stat(column: Int, label: String, value: Int, background: Int, tint: Int) {
            val x = 82 + column * 232
            card(x, 485, 220, 144 + extra, background, 30f)
            text(value.toString(), x + 110, 558 + extra / 2, 64, 200, tint, Paint.Align.CENTER, 900)
            text(label, x + 110, 603 + extra / 2, 32, 208, ink, Paint.Align.CENTER)
        }
        stat(0, "Created", report.created, Mint.toArgb(), pine)
        stat(1, "Completed", report.completed, 0xFFDFF2FC.toInt(), 0xFF185D7B.toInt())
        stat(2, "On time", report.onTime, Lilac.toArgb(), 0xFF55468D.toInt())
        stat(3, "Overdue", report.missed, Peach.toArgb(), Orange.toArgb())

        if (apps.isNotEmpty()) {
            card(48, 687, 984, 344)
            val summary = "${time(report.usageMillis)}  ·  ${opens(report.opens)} total"
            text(if (apps.size > 3) "Top 3 of ${apps.size} apps" else "Selected apps", 86, 759, 44, 416, weight = 900)
            text(summary, 994, 756, 35, 465, pine, Paint.Align.RIGHT)
            card(86, 788, 908, 3, Line.toArgb(), 1f)
            if (report.extraMinutes > 0) {
                text("+${duration(report.extraMinutes)} extra granted", 994, 783, 22, 430, Orange.toArgb(), Paint.Align.RIGHT)
            }
            val top = apps.take(3)
            top.forEachIndexed { i, app ->
                val y = 805 + (i * 2 + 1) * 213 / (2 * top.size)
                val name = if (hideNames || app.label.isBlank()) "App ${i + 1}" else app.label
                text(name.replace('\n', ' '), 86, y + 12, 36, 290, ellipsize = true)
                val fraction = app.millis.toFloat() / report.usageMillis.coerceAtLeast(1)
                card(402, y - 10, 182, 20, Mint.toArgb())
                if (fraction > 0) card(402, y - 10, (182 * fraction).toInt().coerceIn(7, 182), 20, pine)
                text(time(app.millis), 770, y + 12, 35, 166, ink, Paint.Align.RIGHT)
                text(opens(app.opens), 994, y + 12, 34, 205, Soft.toArgb(), Paint.Align.RIGHT)
            }
        }
        val top = if (apps.isEmpty()) 687 + extra else 1055
        card(48, top, 984, canvas.height - 48 - top, pine)
        text("Panda’s take", 90, top + 66, 38, color = 0xFFFFDA84.toInt(), weight = 900)
        text("✦", 951, top + 69, 55, color = 0xFFFFDA84.toInt())
        text("✦", 917, top + 48, 31, color = Mint.toArgb())
        quote(report.roast, top + 84, canvas.height - 78)
    }

    private fun card(x: Int, y: Int, w: Int, h: Int, color: Int = Color.WHITE, radius: Float = 45f) {
        paint.color = color
        canvas.drawRoundRect(x.toFloat(), y.toFloat(), (x + w).toFloat(), (y + h).toFloat(), radius, radius, paint)
    }

    private fun text(
        value: String, x: Int, baseline: Int, size: Int, width: Int = 900, color: Int = ink,
        align: Paint.Align = Paint.Align.LEFT, weight: Int = 800, ellipsize: Boolean = false
    ) {
        paint.setFontVariationSettings("'wght' $weight")
        paint.color = color
        paint.textAlign = align
        paint.textSize = size.toFloat()
        val line = if (ellipsize) {
            TextUtils.ellipsize(value, paint, width.toFloat(), TextUtils.TruncateAt.END).toString()
        } else {
            val measured = paint.measureText(value)
            if (measured > width) paint.textSize *= width / measured
            value
        }
        canvas.drawText(line, x.toFloat(), baseline.toFloat(), paint)
    }

    private fun quote(value: String, top: Int, bottom: Int) {
        paint.setFontVariationSettings("'wght' 800")
        paint.color = Color.WHITE
        paint.textSize = 43f
        paint.textAlign = Paint.Align.LEFT
        fun layout() = StaticLayout.Builder.obtain(value, 0, value.length, paint, 900)
            .setIncludePad(false).setMaxLines(4).setEllipsize(TextUtils.TruncateAt.END).build()
        var lines = layout()
        while ((lines.height > bottom - top || lines.getEllipsisCount(lines.lineCount - 1) > 0) &&
            paint.textSize > 29f) {
            paint.textSize -= 2
            lines = layout()
        }
        canvas.withTranslation(90f, top + (bottom - top - lines.height) / 2f) { lines.draw(this) }
    }

    private fun time(millis: Long) = if (millis in 1 until MINUTE) "<1m" else duration((millis / MINUTE).toInt())
    private fun opens(count: Int) = if (count == 1) "1 open" else "$count opens"
}
