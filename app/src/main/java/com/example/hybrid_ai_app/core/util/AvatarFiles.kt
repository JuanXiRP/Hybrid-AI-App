package com.example.hybrid_ai_app.core.util

import java.io.File

/** The profile pictures copied into `filesDir` as `avatar_*.jpg`. */
object AvatarFiles {

    fun isAvatar(file: File): Boolean = file.isFile && file.name.startsWith("avatar_") && file.name.endsWith(".jpg")

    /** Deletes every stored avatar in [directory] except [keep]. */
    fun deleteAll(directory: File, keep: File? = null) {
        directory.listFiles()
            ?.filter { isAvatar(it) && it.name != keep?.name }
            ?.forEach { it.delete() }
    }
}
