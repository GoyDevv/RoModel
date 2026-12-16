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
import com.logosforgestudios.romodel.engine.script.LuauScriptRunner

private const val DEFAULT_LUAU_SAMPLE = """-- Spawn sculpted firearm test geometry in RoModel
makePart("Receiver", "Block", Vector3.new(0.14, 0.19, 0.72), CFrame.new(0, 2.0, 0), Color3.fromRGB(42, 44, 48))
makePart("Barrel", "Cylinder", Vector3.new(0.45, 0.05, 0.05), CFrame.new(0, 2.02, -0.58), Color3.fromRGB(30, 32, 36))
makePart("OpticLens", "Ball", Vector3.new(0.12, 0.12, 0.04), CFrame.new(0, 2.16, -0.05), Color3.fromRGB(80, 170, 240))
print("Loaded sample firearm parts")"""

@Composable
fun LuauScriptRunnerDialog(
    initialCode: String = "",
    lastResult: LuauScriptRunner.ExecutionResult? = null,
    onRunScript: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember(initialCode) {
        mutableStateOf(if (initialCode.isBlank()) DEFAULT_LUAU_SAMPLE else initialCode)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Luau / Scene Script Runner",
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
                    text = "Paste or edit Luau / part-builder code to spawn geometry into the active scene:",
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
                    placeholder = { Text("Paste Luau code here...") }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(
                        onClick = { code = DEFAULT_LUAU_SAMPLE },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Sample")
                    }
                    OutlinedButton(
                        onClick = { code = "" },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Clear")
                    }
                }

                if (lastResult != null) {
                    Surface(
                        tonalElevation = 2.dp,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (lastResult.success) {
                                    "Success: spawned ${lastResult.spawnedParts} part(s)"
                                } else {
                                    "Error: ${lastResult.error ?: "Execution failed"}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (lastResult.success) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                            lastResult.logs.forEach { logLine ->
                                Text(
                                    text = "> $logLine",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        },
        confirmButton = {
            Button(onClick = { onRunScript(code) }) {
                Text("Run in Scene")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
