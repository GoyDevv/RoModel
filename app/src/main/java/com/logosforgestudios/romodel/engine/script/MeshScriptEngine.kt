package com.logosforgestudios.romodel.engine.script

import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.scene.MeshData
import com.logosforgestudios.romodel.engine.scene.NodeType
import com.logosforgestudios.romodel.engine.scene.SceneNode
import com.logosforgestudios.romodel.engine.scene.StudioScene
import com.logosforgestudios.romodel.engine.scene.Transform
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

object MeshScriptEngine {

    private const val MAX_STATEMENTS = 2000
    private const val MAX_LOOP_ITERATIONS = 500
    private const val MAX_NODES = 256
    private const val MAX_TOTAL_TRIANGLES = 120_000
    private const val RAD_TO_DEG = (180.0 / PI).toFloat()

    data class MaterialHint(
        val colorHex: Long? = null,
        val metallic: Float? = null,
        val roughness: Float? = null
    )

    data class ScriptedNodeEntry(
        val node: SceneNode,
        val materialHint: MaterialHint? = null
    )

    data class ExecutionResult(
        val success: Boolean,
        val entries: List<ScriptedNodeEntry>,
        val logs: List<String>,
        val error: String? = null
    ) {
        val nodes: List<SceneNode>
            get() = entries.map { it.node }

        val totalVertices: Int
            get() = entries.sumOf { it.node.mesh?.vertexCount ?: 0 }

        val totalTriangles: Int
            get() = entries.sumOf { it.node.mesh?.triangleCount ?: 0 }
    }

    private data class MutableEntry(
        var id: String,
        var name: String,
        var position: Vec3,
        var rotationDeg: Vec3,
        var scale: Vec3,
        var mesh: MeshData,
        var primitiveKind: String,
        var baseHalfExtents: Vec3? = null,
        var materialHint: MaterialHint? = null
    ) {
        fun toEntry(): ScriptedNodeEntry = ScriptedNodeEntry(
            node = SceneNode(
                id = id,
                name = name,
                type = NodeType.MESH,
                transform = Transform(
                    position = position,
                    rotationDeg = rotationDeg,
                    scale = scale
                ),
                mesh = mesh
            ),
            materialHint = materialHint
        )
    }

    private data class ScriptLine(
        val lineNumber: Int,
        val indent: Int,
        val text: String
    )

    fun applyToScene(scene: StudioScene, result: ExecutionResult): StudioScene {
        if (!result.success || result.nodes.isEmpty()) return scene
        return scene.copy(nodes = scene.nodes + result.nodes)
    }

