package com.example.hybrid_ai_app.core.util

import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AvatarFilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    private fun names() = folder.root.list().orEmpty().toSet()

    @Test
    fun `deleting keeps the given avatar and every other file`() {
        // Arrange
        folder.newFile("avatar_1.jpg")
        val newest = folder.newFile("avatar_2.jpg")
        folder.newFile("notes.jpg")
        folder.newFile("avatar_3.png")

        // Act
        AvatarFiles.deleteAll(folder.root, keep = newest)

        // Assert
        assertEquals(setOf("avatar_2.jpg", "notes.jpg", "avatar_3.png"), names())
    }

    @Test
    fun `deleting without a file to keep removes every avatar`() {
        // Arrange
        folder.newFile("avatar_1.jpg")
        folder.newFile("avatar_2.jpg")

        // Act
        AvatarFiles.deleteAll(folder.root)

        // Assert
        assertEquals(emptySet<String>(), names())
    }
}
