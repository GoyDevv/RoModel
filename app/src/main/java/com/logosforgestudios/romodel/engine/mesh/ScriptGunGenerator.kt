package com.logosforgestudios.romodel.engine.mesh

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedural 3D gun & hard-surface mesh generator for RoModel.
 * Produces real vertex/triangle arrays for multi-part firearm assemblies
 * (receiver, rail, handguard, tapered barrel, suppressor/brake, pistol grip,
 * stock, curved/drum/tube magazine, and optic) so mobile users can build
 * non-blocky weapons from code without desktop Blender.
 */
object ScriptGunGenerator {

    data class GeneratedMesh(
        val name: String,
        val vertices: FloatArray, // x, y, z per vertex
        val indices: IntArray,    // triangle winding indices
        val colorHex: Long
    )

    data class GunSpec(
        val name: String,
        val category: String = "AssaultRifle",
        val caliber: String = "5.56x45mm NATO",
        val fireMode: String = "Auto",
        val shootRate: Int = 800,
        val damageMin: Int = 28,
        val damageMax: Int = 36,
        val penetration: Int = 45,
        val bulletSpeed: Int = 920,
        val magSize: Int = 30,
        val recoilPower: Float = 1.2f,
        val aimZoom: Float = 1.6f,
        val suppressed: Boolean = false,
        val recLength: Float = 0.28f,
        val hgLength: Float = 0.24f,
        val brlLength: Float = 0.10f,
        val brlRadius: Float = 0.011f,
        val stockLength: Float = 0.28f,
        val magLength: Float = 0.22f,
        val magCurveDeg: Float = 12f,
        val gripZ: Float? = null,
        val magZ: Float? = null,
        val drumMag: Boolean = false,
        val tubeMag: Boolean = false,
        val opticType: String = "Holo", // "None", "Holo", "Micro", "Scope"
        val recColor: Long = 0xFF24272C,
        val hgColor: Long = 0xFF7A6A54,
        val magColor: Long = 0xFF202226
    )

    data class GenerationResult(
        val gunName: String,
        val partCount: Int,
        val vertexCount: Int,
        val triangleCount: Int,
        val meshes: List<GeneratedMesh>,
        val acsSettingsSource: String
    )

    private class MeshBuilder(val name: String, val colorHex: Long) {
        private val verts = ArrayList<Float>()
        private val tris = ArrayList<Int>()

        fun addVertex(x: Float, y: Float, z: Float): Int {
            val idx = verts.size / 3
            verts.add(x)
            verts.add(y)
            verts.add(z)
            return idx
        }

        fun addTriangle(a: Int, b: Int, c: Int) {
            tris.add(a)
            tris.add(b)
            tris.add(c)
        }

        fun addQuad(a: Int, b: Int, c: Int, d: Int) {
            addTriangle(a, b, c)
            addTriangle(a, c, d)
        }

        /**
         * Builds a lathed cylinder along the Z axis from zStart to zEnd with
         * optional front/rear radius taper and chamfered end caps.
         */
        fun addLatheTube(
            cx: Float,
            cy: Float,
            zStart: Float,
            zEnd: Float,
            rStart: Float,
            rEnd: Float,
            segments: Int = 24
        ) {
            val segs = segments.coerceAtLeast(8)
            val startRing = IntArray(segs)
            val endRing = IntArray(segs)

            for (i in 0 until segs) {
                val theta = (2.0 * PI * i / segs).toFloat()
                val cosT = cos(theta)
                val sinT = sin(theta)
                startRing[i] = addVertex(cx + cosT * rStart, cy + sinT * rStart, zStart)
                endRing[i] = addVertex(cx + cosT * rEnd, cy + sinT * rEnd, zEnd)
            }

            for (i in 0 until segs) {
                val next = (i + 1) % segs
                addQuad(startRing[i], endRing[i], endRing[next], startRing[next])
            }

            val startCenter = addVertex(cx, cy, zStart)
            val endCenter = addVertex(cx, cy, zEnd)
            for (i in 0 until segs) {
                val next = (i + 1) % segs
                addTriangle(startCenter, startRing[next], startRing[i])
                addTriangle(endCenter, endRing[i], endRing[next])
            }
        }

