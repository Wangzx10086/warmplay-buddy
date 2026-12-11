package com.warmplaybuddy

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.net.Uri
import android.widget.Toast
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.viewinterop.AndroidView
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.warmplaybuddy.domain.AdviceKind
import com.warmplaybuddy.domain.ChatTopic
import com.warmplaybuddy.domain.CompanionProfile
import com.warmplaybuddy.domain.CompanionLevel
import com.warmplaybuddy.domain.GameSituation
import com.warmplaybuddy.domain.ItemCoach
import com.warmplaybuddy.domain.ItemType
import com.warmplaybuddy.domain.ItemStock
import com.warmplaybuddy.domain.ItemStocks
import com.warmplaybuddy.domain.LineEvent
import com.warmplaybuddy.domain.LineEventType
import com.warmplaybuddy.domain.ChatTurn
import com.warmplaybuddy.domain.LineGenerator
import com.warmplaybuddy.domain.PersonaRules
import com.warmplaybuddy.domain.PersonaMode
import com.warmplaybuddy.domain.FullPersonaCard
import com.warmplaybuddy.domain.RemainingTargets
import com.warmplaybuddy.domain.StickerCatalog
import com.warmplaybuddy.domain.StickerSelection
import com.warmplaybuddy.domain.Tone
import com.warmplaybuddy.domain.ReminderRule
import com.warmplaybuddy.domain.ReminderKind
import com.warmplaybuddy.domain.DataStatus
import java.time.LocalTime
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var projectionPermission: ActivityResultLauncher<Intent>
    private lateinit var overlayPermission: ActivityResultLauncher<Intent>
    private lateinit var notificationPermission: ActivityResultLauncher<String>
    private lateinit var repository: ProfileRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = ProfileRepository(this)
        ReminderScheduler.scheduleAll(this)
        projectionPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == Activity.RESULT_OK && data != null) {
                val serviceIntent = Intent(this, CompanionService::class.java)
                    .putExtra(CompanionService.EXTRA_RESULT_CODE, result.resultCode)
                    .putExtra(CompanionService.EXTRA_RESULT_DATA, data)
                ContextCompat.startForegroundService(this, serviceIntent)
            } else {
                Toast.makeText(this, "未授权屏幕采集，陪玩服务没有启动。", Toast.LENGTH_LONG).show()
            }
        }
        overlayPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            if (Settings.canDrawOverlays(this)) requestNotificationPermission()
            else Toast.makeText(this, "需要悬浮窗权限才能显示搭子。", Toast.LENGTH_LONG).show()
        }
        notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) requestScreenCapturePermission()
            else {
                Toast.makeText(this, "系统不会在通知栏显示提醒，但可继续授权截屏并启动陪玩。", Toast.LENGTH_LONG).show()
                requestScreenCapturePermission()
            }
        }
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    BuddyApp(repository, onStartCompanion = ::startCompanion)
                }
            }
        }
    }

    private fun startCompanion() {
        if (CompanionService.running) {
            Toast.makeText(this, "陪玩已经开启。", Toast.LENGTH_SHORT).show()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            overlayPermission.launch(intent)
            return
        }
        requestNotificationPermission()
    }

    private fun requestNotificationPermission() {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            requestScreenCapturePermission()
        }
    }

    private fun requestScreenCapturePermission() {
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionPermission.launch(manager.createScreenCaptureIntent())
    }
}

private enum class AppPage(val label: String) {
    HOME("陪玩"),
    PERSONA("搭子"),
    REMINDERS("提醒"),
    ITEMS("道具建议"),
    CHAT("闲聊"),
    MODEL("模型"),
    KEYWORDS("识别词"),
    MORE("更多")
}

