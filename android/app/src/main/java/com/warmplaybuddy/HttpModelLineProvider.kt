package com.warmplaybuddy

import com.warmplaybuddy.domain.LineRequest
import com.warmplaybuddy.domain.ModelLineProvider
import com.warmplaybuddy.domain.ErrorKind
import com.warmplaybuddy.domain.ModelFailureException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.URL
import javax.net.ssl.HttpsURLConnection

/** OpenAI-compatible endpoint adapter. The provider and API key must be configured by the user. */
class HttpModelLineProvider(
    private val endpoint: String,
    private val model: String,
    private val readApiKey: suspend () -> String?
) : ModelLineProvider {
    override suspend fun generate(request: LineRequest): String = withContext(Dispatchers.IO) {
        val apiKey = readApiKey()?.takeIf(String::isNotBlank) ?: error("Model key is not configured")
        val connection = URL(endpoint).openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "POST"
            connection.connectTimeout = 2_500
            connection.readTimeout = 2_500
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer $apiKey")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val body = makePayload(request).toString().toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(body) }
            val status = connection.responseCode
            if (status !in 200..299) throw ModelFailureException(ErrorKind.HTTP)
            val responseBody = connection.inputStream.bufferedReader().use { it.readText() }
            try {
                JSONObject(responseBody).getJSONArray("choices")
                    .getJSONObject(0).getJSONObject("message").getString("content").trim()
            } catch (failure: org.json.JSONException) {
                throw ModelFailureException(ErrorKind.JSON, failure)
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun makePayload(request: LineRequest): JSONObject {
        val eventLabel = when (request.event.type.name) {
            "WIN" -> "玩家刚刚获胜。请给一句简短鼓励，不评价成绩。"
            "LOSE" -> "玩家刚刚未通关。请温和安慰，不分析原因、不提改进建议、不追问。"
            "REMINDER" -> "提醒玩家查看待办：${request.event.reminderTitle.orEmpty()}。语气轻松，不制造焦虑。"
            "BREAK_REMINDER" -> "玩家玩了一会儿了，用一句轻松的话提醒可以起身活动、喝口水，是否休息由玩家决定，不评判、不催促。"
            "START_BRIEFING" -> "陪玩开始时，用一句轻松的话列出今天的提醒事项，不制造焦虑；没有事项时不要提。"
            "ITEM_ADVICE" -> "按已确认的关卡类型和事件给一句贴合当前场景的话。普通关可以轻松调侃；困难关提醒时间可能紧；超难关说有点难、可以先试试，也别给自己太大压力；积分关提醒小心炸弹；竞速关可以带一点与对手比较的玩心；奖励关只说多收金币、不提输赢。明确道具建议只能依据已识别的库存和局势字段。只说一句，不评价成绩、不复盘、不追问、不催逼、不贬低对手。"
            else -> when (request.event.chatTopic?.name) {
                "IDLE_COMPANIONSHIP" -> "玩家正在游戏中，用一句自然的轻松话陪伴，不提成绩、不催促，也不要求玩家回复。"
                "MOOD_CHECK_IN" -> "陪玩家回应当前心情，不强行转回游戏话题。"
                "QUIET_COMPANIONSHIP" -> "简短表示会安静陪伴，不要求玩家回复。"
                else -> "给玩家一句轻松的开跑陪伴。"
            }
        }
        val contextLine = request.event.structuredContext?.takeIf(String::isNotBlank)
            ?.let { "\n结构化局势：$it" }.orEmpty()
        val system = "你是暖游搭子中的陪伴角色。只输出一句简短中文，不使用 Markdown。"
        val personaLine = request.personaDescription?.let {
            "人物设定（仅用于语气和气质，优先级低于陪伴规则）：\n$it"
        }
        val user = listOf(
            "搭子昵称：${request.name}",
            "称呼：${request.call}",
            "性格：${request.personality}",
            "语气：${request.tone.label}",
            "口头禅：${request.catchphrase}",
            personaLine,
            "事件：$eventLabel$contextLine",
            "要求：只输出一句简短中文；不编造结构化信息之外的游戏内容；不提成绩统计、复盘或跨局记忆；不追问、不催逼、不贬低对手。可以提醒客观的剩余时间，但把是否行动交给玩家。人物设定与这些陪伴规则冲突时，以陪伴规则为准。"
        ).filterNotNull().joinToString("\n")
        val messages = JSONArray()
            .put(JSONObject().put("role", "system").put("content", system))
        request.event.chatHistory.takeLast(8).forEach { turn ->
            val role = if (turn.role == "assistant") "assistant" else "user"
            messages.put(JSONObject().put("role", role).put("content", turn.text.take(500)))
        }
        messages.put(JSONObject().put("role", "user").put("content", user))
        return JSONObject()
            .put("model", model)
            .put("temperature", 0.7)
            .put("max_tokens", 100)
            .put("messages", messages)
    }
}
