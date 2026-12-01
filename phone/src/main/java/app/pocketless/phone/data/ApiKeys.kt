package app.pocketless.phone.data

/** Light validation and display helpers for Anthropic API keys. Never logs or returns the full key. */
object ApiKeys {
    private const val PREFIX = "sk-ant-"
    private val ALLOWED = Regex("^[A-Za-z0-9_\\-]+$")

    sealed interface Validation {
        data class Valid(val key: String) : Validation
        data class Invalid(val reason: String) : Validation
    }

    fun validate(raw: String): Validation {
        val key = raw.trim()
        return when {
            key.isEmpty() -> Validation.Invalid("Paste your API key")
            !key.startsWith(PREFIX) -> Validation.Invalid("Anthropic API keys start with \"$PREFIX\"")
            key.length !in 20..512 -> Validation.Invalid("That doesn't look like a complete key")
            !ALLOWED.matches(key) -> Validation.Invalid("The key contains unexpected characters")
            else -> Validation.Valid(key)
        }
    }

    /** "…abcd": enough to recognise which key is saved, useless to an attacker. */
    fun hint(key: String): String = "…" + key.takeLast(4)
}