@Composable
private fun BuddyApp(repository: ProfileRepository, onStartCompanion: () -> Unit) {
    val scope = rememberCoroutineScope()
    var profile by remember { mutableStateOf(CompanionProfile()) }
    var page by remember { mutableStateOf(AppPage.HOME) }
    var status by remember { mutableStateOf("") }
    var sessionToneOverride by remember { mutableStateOf<Tone?>(null) }

    val appContext = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(repository) {
        runCatching {
            appContext.assets.open("sticker/catalog.json").bufferedReader().use { it.readText() }
        }.getOrNull()?.let { StickerCatalog.loadCatalog(it) }
        profile = repository.readProfile()
    }

    Scaffold(
        bottomBar = {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                listOf(AppPage.HOME, AppPage.PERSONA, AppPage.REMINDERS, AppPage.MORE).forEach { item ->
                    TextButton(onClick = { page = item }) { Text(item.label) }
                }
            }
        }
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("暖游搭子", style = MaterialTheme.typography.headlineMedium)
            when (page) {
                AppPage.HOME -> HomePage(profile, onNavigate = { page = it }, onStartCompanion = onStartCompanion)
                AppPage.PERSONA -> PersonaPage(
                    profile = profile,
                    activeTone = sessionToneOverride ?: profile.persona.tone,
                    onChange = { profile = it },
                    onTemporaryTone = { sessionToneOverride = it },
                    onSave = {
                        scope.launch {
                            runCatching { repository.writeProfile(profile) }
                                .onSuccess { status = "搭子设置已保存" }
                                .onFailure { status = "保存失败，请重试" }
                        }
                    },
                    onOpenModelSettings = { page = AppPage.MODEL }
                )
                AppPage.REMINDERS -> ReminderPage(status = { status = it })
                AppPage.ITEMS -> ItemAdvicePage(profile)
                AppPage.CHAT -> ChatPage(profile.copy(persona = profile.persona.copy(tone = sessionToneOverride ?: profile.persona.tone)))
                AppPage.MODEL -> ModelSettingsPage(onDone = { page = AppPage.PERSONA }, onStatus = { status = it })
                AppPage.KEYWORDS -> KeywordSettingsPage(onDone = { page = AppPage.MORE }, onStatus = { status = it })
                AppPage.MORE -> MorePage(onNavigate = { page = it })
            }
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun MorePage(onNavigate: (AppPage) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember { context.getSharedPreferences("wb.v1.companion", Context.MODE_PRIVATE) }
    var itemAdviceEnabled by remember { mutableStateOf(preferences.getBoolean("item_advice_enabled", false)) }
    var continuousVoiceEnabled by remember { mutableStateOf(preferences.getBoolean("continuous_voice_enabled", false)) }
    var voicePermissionMessage by remember { mutableStateOf("") }
    val voicePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        continuousVoiceEnabled = granted
        preferences.edit().putBoolean("continuous_voice_enabled", granted).apply()
        voicePermissionMessage = if (granted) "已允许关卡中持续听我说话。" else "未获得麦克风权限，持续听已关闭。"
    }
    var idleInterval by remember { mutableStateOf(preferences.getInt("idle_interval_minutes", 8)) }
    var breakThreshold by remember { mutableStateOf(preferences.getInt("break_threshold_minutes", 0)) }
    Text("游戏中的辅助内容")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("道具时机主动提醒")
        Checkbox(checked = itemAdviceEnabled, onCheckedChange = {
            itemAdviceEnabled = it
            preferences.edit().putBoolean("item_advice_enabled", it).apply()
        })
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("关卡中持续听我说话")
        Checkbox(checked = continuousVoiceEnabled, onCheckedChange = {
            if (it && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                voicePermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                continuousVoiceEnabled = it
                preferences.edit().putBoolean("continuous_voice_enabled", it).apply()
            }
        })
    }
    if (voicePermissionMessage.isNotBlank()) Text(voicePermissionMessage)
    Text("开启后仅在陪玩服务运行且识别到关卡倒计时期间收音；离开关卡、停止陪玩或安静模式会停止。语音内容会发送给已配置的模型服务商。")
    Text("游戏中陪伴频率")
    SelectionMenu("主动陪伴", listOf("关闭" to 0, "偶尔（约 8 分钟）" to 8, "适中（约 5 分钟）" to 5), idleInterval) {
        idleInterval = it
        preferences.edit().putInt("idle_interval_minutes", it).apply()
    }
    Text("连续陪玩休息提醒")
    SelectionMenu("休息提醒", listOf("关闭" to 0, "30 分钟" to 30, "45 分钟" to 45, "60 分钟" to 60), breakThreshold) {
        breakThreshold = it
        preferences.edit().putInt("break_threshold_minutes", it).apply()
    }
    Text("屏幕信息只在这台手机上识别，只把整理出的局势字段发给模型生成一句话。")
    OutlinedButton(onClick = { onNavigate(AppPage.ITEMS) }, Modifier.fillMaxWidth()) { Text("道具时机建议") }
    OutlinedButton(onClick = { onNavigate(AppPage.CHAT) }, Modifier.fillMaxWidth()) { Text("陪伴闲聊") }
    OutlinedButton(onClick = { onNavigate(AppPage.MODEL) }, Modifier.fillMaxWidth()) { Text("模型与隐私设置") }
    OutlinedButton(onClick = { onNavigate(AppPage.KEYWORDS) }, Modifier.fillMaxWidth()) { Text("输赢识别词校准") }
}

@Composable
private fun HomePage(profile: CompanionProfile, onNavigate: (AppPage) -> Unit, onStartCompanion: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var todayRules by remember { mutableStateOf(AndroidReminderStore(context).readRules()) }
    LaunchedEffect(Unit) { todayRules = AndroidReminderStore(context).readRules() }
    var showPermissionGuide by remember { mutableStateOf(false) }
    Text("${profile.persona.name} 在这里陪你。提醒和玩法字段当前均为演示样例。")
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("今日提醒", style = MaterialTheme.typography.titleMedium)
            todayRules.filter { it.enabled }.forEach { rule ->
                Text("${rule.time.hour.toString().padStart(2, '0')}:${rule.time.minute.toString().padStart(2, '0')}  ${rule.title} · ${if (rule.status == DataStatus.DEMO) "演示数据" else "已核实"}")
            }
        }
    }
    Button(onClick = { onNavigate(AppPage.PERSONA) }, Modifier.fillMaxWidth()) { Text("定制我的搭子") }
    OutlinedButton(onClick = { onNavigate(AppPage.REMINDERS) }, Modifier.fillMaxWidth()) { Text("管理提醒") }
    Button(onClick = { showPermissionGuide = true }, Modifier.fillMaxWidth()) { Text("开始陪玩") }
    if (showPermissionGuide) {
        AlertDialog(
            onDismissRequest = { showPermissionGuide = false },
            title = { Text("开始前需要授权") },
            text = {
                Text("悬浮窗用于显示角落搭子。屏幕采集用于在本机 OCR 结算文字，画面不会上传。前台服务通知用于显示运行状态和停止入口。后台电量管理设置可选，各品牌路径不同，不能保证系统不会停止服务。")
            },
            confirmButton = {
                TextButton(onClick = {
                    showPermissionGuide = false
                    onStartCompanion()
                }) { Text("继续授权") }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionGuide = false }) { Text("暂不") }
            }
        )
    }
}

