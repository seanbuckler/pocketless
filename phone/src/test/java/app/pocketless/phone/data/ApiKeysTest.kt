package app.pocketless.phone.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiKeysTest {

    private val good = "sk-ant-api03-AbCdEf_123-xyzXYZ0987654321wxyz"

    @Test
    fun acceptsAndTrimsValidKey() {
        val v = ApiKeys.validate("  $good\n")
        assertEquals(ApiKeys.Validation.Valid(good), v)
    }

    @Test
    fun rejectsBadKeys() {
        listOf("", "   ", "sk-proj-abc123456789012345", "sk-ant-short", "sk-ant-has space inside 1234567", "sk-ant-émoji-1234567890123")
            .forEach { assertTrue(it, ApiKeys.validate(it) is ApiKeys.Validation.Invalid) }
    }

    @Test
    fun hintRevealsOnlyLastFour() {
        assertEquals("…wxyz", ApiKeys.hint(good))
    }
}
