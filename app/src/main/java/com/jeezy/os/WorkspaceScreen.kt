package com.jeezy.os

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val JeezyGold = Color(0xFFE5B85C)
private val JeezyMuted = Color(0xFF9EACC0)
private val JeezyPanel = Color(0xFF111B2A)
private val systemGroups = listOf(
    "CORE" to (0..7),
    "WORLD" to (8..15),
    "CREATION" to (16..20),
    "INTELLIGENCE" to (21..25),
    "STUDIO" to (26..29)
)

private fun groupFor(index: Int): String =
    systemGroups.firstOrNull { index in it.second }?.first ?: "CORE"

@Composable
fun WorkspaceScreen(onTask: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("jeezy_workspaces", android.content.Context.MODE_PRIVATE)
    }
    var selected by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var activeGroup by remember { mutableStateOf("ALL") }
    val filtered = remember(query, activeGroup) {
        workspaces.mapIndexed { index, workspace -> index to workspace }
            .filter { (index, workspace) ->
                (activeGroup == "ALL" || groupFor(index) == activeGroup) &&
                    (query.isBlank() || workspace.name.contains(query, true) ||
                        workspace.purpose.contains(query, true))
            }
    }

    Column(
        Modifier.fillMaxWidth().heightIn(min = 280.dp, max = 570.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("EAZY EXPANDED EDITION", color = JeezyGold, fontSize = 11.sp, letterSpacing = 2.sp)
                Text("30 SYSTEMS", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
            Text("30 / 30", color = JeezyGold, fontWeight = FontWeight.Bold)
        }

        if (selected == null) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search systems") },
                placeholder = { Text("Memory, voice, missions…") },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JeezyGold,
                    focusedLabelColor = JeezyGold,
                    cursorColor = JeezyGold
                )
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("ALL", "CORE", "WORLD", "CREATION", "INTELLIGENCE", "STUDIO").forEach { group ->
                    FilterChip(
                        selected = activeGroup == group,
                        onClick = { activeGroup = group },
                        label = { Text(group, fontSize = 9.sp, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = JeezyGold.copy(alpha = .18f),
                            selectedLabelColor = JeezyGold
                        )
                    )
                }
            }
            LazyColumn(
                Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(filtered, key = { it.first }) { (index, workspace) ->
                    SystemTile(
                        index = index,
                        workspace = workspace,
                        group = groupFor(index),
                        onClick = {
                            selected = index
                            note = prefs.getString("workspace_$index", "") ?: ""
                        }
                    )
                }
                if (filtered.isEmpty()) {
                    item { Text("No systems match that search.", color = JeezyMuted, modifier = Modifier.padding(16.dp)) }
                }
            }
        } else {
            val index = selected!!
            val workspace = workspaces[index]
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { selected = null }) { Text("← SYSTEMS", color = JeezyGold) }
                Spacer(Modifier.weight(1f))
                Text("SYSTEM ${index + 1} / 30", color = JeezyMuted, fontSize = 11.sp)
            }
            Card(
                Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = JeezyPanel),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, JeezyGold.copy(alpha = .35f))
            ) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(groupFor(index), color = JeezyGold, fontSize = 10.sp, letterSpacing = 2.sp)
                    Text(workspace.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(workspace.purpose, color = JeezyMuted, fontSize = 13.sp)
                    Text(
                        "LOCAL WORKSPACE",
                        color = JeezyGold,
                        fontSize = 10.sp,
                        letterSpacing = 1.5.sp
                    )
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                label = { Text("Private notes and task") },
                placeholder = { Text("Keep this system's notes on this device…") },
                minLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = JeezyGold,
                    focusedLabelColor = JeezyGold,
                    cursorColor = JeezyGold
                )
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        prefs.edit().putString("workspace_$index", note).apply()
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = JeezyGold)
                ) { Text("SAVE NOTES") }
                Button(
                    enabled = note.isNotBlank(),
                    onClick = { onTask("JEEZY OS SYSTEM ${index + 1}: ${workspace.name}\n\nTask:\n$note") },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = JeezyGold, contentColor = Color(0xFF10141C))
                ) { Text("SEND TO JEEZY") }
            }
        }
    }
}

@Composable
private fun SystemTile(
    index: Int,
    workspace: Workspace,
    group: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().animateContentSize().clickable(onClick = onClick),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = JeezyPanel),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF29384B))
    ) {
        Row(
            Modifier.fillMaxWidth().background(
                Brush.horizontalGradient(listOf(Color(0xFF18263A), JeezyPanel))
            ).padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(38.dp).background(JeezyGold.copy(alpha = .12f), RoundedCornerShape(11.dp))
                    .border(1.dp, JeezyGold.copy(alpha = .35f), RoundedCornerShape(11.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text((index + 1).toString().padStart(2, '0'), color = JeezyGold, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(workspace.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(group, color = JeezyMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
            }
            Text("OPEN  ›", color = JeezyGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
    }
}