@Composable
private fun PersonaPage(
    profile: CompanionProfile,
    activeTone: Tone,
    onChange: (CompanionProfile) -> Unit,
    onTemporaryTone: (Tone?) -> Unit,
    onSave: () -> Unit,
    onOpenModelSettings: () -> Unit = {}
) {
    val persona = profile.persona
    var command by remember { mutableStateOf("") }
    var commandStatus by remember { mutableStateOf("") }

    OutlinedTextField(
        value = persona.name,
        onValueChange = { value -> onChange(profile.copy(persona = persona.copy(name = value.take(12)))) },
        label = { Text("搭子昵称") }, modifier = Modifier.fillMaxWidth()
    )
    SelectionMenu("默认语气", Tone.entries.map { tone -> tone.label to tone }, persona.tone) { tone ->
        onChange(profile.copy(persona = persona.copy(tone = tone, legacyStyle = tone.legacyStyle)))
        onTemporaryTone(null)
    }
    SelectionMenu("人设模式", listOf("经典单性格" to PersonaMode.CLASSIC, "完整人物卡" to PersonaMode.FULL_CARD), persona.personaMode) { mode ->
        onChange(profile.copy(persona = persona.copy(personaMode = mode)))
    }
    if (persona.personaMode == PersonaMode.FULL_CARD) {
        Text("填写你自己的原创设定或人物气质描述。人物设定会发送给已配置的模型服务商，未连接模型时只使用经典本地话术。")
        val card = persona.fullCard ?: FullPersonaCard()
        PersonaCardField("人物身份", card.identity) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(identity = it)))) }
        PersonaCardField("性格特质", card.traits) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(traits = it)))) }
        PersonaCardField("说话风格", card.speakingStyle) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(speakingStyle = it)))) }
        PersonaCardField("爱好和习惯", card.hobbies) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(hobbies = it)))) }
        PersonaCardField("常用表达", card.catchphrases) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(catchphrases = it)))) }
        PersonaCardField("雷区/不喜欢的事", card.boundaries) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(boundaries = it)))) }
        PersonaCardField("与玩家的关系", card.relationship) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(relationship = it)))) }
        PersonaCardField("整段补充设定（最多 800 字）", card.description, 800) { onChange(profile.copy(persona = persona.copy(fullCard = card.copy(description = it)))) }
    }
    SelectionMenu("性格", listOf("温柔陪伴", "元气活泼", "沉稳可靠").map { it to it }, persona.personality) {
        onChange(profile.copy(persona = persona.copy(personality = it)))
    }
    SelectionMenu("轮廓", StickerCatalog.bodies.map { it.label to it.id }, profile.sticker.body) {
        onChange(profile.copy(sticker = profile.sticker.copy(body = it)))
    }
    SelectionMenu("底色", StickerCatalog.colors.map { it.label to it.id }, profile.sticker.color) {
        onChange(profile.copy(sticker = profile.sticker.copy(color = it)))
    }
    SelectionMenu("表情", StickerCatalog.expressions.map { it.label to it.id }, profile.sticker.expression) {
        onChange(profile.copy(sticker = profile.sticker.copy(expression = it)))
    }
    SelectionMenu("服装", StickerCatalog.outfits.map { it.label to it.id }, profile.sticker.outfit) {
        onChange(profile.copy(sticker = profile.sticker.copy(outfit = it)))
    }
    SelectionMenu("配件", StickerCatalog.accessories.map { it.label to it.id }, profile.sticker.accessory) {
        onChange(profile.copy(sticker = profile.sticker.copy(accessory = it)))
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { context -> StickerView(context) },
            update = { it.setSelection(profile.sticker) },
            modifier = Modifier.size(220.dp)
        )
    }
    SelectionMenu("陪伴偏好", listOf("安静" to CompanionLevel.QUIET, "适度互动" to CompanionLevel.MODERATE, "主动" to CompanionLevel.ACTIVE), persona.companionLevel) {
        onChange(profile.copy(persona = persona.copy(companionLevel = it)))
    }
    OutlinedTextField(
        value = persona.call,
        onValueChange = { onChange(profile.copy(persona = persona.copy(call = it.take(8)))) },
        label = { Text("称呼") }, modifier = Modifier.fillMaxWidth()
    )
    OutlinedTextField(
        value = persona.catchphrase,
        onValueChange = { onChange(profile.copy(persona = persona.copy(catchphrase = it.take(20)))) },
        label = { Text("口头禅") }, modifier = Modifier.fillMaxWidth()
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("允许吐槽玩笑")
        Checkbox(
            checked = persona.jokeEnabled,
            onCheckedChange = { onChange(profile.copy(persona = persona.copy(jokeEnabled = it))) }
        )
    }
    OutlinedTextField(
        value = command,
        onValueChange = { command = it },
        label = { Text("语气指令，例如“温柔一点”或“以后教练模式”") }, modifier = Modifier.fillMaxWidth()
    )
    OutlinedButton(onClick = {
        val parsed = PersonaRules.parseToneCommand(command)
        if (parsed.kind == com.warmplaybuddy.domain.ToneCommand.Kind.CHANGE_TONE && parsed.tone != null) {
            if (parsed.persistAsDefault) {
                onChange(profile.copy(persona = persona.copy(tone = parsed.tone, legacyStyle = parsed.tone.legacyStyle)))
                onTemporaryTone(null)
                commandStatus = "已设为默认语气，请保存搭子设置"
            } else {
                onTemporaryTone(parsed.tone)
                commandStatus = "本次语气已切换，默认设置未更改"
            }
        } else {
            commandStatus = when (parsed.kind) {
                com.warmplaybuddy.domain.ToneCommand.Kind.EMPTY -> "请输入语气指令"
                com.warmplaybuddy.domain.ToneCommand.Kind.RESET_TO_DEFAULT -> {
                    onTemporaryTone(null)
                    "已切回默认语气：${profile.persona.tone.label}"
                }
                com.warmplaybuddy.domain.ToneCommand.Kind.AMBIGUOUS -> "指令含多个语气，请选一个"
                else -> "暂不支持这条指令"
            }
        }
    }) { Text("应用语气指令") }
    if (commandStatus.isNotBlank()) Text(commandStatus)
    Text("当前预览：${persona.name} · ${profile.sticker.body} · ${activeTone.label}")
    var preview by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(persona, activeTone) {
        val generator = LineGenerator(chooseIndex = { 0 })
        val voice = persona.copy(tone = activeTone)
        preview = listOf(
            "胜利" to LineEvent(LineEventType.WIN),
            "未通关" to LineEvent(LineEventType.LOSE),
            "提醒" to LineEvent(LineEventType.REMINDER, reminderTitle = "每日签到"),
            "闲聊" to LineEvent(LineEventType.CHAT, chatTopic = ChatTopic.START_PLAYING)
        ).map { (label, event) -> "$label · ${generator.generate(voice, event)}" }
    }
    preview.forEach { Text(it) }
    OutlinedButton(onClick = onOpenModelSettings, Modifier.fillMaxWidth()) { Text("模型话术与隐私设置") }
    Button(onClick = onSave, Modifier.fillMaxWidth()) { Text("保存搭子") }
}

