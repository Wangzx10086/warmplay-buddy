package com.warmplaybuddy.domain

data class StickerSelection(
    val body: String = "snowball",
    val color: String = "lavender",
    val expression: String = "idle",
    val outfit: String = "moon_cape",
    val accessory: String = "star_clip"
)

data class CompanionProfile(
    val persona: Persona = Persona(),
    val sticker: StickerSelection = StickerSelection(),
    val updatedAt: String? = null
)

interface SecureSecretStore {
    suspend fun readModelApiKey(): String?
    suspend fun writeModelApiKey(apiKey: String)
    suspend fun clearModelApiKey()
}

