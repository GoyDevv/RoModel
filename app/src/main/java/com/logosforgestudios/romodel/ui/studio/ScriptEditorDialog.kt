package com.logosforgestudios.romodel.ui.studio

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import com.logosforgestudios.romodel.engine.script.MeshScriptEngine

private const val SAMPLE_COLUMN_RING = """import bpy
import math

count = 8
radius = 3.0
for i in range(count):
    angle = math.radians(i * (360 / count))
    x = math.cos(angle) * radius
    z = math.sin(angle) * radius
    bpy.ops.mesh.primitive_cylinder_add(vertices=24, radius=0.28, depth=2.6, location=(x, 1.3, z))
    obj = bpy.context.active_object
    obj.name = f"Pillar_{i + 1}"

bpy.ops.mesh.primitive_torus_add(major_radius=3.0, minor_radius=0.22, location=(0, 2.7, 0))
print("Built procedural column ring")"""

private const val SAMPLE_BEVELED_ARCH = """import bpy
import math

bpy.ops.mesh.primitive_cube_add(size_x=2.4, size_y=0.35, size_z=1.2, bevel=0.06, location=(0, 0.175, 0))
obj = bpy.context.active_object
obj.name = "BasePedestal"

bpy.ops.mesh.primitive_uv_sphere_add(radius=0.65, segments=28, ring_count=18, location=(0, 1.15, 0))
obj = bpy.context.active_object
obj.name = "CenterSphere"
print("Generated beveled pedestal and sphere")"""

@Composable
fun ScriptEditorDialog(
    initialCode: String = "",
    onExecuteResult: (MeshScriptEngine.ExecutionResult) -> Unit = {},
    onDismiss: () -> Unit
) {
    var code by remember(initialCode) {
        mutableStateOf(if (initialCode.isBlank()) SAMPLE_COLUMN_RING else initialCode)
    }
    var lastResult by remember { mutableStateOf<MeshScriptEngine.ExecutionResult?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "3D Mesh Script Runner",
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Write or paste Blender-style Python mesh scripts (primitives, loops, transforms, bevel, subdivide, mirror, join):",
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
                    placeholder = { Text("Paste bpy.ops.mesh or procedural script code...") }
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    OutlinedButton(onClick = { code = SAMPLE_COLUMN_RING }) {
                        Text("Loop Sample")
                    }
                    OutlinedButton(onClick = { code = SAMPLE_BEVELED_ARCH }) {
                        Text("Bevel Sample")
                    }
                    OutlinedButton(
                        onClick = {
                            code = ""
                            lastResult = null
                        }
                    ) {
                        Text("Clear")
                    }
                }

                val result = lastResult
                if (result != null) {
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
                                text = if (result.success) {
                                    "Built ${result.nodes.size} mesh(es) (${result.totalVertices} verts, ${result.totalTriangles} tris)"
                                } else {
                                    "Error: ${result.error ?: "Script failed"}"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = if (result.success) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                            result.logs.forEach { logLine ->
                                Text(
                                    text = "> $logLine",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                            result.nodes.take(6).forEach { node ->
                                val verts = node.mesh?.vertexCount ?: 0
                                val tris = node.mesh?.triangleCount ?: 0
                                Text(
                                    text = "• ${node.name}: $verts verts, $tris tris",
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                )
                            }
                            if (result.nodes.size > 6) {
                                Text(
                                    text = "• ...and ${result.nodes.size - 6} more",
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
            Button(
                onClick = {
                    val result = MeshScriptEngine.execute(code)
                    lastResult = result
                    if (result.success) {
                        onExecuteResult(result)
                    }
                }
            ) {
                Text("Run Script")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
