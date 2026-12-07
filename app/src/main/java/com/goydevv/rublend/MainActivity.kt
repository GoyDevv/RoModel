package com.goydevv.rublend

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Bg = Color(0xFF0B0B0B)
private val Panel = Color(0xFF000000)
private val Accent = Color(0xFF0A5A99)
private val Selected = Color(0xFF2A7FA8)
private val Muted = Color(0xFF888888)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                RuBlendApp()
            }
        }
    }
}

@Composable
fun RuBlendApp() {
    val versions = remember { listOf("Blender 4.2 LTS", "Blender 4.1", "Blender 3.6 LTS") }
    val projects = remember { listOf("MyScene.blend", "Character.blend") }
    var selVersion by remember { mutableStateOf(0) }
    var selProject by remember { mutableStateOf(-1) }
    var tab by remember { mutableStateOf(0) }
    val log = remember { mutableStateListOf("RuBlend 0.1 ready.") }

    Column(Modifier.fillMaxSize().background(Bg).padding(6.dp)) {

        // ---- top bar ----
        Row(
            Modifier.fillMaxWidth().padding(bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("Home", "Save", "Add", "Store", "Get").forEach {
                TopButton(it) { log.add("[$it] not implemented yet") }
                Spacer(Modifier.width(6.dp))
            }
            Spacer(Modifier.weight(1f))
            Text("Launcher", color = Color.White, fontSize = 18.sp)
            Spacer(Modifier.weight(1f))
            Text("v0.1", color = Muted)
        }

        // ---- main row ----
        Row(Modifier.weight(1f).fillMaxWidth()) {

            // left: objects
            Column(Modifier.weight(0.28f).fillMaxHeight().background(Panel)) {
                PanelTitle("Blender versions")
                LazyColumn(Modifier.weight(1f)) {
                    items(versions.size) { i ->
                        ListRow(versions[i], i == selVersion) { selVersion = i }
                    }
                }
                PanelTitle("Projects")
                LazyColumn(Modifier.weight(1f)) {
                    items(projects.size) { i ->
                        ListRow(projects[i], i == selProject) { selProject = i }
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            // center: tabs
            Column(Modifier.weight(0.44f).fillMaxHeight().background(Panel)) {
                Row {
                    listOf("Launch", "Add-ons", "Settings").forEachIndexed { i, t ->
                        Text(
                            t,
                            color = if (i == tab) Color(0xFF4DB3FF) else Muted,
                            modifier = Modifier
                                .clickable { tab = i }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    when (tab) {
                        0 -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                versions[selVersion],
                                color = Color.White, fontSize = 22.sp
                            )
                            Text(
                                if (selProject >= 0) projects[selProject] else "New empty scene",
                                color = Muted
                            )
                            Spacer(Modifier.height(20.dp))
                            Button(
                                onClick = {
                                    log.add("$ launch ${versions[selVersion]}")
                                    log.add("Engine not installed yet (coming in step 2).")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Accent),
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier.height(64.dp).width(220.dp)
                            ) { Text("LAUNCH", fontSize = 20.sp) }
                        }
                        1 -> Text("Add-ons manager coming soon", color = Muted)
                        else -> Text("Settings coming soon", color = Muted)
                    }
                }
            }

            Spacer(Modifier.width(6.dp))

            // right: properties
            Column(Modifier.weight(0.28f).fillMaxHeight().background(Panel).padding(8.dp)) {
                PanelTitle("Properties")
                Text("Version", color = Muted, fontSize = 12.sp)
                Text(versions[selVersion], color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text("Project", color = Muted, fontSize = 12.sp)
                Text(if (selProject >= 0) projects[selProject] else "-", color = Color.White)
                Spacer(Modifier.height(8.dp))
                Text("Status", color = Muted, fontSize = 12.sp)
                Text("Not installed", color = Color(0xFFFFB84D))
            }
        }

        Spacer(Modifier.height(6.dp))

        // ---- terminal ----
        Column(Modifier.fillMaxWidth().height(90.dp).background(Panel).padding(6.dp)) {
            Text("Terminal", color = Muted, fontSize = 12.sp)
            LazyColumn {
                items(log.reversed()) {
                    Text(it, color = Color(0xFF9EE493), fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
fun TopButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .background(Color(0xFF161616), RoundedCornerShape(6.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) { Text(label, color = Color.White, fontSize = 14.sp) }
}

@Composable
fun PanelTitle(text: String) {
    Text(text, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(8.dp))
}

@Composable
fun ListRow(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(if (selected) Selected else Color.Transparent)
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) { Text(text, color = Color.White) }
}
