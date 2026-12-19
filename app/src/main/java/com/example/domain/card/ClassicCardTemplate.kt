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
 * Rendu du Modèle 1 « Classique » (Recto & Verso) au format CR80 (1011 × 638 px).
 */
internal class ClassicCardTemplate(private val kit: CardDrawToolkit) {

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

        // Fond blanc cassé institutionnel
        canvas.drawColor(Color.parseColor("#FDFBF7"))

        // En-tête bleu marine + vague dorée de séparation
        val headerBottom = 144f
        val headerPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, headerBottom - 16f)
            cubicTo(w * 0.72f, headerBottom + 24f, w * 0.32f, headerBottom - 34f, 0f, headerBottom + 4f)
            close()
        }
        canvas.drawPath(headerPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, headerBottom, primary, kit.darken(primary, 0.80f), Shader.TileMode.CLAMP)
        })

        // Double vague dorée
        val wavePath = Path().apply {
            moveTo(0f, headerBottom + 4f)
            cubicTo(w * 0.32f, headerBottom - 34f, w * 0.72f, headerBottom + 24f, w, headerBottom - 16f)
        }
        canvas.drawPath(wavePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 9.5f
            color = accent
        })
        canvas.drawPath(wavePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            color = goldLight
        })

        // Logo de l'école dans un cadre ornemental doré avec étoile
        val logoBitmap = kit.loadBitmapSafe(school.logoPath)
        val logoBox = RectF(26f, 10f, 142f, 128f)
        kit.drawOrnamentalGoldFrameWithStar(
            canvas = canvas,
            bounds = logoBox,
            logoBitmap = logoBitmap,
            accentColor = accent,
            primaryColor = primary
        )
        logoBitmap?.recycle()

        // Drapeau discret dans le coin supérieur droit de l'en-tête
        val flagRect = RectF(w - 88f, 16f, w - 26f, 52f)
        FlagRenderer.drawFlag(canvas, school.countryCode, flagRect)

        // Badge titre discret à droite sous le drapeau
        val badgeW = 248f
        val badgeRect = RectF(w - badgeW - 26f, 62f, w - 26f, 94f)
        canvas.drawRoundRect(badgeRect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = kit.contrastTextColor(accent, preferredDark = primary)
            typeface = Typeface.create(kit.sansTypeface, Typeface.BOLD)
            textSize = 14f
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.04f
        }
        val badgeBase = badgeRect.centerY() - (badgePaint.descent() + badgePaint.ascent()) / 2f
        kit.drawAutoFitText(canvas, spec.cardTitle, badgeRect.centerX(), badgeBase, badgeRect.width() - 16f, badgePaint, 10f)

        // Nom de l'école en majuscules & devise en italique doré
        val textStartX = logoBox.right + 20f
        val schoolNameMaxW = w - textStartX - 108f
        val schoolName = school.name.ifBlank { "ÉTABLISSEMENT SCOLAIRE" }.uppercase(Locale.FRENCH)
        kit.drawAutoFitText(
            canvas = canvas,
            text = schoolName,
            x = textStartX,
            baselineY = 50f,
            maxWidth = schoolNameMaxW,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(kit.serifTypeface, Typeface.BOLD)
                textSize = 29f
            },
            minTextSize = 16f
        )
        if (school.motto.isNotBlank()) {
            kit.drawAutoFitText(
                canvas = canvas,
                text = school.motto,
                x = textStartX,
                baselineY = 86f,
                maxWidth = w - textStartX - badgeW - 44f,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = goldLight
                    typeface = Typeface.create(kit.sansTypeface, Typeface.ITALIC)
                    textSize = 19f
                },
                minTextSize = 12f
            )
        }

        // Photo portrait encadrée d'or à gauche + QR code en bas à gauche
        val photoRect = RectF(32f, 166f, 240f, 418f)
        kit.drawPhotoBox(
            canvas = canvas,
            photoPath = spec.photoPath,
            rect = photoRect,
            borderColor = accent,
            primaryColor = primary,
            cornerRadius = 12f
        )

        val qrRect = RectF(70f, 430f, 202f, 562f)
        kit.drawQrBox(
            canvas = canvas,
            qrContent = spec.qrContent,
            rect = qrRect,
            primaryColor = primary,
            accentColor = accent,
            cornerRadius = 10f
        )

        // 7 lignes à droite : étiquette foncée + case blanche
        val rowLeft = 266f
        val rowTotalW = w - rowLeft - 28f
        val pillW = 248f
        val rowH = 47f
        val rowGap = 8.5f
        var curTop = 164f

        spec.rectoFields.forEach { field ->
            kit.drawDarkPillRow(
                canvas = canvas,
                field = field,
                left = rowLeft,
                top = curTop,
                pillWidth = pillW,
                totalWidth = rowTotalW,
                rowHeight = rowH,
                primaryColor = primary,
                accentColor = accent
            )
            curTop += rowH + rowGap
        }

        // Bandeau inférieur : nom de l'école, téléphone, mention d'excellence modifiable
        val footerTop = h - 62f
        canvas.drawRect(0f, footerTop, w, h, Paint().apply { color = primary })
        canvas.drawRect(0f, footerTop, w, footerTop + 5f, Paint().apply { color = accent })

        val footerCenterY = footerTop + 37f
        val excellenceText = school.footerExcellenceText.ifBlank { "Ensemble pour une éducation d'excellence" }
        val phoneText = if (school.phones.isNotBlank()) "Tél. : ${school.phones}" else ""

        // Gauche : nom de l'école
        kit.drawAutoFitText(
            canvas = canvas,
            text = schoolName,
            x = 28f,
            baselineY = footerCenterY,
            maxWidth = 310f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(kit.sansTypeface, Typeface.BOLD)
                textSize = 17f
            },
            minTextSize = 11f
        )

        // Milieu : téléphone si présent
        if (phoneText.isNotBlank()) {
            kit.drawAutoFitText(
                canvas = canvas,
                text = phoneText,
                x = 468f,
                baselineY = footerCenterY,
                maxWidth = 230f,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(235, 255, 255, 255)
                    typeface = kit.sansTypeface
                    textSize = 16.5f
                    textAlign = Paint.Align.CENTER
                },
                minTextSize = 11f
            )
        }

        // Droite : mention d'excellence modifiable
        kit.drawAutoFitText(
            canvas = canvas,
            text = excellenceText,
            x = w - 28f,
            baselineY = footerCenterY,
            maxWidth = if (phoneText.isNotBlank()) 375f else 560f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldLight
                typeface = Typeface.create(kit.serifTypeface, Typeface.ITALIC)
                textSize = 17.5f
                textAlign = Paint.Align.RIGHT
            },
            minTextSize = 11f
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

        canvas.save()
        if (clipRoundedCorners) {
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), CardBitmapRenderer.CORNER_RADIUS_PX, CardBitmapRenderer.CORNER_RADIUS_PX, Path.Direction.CW)
            })
        }

        canvas.drawColor(Color.parseColor("#FDFBF7"))

        // En-tête bleu marine & vague dorée
        val headerBottom = 128f
        val headerPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, headerBottom - 14f)
            cubicTo(w * 0.72f, headerBottom + 20f, w * 0.30f, headerBottom - 28f, 0f, headerBottom + 4f)
            close()
        }
        canvas.drawPath(headerPath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, headerBottom, primary, kit.darken(primary, 0.80f), Shader.TileMode.CLAMP)
        })
        val wavePath = Path().apply {
            moveTo(0f, headerBottom + 4f)
            cubicTo(w * 0.30f, headerBottom - 28f, w * 0.72f, headerBottom + 20f, w, headerBottom - 14f)
        }
        canvas.drawPath(wavePath, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 8.5f
            color = accent
        })

        val logoBitmap = kit.loadBitmapSafe(school.logoPath)
        val logoBox = RectF(26f, 10f, 128f, 112f)
        kit.drawOrnamentalGoldFrameWithStar(
            canvas = canvas,
            bounds = logoBox,
            logoBitmap = logoBitmap,
            accentColor = accent,
            primaryColor = primary
        )

        // Drapeau discret dans le coin supérieur droit
        val flagRect = RectF(w - 88f, 16f, w - 26f, 52f)
        FlagRenderer.drawFlag(canvas, school.countryCode, flagRect)

        val textStartX = logoBox.right + 20f
        val schoolName = school.name.ifBlank { "ÉTABLISSEMENT SCOLAIRE" }.uppercase(Locale.FRENCH)
        kit.drawAutoFitText(
            canvas = canvas,
            text = schoolName,
            x = textStartX,
            baselineY = 48f,
            maxWidth = w - textStartX - 108f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(kit.serifTypeface, Typeface.BOLD)
                textSize = 27f
            },
            minTextSize = 15f
        )

        val secondarySlogan = school.secondarySlogan
            .ifBlank { school.motto }
            .ifBlank { "Apprendre aujourd'hui, réussir demain." }
        kit.drawAutoFitText(
            canvas = canvas,
            text = secondarySlogan,
            x = textStartX,
            baselineY = 84f,
            maxWidth = w - textStartX - 108f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldLight
                typeface = Typeface.create(kit.sansTypeface, Typeface.ITALIC)
                textSize = 19f
            },
            minTextSize = 12f
        )

        // Filigrane discret du logo de l'école au centre
        if (logoBitmap != null) {
            kit.drawCenteredWatermark(canvas, logoBitmap, RectF(w * 0.30f, 165f, w * 0.70f, 525f), alpha = 24)
            logoBitmap.recycle()
        }

        // Lignes d'informations à gauche (étiquette foncée + case blanche)
        val leftX = 32f
        val rowTotalW = 508f
        val pillW = 212f
        val rowH = 60f
        val rowGap = 24f
        var curTop = 172f

        spec.versoFields.forEach { field ->
            kit.drawDarkPillRow(
                canvas = canvas,
                field = field,
                left = leftX,
                top = curTop,
                pillWidth = pillW,
                totalWidth = rowTotalW,
                rowHeight = rowH,
                primaryColor = primary,
                accentColor = accent
            )
            curTop += rowH + rowGap
        }

        // Date de validité sous les champs du verso
        if (spec.expiryDate.isNotBlank()) {
            val validityRect = RectF(leftX, 502f, leftX + rowTotalW, 550f)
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
                textSize = 19.5f
                textAlign = Paint.Align.CENTER
            }
            val validityBaseline = validityRect.centerY() - (validityPaint.descent() + validityPaint.ascent()) / 2f
            kit.drawAutoFitText(
                canvas = canvas,
                text = "Valable jusqu'au : ${spec.expiryDate}",
                x = validityRect.centerX(),
                baselineY = validityBaseline,
                maxWidth = validityRect.width() - 28f,
                paint = validityPaint,
                minTextSize = 11f
            )
        }

        // Boîte « SIGNATURE DE LA DIRECTION » à droite
        kit.drawSignatureBox(
            canvas = canvas,
            box = RectF(568f, 172f, w - 32f, 518f),
            signaturePath = school.signaturePath,
            directorTitle = school.directorTitle.ifBlank { "La Direction" },
            directorName = school.directorName,
            primaryColor = primary,
            accentColor = accent
        )

        // Bandeau inférieur : logo de l'école + slogan du bandeau bas modifiable
        val bottomBarTop = h - 68f
        canvas.drawRect(0f, bottomBarTop, w, h, Paint().apply { color = primary })
        canvas.drawRect(0f, bottomBarTop, w, bottomBarTop + 5f, Paint().apply { color = accent })

        val footerLogo = kit.loadBitmapSafe(school.logoPath)
        val sloganStartX = if (footerLogo != null) {
            val badgeRect = RectF(28f, bottomBarTop + 11f, 76f, bottomBarTop + 59f)
            canvas.drawRoundRect(badgeRect, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
            kit.drawBitmapFitInside(canvas, footerLogo, RectF(badgeRect.left + 4f, badgeRect.top + 4f, badgeRect.right - 4f, badgeRect.bottom - 4f))
            footerLogo.recycle()
            92f
        } else {
            32f
        }

        val bottomSlogan = school.footerBottomSlogan.ifBlank { "Une école, un avenir meilleur." }
        kit.drawAutoFitText(
            canvas = canvas,
            text = bottomSlogan,
            x = sloganStartX,
            baselineY = bottomBarTop + 43f,
            maxWidth = w - sloganStartX - 32f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = goldLight
                typeface = Typeface.create(kit.serifTypeface, Typeface.ITALIC)
                textSize = 22f
            },
            minTextSize = 13f
        )

        if (clipRoundedCorners) {
            kit.drawOuterCardStroke(canvas, w, h, CardBitmapRenderer.CORNER_RADIUS_PX)
        }
        canvas.restore()
        return bitmap
    }
}
