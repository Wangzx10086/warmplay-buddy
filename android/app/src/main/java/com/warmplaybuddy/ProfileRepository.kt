package com.warmplaybuddy

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.warmplaybuddy.domain.CompanionLevel
import com.warmplaybuddy.domain.CompanionProfile
import com.warmplaybuddy.domain.Persona
import com.warmplaybuddy.domain.PersonaMode
import com.warmplaybuddy.domain.PersonaRules
import com.warmplaybuddy.domain.StickerCatalog
import com.warmplaybuddy.domain.StickerSelection
import kotlinx.coroutines.flow.first
import com.google.gson.JsonObject

private val Context.profileDataStore by preferencesDataStore(name = "warmplay_buddy_v1")

class ProfileRepository(context: Context) {
    private val store = context.applicationContext.profileDataStore
    private val gson = Gson()
    private val profileKey = stringPreferencesKey("wb.v1.profile")

    suspend fun readProfile(): CompanionProfile {
        val raw = store.data.first()[profileKey] ?: return CompanionProfile()
        return runCatching {
            val json = JsonParser.parseString(raw).asJsonObject
            val personaJson = if (json.has("persona") && json.get("persona").isJsonObject) {
                json.getAsJsonObject("persona")
            } else json
            val storedProfile = json.get("persona")?.takeIf { it.isJsonObject }
                ?.let { runCatching { gson.fromJson(json, CompanionProfile::class.java) }.getOrNull() }
            val storedPersona = storedProfile?.persona
            val persona = runCatching {
                val legacy = gson.fromJson(personaJson, LegacyPersonaData::class.java) ?: LegacyPersonaData()
                val tone = PersonaRules.toneFromLegacyStyle(legacy.tone)
                    ?: PersonaRules.fromLegacyStyle(legacy.style)
                Persona(
                    name = legacy.name.orEmpty().ifBlank { "小雪" },
                    personality = legacy.personality.orEmpty().ifBlank { "温柔陪伴" },
                    tone = storedPersona?.tone ?: tone,
                    legacyStyle = tone.legacyStyle,
                    catchphrase = legacy.catchphrase.orEmpty(),
                    call = legacy.call.orEmpty(),
                    jokeEnabled = legacy.jokeEnabled ?: legacy.joke ?: true,
                    companionLevel = runCatching { CompanionLevel.valueOf(legacy.companionLevel.orEmpty().uppercase()) }
                        .getOrDefault(CompanionLevel.MODERATE),
                    personaMode = storedPersona?.personaMode ?: PersonaMode.CLASSIC,
                    fullCard = storedPersona?.fullCard
                )
            }.getOrDefault(Persona())
            val sticker = runCatching {
                (json.objectOrNull("sticker") ?: personaJson.objectOrNull("appearance"))
                    ?.let(::readStickerSelection)
            }.getOrNull() ?: runCatching {
                val legacy = gson.fromJson(personaJson, LegacyPersonaData::class.java)
                StickerSelection(body = legacyAvatarToBody(legacy?.avatar))
            }.getOrDefault(StickerSelection())
            normalizeProfile(CompanionProfile(persona = persona, sticker = sticker, updatedAt = storedProfile?.updatedAt))
        }.getOrDefault(CompanionProfile())
    }

    suspend fun writeProfile(profile: CompanionProfile) {
        val normalized = normalizeProfile(profile)
        store.edit { preferences -> preferences[profileKey] = gson.toJson(normalized) }
    }

    private fun normalizeProfile(profile: CompanionProfile): CompanionProfile =
        profile.copy(
            persona = com.warmplaybuddy.domain.PersonaRules.normalize(profile.persona),
            sticker = StickerCatalog.normalize(profile.sticker)
        )

    private fun readStickerSelection(json: JsonObject): StickerSelection {
        val bodyId = json.stringOrDefault("body", "snowball")
        val outfitId = json.stringOrDefault("outfit", "moon_cape")
        val accessoryId = json.stringOrDefault("accessory", "star_clip")
        val body = when (bodyId.lowercase()) {
            "snowman" -> "snowball"
            "cat" -> "bunny"
            "fox" -> "cloud"
            else -> bodyId
        }
        val outfit = when (outfitId.lowercase()) {
            "default" -> "moon_cape"
            "moon" -> "moon_cape"
            "sport" -> "coach_hoodie"
            else -> outfitId
        }
        val accessory = when (accessoryId.lowercase()) {
            "none" -> "star_clip"
            "star" -> "star_clip"
            else -> accessoryId
        }
        return StickerCatalog.normalize(
            StickerSelection(
                body = body,
                color = json.stringOrDefault("color", "lavender"),
                expression = json.stringOrDefault("expression", "idle"),
                outfit = outfit,
                accessory = accessory
            )
        )
    }

    private fun JsonObject.stringOrDefault(key: String, default: String): String =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString ?: default

    private fun legacyAvatarToBody(avatar: String?): String = when (avatar?.lowercase()) {
        "cat" -> "bunny"
        "fox" -> "cloud"
        else -> "snowball"
    }

    private data class LegacyPersonaData(
        val name: String? = null,
        val personality: String? = null,
        val style: String? = null,
        val tone: String? = null,
        val catchphrase: String? = null,
        val avatar: String? = null,
        val call: String? = null,
        val joke: Boolean? = null,
        val jokeEnabled: Boolean? = null,
        val companionLevel: String? = null
    )
}

internal fun JsonObject.objectOrNull(key: String): JsonObject? =
    get(key)?.takeIf { it.isJsonObject }?.asJsonObject
