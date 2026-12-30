package com.jeezy.os

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.speech.RecognizerIntent
import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.math.sqrt
import android.media.AudioManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest

class NativeActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var request: Job? = null
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("jeezy_native", MODE_PRIVATE)
        setContent {
            var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions") ?: "https://api.openai.com/v1/chat/completions") }
            var model by remember { mutableStateOf(prefs.getString("model", "gpt-5.4-mini") ?: "gpt-5.4-mini") }
            var fallbackModel by remember { mutableStateOf(prefs.getString("fallback_model", "") ?: "") }
            var key by remember { mutableStateOf(SecureKeyStore.read(this@NativeActivity)) }
            var prompt by remember { mutableStateOf("") }
            var photo by remember { mutableStateOf<Bitmap?>(null) }
            val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    if (!words.isNullOrEmpty()) prompt = words[0]
                }
            }
            val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap -> photo = bitmap }
            var state by remember { mutableStateOf(ChatState()) }
            var requestStartedAt by remember { mutableLongStateOf(0L) }
            var telemetryNow by remember { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
            LaunchedEffect(state.phase) {
                if (state.phase == Phase.RUNNING) {
                    while (true) {
                        telemetryNow = android.os.SystemClock.elapsedRealtime()
                        delay(200)
                    }
                } else telemetryNow = android.os.SystemClock.elapsedRealtime()
            }
            var videoChat by remember { mutableStateOf(false) }
            var facePresent by remember { mutableStateOf(false) }
            var autoVoice by remember { mutableStateOf(false) }
            var crowdMicEnabled by remember { mutableStateOf(prefs.getBoolean("crowd_mic_hearing", false)) }
            var crowdLoudness by remember { mutableFloatStateOf(0f) }
            var crowdScreamUntil by remember { mutableLongStateOf(0L) }
            var autoMessage by remember { mutableStateOf("") }
            var knowledge by remember { mutableStateOf(KnowledgeLibrary.read(this@NativeActivity)) }
            var knowledgeStatus by remember { mutableStateOf("") }
            val importKnowledge = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if (uri != null) {
                    try {
                        knowledge = KnowledgeLibrary.importText(this@NativeActivity, uri)
                        knowledgeStatus = "Imported ${knowledge.length} characters. Included in AI requests."
                    } catch (e: Exception) { knowledgeStatus = e.message ?: "Import failed" }
                }
            }
            val speechPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) autoVoice = true
                else state = ChatState(Phase.ERROR, "Microphone permission is required for voice input")
            }
            val crowdMicPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) { crowdMicEnabled = true; prefs.edit().putBoolean("crowd_mic_hearing", true).apply() } else crowdMicEnabled = false
            }
            val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                if (granted) videoChat = true
                else state = ChatState(Phase.ERROR, "Camera permission is required for camera capture")
            }
            var boot by remember { mutableStateOf(true) }
            var settings by remember { mutableStateOf(false) }
            var systems by remember { mutableStateOf(false) }
            var voiceStudio by remember { mutableStateOf(false) }
            var spyTalkEnabled by remember { mutableStateOf(prefs.getBoolean("spy_talk", false)) }
            var crowdDensity by remember { mutableStateOf(prefs.getString("crowd_density", "Block") ?: "Block") }
            var reducedMotion by remember { mutableStateOf(prefs.getBoolean("reduced_motion", runCatching { android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false))) }
            var voiceOutputEnabled by remember { mutableStateOf(prefs.getBoolean("voice_output", true)) }
            var selectedProvider by remember { mutableStateOf(prefs.getString("provider", "OpenAI") ?: "OpenAI") }
            var availableModels by remember { mutableStateOf(emptyList<String>()) }
            var modelLoading by remember { mutableStateOf(false) }
            var ttsReady by remember { mutableStateOf(false) }
            var offlineVoices by remember { mutableStateOf(emptyList<android.speech.tts.Voice>()) }
            var voiceRefresh by remember { mutableIntStateOf(0) }
            var voicePreset by remember { mutableStateOf(prefs.getString("voice_preset", "Natural") ?: "Natural") }
            var selectedVoice by remember { mutableStateOf(prefs.getString("tts_voice", "") ?: "") }
            var selectedSpyVoice by remember { mutableStateOf(prefs.getString("spy_tts_voice", "") ?: "") }
            val comedicVoicePresets = listOf(
                "Bronx Fast Talk",
                "Bronx Deadpan",
                "Bronx Storyteller",
                "Bronx Bounce",
                "Brooklyn Comic",
                "Brooklyn Fast Talk",
                "Brooklyn Smooth",
                "Brooklyn Wisecracker",
                "Queens Dry Comic",
                "Queens Auntie",
                "Queens Fast Talk",
                "Staten Island Dry",
                "Uptown Hype",
                "Harlem Host",
                "Downtown Sarcastic",
                "Lower East Side Quip",
                "Coney Island Barker",
                "Bodega Regular",
                "Night Shift Deli",
                "Subway Announcer",
                "Taxi Driver Comic",
                "Corner Store Roast",
                "Block Captain",
                "Old-School New Yorker",
                "No-Nonsense Neighbor",
                "NYC Sports Fan",
                "NYC Radio Host",
                "NYC Game Show",
                "NYC Late-Night Host",
                "Rapid-Fire Roast",
                "Stand-Up Punchline",
                "Big Reaction Comic",
                "Tiny Voice Comic",
                "Deep Bass Comic",
                "Cartoon Sidekick",
                "Cartoon Villain",
                "Nervous Comic",
                "Sleepy Sarcasm",
                "Overconfident Hero",
                "Conspiracy Comic",
                "Friendly Heckler",
                "Dramatic Narrator",
                "Mock Serious",
                "Goofy Neighbor",
                "Excited Storyteller",
                "Whisper Comic",
                "Loud Hype Comic",
                "Deadpan Roast",
                "Cheeky Sidekick",
                "Fast-Talking Wiseguy"
            )
            var activeSpeaker by remember { mutableStateOf("jeezy") }
            var spySpeaking by remember { mutableStateOf(false) }
            var assistantSpeaking by remember { mutableStateOf(false) }
            val speech = remember(this) { TextToSpeech(this) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
            } }
            fun applyVoicePreset() {
                val (pitch, rate) = when (voicePreset) {
                    "Deep" -> 0.72f to 0.92f
                    "Cartoon" -> 1.65f to 1.22f
                    "Chipmunk" -> 1.95f to 1.38f
                    "Fast Talker" -> 1.05f to 1.42f
                    "Comedic" -> 1.38f to 1.08f
                    "Laid-back" -> 0.91f to 0.88f
                    "Animated" -> 1.58f to 1.16f
                    "Deadpan" -> 0.94f to 0.96f
                    "Storyteller" -> 1.02f to 0.90f
                    "Robot" -> 0.88f to 0.82f
                    else -> {
                        val styleIndex = comedicVoicePresets.indexOf(voicePreset)
                        if (styleIndex >= 0) (0.82f + styleIndex * 0.016f) to (0.88f + styleIndex * 0.011f)
                        else 1.0f to 1.0f
                    }
                }
                speech.setPitch(pitch)
                speech.setSpeechRate(rate)
            }
            val voiceStylePrompt = when {
                voicePreset.startsWith("Bronx") || voicePreset.startsWith("Brooklyn") || voicePreset.startsWith("Queens") || voicePreset.startsWith("NYC") ->
                    "Use an original New York conversational rhythm: brisk, confident, warm, and natural. Do not imitate a real person."
                voicePreset.contains("Cartoon") || voicePreset.contains("Goofy") || voicePreset.contains("Sidekick") ->
                    "Use an original animated-comedy cadence with expressive timing and playful emphasis. Do not imitate a known character."
                voicePreset.contains("Deadpan") || voicePreset.contains("Sarcasm") || voicePreset.contains("Dry") ->
                    "Use dry understated humor, precise timing, and a measured pace."
                voicePreset.contains("Hype") || voicePreset.contains("Excited") || voicePreset.contains("Sports") ->
                    "Use energetic upbeat delivery with clear punchy phrases."
                else -> "Use a distinct original comedic archetype, clear diction, and expressive pacing."
            }
            DisposableEffect(speech) { onDispose { speech.stop(); speech.shutdown() } }
            val audioManager = remember { getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
            val speechFocus = remember {
                AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setOnAudioFocusChangeListener { change -> if (change <= AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { speech.stop(); assistantSpeaking = false; spySpeaking = false } }
                    .build()
            }
            fun releaseSpeechFocus() { runCatching { audioManager.abandonAudioFocusRequest(speechFocus) } }
            LaunchedEffect(ttsReady, selectedVoice, selectedSpyVoice, voiceRefresh) {
                if (ttsReady) {
                    val available = speech.voices?.filter { !it.isNetworkConnectionRequired } ?: emptyList()
                    offlineVoices = available.sortedBy { it.name }
                    val chosen = available.firstOrNull { it.name == selectedVoice } ?: available.firstOrNull()
                    if (chosen != null) { speech.voice = chosen; selectedVoice = chosen.name }
                    val spyChoice = available.firstOrNull { it.name == selectedSpyVoice }
                        ?: available.firstOrNull { it.name != selectedVoice }
                        ?: available.firstOrNull()
                    if (spyChoice != null && selectedSpyVoice.isBlank()) selectedSpyVoice = spyChoice.name
                    speech.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onAudioAvailable(utteranceId: String?, audio: ByteArray?) {
                            if (audio == null || audio.size < 2) return
                            var sum = 0.0
                            var samples = 0
                            var i = 0
                            while (i + 1 < audio.size) {
                                val sample = ((audio[i + 1].toInt() shl 8) or (audio[i].toInt() and 0xff)).toShort().toInt()
                                sum += sample.toDouble() * sample.toDouble()
                                samples++
                                i += 2
                            }
                            val rms = if (samples > 0) (sqrt(sum / samples) / 32768.0).toFloat().coerceIn(0f, 1f) else 0f
                            runOnUiThread {
                                crowdLoudness = maxOf(crowdLoudness * .55f, rms)
                                if (rms >= .24f) crowdScreamUntil = android.os.SystemClock.elapsedRealtime() + 1450L
                            }
                        }
                        override fun onStart(utteranceId: String?) {
                            audioManager.requestAudioFocus(speechFocus)
                            assistantSpeaking = true
                            spySpeaking = activeSpeaker == "spy"
                        }
                        override fun onDone(utteranceId: String?) {
                            assistantSpeaking = false
                            spySpeaking = false
                            activeSpeaker = "jeezy"
                            releaseSpeechFocus()
                        }
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            assistantSpeaking = false
                            spySpeaking = false
                            activeSpeaker = "jeezy"
                            releaseSpeechFocus()
                        }
                    })
                }
            }
            LaunchedEffect(crowdMicEnabled, crowdDensity, boot, autoVoice, assistantSpeaking) {
                if (!crowdMicEnabled || boot || autoVoice || assistantSpeaking || crowdDensity == "Off" ||
                    checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    crowdLoudness = 0f
                    return@LaunchedEffect
                }
                val rate = 16000
                val minBytes = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                if (minBytes <= 0) { crowdMicEnabled = false; return@LaunchedEffect }
                val recorder = AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, maxOf(minBytes, 4096))
                try {
                    recorder.startRecording()
                    val buffer = ShortArray(1024)
                    while (isActive) {
                        val count = withContext(Dispatchers.IO) { recorder.read(buffer, 0, buffer.size) }
                        if (count > 0) {
                            var sum = 0.0
                            for (i in 0 until count) { val v = buffer[i].toDouble(); sum += v * v }
                            val rms = (sqrt(sum / count) / 32768.0).toFloat().coerceIn(0f, 1f)
                            crowdLoudness = maxOf(rms, crowdLoudness * .68f)
                            if (rms >= .24f) crowdScreamUntil = android.os.SystemClock.elapsedRealtime() + 1450L
                        }
                        delay(80L)
                    }
                } catch (_: SecurityException) {
                    crowdMicEnabled = false
                } catch (_: IllegalStateException) {
                    crowdMicEnabled = false
                } finally {
                    runCatching { if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) recorder.stop() }
                    recorder.release()
                    if (!crowdMicEnabled) crowdLoudness = 0f
                }
            }
            LaunchedEffect(crowdMicEnabled) {
                if (!crowdMicEnabled) {
                    while (true) {
                        delay(80L)
                        crowdLoudness *= .72f
                    }
                }
            }
            var turns by remember { mutableStateOf(ChatHistoryStore.load(prefs)) }
            SideEffect { ChatHistoryStore.save(prefs, turns) }
            var streamingReply by remember { mutableStateOf("") }
            val mainHandler = remember { Handler(Looper.getMainLooper()) }
            var lastQuestion by remember { mutableStateOf("") }
            suspend fun streamReply(url: String, selected: String, token: String, history: List<Turn>, speaker: String): String {
                streamingReply = ""
                val pending = StringBuilder()
                if (voiceOutputEnabled && ttsReady) {
                    val voiceName = if (speaker == "spy") selectedSpyVoice else selectedVoice
                    offlineVoices.firstOrNull { it.name == voiceName }?.let { speech.voice = it }
                    applyVoicePreset()
                }
                val full = withContext(Dispatchers.IO) {
                    ChatClient().stream(url, selected, token, history) { delta ->
                        pending.append(delta)
                        mainHandler.post { streamingReply += delta }
                        var cut = pending.indexOfAny(charArrayOf('.', '!', '?', '\n'))
                        while (cut >= 0) {
                            val sentence = pending.substring(0, cut + 1).trim()
                            pending.delete(0, cut + 1)
                            if (sentence.isNotBlank() && voiceOutputEnabled && ttsReady) {
                                mainHandler.post { speech.speak(sentence, TextToSpeech.QUEUE_ADD, null, "stream-" + System.nanoTime()) }
                            }
                            cut = pending.indexOfAny(charArrayOf('.', '!', '?', '\n'))
                        }
                    }
                }
                val tail = pending.toString().trim()
                if (tail.isNotBlank() && voiceOutputEnabled && ttsReady) {
                    mainHandler.post { speech.speak(tail, TextToSpeech.QUEUE_ADD, null, "stream-tail-" + System.nanoTime()) }
                }
                return full
            }
            val retryLastQuestion: () -> Unit = {
                if (lastQuestion.isNotBlank() && state.phase != Phase.RUNNING) {
                    state = state.start()
                    requestStartedAt = android.os.SystemClock.elapsedRealtime()
                    activeSpeaker = "jeezy"
                    val history = ChatRules.bound(listOf(Turn("system", "You are Jeezy: confident, witty, direct. Use conversation context. Never claim actions you did not perform. Spoken style: $voiceStylePrompt")) + turns, limit = 19)
                    val url = endpoint; val selected = model; val token = key
                    request = scope.launch {
                        try {
                            val reply = streamReply(url, selected, token, KnowledgeLibrary.attach(history, knowledge), activeSpeaker)
                            ensureActive()
                            streamingReply = ""
                            turns = ChatRules.bound(turns + Turn("assistant", reply))
                            state = state.done()
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { state = state.fail(e.message ?: "Request failed") }
                    }
                }
            }
                            AutoVoiceListener(autoVoice && !boot && !settings && !systems && !voiceStudio, state.phase == Phase.RUNNING, { spoken -> autoMessage = spoken }, onBargeIn = {
                                speech.stop(); releaseSpeechFocus(); assistantSpeaking = false; spySpeaking = false; activeSpeaker = "jeezy"
                            }, onRms = { level -> crowdLoudness = maxOf(level, crowdLoudness * .72f) })
                            LaunchedEffect(autoMessage) {
                                if (autoMessage.isNotBlank()) {
                                    val spoken = autoMessage
                                    autoMessage = ""
                                    lastQuestion = spoken
                                    if (!ChatRules.validConfig(endpoint, model)) { prompt = spoken; settings = true; autoVoice = false }
                                    else if (state.phase != Phase.RUNNING) {
                                        turns = ChatRules.bound(turns + Turn("user", spoken))
                                        state = state.start()
                                        requestStartedAt = android.os.SystemClock.elapsedRealtime()
                                        activeSpeaker = "jeezy"
                                        val history = ChatRules.bound(listOf(Turn("system", "You are Jeezy: confident, witty, direct. Use conversation context. Never claim actions you did not perform. Spoken style: $voiceStylePrompt")) + turns, limit = 19)
                                        val url = endpoint; val selected = model; val token = key
                                        request = scope.launch {
                                            try {
                                                val reply = streamReply(url, selected, token, KnowledgeLibrary.attach(history, knowledge), activeSpeaker)
                                                ensureActive()
                                                streamingReply = ""
                            turns = ChatRules.bound(turns + Turn("assistant", reply))
                                                state = state.done()
                                            } catch (e: CancellationException) { throw e }
                                            catch (e: Exception) { state = state.fail(e.message ?: "Request failed") }
                                        }
                                    }
                                }
                            }
            MaterialTheme(typography = Typography(
                displayLarge = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
                titleLarge = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold),
                titleMedium = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Serif),
                bodyLarge = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Serif),
                bodyMedium = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Serif),
                labelLarge = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            ), colorScheme = darkColorScheme(primary = Color(0xFFE5B85C), background = Color(0xFF080D17), surface = Color(0xFF111B2A), onSurface = Color(0xFFE6EAF3))) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding().padding(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("JEEZY OS  /  NIGHT BLOCK", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 16.sp, fontFamily = FontFamily.Serif)
                        if (boot) {
                            GoldenBoot { boot = false }
                        } else if (!settings && !systems && !voiceStudio && !videoChat && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0) NightBlockScene((state.phase == Phase.RUNNING || assistantSpeaking) && activeSpeaker == "jeezy", spySpeaking, crowdDensity, when { android.os.SystemClock.elapsedRealtime() < crowdScreamUntil -> "SCREAM"; crowdLoudness >= .16f -> "LOUD"; state.phase == Phase.ERROR -> "ERROR"; state.phase == Phase.RUNNING -> "THINKING"; assistantSpeaking -> "VOICE"; spySpeaking || spyTalkEnabled -> "SPY"; else -> "IDLE" }, crowdLoudness, reducedMotion, { role -> android.widget.Toast.makeText(this@NativeActivity, when (role) { "stoop and deli watcher" -> "Deli watcher: \"You good? We still open.\""; "near-side walker" -> "Walker: \"Watch that curb, cars move quick.\""; else -> "Lookout: \"I see you. All clear over here.\"" }, android.widget.Toast.LENGTH_SHORT).show() }, Modifier.align(androidx.compose.ui.Alignment.CenterHorizontally).widthIn(max = 290.dp).fillMaxWidth())
                        if (!boot && !settings && !systems && !voiceStudio && !videoChat) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { settings = !settings; systems = false; voiceStudio = false }) { Text("SETTINGS") }
                            TextButton(onClick = { systems = !systems; settings = false; voiceStudio = false }) { Text("30 SYSTEMS") }
                            TextButton(onClick = { voiceStudio = !voiceStudio; settings = false; systems = false }) { Text("VOICE STUDIO") }
                        }
                        if (!boot && (settings || systems || voiceStudio || videoChat)) {
                            Button(onClick = { settings = false; systems = false; voiceStudio = false; videoChat = false }) { Text("‹ BACK TO CHAT") }
                        }
                        if (boot) {
                            Spacer(Modifier.height(1.dp))
                        } else if (videoChat) {
                            Column(Modifier.fillMaxWidth().weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("JEEZY / VIDEO CHAT", color = Color(0xFFE5B85C))
                                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    AnimatedNightBlock(assistantSpeaking, spySpeaking,
                                        if (facePresent) reactionFor(turns.lastOrNull { it.role == "user" }?.content ?: "").ifEmpty { "attentive" } else "",
                                        modifier = Modifier.fillMaxWidth())
                                    Surface(
                                        modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(10.dp)
                                            .size(112.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                            .border(2.dp, Color(0xFFE5B85C), androidx.compose.foundation.shape.CircleShape),
                                        shape = androidx.compose.foundation.shape.CircleShape,
                                        color = Color(0xFF111B2A)
                                    ) {
                                        FrontCameraPreview(Modifier.fillMaxSize(), onFacePresence = { facePresent = it }, showStatus = false)
                                    }
                                }
                                Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(if (facePresent) "YOU · FACE DETECTED" else "YOU · LOCAL CAMERA", color = Color(0xFFE5B85C), fontSize = 11.sp)
                                    OutlinedButton(onClick = {
                                        if (autoVoice) autoVoice = false
                                        else if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) autoVoice = true
                                        else speechPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                                    }) { Text(if (autoVoice) "MIC ON" else "AUTO MIC", maxLines = 1, softWrap = false) }
                                }
                                Text("FaceTime-style local preview. Your camera stays on this device; video is not sent to the AI.", fontSize = 11.sp, color = Color(0xFFB5C0D0))
                            }
                        } else if (systems) {
                            WorkspaceScreen { task -> prompt = task; systems = false }
                        } else if (voiceStudio) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("VOICE CONTROL", color = Color(0xFFE5B85C), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                                Text("VOICE INPUT", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("Use VOICE CHAT on the main screen. Android will request microphone access the first time.", color = Color(0xFFB5C0D0))
                                Text("VOICE EFFECT PRESETS", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("50 additional free comedic and New York-inspired style presets run on your installed Android TTS voice. They adjust pitch and pace; exact regional pronunciation depends on the voice pack installed on your phone.", color = Color(0xFFB5C0D0), fontSize = 12.sp)
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    (listOf("Natural", "Deep", "Comedic", "Laid-back", "Animated", "Deadpan", "Storyteller", "Cartoon", "Chipmunk", "Fast Talker", "Robot") + comedicVoicePresets).forEach { preset ->
                                        FilterChip(
                                            selected = voicePreset == preset,
                                            onClick = {
                                                voicePreset = preset
                                                prefs.edit().putString("voice_preset", preset).apply()
                                                applyVoicePreset()
                                            },
                                            label = { Text(preset) }
                                        )
                                    }
                                }
                                Text("FREE VOICE ENGINE", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("Marmalade is a free, open-source Android speech engine with natural neural voices and 20+ effects. Install it separately, then return here and refresh voices.", color = Color(0xFFB5C0D0), fontSize = 12.sp)
                                OutlinedButton(onClick = {
                                    startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://f-droid.org/packages/app.marmalade.tts/")))
                                }) { Text("GET FREE MARMALADE VOICES") }
                                Text("ON-DEVICE VOICES", color = Color.White, fontWeight = FontWeight.Bold)
                                Text("Installed Android TTS voices work offline. Add more from your device's speech engine, then refresh this list.", color = Color(0xFFB5C0D0), fontSize = 12.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        try { startActivity(android.content.Intent("com.android.settings.TTS_SETTINGS")) }
                                        catch (_: Exception) { startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) }
                                    }) { Text("ADD / IMPORT VOICE PACK") }
                                    OutlinedButton(onClick = { voiceRefresh++ }) { Text("REFRESH VOICES") }
                                }
                                Text("Android manages voice packs. This imports installed TTS voices into Jeezy's selectable voice list; raw audio recordings cannot be installed as TTS voices.", color = Color(0xFF9EACC0), fontSize = 11.sp)
                                if (offlineVoices.isEmpty()) Text(if (ttsReady) "No offline voices are installed on this device." else "Checking installed speech engines…", color = Color(0xFFE5B85C))
                                Text("JEEZY CHARACTER VOICE", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                offlineVoices.forEach { voice ->
                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        RadioButton(selected = selectedVoice == voice.name, onClick = {
                                            selectedVoice = voice.name
                                            speech.voice = voice
                                            prefs.edit().putString("tts_voice", voice.name).apply()
                                        })
                                        Column {
                                            Text(voice.name, color = Color.White, fontSize = 13.sp)
                                            Text(voice.locale.toLanguageTag(), color = Color(0xFF9EACC0), fontSize = 10.sp)
                                        }
                                    }
                                }
                                Text("SPY CHARACTER VOICE", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                offlineVoices.forEach { voice ->
                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        RadioButton(selected = selectedSpyVoice == voice.name, onClick = {
                                            selectedSpyVoice = voice.name
                                            prefs.edit().putString("spy_tts_voice", voice.name).apply()
                                        })
                                        Text(voice.name, color = Color.White, fontSize = 13.sp)
                                    }
                                }
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Checkbox(checked = voiceOutputEnabled, onCheckedChange = { voiceOutputEnabled = it; prefs.edit().putBoolean("voice_output", it).apply() })
                                    Text("Speak Jeezy's replies aloud", color = Color.White)
                                }
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Checkbox(checked = spyTalkEnabled, onCheckedChange = { spyTalkEnabled = it; prefs.edit().putBoolean("spy_talk", it).apply() })
                                    Text("Enable Spy's jump-and-talk animation", color = Color.White)
                                }
                                Text("STYLE PROMPT  ·  " + when {
                                    voicePreset.startsWith("Bronx") || voicePreset.startsWith("Brooklyn") || voicePreset.startsWith("Queens") -> "Original NYC rhythm: quick, confident, conversational, never an impersonation."
                                    voicePreset.contains("Cartoon") || voicePreset.contains("Goofy") -> "Original cartoon archetype: playful, expressive, energetic timing."
                                    voicePreset.contains("Deadpan") || voicePreset.contains("Sarcasm") -> "Dry timing, understated emphasis, measured pace."
                                    else -> "Distinct original archetype with clear diction and expressive pacing."
                                }, color = Color(0xFFB5C0D0), fontSize = 11.sp)
                                Button(onClick = {
                                    activeSpeaker = "jeezy"
                                    offlineVoices.firstOrNull { it.name == selectedVoice }?.let { speech.voice = it }
                                    applyVoicePreset()
                                    speech.speak("What's good? You know how we do it. Keep it moving, keep it smooth.", TextToSpeech.QUEUE_FLUSH, null, "jeezy-test")
                                }, enabled = ttsReady) { Text("PREVIEW SELECTED VOICE  ·  1 TAP") }
                                Button(onClick = {
                                    activeSpeaker = "spy"
                                    offlineVoices.firstOrNull { it.name == selectedSpyVoice }?.let { speech.voice = it }
                                    applyVoicePreset()
                                    speech.speak("I'm right here. I been watching the whole block.", TextToSpeech.QUEUE_FLUSH, null, "spy-test")
                                }, enabled = ttsReady && spyTalkEnabled) { Text("TEST SPY VOICE + ANIMATION") }
                            }
                        } else if (settings) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("NIGHT BLOCK CROWD DENSITY", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("Controls background civilians. Lower density reduces animation and battery load.", color = Color(0xFFB5C0D0), fontSize = 12.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Off", "Block", "Packed").forEach { density ->
                                        FilterChip(selected = crowdDensity == density, onClick = {
                                            crowdDensity = density
                                            prefs.edit().putString("crowd_density", density).apply()
                                        }, label = { Text(density) })
                                    }
                                }
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("CROWD HEARING", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold)
                                        Text("Optional live mic loudness meter. Audio is measured locally and never recorded or sent to the AI.", color = Color(0xFFB5C0D0), fontSize = 11.sp)
                                    }
                                    Switch(checked = crowdMicEnabled, onCheckedChange = { enabled ->
                                        if (enabled && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) crowdMicPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                                        else { crowdMicEnabled = enabled; prefs.edit().putBoolean("crowd_mic_hearing", enabled).apply() }
                                    })
                                }
                                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text("REDUCED MOTION", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold)
                                        Text("Softens pop-up scaling and crowd movement.", color = Color(0xFFB5C0D0), fontSize = 11.sp)
                                    }
                                    Switch(checked = reducedMotion, onCheckedChange = { reducedMotion = it; prefs.edit().putBoolean("reduced_motion", it).apply() })
                                }
                                Text("PRIVATE KNOWLEDGE LIBRARY", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold)
                                Text("Import a UTF-8 text or Markdown file (up to 20,000 characters). Reference text is stored on this device and sent with AI requests to your selected provider.", fontSize = 12.sp)
                                Button(onClick = { importKnowledge.launch(arrayOf("text/plain", "text/markdown")) }) { Text("IMPORT KNOWLEDGE") }
                                TextButton(onClick = { KnowledgeLibrary.clear(this@NativeActivity); knowledge = ""; knowledgeStatus = "Library cleared." }) { Text("CLEAR LIBRARY") }
                                Text(if (knowledgeStatus.isNotBlank()) knowledgeStatus else "${knowledge.length} characters stored", fontSize = 12.sp)
                                Text("AI PROVIDER PRESETS", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                                Text("Choose a provider to prefill its endpoint and default model. You only need to enter your API key.", color = Color(0xFFB5C0D0), fontSize = 12.sp)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("OpenAI", "Gemini", "Grok", "Custom LLM").forEach { provider ->
                                        FilterChip(selected = selectedProvider == provider, onClick = {
                                            selectedProvider = provider
                                            availableModels = emptyList()
                                            when (provider) {
                                                "OpenAI" -> { endpoint = "https://api.openai.com/v1/chat/completions"; model = "gpt-6.2-sol" }
                                                "Gemini" -> { endpoint = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"; model = "gemini-3.8-flash" }
                                                "Grok" -> { endpoint = "https://api.x.ai/v1/chat/completions"; model = "grok-4.7" }
                                                else -> { endpoint = ""; model = "" }
                                            }
                                            prefs.edit().putString("provider", provider).apply()
                                        }, label = { Text(provider, fontSize = 10.sp) })
                                    }
                                }
                                val modelOptions = (when (selectedProvider) {
                                    "OpenAI" -> listOf("gpt-6.3-astra", "gpt-6.2-sol", "gpt-6.1-terra", "gpt-6-luna", "gpt-5.6", "gpt-5.5", "gpt-5.4", "gpt-5.4-mini")
                                    "Gemini" -> listOf("gemini-3.8-flash", "gemini-3.7-flash", "gemini-3.6-flash", "gemini-3.5-flash", "gemini-3.1-pro-preview", "gemini-3-flash-preview", "gemini-2.5-pro")
                                    "Grok" -> listOf("grok-4.7", "grok-4.6", "grok-4.5")
                                    else -> emptyList()
                                } + availableModels).distinct()
                                Button(enabled = !modelLoading && endpoint.startsWith("https://"), onClick = {
                                    modelLoading = true
                                    scope.launch {
                                        try {
                                            availableModels = withContext(Dispatchers.IO) { ChatClient().listModels(endpoint, key) }
                                        } catch (e: Exception) {
                                            state = ChatState(Phase.ERROR, e.message ?: "Could not load provider models")
                                        } finally { modelLoading = false }
                                    }
                                }) { Text(if (modelLoading) "LOADING MODELS…" else "LOAD ALL MODELS FROM PROVIDER") }
                                if (modelOptions.isNotEmpty()) {
                                    Text("MODEL PRESETS  ·  TAP TO SELECT", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        modelOptions.forEach { item -> FilterChip(selected = model == item, onClick = { model = item }, label = { Text(item, fontSize = 10.sp) }) }
                                    }
                                }
                                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("API endpoint URL (HTTPS)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                OutlinedTextField(model, { model = it }, label = { Text("Model ID") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                if (selectedProvider == "Gemini") {
                                    OutlinedTextField(fallbackModel, { fallbackModel = it.trim() }, label = { Text("Fallback model ID (optional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                                    Text("After two retries, try this model once. Leave blank to disable.", fontSize = 11.sp, color = Color(0xFFB5C0D0))
                                }
                                OutlinedTextField(key, { key = it }, label = { Text("API key") }, modifier = Modifier.fillMaxWidth(), singleLine = true, visualTransformation = PasswordVisualTransformation())
                                Button(onClick = { prefs.edit().putString("endpoint", endpoint).putString("model", model).putString("fallback_model", fallbackModel).apply(); SecureKeyStore.write(this@NativeActivity, key); settings = false }, enabled = endpoint.startsWith("https://") && model.isNotBlank()) { Text("SAVE PROVIDER SETTINGS") }
                                Text("API key is encrypted with Android Keystore on this device.", color = Color(0xFFE5B85C), fontSize = 11.sp)
                            }
                        } else {
                            Column(Modifier.weight(1f).fillMaxWidth()) {
                              Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                                turns.forEach { turn ->
                                    val isUser = turn.role == "user"
                                    val isSpy = turn.content.startsWith("SPY:")
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(.92f).align(if (isUser) androidx.compose.ui.Alignment.End else androidx.compose.ui.Alignment.Start),
                                        color = if (isUser) Color(0xFF24364A) else if (isSpy) Color(0xFF29243A) else Color(0xFF172334),
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, if (isUser) Color(0xFF55718D) else Color(0xFF354459))
                                    ) {
                                        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text(if (isUser) "YOU" else if (isSpy) "SPY" else "JEEZY",
                                                color = if (isUser) Color(0xFF9EC9F1) else Color(0xFFE5B85C),
                                                fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                            Text(turn.content.removePrefix("SPY:").trim(), color = Color(0xFFF2F4FA), fontSize = 14.sp)
                                        }
                                    }
                                }
                                if (streamingReply.isNotBlank()) Surface(Modifier.fillMaxWidth(.92f), color = Color(0xFF172334), shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp)) {
                                    Column(Modifier.padding(12.dp)) { Text("JEEZY · LIVE", color = Color(0xFFE5B85C), fontSize = 10.sp, fontWeight = FontWeight.Bold); Text(streamingReply, color = Color.White, fontSize = 14.sp) }
                                }
                                Text(state.phase.name + if (state.message.isNotEmpty()) ": " + state.message else "", color = Color(0xFFB5C0D0))
                              }
                            }
                            photo?.let { image ->
                                Image(image.asImageBitmap(), "Camera snapshot", Modifier.height(90.dp))
                                TextButton(onClick = { photo = null }) { Text("Clear snapshot") }
                            }
                            val elapsedSeconds = if (state.phase == Phase.RUNNING && requestStartedAt > 0L)
                                ((telemetryNow - requestStartedAt).coerceAtLeast(0L) / 1000L) else 0L
                            val lastReplyPreview = turns.lastOrNull { it.role == "assistant" }?.content
                                ?.replace("\n", " ")?.take(118) ?: "No response yet"
                            Surface(Modifier.fillMaxWidth(), color = Color(0xFF101B29), shape = androidx.compose.foundation.shape.RoundedCornerShape(8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF34475D))) {
                                Row(Modifier.padding(horizontal = 9.dp, vertical = 5.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    Text("SESSION", color = Color(0xFFE5B85C), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(if (state.phase == Phase.RUNNING) "%02d:%02d".format(elapsedSeconds / 60, elapsedSeconds % 60) else state.phase.name, color = if (state.phase == Phase.RUNNING) Color(0xFF8FD6A8) else Color(0xFFB5C0D0), fontSize = 10.sp, maxLines = 1)
                                    if (state.message.startsWith("Auth error (401)")) {
                                        Text("Auth error (401) — open Settings", color = Color(0xFFE6A06A), fontSize = 10.sp, maxLines = 1, modifier = Modifier.weight(1f))
                                        TextButton(contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp), onClick = retryLastQuestion) { Text("RETRY", fontSize = 9.sp) }
                                    } else {
                                        Text(if (fallbackModel.isNotBlank()) "BACKUP READY" else "NO BACKUP", color = Color(0xFF9AA7B8), fontSize = 9.sp, maxLines = 1)
                                        Spacer(Modifier.weight(1f))
                                        if (state.message.isNotBlank()) Text(state.message.take(48), color = Color(0xFFE6A06A), fontSize = 9.sp, maxLines = 1)
                                    }
                                }
                            }
                            OutlinedTextField(value = prompt, onValueChange = { prompt = it }, label = { Text("Talk to Jeezy") }, modifier = Modifier.fillMaxWidth(),
                                minLines = 2, maxLines = 4,
                                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 16.sp),
                                colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White,
                                    cursorColor = Color(0xFFFFD477), focusedContainerColor = Color(0xFF111B2A),
                                    unfocusedContainerColor = Color(0xFF111B2A), focusedLabelColor = Color(0xFFFFD477), unfocusedLabelColor = Color(0xFFB5C0D0)))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                OutlinedButton(modifier = Modifier.weight(1f).height(40.dp), contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp), onClick = {
                                    if (autoVoice) autoVoice = false
                                    else if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) autoVoice = true
                                    else speechPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                                }) { ToggleDotLabel("AUTO VOICE", autoVoice) }
                                OutlinedButton(modifier = Modifier.weight(1f).height(40.dp), onClick = {
                                    spyTalkEnabled = !spyTalkEnabled
                                    prefs.edit().putBoolean("spy_talk", spyTalkEnabled).apply()
                                }) { ToggleDotLabel("SPY", spyTalkEnabled) }
                                OutlinedButton(modifier = Modifier.weight(1.15f).height(40.dp), contentPadding = PaddingValues(horizontal = 5.dp, vertical = 0.dp), onClick = {
                                    if (checkSelfPermission(android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) videoChat = true
                                    else cameraPermission.launch(android.Manifest.permission.CAMERA)
                                }) { Text("VIDEO CHAT", maxLines = 1, softWrap = false, fontSize = 10.sp) }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    enabled = state.phase != Phase.RUNNING && prompt.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(
                                        disabledContainerColor = Color(0xFF26303D),
                                        disabledContentColor = Color(0xFF778596)
                                    ),
                                    onClick = {
                                    if (!ChatRules.validConfig(endpoint, model)) {
                                        settings = true
                                    } else {
                                        lastQuestion = prompt
                                        turns = ChatRules.bound(turns + Turn("user", prompt))
                                        prompt = ""
                                        activeSpeaker = "jeezy"
                                        state = state.start()
                                        requestStartedAt = android.os.SystemClock.elapsedRealtime()
                                        val history = ChatRules.bound(listOf(Turn("system", "You are Jeezy: confident, witty, direct. Use conversation context. Never claim actions you did not perform. Spoken style: $voiceStylePrompt")) + turns, limit = 19)
                                        val url = endpoint
                                        val selected = model
                                        val token = key
                                        request = scope.launch {
                                            try {
                                                val reply = streamReply(url, selected, token, KnowledgeLibrary.attach(history, knowledge), activeSpeaker)
                                                ensureActive()
                                                streamingReply = ""
                            turns = ChatRules.bound(turns + Turn("assistant", reply))
                                                state = state.done()
                                                if (voiceOutputEnabled && ttsReady) {
                                                    activeSpeaker = "jeezy"
                                                    offlineVoices.firstOrNull { it.name == selectedVoice }?.let { speech.voice = it }
                                                    applyVoicePreset()
                                                    speech.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "jeezy-reply")
                                                }
                                            } catch (e: CancellationException) { throw e }
                                            catch (e: Exception) { state = state.fail(e.message ?: "Request failed") }
                                        }
                                    }
                                }) { Text("Send") }
                                OutlinedButton(
                                    enabled = state.phase == Phase.RUNNING,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFCFD7E2), disabledContentColor = Color(0xFF687587)),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF607086)),
                                    onClick = { state = state.cancel(); request?.cancel() }
                                ) { Text("CANCEL") }
                            }
                            Button(
                                enabled = state.phase != Phase.RUNNING && prompt.isNotBlank(),
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    if (!ChatRules.validConfig(endpoint, model)) {
                                        settings = true
                                    } else {
                                        val question = prompt
                                        prompt = ""
                                        val history = ChatRules.bound(
                                            listOf(Turn("system", "You are the hidden Spy character in JEEZY OS. Reply in first person, with a distinct witty Bronx street-side personality. Keep answers concise and never claim to be Jeezy.")) +
                                                ChatRules.bound(turns, limit = 18) + Turn("user", question)
                                        )
                                        activeSpeaker = "spy"
                                        state = state.start()
                                        requestStartedAt = android.os.SystemClock.elapsedRealtime()
                                        val url = endpoint
                                        val selected = model
                                        val token = key
                                        request = scope.launch {
                                            try {
                                                val reply = streamReply(url, selected, token, KnowledgeLibrary.attach(history, knowledge), activeSpeaker)
                                                ensureActive()
                                                streamingReply = ""
                                                turns = ChatRules.bound(turns + Turn("user", "[ASK SPY] $question") + Turn("assistant", "SPY: $reply"))
                                                state = state.done()
                                            } catch (e: CancellationException) { throw e }
                                            catch (e: Exception) { state = state.fail(e.message ?: "Spy request failed") }
                                        }
                                    }
                                }
                            ) { Text("ASK SPY DIRECTLY") }
                            // The lower console reflects real session state; it is not a decorative meter.
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = Color(0xFF111B2A),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF354459))
                            ) {
                                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                        Text("BLOCK CONSOLE", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                        Spacer(Modifier.weight(1f))
                                        Text(if (state.phase == Phase.RUNNING) "THINKING" else if (assistantSpeaking) "SPEAKING" else "STANDBY",
                                            color = Color(0xFFB5C0D0), fontSize = 10.sp)
                                    }
                                    Text("VOICE  " + (if (autoVoice) "ON" else "OFF") + "    /    SPY  " +
                                        (if (spyTalkEnabled) "ON" else "OFF") + "    /    " + selectedProvider,
                                        color = Color(0xFFB5C0D0), fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleDotLabel(label: String, enabled: Boolean) {
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.size(7.dp)) {
            drawCircle(if (enabled) Color(0xFF70D69A) else Color(0xFF778392))
        }
        Text("$label  ${if (enabled) "ON" else "OFF"}", maxLines = 1, softWrap = false, fontSize = 9.sp)
    }
}

