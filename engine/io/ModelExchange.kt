// ─────────────────────────────────────────────────────────────────────────────
// Add inside ModelExchange object, after exportRbxmx()
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Exports [scene] as a Roblox `.rbxm` XML Model with proper MeshPart geometry
 * encoded as inline base64 Roblox-format mesh data (version 1.00).
 *
 * This produces a single file that can be directly imported into Roblox Studio
 * via "Insert From File" or dragged into the Explorer panel.
 *
 * Key differences from exportRbxmx():
 *  - Uses <Item class="MeshPart"> instead of <Item class="Part">
 *  - Encodes mesh geometry as a Roblox binary mesh blob (v1.00/v2.00 header)
 *    embedded inside a <BinaryString name="MeshData"> tag.
 *  - Outputs a `.rbxm` extension (single-model, not a full `.rbxmx` place).
 */
fun exportRbxm(scene: StudioScene, outFile: File): File {
    ensureParentDir(outFile)
    val worldMatrices = computeAllWorldMatrices(scene)
    var referentCounter = 1
    fun nextRef(): String = "RBXM${referentCounter++}"

    val sb = StringBuilder(16384)
    sb.append("<roblox xmlns:xmime=\"http://www.w3.org/2005/05/xmlmime\" ")
        .append("xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\" ")
        .append("xsi:noNamespaceSchemaLocation=\"http://www.roblox.com/roblox.xsd\" version=\"4\">\n")
    sb.append("  <External>null</External>\n")
    sb.append("  <External>nil</External>\n")
    sb.append("  <Item class=\"Model\" referent=\"").append(nextRef()).append("\">\n")
    sb.append("    <Properties>\n")
    sb.append("      <string name=\"Name\">").append(xmlEscape(scene.metadata.name)).append("</string>\n")
    sb.append("    </Properties>\n")

    for (node in scene.nodes) {
        if (!node.visible) continue
        val world = worldMatrices[node.id] ?: Mat4.identity()

        when (node.type) {
            NodeType.MESH -> {
                val mesh = node.mesh ?: continue
                val aabb = mesh.computeAABB()
                val localCenter = aabb.center
                val worldCenter = world.transformPoint(localCenter)
                val rotOnly = extractNormalizedRotation3x3(world)

                val sx = abs(node.transform.scale.x).coerceAtLeast(0.05f)
                val sy = abs(node.transform.scale.y).coerceAtLeast(0.05f)
                val sz = abs(node.transform.scale.z).coerceAtLeast(0.05f)
                val sizeX = (aabb.size.x * sx).coerceAtLeast(0.05f)
                val sizeY = (aabb.size.y * sy).coerceAtLeast(0.05f)
                val sizeZ = (aabb.size.z * sz).coerceAtLeast(0.05f)

                val r = node.material.baseColor.getOrElse(0) { 0.78f }.coerceIn(0f, 1f)
                val g = node.material.baseColor.getOrElse(1) { 0.80f }.coerceIn(0f, 1f)
                val b = node.material.baseColor.getOrElse(2) { 0.84f }.coerceIn(0f, 1f)
                val transparency = (1f - node.material.opacity).coerceIn(0f, 1f)
                val colorUint8 = (0xFF shl 24) or
                        ((r * 255f).roundToInt() shl 16) or
                        ((g * 255f).roundToInt() shl 8) or
                        (b * 255f).roundToInt()

                // Encode mesh as Roblox binary mesh blob v2.00
                val meshBase64 = encodeRobloxMeshV2(mesh)

                sb.append("    <Item class=\"MeshPart\" referent=\"").append(nextRef()).append("\">\n")
                sb.append("      <Properties>\n")
                sb.append("        <string name=\"Name\">").append(xmlEscape(node.name)).append("</string>\n")
                sb.append("        <bool name=\"Anchored\">true</bool>\n")
                sb.append("        <bool name=\"CanCollide\">true</bool>\n")
                sb.append("        <Color3uint8 name=\"Color3uint8\">").append(colorUint8.toUInt()).append("</Color3uint8>\n")
                sb.append("        <float name=\"Transparency\">").append(fmt(transparency)).append("</float>\n")
                sb.append("        <token name=\"Material\">").append(mapMaterialToRobloxEnum(node.material)).append("</token>\n")
                sb.append("        <Vector3 name=\"size\">\n")
                sb.append("          <X>").append(fmt(sizeX)).append("</X>\n")
                sb.append("          <Y>").append(fmt(sizeY)).append("</Y>\n")
                sb.append("          <Z>").append(fmt(sizeZ)).append("</Z>\n")
                sb.append("        </Vector3>\n")
                appendRbxCFrame(sb, "        ", "CFrame", worldCenter, rotOnly)
                sb.append("        <BinaryString name=\"MeshData\">").append(meshBase64).append("</BinaryString>\n")
                sb.append("        <int name=\"LODLevel\">0</int>\n")
                sb.append("        <bool name=\"DoubleSided\">").append(node.material.doubleSided).append("</bool>\n")
                sb.append("      </Properties>\n")
                sb.append("    </Item>\n")
            }

            NodeType.LIGHT -> {
                // Reuse the same light export logic from exportRbxmx
                val light = node.light ?: continue
                val pos = world.transformPoint(Vec3.ZERO)
                val rotOnly = extractNormalizedRotation3x3(world)
                val lightClass = when (light.kind) {
                    LightKind.SPOT -> "SpotLight"
                    else -> "PointLight"
                }
                val lr = light.color.getOrElse(0) { 1f }.coerceIn(0f, 1f)
                val lg = light.color.getOrElse(1) { 1f }.coerceIn(0f, 1f)
                val lb = light.color.getOrElse(2) { 1f }.coerceIn(0f, 1f)

                sb.append("    <Item class=\"Part\" referent=\"").append(nextRef()).append("\">\n")
                sb.append("      <Properties>\n")
                sb.append("        <string name=\"Name\">").append(xmlEscape("${node.name}_Anchor")).append("</string>\n")
                sb.append("        <bool name=\"Anchored\">true</bool>\n")
                sb.append("        <bool name=\"CanCollide\">false</bool>\n")
                sb.append("        <float name=\"Transparency\">1</float>\n")
                sb.append("        <Vector3 name=\"size\"><X>0.2</X><Y>0.2</Y><Z>0.2</Z></Vector3>\n")
                appendRbxCFrame(sb, "        ", "CFrame", pos, rotOnly)
                sb.append("      </Properties>\n")
                sb.append("      <Item class=\"").append(lightClass).append("\" referent=\"").append(nextRef()).append("\">\n")
                sb.append("        <Properties>\n")
                sb.append("          <string name=\"Name\">").append(xmlEscape(node.name)).append("</string>\n")
                sb.append("          <float name=\"Brightness\">").append(fmt(light.intensity)).append("</float>\n")
                sb.append("          <float name=\"Range\">").append(fmt(light.range.coerceIn(1f, 60f))).append("</float>\n")
                sb.append("          <bool name=\"Shadows\">").append(light.castShadows).append("</bool>\n")
                sb.append("          <Color3 name=\"Color\"><R>").append(fmt(lr))
                    .append("</R><G>").append(fmt(lg))
                    .append("</G><B>").append(fmt(lb)).append("</B></Color3>\n")
                if (light.kind == LightKind.SPOT) {
                    sb.append("          <float name=\"Angle\">")
                        .append(fmt(light.spotOuterAngleDeg.coerceIn(1f, 180f)))
                        .append("</float>\n")
                }
                sb.append("        </Properties>\n")
                sb.append("      </Item>\n")
                sb.append("    </Item>\n")
            }

            else -> Unit
        }
    }

    // Export KeyframeSequence clips (identical to exportRbxmx)
    for (clip in scene.clips) {
        appendRbxKeyframeSequence(sb, scene, clip, ::nextRef)
    }

    sb.append("  </Item>\n")
    sb.append("</roblox>\n")

    outFile.writeText(sb.toString(), Charsets.UTF_8)
    return outFile
}