        /**
         * Builds a beveled/chamfered prism along Z between zMin and zMax.
         */
        fun addBeveledPrism(
            cx: Float,
            cy: Float,
            zMin: Float,
            zMax: Float,
            halfW: Float,
            halfH: Float,
            bevel: Float = 0.004f
        ) {
            val b = bevel.coerceAtMost(minOf(halfW, halfH) * 0.45f)
            val wIn = (halfW - b).coerceAtLeast(0.001f)
            val hIn = (halfH - b).coerceAtLeast(0.001f)

            // 8-point octagonal cross section at zMin and zMax
            val ptsMin = arrayOf(
                addVertex(cx - wIn, cy + halfH, zMin),
                addVertex(cx + wIn, cy + halfH, zMin),
                addVertex(cx + halfW, cy + hIn, zMin),
                addVertex(cx + halfW, cy - hIn, zMin),
                addVertex(cx + wIn, cy - halfH, zMin),
                addVertex(cx - wIn, cy - halfH, zMin),
                addVertex(cx - halfW, cy - hIn, zMin),
                addVertex(cx - halfW, cy + hIn, zMin)
            )
            val ptsMax = arrayOf(
                addVertex(cx - wIn, cy + halfH, zMax),
                addVertex(cx + wIn, cy + halfH, zMax),
                addVertex(cx + halfW, cy + hIn, zMax),
                addVertex(cx + halfW, cy - hIn, zMax),
                addVertex(cx + wIn, cy - halfH, zMax),
                addVertex(cx - wIn, cy - halfH, zMax),
                addVertex(cx - halfW, cy - hIn, zMax),
                addVertex(cx - halfW, cy + hIn, zMax)
            )

            for (i in 0 until 8) {
                val next = (i + 1) % 8
                addQuad(ptsMin[i], ptsMin[next], ptsMax[next], ptsMax[i])
            }

            val cMin = addVertex(cx, cy, zMin)
            val cMax = addVertex(cx, cy, zMax)
            for (i in 0 until 8) {
                val next = (i + 1) % 8
                addTriangle(cMin, ptsMin[next], ptsMin[i])
                addTriangle(cMax, ptsMax[i], ptsMax[next])
            }
        }

        fun build(): GeneratedMesh {
            return GeneratedMesh(
                name = name,
                vertices = verts.toFloatArray(),
                indices = tris.toIntArray(),
                colorHex = colorHex
            )
        }
    }