    fun execute(scriptSource: String): ExecutionResult {
        if (scriptSource.isBlank()) {
            return ExecutionResult(
                success = false,
                entries = emptyList(),
                logs = emptyList(),
                error = "Script is empty."
            )
        }

        val lines = preprocessLines(scriptSource)
        if (lines.isEmpty()) {
            return ExecutionResult(
                success = false,
                entries = emptyList(),
                logs = emptyList(),
                error = "No executable statements found."
            )
        }

        val env = LinkedHashMap<String, Double>()
        env["pi"] = PI
        val stringVars = LinkedHashMap<String, String>()
        val entries = ArrayList<MutableEntry>()
        val logs = ArrayList<String>()
        var activeIndex = -1
        var statementCounter = 0
        var totalTriangles = 0
        var activeObjectVar = "obj"

        fun ensureCapacity(mesh: MeshData) {
            if (entries.size >= MAX_NODES) {
                throw IllegalStateException("Node limit exceeded (max $MAX_NODES meshes per script).")
            }
            if (totalTriangles + mesh.triangleCount > MAX_TOTAL_TRIANGLES) {
                throw IllegalStateException("Triangle budget exceeded (max $MAX_TOTAL_TRIANGLES triangles per script).")
            }
        }

        fun addEntry(entry: MutableEntry) {
            ensureCapacity(entry.mesh)
            entries.add(entry)
            totalTriangles += entry.mesh.triangleCount
            activeIndex = entries.lastIndex
        }

        fun executeBlock(block: List<ScriptLine>) {
            var idx = 0
            while (idx < block.size) {
                statementCounter++
                if (statementCounter > MAX_STATEMENTS) {
                    throw IllegalStateException("Execution limit exceeded (max $MAX_STATEMENTS statements).")
                }

                val current = block[idx]
                val stmt = current.text

                val forMatch = FOR_RANGE_REGEX.matchEntire(stmt)
                if (forMatch != null) {
                    val varName = forMatch.groupValues[1]
                    val rangeArgs = splitTopLevelArgs(forMatch.groupValues[2])
                    val (start, stop, step) = parseRangeArgs(rangeArgs, env, current.lineNumber)

                    val body = ArrayList<ScriptLine>()
                    var nextIdx = idx + 1
                    while (nextIdx < block.size && block[nextIdx].indent > current.indent) {
                        body.add(block[nextIdx])
                        nextIdx++
                    }
                    if (body.isEmpty()) {
                        throw IllegalArgumentException("Line ${current.lineNumber}: empty loop body.")
                    }

                    var iterations = 0
                    var value = start
                    while ((step > 0 && value < stop) || (step < 0 && value > stop)) {
                        iterations++
                        if (iterations > MAX_LOOP_ITERATIONS) {
                            throw IllegalStateException("Line ${current.lineNumber}: loop exceeded $MAX_LOOP_ITERATIONS iterations.")
                        }
                        env[varName] = value.toDouble()
                        executeBlock(body)
                        value += step
                    }
                    idx = nextIdx
                    continue
                }

                if (stmt.startsWith("import ") || stmt.startsWith("from ") || stmt == "pass") {
                    idx++
                    continue
                }

                val activeBindMatch = ACTIVE_BIND_REGEX.matchEntire(stmt)
                if (activeBindMatch != null) {
                    activeObjectVar = activeBindMatch.groupValues[1]
                    idx++
                    continue
                }

                val activePropMatch = ACTIVE_PROP_REGEX.matchEntire(stmt)
                if (activePropMatch != null) {
                    val targetVar = activePropMatch.groupValues[1]
                    val propName = activePropMatch.groupValues[2]
                    val rhs = activePropMatch.groupValues[3].trim()
                    val isKnownActive = targetVar == activeObjectVar ||
                        targetVar == "bpy.context.active_object" ||
                        targetVar == "bpy.context.object" ||
                        targetVar == "active" ||
                        targetVar == "obj"
                    if (isKnownActive && activeIndex in entries.indices) {
                        val active = entries[activeIndex]
                        when (propName.lowercase(Locale.US)) {
                            "name" -> active.name = resolveString(rhs, stringVars, env)
                            "location", "position" -> active.position = parseVec3Expr(rhs, env, Vec3.ZERO)
                            "scale" -> active.scale = sanitizeScale(parseVec3Expr(rhs, env, Vec3(1f, 1f, 1f)))
                            "rotation_euler" -> {
                                val rad = parseVec3Expr(rhs, env, Vec3.ZERO)
                                active.rotationDeg = Vec3(rad.x * RAD_TO_DEG, rad.y * RAD_TO_DEG, rad.z * RAD_TO_DEG)
                            }
                            "rotation_deg", "rotation" -> {
                                active.rotationDeg = parseVec3Expr(rhs, env, Vec3.ZERO)
                            }
                        }
                        idx++
                        continue
                    }
                }

                val callMatch = CALL_REGEX.matchEntire(stmt)
                if (callMatch != null) {
                    val assignVar = callMatch.groupValues[1].takeIf { it.isNotBlank() }
                    val rawFn = callMatch.groupValues[2]
                    val argsText = callMatch.groupValues[3]
                    val fn = normalizeFnName(rawFn)
                    val parsedArgs = parseCallArgs(argsText)

                    when (fn) {
                        "print" -> {
                            val rendered = parsedArgs.positional.joinToString(" ") { arg ->
                                formatPrintArg(arg, stringVars, env)
                            }
                            logs.add(rendered)
                        }
                        "clear", "clear_scene" -> {
                            entries.clear()
                            activeIndex = -1
                            totalTriangles = 0
                        }
                        "cube", "box" -> {
                            val name = getStringArg(parsedArgs, "name", 0, stringVars, env)
                                ?: "Cube_${entries.size + 1}"
                            val size = getFloatArg(parsedArgs, "size", null, env, 1.0f).coerceIn(0.01f, 100f)
                            val sx = getFloatArg(parsedArgs, "size_x", null, env, size).coerceIn(0.01f, 100f)
                            val sy = getFloatArg(parsedArgs, "size_y", null, env, size).coerceIn(0.01f, 100f)
                            val sz = getFloatArg(parsedArgs, "size_z", null, env, size).coerceIn(0.01f, 100f)
                            val bevel = getFloatArg(parsedArgs, "bevel", null, env, 0f).coerceAtLeast(0f)
                            val loc = getVec3Arg(parsedArgs, "location", "position", env, Vec3.ZERO)
                            val rotDeg = getRotationDegArg(parsedArgs, env)
                            val scale = sanitizeScale(getVec3Arg(parsedArgs, "scale", null, env, Vec3(1f, 1f, 1f)))
                            val mesh = if (bevel > 1e-4f) {
                                buildBeveledBox(sx * 0.5f, sy * 0.5f, sz * 0.5f, bevel)
                            } else {
                                buildBox(sx * 0.5f, sy * 0.5f, sz * 0.5f)
                            }
                            addEntry(
                                MutableEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name,
                                    position = loc,
                                    rotationDeg = rotDeg,
                                    scale = scale,
                                    mesh = mesh,
                                    primitiveKind = "cube",
                                    baseHalfExtents = Vec3(sx * 0.5f, sy * 0.5f, sz * 0.5f)
                                )
                            )
                            if (assignVar != null) activeObjectVar = assignVar
                        }
                        "cylinder", "tube" -> {
                            val name = getStringArg(parsedArgs, "name", 0, stringVars, env)
                                ?: "Cylinder_${entries.size + 1}"
                            val segs = getIntArg(parsedArgs, "vertices", "segments", env, 24).coerceIn(3, 96)
                            val radius = getFloatArg(parsedArgs, "radius", null, env, 0.5f).coerceIn(0.005f, 100f)
                            val rBottom = getFloatArg(parsedArgs, "radius_bottom", "radius1", env, radius).coerceIn(0.001f, 100f)
                            val rTop = getFloatArg(parsedArgs, "radius_top", "radius2", env, radius).coerceIn(0.001f, 100f)
                            val depth = getFloatArg(parsedArgs, "depth", "height", env, 2.0f).coerceIn(0.01f, 100f)
                            val loc = getVec3Arg(parsedArgs, "location", "position", env, Vec3.ZERO)
                            val rotDeg = getRotationDegArg(parsedArgs, env)
                            val scale = sanitizeScale(getVec3Arg(parsedArgs, "scale", null, env, Vec3(1f, 1f, 1f)))
                            val mesh = buildCylinder(rBottom, rTop, depth, segs)
                            addEntry(
                                MutableEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name,
                                    position = loc,
                                    rotationDeg = rotDeg,
                                    scale = scale,
                                    mesh = mesh,
                                    primitiveKind = "cylinder"
                                )
                            )
                            if (assignVar != null) activeObjectVar = assignVar
                        }
                        "cone" -> {
                            val name = getStringArg(parsedArgs, "name", 0, stringVars, env)
                                ?: "Cone_${entries.size + 1}"
                            val segs = getIntArg(parsedArgs, "vertices", "segments", env, 24).coerceIn(3, 96)
                            val r1 = getFloatArg(parsedArgs, "radius1", "radius", env, 0.5f).coerceIn(0.005f, 100f)
                            val r2 = getFloatArg(parsedArgs, "radius2", "radius_top", env, 0.0f).coerceIn(0.0f, 100f)
                            val depth = getFloatArg(parsedArgs, "depth", "height", env, 1.5f).coerceIn(0.01f, 100f)
                            val loc = getVec3Arg(parsedArgs, "location", "position", env, Vec3.ZERO)
                            val rotDeg = getRotationDegArg(parsedArgs, env)
                            val scale = sanitizeScale(getVec3Arg(parsedArgs, "scale", null, env, Vec3(1f, 1f, 1f)))
                            val mesh = buildCylinder(r1, r2, depth, segs)
                            addEntry(
                                MutableEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name,
                                    position = loc,
                                    rotationDeg = rotDeg,
                                    scale = scale,
                                    mesh = mesh,
                                    primitiveKind = "cone"
                                )
                            )
                            if (assignVar != null) activeObjectVar = assignVar
                        }
                        "sphere", "uv_sphere", "ico_sphere" -> {
                            val name = getStringArg(parsedArgs, "name", 0, stringVars, env)
                                ?: "Sphere_${entries.size + 1}"
                            val radius = getFloatArg(parsedArgs, "radius", "size", env, 1.0f).coerceIn(0.005f, 100f)
                            val segs = getIntArg(parsedArgs, "segments", "vertices", env, 24).coerceIn(6, 64)
                            val rings = getIntArg(parsedArgs, "ring_count", "rings", env, 16).coerceIn(4, 48)
                            val loc = getVec3Arg(parsedArgs, "location", "position", env, Vec3.ZERO)
                            val rotDeg = getRotationDegArg(parsedArgs, env)
                            val scale = sanitizeScale(getVec3Arg(parsedArgs, "scale", null, env, Vec3(1f, 1f, 1f)))
                            val mesh = buildUvSphere(radius, segs, rings)
                            addEntry(
                                MutableEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name,
                                    position = loc,
                                    rotationDeg = rotDeg,
                                    scale = scale,
                                    mesh = mesh,
                                    primitiveKind = "sphere"
                                )
                            )
                            if (assignVar != null) activeObjectVar = assignVar
                        }
                        "torus" -> {
                            val name = getStringArg(parsedArgs, "name", 0, stringVars, env)
                                ?: "Torus_${entries.size + 1}"
                            val majorR = getFloatArg(parsedArgs, "major_radius", "radius", env, 1.0f).coerceIn(0.02f, 100f)
                            val minorR = getFloatArg(parsedArgs, "minor_radius", "tube_radius", env, 0.25f).coerceIn(0.005f, 50f)
                            val majorSegs = getIntArg(parsedArgs, "major_segments", "segments", env, 28).coerceIn(6, 64)
                            val minorSegs = getIntArg(parsedArgs, "minor_segments", "rings", env, 14).coerceIn(4, 48)
                            val loc = getVec3Arg(parsedArgs, "location", "position", env, Vec3.ZERO)
                            val rotDeg = getRotationDegArg(parsedArgs, env)
                            val scale = sanitizeScale(getVec3Arg(parsedArgs, "scale", null, env, Vec3(1f, 1f, 1f)))
                            val mesh = buildTorus(majorR, minorR, majorSegs, minorSegs)
                            addEntry(
                                MutableEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name,
                                    position = loc,
                                    rotationDeg = rotDeg,
                                    scale = scale,
                                    mesh = mesh,
                                    primitiveKind = "torus"
                                )
                            )
                            if (assignVar != null) activeObjectVar = assignVar
                        }
                        "plane" -> {
                            val name = getStringArg(parsedArgs, "name", 0, stringVars, env)
                                ?: "Plane_${entries.size + 1}"
                            val size = getFloatArg(parsedArgs, "size", null, env, 2.0f).coerceIn(0.01f, 200f)
                            val loc = getVec3Arg(parsedArgs, "location", "position", env, Vec3.ZERO)
                            val rotDeg = getRotationDegArg(parsedArgs, env)
                            val scale = sanitizeScale(getVec3Arg(parsedArgs, "scale", null, env, Vec3(1f, 1f, 1f)))
                            val mesh = buildPlane(size * 0.5f)
                            addEntry(
                                MutableEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name,
                                    position = loc,
                                    rotationDeg = rotDeg,
                                    scale = scale,
                                    mesh = mesh,
                                    primitiveKind = "plane"
                                )
                            )
                            if (assignVar != null) activeObjectVar = assignVar
                        }
                        "wedge" -> {
                            val name = getStringArg(parsedArgs, "name", 0, stringVars, env)
                                ?: "Wedge_${entries.size + 1}"
                            val size = getFloatArg(parsedArgs, "size", null, env, 1.0f).coerceIn(0.01f, 100f)
                            val sx = getFloatArg(parsedArgs, "size_x", null, env, size).coerceIn(0.01f, 100f)
                            val sy = getFloatArg(parsedArgs, "size_y", null, env, size).coerceIn(0.01f, 100f)
                            val sz = getFloatArg(parsedArgs, "size_z", null, env, size).coerceIn(0.01f, 100f)
                            val loc = getVec3Arg(parsedArgs, "location", "position", env, Vec3.ZERO)
                            val rotDeg = getRotationDegArg(parsedArgs, env)
                            val scale = sanitizeScale(getVec3Arg(parsedArgs, "scale", null, env, Vec3(1f, 1f, 1f)))
                            val mesh = buildWedge(sx * 0.5f, sy * 0.5f, sz * 0.5f)
                            addEntry(
                                MutableEntry(
                                    id = UUID.randomUUID().toString(),
                                    name = name,
                                    position = loc,
                                    rotationDeg = rotDeg,
                                    scale = scale,
                                    mesh = mesh,
                                    primitiveKind = "wedge"
                                )
                            )
                            if (assignVar != null) activeObjectVar = assignVar
                        }
                        "bevel" -> {
                            if (activeIndex !in entries.indices) {
                                throw IllegalStateException("Line ${current.lineNumber}: bevel() requires an active mesh.")
                            }
                            val active = entries[activeIndex]
                            val width = getFloatArg(parsedArgs, "width", "offset", env, 0.08f).coerceAtLeast(0.002f)
                            val half = active.baseHalfExtents
                            if (half != null) {
                                val nextMesh = buildBeveledBox(half.x, half.y, half.z, width)
                                val delta = nextMesh.triangleCount - active.mesh.triangleCount
                                if (totalTriangles + delta > MAX_TOTAL_TRIANGLES) {
                                    throw IllegalStateException("Triangle budget exceeded.")
                                }
                                active.mesh = nextMesh
                                totalTriangles += delta
                            }
                        }
                        "subdivide" -> {
                            if (activeIndex !in entries.indices) {
                                throw IllegalStateException("Line ${current.lineNumber}: subdivide() requires an active mesh.")
                            }
                            val active = entries[activeIndex]
                            val cuts = getIntArg(parsedArgs, "cuts", "number_cuts", env, 1).coerceIn(1, 3)
                            var cur = active.mesh
                            repeat(cuts) {
                                if (totalTriangles - active.mesh.triangleCount + cur.triangleCount * 4 > MAX_TOTAL_TRIANGLES) {
                                    throw IllegalStateException("Triangle budget exceeded during subdivide().")
                                }
                                cur = subdivideMidpoint(cur)
                            }
                            totalTriangles += cur.triangleCount - active.mesh.triangleCount
                            active.mesh = cur
                        }
                        "mirror" -> {
                            if (activeIndex !in entries.indices) {
                                throw IllegalStateException("Line ${current.lineNumber}: mirror() requires an active mesh.")
                            }
                            val active = entries[activeIndex]
                            val axis = (getStringArg(parsedArgs, "axis", 0, stringVars, env) ?: "X").uppercase(Locale.US)
                            val mirrored = mirrorMesh(active.mesh, axis)
                            if (totalTriangles + active.mesh.triangleCount > MAX_TOTAL_TRIANGLES) {
                                throw IllegalStateException("Triangle budget exceeded during mirror().")
                            }
                            totalTriangles += mirrored.triangleCount - active.mesh.triangleCount
                            active.mesh = mirrored
                        }
                        "join" -> {
                            if (entries.size >= 2) {
                                val joinedName = getStringArg(parsedArgs, "name", 0, stringVars, env) ?: "JoinedMesh"
                                val merged = mergeEntriesIntoSingleMesh(entries)
                                entries.clear()
                                entries.add(
                                    MutableEntry(
                                        id = UUID.randomUUID().toString(),
                                        name = joinedName,
                                        position = Vec3.ZERO,
                                        rotationDeg = Vec3.ZERO,
                                        scale = Vec3(1f, 1f, 1f),
                                        mesh = merged,
                                        primitiveKind = "joined"
                                    )
                                )
                                activeIndex = 0
                                totalTriangles = merged.triangleCount
                            }
                        }
                        "material", "color" -> {
                            if (activeIndex in entries.indices) {
                                val colorVec = getVec3ArgOrNull(parsedArgs, "color", env)
                                    ?: if (parsedArgs.positional.size >= 3) {
                                        Vec3(
                                            evalExpr(parsedArgs.positional[0], env).toFloat(),
                                            evalExpr(parsedArgs.positional[1], env).toFloat(),
                                            evalExpr(parsedArgs.positional[2], env).toFloat()
                                        )
                                    } else {
                                        null
                                    }
                                val hex = colorVec?.let { vecToArgb(it) }
                                val metallic = parsedArgs.named["metallic"]?.let { evalExpr(it, env).toFloat().coerceIn(0f, 1f) }
                                val roughness = parsedArgs.named["roughness"]?.let { evalExpr(it, env).toFloat().coerceIn(0f, 1f) }
                                entries[activeIndex].materialHint = MaterialHint(
                                    colorHex = hex,
                                    metallic = metallic,
                                    roughness = roughness
                                )
                            }
                        }
                        "select_all", "delete", "transform_apply" -> {
                            if (fn == "delete") {
                                entries.clear()
                                activeIndex = -1
                                totalTriangles = 0
                            }
                        }
                        else -> {
                            throw IllegalArgumentException("Line ${current.lineNumber}: unsupported command '$rawFn'.")
                        }
                    }

                    idx++
                    continue
                }

                val assignMatch = ASSIGN_REGEX.matchEntire(stmt)
                if (assignMatch != null) {
                    val varName = assignMatch.groupValues[1]
                    val rhs = assignMatch.groupValues[2].trim()
                    if ((rhs.startsWith("\"") && rhs.endsWith("\"")) || (rhs.startsWith("'") && rhs.endsWith("'"))) {
                        stringVars[varName] = rhs.substring(1, rhs.length - 1)
                    } else {
                        env[varName] = evalExpr(rhs, env)
                    }
                    idx++
                    continue
                }

                throw IllegalArgumentException("Line ${current.lineNumber}: could not parse '$stmt'.")
            }
        }

        return try {
            executeBlock(lines)
            if (entries.isEmpty() && logs.isEmpty()) {
                ExecutionResult(
                    success = false,
                    entries = emptyList(),
                    logs = emptyList(),
                    error = "Script ran but produced no meshes or output."
                )
            } else {
                val built = entries.map { it.toEntry() }
                ExecutionResult(
                    success = true,
                    entries = built,
                    logs = logs,
                    error = null
                )
            }
        } catch (t: Throwable) {
            ExecutionResult(
                success = false,
                entries = emptyList(),
                logs = logs,
                error = t.message ?: t.javaClass.simpleName
            )
        }
    }

    private fun preprocessLines(source: String): List<ScriptLine> {
        val result = ArrayList<ScriptLine>()
        source.lines().forEachIndexed { index, raw ->
            val stripped = stripHashComment(raw)
            if (stripped.isBlank()) return@forEachIndexed
            val indent = countIndent(stripped)
            result.add(ScriptLine(lineNumber = index + 1, indent = indent, text = stripped.trim()))
        }
        return result
    }

    private fun stripHashComment(line: String): String {
        var inSingle = false
        var inDouble = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '\'' && !inDouble) inSingle = !inSingle
            else if (c == '"' && !inSingle) inDouble = !inDouble
            else if (c == '#' && !inSingle && !inDouble) return line.substring(0, i)
        }
        return line
    }

    private fun countIndent(line: String): Int {
        var count = 0
        for (c in line) {
            when (c) {
                ' ' -> count++
                '\t' -> count += 4
                else -> break
            }
        }
        return count
    }

    private fun parseRangeArgs(args: List<String>, env: Map<String, Double>, lineNumber: Int): Triple<Int, Int, Int> {
        if (args.isEmpty() || args.size > 3) {
            throw IllegalArgumentException("Line $lineNumber: range() expects 1 to 3 arguments.")
        }
        val nums = args.map { round(evalExpr(it, env)).toInt() }
        return when (nums.size) {
            1 -> Triple(0, nums[0], 1)
            2 -> Triple(nums[0], nums[1], 1)
            else -> {
                if (nums[2] == 0) throw IllegalArgumentException("Line $lineNumber: range() step cannot be 0.")
                Triple(nums[0], nums[1], nums[2])
            }
        }
    }

    private fun normalizeFnName(raw: String): String {
        val lower = raw.lowercase(Locale.US)
        val leaf = lower.substringAfterLast('.')
        return when {
            leaf == "primitive_cube_add" -> "cube"
            leaf == "primitive_cylinder_add" -> "cylinder"
            leaf == "primitive_uv_sphere_add" -> "uv_sphere"
            leaf == "primitive_ico_sphere_add" -> "ico_sphere"
            leaf == "primitive_cone_add" -> "cone"
            leaf == "primitive_torus_add" -> "torus"
            leaf == "primitive_plane_add" -> "plane"
            leaf == "primitive_wedge_add" -> "wedge"
            else -> leaf
        }
    }

    private data class CallArgs(
        val positional: List<String>,
        val named: Map<String, String>
    )

    private fun parseCallArgs(argsText: String): CallArgs {
        val positional = ArrayList<String>()
        val named = LinkedHashMap<String, String>()
        if (argsText.isBlank()) return CallArgs(positional, named)
        for (part in splitTopLevelArgs(argsText)) {
            val eqIdx = findTopLevelEquals(part)
            if (eqIdx > 0) {
                val key = part.substring(0, eqIdx).trim().lowercase(Locale.US)
                val value = part.substring(eqIdx + 1).trim()
                named[key] = value
            } else if (part.isNotBlank()) {
                positional.add(part.trim())
            }
        }
        return CallArgs(positional, named)
    }

    private fun splitTopLevelArgs(text: String): List<String> {
        val out = ArrayList<String>()
        val current = StringBuilder()
        var parenDepth = 0
        var bracketDepth = 0
        var inSingle = false
        var inDouble = false
        for (c in text) {
            when {
                c == '\'' && !inDouble -> {
                    inSingle = !inSingle
                    current.append(c)
                }
                c == '"' && !inSingle -> {
                    inDouble = !inDouble
                    current.append(c)
                }
                inSingle || inDouble -> current.append(c)
                c == '(' -> {
                    parenDepth++
                    current.append(c)
                }
                c == ')' -> {
                    parenDepth--
                    current.append(c)
                }
                c == '[' -> {
                    bracketDepth++
                    current.append(c)
                }
                c == ']' -> {
                    bracketDepth--
                    current.append(c)
                }
                c == ',' && parenDepth == 0 && bracketDepth == 0 -> {
                    out.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(c)
            }
        }
        if (current.isNotBlank()) out.add(current.toString().trim())
        return out
    }

    private fun findTopLevelEquals(text: String): Int {
        var parenDepth = 0
        var bracketDepth = 0
        var inSingle = false
        var inDouble = false
        for (i in text.indices) {
            val c = text[i]
            when {
                c == '\'' && !inDouble -> inSingle = !inSingle
                c == '"' && !inSingle -> inDouble = !inDouble
                inSingle || inDouble -> Unit
                c == '(' -> parenDepth++
                c == ')' -> parenDepth--
                c == '[' -> bracketDepth++
                c == ']' -> bracketDepth--
                c == '=' && parenDepth == 0 && bracketDepth == 0 -> {
                    val prev = if (i > 0) text[i - 1] else ' '
                    val next = if (i + 1 < text.length) text[i + 1] else ' '
                    if (prev != '=' && prev != '!' && prev != '<' && prev != '>' && next != '=') {
                        return i
                    }
                }
            }
        }
        return -1
    }

    private fun getStringArg(
        args: CallArgs,
        key: String,
        posIndex: Int?,
        stringVars: Map<String, String>,
        env: Map<String, Double>
    ): String? {
        val raw = args.named[key]
            ?: posIndex?.let { args.positional.getOrNull(it) }
            ?: return null
        return resolveString(raw, stringVars, env)
    }

    private fun resolveString(raw: String, stringVars: Map<String, String>, env: Map<String, Double>): String {
        val trimmed = raw.trim()
        if ((trimmed.startsWith("f\"") && trimmed.endsWith("\"")) ||
            (trimmed.startsWith("f'") && trimmed.endsWith("'"))
        ) {
            val inner = trimmed.substring(2, trimmed.length - 1)
            return FSTRING_EXPR_REGEX.replace(inner) { m ->
                val expr = m.groupValues[1].trim()
                stringVars[expr] ?: formatNumber(evalExpr(expr, env))
            }
        }
        if ((trimmed.startsWith("\"") && trimmed.endsWith("\"")) ||
            (trimmed.startsWith("'") && trimmed.endsWith("'"))
        ) {
            return trimmed.substring(1, trimmed.length - 1)
        }
        return stringVars[trimmed] ?: trimmed
    }

    private fun formatPrintArg(raw: String, stringVars: Map<String, String>, env: Map<String, Double>): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("\"") || trimmed.startsWith("'") || trimmed.startsWith("f\"") || trimmed.startsWith("f'")) {
            return resolveString(trimmed, stringVars, env)
        }
        stringVars[trimmed]?.let { return it }
        return runCatching { formatNumber(evalExpr(trimmed, env)) }.getOrElse { trimmed }
    }

    private fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "0"
        val rounded = round(value)
        return if (abs(value - rounded) < 1e-6) rounded.toLong().toString()
        else String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
    }

    private fun getFloatArg(args: CallArgs, primary: String, alias: String?, env: Map<String, Double>, default: Float): Float {
        val raw = args.named[primary] ?: alias?.let { args.named[it] } ?: return default
        val v = evalExpr(raw, env).toFloat()
        return if (v.isFinite()) v else default
    }

    private fun getIntArg(args: CallArgs, primary: String, alias: String?, env: Map<String, Double>, default: Int): Int {
        val raw = args.named[primary] ?: alias?.let { args.named[it] } ?: return default
        val v = evalExpr(raw, env)
        return if (v.isFinite()) round(v).toInt() else default
    }

    private fun getVec3Arg(args: CallArgs, primary: String, alias: String?, env: Map<String, Double>, default: Vec3): Vec3 {
        return getVec3ArgOrNull(args, primary, env)
            ?: alias?.let { getVec3ArgOrNull(args, it, env) }
            ?: default
    }

    private fun getVec3ArgOrNull(args: CallArgs, key: String, env: Map<String, Double>): Vec3? {
        val raw = args.named[key] ?: return null
        return parseVec3Expr(raw, env, Vec3.ZERO)
    }

    private fun getRotationDegArg(args: CallArgs, env: Map<String, Double>): Vec3 {
        args.named["rotation_deg"]?.let { return parseVec3Expr(it, env, Vec3.ZERO) }
        val radRaw = args.named["rotation_euler"] ?: args.named["rotation"] ?: return Vec3.ZERO
        val rad = parseVec3Expr(radRaw, env, Vec3.ZERO)
        return Vec3(rad.x * RAD_TO_DEG, rad.y * RAD_TO_DEG, rad.z * RAD_TO_DEG)
    }

    private fun parseVec3Expr(raw: String, env: Map<String, Double>, default: Vec3): Vec3 {
        var inner = raw.trim()
        val wrapperPrefixes = listOf("Vector(", "Vec3(", "Vector3.new(", "tuple(")
        for (prefix in wrapperPrefixes) {
            if (inner.startsWith(prefix, ignoreCase = true) && inner.endsWith(")")) {
                inner = inner.substring(prefix.length, inner.length - 1).trim()
            }
        }
        if ((inner.startsWith("(") && inner.endsWith(")")) || (inner.startsWith("[") && inner.endsWith("]"))) {
            inner = inner.substring(1, inner.length - 1).trim()
        }
        val parts = splitTopLevelArgs(inner)
        if (parts.size < 3) return default
        val x = evalExpr(parts[0], env).toFloat()
        val y = evalExpr(parts[1], env).toFloat()
        val z = evalExpr(parts[2], env).toFloat()
        return Vec3(
            if (x.isFinite()) x else default.x,
            if (y.isFinite()) y else default.y,
            if (z.isFinite()) z else default.z
        )
    }

    private fun sanitizeScale(scale: Vec3): Vec3 = Vec3(
        if (scale.x.isFinite()) scale.x.coerceIn(0.005f, 100f) else 1f,
        if (scale.y.isFinite()) scale.y.coerceIn(0.005f, 100f) else 1f,
        if (scale.z.isFinite()) scale.z.coerceIn(0.005f, 100f) else 1f
    )

    private fun vecToArgb(v: Vec3): Long {
        val scale = if (v.x <= 1f && v.y <= 1f && v.z <= 1f) 255f else 1f
        val r = (v.x * scale).toInt().coerceIn(0, 255).toLong()
        val g = (v.y * scale).toInt().coerceIn(0, 255).toLong()
        val b = (v.z * scale).toInt().coerceIn(0, 255).toLong()
        return (0xFFL shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun evalExpr(expr: String, env: Map<String, Double>): Double {
        return ExprParser(expr, env).parse()
    }

    private class ExprParser(
        private val input: String,
        private val env: Map<String, Double>
    ) {
        private var pos = 0

        fun parse(): Double {
            val value = parseAddSub()
            skipWhitespace()
            if (pos < input.length) {
                throw IllegalArgumentException("Unexpected token '${input.substring(pos)}' in expression '$input'.")
            }
            return value
        }

        private fun skipWhitespace() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun parseAddSub(): Double {
            var left = parseMulDiv()
            while (true) {
                skipWhitespace()
                if (pos >= input.length) break
                val op = input[pos]
                if (op == '+' || op == '-') {
                    pos++
                    val right = parseMulDiv()
                    left = if (op == '+') left + right else left - right
                } else {
                    break
                }
            }
            return left
        }

        private fun parseMulDiv(): Double {
            var left = parseUnary()
            while (true) {
                skipWhitespace()
                if (pos >= input.length) break
                val op = input[pos]
                if (op == '*' || op == '/' || op == '%') {
                    pos++
                    val right = parseUnary()
                    left = when (op) {
                        '*' -> left * right
                        '/' -> if (abs(right) < 1e-12) 0.0 else left / right
                        else -> if (abs(right) < 1e-12) 0.0 else left % right
                    }
                } else {
                    break
                }
            }
            return left
        }

        private fun parseUnary(): Double {
            skipWhitespace()
            if (pos < input.length && input[pos] == '+') {
                pos++
                return parseUnary()
            }
            if (pos < input.length && input[pos] == '-') {
                pos++
                return -parseUnary()
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Double {
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unexpected end of expression '$input'.")

            if (input[pos] == '(') {
                pos++
                val v = parseAddSub()
                skipWhitespace()
                if (pos >= input.length || input[pos] != ')') {
                    throw IllegalArgumentException("Unclosed '(' in expression '$input'.")
                }
                pos++
                return v
            }

            if (input[pos].isDigit() || input[pos] == '.') {
                val start = pos
                while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
                if (pos < input.length && (input[pos] == 'e' || input[pos] == 'E')) {
                    pos++
                    if (pos < input.length && (input[pos] == '+' || input[pos] == '-')) pos++
                    while (pos < input.length && input[pos].isDigit()) pos++
                }
                if (pos < input.length && (input[pos] == 'f' || input[pos] == 'F')) pos++
                val token = input.substring(start, pos).trimEnd('f', 'F')
                return token.toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number '$token' in expression '$input'.")
            }

            if (input[pos].isLetter() || input[pos] == '_') {
                val start = pos
                while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '_' || input[pos] == '.')) {
                    pos++
                }
                val ident = input.substring(start, pos)
                skipWhitespace()
                if (pos < input.length && input[pos] == '(') {
                    pos++
                    val argValues = ArrayList<Double>()
                    skipWhitespace()
                    if (pos < input.length && input[pos] != ')') {
                        while (true) {
                            argValues.add(parseAddSub())
                            skipWhitespace()
                            if (pos < input.length && input[pos] == ',') {
                                pos++
                            } else {
                                break
                            }
                        }
                    }
                    if (pos >= input.length || input[pos] != ')') {
                        throw IllegalArgumentException("Unclosed function call '$ident('.")
                    }
                    pos++
                    return evalFunction(ident.substringAfterLast('.').lowercase(Locale.US), argValues)
                }

                val key = ident.substringAfterLast('.')
                if (key.equals("pi", ignoreCase = true)) return PI
                if (key.equals("tau", ignoreCase = true)) return PI * 2.0
                return env[ident] ?: env[key]
                    ?: throw IllegalArgumentException("Unknown variable '$ident'.")
            }

            throw IllegalArgumentException("Unexpected character '${input[pos]}' in expression '$input'.")
        }

        private fun evalFunction(name: String, args: List<Double>): Double {
            if (args.isEmpty()) throw IllegalArgumentException("Function '$name' requires arguments.")
            return when (name) {
                "sin" -> sin(args[0])
                "cos" -> cos(args[0])
                "tan" -> tan(args[0])
                "sqrt" -> sqrt(max(0.0, args[0]))
                "abs" -> abs(args[0])
                "floor" -> floor(args[0])
                "ceil" -> ceil(args[0])
                "round" -> round(args[0])
                "radians", "rad" -> args[0] * PI / 180.0
                "degrees", "deg" -> args[0] * 180.0 / PI
                "min" -> args.minOrNull() ?: 0.0
                "max" -> args.maxOrNull() ?: 0.0
                else -> throw IllegalArgumentException("Unsupported math function '$name'.")
            }
        }
    }

    private class GeometryAccumulator {
        private val verts = ArrayList<Float>()
        private val uvs = ArrayList<Float>()
        private val inds = ArrayList<Int>()

        fun addVertex(x: Float, y: Float, z: Float, u: Float = 0f, v: Float = 0f): Int {
            val idx = verts.size / 3
            verts.add(x)
            verts.add(y)
            verts.add(z)
            uvs.add(u)
            uvs.add(v)
            return idx
        }

        fun addTri(a: Int, b: Int, c: Int) {
            inds.add(a)
            inds.add(b)
            inds.add(c)
        }

        fun addQuad(a: Int, b: Int, c: Int, d: Int) {
            addTri(a, b, c)
            addTri(a, c, d)
        }

        fun build(): MeshData {
            val vArr = verts.toFloatArray()
            val nArr = FloatArray(vArr.size)
            val uvArr = uvs.toFloatArray()
            val iArr = inds.toIntArray()
            return MeshData(
                vertices = vArr,
                normals = nArr,
                uvs = uvArr,
                indices = iArr
            ).recomputeNormals()
        }
    }

    private fun buildBox(hx: Float, hy: Float, hz: Float): MeshData {
        val g = GeometryAccumulator()
        fun addFace(
            ax: Float, ay: Float, az: Float,
            bx: Float, by: Float, bz: Float,
            cx: Float, cy: Float, cz: Float,
            dx: Float, dy: Float, dz: Float
        ) {
            val v0 = g.addVertex(ax, ay, az, 0f, 0f)
            val v1 = g.addVertex(bx, by, bz, 1f, 0f)
            val v2 = g.addVertex(cx, cy, cz, 1f, 1f)
            val v3 = g.addVertex(dx, dy, dz, 0f, 1f)
            g.addQuad(v0, v1, v2, v3)
        }
        addFace(-hx, -hy, hz, hx, -hy, hz, hx, hy, hz, -hx, hy, hz)
        addFace(hx, -hy, -hz, -hx, -hy, -hz, -hx, hy, -hz, hx, hy, -hz)
        addFace(-hx, -hy, -hz, -hx, -hy, hz, -hx, hy, hz, -hx, hy, -hz)
        addFace(hx, -hy, hz, hx, -hy, -hz, hx, hy, -hz, hx, hy, hz)
        addFace(-hx, hy, hz, hx, hy, hz, hx, hy, -hz, -hx, hy, -hz)
        addFace(-hx, -hy, -hz, hx, -hy, -hz, hx, -hy, hz, -hx, -hy, hz)
        return g.build()
    }

    private fun buildBeveledBox(hx: Float, hy: Float, hz: Float, bevel: Float): MeshData {
        val b = bevel.coerceIn(0.001f, min(hx, min(hy, hz)) * 0.45f)
        val ix = (hx - b).coerceAtLeast(0.001f)
        val iy = (hy - b).coerceAtLeast(0.001f)
        val iz = (hz - b).coerceAtLeast(0.001f)
        val g = GeometryAccumulator()

        fun ringAt(z: Float, w: Float, h: Float, innerW: Float, innerH: Float): IntArray = intArrayOf(
            g.addVertex(-innerW, h, z, 0.25f, 1f),
            g.addVertex(innerW, h, z, 0.75f, 1f),
            g.addVertex(w, innerH, z, 1f, 0.75f),
            g.addVertex(w, -innerH, z, 1f, 0.25f),
            g.addVertex(innerW, -h, z, 0.75f, 0f),
            g.addVertex(-innerW, -h, z, 0.25f, 0f),
            g.addVertex(-w, -innerH, z, 0f, 0.25f),
            g.addVertex(-w, innerH, z, 0f, 0.75f)
        )

        val r0 = ringAt(-hz, ix, iy, (ix - b * 0.35f).coerceAtLeast(0.001f), (iy - b * 0.35f).coerceAtLeast(0.001f))
        val r1 = ringAt(-iz, hx, hy, ix, iy)
        val r2 = ringAt(iz, hx, hy, ix, iy)
        val r3 = ringAt(hz, ix, iy, (ix - b * 0.35f).coerceAtLeast(0.001f), (iy - b * 0.35f).coerceAtLeast(0.001f))

        fun stitch(a: IntArray, bRing: IntArray) {
            for (i in 0 until 8) {
                val n = (i + 1) % 8
                g.addQuad(a[i], a[n], bRing[n], bRing[i])
            }
        }
        stitch(r0, r1)
        stitch(r1, r2)
        stitch(r2, r3)

        val cBack = g.addVertex(0f, 0f, -hz, 0.5f, 0.5f)
        val cFront = g.addVertex(0f, 0f, hz, 0.5f, 0.5f)
        for (i in 0 until 8) {
            val n = (i + 1) % 8
            g.addTri(cBack, r0[n], r0[i])
            g.addTri(cFront, r3[i], r3[n])
        }
        return g.build()
    }

    private fun buildCylinder(rBottom: Float, rTop: Float, height: Float, segments: Int): MeshData {
        val g = GeometryAccumulator()
        val halfH = height * 0.5f
        val botRing = IntArray(segments)
        val topRing = IntArray(segments)

        for (i in 0 until segments) {
            val u = i.toFloat() / segments
            val theta = (2.0 * PI * u).toFloat()
            val c = cos(theta)
            val s = sin(theta)
            botRing[i] = g.addVertex(c * rBottom, -halfH, s * rBottom, u, 0f)
            topRing[i] = g.addVertex(c * rTop, halfH, s * rTop, u, 1f)
        }

        for (i in 0 until segments) {
            val next = (i + 1) % segments
            if (rTop > 1e-4f) {
                g.addQuad(botRing[i], topRing[i], topRing[next], botRing[next])
            } else {
                g.addTri(botRing[i], topRing[i], botRing[next])
            }
        }

        if (rBottom > 1e-4f) {
            val cBot = g.addVertex(0f, -halfH, 0f, 0.5f, 0.5f)
            for (i in 0 until segments) {
                val next = (i + 1) % segments
                g.addTri(cBot, botRing[i], botRing[next])
            }
        }

        if (rTop > 1e-4f) {
            val cTop = g.addVertex(0f, halfH, 0f, 0.5f, 0.5f)
            for (i in 0 until segments) {
                val next = (i + 1) % segments
                g.addTri(cTop, topRing[next], topRing[i])
            }
        }

        return g.build()
    }

    private fun buildUvSphere(radius: Float, segments: Int, rings: Int): MeshData {
        val g = GeometryAccumulator()
        val cols = segments + 1
        for (r in 0..rings) {
            val v = r.toFloat() / rings
            val phi = (PI * v).toFloat()
            val sinPhi = sin(phi)
            val cosPhi = cos(phi)
            for (s in 0..segments) {
                val u = s.toFloat() / segments
                val theta = (2.0 * PI * u).toFloat()
                val x = radius * sinPhi * cos(theta)
                val y = radius * cosPhi
                val z = radius * sinPhi * sin(theta)
                g.addVertex(x, y, z, u, v)
            }
        }
        for (r in 0 until rings) {
            for (s in 0 until segments) {
                val a = r * cols + s
                val b = (r + 1) * cols + s
                val c = (r + 1) * cols + (s + 1)
                val d = r * cols + (s + 1)
                if (r > 0) g.addTri(a, b, d)
                if (r < rings - 1) g.addTri(b, c, d)
            }
        }
        return g.build()
    }

    private fun buildTorus(majorR: Float, minorR: Float, majorSegs: Int, minorSegs: Int): MeshData {
        val g = GeometryAccumulator()
        val ringStride = minorSegs + 1
        for (i in 0..majorSegs) {
            val u = i.toFloat() / majorSegs
            val theta = (2.0 * PI * u).toFloat()
            val cosT = cos(theta)
            val sinT = sin(theta)
            for (j in 0..minorSegs) {
                val v = j.toFloat() / minorSegs
                val phi = (2.0 * PI * v).toFloat()
                val cosP = cos(phi)
                val sinP = sin(phi)
                val radial = majorR + minorR * cosP
                val x = radial * cosT
                val y = minorR * sinP
                val z = radial * sinT
                g.addVertex(x, y, z, u, v)
            }
        }
        for (i in 0 until majorSegs) {
            for (j in 0 until minorSegs) {
                val a = i * ringStride + j
                val b = (i + 1) * ringStride + j
                val c = (i + 1) * ringStride + (j + 1)
                val d = i * ringStride + (j + 1)
                g.addQuad(a, b, c, d)
            }
        }
        return g.build()
    }

    private fun buildPlane(halfSize: Float): MeshData {
        val g = GeometryAccumulator()
        val v0 = g.addVertex(-halfSize, 0f, halfSize, 0f, 0f)
        val v1 = g.addVertex(halfSize, 0f, halfSize, 1f, 0f)
        val v2 = g.addVertex(halfSize, 0f, -halfSize, 1f, 1f)
        val v3 = g.addVertex(-halfSize, 0f, -halfSize, 0f, 1f)
        g.addQuad(v0, v1, v2, v3)
        return g.build()
    }

    private fun buildWedge(hx: Float, hy: Float, hz: Float): MeshData {
        val g = GeometryAccumulator()
        val b0 = g.addVertex(-hx, -hy, hz, 0f, 0f)
        val b1 = g.addVertex(hx, -hy, hz, 1f, 0f)
        val b2 = g.addVertex(hx, -hy, -hz, 1f, 1f)
        val b3 = g.addVertex(-hx, -hy, -hz, 0f, 1f)
        val t0 = g.addVertex(-hx, hy, -hz, 0f, 1f)
        val t1 = g.addVertex(hx, hy, -hz, 1f, 1f)

        g.addQuad(b3, b2, b1, b0)
        g.addQuad(b2, b3, t0, t1)
        g.addQuad(b0, b1, t1, t0)
        g.addTri(b0, t0, b3)
        g.addTri(b1, b2, t1)
        return g.build()
    }

    private fun subdivideMidpoint(mesh: MeshData): MeshData {
        val outVerts = mesh.vertices.toMutableList()
        val outUvs = mesh.uvs.toMutableList()
        val outInds = ArrayList<Int>(mesh.indices.size * 4)
        val midpointCache = HashMap<Long, Int>()

        fun midpoint(a: Int, b: Int): Int {
            val lo = min(a, b).toLong()
            val hi = max(a, b).toLong()
            val key = (lo shl 32) or hi
            midpointCache[key]?.let { return it }

            val idx = outVerts.size / 3
            val pa = a * 3
            val pb = b * 3
            outVerts.add((outVerts[pa] + outVerts[pb]) * 0.5f)
            outVerts.add((outVerts[pa + 1] + outVerts[pb + 1]) * 0.5f)
            outVerts.add((outVerts[pa + 2] + outVerts[pb + 2]) * 0.5f)

            val ua = a * 2
            val ub = b * 2
            if (ua + 1 < outUvs.size && ub + 1 < outUvs.size) {
                outUvs.add((outUvs[ua] + outUvs[ub]) * 0.5f)
                outUvs.add((outUvs[ua + 1] + outUvs[ub + 1]) * 0.5f)
            } else {
                outUvs.add(0f)
                outUvs.add(0f)
            }
            midpointCache[key] = idx
            return idx
        }

        val triCount = mesh.triangleCount
        for (f in 0 until triCount) {
            val i0 = mesh.indices[f * 3]
            val i1 = mesh.indices[f * 3 + 1]
            val i2 = mesh.indices[f * 3 + 2]
            val m01 = midpoint(i0, i1)
            val m12 = midpoint(i1, i2)
            val m20 = midpoint(i2, i0)

            outInds.add(i0); outInds.add(m01); outInds.add(m20)
            outInds.add(m01); outInds.add(i1); outInds.add(m12)
            outInds.add(m20); outInds.add(m12); outInds.add(i2)
            outInds.add(m01); outInds.add(m12); outInds.add(m20)
        }

        val vArr = outVerts.toFloatArray()
        return MeshData(
            vertices = vArr,
            normals = FloatArray(vArr.size),
            uvs = outUvs.toFloatArray(),
            indices = outInds.toIntArray()
        ).recomputeNormals()
    }

    private fun mirrorMesh(mesh: MeshData, axis: String): MeshData {
        val sx = if (axis == "X") -1f else 1f
        val sy = if (axis == "Y") -1f else 1f
        val sz = if (axis == "Z") -1f else 1f

        val baseCount = mesh.vertexCount
        val outVerts = FloatArray(mesh.vertices.size * 2)
        mesh.vertices.copyInto(outVerts, 0)
        for (i in 0 until baseCount) {
            val src = i * 3
            val dst = (baseCount + i) * 3
            outVerts[dst] = mesh.vertices[src] * sx
            outVerts[dst + 1] = mesh.vertices[src + 1] * sy
            outVerts[dst + 2] = mesh.vertices[src + 2] * sz
        }

        val outUvs = FloatArray(mesh.uvs.size * 2)
        mesh.uvs.copyInto(outUvs, 0)
        mesh.uvs.copyInto(outUvs, mesh.uvs.size)

        val outInds = IntArray(mesh.indices.size * 2)
        mesh.indices.copyInto(outInds, 0)
        val triCount = mesh.triangleCount
        for (f in 0 until triCount) {
            val src = f * 3
            val dst = mesh.indices.size + src
            outInds[dst] = baseCount + mesh.indices[src]
            outInds[dst + 1] = baseCount + mesh.indices[src + 2]
            outInds[dst + 2] = baseCount + mesh.indices[src + 1]
        }

        return MeshData(
            vertices = outVerts,
            normals = FloatArray(outVerts.size),
            uvs = outUvs,
            indices = outInds
        ).recomputeNormals()
    }

    private fun mergeEntriesIntoSingleMesh(entries: List<MutableEntry>): MeshData {
        val totalVertFloats = entries.sumOf { it.mesh.vertices.size }
        val totalUvFloats = entries.sumOf { it.mesh.uvs.size }
        val totalIndices = entries.sumOf { it.mesh.indices.size }

        val outVerts = FloatArray(totalVertFloats)
        val outUvs = FloatArray(totalUvFloats)
        val outInds = IntArray(totalIndices)

        var vOffset = 0
        var uvOffset = 0
        var iOffset = 0
        var vertBase = 0

        for (entry in entries) {
            val rx = Math.toRadians(entry.rotationDeg.x.toDouble()).toFloat()
            val ry = Math.toRadians(entry.rotationDeg.y.toDouble()).toFloat()
            val rz = Math.toRadians(entry.rotationDeg.z.toDouble()).toFloat()
            val cx = cos(rx); val sx = sin(rx)
            val cy = cos(ry); val sy = sin(ry)
            val cz = cos(rz); val sz = sin(rz)

            val m = entry.mesh
            val vCount = m.vertexCount
            for (i in 0 until vCount) {
                val src = i * 3
                var x = m.vertices[src] * entry.scale.x
                var y = m.vertices[src + 1] * entry.scale.y
                var z = m.vertices[src + 2] * entry.scale.z

                val y1 = y * cx - z * sx
                val z1 = y * sx + z * cx
                y = y1; z = z1

                val x2 = x * cy + z * sy
                val z2 = -x * sy + z * cy
                x = x2; z = z2

                val x3 = x * cz - y * sz
                val y3 = x * sz + y * cz
                x = x3; y = y3

                outVerts[vOffset++] = x + entry.position.x
                outVerts[vOffset++] = y + entry.position.y
                outVerts[vOffset++] = z + entry.position.z
            }

            m.uvs.copyInto(outUvs, uvOffset)
            uvOffset += m.uvs.size

            for (idx in m.indices) {
                outInds[iOffset++] = vertBase + idx
            }
            vertBase += vCount
        }

        return MeshData(
            vertices = outVerts,
            normals = FloatArray(outVerts.size),
            uvs = outUvs,
            indices = outInds
        ).recomputeNormals()
    }

    private val FOR_RANGE_REGEX = Regex("""^for\s+([A-Za-z_][A-Za-z0-9_]*)\s+in\s+range\s*\((.+)\)\s*:$""")
    private val ACTIVE_BIND_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*=\s*bpy\.context\.(?:active_object|object)$""")
    private val ACTIVE_PROP_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_.]*)\.(name|location|position|scale|rotation_euler|rotation_deg|rotation)\s*=\s*(.+)$""")
    private val CALL_REGEX = Regex("""^(?:([A-Za-z_][A-Za-z0-9_]*)\s*=\s*)?([A-Za-z_][A-Za-z0-9_.]*)\s*\((.*)\)$""")
    private val ASSIGN_REGEX = Regex("""^([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.+)$""")
    private val FSTRING_EXPR_REGEX = Regex("""\{([^}]+)\}""")
}