/**
 * Encodes [mesh] as a Roblox binary mesh version 2.00 blob and returns
 * the result as a Base64 string suitable for embedding in a BinaryString XML tag.
 *
 * Roblox v2.00 mesh binary layout:
 *   [12 bytes]  ASCII header  "version 2.00\n"
 *   [4  bytes]  sizeof(vertex) = 32
 *   [4  bytes]  sizeof(face)   = 12
 *   [4  bytes]  numVertices
 *   [4  bytes]  numFaces
 *   per vertex: pos(12) + normal(12) + uv(8) = 32 bytes  (little-endian floats)
 *   per face:   i0(4) + i1(4) + i2(4) = 12 bytes         (little-endian uint32)
 */
private fun encodeRobloxMeshV2(mesh: MeshData): String {
    val vCount = mesh.vertexCount
    val fCount = mesh.triangleCount
    // Header: "version 2.00\n"
    val header = "version 2.00\n".toByteArray(Charsets.US_ASCII)
    val totalBytes = header.size + 4 + 4 + 4 + 4 + vCount * 32 + fCount * 12
    val buf = ByteBuffer.allocate(totalBytes).order(ByteOrder.LITTLE_ENDIAN)
    buf.put(header)
    buf.putInt(32)      // sizeof vertex
    buf.putInt(12)      // sizeof face
    buf.putInt(vCount)
    buf.putInt(fCount)

    for (v in 0 until vCount) {
        val p = v * 3
        // position (Roblox coord system: X right, Y up, -Z forward — matches Unity/glTF)
        buf.putFloat(if (p     < mesh.vertices.size) mesh.vertices[p]     else 0f)
        buf.putFloat(if (p + 1 < mesh.vertices.size) mesh.vertices[p + 1] else 0f)
        buf.putFloat(if (p + 2 < mesh.vertices.size) mesh.vertices[p + 2] else 0f)
        // normal
        buf.putFloat(if (p     < mesh.normals.size) mesh.normals[p]     else 0f)
        buf.putFloat(if (p + 1 < mesh.normals.size) mesh.normals[p + 1] else 1f)
        buf.putFloat(if (p + 2 < mesh.normals.size) mesh.normals[p + 2] else 0f)
        // uv  (Roblox V is flipped: rbxV = 1 - v)
        val u = v * 2
        buf.putFloat(if (u     < mesh.uvs.size) mesh.uvs[u]     else 0f)
        buf.putFloat(if (u + 1 < mesh.uvs.size) 1f - mesh.uvs[u + 1] else 0f)
    }

    var t = 0
    while (t + 2 < mesh.indices.size) {
        buf.putInt(mesh.indices[t])
        buf.putInt(mesh.indices[t + 1])
        buf.putInt(mesh.indices[t + 2])
        t += 3
    }

    return android.util.Base64.encodeToString(buf.array(), android.util.Base64.NO_WRAP)
}