    fun defaultArsenal(): List<GunSpec> = listOf(
        GunSpec("MK18_MOD1_SOPMOD", "AssaultRifle", "5.56x45mm NATO", "Auto", 820, 28, 36, 45, 920, 30, 1.15f, 1.5f, true, 0.28f, 0.24f, 0.08f, 0.011f, 0.28f, 0.22f, 11f, opticType = "Holo", recColor = 0xFF26292E, hgColor = 0xFF7B6B54, magColor = 0xFF6B5D48),
        GunSpec("AK105_ZENITCO_ALPHA", "AssaultRifle", "5.45x39mm", "Auto", 650, 32, 41, 52, 880, 30, 1.45f, 1.5f, false, 0.31f, 0.22f, 0.11f, 0.012f, 0.29f, 0.25f, 20f, opticType = "Holo", recColor = 0xFF212428, hgColor = 0xFF2E3238, magColor = 0xFF733623),
        GunSpec("SIG_MCX_SPEAR_LT", "AssaultRifle", "6.8x51mm Fury", "Auto", 760, 35, 44, 62, 960, 25, 1.35f, 2.5f, true, 0.30f, 0.28f, 0.09f, 0.012f, 0.28f, 0.22f, 9f, opticType = "Scope", recColor = 0xFF8A785E, hgColor = 0xFF75654F, magColor = 0xFF75654F),
        GunSpec("HK416A5_CAG_DRUM", "AssaultRifle", "5.56x45mm NATO", "Auto", 850, 29, 37, 48, 930, 60, 1.12f, 1.5f, true, 0.29f, 0.25f, 0.09f, 0.011f, 0.28f, 0.20f, 8f, drumMag = true, opticType = "Holo", recColor = 0xFF6E6657, hgColor = 0xFF5E574A, magColor = 0xFF1F2124),
        GunSpec("HK_MP5SD6", "SMG", "9x19mm Parabellum", "Auto", 800, 22, 29, 24, 420, 30, 0.75f, 1.3f, true, 0.25f, 0.16f, 0.03f, 0.010f, 0.24f, 0.21f, 15f, opticType = "Micro", recColor = 0xFF202226, hgColor = 0xFF25282C, magColor = 0xFF202226),
        GunSpec("KRISS_VECTOR_45", "SMG", ".45 ACP", "Auto", 1150, 24, 32, 22, 380, 25, 0.85f, 1.3f, false, 0.24f, 0.11f, 0.06f, 0.011f, 0.23f, 0.24f, -12f, opticType = "Holo", recColor = 0xFFD2D5DA, hgColor = 0xFF22252A, magColor = 0xFF22252A),
        GunSpec("HK_MP7A2_PDW", "SMG", "4.6x30mm HK", "Auto", 950, 21, 28, 44, 735, 40, 0.80f, 1.4f, true, 0.22f, 0.09f, 0.05f, 0.009f, 0.21f, 0.22f, 5f, gripZ = 0.02f, magZ = 0.02f, opticType = "Micro", recColor = 0xFF2B2E32, hgColor = 0xFF202226, magColor = 0xFF202226),
        GunSpec("FN_SCAR_H_MK17", "BattleRifle", "7.62x51mm NATO", "Auto", 600, 42, 52, 68, 850, 20, 1.75f, 3.0f, false, 0.33f, 0.26f, 0.14f, 0.013f, 0.30f, 0.19f, 3f, opticType = "Scope", recColor = 0xFFA08A64, hgColor = 0xFF857252, magColor = 0xFF857252),
        GunSpec("KAC_SR25_ECC_DMR", "DMR", "7.62x51mm NATO", "Semi", 380, 48, 58, 74, 910, 20, 1.65f, 5.0f, true, 0.32f, 0.34f, 0.15f, 0.013f, 0.31f, 0.19f, 3f, opticType = "Scope", recColor = 0xFF26282C, hgColor = 0xFF36393E, magColor = 0xFF26282C),
        GunSpec("AS_VAL_9X39", "DMR", "9x39mm Subsonic", "Auto", 850, 36, 45, 58, 310, 20, 1.05f, 2.5f, true, 0.28f, 0.09f, 0.02f, 0.011f, 0.26f, 0.19f, 10f, opticType = "Scope", recColor = 0xFF24262A, hgColor = 0xFF44342A, magColor = 0xFF282A2E),
        GunSpec("AI_AXMC_338_LAPUA", "Sniper", ".338 Lapua Magnum", "Bolt", 48, 88, 105, 95, 1050, 5, 2.80f, 8.0f, true, 0.37f, 0.38f, 0.25f, 0.015f, 0.34f, 0.15f, 2f, opticType = "Scope", recColor = 0xFF726A5A, hgColor = 0xFF282A2E, magColor = 0xFF24262A),
        GunSpec("CHEYTAC_M200_INTERVENTION", "Sniper", ".408 CheyTac", "Bolt", 42, 96, 115, 99, 1120, 7, 3.10f, 10.0f, false, 0.39f, 0.35f, 0.33f, 0.016f, 0.36f, 0.16f, 2f, opticType = "Scope", recColor = 0xFF2C2F34, hgColor = 0xFF44484E, magColor = 0xFF24262A),
        GunSpec("BENELLI_M4_TACTICAL", "Shotgun", "12 Gauge Buckshot", "Semi", 240, 18, 24, 18, 460, 7, 2.25f, 1.2f, false, 0.30f, 0.19f, 0.22f, 0.014f, 0.28f, 0.0f, 0f, tubeMag = true, opticType = "Micro", recColor = 0xFF24262A, hgColor = 0xFF34373C, magColor = 0xFF202226),
        GunSpec("GLOCK19_TTI_MOS", "Sidearm", "9x19mm +P", "Semi", 520, 24, 31, 20, 390, 17, 0.95f, 1.1f, true, 0.19f, 0.0f, 0.03f, 0.009f, 0.0f, 0.16f, 12f, gripZ = 0.055f, magZ = 0.055f, opticType = "Micro", recColor = 0xFF26282C, hgColor = 0xFF26282C, magColor = 0xFF202226),
        GunSpec("STI_2011_COMBAT_MASTER", "Sidearm", ".45 ACP", "Semi", 460, 30, 38, 26, 340, 14, 1.15f, 1.1f, false, 0.21f, 0.0f, 0.045f, 0.010f, 0.0f, 0.17f, 11f, gripZ = 0.06f, magZ = 0.06f, opticType = "Micro", recColor = 0xFF1C1E22, hgColor = 0xFFB0B4BA, magColor = 0xFF202226)
    )

