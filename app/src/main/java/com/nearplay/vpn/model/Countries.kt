package com.nearplay.vpn.model

data class Country(val code: String, val nameAr: String, val region: Region)

/** قائمة الدول المتاحة للاختيار (أشهر أماكن السيرفرات) */
object Countries {
    val all: List<Country> = listOf(
        // الشرق الأوسط
        Country("EG", "مصر", Region.ME),
        Country("SA", "السعودية", Region.ME),
        Country("AE", "الإمارات", Region.ME),
        Country("QA", "قطر", Region.ME),
        Country("KW", "الكويت", Region.ME),
        Country("BH", "البحرين", Region.ME),
        Country("OM", "عُمان", Region.ME),
        Country("JO", "الأردن", Region.ME),
        Country("LB", "لبنان", Region.ME),
        Country("IQ", "العراق", Region.ME),
        Country("TR", "تركيا", Region.ME),
        // أفريقيا
        Country("MA", "المغرب", Region.AF),
        Country("DZ", "الجزائر", Region.AF),
        Country("TN", "تونس", Region.AF),
        Country("LY", "ليبيا", Region.AF),
        Country("SD", "السودان", Region.AF),
        Country("ZA", "جنوب أفريقيا", Region.AF),
        Country("NG", "نيجيريا", Region.AF),
        Country("KE", "كينيا", Region.AF),
        // أوروبا
        Country("NL", "هولندا", Region.EU),
        Country("PL", "بولندا", Region.EU),
        Country("DE", "ألمانيا", Region.EU),
        Country("FR", "فرنسا", Region.EU),
        Country("GB", "بريطانيا", Region.EU),
        Country("IT", "إيطاليا", Region.EU),
        Country("ES", "إسبانيا", Region.EU),
        Country("PT", "البرتغال", Region.EU),
        Country("BE", "بلجيكا", Region.EU),
        Country("LU", "لوكسمبورغ", Region.EU),
        Country("CH", "سويسرا", Region.EU),
        Country("AT", "النمسا", Region.EU),
        Country("SE", "السويد", Region.EU),
        Country("NO", "النرويج", Region.EU),
        Country("FI", "فنلندا", Region.EU),
        Country("DK", "الدنمارك", Region.EU),
        Country("IE", "أيرلندا", Region.EU),
        Country("CZ", "التشيك", Region.EU),
        Country("HU", "المجر", Region.EU),
        Country("RO", "رومانيا", Region.EU),
        Country("BG", "بلغاريا", Region.EU),
        Country("GR", "اليونان", Region.EU),
        Country("CY", "قبرص", Region.EU),
        Country("RS", "صربيا", Region.EU),
        Country("LT", "ليتوانيا", Region.EU),
        Country("LV", "لاتفيا", Region.EU),
        Country("EE", "إستونيا", Region.EU),
        Country("UA", "أوكرانيا", Region.EU),
        Country("RU", "روسيا", Region.EU),
        // آسيا
        Country("GE", "جورجيا", Region.AS),
        Country("AM", "أرمينيا", Region.AS),
        Country("AZ", "أذربيجان", Region.AS),
        Country("KZ", "كازاخستان", Region.AS),
        Country("PK", "باكستان", Region.AS),
        Country("IN", "الهند", Region.AS),
        Country("SG", "سنغافورة", Region.AS),
        Country("MY", "ماليزيا", Region.AS),
        Country("ID", "إندونيسيا", Region.AS),
        Country("TH", "تايلاند", Region.AS),
        Country("VN", "فيتنام", Region.AS),
        Country("PH", "الفلبين", Region.AS),
        Country("HK", "هونغ كونغ", Region.AS),
        Country("TW", "تايوان", Region.AS),
        Country("JP", "اليابان", Region.AS),
        Country("KR", "كوريا الجنوبية", Region.AS),
        // الأمريكتين وأوقيانوسيا
        Country("US", "أمريكا", Region.NA),
        Country("CA", "كندا", Region.NA),
        Country("MX", "المكسيك", Region.NA),
        Country("BR", "البرازيل", Region.SA),
        Country("AR", "الأرجنتين", Region.SA),
        Country("CL", "تشيلي", Region.SA),
        Country("CO", "كولومبيا", Region.SA),
        Country("AU", "أستراليا", Region.OC),
        Country("NZ", "نيوزيلندا", Region.OC),
    )

    private val byCode = all.associateBy { it.code }

    fun find(code: String?): Country? = code?.let { byCode[it.uppercase()] }

    /** اسم الدولة بالعربي، ولو مش في القائمة نرجع الاسم اللي جاي من السيرفر */
    fun label(server: Server): String =
        find(server.country)?.nameAr ?: server.countryName.ifBlank { server.country }
}
