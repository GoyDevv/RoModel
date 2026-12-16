package com.logosforgestudios.romodel.ui.studio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logosforgestudios.romodel.engine.mesh.ScriptGunGenerator

private const val DEFAULT_GUN_SCRIPT = """-- Type ALL15 to generate all 15 realistic ACS guns, or define custom GunSpec blocks:
GunSpec("MK18_MOD1_SOPMOD", suppressed = true, opticType = "Holo", magSize = 30)
GunSpec("AI_AXMC_338_LAPUA", suppressed = true, opticType = "Scope", magSize = 5)"""

@Composable
fun LuauScriptRunnerDialog(
    initialCode: String = "",
    onGenerated: (List<ScriptGunGenerator.GenerationResult>) -> Unit = {},
    onDismiss: () -> Unit
) {
    var code by remember(initialCode) {
        mutableStateOf(if (initialCode.isBlank()) DEFAULT_GUN_SCRIPT else initialCode)
    }
    var lastResults by remember { mutableStateOf<List<ScriptGunGenerator.GenerationResult>>(emptyList()) }
    var lastError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Gun & Mesh Script Runner",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste GunSpec(...) code or type ALL15 to generate beveled, lathed 3D firearm meshes:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 280.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 12.sp
                    ),
                    placeholder = { Text("Type ALL15 or paste GunSpec(...) code...") }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { code = "ALL15" },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("All 15")
                    }
                    OutlinedButton(
                        onClick = { code = DEFAULT_GUN_SCRIPT },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sample")
                    }
                    OutlinedButton(
                        onClick = {
                            code = ""
                            lastResults = emptyList()
                            lastError = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear")
                    }
                }

                if (lastError != null || lastResults.isNotEmpty()) {
                    Surface(
                        tonalElevation = 2.dp,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (lastError != null) {
                                Text(
                                    text = "Error: $lastError",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                val totalParts = lastResults.sumOf { it.partCount }
                                val totalTris = lastResults.sumOf { it.triangleCount }
                                Text(
                                    text = "Generated ${lastResults.size} gun(s) ($totalParts meshes, $totalTris tris)",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                lastResults.take(6).forEach { res ->
                                    Text(
                                        text = "> ${res.gunName}: ${res.partCount} parts, ${res.triangleCount} tris",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp
                                        )
                                    )
                                }
                                if (lastResults.size > 6) {
                                    Text(
                                        text = "> ...and ${lastResults.size - 6} more",
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (code.isBlank()) {
                        lastError = "Script is empty."
                        lastResults = emptyList()
                    } else {
                        try {
                            val specs = ScriptGunGenerator.parseScript(code)
                            val generated = specs.map { ScriptGunGenerator.generateGun(it) }
                            lastResults = generated
                            lastError = null
                            onGenerated(generated)
                        } catch (t: Throwable) {
                            lastError = t.message ?: "Failed to generate meshes."
                            lastResults = emptyList()
                        }
                    }
                }
            ) {
                Text("Generate")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
