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
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().imePadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("JEEZY OS", style = MaterialTheme.typography.headlineMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextButton(onClick = { settings = !settings }) { Text("Settings") }
                            TextButton(onClick = { startActivity(Intent(this@NativeActivity, MainActivity::class.java)) }) { Text("Legacy 30 systems") }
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