@Composable
private fun PersonaCardField(label: String, value: String, maxLength: Int = 160, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(maxLength)) },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun <T> SelectionMenu(label: String, values: List<Pair<String, T>>, selected: T, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val currentLabel = values.firstOrNull { it.second == selected }?.first.orEmpty()
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { expanded = true }, Modifier.fillMaxWidth()) { Text(currentLabel) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { (optionLabel, value) ->
                DropdownMenuItem(text = { Text(optionLabel) }, onClick = {
                    onSelect(value)
                    expanded = false
                })
            }
        }
    }
}

@Composable
private fun ReminderPage(status: (String) -> Unit = {}) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val exactAlarmAllowed = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    } else true
    Text("按设备本地时间提醒。未申请精确闹钟特殊访问时，系统可能延迟通知。活动时间为演示数据。")
    if (Build.VERSION.SDK_INT >= 31 && !exactAlarmAllowed) {
        OutlinedButton(onClick = {
            val intent = Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
            context.startActivity(intent)
        }, Modifier.fillMaxWidth()) { Text("开启准点提醒访问") }
    }
    var rules by remember { mutableStateOf(AndroidReminderStore(context).readRules()) }
    var completed by remember { mutableStateOf(setOf<Int>()) }
    var snoozed by remember { mutableStateOf(setOf<Int>()) }
    var demoNotice by remember { mutableStateOf("") }
    LaunchedEffect(Unit) {
        val preferences = context.getSharedPreferences("wb.v1.reminders", Context.MODE_PRIVATE)
        rules = AndroidReminderStore(context).readRules()
        completed = rules.indices.filterTo(mutableSetOf()) {
            preferences.getString("completed_date_${rules[it].id}", null) == java.time.LocalDate.now().toString()
        }
    }
    rules.forEachIndexed { index, rule ->
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("${rule.time.hour.toString().padStart(2, '0')}:${rule.time.minute.toString().padStart(2, '0')} · ${rule.title}", style = MaterialTheme.typography.titleMedium)
                Text("${if (rule.status == DataStatus.DEMO) "演示数据" else "已核实"} · 当前设备本地时区")
                OutlinedTextField(
                    value = rule.title,
                    onValueChange = { value ->
                        val updated = rule.copy(title = value.take(40))
                        rules = rules.toMutableList().also { it[index] = updated }
                        ReminderScheduler.updateRule(context, index, updated)
                    },
                    label = { Text("提醒名称") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rule.content,
                    onValueChange = { value ->
                        val updated = rule.copy(content = value.take(120))
                        rules = rules.toMutableList().also { it[index] = updated }
                        ReminderScheduler.updateRule(context, index, updated)
                    },
                    label = { Text("提醒内容") },
                    modifier = Modifier.fillMaxWidth()
                )
                Slider(
                    value = rule.time.hour.toFloat(),
                    onValueChange = { value ->
                        val updated = rule.copy(time = LocalTime.of(value.toInt().coerceIn(0, 23), rule.time.minute))
                        rules = rules.toMutableList().also { it[index] = updated }
                    },
                    onValueChangeFinished = { rules.getOrNull(index)?.let { ReminderScheduler.updateRule(context, index, it) } },
                    valueRange = 0f..23f
                )
                Text("分钟 ${rule.time.minute.toString().padStart(2, '0')}")
                Slider(
                    value = rule.time.minute.toFloat(),
                    onValueChange = { value ->
                        val updated = rule.copy(time = LocalTime.of(rule.time.hour, value.toInt().coerceIn(0, 59)))
                        rules = rules.toMutableList().also { it[index] = updated }
                    },
                    onValueChangeFinished = { rules.getOrNull(index)?.let { ReminderScheduler.updateRule(context, index, it) } },
                    valueRange = 0f..59f,
                    steps = 58
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        completed = completed + index
                        snoozed = snoozed - index
                        ReminderScheduler.markCompleted(context, rule.id)
                    }) { Text(if (index in completed) "已完成" else "完成") }
                    TextButton(onClick = {
                        snoozed = snoozed + index
                        ReminderScheduler.snooze(context, rule.id)
                    }) { Text(if (index in snoozed) "已稍后" else "稍后") }
                    TextButton(onClick = {
                        val nextEnabled = !rule.enabled
                        if (nextEnabled) completed = completed - index
                        val updated = rule.copy(enabled = nextEnabled)
                        rules = rules.toMutableList().also { it[index] = updated }
                        ReminderScheduler.updateRule(context, index, updated)
                    }) { Text(if (rule.enabled) "暂停" else "启用") }
                }
            }
        }
    }
    Spacer(Modifier.height(4.dp))
    OutlinedButton(onClick = {
        demoNotice = "这是一条测试提醒，不会更改待办状态。"
        ReminderScheduler.showDemo(context)
    }, Modifier.fillMaxWidth()) { Text("演示提醒") }
    if (demoNotice.isNotBlank()) Text(demoNotice, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun ItemAdvicePage(profile: CompanionProfile) {
    var scattered by remember { mutableStateOf(false) }
    var cannotFind by remember { mutableStateOf(false) }
    var urgent by remember { mutableStateOf(false) }
    var fewTargets by remember { mutableStateOf(false) }
    var manyTargets by remember { mutableStateOf(false) }
    var timeAtMostHalf by remember { mutableStateOf(false) }
    var largeTargetNearby by remember { mutableStateOf(false) }
    var growthCanClearArea by remember { mutableStateOf(false) }
    var stocks by remember { mutableStateOf(ItemStocks()) }
    var result by remember { mutableStateOf("") }

    Text("根据你手动选择的局势给一条建议。不会读取游戏画面，也不会记录使用结果。")
    CheckOption("小目标分散", scattered) { scattered = it }
    CheckOption("找不到目标或在绕圈", cannotFind) { cannotFind = it }
    CheckOption("时间告急", urgent) { urgent = it }
    CheckOption("只差少量目标", fewTargets) { fewTargets = it }
    CheckOption("还差很多目标", manyTargets) { manyTargets = it }
    CheckOption("剩余时间不超过本局一半", timeAtMostHalf) { timeAtMostHalf = it }
    CheckOption("附近有吞不下的大目标", largeTargetNearby) { largeTargetNearby = it }
    CheckOption("变大后能清理一片", growthCanClearArea) { growthCanClearArea = it }
    Text("道具库存（未知时会使用条件式建议）", style = MaterialTheme.typography.titleSmall)
    ItemType.entries.forEach { item ->
        val currentStock = stocks.forItem(item)
        SelectionMenu(
            label = when (item) {
                ItemType.ADD_TIME -> "加时间"
                ItemType.DIRECTION_GUIDE -> "方向指引"
                ItemType.MAGNET -> "磁铁"
                ItemType.GROW_BLACK_HOLE -> "黑洞变大"
            },
            values = listOf("未知" to ItemStock.UNKNOWN, "可用" to ItemStock.AVAILABLE, "用完" to ItemStock.SPENT),
            selected = currentStock
        ) { value ->
            stocks = when (item) {
                ItemType.ADD_TIME -> stocks.copy(addTime = value)
                ItemType.DIRECTION_GUIDE -> stocks.copy(directionGuide = value)
                ItemType.MAGNET -> stocks.copy(magnet = value)
                ItemType.GROW_BLACK_HOLE -> stocks.copy(growBlackHole = value)
            }
        }
    }
    Button(onClick = {
        val advice = ItemCoach.advise(
            situation = GameSituation(
                timeCritical = urgent,
                remainingTargets = when {
                    fewTargets -> RemainingTargets.FEW
                    manyTargets -> RemainingTargets.MANY
                    else -> null
                },
                cannotFindTargets = cannotFind,
                smallTargetsScattered = scattered,
                timeAtMostHalf = timeAtMostHalf,
                largeTargetNearby = largeTargetNearby,
                growthCanClearArea = growthCanClearArea
            ),
            stocks = stocks
        )
        result = when (advice.kind) {
            AdviceKind.USE_ITEM -> {
                val itemName = when (advice.item) {
                com.warmplaybuddy.domain.ItemType.ADD_TIME -> "加时间"
                com.warmplaybuddy.domain.ItemType.DIRECTION_GUIDE -> "方向指引"
                com.warmplaybuddy.domain.ItemType.MAGNET -> "磁铁"
                com.warmplaybuddy.domain.ItemType.GROW_BLACK_HOLE -> "黑洞变大"
                null -> "查看局势"
                }
                val wording = if (advice.stock == ItemStock.UNKNOWN) "如果还有$itemName，可以考虑使用" else "可以考虑使用$itemName"
                "$wording。依据：${advice.reportedFacts.joinToString("、")}"
            }
            AdviceKind.ASK_FOR_DETAIL -> "还缺少一项关键信息。"
            AdviceKind.GENERAL_TIP -> "可以先稳稳收集身边能触达的目标。"
        }
    }, Modifier.fillMaxWidth()) { Text("给我一条建议") }
    if (result.isNotBlank()) Text(result)
    Text("语气：${profile.persona.tone.label}")
}

private const val MODEL_PREFERENCES = "wb.v1.model"
private const val DEFAULT_MODEL_ENDPOINT = "https://api.openai.com/v1/chat/completions"

@Composable
private fun ModelConnectionSettings(onStatus: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var endpoint by remember { mutableStateOf(DEFAULT_MODEL_ENDPOINT) }
    var model by remember { mutableStateOf("") }
    var modelEnabled by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        val preferences = context.getSharedPreferences(MODEL_PREFERENCES, Context.MODE_PRIVATE)
        endpoint = preferences.getString("endpoint", endpoint) ?: endpoint
        model = preferences.getString("model", "") ?: ""
        modelEnabled = preferences.getBoolean("enabled", false)
    }
    OutlinedTextField(endpoint, { endpoint = it }, label = { Text("模型接口地址") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(model, { model = it }, label = { Text("模型名称") }, modifier = Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("启用云端模型话术")
        Checkbox(checked = modelEnabled, onCheckedChange = { modelEnabled = it })
    }
    OutlinedButton(onClick = {
        if (modelEnabled && !endpoint.trim().startsWith("https://", ignoreCase = true)) {
            onStatus("启用云端模型时，接口地址必须是完整的 HTTPS 地址")
            return@OutlinedButton
        }
        if (modelEnabled && model.isBlank()) {
            onStatus("请填写模型名称后再启用云端模型")
            return@OutlinedButton
        }
        context.getSharedPreferences(MODEL_PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString("endpoint", endpoint.trim())
            .putString("model", model.trim())
            .putBoolean("enabled", modelEnabled)
            .apply()
        onStatus(if (modelEnabled) "已启用模型优先，失败时使用本地话术" else "已关闭模型，使用本地话术")
    }, Modifier.fillMaxWidth()) { Text("保存模型设置") }
}

@Composable
private fun ChatPage(profile: CompanionProfile) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var response by remember { mutableStateOf("") }
    var modelStatus by remember { mutableStateOf("") }
    var inputEnabled by remember { mutableStateOf(true) }
    var input by remember { mutableStateOf("") }
    var messages by remember { mutableStateOf(listOf<Pair<Boolean, String>>()) }
    var startSpeechAfterPermission by remember { mutableStateOf(false) }
    val microphonePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startSpeechAfterPermission = true else modelStatus = "未获得麦克风权限，请直接输入文字。"
    }
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (spoken.isNotBlank()) input = spoken
    }
    LaunchedEffect(Unit) {
        inputEnabled = context.getSharedPreferences("wb.v1.companion", Context.MODE_PRIVATE).getBoolean("input_enabled", true)
    }
    LaunchedEffect(startSpeechAfterPermission) {
        if (startSpeechAfterPermission) {
            startSpeechAfterPermission = false
            val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            }
            runCatching { speechLauncher.launch(intent) }
                .onFailure { modelStatus = "当前设备无法使用语音识别，请直接输入文字。" }
        }
    }
    val generator = remember { createLineGenerator(context) }
    Text("选择一个轻松话题。模型未配置或请求失败时会使用本地话术。")
    ModelConnectionSettings { modelStatus = it }
    if (modelStatus.isNotBlank()) Text(modelStatus)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("允许发送主动输入给模型")
        Checkbox(checked = inputEnabled, onCheckedChange = {
            inputEnabled = it
            context.getSharedPreferences("wb.v1.companion", Context.MODE_PRIVATE).edit().putBoolean("input_enabled", it).apply()
        })
    }
    if (inputEnabled) {
        Text("你输入或说出的话会发送给已配置的模型服务商处理。关闭后不会发送主动输入。")
        OutlinedTextField(input, { input = it }, label = { Text("想对搭子说什么") }, modifier = Modifier.fillMaxWidth())
        OutlinedButton(onClick = {
            val intent = Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
                putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                runCatching { speechLauncher.launch(intent) }
                    .onFailure { modelStatus = "当前设备无法使用语音识别，请直接输入文字。" }
            } else {
                microphonePermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }, Modifier.fillMaxWidth()) { Text("语音输入") }
        Button(onClick = {
            val text = input.trim()
            if (text.isNotEmpty()) {
                val history = messages.takeLast(6).map { (fromUser, message) ->
                    ChatTurn(if (fromUser) "user" else "assistant", message)
                }
                messages = (messages + (true to text)).takeLast(8)
                input = ""
                scope.launch {
                    val reply = generator.chat(profile.persona, history, text)
                    messages = (messages + (false to reply)).takeLast(8)
                    response = reply
                }
            }
        }, Modifier.fillMaxWidth()) { Text("发送") }
    }
    messages.forEach { (fromUser, text) -> Text(if (fromUser) "我：$text" else "搭子：$text") }
    listOf(
        "开跑鼓励" to ChatTopic.START_PLAYING,
        "心情反馈" to ChatTopic.MOOD_CHECK_IN,
        "安静陪伴" to ChatTopic.QUIET_COMPANIONSHIP
    ).forEach { (label, topic) ->
        OutlinedButton(onClick = {
            scope.launch {
                response = generator.generate(profile.persona, LineEvent(LineEventType.CHAT, chatTopic = topic))
            }
        }, Modifier.fillMaxWidth()) { Text(label) }
    }
    if (response.isNotBlank()) Text(response, style = MaterialTheme.typography.bodyLarge)
}