@Composable
fun NightBlockScene(talking: Boolean = false, spyTalkEnabled: Boolean = false, crowdDensity: String = "Block", sceneEvent: String = "IDLE", crowdLoudness: Float = 0f, reducedMotion: Boolean = false, onNpcTap: (String) -> Unit = {}, modifier: Modifier = Modifier) {
    AnimatedNightBlock(talking, spyTalkEnabled, crowdDensity = crowdDensity, sceneEvent = sceneEvent, crowdLoudness = crowdLoudness, reducedMotion = reducedMotion, onNpcTap = onNpcTap, modifier = modifier)
}

@Composable
fun GoldenBoot(onSkip: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val mark = remember(context) {
        context.assets.open("golden_boot.svg").use { com.caverock.androidsvg.SVG.getFromInputStream(it) }
            .apply { setDocumentWidth(160f); setDocumentHeight(160f) }
    }
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (elapsed < 4200L) withFrameMillis { elapsed = it - start }
    }
    val progress = (elapsed / 4200f).coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("@eazyjesuz", color = Color(0xFFF1D28D), fontWeight = FontWeight.Black, fontSize = 25.sp,
            letterSpacing = 2.sp)
        Text("JEEZY OS  /  ANUNNAKI ARCHIVE", color = Color(0xFFB5C0D0), fontSize = 10.sp,
            letterSpacing = 2.sp)
        Canvas(Modifier.fillMaxWidth().height(188.dp)) {
            drawIntoCanvas { canvas ->
                val n = canvas.nativeCanvas
                val side = size.minDimension
                val left = (size.width - side) / 2
                val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                n.save()
                n.translate(left + side / 2, side / 2)
                p.color = 0x66e5b85c
                p.style = android.graphics.Paint.Style.STROKE
                p.strokeWidth = 1.5f
                n.drawCircle(0f, 0f, side * .46f, p)
                p.color = 0xffe5b85c.toInt()
                p.strokeWidth = 2f
                n.save()
                n.rotate((elapsed % 6000L) * .06f)
                n.drawArc(-side*.43f, -side*.43f, side*.43f, side*.43f, 8f, 112f, false, p)
                n.drawArc(-side*.43f, -side*.43f, side*.43f, side*.43f, 188f, 112f, false, p)
                n.rotate(18f)
                mark.renderToCanvas(n, android.graphics.RectF(-side*.39f, -side*.39f, side*.39f, side*.39f))
                n.restore()
                // Eye remains fixed in the center while the cross and outer rings rotate.
                p.style = android.graphics.Paint.Style.FILL
                p.color = 0xffe9c77c.toInt()
                n.drawOval(-side*.115f, -side*.065f, side*.115f, side*.065f, p)
                p.color = 0xff18202a.toInt()
                n.drawCircle(0f, 0f, side*.038f, p)
                p.color = 0xffffe8b0.toInt()
                n.drawCircle(-side*.012f, -side*.014f, side*.012f, p)
                p.color = 0xffe5b85c.toInt()
                p.style = android.graphics.Paint.Style.STROKE
                p.strokeWidth = 1.2f
                n.drawOval(-side*.14f, -side*.082f, side*.14f, side*.082f, p)
                n.restore()
            }
        }
        Text("AWAKENING THE NIGHT BLOCK", color = Color(0xFFE5B85C), fontSize = 11.sp,
            letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
        EnkiLoadingRelief(elapsed)
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth(0.82f))
        Text("INITIALIZING  ·  ${(progress * 100).toInt()}%", color = Color(0xFFB5C0D0), fontSize = 10.sp)
        if (progress >= 1f) Button(onClick = onSkip) { Text("ENTER JEEZY OS") }
    }
}

