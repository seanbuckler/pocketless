package app.pocketless.phone.data

/** Models offered in settings. Haiku is the default: fastest replies, lowest cost per question. */
enum class ClaudeModel(val apiId: String, val label: String, val blurb: String) {
    HAIKU("claude-haiku-5-5", "Haiku 5.5", "Fastest and cheapest. Best for quick questions."),
    SONNET("claude-sonnet-5-5", "Sonnet 5.5", "Smarter, a little slower."),
    OPUS("claude-opus-5-5", "Opus 5.5", "Most capable, slowest and priciest."),
    ;

    companion object {
        val DEFAULT = HAIKU
        fun fromApiId(id: String?): ClaudeModel = entries.firstOrNull { it.apiId == id } ?: DEFAULT
    }
}