internal fun createLineGenerator(context: Context) = LineGenerator(
    modelProvider = {
        val preferences = context.getSharedPreferences(MODEL_PREFERENCES, Context.MODE_PRIVATE)
        if (!preferences.getBoolean("enabled", false)) null
        else {
            val endpoint = preferences.getString("endpoint", DEFAULT_MODEL_ENDPOINT) ?: DEFAULT_MODEL_ENDPOINT
            val model = preferences.getString("model", "") ?: ""
            if (!endpoint.startsWith("https://", ignoreCase = true) || model.isBlank()) null
            else HttpModelLineProvider(
                endpoint = endpoint,
                model = model,
                readApiKey = { AndroidKeystoreSecretStore(context).readModelApiKey() }
            )
        }
    }
)

@Composable
private fun ModelSettingsPage(onDone: () -> Unit, onStatus: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var apiKey by remember { mutableStateOf("") }
    var configured by remember { mutableStateOf(false) }
    val lastModelError by com.warmplaybuddy.domain.ModelErrorState.lastKind.collectAsState()
    LaunchedEffect(Unit) {
        configured = AndroidKeystoreSecretStore(context).readModelApiKey() != null
    }
    Text("启用后会发送搭子昵称、称呼、性格、语气、口头禅、事件类型及提醒标题。闲聊开启时会发送最近几条聊天记录，完整人物卡模式会发送人物卡内容。不会发送屏幕画面、OCR 全文、成绩或提醒以外的游戏记录。模型服务商会按自身政策处理收到的请求。")
    ModelConnectionSettings(onStatus)
    OutlinedTextField(
        apiKey,
        { apiKey = it },
        label = { Text("API 密钥") },
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth()
    )
    Text(if (configured) "设备上已保存密钥" else "未配置密钥，将使用本地话术")
    Text("最近一次模型请求：${lastModelError?.name ?: "无错误"}")
    Button(onClick = {
        scope.launch {
            runCatching { AndroidKeystoreSecretStore(context).writeModelApiKey(apiKey) }
                .onSuccess {
                    configured = true
                    apiKey = ""
                    onStatus("密钥已加密保存")
                }
                .onFailure { onStatus("密钥保存失败") }
        }
    }, Modifier.fillMaxWidth(), enabled = apiKey.isNotBlank()) { Text("加密保存密钥") }
    OutlinedButton(onClick = {
        scope.launch {
            AndroidKeystoreSecretStore(context).clearModelApiKey()
            configured = false
            apiKey = ""
            onStatus("已清除密钥，使用本地话术")
        }
    }, Modifier.fillMaxWidth(), enabled = configured) { Text("清除密钥并使用本地话术") }
    OutlinedButton(onClick = onDone, Modifier.fillMaxWidth()) { Text("返回搭子设置") }
}