@Composable
private fun EnkiLoadingRelief(elapsed: Long) {
    Canvas(Modifier.fillMaxWidth().height(82.dp)) {
        drawIntoCanvas { canvas ->
            val n = canvas.nativeCanvas
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xffc49b58.toInt()
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 1.8f
                strokeCap = android.graphics.Paint.Cap.ROUND
            }
            val cx = size.width / 2f
            val base = size.height * .88f
            val breathe = kotlin.math.sin(elapsed / 280.0).toFloat() * 1.5f
            n.save()
            n.translate(cx, base + breathe)
            // Stylized ancient Mesopotamian relief: horned crown, profile, robe and wings.
            n.drawOval(-34f, -72f, 34f, -8f, p)
            n.drawOval(-9f, -69f, 9f, -51f, p)
            n.drawArc(-11f, -68f, 11f, -45f, 205f, 125f, false, p)
            n.drawLine(-8f, -53f, 9f, -53f, p)
            n.drawLine(-7f, -48f, 10f, -42f, p)
            n.drawLine(10f, -42f, 6f, -34f, p)
            n.drawLine(6f, -34f, -4f, -32f, p)
            n.drawLine(-4f, -32f, -8f, -14f, p)
            n.drawLine(-8f, -14f, 8f, -14f, p)
            n.drawLine(8f, -14f, 4f, -43f, p)
            n.drawLine(-5f, -42f, -20f, -27f, p)
            n.drawLine(-20f, -27f, -17f, -14f, p)
            n.drawLine(7f, -42f, 21f, -26f, p)
            n.drawLine(21f, -26f, 17f, -14f, p)
            // Layered feathered wings.
            for (i in 0..3) {
                val y = -45f + i * 7f
                n.drawLine(-8f, y, -39f, y - 15f + i * 2f, p)
                n.drawLine(8f, y, 39f, y - 15f + i * 2f, p)
            }
            // Animated staff and a subtle floating ankh/cross glint.
            n.drawLine(25f, -68f, 25f, -9f, p)
            n.drawOval(20f, -75f, 30f, -65f, p)
            p.color = 0x88f4d58e.toInt()
            n.drawCircle(0f, -78f, 2.5f + kotlin.math.abs(breathe), p)
            n.restore()
        }
    }
}

/** Lightweight text cues for the character's own reaction, not a diagnosis of a person. */
private fun reactionFor(text: String): String {
    val words = text.lowercase()
    return when {
        listOf("sorry", "sad", "hurt", "danger", "angry", "problem", "warning").any { it in words } -> "serious"
        listOf("thanks", "love", "great", "happy", "nice", "good").any { it in words } -> "warm"
        "?" in words || listOf("why", "how", "what", "explain").any { it in words } -> "curious"
        else -> ""
    }
}
