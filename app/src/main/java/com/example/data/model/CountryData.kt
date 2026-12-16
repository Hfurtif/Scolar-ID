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
        // Tous les 54 pays d'Afrique
        CountryInfo("ZA", "Afrique du Sud", "🇿🇦"),
        CountryInfo("DZ", "Algérie", "🇩🇿"),
        CountryInfo("AO", "Angola", "🇦🇴"),
        CountryInfo("BJ", "Bénin", "🇧🇯"),
        CountryInfo("BW", "Botswana", "🇧🇼"),
        CountryInfo("BF", "Burkina Faso", "🇧🇫"),
        CountryInfo("BI", "Burundi", "🇧🇮"),
        CountryInfo("CV", "Cabo Verde (Cap-Vert)", "🇨🇻"),
        CountryInfo("CM", "Cameroun", "🇨🇲"),
        CountryInfo("KM", "Comores", "🇰🇲"),
        CountryInfo("CG", "Congo", "🇨🇬"),
        CountryInfo("CI", "Côte d'Ivoire", "🇨🇮"),
        CountryInfo("DJ", "Djibouti", "🇩🇯"),
        CountryInfo("EG", "Égypte", "🇪🇬"),
        CountryInfo("ER", "Érythrée", "🇪🇷"),
        CountryInfo("SZ", "Eswatini", "🇸🇿"),
        CountryInfo("ET", "Éthiopie", "🇪🇹"),
        CountryInfo("GA", "Gabon", "🇬🇦"),
        CountryInfo("GM", "Gambie", "🇬🇲"),
        CountryInfo("GH", "Ghana", "🇬🇭"),
        CountryInfo("GN", "Guinée", "🇬🇳"),
        CountryInfo("GW", "Guinée-Bissau", "🇬🇼"),
        CountryInfo("GQ", "Guinée équatoriale", "🇬🇶"),
        CountryInfo("KE", "Kenya", "🇰🇪"),
        CountryInfo("LS", "Lesotho", "🇱🇸"),
        CountryInfo("LR", "Liberia", "🇱🇷"),
        CountryInfo("LY", "Libye", "🇱🇾"),
        CountryInfo("MG", "Madagascar", "🇲🇬"),
        CountryInfo("MW", "Malawi", "🇲🇼"),
        CountryInfo("ML", "Mali", "🇲🇱"),
        CountryInfo("MA", "Maroc", "🇲🇦"),
        CountryInfo("MU", "Maurice", "🇲🇺"),
        CountryInfo("MR", "Mauritanie", "🇲🇷"),
        CountryInfo("MZ", "Mozambique", "🇲🇿"),
        CountryInfo("NA", "Namibie", "🇳🇦"),
        CountryInfo("NE", "Niger", "🇳🇪"),
        CountryInfo("NG", "Nigeria", "🇳🇬"),
        CountryInfo("UG", "Ouganda", "🇺🇬"),
        CountryInfo("CD", "RD Congo", "🇨🇩"),
        CountryInfo("CF", "République centrafricaine", "🇨🇫"),
        CountryInfo("RW", "Rwanda", "🇷🇼"),
        CountryInfo("ST", "Sao Tomé-et-Principe", "🇸🇹"),
        CountryInfo("SN", "Sénégal", "🇸🇳"),
        CountryInfo("SC", "Seychelles", "🇸🇨"),
        CountryInfo("SL", "Sierra Leone", "🇸🇱"),
        CountryInfo("SO", "Somalie", "🇸🇴"),
        CountryInfo("SD", "Soudan", "🇸🇩"),
        CountryInfo("SS", "Soudan du Sud", "🇸🇸"),
        CountryInfo("TZ", "Tanzanie", "🇹🇿"),
        CountryInfo("TD", "Tchad", "🇹🇩"),
        CountryInfo("TG", "Togo", "🇹🇬"),
        CountryInfo("TN", "Tunisie", "🇹🇳"),
        CountryInfo("ZM", "Zambie", "🇿🇲"),
        CountryInfo("ZW", "Zimbabwe", "🇿🇼"),
        // Autres pays francophones et internationaux
        CountryInfo("DE", "Allemagne", "🇩🇪"),
        CountryInfo("BE", "Belgique", "🇧🇪"),
        CountryInfo("CA", "Canada", "🇨🇦"),
        CountryInfo("ES", "Espagne", "🇪🇸"),
        CountryInfo("US", "États-Unis", "🇺🇸"),
        CountryInfo("FR", "France", "🇫🇷"),
        CountryInfo("HT", "Haïti", "🇭🇹"),
        CountryInfo("IT", "Italie", "🇮🇹"),
        CountryInfo("LU", "Luxembourg", "🇱🇺"),
        CountryInfo("MC", "Monaco", "🇲🇨"),
        CountryInfo("PT", "Portugal", "🇵🇹"),
        CountryInfo("GB", "Royaume-Uni", "🇬🇧"),
        CountryInfo("CH", "Suisse", "🇨🇭")
    ).sortedBy { it.nameFr }

    fun findByCode(code: String?): CountryInfo {
        return countries.firstOrNull { it.code.equals(code, ignoreCase = true) }
            ?: countries.first { it.code == "FR" }
    }
}
