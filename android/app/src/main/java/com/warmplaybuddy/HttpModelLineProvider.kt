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
            else -> when (request.event.chatTopic?.name) {
                "MOOD_CHECK_IN" -> "陪玩家回应当前心情，不强行转回游戏话题。"
                "QUIET_COMPANIONSHIP" -> "简短表示会安静陪伴，不要求玩家回复。"
                else -> "给玩家一句轻松的开跑陪伴。"
            }
        }
        val system = "你是暖游搭子中的陪伴角色。只输出一句简短中文，不使用 Markdown。"
        val user = listOf(
            "搭子昵称：${request.name}",
            "称呼：${request.call}",
            "性格：${request.personality}",
            "语气：${request.tone.label}",
            "口头禅：${request.catchphrase}",
            "事件：$eventLabel",
            "要求：不编造看见游戏画面之外的信息，不提成绩统计或跨局记忆。"
        ).joinToString("\n")
        return JSONObject()
            .put("model", model)
            .put("temperature", 0.7)
            .put("max_tokens", 100)
            .put("messages", JSONArray()
                .put(JSONObject().put("role", "system").put("content", system))
                .put(JSONObject().put("role", "user").put("content", user)))
    }
}
