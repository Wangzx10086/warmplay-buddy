package com.warmplaybuddy.domain

import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class StickerOption(
    val id: String,
    val label: String
)

object StickerCatalog {
    private val defaults = StickerCatalogData(
        bodies = listOf(StickerOption("snowball", "糯米团"), StickerOption("bunny", "兔兔团"), StickerOption("cloud", "云朵团")),
        colors = listOf(
            StickerOption("cream", "奶油白"), StickerOption("lavender", "薰衣草紫"),
            StickerOption("mint", "薄荷绿"), StickerOption("peach", "蜜桃粉"), StickerOption("lemon", "柠檬黄")
        ),
        expressions = listOf(
            StickerOption("idle", "待机"), StickerOption("happy", "开心"),
            StickerOption("comfort", "安慰"), StickerOption("thinking", "思考"),
            StickerOption("listening", "聆听"), StickerOption("speaking", "说话"),
            StickerOption("excited", "加油"), StickerOption("sleepy", "困倦")
        ),
        outfits = listOf(
            StickerOption("moon_cape", "月夜披风"), StickerOption("coach_hoodie", "教练卫衣"),
            StickerOption("picnic_overalls", "野餐背带裤")
        ),
        accessories = listOf(
            StickerOption("star_clip", "星星发夹"), StickerOption("round_glasses", "圆框眼镜"),
            StickerOption("scarf", "围巾")
        )
    )

    @Volatile
    private var catalog = defaults

    val bodies get() = catalog.bodies
    val colors get() = catalog.colors
    val expressions get() = catalog.expressions
    val outfits get() = catalog.outfits
    val accessories get() = catalog.accessories

    fun loadCatalog(json: String): Boolean = runCatching {
        val root = JsonParser.parseString(json).asJsonObject
        val options = root.getAsJsonObject("options")
        fun read(name: String): List<StickerOption> {
            val array = options.getAsJsonArray(name)
            require(array.size() > 0) { "Sticker option group $name is empty" }
            return array.map { value ->
                val item = value.asJsonObject
                StickerOption(item.requiredString("id"), item.requiredString("label"))
            }
        }
        val next = StickerCatalogData(
            bodies = read("body"),
            colors = read("color"),
            expressions = read("expression"),
            outfits = read("outfit"),
            accessories = read("accessory")
        )
        require(next.uniqueIds()) { "Sticker option IDs must be unique within each group" }
        catalog = next
        true
    }.getOrDefault(false)

    fun normalize(selection: StickerSelection): StickerSelection = StickerSelection(
        body = selection.body.takeIf { option -> bodies.any { it.id == option } } ?: bodies.first().id,
        color = selection.color.takeIf { option -> colors.any { it.id == option } }
            ?: colors.getOrElse(1) { colors.first() }.id,
        expression = selection.expression.takeIf { option -> expressions.any { it.id == option } } ?: expressions.first().id,
        outfit = selection.outfit.takeIf { option -> outfits.any { it.id == option } } ?: outfits.first().id,
        accessory = selection.accessory.takeIf { option -> accessories.any { it.id == option } } ?: accessories.first().id
    )

    fun bodyAssetPath(selection: StickerSelection): String =
        "sticker/body/${selection.body}_${selection.color}.svg"

    fun expressionAssetPath(selection: StickerSelection): String =
        "sticker/expression/${selection.expression}.svg"

    fun outfitAssetPath(selection: StickerSelection): String =
        "sticker/outfit/${selection.outfit}.svg"

    fun accessoryAssetPath(selection: StickerSelection): String =
        "sticker/accessory/${selection.accessory}.svg"
}

private fun JsonObject.requiredString(name: String): String {
    val value = get(name)
    require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
        "Sticker option field $name must be a string"
    }
    return value.asString
}

private data class StickerCatalogData(
    val bodies: List<StickerOption>,
    val colors: List<StickerOption>,
    val expressions: List<StickerOption>,
    val outfits: List<StickerOption>,
    val accessories: List<StickerOption>
) {
    fun uniqueIds(): Boolean = listOf(bodies, colors, expressions, outfits, accessories)
        .all { options -> options.map { it.id }.distinct().size == options.size }
}
