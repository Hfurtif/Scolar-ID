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
        description = "Bandeau supérieur, vague dorée, cadre photo institutionnel et bandeau bas."
    ),
    MODERN(
        displayName = "Moderne",
        description = "Fond illustré du bâtiment scolaire, QR code d'identification et badges modernes."
    );

    companion object {
        fun fromString(raw: String?): CardTemplateType {
            return entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CLASSIC
        }
    }
}