@Composable
private fun KeywordSettingsPage(onDone: () -> Unit, onStatus: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentConfig = remember { KeywordConfigRepository(context).snapshot() }
    var winText by remember {
        mutableStateOf(currentConfig.rules.win.joinToString(","))
    }
    var loseText by remember {
        mutableStateOf(currentConfig.rules.lose.joinToString(","))
    }
    var verified by remember { mutableStateOf(currentConfig.verified) }
    var sampleNotice by remember { mutableStateOf("") }
    var overlapConfirmation by remember { mutableStateOf<Pair<String, String>?>(null) }
    var pendingEnable by remember { mutableStateOf(false) }
    Text("输入真实结算画面上稳定出现的短语。空白或冲突画面不会触发回应。保存关键词不会启用识别，需用真实胜负画面核对后再手动标记已校准。")
    OutlinedTextField(winText, { winText = it }, label = { Text("胜利关键词，用逗号分隔") }, modifier = Modifier.fillMaxWidth())
    OutlinedTextField(loseText, { loseText = it }, label = { Text("失败关键词，用逗号分隔") }, modifier = Modifier.fillMaxWidth())
    Text(if (verified) "已标记为已校准" else "识别暂未启用：关键词尚未标记为已校准")
    Button(onClick = {
        val wins = splitKeywords(winText)
        val losses = splitKeywords(loseText)
        val overlap = findKeywordOverlap(wins, losses)
        val rules = com.warmplaybuddy.domain.KeywordRules(wins, losses)
        if (wins.isEmpty() || losses.isEmpty() || com.warmplaybuddy.domain.hasIdenticalKeywords(rules)) {
            onStatus(if (com.warmplaybuddy.domain.hasIdenticalKeywords(rules)) "相同关键词不能同时用于胜利和失败" else "请分别提供胜利和失败关键词")
            return@Button
        }
        if (overlap != null) overlapConfirmation = overlap
        else saveKeywordConfiguration(context, wins, losses, onStatus) { verified = false }
    }, Modifier.fillMaxWidth()) { Text("保存关键词（保持识别关闭）") }
    OutlinedButton(onClick = {
        val wins = splitKeywords(winText)
        val losses = splitKeywords(loseText)
        val savedRules = KeywordConfigRepository(context).snapshot().rules
        val savedWins = savedRules.win
        val savedLosses = savedRules.lose
        val overlap = findKeywordOverlap(wins, losses)
        val rules = com.warmplaybuddy.domain.KeywordRules(wins, losses)
        if (wins.isEmpty() || losses.isEmpty() || com.warmplaybuddy.domain.hasIdenticalKeywords(rules) || wins != savedWins || losses != savedLosses) {
            onStatus(if (com.warmplaybuddy.domain.hasIdenticalKeywords(rules)) "相同关键词不能同时用于胜利和失败" else "请先保存当前关键词，再根据真实结算画面逐条确认")
        } else if (overlap != null) {
            overlapConfirmation = overlap
            pendingEnable = true
        } else {
            enableKeywordConfiguration(context, onStatus) { verified = true }
        }
    }, Modifier.fillMaxWidth(), enabled = !verified) { Text("我已用真实胜负画面确认，启用识别") }
    OutlinedButton(onClick = {
        KeywordConfigRepository(context).setVerified(false)
        notifyCompanionKeywordsChanged(context)
        verified = false
        onStatus("自动输赢回应已关闭")
    }, Modifier.fillMaxWidth(), enabled = verified) { Text("关闭自动识别") }
    OutlinedButton(onClick = {
        sampleNotice = "识别链路会等待结算画面并按已校准关键词去重。当前测试需用真实设备画面执行。"
    }, Modifier.fillMaxWidth()) { Text("查看校准说明") }
    if (sampleNotice.isNotBlank()) Text(sampleNotice)
    OutlinedButton(onClick = onDone, Modifier.fillMaxWidth()) { Text("返回更多") }
    overlapConfirmation?.let { pair ->
        AlertDialog(
            onDismissRequest = { overlapConfirmation = null; pendingEnable = false },
            title = { Text("关键词有包含关系") },
            text = { Text("“${pair.first}”与“${pair.second}”相互包含，可能增加误判。仍要${if (pendingEnable) "启用" else "保存"}吗？") },
            confirmButton = {
                TextButton(onClick = {
                    overlapConfirmation = null
                    if (pendingEnable) enableKeywordConfiguration(context, onStatus) { verified = true }
                    else saveKeywordConfiguration(context, splitKeywords(winText), splitKeywords(loseText), onStatus) { verified = false }
                    pendingEnable = false
                }) { Text("继续") }
            },
            dismissButton = { TextButton(onClick = { overlapConfirmation = null; pendingEnable = false }) { Text("返回修改") } }
        )
    }
}

