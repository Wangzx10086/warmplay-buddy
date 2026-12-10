package com.warmplaybuddy.domain

import java.time.LocalTime

enum class ReminderKind {
    CHECK_IN,
    CLAIM_COINS,
    HOUSE_COINS,
    LIMITED_EVENT
}

enum class DataStatus {
    DEMO,
    VERIFIED
}

data class ReminderRule(
    val id: String,
    val title: String,
    val content: String,
    val time: LocalTime,
    val kind: ReminderKind,
    val enabled: Boolean = true,
    val status: DataStatus = DataStatus.DEMO,
    val sourceNote: String = "演示数据，待游戏内核实"
)
