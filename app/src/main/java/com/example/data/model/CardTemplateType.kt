package com.example.data.model

/**
 * Modèles de carte scolaire recto-verso disponibles au format CR80 (85,6 × 54 mm).
 */
enum class CardTemplateType(
    val displayName: String,
    val description: String
) {
    CLASSIC(
        displayName = "Classique",
        description = "En-tête bleu et or, logo encadré étoilé, vague dorée, étiquettes foncées et QR code."
    ),
    MODERN(
        displayName = "Moderne",
        description = "Courbe dorée dynamique, étiquettes fléchées, ruban doré et sceau étoilé au verso."
    );

    companion object {
        fun fromString(raw: String?): CardTemplateType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLASSIC
        }
    }
}
