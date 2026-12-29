package com.jeezy.os

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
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
            var settings by remember { mutableStateOf(false) }
            var turns by remember { mutableStateOf(emptyList<Turn>()) }
            var state by remember { mutableStateOf(ChatState()) }
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFE5B85C), background = Color(0xFF080D17), surface = Color(0xFF111B2A), onSurface = Color(0xFFE6EAF3))) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("JEEZY OS  /  NIGHT BLOCK", color = Color(0xFFE5B85C), fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        if (!settings) NightBlockScene()
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { settings = !settings }) { Text("Settings") }
                            
                        }
                        if (settings) {
                            OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Chat completions URL") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(model, { model = it }, label = { Text("Model") }, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(key, { key = it }, label = { Text("API key (session only)") }, modifier = Modifier.fillMaxWidth())
                            Button(onClick = { prefs.edit().putString("endpoint", endpoint).putString("model", model).apply(); settings = false }) { Text("Save") }
                        } else {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
                                turns.forEach { Text(it.role + ": " + it.content) }
                                Text(state.phase.name + if (state.message.isNotEmpty()) ": " + state.message else "")
                            }
                            OutlinedTextField(prompt, { prompt = it }, label = { Text("Message Jeezy") }, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
fun NightBlockScene() {
    Canvas(Modifier.fillMaxWidth().height(190.dp)) {
        val sx = size.width / 400f
        val sy = size.height / 200f
        withTransform({ scale(sx, sy, Offset.Zero) }) {
            fun poly(color: Color, vararg points: Float) {
                val p = Path()
                p.moveTo(points[0], points[1])
                for (i in 2 until points.size step 2) p.lineTo(points[i], points[i+1])
                p.close()
                drawPath(p, color)
            }
            drawRect(Brush.verticalGradient(listOf(Color(0xFF080D22), Color(0xFF343449)), 0f, 200f), size = Size(400f,200f))
            drawCircle(Color(0xFFDBE6F2), 17f, Offset(325f, 28f))
            poly(Color(0xFF232733), 0f,35f, 72f,48f, 72f,145f, 0f,163f)
            poly(Color(0xFF30303A), 400f,28f, 322f,45f, 322f,148f, 400f,165f)
            for (i in 0..5) {
                drawLine(Color(0xFF594C4D), Offset(0f,50f+i*16), Offset(70f,58f+i*14), 1f)
                drawLine(Color(0xFF594C4D), Offset(325f,51f+i*15), Offset(400f,40f+i*17), 1f)
            }
            poly(Color(0xFF343843), 0f,163f, 150f,126f, 265f,126f, 400f,163f, 400f,200f, 0f,200f)
            drawCircle(Brush.radialGradient(listOf(Color(0x66FFCF80),Color.Transparent), Offset(55f,52f),65f),65f,Offset(55f,52f))
            drawLine(Color(0xFF5D5150),Offset(55f,52f),Offset(55f,146f),3f)
            drawCircle(Color(0xFFFFD38A),5f,Offset(55f,52f))
            // Hooded Jeezy portrait, drawn directly in native canvas.
            poly(Color(0xFF10151E), 105f,200f, 117f,155f, 153f,130f, 247f,130f, 283f,155f, 295f,200f)
            poly(Color(0xFF353944), 126f,200f, 141f,151f, 171f,134f, 200f,166f, 229f,134f, 259f,151f, 274f,200f)
            drawOval(Color(0xFF15151D),Offset(148f,24f),Size(104f,135f))
            drawOval(Color(0xFF81543F),Offset(158f,41f),Size(84f,105f))
            poly(Color(0xFF191820), 153f,70f, 155f,43f, 171f,27f, 204f,23f, 232f,34f, 247f,54f, 242f,75f, 229f,54f, 211f,57f, 189f,49f, 170f,58f)
            drawLine(Color(0xFF241B1B),Offset(165f,78f),Offset(187f,82f),5f)
            drawLine(Color(0xFF241B1B),Offset(213f,82f),Offset(235f,78f),5f)
            drawOval(Color(0xFFE0C9AE),Offset(168f,85f),Size(19f,7f))
            drawOval(Color(0xFFE0C9AE),Offset(213f,85f),Size(19f,7f))
            drawCircle(Color(0xFF241C19),3f,Offset(179f,88f))
            drawCircle(Color(0xFF241C19),3f,Offset(221f,88f))
            drawLine(Color(0xFF533729),Offset(200f,87f),Offset(195f,107f),3f)
            drawLine(Color(0xFF36231F),Offset(183f,120f),Offset(217f,120f),4f)
            poly(Color(0xFF292021), 165f,117f, 178f,137f, 200f,147f, 222f,137f, 235f,117f, 221f,128f, 200f,132f, 179f,128f)
            drawCircle(Color(0xFFDBAE58),9f,Offset(200f,181f),style=Stroke(2f))
            drawOval(Color(0xFFDBAE58),Offset(194f,178f),Size(12f,6f),style=Stroke(1.5f))
            drawCircle(Color(0xFFDBAE58),2f,Offset(200f,181f))
        }
    }
}
