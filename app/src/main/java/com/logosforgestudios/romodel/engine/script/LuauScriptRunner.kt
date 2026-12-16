package com.logosforgestudios.romodel.engine.script

import android.graphics.Color
import com.logosforgestudios.romodel.engine.scene.SceneModel

/**
 * Mobile-friendly Luau / procedural gun-builder script runner for RoModel scenes.
 * Parses Lua/Luau-style builder statements (Instance.new, Part/WedgePart/CornerWedgePart/Cylinder/Ball,
 * CFrame.new, CFrame.Angles, Vector3.new, Color3.fromRGB, print) and materializes real
 * scene geometry directly into [SceneModel].
 */
class LuauScriptRunner {

    data class ExecutionResult(
        val success: Boolean,
        val spawnedParts: Int,
        val logs: List<String>,
        val error: String? = null
    )

    fun executeIntoScene(scriptSource: String, sceneModel: SceneModel): ExecutionResult {
        if (scriptSource.isBlank()) {
            return ExecutionResult(
                success = false,
                spawnedParts = 0,
                logs = listOf("Script is empty."),
                error = "No script code provided."
            )
        }

        val logs = mutableListOf<String>()
        var spawned = 0

        try {
            val cleanedLines = scriptSource
                .lineSequence()
                .map { line ->
                    val commentIdx = line.indexOf("--")
                    if (commentIdx >= 0) line.substring(0, commentIdx).trim() else line.trim()
                }
                .filter { it.isNotEmpty() }
                .toList()

            // Extract print(...) statements first so output is immediately visible
            val printRegex = Regex("""print\s*\(\s*["'](.*?)["']\s*\)""")
            for (line in cleanedLines) {
                printRegex.findAll(line).forEach { match ->
                    logs.add(match.groupValues[1])
                }
            }

            // Parse procedural part creation blocks:
            // Supports makePart(..., name, kind, Vector3.new(x,y,z), CFrame.new(px,py,pz)..., Color3.fromRGB(r,g,b), ...)
            // or Instance.new("Part"|"WedgePart"|"CornerWedgePart")
            val vec3Regex = Regex("""Vector3\.new\s*\(\s*([-\d.]+)\s*,\s*([-\d.]+)\s*,\s*([-\d.]+)\s*\)""")
            val rgbRegex = Regex("""Color3\.fromRGB\s*\(\s*(\d{1,3})\s*,\s*(\d{1,3})\s*,\s*(\d{1,3})\s*\)""")
            val cframeRegex = Regex("""CFrame\.new\s*\(\s*([-\d.]+)\s*,\s*([-\d.]+)\s*,\s*([-\d.]+)\s*\)""")
            val kindRegex = Regex("""["'](Cylinder|Ball|Sphere|Wedge|CornerWedge|Block|Part|WedgePart|CornerWedgePart)["']""")
            val nameRegex = Regex("""["']([A-Za-z0-9_.-]+)["']""")

            var fallbackIndex = 0
            for (line in cleanedLines) {
                val hasMakePart = line.contains("makePart") || line.contains("buildPart") || line.contains("addPart")
                val hasInstanceNew = line.contains("Instance.new")
                val hasVec3 = vec3Regex.containsMatchIn(line)

                if (hasMakePart || hasInstanceNew || (hasVec3 && line.contains("="))) {
                    val vecMatch = vec3Regex.find(line)
                    val sx = vecMatch?.groupValues?.get(1)?.toFloatOrNull() ?: 0.25f
                    val sy = vecMatch?.groupValues?.get(2)?.toFloatOrNull() ?: 0.25f
                    val sz = vecMatch?.groupValues?.get(3)?.toFloatOrNull() ?: 0.25f

                    val cfMatch = cframeRegex.find(line)
                    val px = cfMatch?.groupValues?.get(1)?.toFloatOrNull()
                        ?: ((fallbackIndex % 5) * 1.6f)
                    val py = cfMatch?.groupValues?.get(2)?.toFloatOrNull() ?: 1.5f
                    val pz = cfMatch?.groupValues?.get(3)?.toFloatOrNull()
                        ?: ((fallbackIndex / 5) * 2.0f)

                    val rgbMatch = rgbRegex.find(line)
                    val argb = if (rgbMatch != null) {
                        val r = rgbMatch.groupValues[1].toInt().coerceIn(0, 255)
                        val g = rgbMatch.groupValues[2].toInt().coerceIn(0, 255)
                        val b = rgbMatch.groupValues[3].toInt().coerceIn(0, 255)
                        Color.rgb(r, g, b)
                    } else {
                        Color.rgb(64, 68, 76)
                    }

                    val kindMatch = kindRegex.find(line)?.groupValues?.get(1)?.lowercase() ?: "block"
                    val partType = when (kindMatch) {
                        "cylinder" -> SceneModel.PartType.CYLINDER
                        "ball", "sphere" -> SceneModel.PartType.SPHERE
                        "wedge", "wedgepart" -> SceneModel.PartType.WEDGE
                        "cornerwedge", "cornerwedgepart" -> SceneModel.PartType.CORNER_WEDGE
                        else -> SceneModel.PartType.BLOCK
                    }

                    val quotedNames = nameRegex.findAll(line).map { it.groupValues[1] }.toList()
                    val partName = quotedNames.firstOrNull {
                        it.lowercase() !in setOf(
                            "block", "cylinder", "ball", "sphere", "wedge", "cornerwedge",
                            "part", "wedgepart", "cornerwedgepart", "model", "folder", "moduleScript"
                        )
                    } ?: "LuaPart_${fallbackIndex + 1}"

                    sceneModel.addPart(
                        name = partName,
                        type = partType,
                        position = floatArrayOf(px, py, pz),
                        rotation = floatArrayOf(0f, 0f, 0f),
                        scale = floatArrayOf(
                            sx.coerceIn(0.02f, 20f),
                            sy.coerceIn(0.02f, 20f),
                            sz.coerceIn(0.02f, 20f)
                        ),
                        colorArgb = argb
                    )
                    spawned++
                    fallbackIndex++
                }
            }

            if (spawned == 0) {
                logs.add("Parsed ${cleanedLines.size} Luau lines; no 3D part constructors matched in this snippet.")
                return ExecutionResult(
                    success = false,
                    spawnedParts = 0,
                    logs = logs,
                    error = "No spawnable part definitions found. Include part size (Vector3.new) or makePart/Instance.new calls."
                )
            }

            logs.add("Spawned $spawned scene parts from Luau script.")
            return ExecutionResult(
                success = true,
                spawnedParts = spawned,
                logs = logs,
                error = null
            )
        } catch (t: Throwable) {
            logs.add("Error: ${t.message ?: t.javaClass.simpleName}")
            return ExecutionResult(
                success = false,
                spawnedParts = spawned,
                logs = logs,
                error = t.message ?: "Script execution failed."
            )
        }
    }
}
