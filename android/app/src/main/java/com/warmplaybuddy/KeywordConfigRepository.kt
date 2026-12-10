package com.warmplaybuddy

import android.content.Context
import com.warmplaybuddy.domain.KeywordRules
import org.json.JSONObject

data class KeywordConfig(val rules: KeywordRules, val verified: Boolean)

class KeywordConfigRepository(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun snapshot(): KeywordConfig {
        val defaults = runCatching {
            val json = appContext.assets.open("result-keywords.json").bufferedReader().use { JSONObject(it.readText()) }
            KeywordRules(
                win = json.getJSONArray("win").let { array -> List(array.length()) { array.getString(it) } },
                lose = json.getJSONArray("lose").let { array -> List(array.length()) { array.getString(it) } }
            )
        }.getOrDefault(KeywordRules())
        val hasSavedRules = preferences.contains("win") && preferences.contains("lose")
        val rules = if (hasSavedRules) {
            KeywordRules(
                win = splitKeywords(preferences.getString("win", "").orEmpty()),
                lose = splitKeywords(preferences.getString("lose", "").orEmpty())
            )
        } else defaults
        val verified = preferences.getBoolean("verified", false) ||
            (!preferences.contains("verified") && runCatching {
                val json = appContext.assets.open("result-keywords.json").bufferedReader().use { JSONObject(it.readText()) }
                json.optString("status") == "verified"
            }.getOrDefault(false))
        return KeywordConfig(rules, verified)
    }

    fun save(rules: KeywordRules, verified: Boolean = false) {
        preferences.edit()
            .putString("win", rules.win.joinToString(","))
            .putString("lose", rules.lose.joinToString(","))
            .putBoolean("verified", verified)
            .apply()
    }

    fun setVerified(verified: Boolean) {
        preferences.edit().putBoolean("verified", verified).apply()
    }

    companion object {
        private const val PREFS = "wb.v1.result_keywords"
    }
}