internal fun splitKeywords(value: String): List<String> = value
    .split(',', '，', '\n')
    .map(String::trim)
    .filter(String::isNotEmpty)
    .distinct()

private fun findKeywordOverlap(wins: List<String>, losses: List<String>): Pair<String, String>? =
    wins.firstNotNullOfOrNull { win ->
        losses.firstOrNull { lose ->
            win.contains(lose, ignoreCase = true) || lose.contains(win, ignoreCase = true)
        }?.let { lose -> win to lose }
    }

private fun saveKeywordConfiguration(
    context: Context,
    wins: List<String>,
    losses: List<String>,
    onStatus: (String) -> Unit,
    onSaved: () -> Unit
) {
    KeywordConfigRepository(context).save(com.warmplaybuddy.domain.KeywordRules(wins, losses))
    notifyCompanionKeywordsChanged(context)
    onSaved()
    onStatus("关键词已保存，识别仍关闭。请用真实结算画面核对。")
}

private fun enableKeywordConfiguration(context: Context, onStatus: (String) -> Unit, onEnabled: () -> Unit) {
    KeywordConfigRepository(context).setVerified(true)
    notifyCompanionKeywordsChanged(context)
    onEnabled()
    onStatus("已启用这些关键词。若出现误判，请立即取消校准。")
}

private fun notifyCompanionKeywordsChanged(context: Context) {
    context.startService(Intent(context, CompanionService::class.java).setAction(CompanionService.ACTION_KEYWORDS_CHANGED))
}

private object ReminderScheduler {
    private const val PREFS = "wb.v1.reminders"
    private const val CHANNEL_ID = "warmplay_reminders"
    private const val BASE_REQUEST_CODE = 500
    private const val SNOOZE_REQUEST_CODE = 1_500

    fun updateRule(context: Context, index: Int, rule: ReminderRule) {
        val store = AndroidReminderStore(context)
        if (index !in store.readRules().indices) return
        store.writeRule(index, rule)
        if (rule.enabled) schedule(context, index) else cancel(context, index)
    }

    fun scheduleAll(context: Context) {
        AndroidReminderStore(context).readRules().forEachIndexed { index, rule ->
            if (rule.enabled) schedule(context, index) else cancel(context, index)
        }
    }

    fun markCompleted(context: Context, reminderId: String) {
        val index = findRuleIndex(context, reminderId) ?: return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("completed_date_$reminderId", java.time.LocalDate.now().toString())
            .apply()
        context.getSystemService(AlarmManager::class.java).cancel(snoozePendingIntent(context, index))
        schedule(context, index)
        NotificationManagerCompat.from(context).cancel(BASE_REQUEST_CODE + index)
    }

