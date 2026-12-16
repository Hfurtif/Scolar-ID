package com.example.data.model

/**
 * Représente un pays sélectionnable lors de l'inscription de l'école,
 * avec son code ISO-2, son nom en français et son drapeau Unicode.
 */
data class CountryInfo(
    val code: String,
    val nameFr: String,
    val flagEmoji: String
)

object CountryCatalog {
    val countries: List<CountryInfo> = listOf(
        CountryInfo("FR", "France", "🇫🇷"),
        CountryInfo("CI", "Côte d'Ivoire", "🇨🇮"),
        CountryInfo("SN", "Sénégal", "🇸🇳"),
        CountryInfo("CM", "Cameroun", "🇨🇲"),
        CountryInfo("ML", "Mali", "🇲🇱"),
        CountryInfo("BF", "Burkina Faso", "🇧🇫"),
        CountryInfo("BJ", "Bénin", "🇧🇯"),
        CountryInfo("TG", "Togo", "🇹🇬"),
        CountryInfo("NE", "Niger", "🇳🇪"),
        CountryInfo("GN", "Guinée", "🇬🇳"),
        CountryInfo("GA", "Gabon", "🇬🇦"),
        CountryInfo("CG", "Congo", "🇨🇬"),
        CountryInfo("CD", "RD Congo", "🇨🇩"),
        CountryInfo("TD", "Tchad", "🇹🇩"),
        CountryInfo("CF", "République centrafricaine", "🇨🇫"),
        CountryInfo("MR", "Mauritanie", "🇲🇷"),
        CountryInfo("MG", "Madagascar", "🇲🇬"),
        CountryInfo("KM", "Comores", "🇰🇲"),
        CountryInfo("DJ", "Djibouti", "🇩🇯"),
        CountryInfo("BI", "Burundi", "🇧🇮"),
        CountryInfo("RW", "Rwanda", "🇷🇼"),
        CountryInfo("MA", "Maroc", "🇲🇦"),
        CountryInfo("DZ", "Algérie", "🇩🇿"),
        CountryInfo("TN", "Tunisie", "🇹🇳"),
        CountryInfo("BE", "Belgique", "🇧🇪"),
        CountryInfo("CH", "Suisse", "🇨🇭"),
        CountryInfo("LU", "Luxembourg", "🇱🇺"),
        CountryInfo("MC", "Monaco", "🇲🇨"),
        CountryInfo("CA", "Canada", "🇨🇦"),
        CountryInfo("HT", "Haïti", "🇭🇹"),
        CountryInfo("MU", "Maurice", "🇲🇺"),
        CountryInfo("SC", "Seychelles", "🇸🇨"),
        CountryInfo("GB", "Royaume-Uni", "🇬🇧"),
        CountryInfo("US", "États-Unis", "🇺🇸"),
        CountryInfo("DE", "Allemagne", "🇩🇪"),
        CountryInfo("ES", "Espagne", "🇪🇸"),
        CountryInfo("IT", "Italie", "🇮🇹"),
        CountryInfo("PT", "Portugal", "🇵🇹"),
    ).sortedBy { it.nameFr }

    fun findByCode(code: String?): CountryInfo {
        return countries.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: countries.first { it.code == "FR" }
    }
}
