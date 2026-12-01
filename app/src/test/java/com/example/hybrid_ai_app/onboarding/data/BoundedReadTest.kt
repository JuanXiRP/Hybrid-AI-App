package com.example.hybrid_ai_app.onboarding.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private const val CAP = 200_000

class BoundedReadTest {

    private fun bytes(size: Int) = ByteArray(size) { (it % 100).toByte() }

    @Test
    fun `a stream at the cap is returned whole`() {
        // Arrange
        val source = bytes(CAP)

        // Act
        val read = source.inputStream().readAtMost(CAP)

        // Assert
        assertArrayEquals(source, read)
    }

    @Test
    fun `a stream over the cap is refused after reading only one byte past it`() {
        // Arrange
        val stream = bytes(CAP * 3).inputStream()

        // Act
        val read = stream.readAtMost(CAP)

        // Assert
        assertNull(read)
        assertEquals(CAP * 3 - CAP - 1, stream.available())
    }

    @Test
    fun `an empty stream reads as empty`() {
        // Arrange, Act
        val read = ByteArray(0).inputStream().readAtMost(CAP)

        // Assert
        assertEquals(0, read?.size)
    }
}
