package com.example.domain.card

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import com.example.data.model.SchoolProfileEntity
import java.util.Locale

/**
 * Rendu du Modèle 2 « Moderne » (Recto & Verso) au format CR80 (1011 × 638 px).
 */
internal class ModernCardTemplate(private val kit: CardDrawToolkit) {

    fun renderRecto(
        school: SchoolProfileEntity,
        spec: CardRenderSpec,
        clipRoundedCorners: Boolean
    ): Bitmap {
        val w = CardBitmapRenderer.CARD_WIDTH_PX.toFloat()
        val h = CardBitmapRenderer.CARD_HEIGHT_PX.toFloat()
        val bitmap = Bitmap.createBitmap(CardBitmapRenderer.CARD_WIDTH_PX, CardBitmapRenderer.CARD_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val primary = kit.parseColorSafe(school.primaryColorHex, Color.parseColor("#0F2744"))
        val accent = kit.parseColorSafe(spec.accentColorHex, Color.parseColor("#D4AF37"))
        val goldLight = kit.lighten(accent, 0.25f)

        canvas.save()
        if (clipRoundedCorners) {
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), CardBitmapRenderer.CORNER_RADIUS_PX, CardBitmapRenderer.CORNER_RADIUS_PX, Path.Direction.CW)
            })
        }

        // Fond clair moderne
        canvas.drawColor(Color.parseColor("#F8FAFD"))

        // Filigrane léger du logo de l'école à droite (uniquement si l'école a un logo)
        val logoBitmap = kit.loadBitmapSafe(school.logoPath)
        if (logoBitmap != null) {
            kit.drawCenteredWatermark(canvas, logoBitmap, RectF(610f, 175f, 955f, 515f), alpha = 22)
        }

        // En-tête bleu marine avec grande courbe dorée sur la droite
        val headerH = 128f
        canvas.drawRect(0f, 0f, w, headerH, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, headerH, primary, kit.darken(primary, 0.78f), Shader.TileMode.CLAMP)
        })

        // Courbe dorée balayant le côté droit de l'en-tête
        val goldSweep = Path().apply {
            moveTo(w * 0.62f, headerH)
            cubicTo(w * 0.78f, headerH * 0.85f, w * 0.84f, headerH * 0.12f, w, 0f)
            lineTo(w, headerH + 14f)
            cubicTo(w * 0.87f, headerH + 14f, w * 0.78f, headerH + 2f, w * 0.50f, headerH)
            close()
        }
        canvas.drawPath(goldSweep, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(w * 0.55f, 0f, w, headerH, goldLight, accent, Shader.TileMode.CLAMP)
        })
        // Filet doré horizontal prolongeant la courbe sous tout l'en-tête
        canvas.drawRect(0f, headerH - 5f, w, headerH + 1f, Paint().apply { color = accent })

        // Logo en haut à gauche
        val textStartX = if (logoBitmap != null) {
            val logoBadge = RectF(24f, 14f, 122f, 112f)
            canvas.drawRoundRect(logoBadge, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            canvas.drawRoundRect(logoBadge, 16f, 16f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = accent
                strokeWidth = 3f
            })
            kit.drawBitmapFitInside(canvas, logoBitmap, RectF(logoBadge.left + 6f, logoBadge.top + 6f, logoBadge.right - 6f, logoBadge.bottom - 6f))
            logoBitmap.recycle()
            142f
        } else {
            32f
        }

        // Drapeau discret en haut à droite
        val flagRect = RectF(w - 86f, 16f, w - 26f, 52f)
        FlagRenderer.drawFlag(canvas, school.countryCode, flagRect)

        // Nom de l'école & devise dans l'en-tête
        val schoolName = school.name.ifBlank { "ÉTABLISSEMENT SCOLAIRE" }.uppercase(Locale.FRENCH)
        kit.drawAutoFitText(
            canvas = canvas,
            text = schoolName,
            x = textStartX,
            baselineY = 52f,
            maxWidth = w - textStartX - 118f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(kit.sansTypeface, Typeface.BOLD)
                textSize = 29f
            },
            minTextSize = 16f
        )
        if (school.motto.isNotBlank()) {
            kit.drawAutoFitText(
                canvas = canvas,
                text = school.motto,
                x = textStartX,
                baselineY = 90f,
                maxWidth = w - textStartX - 160f,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = goldLight
                    typeface = Typeface.create(kit.sansTypeface, Typeface.ITALIC)
                    textSize = 19.5f
                },
                minTextSize = 12f
            )
        }

        // Photo encadrée d'or à gauche
        val photoRect = RectF(32f, 156f, 252f, 444f)
        kit.drawPhotoBox(
            canvas = canvas,
            photoPath = spec.photoPath,
            rect = photoRect,
            borderColor = accent,
            primaryColor = primary,
            cornerRadius = 14f
        )

        // 7 lignes fléchées sombres à droite
        val rowLeft = 276f
        val rowTotalW = w - rowLeft - 28f
        val tagW = 248f
        val rowH = 46.5f
        val rowGap = 8.5f
        var curTop = 152f

        spec.rectoFields.forEach { field ->
            kit.drawArrowTagRow(
                canvas = canvas,
                field = field,
                left = rowLeft,
                top = curTop,
                tagWidth = tagW,
                totalWidth = rowTotalW,
                rowHeight = rowH,
                primaryColor = primary,
                accentColor = accent
            )
            curTop += rowH + rowGap
        }

        // Bas de carte : slogan à gauche + ruban doré titre à droite
        val bottomTop = 556f
        canvas.drawLine(32f, bottomTop - 6f, w - 32f, bottomTop - 6f, Paint().apply {
            color = kit.withAlpha(accent, 140)
            strokeWidth = 2f
        })

        val bottomSlogan = school.motto
            .ifBlank { school.secondarySlogan }
            .ifBlank { school.footerExcellenceText }
        kit.drawAutoFitText(
            canvas = canvas,
            text = bottomSlogan,
            x = 34f,
            baselineY = bottomTop + 38f,
            maxWidth = 435f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primary
                typeface = Typeface.create(kit.serifTypeface, Typeface.ITALIC)
                textSize = 20f
            },
            minTextSize = 12f
        )

        val ribbonRect = RectF(492f, bottomTop + 6f, w - 28f, bottomTop + 58f)
        kit.drawGoldRibbonBanner(
            canvas = canvas,
            rect = ribbonRect,
            text = spec.cardTitle,
            accentColor = accent,
            primaryColor = primary
        )

        if (clipRoundedCorners) {
            kit.drawOuterCardStroke(canvas, w, h, CardBitmapRenderer.CORNER_RADIUS_PX)
        }
        canvas.restore()
        return bitmap
    }

    fun renderVerso(
        school: SchoolProfileEntity,
        spec: CardRenderSpec,
        clipRoundedCorners: Boolean
    ): Bitmap {
        val w = CardBitmapRenderer.CARD_WIDTH_PX.toFloat()
        val h = CardBitmapRenderer.CARD_HEIGHT_PX.toFloat()
        val bitmap = Bitmap.createBitmap(CardBitmapRenderer.CARD_WIDTH_PX, CardBitmapRenderer.CARD_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val primary = kit.parseColorSafe(school.primaryColorHex, Color.parseColor("#0F2744"))
        val accent = kit.parseColorSafe(spec.accentColorHex, Color.parseColor("#D4AF37"))
        val goldLight = kit.lighten(accent, 0.25f)
        val bgColor = Color.parseColor("#F8FAFD")

        canvas.save()
        if (clipRoundedCorners) {
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), CardBitmapRenderer.CORNER_RADIUS_PX, CardBitmapRenderer.CORNER_RADIUS_PX, Path.Direction.CW)
            })
        }

        canvas.drawColor(bgColor)

        // Photo du bâtiment de l'école en filigrane flouté à gauche UNIQUEMENT si fournie (sinon rien)
        kit.drawBlurredBuildingWatermarkLeft(
            canvas = canvas,
            buildingPhotoPath = school.buildingPhotoPath,
            targetRect = RectF(0f, 114f, w * 0.54f, h),
            fadeToColor = bgColor
        )

        // En-tête moderne bleu marine + courbe dorée à droite
        val headerH = 114f
        canvas.drawRect(0f, 0f, w, headerH, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, headerH, primary, kit.darken(primary, 0.80f), Shader.TileMode.CLAMP)
        })
        val goldSweep = Path().apply {
            moveTo(w * 0.66f, headerH)
            cubicTo(w * 0.80f, headerH * 0.82f, w * 0.86f, headerH * 0.14f, w, 0f)
            lineTo(w, headerH + 10f)
            lineTo(w * 0.55f, headerH)
            close()
        }
        canvas.drawPath(goldSweep, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(w * 0.60f, 0f, w, headerH, goldLight, accent, Shader.TileMode.CLAMP)
        })
        canvas.drawRect(0f, headerH - 4f, w, headerH + 1f, Paint().apply { color = accent })

        val logoBitmap = kit.loadBitmapSafe(school.logoPath)
        val textStartX = if (logoBitmap != null) {
            val logoBadge = RectF(24f, 12f, 108f, 96f)
            canvas.drawRoundRect(logoBadge, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            kit.drawBitmapFitInside(canvas, logoBitmap, RectF(logoBadge.left + 5f, logoBadge.top + 5f, logoBadge.right - 5f, logoBadge.bottom - 5f))
            126f
        } else {
            30f
        }

        // Drapeau discret en haut à droite
        val flagRect = RectF(w - 86f, 14f, w - 26f, 48f)
        FlagRenderer.drawFlag(canvas, school.countryCode, flagRect)

        val schoolName = school.name.ifBlank { "ÉTABLISSEMENT SCOLAIRE" }.uppercase(Locale.FRENCH)
        kit.drawAutoFitText(
            canvas = canvas,
            text = schoolName,
            x = textStartX,
            baselineY = 46f,
            maxWidth = w - textStartX - 114f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(kit.sansTypeface, Typeface.BOLD)
                textSize = 26f
            },
            minTextSize = 15f
        )
        val headerSlogan = school.secondarySlogan
            .ifBlank { school.motto }
            .ifBlank { "Apprendre aujourd'hui, réussir demain." }
        kit.drawAutoFitText(
            canvas = canvas,
            text = headerSlogan,
            x = textStartX,
            baselineY = 82f,
            maxWidth = w - textStartX - 140f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldLight
                typeface = Typeface.create(kit.sansTypeface, Typeface.ITALIC)
                textSize = 18.5f
            },
            minTextSize = 12f
        )

        // Lignes d'informations à gauche (étiquettes fléchées)
        val leftX = 30f
        val rowTotalW = 492f
        val tagW = 205f
        val rowH = 51f
        val rowGap = 11f
        var curTop = 136f

        spec.versoFields.forEach { field ->
            kit.drawArrowTagRow(
                canvas = canvas,
                field = field,
                left = leftX,
                top = curTop,
                tagWidth = tagW,
                totalWidth = rowTotalW,
                rowHeight = rowH,
                primaryColor = primary,
                accentColor = accent
            )
            curTop += rowH + rowGap
        }

        // Bas gauche : QR code encadré d'or + logo avec ruban + sceau circulaire doré avec étoile
        val qrRect = RectF(32f, 404f, 198f, 570f)
        kit.drawQrBox(
            canvas = canvas,
            qrContent = spec.qrContent,
            rect = qrRect,
            primaryColor = primary,
            accentColor = accent,
            cornerRadius = 12f
        )

        // Logo de l'école + mini ruban doré
        val emblemCenterX = 294f
        val emblemCard = RectF(228f, 406f, 360f, 524f)
        canvas.drawRoundRect(emblemCard, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(emblemCard, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = 2.4f
        })
        if (logoBitmap != null) {
            kit.drawBitmapFitInside(canvas, logoBitmap, RectF(emblemCard.left + 10f, emblemCard.top + 8f, emblemCard.right - 10f, emblemCard.bottom - 10f))
            logoBitmap.recycle()
        }
        val miniRibbonRect = RectF(emblemCenterX - 78f, 520f, emblemCenterX + 78f, 558f)
        kit.drawGoldRibbonBanner(
            canvas = canvas,
            rect = miniRibbonRect,
            text = school.academicYear.ifBlank { "SCOLAR-ID" },
            accentColor = accent,
            primaryColor = primary
        )

        // Sceau circulaire doré avec étoile
        kit.drawGoldCircleSealWithStar(
            canvas = canvas,
            cx = 448f,
            cy = 484f,
            radius = 52f,
            accentColor = accent,
            primaryColor = primary
        )

        // Bandeau diagonal avec la devise de l'école (haut-droite du corps)
        val diagRegion = RectF(542f, 134f, w - 26f, 230f)
        drawDiagonalMottoBand(
            canvas = canvas,
            region = diagRegion,
            motto = school.motto.ifBlank { headerSlogan },
            primaryColor = primary,
            accentColor = accent
        )

        // Boîte « SIGNATURE DE LA DIRECTION » à droite
        kit.drawSignatureBox(
            canvas = canvas,
            box = RectF(546f, 248f, w - 30f, 532f),
            signaturePath = school.signaturePath,
            directorTitle = school.directorTitle.ifBlank { "La Direction" },
            directorName = school.directorName,
            primaryColor = primary,
            accentColor = accent
        )

        // Date de validité sous la boîte de signature
        if (spec.expiryDate.isNotBlank()) {
            val validityRect = RectF(546f, 546f, w - 30f, 592f)
            canvas.drawRoundRect(
                validityRect,
                10f,
                10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = kit.withAlpha(primary, 20)
                }
            )
            canvas.drawRoundRect(
                validityRect,
                10f,
                10f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    color = accent
                    strokeWidth = 2.4f
                }
            )
            val validityPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primary
                typeface = Typeface.create(kit.sansTypeface, Typeface.BOLD)
                textSize = 18.5f
                textAlign = Paint.Align.CENTER
            }
            val validityBaseline = validityRect.centerY() - (validityPaint.descent() + validityPaint.ascent()) / 2f
            kit.drawAutoFitText(
                canvas = canvas,
                text = "Valable jusqu'au : ${spec.expiryDate}",
                x = validityRect.centerX(),
                baselineY = validityBaseline,
                maxWidth = validityRect.width() - 24f,
                paint = validityPaint,
                minTextSize = 10.5f
            )
        }

        // Mention discrète tout en bas
        val bottomNote = "Carte propriété de l'établissement${if (school.cityAddress.isNotBlank()) " • ${school.cityAddress}" else ""}"
        kit.drawAutoFitText(
            canvas = canvas,
            text = bottomNote,
            x = 32f,
            baselineY = h - 22f,
            maxWidth = w - 64f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                typeface = kit.sansTypeface
                textSize = 15.5f
            },
            minTextSize = 10.5f
        )

        if (clipRoundedCorners) {
            kit.drawOuterCardStroke(canvas, w, h, CardBitmapRenderer.CORNER_RADIUS_PX)
        }
        canvas.restore()
        return bitmap
    }

    private fun drawDiagonalMottoBand(
        canvas: Canvas,
        region: RectF,
        motto: String,
        primaryColor: Int,
        accentColor: Int
    ) {
        val goldLight = kit.lighten(accentColor, 0.25f)
        canvas.save()
        canvas.translate(region.centerX(), region.centerY())
        canvas.rotate(-5.5f)
        val halfW = region.width() * 0.48f
        val halfH = 26f
        val bandRect = RectF(-halfW, -halfH, halfW, halfH)
        canvas.drawRoundRect(bandRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(-halfW, 0f, halfW, 0f, primaryColor, kit.darken(primaryColor, 0.78f), Shader.TileMode.CLAMP)
        })
        canvas.drawRoundRect(bandRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accentColor
            strokeWidth = 3f
        })
        val mottoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = goldLight
            typeface = Typeface.create(kit.serifTypeface, Typeface.ITALIC)
            textSize = 19f
            textAlign = Paint.Align.CENTER
        }
        val baseline = -(mottoPaint.descent() + mottoPaint.ascent()) / 2f
        kit.drawAutoFitText(canvas, motto, 0f, baseline, bandRect.width() - 28f, mottoPaint, 11f)
        canvas.restore()
    }
}
