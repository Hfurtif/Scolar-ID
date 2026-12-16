package com.example.domain.card

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Dessine de manière vectorielle et nette (sans dépendance aux polices emoji)
 * le drapeau du pays de l'école sur le Canvas de la carte scolaire à 300 DPI.
 */
object FlagRenderer {

    fun drawFlag(canvas: Canvas, countryCode: String, bounds: RectF) {
        val code = countryCode.trim().uppercase(Locale.ROOT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        canvas.save()
        val clipPath = Path().apply {
            addRoundRect(bounds, bounds.height() * 0.12f, bounds.height() * 0.12f, Path.Direction.CW)
        }
        canvas.clipPath(clipPath)

        when (code) {
            "FR" -> drawVerticalTri(canvas, bounds, paint, "#0055A4", "#FFFFFF", "#EF4135")
            "CI" -> drawVerticalTri(canvas, bounds, paint, "#F77F00", "#FFFFFF", "#009E60")
            "ML" -> drawVerticalTri(canvas, bounds, paint, "#14B53A", "#FCD116", "#CE1126")
            "GN" -> drawVerticalTri(canvas, bounds, paint, "#CE1126", "#FCD116", "#009460")
            "BE" -> drawVerticalTri(canvas, bounds, paint, "#111111", "#FAE042", "#ED2939")
            "IT" -> drawVerticalTri(canvas, bounds, paint, "#009246", "#FFFFFF", "#CE2B37")
            "TD" -> drawVerticalTri(canvas, bounds, paint, "#002664", "#FECB00", "#C60C30")
            "SN" -> {
                drawVerticalTri(canvas, bounds, paint, "#00853F", "#FDEF42", "#E31B23")
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.18f, Color.parseColor("#00853F"), paint)
            }
            "CM" -> {
                drawVerticalTri(canvas, bounds, paint, "#007A5E", "#CE1126", "#FCD116")
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.18f, Color.parseColor("#FCD116"), paint)
            }
            "BF" -> {
                drawHorizontalBi(canvas, bounds, paint, "#EF2B2D", "#009E49")
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.2f, Color.parseColor("#FCD116"), paint)
            }
            "BJ" -> {
                val leftW = bounds.width() * 0.4f
                paint.color = Color.parseColor("#008751")
                canvas.drawRect(bounds.left, bounds.top, bounds.left + leftW, bounds.bottom, paint)
                paint.color = Color.parseColor("#FCD116")
                canvas.drawRect(bounds.left + leftW, bounds.top, bounds.right, bounds.centerY(), paint)
                paint.color = Color.parseColor("#E8112D")
                canvas.drawRect(bounds.left + leftW, bounds.centerY(), bounds.right, bounds.bottom, paint)
            }
            "TG" -> {
                val stripeH = bounds.height() / 5f
                for (i in 0 until 5) {
                    paint.color = if (i % 2 == 0) Color.parseColor("#006A4E") else Color.parseColor("#FFCE00")
                    canvas.drawRect(bounds.left, bounds.top + i * stripeH, bounds.right, bounds.top + (i + 1) * stripeH, paint)
                }
                val cantonSize = stripeH * 3f
                paint.color = Color.parseColor("#D21034")
                canvas.drawRect(bounds.left, bounds.top, bounds.left + cantonSize, bounds.top + cantonSize, paint)
                drawStar(canvas, bounds.left + cantonSize / 2f, bounds.top + cantonSize / 2f, cantonSize * 0.3f, Color.WHITE, paint)
            }
            "NE" -> {
                drawHorizontalTri(canvas, bounds, paint, "#E05206", "#FFFFFF", "#0DB02B")
                paint.color = Color.parseColor("#E05206")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.13f, paint)
            }
            "GA" -> drawHorizontalTri(canvas, bounds, paint, "#009E60", "#FCD116", "#3A75C4")
            "LU" -> drawHorizontalTri(canvas, bounds, paint, "#ED2939", "#FFFFFF", "#00A1DE")
            "DE" -> drawHorizontalTri(canvas, bounds, paint, "#111111", "#DD0000", "#FFCE00")
            "ES" -> {
                paint.color = Color.parseColor("#AA151B")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#F1BF00")
                canvas.drawRect(bounds.left, bounds.top + bounds.height() * 0.25f, bounds.right, bounds.bottom - bounds.height() * 0.25f, paint)
            }
            "MC" -> drawHorizontalBi(canvas, bounds, paint, "#CE1126", "#FFFFFF")
            "HT" -> drawHorizontalBi(canvas, bounds, paint, "#00209F", "#D21034")
            "CG" -> {
                paint.color = Color.parseColor("#009543")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#DC241F")
                val redTri = Path().apply {
                    moveTo(bounds.right, bounds.top)
                    lineTo(bounds.right, bounds.bottom)
                    lineTo(bounds.left + bounds.width() * 0.28f, bounds.bottom)
                    close()
                }
                canvas.drawPath(redTri, paint)
                paint.color = Color.parseColor("#FBDE4A")
                val band = Path().apply {
                    moveTo(bounds.left + bounds.width() * 0.65f, bounds.top)
                    lineTo(bounds.right, bounds.top)
                    lineTo(bounds.left + bounds.width() * 0.35f, bounds.bottom)
                    lineTo(bounds.left, bounds.bottom)
                    close()
                }
                canvas.drawPath(band, paint)
            }
            "CD" -> {
                paint.color = Color.parseColor("#007FFF")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#F7D618")
                val yellowLine = Path().apply {
                    moveTo(bounds.left, bounds.bottom * 0.9f + bounds.top * 0.1f)
                    lineTo(bounds.right * 0.88f + bounds.left * 0.12f, bounds.top)
                    lineTo(bounds.right, bounds.top)
                    lineTo(bounds.right, bounds.top + bounds.height() * 0.14f)
                    lineTo(bounds.left + bounds.width() * 0.14f, bounds.bottom)
                    lineTo(bounds.left, bounds.bottom)
                    close()
                }
                canvas.drawPath(yellowLine, paint)
                paint.color = Color.parseColor("#CE1021")
                val redLine = Path().apply {
                    moveTo(bounds.left, bounds.bottom)
                    lineTo(bounds.right * 0.92f + bounds.left * 0.08f, bounds.top)
                    lineTo(bounds.right, bounds.top)
                    lineTo(bounds.right, bounds.top + bounds.height() * 0.08f)
                    lineTo(bounds.left + bounds.width() * 0.08f, bounds.bottom)
                    close()
                }
                canvas.drawPath(redLine, paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.18f, bounds.top + bounds.height() * 0.24f, bounds.height() * 0.14f, Color.parseColor("#F7D618"), paint)
            }
            "MA" -> {
                paint.color = Color.parseColor("#C1272D")
                canvas.drawRect(bounds, paint)
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.22f, Color.parseColor("#006233"), paint)
            }
            "DZ" -> {
                drawVerticalBi(canvas, bounds, paint, "#006233", "#FFFFFF")
                paint.color = Color.parseColor("#D21034")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.24f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(bounds.centerX() + bounds.height() * 0.07f, bounds.centerY(), bounds.height() * 0.19f, paint)
                drawStar(canvas, bounds.centerX() + bounds.height() * 0.1f, bounds.centerY(), bounds.height() * 0.11f, Color.parseColor("#D21034"), paint)
            }
            "TN" -> {
                paint.color = Color.parseColor("#E70013")
                canvas.drawRect(bounds, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.26f, paint)
                paint.color = Color.parseColor("#E70013")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.17f, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(bounds.centerX() + bounds.height() * 0.05f, bounds.centerY(), bounds.height() * 0.13f, paint)
                drawStar(canvas, bounds.centerX() + bounds.height() * 0.07f, bounds.centerY(), bounds.height() * 0.09f, Color.parseColor("#E70013"), paint)
            }
            "CH" -> {
                paint.color = Color.parseColor("#D52B1E")
                canvas.drawRect(bounds, paint)
                paint.color = Color.WHITE
                val armW = bounds.height() * 0.18f
                val armL = bounds.height() * 0.56f
                canvas.drawRect(bounds.centerX() - armW / 2f, bounds.centerY() - armL / 2f, bounds.centerX() + armW / 2f, bounds.centerY() + armL / 2f, paint)
                canvas.drawRect(bounds.centerX() - armL / 2f, bounds.centerY() - armW / 2f, bounds.centerX() + armL / 2f, bounds.centerY() + armW / 2f, paint)
            }
            "CA" -> {
                paint.color = Color.parseColor("#FF0000")
                canvas.drawRect(bounds, paint)
                paint.color = Color.WHITE
                canvas.drawRect(bounds.left + bounds.width() * 0.25f, bounds.top, bounds.right - bounds.width() * 0.25f, bounds.bottom, paint)
                paint.color = Color.parseColor("#FF0000")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.18f, paint)
            }
            "MG" -> {
                val leftW = bounds.width() * 0.34f
                paint.color = Color.WHITE
                canvas.drawRect(bounds.left, bounds.top, bounds.left + leftW, bounds.bottom, paint)
                paint.color = Color.parseColor("#FC3D32")
                canvas.drawRect(bounds.left + leftW, bounds.top, bounds.right, bounds.centerY(), paint)
                paint.color = Color.parseColor("#007E3A")
                canvas.drawRect(bounds.left + leftW, bounds.centerY(), bounds.right, bounds.bottom, paint)
            }
            "MR" -> {
                paint.color = Color.parseColor("#00A95C")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#D01C1F")
                val bar = bounds.height() * 0.16f
                canvas.drawRect(bounds.left, bounds.top, bounds.right, bounds.top + bar, paint)
                canvas.drawRect(bounds.left, bounds.bottom - bar, bounds.right, bounds.bottom, paint)
                paint.color = Color.parseColor("#FFD700")
                canvas.drawCircle(bounds.centerX(), bounds.centerY() + bounds.height() * 0.04f, bounds.height() * 0.2f, paint)
                paint.color = Color.parseColor("#00A95C")
                canvas.drawCircle(bounds.centerX(), bounds.centerY() - bounds.height() * 0.02f, bounds.height() * 0.18f, paint)
                drawStar(canvas, bounds.centerX(), bounds.centerY() - bounds.height() * 0.04f, bounds.height() * 0.09f, Color.parseColor("#FFD700"), paint)
            }
            "RW" -> {
                paint.color = Color.parseColor("#00A1DE")
                canvas.drawRect(bounds.left, bounds.top, bounds.right, bounds.centerY(), paint)
                paint.color = Color.parseColor("#FAD201")
                canvas.drawRect(bounds.left, bounds.centerY(), bounds.right, bounds.top + bounds.height() * 0.75f, paint)
                paint.color = Color.parseColor("#20603D")
                canvas.drawRect(bounds.left, bounds.top + bounds.height() * 0.75f, bounds.right, bounds.bottom, paint)
            }
            "MU" -> {
                val h = bounds.height() / 4f
                val colors = listOf("#EA2839", "#1A206D", "#FFD500", "#00A551")
                colors.forEachIndexed { idx, hex ->
                    paint.color = Color.parseColor(hex)
                    canvas.drawRect(bounds.left, bounds.top + idx * h, bounds.right, bounds.top + (idx + 1) * h, paint)
                }
            }
            "PT" -> {
                val w = bounds.width() * 0.4f
                paint.color = Color.parseColor("#006600")
                canvas.drawRect(bounds.left, bounds.top, bounds.left + w, bounds.bottom, paint)
                paint.color = Color.parseColor("#FF0000")
                canvas.drawRect(bounds.left + w, bounds.top, bounds.right, bounds.bottom, paint)
                paint.color = Color.parseColor("#FFCC00")
                canvas.drawCircle(bounds.left + w, bounds.centerY(), bounds.height() * 0.18f, paint)
            }
            "GB" -> {
                paint.color = Color.parseColor("#012169")
                canvas.drawRect(bounds, paint)
                paint.color = Color.WHITE
                canvas.drawRect(bounds.left, bounds.centerY() - bounds.height() * 0.14f, bounds.right, bounds.centerY() + bounds.height() * 0.14f, paint)
                canvas.drawRect(bounds.centerX() - bounds.height() * 0.14f, bounds.top, bounds.centerX() + bounds.height() * 0.14f, bounds.bottom, paint)
                paint.color = Color.parseColor("#C8102E")
                canvas.drawRect(bounds.left, bounds.centerY() - bounds.height() * 0.08f, bounds.right, bounds.centerY() + bounds.height() * 0.08f, paint)
                canvas.drawRect(bounds.centerX() - bounds.height() * 0.08f, bounds.top, bounds.centerX() + bounds.height() * 0.08f, bounds.bottom, paint)
            }
            "US" -> {
                val stripeH = bounds.height() / 7f
                for (i in 0 until 7) {
                    paint.color = if (i % 2 == 0) Color.parseColor("#B22234") else Color.WHITE
                    canvas.drawRect(bounds.left, bounds.top + i * stripeH, bounds.right, bounds.top + (i + 1) * stripeH, paint)
                }
                paint.color = Color.parseColor("#3C3B6E")
                canvas.drawRect(bounds.left, bounds.top, bounds.left + bounds.width() * 0.42f, bounds.top + stripeH * 4f, paint)
            }
            else -> {
                // Badge ISO propre si pays hors dessin géométrique spécifique
                paint.color = Color.parseColor("#1E3A5F")
                canvas.drawRect(bounds, paint)
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textAlign = Paint.Align.CENTER
                    textSize = min(bounds.height() * 0.5f, bounds.width() * 0.42f)
                    isFakeBoldText = true
                }
                val baseline = bounds.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(code.take(2), bounds.centerX(), baseline, textPaint)
            }
        }

        canvas.restore()

        // Fine bordure pour détacher les bandes blanches du fond
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(90, 15, 23, 42)
            strokeWidth = maxOf(1.2f, bounds.height() * 0.04f)
        }
        canvas.drawRoundRect(bounds, bounds.height() * 0.12f, bounds.height() * 0.12f, borderPaint)
    }

    private fun drawVerticalTri(canvas: Canvas, b: RectF, paint: Paint, c1: String, c2: String, c3: String) {
        val w = b.width() / 3f
        paint.color = Color.parseColor(c1)
        canvas.drawRect(b.left, b.top, b.left + w + 0.5f, b.bottom, paint)
        paint.color = Color.parseColor(c2)
        canvas.drawRect(b.left + w, b.top, b.left + 2 * w + 0.5f, b.bottom, paint)
        paint.color = Color.parseColor(c3)
        canvas.drawRect(b.left + 2 * w, b.top, b.right, b.bottom, paint)
    }

    private fun drawVerticalBi(canvas: Canvas, b: RectF, paint: Paint, c1: String, c2: String) {
        val w = b.width() / 2f
        paint.color = Color.parseColor(c1)
        canvas.drawRect(b.left, b.top, b.left + w + 0.5f, b.bottom, paint)
        paint.color = Color.parseColor(c2)
        canvas.drawRect(b.left + w, b.top, b.right, b.bottom, paint)
    }

    private fun drawHorizontalTri(canvas: Canvas, b: RectF, paint: Paint, c1: String, c2: String, c3: String) {
        val h = b.height() / 3f
        paint.color = Color.parseColor(c1)
        canvas.drawRect(b.left, b.top, b.right, b.top + h + 0.5f, paint)
        paint.color = Color.parseColor(c2)
        canvas.drawRect(b.left, b.top + h, b.right, b.top + 2 * h + 0.5f, paint)
        paint.color = Color.parseColor(c3)
        canvas.drawRect(b.left, b.top + 2 * h, b.right, b.bottom, paint)
    }

    private fun drawHorizontalBi(canvas: Canvas, b: RectF, paint: Paint, c1: String, c2: String) {
        val h = b.height() / 2f
        paint.color = Color.parseColor(c1)
        canvas.drawRect(b.left, b.top, b.right, b.top + h + 0.5f, paint)
        paint.color = Color.parseColor(c2)
        canvas.drawRect(b.left, b.top + h, b.right, b.bottom, paint)
    }

    private fun drawStar(canvas: Canvas, cx: Float, cy: Float, radius: Float, color: Int, paint: Paint) {
        paint.color = color
        val path = Path()
        val inner = radius * 0.4f
        for (i in 0 until 10) {
            val angle = Math.toRadians((i * 36 - 90).toDouble())
            val r = if (i % 2 == 0) radius else inner
            val x = cx + (r * cos(angle)).toFloat()
            val y = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        canvas.drawPath(path, paint)
    }
}
