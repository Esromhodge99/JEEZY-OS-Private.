package com.jeezy.os

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.speech.RecognizerIntent
import android.app.Activity
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

class NativeActivity : ComponentActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var request: Job? = null
    override fun onDestroy() { scope.cancel(); super.onDestroy() }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("jeezy_native", MODE_PRIVATE)
        setContent {
            var endpoint by remember { mutableStateOf(prefs.getString("endpoint", "") ?: "") }
            var model by remember { mutableStateOf(prefs.getString("model", "") ?: "") }
            var key by remember { mutableStateOf("") }
            var prompt by remember { mutableStateOf("") }
            var photo by remember { mutableStateOf<Bitmap?>(null) }
            val mic = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    val words = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                    if (!words.isNullOrEmpty()) prompt = words[0]
                }
            }
            val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap -> photo = bitmap }
            var boot by remember { mutableStateOf(true) }
            LaunchedEffect(Unit) { delay(3500); boot = false }
            var settings by remember { mutableStateOf(false) }
            var systems by remember { mutableStateOf(false) }
            var turns by remember { mutableStateOf(emptyList<Turn>()) }
            var state by remember { mutableStateOf(ChatState()) }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE5B85C), background = Color(0xFF080D17), surface = Color(0xFF111B2A), onSurface = Color(0xFFE6EAF3))) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("JEEZY OS  /  NIGHT BLOCK", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        if (boot) {
                            GoldenBoot { boot = false }
                        } else if (!settings && !systems) NightBlockScene(state.phase == Phase.RUNNING)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { settings = !settings; systems = false }) { Text("Settings") }
                            TextButton(onClick = { systems = !systems; settings = false }) { Text("30 systems") }
                            
                        }
                        if (boot) {
                            Text("INITIALIZING · @eazyjesuz", color = Color(0xFFE5B85C))
                            Button(onClick = { boot = false }) { Text("Enter system") }
                        } else if (systems) {
                            WorkspaceScreen { task -> prompt = task; systems = false }
                        } else if (settings) {
                            OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Chat completions URL") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(model, { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(key, { key = it }, label = { Text("API key (session only)") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = { prefs.edit().putString("endpoint", endpoint).putString("model", model).apply(); settings = false }) { Text("Save") }
                        } else {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                                turns.forEach { Text(it.role + ": " + it.content) }
                                Text(state.phase.name + if (state.message.isNotEmpty()) ": " + state.message else "")
                            }
                            photo?.let { image ->
                                Image(image.asImageBitmap(), "Camera snapshot", Modifier.height(90.dp))
                                TextButton(onClick = { photo = null }) { Text("Clear snapshot") }
                            }
                            OutlinedTextField(prompt, { prompt = it }, label = { Text("Talk to Jeezy") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = {
                                    try { mic.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
                                    catch (e: Exception) { state = ChatState(Phase.ERROR, "Speech recognition unavailable") }
                                }) { Text("Mic") }
                                TextButton(onClick = {
                                    try { camera.launch(null) } catch (e: Exception) { state = ChatState(Phase.ERROR, "Camera unavailable") }
                                }) { Text("Camera") }
                                Button(enabled = state.phase != Phase.RUNNING && prompt.isNotBlank(), onClick = {
                                    if (!ChatRules.validConfig(endpoint, model)) {
                                        settings = true
                                    } else {
                                        turns = ChatRules.bound(turns + Turn("user", prompt))
                                        prompt = ""
                                        state = state.start()
                                        val history = turns
                                        val url = endpoint
                                        val selected = model
                                        val token = key
                                        request = scope.launch {
                                            try {
                                                val reply = withContext(Dispatchers.IO) { ChatClient().send(url, selected, token, history) }
                                                ensureActive()
                                                turns = ChatRules.bound(turns + Turn("assistant", reply))
                                                state = state.done()
                                            } catch (e: CancellationException) { throw e }
                                            catch (e: Exception) { state = state.fail(e.message ?: "Request failed") }
                                        }
                                    }
                                }) { Text("Send") }
                                Button(enabled = state.phase == Phase.RUNNING, onClick = { state = state.cancel(); request?.cancel() }) { Text("Cancel") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NightBlockScene(talking: Boolean = false) {
    AnimatedNightBlock(talking)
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
        while (elapsed < 3500L) withFrameMillis { elapsed = it - start }
    }
    val progress = (elapsed / 3500f).coerceIn(0f, 1f)
    Canvas(Modifier.fillMaxWidth().height(200.dp)) {
        drawIntoCanvas { canvas ->
            val n = canvas.nativeCanvas
            val side = size.minDimension
            val left = (size.width - side) / 2
            val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            n.save()
            n.translate(left + side / 2, side / 2)
            p.color = 0xffe5b85c.toInt()
            p.style = android.graphics.Paint.Style.STROKE
            p.strokeWidth = 2f
            n.save()
            n.rotate((elapsed % 6000L) * 0.06f)
            n.drawArc(-side*.46f, -side*.46f, side*.46f, side*.46f, 0f, 95f, false, p)
            n.drawArc(-side*.46f, -side*.46f, side*.46f, side*.46f, 180f, 95f, false, p)
            n.restore()
            val pulse = 0.82f + 0.025f * kotlin.math.sin(elapsed / 220.0).toFloat()
            n.scale(pulse, pulse)
            mark.renderToCanvas(n, android.graphics.RectF(-side/2, -side/2, side/2, side/2))
            n.restore()
        }
    }
    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
    Text("Loading Night Block · ${(progress * 100).toInt()}%", color = Color(0xFFE5B85C))
}
