package com.helltar.aibot.openai

import java.security.MessageDigest

/** The `safety_identifier` of a user: the api docs ask for a hash, it only has to be stable and unique. */
object ApiUser {

    // the limit is 64 characters, half of a sha-256 digest is more than enough
    private const val HASH_LENGTH = 32

    fun safetyIdentifier(userId: Long): String =
        MessageDigest
            .getInstance("SHA-256")
            .digest(userId.toString().toByteArray())
            .joinToString("") { "%02x".format(it) }
            .take(HASH_LENGTH)
}
