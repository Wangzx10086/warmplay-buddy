package com.warmplaybuddy

import android.content.Context
import com.warmplaybuddy.domain.DataStatus
import com.warmplaybuddy.domain.ReminderKind
import com.warmplaybuddy.domain.ReminderRule
import org.json.JSONObject
import java.time.LocalTime

/** Loads defaults from app/src/main/assets/reminders.json and applies user overrides. */
class AndroidReminderStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val defaults: List<ReminderRule> by lazy { loadDefaults() }

    fun readRules(): List<ReminderRule> = defaults.mapIndexed { index, rule ->
        rule.copy(
            title = preferences.getString("title_${rule.id}", rule.title) ?: rule.title,
            content = preferences.getString("content_${rule.id}", rule.content) ?: rule.content,
            enabled = preferences.getBoolean("enabled_${rule.id}", rule.enabled),
            time = LocalTime.of(
                preferences.getInt("hour_${rule.id}", rule.time.hour),
                preferences.getInt("minute_${rule.id}", rule.time.minute)
            )
        )
    }

    fun writeRule(index: Int, rule: ReminderRule) {
        require(index in defaults.indices)
        val reminderId = defaults[index].id
        preferences.edit()
            .putBoolean("enabled_$reminderId", rule.enabled)
            .putInt("hour_$reminderId", rule.time.hour)
            .putInt("minute_$reminderId", rule.time.minute)
            .putString("title_$reminderId", rule.title)
            .putString("content_$reminderId", rule.content)
            .apply()
    }

    private fun loadDefaults(): List<ReminderRule> = runCatching {
        val json = appContext.assets.open("reminders.json").bufferedReader().use { JSONObject(it.readText()) }
        val list = json.getJSONArray("reminders")
        List(list.length()) { index ->
            val item = list.getJSONObject(index)
            ReminderRule(
                id = item.getString("id"),
                title = item.getString("title"),
                content = item.getString("content"),
                time = LocalTime.parse(item.getString("time")),
                kind = ReminderKind.valueOf(item.getString("kind")),
                enabled = item.optBoolean("enabled", true),
                status = if (item.optString("status") == "verified") DataStatus.VERIFIED else DataStatus.DEMO,
                sourceNote = item.optString("sourceNote", "演示数据，待游戏内核实")
            )
        }.takeIf { it.isNotEmpty() } ?: fallbackRules
    }.getOrDefault(fallbackRules)

    companion object {
        private const val PREFS = "wb.v1.reminders"

        private val fallbackRules = listOf(
            ReminderRule("luna-check-in", "每日签到", "去露娜快跑看看今天的签到。", LocalTime.of(9, 0), ReminderKind.CHECK_IN),
            ReminderRule("luna-claim-coins", "领取金币", "有空时看看是否有金币可以领取。", LocalTime.of(12, 0), ReminderKind.CLAIM_COINS),
            ReminderRule("luna-house-coins", "领取小屋金币", "有空时看看露娜小屋是否可以领取金币。", LocalTime.of(18, 0), ReminderKind.HOUSE_COINS),
            ReminderRule("luna-limited-event", "限时活动提醒（样例）", "查看活动是否仍在开放。", LocalTime.of(20, 0), ReminderKind.LIMITED_EVENT)
        )
    }
}
