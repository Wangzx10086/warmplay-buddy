package com.warmplaybuddy.domain

enum class RemainingTargets {
    FEW,
    SOME,
    MANY
}

enum class ItemType {
    ADD_TIME,
    DIRECTION_GUIDE,
    MAGNET,
    GROW_BLACK_HOLE
}

enum class ItemStock {
    AVAILABLE,
    SPENT,
    UNKNOWN
}

data class GameSituation(
    val timeCritical: Boolean? = null,
    val secondsLeft: Int? = null,
    val timeAtMostHalf: Boolean? = null,
    val remainingTargets: RemainingTargets? = null,
    val cannotFindTargets: Boolean? = null,
    val smallTargetsScattered: Boolean? = null,
    val largeTargetNearby: Boolean? = null,
    val growthCanClearArea: Boolean? = null
)

data class ItemStocks(
    val addTime: ItemStock = ItemStock.UNKNOWN,
    val directionGuide: ItemStock = ItemStock.UNKNOWN,
    val magnet: ItemStock = ItemStock.UNKNOWN,
    val growBlackHole: ItemStock = ItemStock.UNKNOWN
) {
    fun forItem(item: ItemType): ItemStock = when (item) {
        ItemType.ADD_TIME -> addTime
        ItemType.DIRECTION_GUIDE -> directionGuide
        ItemType.MAGNET -> magnet
        ItemType.GROW_BLACK_HOLE -> growBlackHole
    }
}

enum class AdviceKind {
    USE_ITEM,
    ASK_FOR_DETAIL,
    GENERAL_TIP
}

enum class MissingDetail {
    REMAINING_TARGETS,
    GROWTH_CAN_CLEAR_AREA
}

data class ItemAdvice(
    val ruleOrder: Int,
    val kind: AdviceKind,
    val item: ItemType? = null,
    val stock: ItemStock? = null,
    val missingDetail: MissingDetail? = null,
    val reportedFacts: List<String> = emptyList()
)

/** Pure rule engine ported from the old JavaScript item coach. It does not save item use. */
object ItemCoach {
    fun advise(
        situation: GameSituation,
        stocks: ItemStocks = ItemStocks(),
        urgentSecondsThreshold: Int = 30
    ): ItemAdvice {
        val urgent = situation.timeCritical ?: situation.secondsLeft?.let { seconds ->
            seconds <= urgentSecondsThreshold
        }
        val facts = describe(situation, urgent)

        fun canUse(item: ItemType): Boolean = stocks.forItem(item) != ItemStock.SPENT
        fun use(order: Int, item: ItemType) = ItemAdvice(
            ruleOrder = order,
            kind = AdviceKind.USE_ITEM,
            item = item,
            stock = stocks.forItem(item),
            reportedFacts = facts
        )

        if (urgent == true && situation.remainingTargets == RemainingTargets.FEW && canUse(ItemType.ADD_TIME)) {
            return use(1, ItemType.ADD_TIME)
        }
        if (
            (situation.cannotFindTargets == true ||
                (urgent == true && situation.remainingTargets == RemainingTargets.FEW)) &&
            canUse(ItemType.DIRECTION_GUIDE)
        ) {
            return use(2, ItemType.DIRECTION_GUIDE)
        }
        if (
            (situation.smallTargetsScattered == true ||
                (situation.timeAtMostHalf == true && situation.remainingTargets == RemainingTargets.MANY)) &&
            canUse(ItemType.MAGNET)
        ) {
            return use(3, ItemType.MAGNET)
        }
        if (situation.largeTargetNearby == true && situation.growthCanClearArea == true && canUse(ItemType.GROW_BLACK_HOLE)) {
            return use(4, ItemType.GROW_BLACK_HOLE)
        }
        if (situation.remainingTargets == null && urgent == true) {
            return ItemAdvice(
                ruleOrder = 5,
                kind = AdviceKind.ASK_FOR_DETAIL,
                missingDetail = MissingDetail.REMAINING_TARGETS,
                reportedFacts = facts
            )
        }
        if (situation.largeTargetNearby == true && situation.growthCanClearArea == null && canUse(ItemType.GROW_BLACK_HOLE)) {
            return ItemAdvice(
                ruleOrder = 5,
                kind = AdviceKind.ASK_FOR_DETAIL,
                missingDetail = MissingDetail.GROWTH_CAN_CLEAR_AREA,
                reportedFacts = facts
            )
        }
        return ItemAdvice(ruleOrder = 6, kind = AdviceKind.GENERAL_TIP, reportedFacts = facts)
    }

    private fun describe(situation: GameSituation, urgent: Boolean?): List<String> = buildList {
        situation.largeTargetNearby?.let { nearby ->
            add(if (nearby) "附近有吞不下的大目标" else "附近没有吞不下的大目标")
        }
        situation.growthCanClearArea?.let { clears ->
            add(if (clears) "玩家认为变大后能清理一片" else "玩家认为变大后清不了一片")
        }
        situation.smallTargetsScattered?.let { scattered ->
            add(if (scattered) "小目标分散" else "小目标不分散")
        }
        situation.cannotFindTargets?.let { cannotFind ->
            add(if (cannotFind) "找不到目标或在绕圈" else "玩家报告能找到目标")
        }
        situation.remainingTargets?.let { remaining ->
            add(
                when (remaining) {
                    RemainingTargets.FEW -> "只差少量目标"
                    RemainingTargets.SOME -> "还差一些目标"
                    RemainingTargets.MANY -> "还差很多目标"
                }
            )
        }
        if (situation.timeCritical == true || urgent == true) add("玩家报告时间告急")
        situation.timeAtMostHalf?.let { half ->
            if (half) add("玩家确认剩余时间不超过本局一半")
        }
        situation.secondsLeft?.let { seconds ->
            add("玩家填写的剩余时间：$seconds 秒（不是游戏系统读数）")
        }
    }
}