    fun parseScript(scriptText: String): List<GunSpec> {
        val trimmed = scriptText.trim()
        if (trimmed.equals("ALL15", ignoreCase = true) || trimmed.equals("ARSENAL_15", ignoreCase = true)) {
            return defaultArsenal()
        }

        val specs = ArrayList<GunSpec>()
        // Match either `GunSpec("NAME", ...)` or `Name = "NAME"` blocks
        val blockRegex = Regex("""(?:GunSpec\s*\(\s*"([^"]+)"([^\)]*)\))|(?:Name\s*=\s*"([^"]+)"([^\n\r}]*))""")
        for (match in blockRegex.findAll(trimmed)) {
            val name = (match.groupValues[1].ifBlank { match.groupValues[3] }).trim()
            if (name.isEmpty()) continue
            val body = match.groupValues[2].ifBlank { match.groupValues[4] }

            val base = defaultArsenal().firstOrNull { it.name.equals(name, ignoreCase = true) }
                ?: GunSpec(name = name)

            fun findFloat(key: String, default: Float): Float {
                val r = Regex("""\b$key\s*=\s*(-?\d+(?:\.\d+)?)f?""", RegexOption.IGNORE_CASE)
                return r.find(body)?.groupValues?.get(1)?.toFloatOrNull() ?: default
            }

            fun findInt(key: String, default: Int): Int {
                val r = Regex("""\b$key\s*=\s*(\d+)""", RegexOption.IGNORE_CASE)
                return r.find(body)?.groupValues?.get(1)?.toIntOrNull() ?: default
            }

            fun findBool(key: String, default: Boolean): Boolean {
                val r = Regex("""\b$key\s*=\s*(true|false)""", RegexOption.IGNORE_CASE)
                return r.find(body)?.groupValues?.get(1)?.equals("true", ignoreCase = true) ?: default
            }

            fun findString(key: String, default: String): String {
                val r = Regex("""\b$key\s*=\s*"([^"]+)"""", RegexOption.IGNORE_CASE)
                return r.find(body)?.groupValues?.get(1) ?: default
            }

            specs.add(
                base.copy(
                    name = name,
                    category = findString("category", findString("Category", base.category)),
                    caliber = findString("caliber", findString("Caliber", base.caliber)),
                    fireMode = findString("fireMode", findString("FireMode", base.fireMode)),
                    shootRate = findInt("shootRate", findInt("RPM", base.shootRate)),
                    damageMin = findInt("damageMin", findInt("DmgMin", base.damageMin)),
                    damageMax = findInt("damageMax", findInt("DmgMax", base.damageMax)),
                    penetration = findInt("penetration", findInt("Pen", base.penetration)),
                    bulletSpeed = findInt("bulletSpeed", findInt("Speed", base.bulletSpeed)),
                    magSize = findInt("magSize", findInt("MagSize", base.magSize)),
                    recoilPower = findFloat("recoilPower", findFloat("Recoil", base.recoilPower)),
                    aimZoom = findFloat("aimZoom", findFloat("Zoom", base.aimZoom)),
                    suppressed = findBool("suppressed", findBool("Suppressed", base.suppressed)),
                    recLength = findFloat("recLength", findFloat("RecLen", base.recLength)),
                    hgLength = findFloat("hgLength", findFloat("HgLen", base.hgLength)),
                    brlLength = findFloat("brlLength", findFloat("BarrelLen", base.brlLength)),
                    brlRadius = findFloat("brlRadius", findFloat("BarrelRad", base.brlRadius)),
                    stockLength = findFloat("stockLength", findFloat("StockLen", base.stockLength)),
                    magLength = findFloat("magLength", findFloat("MagLen", base.magLength)),
                    magCurveDeg = findFloat("magCurveDeg", findFloat("MagCurve", base.magCurveDeg)),
                    drumMag = findBool("drumMag", findBool("Drum", base.drumMag)),
                    tubeMag = findBool("tubeMag", findBool("Tube", base.tubeMag)),
                    opticType = findString("opticType", findString("Optic", base.opticType))
                )
            )
        }

        if (specs.isEmpty()) {
            // Single-line custom gun name fallback if user typed a gun name or preset token
            val cleanToken = trimmed.lines().firstOrNull()?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("--") && !it.startsWith("//") }
            if (cleanToken != null && !cleanToken.contains("(") && !cleanToken.contains("=")) {
                val preset = defaultArsenal().firstOrNull { it.name.equals(cleanToken, ignoreCase = true) }
                specs.add(preset ?: GunSpec(name = cleanToken.replace(Regex("[^A-Za-z0-9_]"), "_")))
            } else {
                specs.add(defaultArsenal().first())
            }
        }

        return specs
    }

