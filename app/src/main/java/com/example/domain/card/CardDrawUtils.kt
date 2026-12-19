package com.example.domain.card

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.res.ResourcesCompat
import com.example.R
import java.io.File
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

internal sealed interface CardFieldKind {
    data class TextValue(
        val value: String,
        val isMono: Boolean = false,
        val isBold: Boolean = false
    ) : CardFieldKind

    data class SexChoice(
        val selectedSex: String
    ) : CardFieldKind
}

internal data class CardField(
    val label: String,
    val kind: CardFieldKind
)

internal data class CardRenderSpec(
    val isTeacher: Boolean,
    val accentColorHex: String,
    val photoPath: String?,
    val qrContent: String,
    val cardTitle: String,
    val expiryDate: String = "",
    val rectoFields: List<CardField>,
    val versoFields: List<CardField>
)

internal class CardDrawToolkit(context: Context) {

    val sansTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
    val serifTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.playfair_display) ?: Typeface.SERIF
    val monoTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE

    fun drawAutoFitText(
        canvas: Canvas,
        text: String,
        x: Float,
        baselineY: Float,
        maxWidth: Float,
        paint: TextPaint,
        minTextSize: Float = 11f
    ) {
        if (maxWidth <= 2f || text.isEmpty()) return
        val working = TextPaint(paint)
        while (working.textSize > minTextSize && working.measureText(text) > maxWidth) {
            working.textSize = (working.textSize - 0.75f).coerceAtLeast(minTextSize)
        }
        val finalText = if (working.measureText(text) > maxWidth) {
            TextUtils.ellipsize(text, working, maxWidth, TextUtils.TruncateAt.END).toString()
        } else {
            text
        }
        canvas.drawText(finalText, x, baselineY, working)
    }

    fun drawStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        outerRadius: Float,
        fillColor: Int,
        strokeColor: Int? = null,
        strokeWidth: Float = 1.5f
    ) {
        val path = Path()
        val innerRadius = outerRadius * 0.40f
        for (i in 0 until 10) {
            val angle = Math.toRadians((i * 36 - 90).toDouble())
            val r = if (i % 2 == 0) outerRadius else innerRadius
            val px = cx + (r * cos(angle)).toFloat()
            val py = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        })
        if (strokeColor != null) {
            canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = strokeColor
                this.strokeWidth = strokeWidth
            })
        }
    }

    /**
     * Cadre ornemental doré avec étoile au sommet contenant uniquement le logo importé par l'école.
     */
    fun drawOrnamentalGoldFrameWithStar(
        canvas: Canvas,
        bounds: RectF,
        logoBitmap: Bitmap?,
        accentColor: Int,
        primaryColor: Int
    ) {
        val goldDark = darken(accentColor, 0.76f)
        val goldLight = lighten(accentColor, 0.35f)

        // Lueur / bordure extérieure en losange arrondi / blason ornemental
        val outerRect = RectF(bounds.left, bounds.top + 8f, bounds.right, bounds.bottom)
        val corner = outerRect.width() * 0.20f

        canvas.drawRoundRect(
            RectF(outerRect.left - 3f, outerRect.top - 3f, outerRect.right + 3f, outerRect.bottom + 3f),
            corner + 3f,
            corner + 3f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    outerRect.left,
                    outerRect.top,
                    outerRect.right,
                    outerRect.bottom,
                    goldLight,
                    goldDark,
                    Shader.TileMode.CLAMP
                )
            }
        )

        // Fond intérieur clair pour contraster le logo de l'école
        val innerRect = RectF(outerRect.left + 4.5f, outerRect.top + 4.5f, outerRect.right - 4.5f, outerRect.bottom - 4.5f)
        canvas.drawRoundRect(
            innerRect,
            (corner - 2f).coerceAtLeast(6f),
            (corner - 2f).coerceAtLeast(6f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        )

        // Double liseré doré intérieur
        canvas.drawRoundRect(
            RectF(innerRect.left + 3f, innerRect.top + 3f, innerRect.right - 3f, innerRect.bottom - 3f),
            (corner - 5f).coerceAtLeast(4f),
            (corner - 5f).coerceAtLeast(4f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = accentColor
                strokeWidth = 1.6f
            }
        )

        // Logo de l'école (aucun logo par défaut si absent)
        if (logoBitmap != null) {
            val logoTarget = RectF(innerRect.left + 7f, innerRect.top + 7f, innerRect.right - 7f, innerRect.bottom - 7f)
            drawBitmapFitInside(canvas, logoBitmap, logoTarget)
        }

        // Médaillon étoilé doré au sommet
        val starCy = outerRect.top + 1f
        val starCx = outerRect.centerX()
        canvas.drawCircle(starCx, starCy, 13f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor })
        canvas.drawCircle(starCx, starCy, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = goldLight
            strokeWidth = 2f
        })
        drawStar(canvas, starCx, starCy, 9f, goldLight, goldDark, 1f)
    }

    /**
     * Sceau circulaire doré avec étoile centrale pour le verso du modèle Moderne.
     */
    fun drawGoldCircleSealWithStar(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        accentColor: Int,
        primaryColor: Int
    ) {
        val goldLight = lighten(accentColor, 0.28f)
        val goldDark = darken(accentColor, 0.72f)

        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius, goldLight, goldDark, Shader.TileMode.CLAMP)
        })
        canvas.drawCircle(cx, cy, radius * 0.86f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.WHITE
            strokeWidth = 2f
        })
        canvas.drawCircle(cx, cy, radius * 0.74f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primaryColor
        })
        canvas.drawCircle(cx, cy, radius * 0.70f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeWidth = 1.8f
        })
        drawStar(canvas, cx, cy, radius * 0.44f, goldLight, goldDark, 1.2f)
    }

    /**
     * Ruban doré ornemental (ex. « CARTE D'IDENTITÉ SCOLAIRE » ou « CARTE PROFESSIONNELLE »).
     */
    fun drawGoldRibbonBanner(
        canvas: Canvas,
        rect: RectF,
        text: String,
        accentColor: Int,
        primaryColor: Int
    ) {
        val goldLight = lighten(accentColor, 0.25f)
        val goldDark = darken(accentColor, 0.75f)
        val notch = rect.height() * 0.28f

        // Queue arrière sombre pour effet relief
        val tailOffset = 7f
        val leftTail = Path().apply {
            moveTo(rect.left + 10f, rect.top + tailOffset)
            lineTo(rect.left - 12f, rect.top + tailOffset)
            lineTo(rect.left - 2f, rect.centerY() + tailOffset * 0.5f)
            lineTo(rect.left - 12f, rect.bottom + tailOffset)
            lineTo(rect.left + 10f, rect.bottom + tailOffset)
            close()
        }
        canvas.drawPath(leftTail, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = goldDark })

        val ribbonPath = Path().apply {
            moveTo(rect.left, rect.top)
            lineTo(rect.right - notch, rect.top)
            lineTo(rect.right, rect.centerY())
            lineTo(rect.right - notch, rect.bottom)
            lineTo(rect.left, rect.bottom)
            lineTo(rect.left + notch * 0.55f, rect.centerY())
            close()
        }
        canvas.drawPath(ribbonPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, goldLight, accentColor, Shader.TileMode.CLAMP)
        })
        canvas.drawPath(ribbonPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = goldDark
            strokeWidth = 2.2f
        })

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = contrastTextColor(accentColor, preferredDark = primaryColor)
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = rect.height() * 0.44f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.05f
        }
        val baseline = rect.centerY() - (labelPaint.descent() + labelPaint.ascent()) / 2f
        drawAutoFitText(
            canvas = canvas,
            text = text,
            x = rect.centerX() - notch * 0.1f,
            baselineY = baseline,
            maxWidth = rect.width() - notch * 1.8f,
            paint = labelPaint,
            minTextSize = 11f
        )
    }

    /**
     * Ligne Modèle 1 (Classique) : étiquette pilule foncée + case blanche de valeur (ou cases M / F).
     */
    fun drawDarkPillRow(
        canvas: Canvas,
        field: CardField,
        left: Float,
        top: Float,
        pillWidth: Float,
        totalWidth: Float,
        rowHeight: Float,
        primaryColor: Int,
        accentColor: Int
    ) {
        val right = left + totalWidth
        val bottom = top + rowHeight
        val radius = 10f

        // Conteneur global blanc avec fine bordure
        val fullRect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(fullRect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
        })
        canvas.drawRoundRect(fullRect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = withAlpha(primaryColor, 72)
            strokeWidth = 1.6f
        })

        // Pilule foncée à gauche
        val pillRect = RectF(left, top, left + pillWidth, bottom)
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(fullRect, radius, radius, Path.Direction.CW) })
        canvas.drawRect(pillRect, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(pillRect.left, pillRect.top, pillRect.right, pillRect.bottom, primaryColor, darken(primaryColor, 0.80f), Shader.TileMode.CLAMP)
        })
        // Liseré doré vertical à droite de l'étiquette
        canvas.drawRect(pillRect.right - 3.5f, pillRect.top, pillRect.right, pillRect.bottom, Paint().apply { color = accentColor })
        canvas.restore()

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = (rowHeight * 0.38f).coerceIn(13f, 18.5f)
        }
        val labelBaseline = fullRect.centerY() - (labelPaint.descent() + labelPaint.ascent()) / 2f
        drawAutoFitText(
            canvas = canvas,
            text = "${field.label} :",
            x = pillRect.left + 12f,
            baselineY = labelBaseline,
            maxWidth = pillWidth - 22f,
            paint = labelPaint,
            minTextSize = 10.5f
        )

        val valueStart = pillRect.right + 14f
        val valueMaxW = right - valueStart - 12f
        when (val kind = field.kind) {
            is CardFieldKind.SexChoice -> {
                drawSexCheckboxes(
                    canvas = canvas,
                    startX = valueStart,
                    centerY = fullRect.centerY(),
                    boxSize = (rowHeight * 0.56f).coerceIn(18f, 26f),
                    selectedSex = kind.selectedSex,
                    primaryColor = primaryColor,
                    accentColor = accentColor
                )
            }
            is CardFieldKind.TextValue -> {
                val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (kind.isBold) darken(primaryColor, 0.82f) else Color.parseColor("#0F172A")
                    typeface = when {
                        kind.isMono -> Typeface.create(monoTypeface, Typeface.BOLD)
                        kind.isBold -> Typeface.create(sansTypeface, Typeface.BOLD)
                        else -> sansTypeface
                    }
                    textSize = (rowHeight * 0.43f).coerceIn(15f, 22f)
                }
                val valBaseline = fullRect.centerY() - (valPaint.descent() + valPaint.ascent()) / 2f
                drawAutoFitText(
                    canvas = canvas,
                    text = kind.value.ifBlank { "—" },
                    x = valueStart,
                    baselineY = valBaseline,
                    maxWidth = valueMaxW,
                    paint = valPaint,
                    minTextSize = 11f
                )
            }
        }
    }

    /**
     * Ligne Modèle 2 (Moderne) : étiquette fléchée sombre + valeur nette (ou cases M / F).
     */
    fun drawArrowTagRow(
        canvas: Canvas,
        field: CardField,
        left: Float,
        top: Float,
        tagWidth: Float,
        totalWidth: Float,
        rowHeight: Float,
        primaryColor: Int,
        accentColor: Int
    ) {
        val right = left + totalWidth
        val bottom = top + rowHeight
        val tip = rowHeight * 0.36f

        // Fond léger arrondi de la ligne
        val rowRect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(rowRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(236, 255, 255, 255)
        })
        canvas.drawRoundRect(rowRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = withAlpha(primaryColor, 48)
            strokeWidth = 1.4f
        })

        // Étiquette fléchée sombre à gauche
        val tagEnd = left + tagWidth
        val arrowPath = Path().apply {
            moveTo(left + 6f, top)
            lineTo(tagEnd - tip, top)
            lineTo(tagEnd, (top + bottom) / 2f)
            lineTo(tagEnd - tip, bottom)
            lineTo(left + 6f, bottom)
            quadTo(left, bottom, left, bottom - 6f)
            lineTo(left, top + 6f)
            quadTo(left, top, left + 6f, top)
            close()
        }
        canvas.drawPath(arrowPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(left, top, tagEnd, bottom, primaryColor, darken(primaryColor, 0.78f), Shader.TileMode.CLAMP)
        })
        // Trait doré fin sur la pointe de la flèche
        val tipEdge = Path().apply {
            moveTo(tagEnd - tip, top)
            lineTo(tagEnd, (top + bottom) / 2f)
            lineTo(tagEnd - tip, bottom)
        }
        canvas.drawPath(tipEdge, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeWidth = 3f
            strokeJoin = Paint.Join.ROUND
        })

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = (rowHeight * 0.37f).coerceIn(13f, 18f)
        }
        val labelBaseline = rowRect.centerY() - (labelPaint.descent() + labelPaint.ascent()) / 2f
        drawAutoFitText(
            canvas = canvas,
            text = "${field.label} :",
            x = left + 12f,
            baselineY = labelBaseline,
            maxWidth = tagWidth - tip - 14f,
            paint = labelPaint,
            minTextSize = 10f
        )

        val valueStart = tagEnd + 14f
        val valueMaxW = right - valueStart - 12f
        when (val kind = field.kind) {
            is CardFieldKind.SexChoice -> {
                drawSexCheckboxes(
                    canvas = canvas,
                    startX = valueStart,
                    centerY = rowRect.centerY(),
                    boxSize = (rowHeight * 0.56f).coerceIn(18f, 26f),
                    selectedSex = kind.selectedSex,
                    primaryColor = primaryColor,
                    accentColor = accentColor
                )
            }
            is CardFieldKind.TextValue -> {
                val valPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (kind.isBold) darken(primaryColor, 0.85f) else Color.parseColor("#0F172A")
                    typeface = when {
                        kind.isMono -> Typeface.create(monoTypeface, Typeface.BOLD)
                        kind.isBold -> Typeface.create(sansTypeface, Typeface.BOLD)
                        else -> sansTypeface
                    }
                    textSize = (rowHeight * 0.43f).coerceIn(14.5f, 21.5f)
                }
                val valBaseline = rowRect.centerY() - (valPaint.descent() + valPaint.ascent()) / 2f
                drawAutoFitText(
                    canvas = canvas,
                    text = kind.value.ifBlank { "—" },
                    x = valueStart,
                    baselineY = valBaseline,
                    maxWidth = valueMaxW,
                    paint = valPaint,
                    minTextSize = 11f
                )
            }
        }
    }

    /**
     * Affiche les deux options « M » et « F » dans la ligne Sexe : l'option active est cochée/remplie,
     * l'autre (ou les deux si vide) reste une case blanche vide.
     */
    private fun drawSexCheckboxes(
        canvas: Canvas,
        startX: Float,
        centerY: Float,
        boxSize: Float,
        selectedSex: String,
        primaryColor: Int,
        accentColor: Int
    ) {
        val cleanSex = selectedSex.trim().uppercase()
        drawSingleSexOption(
            canvas = canvas,
            x = startX,
            centerY = centerY,
            boxSize = boxSize,
            label = "M",
            checked = cleanSex == "M",
            primaryColor = primaryColor,
            accentColor = accentColor
        )
        drawSingleSexOption(
            canvas = canvas,
            x = startX + boxSize + 58f,
            centerY = centerY,
            boxSize = boxSize,
            label = "F",
            checked = cleanSex == "F",
            primaryColor = primaryColor,
            accentColor = accentColor
        )
    }

    private fun drawSingleSexOption(
        canvas: Canvas,
        x: Float,
        centerY: Float,
        boxSize: Float,
        label: String,
        checked: Boolean,
        primaryColor: Int,
        accentColor: Int
    ) {
        val boxRect = RectF(x, centerY - boxSize / 2f, x + boxSize, centerY + boxSize / 2f)
        if (checked) {
            canvas.drawRoundRect(boxRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primaryColor })
            canvas.drawRoundRect(boxRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = accentColor
                strokeWidth = 2f
            })
            val checkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = 3f
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val checkPath = Path().apply {
                moveTo(boxRect.left + boxSize * 0.22f, boxRect.centerY() + boxSize * 0.02f)
                lineTo(boxRect.left + boxSize * 0.43f, boxRect.bottom - boxSize * 0.24f)
                lineTo(boxRect.right - boxSize * 0.20f, boxRect.top + boxSize * 0.24f)
            }
            canvas.drawPath(checkPath, checkPaint)
        } else {
            canvas.drawRoundRect(boxRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            canvas.drawRoundRect(boxRect, 5f, 5f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = withAlpha(primaryColor, 160)
                strokeWidth = 2f
            })
        }

        val letterPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (checked) darken(primaryColor, 0.85f) else Color.parseColor("#334155")
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = (boxSize * 0.84f).coerceIn(15f, 22f)
        }
        val baseline = centerY - (letterPaint.descent() + letterPaint.ascent()) / 2f
        canvas.drawText(label, boxRect.right + 9f, baseline, letterPaint)
    }

    fun drawPhotoBox(
        canvas: Canvas,
        photoPath: String?,
        rect: RectF,
        borderColor: Int,
        primaryColor: Int,
        cornerRadius: Float
    ) {
        val goldDark = darken(borderColor, 0.78f)
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
        })

        val photoBitmap = loadBitmapSafe(photoPath)
        if (photoBitmap != null) {
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW) })
            drawBitmapCenterCrop(canvas, photoBitmap, rect)
            canvas.restore()
            photoBitmap.recycle()
        } else {
            val placeholderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                textSize = 18f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("PHOTO", rect.centerX(), rect.centerY() - 8f, placeholderPaint)
            canvas.drawText("MANQUANTE", rect.centerX(), rect.centerY() + 18f, placeholderPaint)
        }

        // Double cadre doré ornemental
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor
            strokeWidth = 5.5f
        })
        canvas.drawRoundRect(
            RectF(rect.left - 3f, rect.top - 3f, rect.right + 3f, rect.bottom + 3f),
            cornerRadius + 2f,
            cornerRadius + 2f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = goldDark
                strokeWidth = 1.6f
            }
        )
        canvas.drawRoundRect(
            RectF(rect.left + 3.5f, rect.top + 3.5f, rect.right - 3.5f, rect.bottom - 3.5f),
            (cornerRadius - 3f).coerceAtLeast(4f),
            (cornerRadius - 3f).coerceAtLeast(4f),
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = withAlpha(primaryColor, 90)
                strokeWidth = 1.2f
            }
        )
    }

    fun drawQrBox(
        canvas: Canvas,
        qrContent: String,
        rect: RectF,
        primaryColor: Int,
        accentColor: Int,
        cornerRadius: Float = 10f
    ) {
        val qrSizePx = rect.width().toInt().coerceIn(96, 220)
        val qrBitmap = QrCodeGenerator.generate(
            content = qrContent,
            sizePx = qrSizePx,
            foregroundColor = darken(primaryColor, 0.72f),
            backgroundColor = Color.WHITE
        )
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeWidth = 3.2f
        })
        val pad = 7f
        canvas.drawBitmap(
            qrBitmap,
            null,
            RectF(rect.left + pad, rect.top + pad, rect.right - pad, rect.bottom - pad),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )
        qrBitmap.recycle()
    }

    fun drawSignatureBox(
        canvas: Canvas,
        box: RectF,
        signaturePath: String?,
        directorTitle: String,
        directorName: String,
        primaryColor: Int,
        accentColor: Int
    ) {
        canvas.drawRoundRect(box, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(232, 255, 255, 255)
        })
        canvas.drawRoundRect(box, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeWidth = 3f
        })

        // En-tête de la boîte de signature
        val headerH = 44f
        canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(box, 14f, 14f, Path.Direction.CW) })
        canvas.drawRect(box.left, box.top, box.right, box.top + headerH, Paint().apply { color = primaryColor })
        canvas.drawRect(box.left, box.top + headerH - 3f, box.right, box.top + headerH, Paint().apply { color = accentColor })
        canvas.restore()

        val sigHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = 17f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
        }
        drawAutoFitText(
            canvas = canvas,
            text = "SIGNATURE DE LA DIRECTION",
            x = box.centerX(),
            baselineY = box.top + 28f,
            maxWidth = box.width() - 20f,
            paint = sigHeaderPaint,
            minTextSize = 12f
        )

        val sigBitmap = loadBitmapSafe(signaturePath)
        if (sigBitmap != null) {
            drawBitmapFitInside(
                canvas = canvas,
                bitmap = sigBitmap,
                target = RectF(box.left + 20f, box.top + headerH + 10f, box.right - 20f, box.bottom - 64f)
            )
            sigBitmap.recycle()
        }

        if (directorTitle.isNotBlank()) {
            drawAutoFitText(
                canvas = canvas,
                text = directorTitle,
                x = box.left + 16f,
                baselineY = box.bottom - 38f,
                maxWidth = box.width() - 32f,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    typeface = sansTypeface
                    textSize = 16.5f
                },
                minTextSize = 11f
            )
        }
        if (directorName.isNotBlank()) {
            drawAutoFitText(
                canvas = canvas,
                text = directorName,
                x = box.left + 16f,
                baselineY = box.bottom - 14f,
                maxWidth = box.width() - 32f,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = primaryColor
                    typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                    textSize = 19.5f
                },
                minTextSize = 12f
            )
        }
    }

    /**
     * Filigrane flouté de la photo réelle du bâtiment à gauche (uniquement si importée par l'école).
     * Si [buildingPhotoPath] est nul ou absent, rien n'est dessiné.
     */
    fun drawBlurredBuildingWatermarkLeft(
        canvas: Canvas,
        buildingPhotoPath: String?,
        targetRect: RectF,
        fadeToColor: Int
    ) {
        val src = loadBitmapSafe(buildingPhotoPath, maxDimension = 560) ?: return
        val tinyW = 64
        val tinyH = ((src.height.toFloat() / src.width.toFloat()) * tinyW).toInt().coerceIn(28, 64)
        val tiny = Bitmap.createScaledBitmap(src, tinyW, tinyH, true)
        src.recycle()

        val smooth = Bitmap.createScaledBitmap(tiny, targetRect.width().toInt().coerceAtLeast(64), targetRect.height().toInt().coerceAtLeast(64), true)
        if (tiny !== smooth) tiny.recycle()

        canvas.save()
        canvas.clipRect(targetRect)
        val alphaPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 58
        }
        drawBitmapCenterCrop(canvas, smooth, targetRect, alphaPaint)
        smooth.recycle()

        // Dégradé horizontal doux vers le fond de la carte pour une intégration discrète
        val fadePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                targetRect.left,
                targetRect.centerY(),
                targetRect.right,
                targetRect.centerY(),
                intArrayOf(
                    Color.argb(35, Color.red(fadeToColor), Color.green(fadeToColor), Color.blue(fadeToColor)),
                    Color.argb(165, Color.red(fadeToColor), Color.green(fadeToColor), Color.blue(fadeToColor)),
                    fadeToColor
                ),
                floatArrayOf(0f, 0.58f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(targetRect, fadePaint)
        canvas.restore()
    }

    fun drawCenteredWatermark(canvas: Canvas, bitmap: Bitmap, targetArea: RectF, alpha: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha
        }
        drawBitmapFitInside(canvas, bitmap, targetArea, paint)
    }

    fun drawBitmapFitInside(
        canvas: Canvas,
        bitmap: Bitmap,
        target: RectF,
        paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    ) {
        val scale = min(target.width() / bitmap.width.toFloat(), target.height() / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = target.centerX() - drawW / 2f
        val top = target.centerY() - drawH / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
    }

    private fun drawBitmapCenterCrop(
        canvas: Canvas,
        bitmap: Bitmap,
        target: RectF,
        paint: Paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    ) {
        val srcRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        val dstRatio = target.width() / target.height()
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (bitmap.height * dstRatio).toInt().coerceAtLeast(1)
            val x = ((bitmap.width - cropW) / 2).coerceAtLeast(0)
            Rect(x, 0, (x + cropW).coerceAtMost(bitmap.width), bitmap.height)
        } else {
            val cropH = (bitmap.width / dstRatio).toInt().coerceAtLeast(1)
            val y = ((bitmap.height - cropH) / 2).coerceAtLeast(0)
            Rect(0, y, bitmap.width, (y + cropH).coerceAtMost(bitmap.height))
        }
        canvas.drawBitmap(bitmap, srcRect, target, paint)
    }

    fun drawOuterCardStroke(canvas: Canvas, w: Float, h: Float, cornerRadius: Float) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(42, 15, 23, 42)
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(RectF(1.25f, 1.25f, w - 1.25f, h - 1.25f), cornerRadius, cornerRadius, stroke)
    }

    fun loadBitmapSafe(path: String?, maxDimension: Int = 800): Bitmap? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            val srcW = bounds.outWidth
            val srcH = bounds.outHeight
            if (srcW <= 0 || srcH <= 0) return@runCatching null

            var sampleSize = 1
            while (srcW / sampleSize > maxDimension || srcH / sampleSize > maxDimension) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(file.absolutePath, decodeOpts) ?: return@runCatching null
            val maxSide = max(decoded.width, decoded.height)
            if (maxSide > maxDimension) {
                val scale = maxDimension.toFloat() / maxSide.toFloat()
                val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
                val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
                if (scaled !== decoded) {
                    decoded.recycle()
                }
                scaled
            } else {
                decoded
            }
        }.getOrNull()
    }

    fun parseColorSafe(hex: String, fallback: Int): Int =
        runCatching { Color.parseColor(hex) }.getOrDefault(fallback)

    fun contrastTextColor(bgColor: Int, preferredDark: Int = Color.parseColor("#0F172A")): Int {
        val luminance = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor)) / 255.0
        return if (luminance > 0.60) preferredDark else Color.WHITE
    }

    fun darken(color: Int, factor: Float): Int = Color.rgb(
        (Color.red(color) * factor).toInt().coerceIn(0, 255),
        (Color.green(color) * factor).toInt().coerceIn(0, 255),
        (Color.blue(color) * factor).toInt().coerceIn(0, 255)
    )

    fun lighten(color: Int, fraction: Float): Int = Color.rgb(
        (Color.red(color) + (255 - Color.red(color)) * fraction).toInt().coerceIn(0, 255),
        (Color.green(color) + (255 - Color.green(color)) * fraction).toInt().coerceIn(0, 255),
        (Color.blue(color) + (255 - Color.blue(color)) * fraction).toInt().coerceIn(0, 255)
    )

    fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
}
