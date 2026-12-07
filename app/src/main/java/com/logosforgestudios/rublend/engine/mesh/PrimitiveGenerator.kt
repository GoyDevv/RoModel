package com.logosforgestudios.rublend.engine.mesh

import com.logosforgestudios.rublend.engine.math.Vec3
import com.logosforgestudios.rublend.engine.scene.BoneData
import com.logosforgestudios.rublend.engine.scene.MaterialData
import com.logosforgestudios.rublend.engine.scene.MeshData
import com.logosforgestudios.rublend.engine.scene.NodeType
import com.logosforgestudios.rublend.engine.scene.SceneNode
import com.logosforgestudios.rublend.engine.scene.Transform
import com.logosforgestudios.rublend.engine.scene.VertexWeight
import java.util.UUID
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

object PrimitiveGenerator {

    private const val TWO_PI = (PI * 2.0).toFloat()

    private class MeshBuilder(initialVerts: Int = 64, initialIndices: Int = 128) {
        private var verts = FloatArray(initialVerts * 3)
        private var norms = FloatArray(initialVerts * 3)
        private var uvs = FloatArray(initialVerts * 2)
        private var inds = IntArray(initialIndices)
        var vertexCount = 0
            private set
        var indexCount = 0
            private set

        fun addVertex(
            x: Float, y: Float, z: Float,
            nx: Float, ny: Float, nz: Float,
            u: Float, v: Float
        ): Int {
            val idx = vertexCount
            if ((idx + 1) * 3 > verts.size) {
                val newCap = max(verts.size * 2, (idx + 16) * 3)
                verts = verts.copyOf(newCap)
                norms = norms.copyOf(newCap)
            }
            if ((idx + 1) * 2 > uvs.size) {
                uvs = uvs.copyOf(max(uvs.size * 2, (idx + 16) * 2))
            }
            val p3 = idx * 3
            verts[p3] = x; verts[p3 + 1] = y; verts[p3 + 2] = z
            norms[p3] = nx; norms[p3 + 1] = ny; norms[p3 + 2] = nz
            val p2 = idx * 2
            uvs[p2] = u; uvs[p2 + 1] = v
            vertexCount++
            return idx
        }

        fun addTriangle(a: Int, b: Int, c: Int) {
            if (indexCount + 3 > inds.size) {
                inds = inds.copyOf(max(inds.size * 2, indexCount + 48))
            }
            inds[indexCount++] = a
            inds[indexCount++] = b
            inds[indexCount++] = c
        }

        fun addQuad(a: Int, b: Int, c: Int, d: Int) {
            addTriangle(a, b, c)
            addTriangle(a, c, d)
        }

        fun build(): MeshData = MeshData(
            vertices = verts.copyOf(vertexCount * 3),
            normals = norms.copyOf(vertexCount * 3),
            uvs = uvs.copyOf(vertexCount * 2),
            indices = inds.copyOf(indexCount)
        )
    }

    fun createCube(size: Float = 1.0f): MeshData = createBox(size, size, size)

    fun createBox(width: Float, height: Float, depth: Float): MeshData {
        val hx = width * 0.5f
        val hy = height * 0.5f
        val hz = depth * 0.5f
        val b = MeshBuilder(24, 36)

        fun face(
            p0: FloatArray, p1: FloatArray, p2: FloatArray, p3: FloatArray,
            nx: Float, ny: Float, nz: Float
        ) {
            val i0 = b.addVertex(p0[0], p0[1], p0[2], nx, ny, nz, 0f, 0f)
            val i1 = b.addVertex(p1[0], p1[1], p1[2], nx, ny, nz, 1f, 0f)
            val i2 = b.addVertex(p2[0], p2[1], p2[2], nx, ny, nz, 1f, 1f)
            val i3 = b.addVertex(p3[0], p3[1], p3[2], nx, ny, nz, 0f, 1f)
            b.addQuad(i0, i1, i2, i3)
        }

        // +Z Front
        face(floatArrayOf(-hx, -hy, hz), floatArrayOf(hx, -hy, hz), floatArrayOf(hx, hy, hz), floatArrayOf(-hx, hy, hz), 0f, 0f, 1f)
        // -Z Back
        face(floatArrayOf(hx, -hy, -hz), floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, hy, -hz), floatArrayOf(hx, hy, -hz), 0f, 0f, -1f)
        // +X Right
        face(floatArrayOf(hx, -hy, hz), floatArrayOf(hx, -hy, -hz), floatArrayOf(hx, hy, -hz), floatArrayOf(hx, hy, hz), 1f, 0f, 0f)
        // -X Left
        face(floatArrayOf(-hx, -hy, -hz), floatArrayOf(-hx, -hy, hz), floatArrayOf(-hx, hy, hz), floatArrayOf(-hx, hy, -hz), -1f, 0f, 0f)
        // +Y Top
        face(floatArrayOf(-hx, hy, hz), floatArrayOf(hx, hy, hz), floatArrayOf(hx, hy, -hz), floatArrayOf(-hx, hy, -hz), 0f, 1f, 0f)
        // -Y Bottom
        face(floatArrayOf(-hx, -hy, -hz), floatArrayOf(hx, -hy, -hz), floatArrayOf(hx, -hy, hz), floatArrayOf(-hx, -hy, hz), 0f, -1f, 0f)

