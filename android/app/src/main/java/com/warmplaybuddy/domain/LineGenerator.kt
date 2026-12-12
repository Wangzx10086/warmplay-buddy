package com.warmplaybuddy.domain

import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException

enum class LineEventType {
    WIN,
    LOSE,
    REMINDER,
    CHAT,
    BREAK_REMINDER,
    START_BRIEFING,
    ITEM_ADVICE
}

enum class ChatTopic {
    START_PLAYING,
    IDLE_COMPANIONSHIP,
    MOOD_CHECK_IN,
    QUIET_COMPANIONSHIP,
    TAP_COMPANION
}

data class LineEvent(
    val type: LineEventType,
    val reminderTitle: String? = null,
    val chatTopic: ChatTopic? = null,
    val structuredContext: String? = null,
    val chatHistory: List<ChatTurn> = emptyList()
)

data class ChatTurn(val role: String, val text: String)

data class LineRequest(
    val name: String,
    val call: String,
    val catchphrase: String,
    val personality: String,
    val tone: Tone,
    val event: LineEvent,
    val personaDescription: String? = null
)

fun interface ModelLineProvider {
    suspend fun generate(request: LineRequest): String
}

/** Model-first when configured. Any provider failure falls back to the local template bank. */
class LineGenerator(
    private val modelProvider: (suspend () -> ModelLineProvider?)? = null,
    private val chooseIndex: (Int) -> Int = { size -> kotlin.random.Random.nextInt(size) }
) {
    suspend fun chat(persona: Persona, history: List<ChatTurn>, userText: String): String =
        generate(
            persona,
            LineEvent(
                type = LineEventType.CHAT,
                chatTopic = ChatTopic.MOOD_CHECK_IN,
                structuredContext = "用户最新说：$userText",
                chatHistory = history.takeLast(8)
            )
        )

    suspend fun generate(persona: Persona, event: LineEvent): String {
        val request = LineRequest(
            name = persona.name,
            call = persona.call,
            catchphrase = persona.catchphrase,
            personality = persona.personality,
            tone = PersonaRules.wordingTone(persona.tone, persona.jokeEnabled),
            event = event,
            personaDescription = persona.fullCard
                ?.takeIf { persona.personaMode == PersonaMode.FULL_CARD }
                ?.let(::fullCardDescription)
        )
        val modelLine = try {
            withTimeout(MODEL_BUDGET_MS) {
                modelProvider?.invoke()?.generate(request)?.trim().orEmpty()
            }
                .also { ModelErrorState.clear() }
        } catch (failure: Throwable) {
            if (failure is CancellationException && failure !is TimeoutCancellationException) throw failure
            ModelErrorState.record(failure)
            ""
        }
        return modelLine.takeIf(::isUsableModelLine) ?: template(request)
    }

    internal fun fullCardDescription(card: FullPersonaCard): String = listOf(
        "身份：${card.identity}",
        "性格特质：${card.traits}",
        "说话风格：${card.speakingStyle}",
        "爱好和习惯：${card.hobbies}",
        "常用表达：${card.catchphrases}",
        "雷区：${card.boundaries}",
        "与玩家关系：${card.relationship}",
        "补充设定：${card.description}"
    ).filterNot { it.substringAfter("：").isBlank() }.joinToString("\n")

    private fun template(request: LineRequest): String {
        val lines = if (request.event.type == LineEventType.CHAT) {
            chatTemplates.getValue(request.tone).getValue(request.event.chatTopic ?: ChatTopic.START_PLAYING)
        } else {
            templates.getValue(request.tone)[request.event.type]
                ?: templates.getValue(request.tone).getValue(LineEventType.CHAT)
        }
        val selected = lines[chooseIndex(lines.size).coerceIn(lines.indices)]
        val call = request.call.trim().takeIf(String::isNotEmpty)?.let { "$it，" }.orEmpty()
        val title = request.event.reminderTitle.orEmpty()
        return selected
            .replace("{call}", call)
            .replace("{name}", request.name)
            .replace("{title}", title)
            .replace("{catchphrase}", request.catchphrase)
    }

    internal fun isUsableModelLine(line: String): Boolean {
        if (line.isBlank() || line.length > MAX_MODEL_LINE_LENGTH || '\n' in line || '\r' in line) return false
        if (line.contains("```")) return false
        val sentenceEnds = line.count { it in "。！？!?" }
        return sentenceEnds <= 1
    }

    companion object {
        const val MODEL_BUDGET_MS = 3_000L
        private const val MAX_MODEL_LINE_LENGTH = 100

        private val templates = mapOf(
            Tone.GENTLE to mapOf(
                LineEventType.WIN to listOf(
                    "{call}赢啦，真替你开心！",
                    "这一局顺利通关啦，辛苦了，也玩得开心点。",
                    "漂亮！我在旁边也跟着高兴起来了。"
                ),
                LineEventType.LOSE to listOf(
                    "{call}这局辛苦了，我陪你缓一缓。",
                    "没关系，先歇一会儿也可以。",
                    "这一局不太顺也没事，我还在这里陪你。"
                ),
                LineEventType.REMINDER to listOf(
                    "{call}{title}的时间到了，有空再看一眼就好。",
                    "提醒你一下：{title}，想处理的时候再去就好。",
                    "{title}到点啦，不着急，我陪你慢慢来。"
                ),
                LineEventType.CHAT to listOf(
                    "我在这里陪着你。",
                    "想聊两句也好，安静待一会儿也好，都可以。",
                    "今天就按你的节奏来，我陪你。"
                ),
                LineEventType.BREAK_REMINDER to listOf("玩了一会儿啦，要不要起来活动一下、喝口水？你按自己的节奏来。"),
                LineEventType.START_BRIEFING to listOf("今天有这些提醒：{title}，有空时再处理就好。"),
                LineEventType.ITEM_ADVICE to listOf("{title}")
            ),
            Tone.COACH to mapOf(
                LineEventType.WIN to listOf(
                    "通关了。干净利落。",
                    "漂亮，赢下来了。",
                    "这一局拿下，休息还是继续由你决定。"
                ),
                LineEventType.LOSE to listOf(
                    "这局辛苦了。",
                    "结果不理想，先缓一缓。",
                    "收到。想继续或休息都可以。"
                ),
                LineEventType.REMINDER to listOf(
                    "{call}{title}到时间了。",
                    "提醒：{title}。",
                    "{title}现在可以处理。"
                ),
                LineEventType.BREAK_REMINDER to listOf("玩了一会儿啦，可以活动一下、喝口水。要不要休息由你决定。"),
                LineEventType.START_BRIEFING to listOf("今天有这些提醒：{title}。有空时再处理。"),
                LineEventType.ITEM_ADVICE to listOf("{title}"),
                LineEventType.CHAT to listOf(
                    "我在。需要陪伴就告诉我。",
                    "明白。按你的节奏来。",
                    "想聊什么，直接说。"
                )
            ),
            Tone.ROAST to mapOf(
                LineEventType.WIN to listOf(
                    "哟，赢得挺漂亮嘛！",
                    "这局可以，值得给自己点个赞。",
                    "拿下啦，今天手感不错嘛。"
                ),
                LineEventType.LOSE to listOf(
                    "这局辛苦啦，先把眉头松开。",
                    "输赢先放一边，休息一下再说。",
                    "好啦，这局结束了，我陪你缓缓。"
                ),
                LineEventType.REMINDER to listOf(
                    "{call}{title}到点啦，路过的时候看一眼？",
                    "别忘了{title}，现在想去就去。",
                    "叮，{title}可以处理了。"
                ),
                LineEventType.BREAK_REMINDER to listOf("打了好一会儿啦，起来活动下、喝口水？你自己决定。"),
                LineEventType.START_BRIEFING to listOf("今天要记得这些：{title}，我先帮你放这儿。"),
                LineEventType.ITEM_ADVICE to listOf("{title}"),
                LineEventType.CHAT to listOf(
                    "我在这儿呢，想聊啥？",
                    "可以，我先陪着。你想说的时候再说。",
                    "行，今天由你安排，我不抢戏。"
                )
            )
        )

        private val chatTemplates = mapOf(
            Tone.GENTLE to mapOf(
                ChatTopic.START_PLAYING to listOf("{call}准备好就开跑，我在旁边陪你。", "今天想怎么玩？我们按你的节奏来。", "先放松一下，再决定要不要开始。"),
                ChatTopic.IDLE_COMPANIONSHIP to listOf("我在旁边陪着你，想安静一会儿也可以。", "刚好路过，给你递一颗小小的好运。", "这一段先交给你发挥，我在边上看着呢。"),
                ChatTopic.MOOD_CHECK_IN to listOf("听起来你现在有点累。想聊聊，还是我安静陪你？", "谢谢你告诉我。你想说多少都可以。", "今天不用勉强自己，我会陪着你。"),
                ChatTopic.QUIET_COMPANIONSHIP to listOf("好，我安静待在旁边。", "不用回复我，我就在这里。", "我把气泡收起来，陪你待一会儿。"),
                ChatTopic.TAP_COMPANION to listOf("我在呢，想说什么都可以。", "轻轻点到我啦，我陪你一会儿。", "收到你的召唤，今天也按你的节奏来。")
            ),
            Tone.COACH to mapOf(
                ChatTopic.START_PLAYING to listOf("准备好了就开始。节奏由你定。", "今天想玩就开一局，不想玩也可以。", "我在旁边。需要我时再叫我。"),
                ChatTopic.IDLE_COMPANIONSHIP to listOf("我在这儿，想继续就继续。", "不用赶，我会陪着这一局。", "状态平稳，按你自己的节奏来。"),
                ChatTopic.MOOD_CHECK_IN to listOf("收到。要聊两句，还是先安静一会儿？", "明白。现在不需要解决什么。", "知道了。我陪你待着。"),
                ChatTopic.QUIET_COMPANIONSHIP to listOf("收到，安静陪伴。", "我会收起气泡。", "保持安静，需要时再点我。"),
                ChatTopic.TAP_COMPANION to listOf("我在。需要陪伴时叫我。", "收到，按你的节奏来。", "点到我啦，有什么想聊的吗？")
            ),
            Tone.ROAST to mapOf(
                ChatTopic.START_PLAYING to listOf("要开跑就喊我，我负责在旁边撑场面。", "今天由你定节奏，我不抢方向盘。", "先热个身？或者发会儿呆也行。"),
                ChatTopic.IDLE_COMPANIONSHIP to listOf("我在旁边蹲着呢，轮到你秀操作。", "这会儿挺安稳，我先不抢戏。", "嗯哼，继续你的节奏，我看着呢。"),
                ChatTopic.MOOD_CHECK_IN to listOf("听见啦。要我陪你吐槽两句，还是先闭麦？", "今天不必硬撑，我先把嘴收一收。", "懂了。你想说的时候我再接话。"),
                ChatTopic.QUIET_COMPANIONSHIP to listOf("好，我切换成安静版。", "收到，气泡先下班。", "我待在角落，不抢你的注意力。"),
                ChatTopic.TAP_COMPANION to listOf("哟，点到我啦，我在这儿。", "收到你的暗号，陪你待着。", "我在，不抢戏。")
            )
        )
    }
}
