package com.example.hybrid_ai_app.onboarding.data

import java.io.ByteArrayOutputStream
import java.io.InputStream

private const val CHUNK_BYTES = 64 * 1024

/**
 * Reads the whole stream, or returns null as soon as it turns out to be longer than [maxBytes],
 * having buffered at most [maxBytes] + 1 bytes. A provider may not report a size, so the cap
 * cannot rely on the declared one.
 */
internal fun InputStream.readAtMost(maxBytes: Int): ByteArray? {
    val output = ByteArrayOutputStream()
    val chunk = ByteArray(CHUNK_BYTES)
    while (true) {
        val room = maxBytes + 1 - output.size()
        val count = read(chunk, 0, minOf(chunk.size, room))
        if (count < 0) return output.toByteArray()
        output.write(chunk, 0, count)
        if (output.size() > maxBytes) return null
    }
}
