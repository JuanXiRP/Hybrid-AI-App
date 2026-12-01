package com.example.hybrid_ai_app.core.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.util.Base64

/**
 * Lightweight, client-side JWT inspection. This does NOT verify the token signature —
 * that remains the backend's responsibility — it only decodes the payload to detect an
 * already-expired token and to learn which account it was issued to.
 *
 * Uses `java.util.Base64` (API 26 = minSdk) rather than `android.util.Base64`, which is a stub on
 * the JVM and would make this untestable.
 */
object JwtUtils {

    /**
     * Returns true if the token is malformed or its `exp` claim is in the past.
     * A token without an `exp` claim is treated as non-expiring (returns false).
     */
    fun isExpired(token: String): Boolean {
        // Anything unparseable is not a token we should trust
        val payload = payloadOf(token) ?: return true
        val exp = (payload["exp"] as? JsonPrimitive)?.longOrNull
            ?: return false // no exp claim -> cannot say it's expired

        val nowSeconds = System.currentTimeMillis() / 1000
        return nowSeconds >= exp
    }

    /**
     * The account the token belongs to: the backend's `id` claim (a Mongo ObjectId string).
     * Null when the token is malformed or carries no string `id`.
     */
    fun subject(token: String): String? {
        val id = payloadOf(token)?.get("id") as? JsonPrimitive ?: return null
        return id.content.takeIf { id.isString && it.isNotBlank() }
    }

    private fun payloadOf(token: String): JsonObject? {
        val parts = token.split(".")
        if (parts.size < 2) return null
        return try {
            // The URL decoder accepts the missing padding JWTs have.
            val json = String(Base64.getUrlDecoder().decode(parts[1]), Charsets.UTF_8)
            Json.parseToJsonElement(json) as? JsonObject
        } catch (e: IllegalArgumentException) {
            // Covers both bad base64 and bad JSON (SerializationException is a subclass).
            null
        }
    }
}
