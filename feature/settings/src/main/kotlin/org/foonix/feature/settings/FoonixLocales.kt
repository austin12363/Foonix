package org.foonix.feature.settings

data class FoonixLocaleOption(
    val tag: String,
    val endonym: String,
    val englishName: String,
)

/**
 * System Default + all 30 Fooyin v0.16.2 locales with endonyms.
 */
object FoonixLocales {
    val all: List<FoonixLocaleOption> = listOf(
        FoonixLocaleOption("", "System Default", "Follow device language"),
        FoonixLocaleOption("en", "English", "English"),
        FoonixLocaleOption("en-GB", "English (UK)", "English (United Kingdom)"),
        FoonixLocaleOption("de", "Deutsch", "German"),
        FoonixLocaleOption("fr", "Français", "French"),
        FoonixLocaleOption("es", "Español", "Spanish"),
        FoonixLocaleOption("it", "Italiano", "Italian"),
        FoonixLocaleOption("pt", "Português", "Portuguese"),
        FoonixLocaleOption("pt-BR", "Português (Brasil)", "Portuguese (Brazil)"),
        FoonixLocaleOption("nl", "Nederlands", "Dutch"),
        FoonixLocaleOption("pl", "Polski", "Polish"),
        FoonixLocaleOption("cs", "Čeština", "Czech"),
        FoonixLocaleOption("sk", "Slovenčina", "Slovak"),
        FoonixLocaleOption("hu", "Magyar", "Hungarian"),
        FoonixLocaleOption("ro", "Română", "Romanian"),
        FoonixLocaleOption("bg", "Български", "Bulgarian"),
        FoonixLocaleOption("ru", "Русский", "Russian"),
        FoonixLocaleOption("uk", "Українська", "Ukrainian"),
        FoonixLocaleOption("sv", "Svenska", "Swedish"),
        FoonixLocaleOption("da", "Dansk", "Danish"),
        FoonixLocaleOption("nb", "Norsk Bokmål", "Norwegian Bokmål"),
        FoonixLocaleOption("fi", "Suomi", "Finnish"),
        FoonixLocaleOption("el", "Ελληνικά", "Greek"),
        FoonixLocaleOption("tr", "Türkçe", "Turkish"),
        FoonixLocaleOption("he", "עברית", "Hebrew"),
        FoonixLocaleOption("ar", "العربية", "Arabic"),
        FoonixLocaleOption("ja", "日本語", "Japanese"),
        FoonixLocaleOption("ko", "한국어", "Korean"),
        FoonixLocaleOption("zh-CN", "简体中文", "Chinese (Simplified)"),
        FoonixLocaleOption("zh-TW", "繁體中文", "Chinese (Traditional)"),
        FoonixLocaleOption("vi", "Tiếng Việt", "Vietnamese"),
    )
}