    fun snooze(context: Context, reminderId: String) {
        val index = findRuleIndex(context, reminderId) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rule = AndroidReminderStore(context).readRules().getOrNull(index) ?: return
        if (!rule.enabled ||
            prefs.getString("completed_date_${rule.id}", null) == java.time.LocalDate.now().toString()
        ) return
        context.getSystemService(NotificationManager::class.java).cancel(BASE_REQUEST_CODE + index)
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            System.currentTimeMillis() + SNOOZE_MS,
            snoozePendingIntent(context, index)
        )
    }

    fun resetDay(context: Context) {
        scheduleAll(context)
    }

    fun showDemo(context: Context) {
        showNotification(context, "这是一条测试提醒，不会修改真实待办。", DEMO_ID)
    }

    private fun schedule(context: Context, index: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rules = AndroidReminderStore(context).readRules()
        val rule = rules.getOrNull(index) ?: return
        if (!rule.enabled) return
        val now = LocalDateTime.now()
        val completedToday = prefs.getString("completed_date_${rule.id}", null) == now.toLocalDate().toString()
        val next = com.warmplaybuddy.domain.nextTriggerAt(rule, now, completedToday)
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val pendingIntent = pendingIntent(context, index)
        val triggerAt = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Build.VERSION.SDK_INT >= 31 && !alarmManager.canScheduleExactAlarms()) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } else {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    private fun cancel(context: Context, index: Int) {
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        alarmManager.cancel(pendingIntent(context, index))
        alarmManager.cancel(snoozePendingIntent(context, index))
    }

    private fun reminderPendingIntent(context: Context, index: Int, baseCode: Int) = PendingIntent.getBroadcast(
        context,
        baseCode + index,
        Intent(context, ReminderReceiver::class.java)
            .putExtra("index", index)
            .putExtra("reminderId", AndroidReminderStore(context).readRules().getOrNull(index)?.id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun snoozePendingIntent(context: Context, index: Int) =
        reminderPendingIntent(context, index, SNOOZE_REQUEST_CODE)

    private fun pendingIntent(context: Context, index: Int) =
        reminderPendingIntent(context, index, BASE_REQUEST_CODE)

    private fun findRuleIndex(context: Context, reminderId: String): Int? =
        AndroidReminderStore(context).readRules().indexOfFirst { it.id == reminderId }.takeIf { it >= 0 }

    fun deliver(context: Context, index: Int, expectedRuleId: String, onDone: () -> Unit) {
        val completion = com.warmplaybuddy.domain.CompletionOnce(onDone)
        val finish = completion::complete
        try {
            val rules = AndroidReminderStore(context).readRules()
            val rule = rules.getOrNull(index) ?: return finish()
            if (rule.id != expectedRuleId) {
                scheduleAll(context)
                return finish()
            }

            val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            if (!rule.enabled) return finish()
            if (preferences.getString("completed_date_${rule.id}", null) == java.time.LocalDate.now().toString()) {
                schedule(context, index)
                return finish()
            }
            if (Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                schedule(context, index)
                return finish()
            }

            val notificationId = BASE_REQUEST_CODE + index
            showNotification(context, "${rule.title}：${rule.content}", notificationId, index, rule.id)
            kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO
            ).launch {
                try {
                    val profile = runCatching { ProfileRepository(context).readProfile() }
                        .getOrDefault(CompanionProfile())
                    val line = createLineGenerator(context).generate(
                        profile.persona,
                        LineEvent(LineEventType.REMINDER, reminderTitle = rule.title)
                    )
                    if (line.isNotBlank()) showNotification(context, line, notificationId, index, rule.id)
                } catch (_: Exception) {
                    // The local reminder is already visible.
                } finally {
                    Handler(Looper.getMainLooper()).post { finish() }
                }
            }
            schedule(context, index)
        } catch (_: Exception) {
            finish()
        }
    }

    private fun showNotification(context: Context, text: String, id: Int, reminderIndex: Int? = null, reminderId: String? = null) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "日常提醒", NotificationManager.IMPORTANCE_DEFAULT))
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("暖游搭子")
            .setContentText(text)
            .setAutoCancel(true)
        reminderIndex?.let { index ->
            val complete = PendingIntent.getBroadcast(
                context, 1_000 + index,
                Intent(context, ReminderActionReceiver::class.java).putExtra("reminderId", reminderId).setAction(ACTION_COMPLETE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val snooze = PendingIntent.getBroadcast(
                context, 2_000 + index,
                Intent(context, ReminderActionReceiver::class.java).putExtra("reminderId", reminderId).setAction(ACTION_SNOOZE),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "完成", complete).addAction(0, "稍后 10 分钟", snooze)
        }
        manager.notify(id, builder.build())
    }

    private const val DEMO_ID = 999
    private const val ACTION_COMPLETE = "com.warmplaybuddy.reminder.COMPLETE"
    private const val ACTION_SNOOZE = "com.warmplaybuddy.reminder.SNOOZE"
    private const val SNOOZE_MS = 10 * 60 * 1000L
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        ReminderScheduler.deliver(
            context,
            intent.getIntExtra("index", -1),
            intent.getStringExtra("reminderId").orEmpty()
        ) { Handler(Looper.getMainLooper()).post { pending.finish() } }
    }
}

class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getStringExtra("reminderId").orEmpty()
        when (intent.action) {
            "com.warmplaybuddy.reminder.COMPLETE" -> ReminderScheduler.markCompleted(context, reminderId)
            "com.warmplaybuddy.reminder.SNOOZE" -> ReminderScheduler.snooze(context, reminderId)
        }
    }
}

class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        rescheduleReminders(context)
    }
}

class ReminderTimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        rescheduleReminders(context)
    }
}

private fun rescheduleReminders(context: Context) {
    ReminderScheduler.scheduleAll(context)
}

@Composable
private fun CheckOption(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label)
        TextButton(onClick = { onChange(!checked) }) { Text(if (checked) "已选择" else "选择") }
    }
}
