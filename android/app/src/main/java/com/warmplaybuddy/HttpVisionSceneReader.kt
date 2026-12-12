package com.warmplaybuddy

import android.graphics.Bitmap
import android.util.Base64
import com.warmplaybuddy.domain.GameInfo
import com.warmplaybuddy.domain.GameFieldEvidence
import com.warmplaybuddy.domain.GameInfoSource
import com.warmplaybuddy.domain.GameItem
import com.warmplaybuddy.domain.GameScreenState
import com.warmplaybuddy.domain.LevelType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** Sends one explicitly authorized gameplay frame to a configured vision endpoint. */
class HttpVisionSceneReader(
    private val endpoint: String,
    private val model: String,
    private val readApiKey: suspend () -> String?
) {
    @Volatile
    private var activeConnection: HttpsURLConnection? = null
    @Volatile
    private var cancelled = false

    fun cancel() {
        cancelled = true
        activeConnection?.disconnect()
    }

    suspend fun read(bitmap: Bitmap): GameInfo? = withContext(Dispatchers.IO) {
        val apiKey = readApiKey()?.takeIf(String::isNotBlank) ?: return@withContext null
        if (cancelled) return@withContext null
        if (!endpoint.startsWith("https://", ignoreCase = true) || model.isBlank()) return@withContext null

        runCatching {
            if (cancelled) return@runCatching null
            val imageData = encodeFrame(bitmap)
            if (cancelled) return@runCatching null
            val connection = URL(endpoint).openConnection() as HttpsURLConnection
            activeConnection = connection
            try {
                if (cancelled) return@runCatching null
                connection.instanceFollowRedirects = false
                connection.requestMethod = "POST"
                connection.connectTimeout = REQUEST_TIMEOUT_MS
                connection.readTimeout = REQUEST_TIMEOUT_MS
                connection.doOutput = true
                connection.setRequestProperty("Authorization", "Bearer $apiKey")
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                connection.outputStream.use { it.write(payload(imageData).toString().toByteArray(Charsets.UTF_8)) }
                if (connection.responseCode !in 200..299) return@runCatching null
                val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
                parseResponse(responseBody)
            } finally {
                connection.disconnect()
                if (activeConnection === connection) activeConnection = null
            }
        }.getOrNull()
    }

    private fun encodeFrame(bitmap: Bitmap): String {
        val scale = minOf(1f, MAX_IMAGE_EDGE.toFloat() / maxOf(bitmap.width, bitmap.height))
        val scaled = if (scale < 1f) {
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt(), (bitmap.height * scale).toInt(), true)
        } else bitmap
        return try {
            ByteArrayOutputStream().use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
                Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun payload(imageData: String): JSONObject {
        val content = JSONArray()
            .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$imageData")))
            .put(JSONObject().put("type", "text").put("text", SCENE_PROMPT))
        val messages = JSONArray().put(JSONObject().put("role", "user").put("content", content))
        return JSONObject()
            .put("model", model)
            .put("temperature", 0.1)
            .put("max_tokens", 400)
            .put("messages", messages)
    }

    private fun parseResponse(responseBody: String): GameInfo? {
        val content = JSONObject(responseBody)
            .getJSONArray("choices")
            .getJSONObject(0)
            .getJSONObject("message")
            .getString("content")
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val json = JSONObject(content.substring(start, end + 1))
        val confidence = json.optJSONObject("confidence") ?: JSONObject()
        val observedAt = android.os.SystemClock.elapsedRealtime()
        val screenState = parseScreenState(json.optString("screenState"))
        val levelType = parseLevelType(json.optString("levelType"))
        val levelNo = json.optIntOrNull("levelNo")?.takeIf { it in 1..100_000 }
        val timeLeft = json.optIntOrNull("timeLeftSec")?.takeIf { it in 0..5_999 }
        val roundDuration = json.optIntOrNull("roundDurationSec")?.takeIf { it in 1..5_999 }
        val targets = parseItems(json.optJSONArray("targets"), allowedNames = null)
            .mapIndexed { index, item -> item.copy(name = "目标${index + 1}") }
        val items = parseItems(
            json.optJSONArray("itemsInGame"),
            allowedNames = setOf("增大黑洞", "吸铁石", "指南针", "加时类", "加时间", "时钟")
        ).map { item ->
            val normalizedName = when (item.name) {
                "加时间", "时钟" -> "加时类"
                else -> item.name
            }
            item.copy(name = normalizedName)
        }
        val event = json.optString("specialEvent").takeIf { it in ALLOWED_EVENTS }
        val evidence = buildMap {
            addEvidence("screenState", confidence, observedAt, screenState != GameScreenState.UNKNOWN)
            addEvidence("levelType", confidence, observedAt, levelType != LevelType.UNKNOWN)
            addEvidence("levelNo", confidence, observedAt, levelNo != null)
            addEvidence("timeLeftSec", confidence, observedAt, timeLeft != null)
            addEvidence("roundDurationSec", confidence, observedAt, roundDuration != null)
            addEvidence("targets", confidence, observedAt, targets.isNotEmpty())
            addEvidence("itemsInGame", confidence, observedAt, items.isNotEmpty())
            addEvidence("specialEvent", confidence, observedAt, event != null)
        }

        return GameInfo(
            levelType = levelType,
            levelNo = levelNo,
            timeLeftSec = timeLeft,
            targets = targets,
            itemsInGame = items,
            specialEvent = event,
            screenState = screenState,
            roundDurationSec = roundDuration,
            fieldEvidence = evidence
        )
    }

    private fun MutableMap<String, GameFieldEvidence>.addEvidence(
        key: String,
        confidence: JSONObject,
        observedAt: Long,
        fieldIsPresent: Boolean
    ) {
        if (!fieldIsPresent) return
        val score = confidence.optDouble(key, 0.0).toFloat().coerceIn(0f, 1f)
        if (score >= MIN_ACCEPTED_CONFIDENCE) {
            put(key, GameFieldEvidence(score, GameInfoSource.VISUAL_MODEL, observedAt))
        }
    }

    private fun parseItems(array: JSONArray?, allowedNames: Set<String>?): List<GameItem> {
        if (array == null) return emptyList()
        return List(array.length()) { index ->
            val item = array.optJSONObject(index) ?: return@List null
            val name = item.optString("name").trim().take(32)
            val count = item.optIntOrNull("count")?.takeIf { it in 0..5_000 }
            if (name.isBlank() || (allowedNames != null && name !in allowedNames)) null else GameItem(name, count)
        }.filterNotNull().take(MAX_ITEMS_PER_GROUP)
    }

    private fun parseScreenState(value: String): GameScreenState = when (value.trim().uppercase()) {
        "PRE_START", "关卡选择" -> GameScreenState.PRE_START
        "ROUND_BRIEFING", "开局目标展示" -> GameScreenState.ROUND_BRIEFING
        "IN_GAME", "局内" -> GameScreenState.IN_GAME
        "RESULT", "结算" -> GameScreenState.RESULT
        else -> GameScreenState.UNKNOWN
    }

    private fun parseLevelType(value: String): LevelType = when (value.trim().uppercase()) {
        "NORMAL", "普通" -> LevelType.NORMAL
        "HARD", "困难" -> LevelType.HARD
        "VERY_HARD", "超难" -> LevelType.VERY_HARD
        "SCORE", "积分" -> LevelType.SCORE
        "REWARD", "奖励" -> LevelType.REWARD
        "RACE", "竞速" -> LevelType.RACE
        else -> LevelType.UNKNOWN
    }

    private fun JSONObject.optIntOrNull(name: String): Int? =
        if (!has(name) || isNull(name)) null else optInt(name).takeIf { get(name) is Number }

    companion object {
        private const val REQUEST_TIMEOUT_MS = 4_500
        private const val MAX_IMAGE_EDGE = 1_024
        private const val JPEG_QUALITY = 80
        private const val MAX_ITEMS_PER_GROUP = 8
        private const val MIN_ACCEPTED_CONFIDENCE = 0.65f
        private val ALLOWED_EVENTS = setOf("祝福天使", "炸弹")

        private val SCENE_PROMPT = """
            你正在识别手机小游戏《露娜快跑》的单张画面。只返回一个 JSON 对象，不要解释。
            字段包括 screenState（PRE_START、ROUND_BRIEFING、IN_GAME、RESULT、UNKNOWN）、levelType（NORMAL、HARD、VERY_HARD、SCORE、REWARD、RACE、UNKNOWN）、levelNo、timeLeftSec、roundDurationSec、targets、itemsInGame、specialEvent、confidence。
            关卡选择页的顶部活动计时不是本局时间。开局目标页的 05:00 是 roundDurationSec。局内顶部倒计时才是 timeLeftSec。
            道具仅允许命名为增大黑洞、吸铁石、指南针或加时类。数量显示“+”或看不清时 count 为 null。特殊事件仅填写画面明确出现的“祝福天使”或“炸弹”。
            关卡类型只读标题文字，没有标题就填 UNKNOWN。目标数量从目标区读取，道具数量从底部道具栏读取。画面没有明确依据时填 null，不要猜。
            confidence 对每个有值字段给 0 到 1 的置信度，字段名使用 screenState、levelType、levelNo、timeLeftSec、roundDurationSec、targets、itemsInGame、specialEvent。
            JSON 形状示例：{"screenState":"IN_GAME","levelType":"UNKNOWN","levelNo":770,"timeLeftSec":300,"roundDurationSec":null,"targets":[],"itemsInGame":[],"specialEvent":null,"confidence":{"screenState":0.9}}
        """.trimIndent()
    }
}