        return b.build()
    }

    fun createUVSphere(radius: Float = 0.5f, segments: Int = 24, rings: Int = 16): MeshData {
        val segs = max(3, segments)
        val rgs = max(2, rings)
        val b = MeshBuilder((rgs + 1) * (segs + 1), rgs * segs * 6)

        for (r in 0..rgs) {
            val v = r.toFloat() / rgs
            val phi = v * PI.toFloat()
            val sinPhi = sin(phi)
            val cosPhi = cos(phi)
            for (s in 0..segs) {
                val u = s.toFloat() / segs
                val theta = u * TWO_PI
                val nx = sinPhi * cos(theta)
                val ny = cosPhi
                val nz = sinPhi * sin(theta)
                b.addVertex(nx * radius, ny * radius, nz * radius, nx, ny, nz, u, 1f - v)
            }
        }

        val stride = segs + 1
        for (r in 0 until rgs) {
            for (s in 0 until segs) {
                val a = r * stride + s
                val bIdx = a + 1
                val c = (r + 1) * stride + s
                val d = c + 1
                if (r != 0) b.addTriangle(a, bIdx, c)
                if (r != rgs - 1) b.addTriangle(bIdx, d, c)
            }
        }
        return b.build()
    }

    fun createIcoSphere(radius: Float = 0.5f, subdivisions: Int = 2): MeshData {
        val subs = subdivisions.coerceIn(0, 5)
        val t = (1.0f + sqrt(5.0f)) * 0.5f
        val positions = ArrayList<FloatArray>(12)

        fun addUnit(x: Float, y: Float, z: Float): Int {
            val len = sqrt(x * x + y * y + z * z)
            val inv = if (len > 1e-8f) 1f / len else 1f
            positions.add(floatArrayOf(x * inv, y * inv, z * inv))
            return positions.size - 1
        }

        addUnit(-1f, t, 0f); addUnit(1f, t, 0f); addUnit(-1f, -t, 0f); addUnit(1f, -t, 0f)
        addUnit(0f, -1f, t); addUnit(0f, 1f, t); addUnit(0f, -1f, -t); addUnit(0f, 1f, -t)
        addUnit(t, 0f, -1f); addUnit(t, 0f, 1f); addUnit(-t, 0f, -1f); addUnit(-t, 0f, 1f)

        var faces = listOf(
            intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
            intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
            intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
            intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1)
        )

        repeat(subs) {
            val midCache = HashMap<Long, Int>()
            fun midpoint(a: Int, bIdx: Int): Int {
                val lo = min(a, bIdx).toLong()
                val hi = max(a, bIdx).toLong()
                val key = (lo shl 32) or hi
                return midCache.getOrPut(key) {
                    val pa = positions[a]
                    val pb = positions[bIdx]
                    addUnit((pa[0] + pb[0]) * 0.5f, (pa[1] + pb[1]) * 0.5f, (pa[2] + pb[2]) * 0.5f)
                }
            }

            val next = ArrayList<IntArray>(faces.size * 4)
            for (f in faces) {
                val a = f[0]; val bIdx = f[1]; val c = f[2]
                val ab = midpoint(a, bIdx)
                val bc = midpoint(bIdx, c)
                val ca = midpoint(c, a)
                next.add(intArrayOf(a, ab, ca))
                next.add(intArrayOf(bIdx, bc, ab))
                next.add(intArrayOf(c, ca, bc))
                next.add(intArrayOf(ab, bc, ca))
            }
            faces = next
        }

        val b = MeshBuilder(positions.size, faces.size * 3)
        for (p in positions) {
            val nx = p[0]; val ny = p[1]; val nz = p[2]
            val u = 0.5f + atan2(nz, nx) / TWO_PI
            val v = 0.5f - asin(ny.coerceIn(-1f, 1f)) / PI.toFloat()
            b.addVertex(nx * radius, ny * radius, nz * radius, nx, ny, nz, u, v)
        }
        for (f in faces) {
            b.addTriangle(f[0], f[1], f[2])
        }
        return b.build()
    }

    fun createCylinder(
        radius: Float = 0.5f,
        height: Float = 1.0f,
        segments: Int = 24,
        capped: Boolean = true
    ): MeshData {
        val segs = max(3, segments)
        val halfH = height * 0.5f
        val b = MeshBuilder((segs + 1) * 4 + 2, segs * 12)

        // Side wall
        val sideStart = b.vertexCount
        for (s in 0..segs) {
            val u = s.toFloat() / segs
            val theta = u * TWO_PI
            val nx = cos(theta)
            val nz = sin(theta)
            val x = nx * radius
            val z = nz * radius
            b.addVertex(x, -halfH, z, nx, 0f, nz, u, 0f)
            b.addVertex(x, halfH, z, nx, 0f, nz, u, 1f)
        }
        for (s in 0 until segs) {
            val i0 = sideStart + s * 2
            val i1 = i0 + 1
            val i2 = i0 + 2
            val i3 = i0 + 3
            b.addTriangle(i0, i2, i3)
            b.addTriangle(i0, i3, i1)
        }

        if (capped) {
            // Top cap (+Y)
            val topCenter = b.addVertex(0f, halfH, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
            val topRingStart = b.vertexCount
            for (s in 0..segs) {
                val theta = (s.toFloat() / segs) * TWO_PI
                val cx = cos(theta)
                val cz = sin(theta)
                b.addVertex(cx * radius, halfH, cz * radius, 0f, 1f, 0f, 0.5f + cx * 0.5f, 0.5f + cz * 0.5f)
            }
            for (s in 0 until segs) {
                b.addTriangle(topCenter, topRingStart + s + 1, topRingStart + s)
            }

            // Bottom cap (-Y)
            val botCenter = b.addVertex(0f, -halfH, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
            val botRingStart = b.vertexCount
            for (s in 0..segs) {
                val theta = (s.toFloat() / segs) * TWO_PI
                val cx = cos(theta)
                val cz = sin(theta)
                b.addVertex(cx * radius, -halfH, cz * radius, 0f, -1f, 0f, 0.5f + cx * 0.5f, 0.5f + cz * 0.5f)
            }
            for (s in 0 until segs) {
                b.addTriangle(botCenter, botRingStart + s, botRingStart + s + 1)
            }
        }
        return b.build()
    }

    fun createCone(
        radius: Float = 0.5f,
        height: Float = 1.0f,
        segments: Int = 24,
        capped: Boolean = true
    ): MeshData {
        val segs = max(3, segments)
        val halfH = height * 0.5f
        val slopeLen = sqrt(radius * radius + height * height).coerceAtLeast(1e-6f)
        val slopeY = radius / slopeLen
        val slopeR = height / slopeLen
        val b = MeshBuilder(segs * 4 + 4, segs * 6)

        for (s in 0 until segs) {
            val u0 = s.toFloat() / segs
            val u1 = (s + 1).toFloat() / segs
            val t0 = u0 * TWO_PI
            val t1 = u1 * TWO_PI
            val tm = (t0 + t1) * 0.5f

            val c0 = cos(t0); val s0 = sin(t0)
            val c1 = cos(t1); val s1 = sin(t1)
            val cm = cos(tm); val sm = sin(tm)

            val apex = b.addVertex(0f, halfH, 0f, cm * slopeR, slopeY, sm * slopeR, (u0 + u1) * 0.5f, 1f)
            val v0 = b.addVertex(c0 * radius, -halfH, s0 * radius, c0 * slopeR, slopeY, s0 * slopeR, u0, 0f)
            val v1 = b.addVertex(c1 * radius, -halfH, s1 * radius, c1 * slopeR, slopeY, s1 * slopeR, u1, 0f)
            b.addTriangle(apex, v1, v0)
        }

        if (capped) {
            val botCenter = b.addVertex(0f, -halfH, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
            val ringStart = b.vertexCount
            for (s in 0..segs) {
                val theta = (s.toFloat() / segs) * TWO_PI
                val cx = cos(theta); val cz = sin(theta)
                b.addVertex(cx * radius, -halfH, cz * radius, 0f, -1f, 0f, 0.5f + cx * 0.5f, 0.5f + cz * 0.5f)
            }
            for (s in 0 until segs) {
                b.addTriangle(botCenter, ringStart + s, ringStart + s + 1)
            }
        }
        return b.build()
    }

    fun createTorus(
        majorRadius: Float = 0.5f,
        minorRadius: Float = 0.2f,
        majorSegments: Int = 32,
        minorSegments: Int = 16
    ): MeshData {
        val majSeg = max(3, majorSegments)
        val minSeg = max(3, minorSegments)
        val b = MeshBuilder((majSeg + 1) * (minSeg + 1), majSeg * minSeg * 6)

        for (i in 0..majSeg) {
            val u = i.toFloat() / majSeg
            val phi = u * TWO_PI
            val cosPhi = cos(phi)
            val sinPhi = sin(phi)

            for (j in 0..minSeg) {
                val v = j.toFloat() / minSeg
                val theta = v * TWO_PI
                val cosTheta = cos(theta)
                val sinTheta = sin(theta)

                val r = majorRadius + minorRadius * cosTheta
                val x = r * cosPhi
                val y = minorRadius * sinTheta
                val z = r * sinPhi

                val nx = cosTheta * cosPhi
                val ny = sinTheta
                val nz = cosTheta * sinPhi
                b.addVertex(x, y, z, nx, ny, nz, u, v)
            }
        }

        val stride = minSeg + 1
        for (i in 0 until majSeg) {
            for (j in 0 until minSeg) {
                val a = i * stride + j
                val bIdx = (i + 1) * stride + j
                val c = (i + 1) * stride + (j + 1)
                val d = i * stride + (j + 1)
                b.addQuad(a, bIdx, c, d)
            }
        }
        return b.build()
    }

    fun createPlane(
        width: Float = 2.0f,
        depth: Float = 2.0f,
        subdivisionsX: Int = 1,
        subdivisionsZ: Int = 1
    ): MeshData {
        val sx = max(1, subdivisionsX)
        val sz = max(1, subdivisionsZ)
        val b = MeshBuilder((sx + 1) * (sz + 1), sx * sz * 6)

        for (iz in 0..sz) {
            val v = iz.toFloat() / sz
            val z = (v - 0.5f) * depth
            for (ix in 0..sx) {
                val u = ix.toFloat() / sx
                val x = (u - 0.5f) * width
                b.addVertex(x, 0f, z, 0f, 1f, 0f, u, v)
            }
        }

        val stride = sx + 1
        for (iz in 0 until sz) {
            for (ix in 0 until sx) {
                val a = iz * stride + ix
                val bIdx = a + 1
                val c = (iz + 1) * stride + ix
                val d = c + 1
                b.addTriangle(a, c, bIdx)
                b.addTriangle(bIdx, c, d)
            }
        }
        return b.build()
    }

    fun createCapsule(
        radius: Float = 0.35f,
        height: Float = 1.4f,
        segments: Int = 24,
        hemisphereRings: Int = 8
    ): MeshData {
        val segs = max(4, segments)
        val hemi = max(2, hemisphereRings)
        val cylHeight = max(0f, height - 2f * radius)
        val halfCyl = cylHeight * 0.5f
        val totalHeight = cylHeight + 2f * radius
        val totalRings = hemi * 2 + 1
        val b = MeshBuilder((totalRings + 1) * (segs + 1), totalRings * segs * 6)

        val ringData = ArrayList<Triple<Float, Float, Float>>(totalRings + 1)
        // Top hemisphere (phi from 0 to pi/2)
        for (r in 0..hemi) {
            val phi = (r.toFloat() / hemi) * (PI.toFloat() * 0.5f)
            val y = halfCyl + radius * cos(phi)
            val ringR = radius * sin(phi)
            val ny = cos(phi)
            ringData.add(Triple(y, ringR, ny))
        }
        // Bottom hemisphere (phi from pi/2 to pi)
        for (r in 0..hemi) {
            val phi = (PI.toFloat() * 0.5f) + (r.toFloat() / hemi) * (PI.toFloat() * 0.5f)
            val y = -halfCyl + radius * cos(phi)
            val ringR = radius * sin(phi)
            val ny = cos(phi)
            ringData.add(Triple(y, ringR, ny))
        }

        for (ring in ringData) {
            val y = ring.first
            val ringR = ring.second
            val ny = ring.third
            val sinPhi = sqrt(max(0f, 1f - ny * ny))
            val v = (y + totalHeight * 0.5f) / max(totalHeight, 1e-6f)
            for (s in 0..segs) {
                val u = s.toFloat() / segs
                val theta = u * TWO_PI
                val ct = cos(theta)
                val st = sin(theta)
                b.addVertex(ringR * ct, y, ringR * st, sinPhi * ct, ny, sinPhi * st, u, v)
            }
        }

        val stride = segs + 1
        for (r in 0 until ringData.size - 1) {
            for (s in 0 until segs) {
                val a = r * stride + s
                val bIdx = a + 1
                val c = (r + 1) * stride + s
                val d = c + 1
                b.addTriangle(a, bIdx, c)
                b.addTriangle(bIdx, d, c)
            }
        }
        return b.build()
    }

    fun createPyramid(baseSize: Float = 1.0f, height: Float = 1.0f): MeshData {
        val h = baseSize * 0.5f
        val halfY = height * 0.5f
        val apex = floatArrayOf(0f, halfY, 0f)
        val c0 = floatArrayOf(-h, -halfY, h)
        val c1 = floatArrayOf(h, -halfY, h)
        val c2 = floatArrayOf(h, -halfY, -h)
        val c3 = floatArrayOf(-h, -halfY, -h)

        val b = MeshBuilder(16, 18)

        fun addTriFace(p0: FloatArray, p1: FloatArray, p2: FloatArray) {
            val e1x = p1[0] - p0[0]; val e1y = p1[1] - p0[1]; val e1z = p1[2] - p0[2]
            val e2x = p2[0] - p0[0]; val e2y = p2[1] - p0[1]; val e2z = p2[2] - p0[2]
            var nx = e1y * e2z - e1z * e2y
            var ny = e1z * e2x - e1x * e2z
            var nz = e1x * e2y - e1y * e2x
            val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            nx /= len; ny /= len; nz /= len
            val i0 = b.addVertex(p0[0], p0[1], p0[2], nx, ny, nz, 0f, 0f)
            val i1 = b.addVertex(p1[0], p1[1], p1[2], nx, ny, nz, 1f, 0f)
            val i2 = b.addVertex(p2[0], p2[1], p2[2], nx, ny, nz, 0.5f, 1f)
            b.addTriangle(i0, i1, i2)
        }

        addTriFace(c0, c1, apex)
        addTriFace(c1, c2, apex)
        addTriFace(c2, c3, apex)
        addTriFace(c3, c0, apex)

        // Base (-Y)
        val b0 = b.addVertex(c3[0], c3[1], c3[2], 0f, -1f, 0f, 0f, 0f)
        val b1 = b.addVertex(c2[0], c2[1], c2[2], 0f, -1f, 0f, 1f, 0f)
        val b2 = b.addVertex(c1[0], c1[1], c1[2], 0f, -1f, 0f, 1f, 1f)
        val b3 = b.addVertex(c0[0], c0[1], c0[2], 0f, -1f, 0f, 0f, 1f)
        b.addQuad(b0, b1, b2, b3)

        return b.build()
    }

    fun createTerrainGrid(
        rows: Int = 32,
        cols: Int = 32,
        size: Float = 10.0f,
        seed: Long = 42L,
        heightScale: Float = 1.5f
    ): MeshData {
        val rCount = max(2, rows)
        val cCount = max(2, cols)
        val b = MeshBuilder((rCount + 1) * (cCount + 1), rCount * cCount * 6)

        for (r in 0..rCount) {
            val v = r.toFloat() / rCount
            val z = (v - 0.5f) * size
            for (c in 0..cCount) {
                val u = c.toFloat() / cCount
                val x = (u - 0.5f) * size
                val h = fbm2D(u * 4.0f, v * 4.0f, seed) * heightScale
                b.addVertex(x, h, z, 0f, 1f, 0f, u, v)
            }
        }

        val stride = cCount + 1
        for (r in 0 until rCount) {
            for (c in 0 until cCount) {
                val a = r * stride + c
                val bIdx = a + 1
                val cIdx = (r + 1) * stride + c
                val d = cIdx + 1
                b.addTriangle(a, cIdx, bIdx)
                b.addTriangle(bIdx, cIdx, d)
            }
        }
        return b.build().recomputeNormals()
    }

    private fun hash2D(ix: Int, iz: Int, seed: Long): Float {
        var n = ix.toLong() * 374761393L + iz.toLong() * 668265263L + seed * 1442695041L
        n = (n xor (n ushr 13)) * 1274126177L
        n = n xor (n ushr 16)
        return ((n and 0x7FFFFFFFL).toDouble() / 0x7FFFFFFFL.toDouble()).toFloat() * 2f - 1f
    }

    private fun valueNoise2D(x: Float, z: Float, seed: Long): Float {
        val ix = floor(x).toInt()
        val iz = floor(z).toInt()
        val fx = x - ix
        val fz = z - iz
        val ux = fx * fx * (3f - 2f * fx)
        val uz = fz * fz * (3f - 2f * fz)
        val v00 = hash2D(ix, iz, seed)
        val v10 = hash2D(ix + 1, iz, seed)
        val v01 = hash2D(ix, iz + 1, seed)
        val v11 = hash2D(ix + 1, iz + 1, seed)
        val nx0 = v00 + (v10 - v00) * ux
        val nx1 = v01 + (v11 - v01) * ux
        return nx0 + (nx1 - nx0) * uz
    }

    private fun fbm2D(x: Float, z: Float, seed: Long): Float {
        var total = 0f
        var amp = 0.55f
        var freq = 1.0f
        var norm = 0f
        for (oct in 0 until 4) {
            total += valueNoise2D(x * freq, z * freq, seed + oct * 97L) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.05f
        }
        return if (norm > 0f) total / norm else 0f
    }

    private fun bindMeshToBone(mesh: MeshData, boneId: String): MeshData {
        val singleWeight = listOf(VertexWeight(boneId = boneId, weight = 1.0f))
        val map = HashMap<Int, List<VertexWeight>>(mesh.vertexCount)
        for (i in 0 until mesh.vertexCount) {
            map[i] = singleWeight
        }
        return mesh.copy(weights = map)
    }

    private fun skinMaterial(name: String): MaterialData = MaterialData(
        name = name,
        baseColor = floatArrayOf(0.95f, 0.78f, 0.58f, 1.0f),
        roughness = 0.65f,
        metallic = 0.0f
    )

    private fun torsoMaterial(name: String): MaterialData = MaterialData(
        name = name,
        baseColor = floatArrayOf(0.18f, 0.45f, 0.82f, 1.0f),
        roughness = 0.55f,
        metallic = 0.0f
    )

    private fun legMaterial(name: String): MaterialData = MaterialData(
        name = name,
        baseColor = floatArrayOf(0.24f, 0.28f, 0.34f, 1.0f),
        roughness = 0.60f,
        metallic = 0.0f
    )

    /**
     * Generates a full articulated R6 character hierarchy (root container + 7 bones + 6 body-part meshes)
     * with standard RuStudio joint/part naming and per-vertex skin weights.
     */
    fun createR6RigNodes(rigName: String = "R6Rig"): List<SceneNode> {
        val stud = 0.35f // 1 stud = 0.35 studio meters (~1.75m tall character)
        val nodes = ArrayList<SceneNode>(14)

        val rootContainerId = UUID.randomUUID().toString()
        nodes.add(
            SceneNode(
                id = rootContainerId,
                name = rigName,
                type = NodeType.EMPTY,
                parentId = null,
                transform = Transform(),
                metadata = mapOf("rigType" to "R6", "exportTarget" to "RuStudio", "studScale" to stud.toString())
            )
        )

        fun addBone(
            name: String,
            parentId: String,
            pos: Vec3,
            length: Float,
            tailOffset: Vec3,
            jointName: String
        ): String {
            val id = UUID.randomUUID().toString()
            nodes.add(
                SceneNode(
                    id = id,
                    name = name,
                    type = NodeType.BONE,
                    parentId = parentId,
                    transform = Transform(position = pos),
                    bone = BoneData(
                        length = length,
                        headOffset = Vec3.ZERO,
                        tailOffset = tailOffset,
                        restPosition = pos,
                        rigTag = "R6:$jointName"
                    ),
                    metadata = mapOf("rigType" to "R6", "jointName" to jointName)
                )
            )
            return id
        }

        fun addPartMesh(
            partName: String,
            boneId: String,
            sizeStuds: Vec3,
            localOffset: Vec3,
            material: MaterialData
        ) {
            val rawMesh = createBox(sizeStuds.x * stud, sizeStuds.y * stud, sizeStuds.z * stud)
            val weighted = bindMeshToBone(rawMesh, boneId)
            nodes.add(
                SceneNode(
                    id = UUID.randomUUID().toString(),
                    name = partName,
                    type = NodeType.MESH,
                    parentId = boneId,
                    transform = Transform(position = localOffset),
                    mesh = weighted,
                    material = material,
                    metadata = mapOf(
                        "rigType" to "R6",
                        "rigPart" to partName,
                        "studSize" to "${sizeStuds.x},${sizeStuds.y},${sizeStuds.z}"
                    )
                )
            )
        }

        val hrpBoneId = addBone(
            name = "HumanoidRootPart",
            parentId = rootContainerId,
            pos = Vec3(0f, 3.0f * stud, 0f),
            length = 1.0f * stud,
            tailOffset = Vec3(0f, 1.0f * stud, 0f),
            jointName = "Root"
        )

        val torsoBoneId = addBone(
            name = "Torso_Bone",
            parentId = hrpBoneId,
            pos = Vec3.ZERO,
            length = 2.0f * stud,
            tailOffset = Vec3(0f, 1.0f * stud, 0f),
            jointName = "RootJoint"
        )
        addPartMesh("Torso", torsoBoneId, Vec3(2f, 2f, 1f), Vec3.ZERO, torsoMaterial("R6_Torso"))

        val headBoneId = addBone(
            name = "Head_Bone",
            parentId = torsoBoneId,
            pos = Vec3(0f, 1.0f * stud, 0f),
            length = 1.2f * stud,
            tailOffset = Vec3(0f, 1.2f * stud, 0f),
            jointName = "Neck"
        )
        val headMesh = bindMeshToBone(createUVSphere(radius = 0.62f * stud, segments = 20, rings = 14), headBoneId)
        nodes.add(
            SceneNode(
                id = UUID.randomUUID().toString(),
                name = "Head",
                type = NodeType.MESH,
                parentId = headBoneId,
                transform = Transform(position = Vec3(0f, 0.6f * stud, 0f)),
                mesh = headMesh,
                material = skinMaterial("R6_Head"),
                metadata = mapOf("rigType" to "R6", "rigPart" to "Head", "studSize" to "1.2,1.2,1.2")
            )
        )

        val leftArmBoneId = addBone(
            name = "LeftArm_Bone",
            parentId = torsoBoneId,
            pos = Vec3(-1.5f * stud, 0.5f * stud, 0f),
            length = 2.0f * stud,
            tailOffset = Vec3(0f, -1.5f * stud, 0f),
            jointName = "Left Shoulder"
        )
        addPartMesh("Left Arm", leftArmBoneId, Vec3(1f, 2f, 1f), Vec3(0f, -0.5f * stud, 0f), skinMaterial("R6_LeftArm"))

        val rightArmBoneId = addBone(
            name = "RightArm_Bone",
            parentId = torsoBoneId,
            pos = Vec3(1.5f * stud, 0.5f * stud, 0f),
            length = 2.0f * stud,
            tailOffset = Vec3(0f, -1.5f * stud, 0f),
            jointName = "Right Shoulder"
        )
        addPartMesh("Right Arm", rightArmBoneId, Vec3(1f, 2f, 1f), Vec3(0f, -0.5f * stud, 0f), skinMaterial("R6_RightArm"))

        val leftLegBoneId = addBone(
            name = "LeftLeg_Bone",
            parentId = torsoBoneId,
            pos = Vec3(-0.5f * stud, -1.0f * stud, 0f),
            length = 2.0f * stud,
            tailOffset = Vec3(0f, -2.0f * stud, 0f),
            jointName = "Left Hip"
        )
        addPartMesh("Left Leg", leftLegBoneId, Vec3(1f, 2f, 1f), Vec3(0f, -1.0f * stud, 0f), legMaterial("R6_LeftLeg"))

        val rightLegBoneId = addBone(
            name = "RightLeg_Bone",
            parentId = torsoBoneId,
            pos = Vec3(0.5f * stud, -1.0f * stud, 0f),
            length = 2.0f * stud,
            tailOffset = Vec3(0f, -2.0f * stud, 0f),
            jointName = "Right Hip"
        )
        addPartMesh("Right Leg", rightLegBoneId, Vec3(1f, 2f, 1f), Vec3(0f, -1.0f * stud, 0f), legMaterial("R6_RightLeg"))

        return nodes
    }

    /**
     * Generates a full articulated 15-part R15 character hierarchy (root container + 16 bones + 15 body-part meshes)
     * with standard RuStudio R15 Motor6D joint/part naming and per-vertex skin weights.
     */
    fun createR15RigNodes(rigName: String = "R15Rig"): List<SceneNode> {
        val stud = 0.35f
        val nodes = ArrayList<SceneNode>(32)

        val rootContainerId = UUID.randomUUID().toString()
        nodes.add(
            SceneNode(
                id = rootContainerId,
                name = rigName,
                type = NodeType.EMPTY,
                parentId = null,
                transform = Transform(),
                metadata = mapOf("rigType" to "R15", "exportTarget" to "RuStudio", "studScale" to stud.toString())
            )
        )

        fun addBone(
            boneName: String,
            parentId: String,
            posStuds: Vec3,
            lengthStuds: Float,
            tailDir: Vec3,
            jointName: String
        ): String {
            val id = UUID.randomUUID().toString()
            val pos = Vec3(posStuds.x * stud, posStuds.y * stud, posStuds.z * stud)
            val tail = Vec3(tailDir.x * lengthStuds * stud, tailDir.y * lengthStuds * stud, tailDir.z * lengthStuds * stud)
            nodes.add(
                SceneNode(
                    id = id,
                    name = boneName,
                    type = NodeType.BONE,
                    parentId = parentId,
                    transform = Transform(position = pos),
                    bone = BoneData(
                        length = lengthStuds * stud,
                        headOffset = Vec3.ZERO,
                        tailOffset = tail,
                        restPosition = pos,
                        rigTag = "R15:$jointName"
                    ),
                    metadata = mapOf("rigType" to "R15", "jointName" to jointName)
                )
            )
            return id
        }

        fun addPart(
            partName: String,
            boneId: String,
            sizeStuds: Vec3,
            offsetStuds: Vec3,
            material: MaterialData,
            useSphere: Boolean = false
        ) {
            val raw = if (useSphere) {
                createUVSphere(radius = sizeStuds.x * 0.5f * stud, segments = 20, rings = 14)
            } else {
                createBox(sizeStuds.x * stud, sizeStuds.y * stud, sizeStuds.z * stud)
            }
            val weighted = bindMeshToBone(raw, boneId)
            nodes.add(
                SceneNode(
                    id = UUID.randomUUID().toString(),
                    name = partName,
                    type = NodeType.MESH,
                    parentId = boneId,
                    transform = Transform(position = Vec3(offsetStuds.x * stud, offsetStuds.y * stud, offsetStuds.z * stud)),
                    mesh = weighted,
                    material = material,
                    metadata = mapOf(
                        "rigType" to "R15",
                        "rigPart" to partName,
                        "studSize" to "${sizeStuds.x},${sizeStuds.y},${sizeStuds.z}"
                    )
                )
            )
        }

        val hrpId = addBone("HumanoidRootPart", rootContainerId, Vec3(0f, 2.35f, 0f), 0.7f, Vec3(0f, 1f, 0f), "Root")

        // Spine
        val lowerTorsoId = addBone("LowerTorso_Bone", hrpId, Vec3(0f, 0f, 0f), 0.65f, Vec3(0f, 1f, 0f), "Root")
        addPart("LowerTorso", lowerTorsoId, Vec3(1.9f, 0.65f, 1.0f), Vec3(0f, 0.25f, 0f), torsoMaterial("R15_LowerTorso"))

        val upperTorsoId = addBone("UpperTorso_Bone", lowerTorsoId, Vec3(0f, 0.58f, 0f), 1.45f, Vec3(0f, 1f, 0f), "Waist")
        addPart("UpperTorso", upperTorsoId, Vec3(2.0f, 1.45f, 1.05f), Vec3(0f, 0.72f, 0f), torsoMaterial("R15_UpperTorso"))

        val headId = addBone("Head_Bone", upperTorsoId, Vec3(0f, 1.45f, 0f), 1.2f, Vec3(0f, 1f, 0f), "Neck")
        addPart("Head", headId, Vec3(1.22f, 1.22f, 1.22f), Vec3(0f, 0.62f, 0f), skinMaterial("R15_Head"), useSphere = true)

        // Left Arm chain
        val lUpperArmId = addBone("LeftUpperArm_Bone", upperTorsoId, Vec3(-1.45f, 1.25f, 0f), 0.95f, Vec3(0f, -1f, 0f), "LeftShoulder")
        addPart("LeftUpperArm", lUpperArmId, Vec3(0.88f, 0.95f, 0.88f), Vec3(0f, -0.45f, 0f), torsoMaterial("R15_LeftUpperArm"))

        val lLowerArmId = addBone("LeftLowerArm_Bone", lUpperArmId, Vec3(0f, -0.92f, 0f), 0.85f, Vec3(0f, -1f, 0f), "LeftElbow")
        addPart("LeftLowerArm", lLowerArmId, Vec3(0.82f, 0.85f, 0.82f), Vec3(0f, -0.42f, 0f), skinMaterial("R15_LeftLowerArm"))

        val lHandId = addBone("LeftHand_Bone", lLowerArmId, Vec3(0f, -0.84f, 0f), 0.35f, Vec3(0f, -1f, 0f), "LeftWrist")
        addPart("LeftHand", lHandId, Vec3(0.75f, 0.35f, 0.75f), Vec3(0f, -0.17f, 0f), skinMaterial("R15_LeftHand"))

        // Right Arm chain
        val rUpperArmId = addBone("RightUpperArm_Bone", upperTorsoId, Vec3(1.45f, 1.25f, 0f), 0.95f, Vec3(0f, -1f, 0f), "RightShoulder")
        addPart("RightUpperArm", rUpperArmId, Vec3(0.88f, 0.95f, 0.88f), Vec3(0f, -0.45f, 0f), torsoMaterial("R15_RightUpperArm"))

        val rLowerArmId = addBone("RightLowerArm_Bone", rUpperArmId, Vec3(0f, -0.92f, 0f), 0.85f, Vec3(0f, -1f, 0f), "RightElbow")
        addPart("RightLowerArm", rLowerArmId, Vec3(0.82f, 0.85f, 0.82f), Vec3(0f, -0.42f, 0f), skinMaterial("R15_RightLowerArm"))

        val rHandId = addBone("RightHand_Bone", rLowerArmId, Vec3(0f, -0.84f, 0f), 0.35f, Vec3(0f, -1f, 0f), "RightWrist")
        addPart("RightHand", rHandId, Vec3(0.75f, 0.35f, 0.75f), Vec3(0f, -0.17f, 0f), skinMaterial("R15_RightHand"))

        // Left Leg chain
        val lUpperLegId = addBone("LeftUpperLeg_Bone", lowerTorsoId, Vec3(-0.5f, -0.05f, 0f), 1.0f, Vec3(0f, -1f, 0f), "LeftHip")
        addPart("LeftUpperLeg", lUpperLegId, Vec3(0.92f, 1.05f, 0.92f), Vec3(0f, -0.5f, 0f), legMaterial("R15_LeftUpperLeg"))

        val lLowerLegId = addBone("LeftLowerLeg_Bone", lUpperLegId, Vec3(0f, -1.0f, 0f), 0.95f, Vec3(0f, -1f, 0f), "LeftKnee")
        addPart("LeftLowerLeg", lLowerLegId, Vec3(0.86f, 0.98f, 0.86f), Vec3(0f, -0.48f, 0f), legMaterial("R15_LeftLowerLeg"))

        val lFootId = addBone("LeftFoot_Bone", lLowerLegId, Vec3(0f, -0.96f, 0f), 0.35f, Vec3(0f, -1f, 0f), "LeftAnkle")
        addPart("LeftFoot", lFootId, Vec3(0.88f, 0.34f, 1.05f), Vec3(0f, -0.17f, 0.08f), legMaterial("R15_LeftFoot"))

        // Right Leg chain
        val rUpperLegId = addBone("RightUpperLeg_Bone", lowerTorsoId, Vec3(0.5f, -0.05f, 0f), 1.0f, Vec3(0f, -1f, 0f), "RightHip")
        addPart("RightUpperLeg", rUpperLegId, Vec3(0.92f, 1.05f, 0.92f), Vec3(0f, -0.5f, 0f), legMaterial("R15_RightUpperLeg"))

        val rLowerLegId = addBone("RightLowerLeg_Bone", rUpperLegId, Vec3(0f, -1.0f, 0f), 0.95f, Vec3(0f, -1f, 0f), "RightKnee")
        addPart("RightLowerLeg", rLowerLegId, Vec3(0.86f, 0.98f, 0.86f), Vec3(0f, -0.48f, 0f), legMaterial("R15_RightLowerLeg"))

        val rFootId = addBone("RightFoot_Bone", rLowerLegId, Vec3(0f, -0.96f, 0f), 0.35f, Vec3(0f, -1f, 0f), "RightAnkle")
        addPart("RightFoot", rFootId, Vec3(0.88f, 0.34f, 1.05f), Vec3(0f, -0.17f, 0.08f), legMaterial("R15_RightFoot"))

        return nodes
    }
}
