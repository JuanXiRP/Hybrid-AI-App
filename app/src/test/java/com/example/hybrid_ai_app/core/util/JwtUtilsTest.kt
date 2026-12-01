package com.example.hybrid_ai_app.core.util

import com.example.hybrid_ai_app.testing.TestIds
import com.example.hybrid_ai_app.testing.jwt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

private const val ONE_HOUR_SECONDS = 3_600L

class JwtUtilsTest {

    private fun nowSeconds() = System.currentTimeMillis() / 1000

    private fun tokenWithPayload(payload: String): String = "h.${Base64.getUrlEncoder().withoutPadding().encodeToString(payload.toByteArray())}.s"

    @Test
    fun `the subject is the id claim`() {
        // Arrange
        val owner = TestIds.uniqueObjectId()

        // Act & Assert
        assertEquals(owner, JwtUtils.subject(jwt(subject = owner)))
    }

    @Test
    fun `a token without an id has no subject`() {
        // Arrange, Act & Assert
        assertNull(JwtUtils.subject(jwt(subject = null)))
    }

    @Test
    fun `a non-string id is not a subject`() {
        // Arrange, Act & Assert
        assertNull(JwtUtils.subject(tokenWithPayload("{\"id\":42}")))
    }

    @Test
    fun `a malformed token has no subject`() {
        // Arrange, Act & Assert
        assertNull(JwtUtils.subject("not-a-jwt"))
        assertNull(JwtUtils.subject("a.!!!.c"))
        assertNull(JwtUtils.subject(tokenWithPayload("not json")))
        assertNull(JwtUtils.subject(tokenWithPayload("[1]")))
    }

    @Test
    fun `an exp in the past means expired`() {
        // Arrange
        val token = jwt(expSeconds = nowSeconds() - ONE_HOUR_SECONDS)

        // Act & Assert
        assertTrue(JwtUtils.isExpired(token))
    }

    @Test
    fun `an exp in the future means not expired`() {
        // Arrange
        val token = jwt(expSeconds = nowSeconds() + ONE_HOUR_SECONDS)

        // Act & Assert
        assertFalse(JwtUtils.isExpired(token))
    }

    @Test
    fun `a token without exp does not expire`() {
        // Arrange, Act & Assert
        assertFalse(JwtUtils.isExpired(jwt(expSeconds = null)))
    }

    @Test
    fun `a malformed token counts as expired`() {
        // Arrange, Act & Assert
        assertTrue(JwtUtils.isExpired("garbage"))
        assertTrue(JwtUtils.isExpired("a.!!!.c"))
    }
}