    fun generateGun(spec: GunSpec): GenerationResult {
        val meshes = ArrayList<GeneratedMesh>()
        val recHalfZ = spec.recLength * 0.5f

        // 1. Receiver & Picatinny Rail
        val recBuilder = MeshBuilder("${spec.name}_Receiver", spec.recColor)
        recBuilder.addBeveledPrism(0f, 0f, -recHalfZ, recHalfZ, 0.028f, 0.042f, 0.004f)
        recBuilder.addBeveledPrism(0f, 0.046f, -recHalfZ, recHalfZ, 0.021f, 0.006f, 0.002f)
        // Ejection port & charging handle
        recBuilder.addBeveledPrism(0.029f, 0.008f, -0.07f, 0.02f, 0.003f, 0.016f, 0.001f)
        recBuilder.addBeveledPrism(0f, 0.036f, recHalfZ, recHalfZ + 0.018f, 0.034f, 0.007f, 0.002f)
        meshes.add(recBuilder.build())

        // 2. Handguard & Barrel/Suppressor
        val hgBuilder = MeshBuilder("${spec.name}_Handguard", spec.hgColor)
        var hgEndZ = -recHalfZ
        if (spec.hgLength > 0.005f) {
            hgEndZ = -recHalfZ - spec.hgLength
            hgBuilder.addBeveledPrism(0f, 0.002f, hgEndZ, -recHalfZ, 0.026f, 0.032f, 0.005f)
            hgBuilder.addBeveledPrism(0f, 0.038f, hgEndZ, -recHalfZ, 0.021f, 0.006f, 0.002f)
            meshes.add(hgBuilder.build())
        }

        val brlBuilder = MeshBuilder("${spec.name}_Barrel", 0xFF1F2226)
        val brlEndZ = hgEndZ - spec.brlLength
        brlBuilder.addLatheTube(0f, 0.008f, hgEndZ, brlEndZ, spec.brlRadius * 1.12f, spec.brlRadius * 0.92f, 24)
        if (spec.suppressed) {
            brlBuilder.addLatheTube(0f, 0.008f, brlEndZ, brlEndZ - 0.22f, spec.brlRadius * 2.2f, spec.brlRadius * 2.2f, 28)
        } else {
            brlBuilder.addLatheTube(0f, 0.008f, brlEndZ, brlEndZ - 0.06f, spec.brlRadius * 1.35f, spec.brlRadius * 1.35f, 20)
        }
        meshes.add(brlBuilder.build())

        // 3. Ergonomic Pistol Grip
        val gripZ = spec.gripZ ?: (spec.recLength * 0.25f)
        val gripBuilder = MeshBuilder("${spec.name}_Grip", 0xFF1C1E22)
        gripBuilder.addBeveledPrism(0f, -0.09f, gripZ - 0.032f, gripZ + 0.036f, 0.022f, 0.075f, 0.005f)
        meshes.add(gripBuilder.build())

        // 4. Stock
        if (spec.stockLength > 0.005f) {
            val stockBuilder = MeshBuilder("${spec.name}_Stock", spec.hgColor)
            stockBuilder.addLatheTube(0f, 0.012f, recHalfZ, recHalfZ + spec.stockLength * 0.72f, 0.019f, 0.019f, 20)
            stockBuilder.addBeveledPrism(
                0f,
                -0.02f,
                recHalfZ + spec.stockLength * 0.65f,
                recHalfZ + spec.stockLength,
                0.026f,
                0.068f,
                0.005f
            )
            meshes.add(stockBuilder.build())
        }

        // 5. Magazine (Curved / Drum / Tube)
        val magBuilder = MeshBuilder("${spec.name}_Mag", spec.magColor)
        val magOriginZ = spec.magZ ?: -0.07f
        when {
            spec.tubeMag -> {
                val tubeEnd = hgEndZ - spec.brlLength * 0.85f
                magBuilder.addLatheTube(0f, -0.022f, hgEndZ, tubeEnd, 0.016f, 0.016f, 20)
            }
            spec.drumMag -> {
                magBuilder.addBeveledPrism(0f, -0.055f, magOriginZ - 0.045f, magOriginZ + 0.045f, 0.020f, 0.035f, 0.003f)
                magBuilder.addLatheTube(0f, -0.145f, magOriginZ - 0.055f, magOriginZ + 0.035f, 0.105f, 0.105f, 28)
            }
            else -> {
                val segs = 6
                val stepY = (spec.magLength.coerceAtLeast(0.08f)) / segs
                val curveRad = Math.toRadians(spec.magCurveDeg.toDouble()).toFloat()
                for (i in 0 until segs) {
                    val t = i.toFloat() / segs
                    val yTop = -0.04f - i * stepY
                    val yBot = yTop - stepY
                    val zShift = magOriginZ - sin(curveRad * t) * (spec.magLength * 0.35f)
                    magBuilder.addBeveledPrism(0f, (yTop + yBot) * 0.5f, zShift - 0.045f, zShift + 0.045f, 0.018f, stepY * 0.52f, 0.003f)
                }
            }
        }
        meshes.add(magBuilder.build())

        // 6. Optic
        if (!spec.opticType.equals("None", ignoreCase = true)) {
            val opticBuilder = MeshBuilder("${spec.name}_Optic", 0xFF1A1C20)
            if (spec.opticType.equals("Scope", ignoreCase = true)) {
                opticBuilder.addLatheTube(0f, 0.082f, 0.14f, -0.18f, 0.022f, 0.022f, 24)
                opticBuilder.addLatheTube(0f, 0.082f, -0.18f, -0.27f, 0.032f, 0.032f, 24)
            } else if (spec.opticType.equals("Micro", ignoreCase = true)) {
                opticBuilder.addBeveledPrism(0f, 0.064f, -0.045f, 0.005f, 0.018f, 0.014f, 0.002f)
            } else {
                opticBuilder.addBeveledPrism(0f, 0.072f, -0.06f, 0.025f, 0.027f, 0.022f, 0.003f)
            }
            meshes.add(opticBuilder.build())
        }

        val triCount = meshes.sumOf { it.indices.size / 3 }
        val vertCount = meshes.sumOf { it.vertices.size / 3 }

        val acsSettings = """
return {
	WeaponName = "${spec.name}",
	Category = "${spec.category}",
	Caliber = "${spec.caliber}",
	FireMode = "${spec.fireMode}",
	ShootRate = ${spec.shootRate},
	Damage = {${spec.damageMin}, ${spec.damageMax}},
	HeadDamage = {${(spec.damageMin * 2.3f).toInt()}, ${(spec.damageMax * 2.6f).toInt()}},
	BulletPenetration = ${spec.penetration},
	BulletSpeed = ${spec.bulletSpeed},
	Ammo = ${spec.magSize},
	StoredAmmo = ${spec.magSize * 4},
	RecoilPower = ${spec.recoilPower},
	AimZoom = ${spec.aimZoom},
	Suppressor = ${spec.suppressed}
}
""".trimIndent()

        return GenerationResult(
            gunName = spec.name,
            partCount = meshes.size,
            vertexCount = vertCount,
            triangleCount = triCount,
            meshes = meshes,
            acsSettingsSource = acsSettings
        )
    }
}
