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
import com.example.data.model.CardTemplateType
import com.example.data.model.SchoolProfileEntity
import com.example.data.model.StudentEntity
import com.example.data.model.TeacherEntity
import java.io.File
import java.util.Locale

/**
 * Moteur de rendu haute définition (300 DPI, format CR80 : 85,6 × 54 mm -> 1011 × 638 px)
 * générant le Recto et le Verso des deux modèles de carte (« Classique » et « Moderne »)
 * pour les élèves (« CARTE D'IDENTITÉ SCOLAIRE ») et le personnel enseignant (« CARTE PROFESSIONNELLE »).
 *
 * Règle stricte : seul le logo importé par l'école est affiché sur les cartes.
 * Aucun logo générique ou par défaut n'est jamais dessiné.
 */
class CardBitmapRenderer(private val context: Context) {

    companion object {
        const val CARD_WIDTH_PX = 1011
        const val CARD_HEIGHT_PX = 638
        const val CORNER_RADIUS_PX = 36f
        private const val MAX_SOURCE_BITMAP_PX = 800
    }

    private data class CardField(
        val label: String,
        val value: String,
        val isMono: Boolean = false,
        val isBold: Boolean = false,
        val secondaryLabel: String? = null,
        val secondaryValue: String? = null
    )

    private data class CardRenderSpec(
        val accentColorHex: String,
        val photoPath: String?,
        val qrContent: String,
        val footerTitleClassic: String,
        val footerTitleModern: String,
        val rectoFieldsClassic: List<CardField>,
        val rectoFieldsModern: List<CardField>,
        val versoFields: List<CardField>
    )

