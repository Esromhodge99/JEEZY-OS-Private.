package com.jeezy.os

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

@Composable
fun WorkspaceScreen(onTask: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("jeezy_workspaces", 0) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }
    val index = selected
    if (index == null) {
        Text("EXPANSION SYSTEMS", color = Color(0xFFE5B85C))
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            itemsIndexed(workspaces) { i, item ->
                OutlinedButton(onClick = { selected = i; note = prefs.getString("workspace_$i", "") ?: "" }, modifier = Modifier.fillMaxWidth()) {
                    Text("${i + 1} · ${item.name}")
                }
            }
        }
    } else {
        val item = workspaces[index]
        Text("${index + 1} · ${item.name}", color = Color(0xFFE5B85C))
        Text(item.purpose)
        OutlinedTextField(note, { note = it }, label = { Text("Workspace notes / task") }, modifier = Modifier.fillMaxWidth(), minLines = 3)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TextButton(onClick = { prefs.edit().putString("workspace_$index", note).apply() }) { Text("Save") }
            TextButton(onClick = { selected = null }) { Text("Back") }
            Button(enabled = note.isNotBlank(), onClick = { onTask("Workspace: ${item.name}\nTask: $note") }) { Text("Send to chat") }
        }
    }
}
