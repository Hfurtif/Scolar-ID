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
 * Prend en charge l'ensemble des 54 pays d'Afrique ainsi que les autres pays du catalogue.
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
            // --- Tricolores verticaux ---
            "FR" -> drawVerticalTri(canvas, bounds, paint, "#0055A4", "#FFFFFF", "#EF4135")
            "CI" -> drawVerticalTri(canvas, bounds, paint, "#F77F00", "#FFFFFF", "#009E60")
            "ML" -> drawVerticalTri(canvas, bounds, paint, "#14B53A", "#FCD116", "#CE1126")
            "GN" -> drawVerticalTri(canvas, bounds, paint, "#CE1126", "#FCD116", "#009460")
            "BE" -> drawVerticalTri(canvas, bounds, paint, "#111111", "#FAE042", "#ED2939")
            "IT" -> drawVerticalTri(canvas, bounds, paint, "#009246", "#FFFFFF", "#CE2B37")
            "TD" -> drawVerticalTri(canvas, bounds, paint, "#002664", "#FECB00", "#C60C30")
            "NG" -> drawVerticalTri(canvas, bounds, paint, "#008751", "#FFFFFF", "#008751")
            "SN" -> {
                drawVerticalTri(canvas, bounds, paint, "#00853F", "#FDEF42", "#E31B23")
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.18f, Color.parseColor("#00853F"), paint)
            }
            "CM" -> {
                drawVerticalTri(canvas, bounds, paint, "#007A5E", "#CE1126", "#FCD116")
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.18f, Color.parseColor("#FCD116"), paint)
            }

            // --- Tricolores / bandes horizontales ---
            "GA" -> drawHorizontalTri(canvas, bounds, paint, "#009E60", "#FCD116", "#3A75C4")
            "SL" -> drawHorizontalTri(canvas, bounds, paint, "#1EB53A", "#FFFFFF", "#0072C6")
            "NE" -> {
                drawHorizontalTri(canvas, bounds, paint, "#E05206", "#FFFFFF", "#0DB02B")
                paint.color = Color.parseColor("#E05206")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.13f, paint)
            }
            "GH" -> {
                drawHorizontalTri(canvas, bounds, paint, "#CE1126", "#FCD116", "#006B3F")
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.16f, Color.BLACK, paint)
            }
            "ET" -> {
                drawHorizontalTri(canvas, bounds, paint, "#078930", "#FCDD09", "#DA121A")
                paint.color = Color.parseColor("#0F47AF")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.19f, paint)
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.13f, Color.parseColor("#FCDD09"), paint)
            }
            "EG" -> {
                drawHorizontalTri(canvas, bounds, paint, "#CE1126", "#FFFFFF", "#111111")
                paint.color = Color.parseColor("#C09300")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.11f, paint)
            }
            "LY" -> {
                drawHorizontalBands(canvas, bounds, paint, listOf("#E70013" to 0.25f, "#111111" to 0.50f, "#239E46" to 0.25f))
                drawCrescent(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.15f, Color.WHITE, Color.parseColor("#111111"), paint)
            }
            "MW" -> {
                drawHorizontalTri(canvas, bounds, paint, "#111111", "#CE1126", "#339E35")
                paint.color = Color.parseColor("#CE1126")
                canvas.drawCircle(bounds.centerX(), bounds.top + bounds.height() * 0.30f, bounds.height() * 0.12f, paint)
            }
            "LS" -> {
                drawHorizontalBands(canvas, bounds, paint, listOf("#00209F" to 0.3f, "#FFFFFF" to 0.4f, "#009543" to 0.3f))
                paint.color = Color.BLACK
                canvas.drawCircle(bounds.centerX(), bounds.centerY() + bounds.height() * 0.03f, bounds.height() * 0.10f, paint)
            }
            "LU" -> drawHorizontalTri(canvas, bounds, paint, "#ED2939", "#FFFFFF", "#00A1DE")
            "DE" -> drawHorizontalTri(canvas, bounds, paint, "#111111", "#DD0000", "#FFCE00")
            "ES" -> {
                paint.color = Color.parseColor("#AA151B")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#F1BF00")
                canvas.drawRect(bounds.left, bounds.top + bounds.height() * 0.25f, bounds.right, bounds.bottom - bounds.height() * 0.25f, paint)
            }

            // --- Bicolores horizontaux ---
            "MC" -> drawHorizontalBi(canvas, bounds, paint, "#CE1126", "#FFFFFF")
            "HT" -> drawHorizontalBi(canvas, bounds, paint, "#00209F", "#D21034")
            "BF" -> {
                drawHorizontalBi(canvas, bounds, paint, "#EF2B2D", "#009E49")
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.2f, Color.parseColor("#FCD116"), paint)
            }
            "AO" -> {
                drawHorizontalBi(canvas, bounds, paint, "#CC092F", "#111111")
                paint.color = Color.parseColor("#FFCB00")
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.16f, paint)
            }

            // --- Bandes multiples ---
            "GM" -> {
                drawHorizontalBands(
                    canvas, bounds, paint,
                    listOf("#CE1126" to 0.33f, "#FFFFFF" to 0.06f, "#0C1C8C" to 0.22f, "#FFFFFF" to 0.06f, "#3A7728" to 0.33f)
                )
            }
            "BW" -> {
                drawHorizontalBands(
                    canvas, bounds, paint,
                    listOf("#6DA9D2" to 0.38f, "#FFFFFF" to 0.04f, "#111111" to 0.16f, "#FFFFFF" to 0.04f, "#6DA9D2" to 0.38f)
                )
            }
            "KE" -> {
                drawHorizontalBands(
                    canvas, bounds, paint,
                    listOf("#111111" to 0.30f, "#FFFFFF" to 0.05f, "#BB0000" to 0.30f, "#FFFFFF" to 0.05f, "#006600" to 0.30f)
                )
                paint.color = Color.parseColor("#BB0000")
                canvas.drawOval(
                    bounds.centerX() - bounds.height() * 0.11f,
                    bounds.centerY() - bounds.height() * 0.22f,
                    bounds.centerX() + bounds.height() * 0.11f,
                    bounds.centerY() + bounds.height() * 0.22f,
                    paint
                )
            }
            "UG" -> {
                val h = bounds.height() / 6f
                val colors = listOf("#111111", "#FCDC04", "#D90000", "#111111", "#FCDC04", "#D90000")
                colors.forEachIndexed { i, hex ->
                    paint.color = Color.parseColor(hex)
                    canvas.drawRect(bounds.left, bounds.top + i * h, bounds.right, bounds.top + (i + 1) * h, paint)
                }
                paint.color = Color.WHITE
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.16f, paint)
            }
            "SZ" -> {
                drawHorizontalBands(
                    canvas, bounds, paint,
                    listOf("#3E5EB9" to 0.2f, "#FFD900" to 0.06f, "#B10C0C" to 0.48f, "#FFD900" to 0.06f, "#3E5EB9" to 0.2f)
                )
                paint.color = Color.WHITE
                canvas.drawOval(
                    bounds.centerX() - bounds.width() * 0.18f,
                    bounds.centerY() - bounds.height() * 0.12f,
                    bounds.centerX() + bounds.width() * 0.18f,
                    bounds.centerY() + bounds.height() * 0.12f,
                    paint
                )
            }
            "CV" -> {
                drawHorizontalBands(
                    canvas, bounds, paint,
                    listOf("#003893" to 0.50f, "#FFFFFF" to 0.08f, "#CF2027" to 0.09f, "#FFFFFF" to 0.08f, "#003893" to 0.25f)
                )
                val cx = bounds.left + bounds.width() * 0.36f
                val cy = bounds.top + bounds.height() * 0.62f
                val rRing = bounds.height() * 0.18f
                for (i in 0 until 10) {
                    val ang = Math.toRadians((i * 36).toDouble())
                    drawStar(
                        canvas,
                        cx + (rRing * cos(ang)).toFloat(),
                        cy + (rRing * sin(ang)).toFloat(),
                        bounds.height() * 0.045f,
                        Color.parseColor("#F7D116"),
                        paint
                    )
                }
            }
            "MU" -> {
                val h = bounds.height() / 4f
                listOf("#EA2839", "#1A206D", "#FFD500", "#00A551").forEachIndexed { idx, hex ->
                    paint.color = Color.parseColor(hex)
                    canvas.drawRect(bounds.left, bounds.top + idx * h, bounds.right, bounds.top + (idx + 1) * h, paint)
                }
            }
            "CF" -> {
                val h = bounds.height() / 4f
                listOf("#003082", "#FFFFFF", "#289728", "#FFCE00").forEachIndexed { idx, hex ->
                    paint.color = Color.parseColor(hex)
                    canvas.drawRect(bounds.left, bounds.top + idx * h, bounds.right, bounds.top + (idx + 1) * h, paint)
                }
                paint.color = Color.parseColor("#D21034")
                val barW = bounds.width() * 0.16f
                canvas.drawRect(bounds.centerX() - barW / 2f, bounds.top, bounds.centerX() + barW / 2f, bounds.bottom, paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.16f, bounds.top + h * 0.5f, h * 0.36f, Color.parseColor("#FFCE00"), paint)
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
            "LR" -> {
                val stripeH = bounds.height() / 11f
                for (i in 0 until 11) {
                    paint.color = if (i % 2 == 0) Color.parseColor("#BF0A30") else Color.WHITE
                    canvas.drawRect(bounds.left, bounds.top + i * stripeH, bounds.right, bounds.top + (i + 1) * stripeH, paint)
                }
                val cantonSize = stripeH * 5f
                paint.color = Color.parseColor("#002868")
                canvas.drawRect(bounds.left, bounds.top, bounds.left + cantonSize, bounds.top + cantonSize, paint)
                drawStar(canvas, bounds.left + cantonSize / 2f, bounds.top + cantonSize / 2f, cantonSize * 0.32f, Color.WHITE, paint)
            }

            // --- Panneau vertical à gauche + 2 bandes horizontales à droite ---
            "BJ" -> {
                val leftW = bounds.width() * 0.4f
                paint.color = Color.parseColor("#008751")
                canvas.drawRect(bounds.left, bounds.top, bounds.left + leftW, bounds.bottom, paint)
                paint.color = Color.parseColor("#FCD116")
                canvas.drawRect(bounds.left + leftW, bounds.top, bounds.right, bounds.centerY(), paint)
                paint.color = Color.parseColor("#E8112D")
                canvas.drawRect(bounds.left + leftW, bounds.centerY(), bounds.right, bounds.bottom, paint)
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
            "GW" -> {
                val leftW = bounds.width() * 0.35f
                paint.color = Color.parseColor("#CE1126")
                canvas.drawRect(bounds.left, bounds.top, bounds.left + leftW, bounds.bottom, paint)
                paint.color = Color.parseColor("#FCD116")
                canvas.drawRect(bounds.left + leftW, bounds.top, bounds.right, bounds.centerY(), paint)
                paint.color = Color.parseColor("#009E49")
                canvas.drawRect(bounds.left + leftW, bounds.centerY(), bounds.right, bounds.bottom, paint)
                drawStar(canvas, bounds.left + leftW / 2f, bounds.centerY(), bounds.height() * 0.17f, Color.BLACK, paint)
            }

            // --- Triangles à gauche ---
            "DJ" -> {
                drawHorizontalBi(canvas, bounds, paint, "#6AB2E7", "#12AD2B")
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.45f, Color.WHITE, paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.17f, bounds.centerY(), bounds.height() * 0.14f, Color.parseColor("#D7141A"), paint)
            }
            "SD" -> {
                drawHorizontalTri(canvas, bounds, paint, "#D21034", "#FFFFFF", "#111111")
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.36f, Color.parseColor("#007229"), paint)
            }
            "SS" -> {
                drawHorizontalBands(
                    canvas, bounds, paint,
                    listOf("#111111" to 0.3f, "#FFFFFF" to 0.05f, "#DA121A" to 0.3f, "#FFFFFF" to 0.05f, "#078930" to 0.3f)
                )
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.42f, Color.parseColor("#0F47AF"), paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.16f, bounds.centerY(), bounds.height() * 0.14f, Color.parseColor("#FCDD09"), paint)
            }
            "GQ" -> {
                drawHorizontalTri(canvas, bounds, paint, "#3E9A00", "#FFFFFF", "#E32118")
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.32f, Color.parseColor("#0073CE"), paint)
            }
            "ST" -> {
                drawHorizontalBands(canvas, bounds, paint, listOf("#12AD2B" to 0.28f, "#FFCE00" to 0.44f, "#12AD2B" to 0.28f))
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.36f, Color.parseColor("#D21034"), paint)
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.11f, Color.BLACK, paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.72f, bounds.centerY(), bounds.height() * 0.11f, Color.BLACK, paint)
            }
            "MZ" -> {
                drawHorizontalBands(
                    canvas, bounds, paint,
                    listOf("#007168" to 0.30f, "#FFFFFF" to 0.05f, "#111111" to 0.30f, "#FFFFFF" to 0.05f, "#FCE100" to 0.30f)
                )
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.40f, Color.parseColor("#D21034"), paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.16f, bounds.centerY(), bounds.height() * 0.15f, Color.parseColor("#FCE100"), paint)
            }
            "ZW" -> {
                val h = bounds.height() / 7f
                listOf("#319208", "#FFD200", "#DE2010", "#111111", "#DE2010", "#FFD200", "#319208").forEachIndexed { i, hex ->
                    paint.color = Color.parseColor(hex)
                    canvas.drawRect(bounds.left, bounds.top + i * h, bounds.right, bounds.top + (i + 1) * h, paint)
                }
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.38f, Color.WHITE, paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.15f, bounds.centerY(), bounds.height() * 0.15f, Color.parseColor("#DE2010"), paint)
            }
            "KM" -> {
                val h = bounds.height() / 4f
                listOf("#FFC61E", "#FFFFFF", "#CE1126", "#3A75C4").forEachIndexed { i, hex ->
                    paint.color = Color.parseColor(hex)
                    canvas.drawRect(bounds.left, bounds.top + i * h, bounds.right, bounds.top + (i + 1) * h, paint)
                }
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.42f, Color.parseColor("#3D8E33"), paint)
                drawCrescent(canvas, bounds.left + bounds.width() * 0.15f, bounds.centerY(), bounds.height() * 0.13f, Color.WHITE, Color.parseColor("#3D8E33"), paint)
            }
            "ER" -> {
                paint.color = Color.parseColor("#12AD2B")
                canvas.drawRect(bounds.left, bounds.top, bounds.right, bounds.centerY(), paint)
                paint.color = Color.parseColor("#4189DD")
                canvas.drawRect(bounds.left, bounds.centerY(), bounds.right, bounds.bottom, paint)
                paint.color = Color.parseColor("#EA0437")
                val tri = Path().apply {
                    moveTo(bounds.left, bounds.top)
                    lineTo(bounds.right, bounds.centerY())
                    lineTo(bounds.left, bounds.bottom)
                    close()
                }
                canvas.drawPath(tri, paint)
                paint.color = Color.parseColor("#FFC726")
                canvas.drawCircle(bounds.left + bounds.width() * 0.24f, bounds.centerY(), bounds.height() * 0.15f, paint)
            }

            // --- Diagonales & motifs en Y / rayons ---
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
                drawDiagonalBand(canvas, bounds, Color.parseColor("#F7D618"), 0.16f, paint)
                drawDiagonalBand(canvas, bounds, Color.parseColor("#CE1021"), 0.09f, paint)
                drawStar(canvas, bounds.left + bounds.width() * 0.18f, bounds.top + bounds.height() * 0.24f, bounds.height() * 0.14f, Color.parseColor("#F7D618"), paint)
            }
            "TZ" -> {
                paint.color = Color.parseColor("#1EB53A")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#00A3DD")
                val tri = Path().apply {
                    moveTo(bounds.right, bounds.top)
                    lineTo(bounds.right, bounds.bottom)
                    lineTo(bounds.left, bounds.bottom)
                    close()
                }
                canvas.drawPath(tri, paint)
                drawDiagonalBand(canvas, bounds, Color.parseColor("#FCD116"), 0.22f, paint)
                drawDiagonalBand(canvas, bounds, Color.parseColor("#111111"), 0.14f, paint)
            }
            "NA" -> {
                paint.color = Color.parseColor("#003580")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#009543")
                val tri = Path().apply {
                    moveTo(bounds.right, bounds.top)
                    lineTo(bounds.right, bounds.bottom)
                    lineTo(bounds.left, bounds.bottom)
                    close()
                }
                canvas.drawPath(tri, paint)
                drawDiagonalBand(canvas, bounds, Color.WHITE, 0.20f, paint)
                drawDiagonalBand(canvas, bounds, Color.parseColor("#D21034"), 0.13f, paint)
                paint.color = Color.parseColor("#FFCE00")
                canvas.drawCircle(bounds.left + bounds.width() * 0.20f, bounds.top + bounds.height() * 0.26f, bounds.height() * 0.12f, paint)
            }
            "ZA" -> {
                drawHorizontalBi(canvas, bounds, paint, "#E03C31", "#001489")
                // Y blanc puis vert puis or puis triangle noir
                val yWhite = Path().apply {
                    moveTo(bounds.left, bounds.top)
                    lineTo(bounds.left + bounds.width() * 0.18f, bounds.top)
                    lineTo(bounds.left + bounds.width() * 0.48f, bounds.centerY() - bounds.height() * 0.16f)
                    lineTo(bounds.right, bounds.centerY() - bounds.height() * 0.16f)
                    lineTo(bounds.right, bounds.centerY() + bounds.height() * 0.16f)
                    lineTo(bounds.left + bounds.width() * 0.48f, bounds.centerY() + bounds.height() * 0.16f)
                    lineTo(bounds.left + bounds.width() * 0.18f, bounds.bottom)
                    lineTo(bounds.left, bounds.bottom)
                    close()
                }
                paint.color = Color.WHITE
                canvas.drawPath(yWhite, paint)
                val yGreen = Path().apply {
                    moveTo(bounds.left, bounds.top)
                    lineTo(bounds.left + bounds.width() * 0.11f, bounds.top)
                    lineTo(bounds.left + bounds.width() * 0.45f, bounds.centerY() - bounds.height() * 0.10f)
                    lineTo(bounds.right, bounds.centerY() - bounds.height() * 0.10f)
                    lineTo(bounds.right, bounds.centerY() + bounds.height() * 0.10f)
                    lineTo(bounds.left + bounds.width() * 0.45f, bounds.centerY() + bounds.height() * 0.10f)
                    lineTo(bounds.left + bounds.width() * 0.11f, bounds.bottom)
                    lineTo(bounds.left, bounds.bottom)
                    close()
                }
                paint.color = Color.parseColor("#007749")
                canvas.drawPath(yGreen, paint)
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.34f, Color.parseColor("#FFB81C"), paint)
                drawLeftTriangle(canvas, bounds, bounds.width() * 0.27f, Color.BLACK, paint)
            }
            "SC" -> {
                val rays = listOf(
                    "#003F87" to floatArrayOf(bounds.left, bounds.top, bounds.left + bounds.width() * 0.35f, bounds.top),
                    "#FCD856" to floatArrayOf(bounds.left + bounds.width() * 0.35f, bounds.top, bounds.left + bounds.width() * 0.70f, bounds.top),
                    "#D62828" to floatArrayOf(bounds.left + bounds.width() * 0.70f, bounds.top, bounds.right, bounds.top),
                    "#FFFFFF" to floatArrayOf(bounds.right, bounds.top, bounds.right, bounds.centerY()),
                    "#007A3D" to floatArrayOf(bounds.right, bounds.centerY(), bounds.right, bounds.bottom)
                )
                paint.color = Color.parseColor("#003F87")
                canvas.drawRect(bounds, paint)
                rays.drop(1).forEach { (hex, pts) ->
                    paint.color = Color.parseColor(hex)
                    val p = Path().apply {
                        moveTo(bounds.left, bounds.bottom)
                        lineTo(pts[0], pts[1])
                        if (pts[0] != bounds.right && pts[2] == bounds.right) {
                            lineTo(bounds.right, bounds.top)
                        }
                        lineTo(pts[2], pts[3])
                        if (pts[2] == bounds.right && pts[3] == bounds.bottom) {
                            lineTo(bounds.left, bounds.bottom)
                        }
                        close()
                    }
                    canvas.drawPath(p, paint)
                }
            }
            "BI" -> {
                paint.color = Color.parseColor("#1EB53A")
                canvas.drawRect(bounds, paint)
                paint.color = Color.parseColor("#CE1126")
                val topTri = Path().apply {
                    moveTo(bounds.left, bounds.top)
                    lineTo(bounds.right, bounds.top)
                    lineTo(bounds.centerX(), bounds.centerY())
                    close()
                }
                val botTri = Path().apply {
                    moveTo(bounds.left, bounds.bottom)
                    lineTo(bounds.right, bounds.bottom)
                    lineTo(bounds.centerX(), bounds.centerY())
                    close()
                }
                canvas.drawPath(topTri, paint)
                canvas.drawPath(botTri, paint)
                val saltirePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    style = Paint.Style.STROKE
                    strokeWidth = bounds.height() * 0.14f
                }
                canvas.drawLine(bounds.left, bounds.top, bounds.right, bounds.bottom, saltirePaint)
                canvas.drawLine(bounds.right, bounds.top, bounds.left, bounds.bottom, saltirePaint)
                paint.color = Color.WHITE
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.24f, paint)
                drawStar(canvas, bounds.centerX(), bounds.centerY() - bounds.height() * 0.08f, bounds.height() * 0.055f, Color.parseColor("#CE1126"), paint)
                drawStar(canvas, bounds.centerX() - bounds.height() * 0.08f, bounds.centerY() + bounds.height() * 0.07f, bounds.height() * 0.055f, Color.parseColor("#CE1126"), paint)
                drawStar(canvas, bounds.centerX() + bounds.height() * 0.08f, bounds.centerY() + bounds.height() * 0.07f, bounds.height() * 0.055f, Color.parseColor("#CE1126"), paint)
            }

            // --- Étoiles / croissants centrés ---
            "MA" -> {
                paint.color = Color.parseColor("#C1272D")
                canvas.drawRect(bounds, paint)
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.22f, Color.parseColor("#006233"), paint)
            }
            "SO" -> {
                paint.color = Color.parseColor("#4189DD")
                canvas.drawRect(bounds, paint)
                drawStar(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.24f, Color.WHITE, paint)
            }
            "DZ" -> {
                drawVerticalBi(canvas, bounds, paint, "#006233", "#FFFFFF")
                drawCrescent(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.24f, Color.parseColor("#D21034"), Color.WHITE, paint)
                // Remplir la moitié gauche du croissant sur le vert
                paint.color = Color.parseColor("#D21034")
                drawStar(canvas, bounds.centerX() + bounds.height() * 0.1f, bounds.centerY(), bounds.height() * 0.11f, Color.parseColor("#D21034"), paint)
            }
            "TN" -> {
                paint.color = Color.parseColor("#E70013")
                canvas.drawRect(bounds, paint)
                paint.color = Color.WHITE
                canvas.drawCircle(bounds.centerX(), bounds.centerY(), bounds.height() * 0.26f, paint)
                drawCrescent(canvas, bounds.centerX(), bounds.centerY(), bounds.height() * 0.17f, Color.parseColor("#E70013"), Color.WHITE, paint)
                drawStar(canvas, bounds.centerX() + bounds.height() * 0.07f, bounds.centerY(), bounds.height() * 0.09f, Color.parseColor("#E70013"), paint)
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
                paint.color = Color.parseColor("#E5BE01")
                canvas.drawCircle(bounds.right - bounds.width() * 0.22f, bounds.top + bounds.height() * 0.25f, bounds.height() * 0.12f, paint)
            }
            "ZM" -> {
                paint.color = Color.parseColor("#198A00")
                canvas.drawRect(bounds, paint)
                val stripeW = bounds.width() * 0.10f
                val startX = bounds.right - stripeW * 3f
                val startY = bounds.top + bounds.height() * 0.35f
                paint.color = Color.parseColor("#DE2010")
                canvas.drawRect(startX, startY, startX + stripeW, bounds.bottom, paint)
                paint.color = Color.BLACK
                canvas.drawRect(startX + stripeW, startY, startX + stripeW * 2f, bounds.bottom, paint)
                paint.color = Color.parseColor("#EF7D00")
                canvas.drawRect(startX + stripeW * 2f, startY, bounds.right, bounds.bottom, paint)
                paint.color = Color.parseColor("#EF7D00")
                canvas.drawCircle(startX + stripeW * 1.5f, startY - bounds.height() * 0.14f, bounds.height() * 0.08f, paint)
            }

            // --- Autres pays ---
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

    private fun drawHorizontalBands(canvas: Canvas, b: RectF, paint: Paint, bands: List<Pair<String, Float>>) {
        var top = b.top
        bands.forEachIndexed { index, (hex, ratio) ->
            val bottom = if (index == bands.lastIndex) b.bottom else top + b.height() * ratio
            paint.color = Color.parseColor(hex)
            canvas.drawRect(b.left, top, b.right, bottom + 0.5f, paint)
            top = bottom
        }
    }

    private fun drawLeftTriangle(canvas: Canvas, b: RectF, tipOffset: Float, color: Int, paint: Paint) {
        paint.color = color
        val tri = Path().apply {
            moveTo(b.left, b.top)
            lineTo(b.left + tipOffset, b.centerY())
            lineTo(b.left, b.bottom)
            close()
        }
        canvas.drawPath(tri, paint)
    }

    private fun drawDiagonalBand(canvas: Canvas, b: RectF, color: Int, thicknessRatio: Float, paint: Paint) {
        paint.color = color
        val dx = b.width() * thicknessRatio
        val dy = b.height() * thicknessRatio
        val path = Path().apply {
            moveTo(b.left, b.bottom - dy)
            lineTo(b.right - dx, b.top)
            lineTo(b.right, b.top)
            lineTo(b.right, b.top + dy)
            lineTo(b.left + dx, b.bottom)
            lineTo(b.left, boundsBottom(b))
            close()
        }
        canvas.drawPath(path, paint)
    }

    private fun boundsBottom(b: RectF): Float = b.bottom

    private fun drawCrescent(canvas: Canvas, cx: Float, cy: Float, r: Float, fgColor: Int, bgColor: Int, paint: Paint) {
        paint.color = fgColor
        canvas.drawCircle(cx, cy, r, paint)
        paint.color = bgColor
        canvas.drawCircle(cx + r * 0.28f, cy, r * 0.78f, paint)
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