    private val sansTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.plus_jakarta_sans) ?: Typeface.SANS_SERIF
    private val serifTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.playfair_display) ?: Typeface.SERIF
    private val monoTypeface: Typeface =
        ResourcesCompat.getFont(context, R.font.jetbrains_mono) ?: Typeface.MONOSPACE

    fun renderRecto(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildStudentSpec(school, student, classroomName)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> renderClassicRecto(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> renderModernRecto(school, spec, clipRoundedCorners)
        }
    }

    fun renderVerso(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildStudentSpec(school, student, classroomName)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> renderClassicVerso(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> renderModernVerso(school, spec, clipRoundedCorners)
        }
    }

    fun renderTeacherRecto(
        school: SchoolProfileEntity,
        teacher: TeacherEntity,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildTeacherSpec(school, teacher)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> renderClassicRecto(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> renderModernRecto(school, spec, clipRoundedCorners)
        }
    }

    fun renderTeacherVerso(
        school: SchoolProfileEntity,
        teacher: TeacherEntity,
        clipRoundedCorners: Boolean = true
    ): Bitmap {
        val spec = buildTeacherSpec(school, teacher)
        return when (CardTemplateType.fromString(school.cardTemplate)) {
            CardTemplateType.CLASSIC -> renderClassicVerso(school, spec, clipRoundedCorners)
            CardTemplateType.MODERN -> renderModernVerso(school, spec, clipRoundedCorners)
        }
    }

    private fun buildStudentSpec(
        school: SchoolProfileEntity,
        student: StudentEntity,
        classroomName: String
    ): CardRenderSpec {
        val upperLast = student.lastName.uppercase(Locale.FRENCH)
        return CardRenderSpec(
            accentColorHex = school.accentColorHex,
            photoPath = student.photoPath,
            qrContent = "MATRICULE:${student.matricule}|NOM:${student.lastName} ${student.firstName}|ECOLE:${school.name}",
            footerTitleClassic = "CARTE D'IDENTITÉ SCOLAIRE",
            footerTitleModern = "CARTE D'IDENTITÉ SCOLAIRE – Ensemble pour une éducation d'excellence",
            rectoFieldsClassic = listOf(
                CardField("NOM", upperLast, isBold = true),
                CardField("PRÉNOM", student.firstName, isBold = true),
                CardField("DATE ET LIEU DE NAISSANCE", student.birthDateAndPlace),
                CardField("CLASSE", classroomName, isBold = true),
                CardField(
                    label = "MATRICULE",
                    value = student.matricule,
                    isMono = true,
                    isBold = true,
                    secondaryLabel = "SEXE",
                    secondaryValue = student.sex
                ),
                CardField("CONTACT DES PARENTS", student.parentContact)
            ),
            rectoFieldsModern = listOf(
                CardField("Nom", upperLast, isBold = true),
                CardField("Prénom", student.firstName, isBold = true),
                CardField("Date et lieu de naissance", student.birthDateAndPlace),
                CardField("Classe", classroomName, isBold = true),
                CardField(
                    label = "Matricule",
                    value = student.matricule,
                    isMono = true,
                    isBold = true,
                    secondaryLabel = "Sexe",
                    secondaryValue = student.sex
                ),
                CardField("Contact des parents", student.parentContact)
            ),
            versoFields = listOf(
                CardField("ANNÉE SCOLAIRE", school.academicYear, isBold = true),
                CardField("MATRICULE", student.matricule, isMono = true, isBold = true),
                CardField("CLASSE", classroomName, isBold = true),
                CardField("CONTACT DES PARENTS", student.parentContact)
            )
        )
    }

    private fun buildTeacherSpec(
        school: SchoolProfileEntity,
        teacher: TeacherEntity
    ): CardRenderSpec {
        val upperLast = teacher.lastName.uppercase(Locale.FRENCH)
        val roleText = teacher.role.ifBlank { "Enseignant" }
        val subjectsText = teacher.subjects.ifBlank { "Toutes matières / Administration" }
        val fourthVerso = if (teacher.startDate.isNotBlank()) {
            CardField("EN SERVICE DEPUIS", teacher.startDate, isBold = true)
        } else {
            CardField("MATRICULE", teacher.matricule, isMono = true, isBold = true)
        }
        return CardRenderSpec(
            accentColorHex = school.teacherAccentColorHex.ifBlank { "#14532D" },
            photoPath = teacher.photoPath,
            qrContent = "MATRICULE:${teacher.matricule}|NOM:${teacher.lastName} ${teacher.firstName}|FONCTION:$roleText|ECOLE:${school.name}",
            footerTitleClassic = "CARTE PROFESSIONNELLE",
            footerTitleModern = "CARTE PROFESSIONNELLE – Ensemble pour une éducation d'excellence",
            rectoFieldsClassic = listOf(
                CardField("NOM", upperLast, isBold = true),
                CardField("PRÉNOM", teacher.firstName, isBold = true),
                CardField("FONCTION", roleText, isBold = true),
                CardField("MATIÈRE(S)", subjectsText),
                CardField(
                    label = "MATRICULE",
                    value = teacher.matricule,
                    isMono = true,
                    isBold = true,
                    secondaryLabel = "SEXE",
                    secondaryValue = teacher.sex
                )
            ),
            rectoFieldsModern = listOf(
                CardField("Nom", upperLast, isBold = true),
                CardField("Prénom", teacher.firstName, isBold = true),
                CardField("Fonction", roleText, isBold = true),
                CardField("Matière(s)", subjectsText),
                CardField(
                    label = "Matricule",
                    value = teacher.matricule,
                    isMono = true,
                    isBold = true,
                    secondaryLabel = "Sexe",
                    secondaryValue = teacher.sex
                )
            ),
            versoFields = listOf(
                CardField("ANNÉE SCOLAIRE", school.academicYear, isBold = true),
                CardField("TÉLÉPHONE", teacher.phone, isBold = true),
                CardField("DATE ET LIEU DE NAISSANCE", teacher.birthDateAndPlace),
                fourthVerso
            )
        )
    }

    // =========================================================================
    // MODÈLE 1 : CLASSIQUE (RECTO)
    // =========================================================================
    private fun renderClassicRecto(
        school: SchoolProfileEntity,
        spec: CardRenderSpec,
        clipRoundedCorners: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH_PX, CARD_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val primary = parseColorSafe(school.primaryColorHex, Color.parseColor("#0F2744"))
        val accent = parseColorSafe(spec.accentColorHex, Color.parseColor("#D4AF37"))

        val w = CARD_WIDTH_PX.toFloat()
        val h = CARD_HEIGHT_PX.toFloat()

        canvas.save()
        if (clipRoundedCorners) {
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), CORNER_RADIUS_PX, CORNER_RADIUS_PX, Path.Direction.CW)
            })
        }

        // Fond blanc cassé institutionnel
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FCFBF8") }
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Bandeau supérieur bleu marine (ou couleur principale)
        val headerBottom = 148f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, headerBottom, primary, darken(primary, 0.85f), Shader.TileMode.CLAMP)
        }
        val headerPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, headerBottom - 18f)
            cubicTo(w * 0.72f, headerBottom + 24f, w * 0.30f, headerBottom - 36f, 0f, headerBottom + 6f)
            close()
        }
        canvas.drawPath(headerPath, headerPaint)

        // Vague d'accent de séparation
        val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 9f
            color = accent
        }
        val wavePath = Path().apply {
            moveTo(0f, headerBottom + 6f)
            cubicTo(w * 0.30f, headerBottom - 36f, w * 0.72f, headerBottom + 24f, w, headerBottom - 18f)
        }
        canvas.drawPath(wavePath, wavePaint)

        // Logo de l'école à gauche (uniquement si importé)
        val logoBitmap = loadBitmapSafe(school.logoPath)
        val textStartX = if (logoBitmap != null) {
            val logoRect = RectF(28f, 18f, 134f, 124f)
            drawBitmapFitInside(canvas, logoBitmap, logoRect)
            logoBitmap.recycle()
            154f
        } else {
            34f
        }

        // Nom de l'école en majuscules, devise, téléphone
        val schoolNameText = school.name.ifBlank { "ÉTABLISSEMENT SCOLAIRE" }.uppercase(Locale.FRENCH)
        drawEllipsizedText(
            canvas = canvas,
            text = schoolNameText,
            x = textStartX,
            y = 56f,
            maxWidth = w - textStartX - 30f,
            paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(serifTypeface, Typeface.BOLD)
                textSize = 31f
            }
        )
        if (school.motto.isNotBlank()) {
            drawEllipsizedText(
                canvas = canvas,
                text = school.motto,
                x = textStartX,
                y = 92f,
                maxWidth = w - textStartX - 30f,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    typeface = Typeface.create(sansTypeface, Typeface.ITALIC)
                    textSize = 20f
                }
            )
        }
        if (school.phones.isNotBlank()) {
            drawEllipsizedText(
                canvas = canvas,
                text = "Tél. : ${school.phones}",
                x = textStartX,
                y = 121f,
                maxWidth = w - textStartX - 30f,
                paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(225, 255, 255, 255)
                    typeface = sansTypeface
                    textSize = 18f
                }
            )
        }

        // Grande photo à gauche encadrée avec la couleur d'accent
        val photoRect = RectF(34f, 184f, 294f, 514f)
        drawPhotoBox(canvas, spec.photoPath, photoRect, borderColor = accent, borderWidth = 6f, cornerRadius = 14f)

        // Champs à droite
        val fieldX = 330f
        val fieldMaxW = w - fieldX - 34f
        val fields = spec.rectoFieldsClassic
        var curY = if (fields.size <= 5) 212f else 204f
        val rowStep = if (fields.size <= 5) 66f else 55f

        fields.forEach { field ->
            if (!field.secondaryLabel.isNullOrBlank()) {
                drawLabelValueRow(
                    canvas = canvas,
                    label = field.label,
                    value = field.value,
                    x = fieldX,
                    baselineY = curY,
                    maxWidth = fieldMaxW * 0.68f,
                    primaryColor = primary,
                    isMono = field.isMono,
                    isValueBold = field.isBold
                )
                drawLabelValueRow(
                    canvas = canvas,
                    label = field.secondaryLabel,
                    value = field.secondaryValue.orEmpty(),
                    x = fieldX + fieldMaxW * 0.72f,
                    baselineY = curY,
                    maxWidth = fieldMaxW * 0.28f,
                    primaryColor = primary,
                    isMono = false,
                    isValueBold = true
                )
            } else {
                drawLabelValueRow(
                    canvas = canvas,
                    label = field.label,
                    value = field.value,
                    x = fieldX,
                    baselineY = curY,
                    maxWidth = fieldMaxW,
                    primaryColor = primary,
                    isMono = field.isMono,
                    isValueBold = field.isBold
                )
            }
            curY += rowStep
        }

        // Bandeau en bas + petit drapeau du pays
        val footerTop = h - 76f
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        canvas.drawRect(0f, footerTop, w, h, footerPaint)

        val footerTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = contrastTextColor(accent)
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = 26f
            letterSpacing = 0.08f
        }
        drawEllipsizedText(canvas, spec.footerTitleClassic, 34f, footerTop + 47f, w - 160f, footerTextPaint)

        val flagRect = RectF(w - 114f, footerTop + 14f, w - 34f, footerTop + 62f)
        FlagRenderer.drawFlag(canvas, school.countryCode, flagRect)

        if (clipRoundedCorners) {
            drawOuterCardStroke(canvas, w, h)
        }
        canvas.restore()
        return bitmap
    }

    // =========================================================================
    // MODÈLE 1 : CLASSIQUE (VERSO)
    // =========================================================================
    private fun renderClassicVerso(
        school: SchoolProfileEntity,
        spec: CardRenderSpec,
        clipRoundedCorners: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH_PX, CARD_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val primary = parseColorSafe(school.primaryColorHex, Color.parseColor("#0F2744"))
        val accent = parseColorSafe(spec.accentColorHex, Color.parseColor("#D4AF37"))

        val w = CARD_WIDTH_PX.toFloat()
        val h = CARD_HEIGHT_PX.toFloat()

        canvas.save()
        if (clipRoundedCorners) {
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), CORNER_RADIUS_PX, CORNER_RADIUS_PX, Path.Direction.CW)
            })
        }

        canvas.drawColor(Color.parseColor("#FCFBF8"))

        // Même en-tête que le recto
        val headerBottom = 136f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary }
        val headerPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(w, 0f)
            lineTo(w, headerBottom - 16f)
            cubicTo(w * 0.72f, headerBottom + 20f, w * 0.30f, headerBottom - 30f, 0f, headerBottom + 6f)
            close()
        }
        canvas.drawPath(headerPath, headerPaint)
        canvas.drawPath(
            Path().apply {
                moveTo(0f, headerBottom + 6f)
                cubicTo(w * 0.30f, headerBottom - 30f, w * 0.72f, headerBottom + 20f, w, headerBottom - 16f)
            },
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 8f
                color = accent
            }
        )

        val logoBitmap = loadBitmapSafe(school.logoPath)
        val textStartX = if (logoBitmap != null) {
            drawBitmapFitInside(canvas, logoBitmap, RectF(28f, 16f, 124f, 112f))
            142f
        } else {
            34f
        }

        drawEllipsizedText(
            canvas,
            school.name.ifBlank { "ÉTABLISSEMENT SCOLAIRE" }.uppercase(Locale.FRENCH),
            textStartX,
            54f,
            w - textStartX - 30f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(serifTypeface, Typeface.BOLD)
                textSize = 29f
            }
        )
        if (school.motto.isNotBlank()) {
            drawEllipsizedText(
                canvas,
                school.motto,
                textStartX,
                88f,
                w - textStartX - 30f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    typeface = Typeface.create(sansTypeface, Typeface.ITALIC)
                    textSize = 19f
                }
            )
        }
        if (school.phones.isNotBlank()) {
            drawEllipsizedText(
                canvas,
                "Tél. : ${school.phones}",
                textStartX,
                114f,
                w - textStartX - 30f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(225, 255, 255, 255)
                    typeface = sansTypeface
                    textSize = 17f
                }
            )
        }

        // Filigrane du logo en transparence au centre (uniquement si l'école a un logo)
        if (logoBitmap != null) {
            drawCenteredWatermark(canvas, logoBitmap, RectF(w * 0.30f, 175f, w * 0.70f, 510f), alpha = 28)
            logoBitmap.recycle()
        }

        // Informations clés à gauche
        val leftX = 42f
        val leftMaxW = 470f
        var y = 212f
        spec.versoFields.forEach { field ->
            drawLabelValueRow(
                canvas = canvas,
                label = field.label,
                value = field.value,
                x = leftX,
                baselineY = y,
                maxWidth = leftMaxW,
                primaryColor = primary,
                isMono = field.isMono,
                isValueBold = field.isBold
            )
            y += 74f
        }

        // Case « SIGNATURE DE LA DIRECTION » à droite
        val sigBox = RectF(552f, 198f, w - 40f, 502f)
        val sigBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
            style = Paint.Style.FILL
        }
        val sigBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accent
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        canvas.drawRoundRect(sigBox, 14f, 14f, sigBgPaint)
        canvas.drawRoundRect(sigBox, 14f, 14f, sigBorderPaint)

        val sigHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary }
        canvas.drawRoundRect(RectF(sigBox.left, sigBox.top, sigBox.right, sigBox.top + 48f), 12f, 12f, sigHeaderPaint)
        canvas.drawRect(sigBox.left, sigBox.top + 32f, sigBox.right, sigBox.top + 48f, sigHeaderPaint)

        val sigLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = 18f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("SIGNATURE DE LA DIRECTION", sigBox.centerX(), sigBox.top + 31f, sigLabelPaint)

        val sigBitmap = loadBitmapSafe(school.signaturePath)
        if (sigBitmap != null) {
            drawBitmapFitInside(canvas, sigBitmap, RectF(sigBox.left + 24f, sigBox.top + 62f, sigBox.right - 24f, sigBox.bottom - 72f))
            sigBitmap.recycle()
        }

        if (school.directorName.isNotBlank() || school.directorTitle.isNotBlank()) {
            drawEllipsizedText(
                canvas,
                school.directorTitle.ifBlank { "La Direction" },
                sigBox.left + 16f,
                sigBox.bottom - 40f,
                sigBox.width() - 32f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    typeface = sansTypeface
                    textSize = 17f
                }
            )
            drawEllipsizedText(
                canvas,
                school.directorName,
                sigBox.left + 16f,
                sigBox.bottom - 16f,
                sigBox.width() - 32f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = primary
                    typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                    textSize = 20f
                }
            )
        }

        // Mention en bas : « Cette carte est la propriété de l'établissement »
        val bottomBarTop = h - 72f
        canvas.drawRect(0f, bottomBarTop, w, h, Paint().apply { color = primary })
        canvas.drawRect(0f, bottomBarTop, w, bottomBarTop + 5f, Paint().apply { color = accent })

        drawEllipsizedText(
            canvas,
            "Cette carte est la propriété de l'établissement${if (school.cityAddress.isNotBlank()) " • ${school.cityAddress}" else ""}",
            34f,
            bottomBarTop + 44f,
            w - 68f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = sansTypeface
                textSize = 19f
            }
        )

        if (clipRoundedCorners) {
            drawOuterCardStroke(canvas, w, h)
        }
        canvas.restore()
        return bitmap
    }

    // =========================================================================
    // MODÈLE 2 : MODERNE (RECTO)
    // =========================================================================
    private fun renderModernRecto(
        school: SchoolProfileEntity,
        spec: CardRenderSpec,
        clipRoundedCorners: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH_PX, CARD_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val primary = parseColorSafe(school.primaryColorHex, Color.parseColor("#0F2744"))
        val accent = parseColorSafe(spec.accentColorHex, Color.parseColor("#D4AF37"))

        val w = CARD_WIDTH_PX.toFloat()
        val h = CARD_HEIGHT_PX.toFloat()

        canvas.save()
        if (clipRoundedCorners) {
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), CORNER_RADIUS_PX, CORNER_RADIUS_PX, Path.Direction.CW)
            })
        }

        // Fond blanc moderne + illustration subtile d'un bâtiment scolaire en transparence
        canvas.drawColor(Color.parseColor("#F8FAFD"))
        drawSchoolBuildingIllustration(canvas, w, h, primary)

        // En-tête bleu marine moderne avec accent
        val headerH = 128f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w, headerH, primary, lighten(primary, 0.14f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w, headerH, headerPaint)
        canvas.drawRect(0f, headerH - 6f, w, headerH, Paint().apply { color = accent })

        val logoBitmap = loadBitmapSafe(school.logoPath)
        val textStartX = if (logoBitmap != null) {
            drawBitmapFitInside(canvas, logoBitmap, RectF(26f, 16f, 118f, 108f))
            logoBitmap.recycle()
            136f
        } else {
            32f
        }

        // Drapeau du pays en haut à droite
        val flagRect = RectF(w - 106f, 22f, w - 26f, 70f)
        FlagRenderer.drawFlag(canvas, school.countryCode, flagRect)

        val schoolNameText = school.name.ifBlank { "ÉTABLISSEMENT SCOLAIRE" }.uppercase(Locale.FRENCH)
        drawEllipsizedText(
            canvas,
            schoolNameText,
            textStartX,
            54f,
            w - textStartX - 126f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                textSize = 29f
            }
        )
        if (school.motto.isNotBlank()) {
            drawEllipsizedText(
                canvas,
                school.motto,
                textStartX,
                92f,
                w - textStartX - 126f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = accent
                    typeface = Typeface.create(sansTypeface, Typeface.ITALIC)
                    textSize = 20f
                }
            )
        }

        // Photo à gauche (haut) + QR code en bas à gauche
        val photoRect = RectF(32f, 152f, 234f, 404f)
        drawPhotoBox(canvas, spec.photoPath, photoRect, borderColor = primary, borderWidth = 4f, cornerRadius = 16f)

        val qrSize = 148
        val qrBitmap = QrCodeGenerator.generate(spec.qrContent, sizePx = qrSize, foregroundColor = primary, backgroundColor = Color.WHITE)
        val qrBgRect = RectF(59f, 416f, 207f, 564f)
        canvas.drawRoundRect(qrBgRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })
        canvas.drawRoundRect(qrBgRect, 12f, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = accent
            strokeWidth = 3f
        })
        canvas.drawBitmap(qrBitmap, null, RectF(qrBgRect.left + 8f, qrBgRect.top + 8f, qrBgRect.right - 8f, qrBgRect.bottom - 8f), null)
        qrBitmap.recycle()

        // Champs à droite dans une carte translucide moderne
        val infoCardRect = RectF(262f, 150f, w - 28f, 558f)
        canvas.drawRoundRect(
            infoCardRect,
            18f,
            18f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(232, 255, 255, 255) }
        )
        canvas.drawRoundRect(
            infoCardRect,
            18f,
            18f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.argb(45, Color.red(primary), Color.green(primary), Color.blue(primary))
                strokeWidth = 2f
            }
        )

        val fx = infoCardRect.left + 22f
        val fMaxW = infoCardRect.width() - 44f
        val fields = spec.rectoFieldsModern
        var fy = if (fields.size <= 5) infoCardRect.top + 46f else infoCardRect.top + 36f
        val step = if (fields.size <= 5) 74f else 64f
        fields.forEach { field ->
            if (!field.secondaryLabel.isNullOrBlank()) {
                drawLabelValueRow(
                    canvas = canvas,
                    label = field.label,
                    value = field.value,
                    x = fx,
                    baselineY = fy,
                    maxWidth = fMaxW * 0.68f,
                    primaryColor = primary,
                    isMono = field.isMono,
                    isValueBold = field.isBold
                )
                drawLabelValueRow(
                    canvas = canvas,
                    label = field.secondaryLabel,
                    value = field.secondaryValue.orEmpty(),
                    x = fx + fMaxW * 0.72f,
                    baselineY = fy,
                    maxWidth = fMaxW * 0.28f,
                    primaryColor = primary,
                    isMono = false,
                    isValueBold = true
                )
            } else {
                drawLabelValueRow(
                    canvas = canvas,
                    label = field.label,
                    value = field.value,
                    x = fx,
                    baselineY = fy,
                    maxWidth = fMaxW,
                    primaryColor = primary,
                    isMono = field.isMono,
                    isValueBold = field.isBold
                )
            }
            fy += step
        }

        // Bandeau bas
        val footerTop = h - 62f
        canvas.drawRect(0f, footerTop, w, h, Paint().apply { color = primary })
        canvas.drawRect(0f, footerTop, w, footerTop + 5f, Paint().apply { color = accent })

        drawEllipsizedText(
            canvas,
            spec.footerTitleModern,
            28f,
            footerTop + 40f,
            w - 56f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                textSize = 20f
            }
        )

        if (clipRoundedCorners) {
            drawOuterCardStroke(canvas, w, h)
        }
        canvas.restore()
        return bitmap
    }

    // =========================================================================
    // MODÈLE 2 : MODERNE (VERSO)
    // =========================================================================
    private fun renderModernVerso(
        school: SchoolProfileEntity,
        spec: CardRenderSpec,
        clipRoundedCorners: Boolean
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(CARD_WIDTH_PX, CARD_HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val primary = parseColorSafe(school.primaryColorHex, Color.parseColor("#0F2744"))
        val accent = parseColorSafe(spec.accentColorHex, Color.parseColor("#D4AF37"))

        val w = CARD_WIDTH_PX.toFloat()
        val h = CARD_HEIGHT_PX.toFloat()

        canvas.save()
        if (clipRoundedCorners) {
            canvas.clipPath(Path().apply {
                addRoundRect(RectF(0f, 0f, w, h), CORNER_RADIUS_PX, CORNER_RADIUS_PX, Path.Direction.CW)
            })
        }

        canvas.drawColor(Color.parseColor("#F8FAFD"))

        // Barre supérieure fine moderne
        canvas.drawRect(0f, 0f, w, 24f, Paint().apply { color = primary })
        canvas.drawRect(0f, 24f, w, 30f, Paint().apply { color = accent })

        // Logo de l'école en filigrane au centre (uniquement si importé)
        val logoBitmap = loadBitmapSafe(school.logoPath)
        if (logoBitmap != null) {
            drawCenteredWatermark(canvas, logoBitmap, RectF(w * 0.28f, 130f, w * 0.72f, 500f), alpha = 24)
            logoBitmap.recycle()
        }

        // Étiquettes à gauche
        val badgeLeft = 36f
        val badgeRight = 520f
        val badgeH = 92f
        val gap = 18f
        var curTop = 64f

        spec.versoFields.forEach { field ->
            drawBlueBadgeField(
                canvas = canvas,
                label = field.label,
                value = field.value,
                left = badgeLeft,
                top = curTop,
                right = badgeRight,
                bottom = curTop + badgeH,
                primary = primary,
                accent = accent,
                isMono = field.isMono
            )
            curTop += badgeH + gap
        }

        // Signature de la direction à droite
        val sigBox = RectF(552f, 64f, w - 36f, 486f)
        canvas.drawRoundRect(sigBox, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(232, 255, 255, 255) })
        canvas.drawRoundRect(sigBox, 18f, 18f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = primary
            strokeWidth = 3f
        })

        val sigTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = primary
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = 20f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("SIGNATURE DE LA DIRECTION", sigBox.centerX(), sigBox.top + 42f, sigTitlePaint)
        canvas.drawLine(sigBox.left + 32f, sigBox.top + 56f, sigBox.right - 32f, sigBox.top + 56f, Paint().apply {
            color = accent
            strokeWidth = 3f
        })

        val sigBitmap = loadBitmapSafe(school.signaturePath)
        if (sigBitmap != null) {
            drawBitmapFitInside(canvas, sigBitmap, RectF(sigBox.left + 26f, sigBox.top + 74f, sigBox.right - 26f, sigBox.bottom - 80f))
            sigBitmap.recycle()
        }

        if (school.directorTitle.isNotBlank()) {
            drawEllipsizedText(
                canvas,
                school.directorTitle,
                sigBox.left + 18f,
                sigBox.bottom - 44f,
                sigBox.width() - 36f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#475569")
                    typeface = sansTypeface
                    textSize = 18f
                }
            )
        }
        if (school.directorName.isNotBlank()) {
            drawEllipsizedText(
                canvas,
                school.directorName,
                sigBox.left + 18f,
                sigBox.bottom - 18f,
                sigBox.width() - 36f,
                TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = primary
                    typeface = Typeface.create(sansTypeface, Typeface.BOLD)
                    textSize = 21f
                }
            )
        }

        // Pied de page : mention propriété / adresse à gauche + slogan de l'école en bas à droite
        val footerTop = h - 76f
        canvas.drawLine(36f, footerTop, w - 36f, footerTop, Paint().apply {
            color = Color.argb(60, Color.red(primary), Color.green(primary), Color.blue(primary))
            strokeWidth = 2f
        })

        drawEllipsizedText(
            canvas,
            "Cette carte est la propriété de l'établissement${if (school.cityAddress.isNotBlank()) " • ${school.cityAddress}" else ""}",
            36f,
            h - 32f,
            450f,
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#475569")
                typeface = sansTypeface
                textSize = 16f
            }
        )

        if (school.motto.isNotBlank()) {
            val sloganPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = primary
                typeface = Typeface.create(serifTypeface, Typeface.ITALIC)
                textSize = 21f
                textAlign = Paint.Align.RIGHT
            }
            val ellipsized = TextUtils.ellipsize(school.motto, sloganPaint, 470f, TextUtils.TruncateAt.END).toString()
            canvas.drawText(ellipsized, w - 36f, h - 32f, sloganPaint)
        }

        if (clipRoundedCorners) {
            drawOuterCardStroke(canvas, w, h)
        }
        canvas.restore()
        return bitmap
    }

    // =========================================================================
    // UTILITAIRES DE DESSIN
    // =========================================================================

    private fun drawPhotoBox(
        canvas: Canvas,
        photoPath: String?,
        rect: RectF,
        borderColor: Int,
        borderWidth: Float,
        cornerRadius: Float
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E2E8F0") }
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, bgPaint)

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
                textSize = 20f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("PHOTO", rect.centerX(), rect.centerY() - 8f, placeholderPaint)
            canvas.drawText("MANQUANTE", rect.centerX(), rect.centerY() + 18f, placeholderPaint)
        }

        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = borderColor
            strokeWidth = borderWidth
        }
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, strokePaint)
    }

    private fun drawLabelValueRow(
        canvas: Canvas,
        label: String,
        value: String,
        x: Float,
        baselineY: Float,
        maxWidth: Float,
        primaryColor: Int,
        isMono: Boolean = false,
        isValueBold: Boolean = false
    ) {
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = 15f
            letterSpacing = 0.05f
        }
        canvas.drawText(label, x, baselineY - 22f, labelPaint)

        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isValueBold) primaryColor else Color.parseColor("#0F172A")
            typeface = when {
                isMono -> Typeface.create(monoTypeface, Typeface.BOLD)
                isValueBold -> Typeface.create(sansTypeface, Typeface.BOLD)
                else -> sansTypeface
            }
            textSize = 22f
        }
        drawEllipsizedText(canvas, value.ifBlank { "—" }, x, baselineY + 4f, maxWidth, valuePaint)
    }

    private fun drawBlueBadgeField(
        canvas: Canvas,
        label: String,
        value: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        primary: Int,
        accent: Int,
        isMono: Boolean = false
    ) {
        val rect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(rect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = primary })
        canvas.drawRoundRect(
            RectF(left, top, left + 10f, bottom),
            6f,
            6f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent }
        )

        val accentLum = (0.299 * Color.red(accent) + 0.587 * Color.green(accent) + 0.114 * Color.blue(accent)) / 255.0
        val primaryLum = (0.299 * Color.red(primary) + 0.587 * Color.green(primary) + 0.114 * Color.blue(primary)) / 255.0
        val labelColor = if (kotlin.math.abs(accentLum - primaryLum) >= 0.25) accent else Color.WHITE

        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            typeface = Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = 15f
            letterSpacing = 0.06f
        }
        canvas.drawText(label, left + 26f, top + 32f, labelPaint)

        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = if (isMono) Typeface.create(monoTypeface, Typeface.BOLD) else Typeface.create(sansTypeface, Typeface.BOLD)
            textSize = 24f
        }
        drawEllipsizedText(canvas, value.ifBlank { "—" }, left + 26f, top + 68f, rect.width() - 44f, valuePaint)
    }

    private fun drawSchoolBuildingIllustration(canvas: Canvas, w: Float, h: Float, primary: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(18, Color.red(primary), Color.green(primary), Color.blue(primary))
            style = Paint.Style.FILL
        }
        val baseBottom = h - 62f
        val leftX = w * 0.42f
        canvas.drawRect(leftX, baseBottom - 180f, w - 36f, baseBottom, paint)
        val centerX = (leftX + w - 36f) / 2f
        val pediment = Path().apply {
            moveTo(centerX - 130f, baseBottom - 180f)
            lineTo(centerX, baseBottom - 250f)
            lineTo(centerX + 130f, baseBottom - 180f)
            close()
        }
        canvas.drawPath(pediment, paint)
        val colPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(24, 255, 255, 255)
        }
        for (i in 0..4) {
            val cx = leftX + 46f + i * 105f
            if (cx + 24f < w - 50f) {
                canvas.drawRect(cx, baseBottom - 150f, cx + 22f, baseBottom - 16f, colPaint)
            }
        }
    }

    private fun drawCenteredWatermark(canvas: Canvas, bitmap: Bitmap, targetArea: RectF, alpha: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            this.alpha = alpha
        }
        drawBitmapFitInside(canvas, bitmap, targetArea, paint)
    }

    private fun drawBitmapFitInside(canvas: Canvas, bitmap: Bitmap, target: RectF, paint: Paint? = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)) {
        val scale = minOf(target.width() / bitmap.width.toFloat(), target.height() / bitmap.height.toFloat())
        val drawW = bitmap.width * scale
        val drawH = bitmap.height * scale
        val left = target.centerX() - drawW / 2f
        val top = target.centerY() - drawH / 2f
        canvas.drawBitmap(bitmap, null, RectF(left, top, left + drawW, top + drawH), paint)
    }

    private fun drawBitmapCenterCrop(canvas: Canvas, bitmap: Bitmap, target: RectF) {
        val srcRatio = bitmap.width.toFloat() / bitmap.height.toFloat()
        val dstRatio = target.width() / target.height()
        val srcRect = if (srcRatio > dstRatio) {
            val cropW = (bitmap.height * dstRatio).toInt()
            val x = (bitmap.width - cropW) / 2
            Rect(x, 0, x + cropW, bitmap.height)
        } else {
            val cropH = (bitmap.width / dstRatio).toInt()
            val y = (bitmap.height - cropH) / 2
            Rect(0, y, bitmap.width, y + cropH)
        }
        canvas.drawBitmap(bitmap, srcRect, target, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun drawEllipsizedText(canvas: Canvas, text: String, x: Float, y: Float, maxWidth: Float, paint: TextPaint) {
        if (maxWidth <= 0f) return
        val ellipsized = TextUtils.ellipsize(text, paint, maxWidth, TextUtils.TruncateAt.END).toString()
        canvas.drawText(ellipsized, x, y, paint)
    }

    private fun drawOuterCardStroke(canvas: Canvas, w: Float, h: Float) {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(40, 15, 23, 42)
            strokeWidth = 2.5f
        }
        canvas.drawRoundRect(RectF(1.25f, 1.25f, w - 1.25f, h - 1.25f), CORNER_RADIUS_PX, CORNER_RADIUS_PX, stroke)
    }

    private fun loadBitmapSafe(path: String?, maxDimension: Int = MAX_SOURCE_BITMAP_PX): Bitmap? {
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
            val maxSide = maxOf(decoded.width, decoded.height)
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

    private fun parseColorSafe(hex: String, fallback: Int): Int {
        return runCatching { Color.parseColor(hex) }.getOrDefault(fallback)
    }

    private fun contrastTextColor(bgColor: Int): Int {
        val luminance = (0.299 * Color.red(bgColor) + 0.587 * Color.green(bgColor) + 0.114 * Color.blue(bgColor)) / 255.0
        return if (luminance > 0.62) Color.parseColor("#0F172A") else Color.WHITE
    }

    private fun darken(color: Int, factor: Float): Int {
        return Color.rgb(
            (Color.red(color) * factor).toInt().coerceIn(0, 255),
            (Color.green(color) * factor).toInt().coerceIn(0, 255),
            (Color.blue(color) * factor).toInt().coerceIn(0, 255)
        )
    }

    private fun lighten(color: Int, fraction: Float): Int {
        val r = (Color.red(color) + (255 - Color.red(color)) * fraction).toInt().coerceIn(0, 255)
        val g = (Color.green(color) + (255 - Color.green(color)) * fraction).toInt().coerceIn(0, 255)
        val b = (Color.blue(color) + (255 - Color.blue(color)) * fraction).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
