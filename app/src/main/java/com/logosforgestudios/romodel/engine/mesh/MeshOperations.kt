package com.logosforgestudios.romodel.engine.mesh

import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.scene.MeshData
import com.logosforgestudios.romodel.engine.scene.SculptBrush
import com.logosforgestudios.romodel.engine.scene.SculptFalloff
import com.logosforgestudios.romodel.nativebridge.NativeMeshEngine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

enum class Axis {
    X,
    Y,
    Z
}

enum class UvProjectionMode {
    BOX,
    PLANAR,
    SPHERICAL
}

object MeshOperations {

    private const val TWO_PI = (PI * 2.0).toFloat()
    const val MAX_SUBDIVIDE_INPUT_TRIS = 60_000

    fun canSubdivide(mesh: MeshData): Boolean =
        mesh.triangleCount in 1..MAX_SUBDIVIDE_INPUT_TRIS

    private class FloatBuf(initial: FloatArray? = null, initialCapacity: Int = 64) {
        var data: FloatArray = initial?.copyOf() ?: FloatArray(initialCapacity.coerceAtLeast(16))
        var size: Int = initial?.size ?: 0

        private fun ensure(extra: Int) {
            val need = size + extra
            if (need <= data.size) return
            var next = data.size * 2
            if (next < need) next = need
            data = data.copyOf(next)
        }

        fun add(v: Float) {
            ensure(1)
            data[size++] = v
        }

        fun add3(a: Float, b: Float, c: Float) {
            ensure(3)
            data[size++] = a
            data[size++] = b
            data[size++] = c
        }

        fun add2(a: Float, b: Float) {
            ensure(2)
            data[size++] = a
            data[size++] = b
        }

        fun toArray(): FloatArray = if (size == data.size) data else data.copyOf(size)
    }

    private class IntBuf(initial: IntArray? = null, initialCapacity: Int = 64) {
        var data: IntArray = initial?.copyOf() ?: IntArray(initialCapacity.coerceAtLeast(16))
        var size: Int = initial?.size ?: 0

        private fun ensure(extra: Int) {
            val need = size + extra
            if (need <= data.size) return
            var next = data.size * 2
            if (next < need) next = need
            data = data.copyOf(next)
        }

        fun add(v: Int) {
            ensure(1)
            data[size++] = v
        }

        fun add3(a: Int, b: Int, c: Int) {
            ensure(3)
            data[size++] = a
            data[size++] = b
            data[size++] = c
        }

        fun toArray(): IntArray = if (size == data.size) data else data.copyOf(size)
    }

    private data class PosKey(val qx: Int, val qy: Int, val qz: Int)

    private fun posKeyOf(vertices: FloatArray, vIdx: Int, quant: Float = 10000f): PosKey {
        val p = vIdx * 3
        return PosKey(
            (vertices[p] * quant).roundToInt(),
            (vertices[p + 1] * quant).roundToInt(),
            (vertices[p + 2] * quant).roundToInt()
        )
    }

    private fun faceNormal(vertices: FloatArray, i0: Int, i1: Int, i2: Int): FloatArray {
        val p0 = i0 * 3; val p1 = i1 * 3; val p2 = i2 * 3
        val e1x = vertices[p1] - vertices[p0]
        val e1y = vertices[p1 + 1] - vertices[p0 + 1]
        val e1z = vertices[p1 + 2] - vertices[p0 + 2]
        val e2x = vertices[p2] - vertices[p0]
        val e2y = vertices[p2 + 1] - vertices[p0 + 1]
        val e2z = vertices[p2 + 2] - vertices[p0 + 2]
        val nx = e1y * e2z - e1z * e2y
        val ny = e1z * e2x - e1x * e2z
        val nz = e1x * e2y - e1y * e2x
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        return if (len > 1e-8f) floatArrayOf(nx / len, ny / len, nz / len) else floatArrayOf(0f, 1f, 0f)
    }

    /**
     * Extrudes the selected triangle faces along their averaged outward normal by [distance],
     * creating boundary side walls to keep the mesh closed.
     */
    fun extrudeFaces(mesh: MeshData, faceIndices: Set<Int>, distance: Float): MeshData {
        val triCount = mesh.triangleCount
        val validFaces = faceIndices.filter { it in 0 until triCount }.toSet()
        if (validFaces.isEmpty()) return mesh.deepCopy()

        // Compute averaged outward normal across selected faces
        var avgNx = 0f; var avgNy = 0f; var avgNz = 0f
        for (f in validFaces) {
            val base = f * 3
            val n = faceNormal(mesh.vertices, mesh.indices[base], mesh.indices[base + 1], mesh.indices[base + 2])
            avgNx += n[0]; avgNy += n[1]; avgNz += n[2]
        }
        val nLen = sqrt(avgNx * avgNx + avgNy * avgNy + avgNz * avgNz)
        if (nLen > 1e-8f) {
            avgNx /= nLen; avgNy /= nLen; avgNz /= nLen
        } else {
            avgNx = 0f; avgNy = 1f; avgNz = 0f
        }

        val dx = avgNx * distance
        val dy = avgNy * distance
        val dz = avgNz * distance

        val verts = FloatBuf(mesh.vertices)
        val norms = FloatBuf(mesh.normals)
        val uvs = FloatBuf(mesh.uvs)
        val inds = IntBuf(mesh.indices)

        // Track directed edges within selected faces by quantized position so split-UV seams still cancel internally
        data class DirEdge(val a: Int, val b: Int, val ka: PosKey, val kb: PosKey)
        val selectedEdges = ArrayList<DirEdge>(validFaces.size * 3)
        val edgeCounts = HashMap<Pair<PosKey, PosKey>, Int>()

        val origToNew = HashMap<Int, Int>()
        fun getExtrudedVertex(origIdx: Int): Int = origToNew.getOrPut(origIdx) {
            val newIdx = verts.size / 3
            val p3 = origIdx * 3
            val p2 = origIdx * 2
            verts.add3(mesh.vertices[p3] + dx, mesh.vertices[p3 + 1] + dy, mesh.vertices[p3 + 2] + dz)
            norms.add3(mesh.normals[p3], mesh.normals[p3 + 1], mesh.normals[p3 + 2])
            uvs.add2(
                if (p2 < mesh.uvs.size) mesh.uvs[p2] else 0f,
                if (p2 + 1 < mesh.uvs.size) mesh.uvs[p2 + 1] else 0f
            )
            newIdx
        }

        for (f in validFaces) {
            val base = f * 3
            val i0 = mesh.indices[base]
            val i1 = mesh.indices[base + 1]
            val i2 = mesh.indices[base + 2]
            val k0 = posKeyOf(mesh.vertices, i0)
            val k1 = posKeyOf(mesh.vertices, i1)
            val k2 = posKeyOf(mesh.vertices, i2)

            selectedEdges.add(DirEdge(i0, i1, k0, k1))
            selectedEdges.add(DirEdge(i1, i2, k1, k2))
            selectedEdges.add(DirEdge(i2, i0, k2, k0))

            edgeCounts[k0 to k1] = (edgeCounts[k0 to k1] ?: 0) + 1
            edgeCounts[k1 to k2] = (edgeCounts[k1 to k2] ?: 0) + 1
            edgeCounts[k2 to k0] = (edgeCounts[k2 to k0] ?: 0) + 1

            inds.data[base] = getExtrudedVertex(i0)
            inds.data[base + 1] = getExtrudedVertex(i1)
            inds.data[base + 2] = getExtrudedVertex(i2)
        }

        // Build side-wall quads on boundary edges (where reverse edge is absent from selection)
        for (e in selectedEdges) {
            if ((edgeCounts[e.kb to e.ka] ?: 0) > 0) continue
            val a = e.a
            val b = e.b
            val aExt = getExtrudedVertex(a)
            val bExt = getExtrudedVertex(b)

            // Create dedicated side-wall vertices for crisp shading
            val baseV = verts.size / 3
            val quadVerts = intArrayOf(a, b, bExt, aExt)
            val wallUvs = floatArrayOf(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
            for (q in 0 until 4) {
                val src = quadVerts[q] * 3
                verts.add3(verts.data[src], verts.data[src + 1], verts.data[src + 2])
                norms.add3(0f, 1f, 0f)
                uvs.add2(wallUvs[q * 2], wallUvs[q * 2 + 1])
            }
            inds.add3(baseV, baseV + 1, baseV + 2)
            inds.add3(baseV, baseV + 2, baseV + 3)
        }

        return MeshData(
            vertices = verts.toArray(),
            normals = norms.toArray(),
            uvs = uvs.toArray(),
            indices = inds.toArray(),
            revision = mesh.revision + 1
        ).recomputeNormals()
    }

    /**
     * Insets each selected triangle face toward its centroid by [factor] in (0, 1),
     * adding border quads around the inset triangle.
     */
    fun insetFaces(mesh: MeshData, faceIndices: Set<Int>, factor: Float): MeshData {
        val triCount = mesh.triangleCount
        val validFaces = faceIndices.filter { it in 0 until triCount }.toSet()
        if (validFaces.isEmpty()) return mesh.deepCopy()

        val t = factor.coerceIn(0.01f, 0.95f)
        val verts = FloatBuf(mesh.vertices)
        val norms = FloatBuf(mesh.normals)
        val uvs = FloatBuf(mesh.uvs)
        val inds = IntBuf(initialCapacity = mesh.indices.size + validFaces.size * 18)

        for (f in 0 until triCount) {
            val base = f * 3
            val i0 = mesh.indices[base]
            val i1 = mesh.indices[base + 1]
            val i2 = mesh.indices[base + 2]
            if (f !in validFaces) {
                inds.add3(i0, i1, i2)
                continue
            }

            val p0 = i0 * 3; val p1 = i1 * 3; val p2 = i2 * 3
            val cx = (mesh.vertices[p0] + mesh.vertices[p1] + mesh.vertices[p2]) / 3f
            val cy = (mesh.vertices[p0 + 1] + mesh.vertices[p1 + 1] + mesh.vertices[p2 + 1]) / 3f
            val cz = (mesh.vertices[p0 + 2] + mesh.vertices[p1 + 2] + mesh.vertices[p2 + 2]) / 3f

            val u0 = if (i0 * 2 + 1 < mesh.uvs.size) mesh.uvs[i0 * 2] else 0f
            val v0 = if (i0 * 2 + 1 < mesh.uvs.size) mesh.uvs[i0 * 2 + 1] else 0f
            val u1 = if (i1 * 2 + 1 < mesh.uvs.size) mesh.uvs[i1 * 2] else 0f
            val v1 = if (i1 * 2 + 1 < mesh.uvs.size) mesh.uvs[i1 * 2 + 1] else 0f
            val u2 = if (i2 * 2 + 1 < mesh.uvs.size) mesh.uvs[i2 * 2] else 0f
            val v2 = if (i2 * 2 + 1 < mesh.uvs.size) mesh.uvs[i2 * 2 + 1] else 0f
            val cu = (u0 + u1 + u2) / 3f
            val cv = (v0 + v1 + v2) / 3f

            fun addInsetVert(orig: Int, u: Float, v: Float): Int {
                val idx = verts.size / 3
                val p = orig * 3
                verts.add3(
                    mesh.vertices[p] + (cx - mesh.vertices[p]) * t,
                    mesh.vertices[p + 1] + (cy - mesh.vertices[p + 1]) * t,
                    mesh.vertices[p + 2] + (cz - mesh.vertices[p + 2]) * t
                )
                norms.add3(mesh.normals[p], mesh.normals[p + 1], mesh.normals[p + 2])
                uvs.add2(u + (cu - u) * t, v + (cv - v) * t)
                return idx
            }

            val n0 = addInsetVert(i0, u0, v0)
            val n1 = addInsetVert(i1, u1, v1)
            val n2 = addInsetVert(i2, u2, v2)

            inds.add3(n0, n1, n2)
            inds.add3(i0, i1, n1); inds.add3(i0, n1, n0)
            inds.add3(i1, i2, n2); inds.add3(i1, n2, n1)
            inds.add3(i2, i0, n0); inds.add3(i2, n0, n2)
        }

        return MeshData(
            vertices = verts.toArray(),
            normals = norms.toArray(),
            uvs = uvs.toArray(),
            indices = inds.toArray(),
            revision = mesh.revision + 1
        ).recomputeNormals()
    }

    /**
     * Performs 1-to-4 midpoint triangle subdivision, with optional Laplacian vertex smoothing.
     * Guarded at [MAX_SUBDIVIDE_INPUT_TRIS] triangles to prevent exponential mobile OOM.
     */
    fun subdivideSimple(mesh: MeshData, smooth: Boolean = false): MeshData {
        if (mesh.triangleCount == 0 || mesh.triangleCount > MAX_SUBDIVIDE_INPUT_TRIS) {
            return mesh.deepCopy()
        }

        val verts = FloatBuf(mesh.vertices)
        val norms = FloatBuf(mesh.normals)
        val uvs = FloatBuf(mesh.uvs)
        val newIndices = IntArray(mesh.indices.size * 4)
        val edgeMidCache = HashMap<Long, Int>(mesh.indices.size)

        fun midpoint(a: Int, b: Int): Int {
            val lo = min(a, b).toLong()
            val hi = max(a, b).toLong()
            val key = (lo shl 32) or hi
            return edgeMidCache.getOrPut(key) {
                val idx = verts.size / 3
                val pa = a * 3; val pb = b * 3
                verts.add3(
                    (verts.data[pa] + verts.data[pb]) * 0.5f,
                    (verts.data[pa + 1] + verts.data[pb + 1]) * 0.5f,
                    (verts.data[pa + 2] + verts.data[pb + 2]) * 0.5f
                )

                var nx = norms.data[pa] + norms.data[pb]
                var ny = norms.data[pa + 1] + norms.data[pb + 1]
                var nz = norms.data[pa + 2] + norms.data[pb + 2]
                val len = sqrt(nx * nx + ny * ny + nz * nz)
                if (len > 1e-8f) { nx /= len; ny /= len; nz /= len } else { nx = 0f; ny = 1f; nz = 0f }
                norms.add3(nx, ny, nz)

                val ua = if (a * 2 + 1 < uvs.size) uvs.data[a * 2] else 0f
                val va = if (a * 2 + 1 < uvs.size) uvs.data[a * 2 + 1] else 0f
                val ub = if (b * 2 + 1 < uvs.size) uvs.data[b * 2] else 0f
                val vb = if (b * 2 + 1 < uvs.size) uvs.data[b * 2 + 1] else 0f
                uvs.add2((ua + ub) * 0.5f, (va + vb) * 0.5f)
                idx
            }
        }

        var outIdx = 0
        var t = 0
        while (t + 2 < mesh.indices.size) {
            val a = mesh.indices[t]
            val b = mesh.indices[t + 1]
            val c = mesh.indices[t + 2]
            t += 3

            val ab = midpoint(a, b)
            val bc = midpoint(b, c)
            val ca = midpoint(c, a)

            newIndices[outIdx++] = a; newIndices[outIdx++] = ab; newIndices[outIdx++] = ca
            newIndices[outIdx++] = ab; newIndices[outIdx++] = b; newIndices[outIdx++] = bc
            newIndices[outIdx++] = ca; newIndices[outIdx++] = bc; newIndices[outIdx++] = c
            newIndices[outIdx++] = ab; newIndices[outIdx++] = bc; newIndices[outIdx++] = ca
        }

        val outVerts = verts.toArray()
        if (smooth) {
            // Position-grouped 1-ring Laplacian relaxation so UV seams stay welded during smoothing
            val vCount = outVerts.size / 3
            val keyToVerts = HashMap<PosKey, MutableList<Int>>()
            val vertKeys = Array(vCount) { v ->
                val k = posKeyOf(outVerts, v)
                keyToVerts.getOrPut(k) { ArrayList(2) }.add(v)
                k
            }
            val neighbors = HashMap<PosKey, HashSet<PosKey>>()
            var i = 0
            while (i + 2 < newIndices.size) {
                val ka = vertKeys[newIndices[i]]
                val kb = vertKeys[newIndices[i + 1]]
                val kc = vertKeys[newIndices[i + 2]]
                i += 3
                neighbors.getOrPut(ka) { HashSet() }.apply { add(kb); add(kc) }
                neighbors.getOrPut(kb) { HashSet() }.apply { add(ka); add(kc) }
                neighbors.getOrPut(kc) { HashSet() }.apply { add(ka); add(kb) }
            }

            val smoothedByKey = HashMap<PosKey, FloatArray>(keyToVerts.size)
            val alpha = 0.35f
            for ((k, group) in keyToVerts) {
                val p = group[0] * 3
                val px = outVerts[p]; val py = outVerts[p + 1]; val pz = outVerts[p + 2]
                val nbs = neighbors[k]
                if (nbs.isNullOrEmpty()) {
                    smoothedByKey[k] = floatArrayOf(px, py, pz)
                    continue
                }
                var sx = 0f; var sy = 0f; var sz = 0f
                for (nk in nbs) {
                    val np = keyToVerts[nk]!![0] * 3
                    sx += outVerts[np]; sy += outVerts[np + 1]; sz += outVerts[np + 2]
                }
                val inv = 1f / nbs.size
                smoothedByKey[k] = floatArrayOf(
                    px + (sx * inv - px) * alpha,
                    py + (sy * inv - py) * alpha,
                    pz + (sz * inv - pz) * alpha
                )
            }
            for ((k, group) in keyToVerts) {
                val s = smoothedByKey[k]!!
                for (v in group) {
                    val p = v * 3
                    outVerts[p] = s[0]; outVerts[p + 1] = s[1]; outVerts[p + 2] = s[2]
                }
            }
        }

        return MeshData(
            vertices = outVerts,
            normals = norms.toArray(),
            uvs = uvs.toArray(),
            indices = newIndices,
            revision = mesh.revision + 1
        ).recomputeNormals()
    }

    /**
     * Bevels all shared edges of [mesh] by shrinking each face inward by [amount]
     * and stitching bevel strips across adjacent edges and corner polygons.
     */
    fun bevelMesh(mesh: MeshData, amount: Float): MeshData {
        val triCount = mesh.triangleCount
        if (triCount == 0) return mesh.deepCopy()
        val f = amount.coerceIn(0.001f, 0.45f)

        val outVerts = FloatBuf(initialCapacity = triCount * 9)
        val outNorms = FloatBuf(initialCapacity = triCount * 9)
        val outUvs = FloatBuf(initialCapacity = triCount * 6)
        val outInds = IntBuf(initialCapacity = triCount * 12)

        // For each triangle, create 3 shrunk vertices
        val shrunkIndices = IntArray(triCount * 3)
        // Map directed geometric edge (ka -> kb) to list of (shrunkA, shrunkB)
        val edgeMap = HashMap<Pair<PosKey, PosKey>, Pair<Int, Int>>()
        // Map geometric corner key -> list of shrunk vertex indices touching that corner
        val cornerVerts = HashMap<PosKey, MutableList<Int>>()

        for (t in 0 until triCount) {
            val base = t * 3
            val i0 = mesh.indices[base]
            val i1 = mesh.indices[base + 1]
            val i2 = mesh.indices[base + 2]
            val orig = intArrayOf(i0, i1, i2)
            val keys = Array(3) { posKeyOf(mesh.vertices, orig[it]) }

            var cx = 0f; var cy = 0f; var cz = 0f
            var cu = 0f; var cv = 0f
            for (k in 0 until 3) {
                val p = orig[k] * 3
                cx += mesh.vertices[p]; cy += mesh.vertices[p + 1]; cz += mesh.vertices[p + 2]
                val up = orig[k] * 2
                if (up + 1 < mesh.uvs.size) {
                    cu += mesh.uvs[up]; cv += mesh.uvs[up + 1]
                }
            }
            cx /= 3f; cy /= 3f; cz /= 3f; cu /= 3f; cv /= 3f
            val fn = faceNormal(mesh.vertices, i0, i1, i2)

            for (k in 0 until 3) {
                val p = orig[k] * 3
                val up = orig[k] * 2
                val u = if (up + 1 < mesh.uvs.size) mesh.uvs[up] else 0f
                val v = if (up + 1 < mesh.uvs.size) mesh.uvs[up + 1] else 0f

                val newIdx = outVerts.size / 3
                outVerts.add3(
                    mesh.vertices[p] + (cx - mesh.vertices[p]) * f,
                    mesh.vertices[p + 1] + (cy - mesh.vertices[p + 1]) * f,
                    mesh.vertices[p + 2] + (cz - mesh.vertices[p + 2]) * f
                )
                outNorms.add3(fn[0], fn[1], fn[2])
                outUvs.add2(u + (cu - u) * f, v + (cv - v) * f)

                shrunkIndices[base + k] = newIdx
                cornerVerts.getOrPut(keys[k]) { ArrayList() }.add(newIdx)
            }

            val s0 = shrunkIndices[base]
            val s1 = shrunkIndices[base + 1]
            val s2 = shrunkIndices[base + 2]
            outInds.add3(s0, s1, s2)

            // Record directed edges for bevel bridge stitching
            val pairs = arrayOf(
                Triple(keys[0], keys[1], s0 to s1),
                Triple(keys[1], keys[2], s1 to s2),
                Triple(keys[2], keys[0], s2 to s0)
            )
            for ((ka, kb, svPair) in pairs) {
                val opposite = edgeMap.remove(kb to ka)
                if (opposite != null) {
                    val a1 = svPair.first
                    val b1 = svPair.second
                    val b2 = opposite.first
                    val a2 = opposite.second
                    outInds.add3(a1, a2, b2)
                    outInds.add3(a1, b2, b1)
                } else {
                    edgeMap[ka to kb] = svPair
                }
            }
        }

        // Fill corner polygons where 3+ shrunk vertices meet
        for ((_, list) in cornerVerts) {
            if (list.size < 3) continue
            var cx = 0f; var cy = 0f; var cz = 0f
            var nx = 0f; var ny = 0f; var nz = 0f
            for (vi in list) {
                val p = vi * 3
                cx += outVerts.data[p]; cy += outVerts.data[p + 1]; cz += outVerts.data[p + 2]
                nx += outNorms.data[p]; ny += outNorms.data[p + 1]; nz += outNorms.data[p + 2]
            }
            val inv = 1f / list.size
            cx *= inv; cy *= inv; cz *= inv
            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            if (nLen > 1e-8f) { nx /= nLen; ny /= nLen; nz /= nLen } else { nx = 0f; ny = 1f; nz = 0f }

            val upX = if (abs(ny) < 0.9f) 0f else 1f
            val upY = if (abs(ny) < 0.9f) 1f else 0f
            val upZ = 0f
            var tx = upY * nz - upZ * ny
            var ty = upZ * nx - upX * nz
            var tz = upX * ny - upY * nx
            val tLen = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-6f)
            tx /= tLen; ty /= tLen; tz /= tLen
            val bx = ny * tz - nz * ty
            val by = nz * tx - nx * tz
            val bz = nx * ty - ny * tx

            val sorted = list.sortedBy { vi ->
                val p = vi * 3
                val dx = outVerts.data[p] - cx
                val dy = outVerts.data[p + 1] - cy
                val dz = outVerts.data[p + 2] - cz
                val u = dx * tx + dy * ty + dz * tz
                val v = dx * bx + dy * by + dz * bz
                atan2(v, u)
            }
            val anchor = sorted[0]
            for (k in 1 until sorted.size - 1) {
                outInds.add3(anchor, sorted[k], sorted[k + 1])
            }
        }

        return MeshData(
            vertices = outVerts.toArray(),
            normals = outNorms.toArray(),
            uvs = outUvs.toArray(),
            indices = outInds.toArray(),
            revision = mesh.revision + 1
        ).recomputeNormals()
    }

    /**
     * Welds vertices within Euclidean [threshold] using a 3D spatial hash grid,
     * removes degenerate triangles, and recomputes normals.
     */
    fun mergeByDistance(mesh: MeshData, threshold: Float = 0.001f): MeshData {
        val vCount = mesh.vertexCount
        if (vCount == 0) return mesh.deepCopy()
        val eps = max(threshold, 1e-6f)
        val epsSq = eps * eps
        val invCell = 1f / eps

        data class Cell(val x: Int, val y: Int, val z: Int)
        val grid = HashMap<Cell, MutableList<Int>>()

        val clusterSumPos = ArrayList<FloatArray>()
        val clusterSumUv = ArrayList<FloatArray>()
        val clusterCount = ArrayList<Int>()
        val remap = IntArray(vCount)

        for (v in 0 until vCount) {
            val p = v * 3
            val vx = mesh.vertices[p]
            val vy = mesh.vertices[p + 1]
            val vz = mesh.vertices[p + 2]
            val u = if (v * 2 + 1 < mesh.uvs.size) mesh.uvs[v * 2] else 0f
            val uv = if (v * 2 + 1 < mesh.uvs.size) mesh.uvs[v * 2 + 1] else 0f

            val cx = floor(vx * invCell).toInt()
            val cy = floor(vy * invCell).toInt()
            val cz = floor(vz * invCell).toInt()

            var foundCluster = -1
            outer@ for (ox in -1..1) {
                for (oy in -1..1) {
                    for (oz in -1..1) {
                        val bucket = grid[Cell(cx + ox, cy + oy, cz + oz)] ?: continue
                        for (cid in bucket) {
                            val cnt = clusterCount[cid].toFloat()
                            val sum = clusterSumPos[cid]
                            val dx = vx - sum[0] / cnt
                            val dy = vy - sum[1] / cnt
                            val dz = vz - sum[2] / cnt
                            if (dx * dx + dy * dy + dz * dz <= epsSq) {
                                foundCluster = cid
                                break@outer
                            }
                        }
                    }
                }
            }

            if (foundCluster >= 0) {
                val sum = clusterSumPos[foundCluster]
                sum[0] += vx; sum[1] += vy; sum[2] += vz
                val uSum = clusterSumUv[foundCluster]
                uSum[0] += u; uSum[1] += uv
                clusterCount[foundCluster] += 1
                remap[v] = foundCluster
            } else {
                val cid = clusterCount.size
                clusterSumPos.add(floatArrayOf(vx, vy, vz))
                clusterSumUv.add(floatArrayOf(u, uv))
                clusterCount.add(1)
                grid.getOrPut(Cell(cx, cy, cz)) { ArrayList(2) }.add(cid)
                remap[v] = cid
            }
        }

        val newVCount = clusterCount.size
        val outVerts = FloatArray(newVCount * 3)
        val outNorms = FloatArray(newVCount * 3)
        val outUvs = FloatArray(newVCount * 2)
        for (cid in 0 until newVCount) {
            val inv = 1f / clusterCount[cid]
            val sp = clusterSumPos[cid]
            outVerts[cid * 3] = sp[0] * inv
            outVerts[cid * 3 + 1] = sp[1] * inv
            outVerts[cid * 3 + 2] = sp[2] * inv
            val su = clusterSumUv[cid]
            outUvs[cid * 2] = su[0] * inv
            outUvs[cid * 2 + 1] = su[1] * inv
        }

        val outInds = ArrayList<Int>(mesh.indices.size)
        var i = 0
        while (i + 2 < mesh.indices.size) {
            val a = remap[mesh.indices[i]]
            val b = remap[mesh.indices[i + 1]]
            val c = remap[mesh.indices[i + 2]]
            i += 3
            if (a != b && b != c && c != a) {
                outInds.add(a); outInds.add(b); outInds.add(c)
            }
        }

        return MeshData(
            vertices = outVerts,
            normals = outNorms,
            uvs = outUvs,
            indices = outInds.toIntArray()
        ).recomputeNormals()
    }

    /**
     * Reverses triangle winding order and negates all vertex normals.
     */
    fun flipNormals(mesh: MeshData): MeshData {
        val outInds = mesh.indices.copyOf()
        var i = 0
        while (i + 2 < outInds.size) {
            val tmp = outInds[i + 1]
            outInds[i + 1] = outInds[i + 2]
            outInds[i + 2] = tmp
            i += 3
        }
        val outNorms = FloatArray(mesh.normals.size) { idx -> -mesh.normals[idx] }
        return mesh.copy(normals = outNorms, indices = outInds)
    }

    /**
     * Mirrors [mesh] across [axis] with corrected winding. When [mergeOriginal] is true,
     * combines the original mesh and its mirrored counterpart into a single mesh.
     */
    fun mirrorMesh(mesh: MeshData, axis: Axis, mergeOriginal: Boolean = true): MeshData {
        val vCount = mesh.vertexCount
        val iCount = mesh.indices.size

        val mirroredVerts = mesh.vertices.copyOf()
        val mirroredNorms = mesh.normals.copyOf()
        val axisOffset = when (axis) {
            Axis.X -> 0
            Axis.Y -> 1
            Axis.Z -> 2
        }
        for (v in 0 until vCount) {
            val p = v * 3 + axisOffset
            mirroredVerts[p] = -mirroredVerts[p]
            mirroredNorms[p] = -mirroredNorms[p]
        }

        val mirroredInds = mesh.indices.copyOf()
        var i = 0
        while (i + 2 < iCount) {
            val tmp = mirroredInds[i + 1]
            mirroredInds[i + 1] = mirroredInds[i + 2]
            mirroredInds[i + 2] = tmp
            i += 3
        }

        if (!mergeOriginal) {
            return MeshData(
                vertices = mirroredVerts,
                normals = mirroredNorms,
                uvs = mesh.uvs.copyOf(),
                indices = mirroredInds
            ).recomputeNormals()
        }

        val combinedVerts = FloatArray(mesh.vertices.size * 2)
        mesh.vertices.copyInto(combinedVerts, 0)
        mirroredVerts.copyInto(combinedVerts, mesh.vertices.size)

        val combinedNorms = FloatArray(mesh.normals.size * 2)
        mesh.normals.copyInto(combinedNorms, 0)
        mirroredNorms.copyInto(combinedNorms, mesh.normals.size)

        val combinedUvs = FloatArray(mesh.uvs.size * 2)
        mesh.uvs.copyInto(combinedUvs, 0)
        mesh.uvs.copyInto(combinedUvs, mesh.uvs.size)

        val combinedInds = IntArray(iCount * 2)
        mesh.indices.copyInto(combinedInds, 0)
        for (k in 0 until iCount) {
            combinedInds[iCount + k] = mirroredInds[k] + vCount
        }

        return MeshData(
            vertices = combinedVerts,
            normals = combinedNorms,
            uvs = combinedUvs,
            indices = combinedInds
        ).recomputeNormals()
    }

    /**
     * Duplicates [mesh] [count] times, translating copy k by k * [offset].
     */
    fun arrayDuplicate(mesh: MeshData, count: Int, offset: Vec3): MeshData {
        val copies = max(1, count)
        if (copies == 1) return mesh.deepCopy()

        val vCount = mesh.vertexCount
        val iCount = mesh.indices.size
        val outVerts = FloatArray(mesh.vertices.size * copies)
        val outNorms = FloatArray(mesh.normals.size * copies)
        val outUvs = FloatArray(mesh.uvs.size * copies)
        val outInds = IntArray(iCount * copies)

        for (c in 0 until copies) {
            val dx = offset.x * c
            val dy = offset.y * c
            val dz = offset.z * c
            val vBase = c * mesh.vertices.size
            for (v in 0 until vCount) {
                val src = v * 3
                val dst = vBase + src
                outVerts[dst] = mesh.vertices[src] + dx
                outVerts[dst + 1] = mesh.vertices[src + 1] + dy
                outVerts[dst + 2] = mesh.vertices[src + 2] + dz
            }
            mesh.normals.copyInto(outNorms, c * mesh.normals.size)
            mesh.uvs.copyInto(outUvs, c * mesh.uvs.size)

            val iBase = c * iCount
            val vOffset = c * vCount
            for (k in 0 until iCount) {
                outInds[iBase + k] = mesh.indices[k] + vOffset
            }
        }

        return MeshData(
            vertices = outVerts,
            normals = outNorms,
            uvs = outUvs,
            indices = outInds
        )
    }

    /**
     * Generates UV coordinates using BOX (tri-planar), PLANAR (top-down XZ), or SPHERICAL projection.
     */
    fun applyUvProjection(mesh: MeshData, mode: UvProjectionMode): MeshData {
        val vCount = mesh.vertexCount
        if (vCount == 0) return mesh.deepCopy()

        val aabb = mesh.computeAABB()
        val sizeX = max(aabb.max.x - aabb.min.x, 1e-5f)
        val sizeY = max(aabb.max.y - aabb.min.y, 1e-5f)
        val sizeZ = max(aabb.max.z - aabb.min.z, 1e-5f)
        val centerX = (aabb.min.x + aabb.max.x) * 0.5f
        val centerY = (aabb.min.y + aabb.max.y) * 0.5f
        val centerZ = (aabb.min.z + aabb.max.z) * 0.5f

        val outUvs = FloatArray(vCount * 2)
        for (v in 0 until vCount) {
            val p = v * 3
            val x = mesh.vertices[p]
            val y = mesh.vertices[p + 1]
            val z = mesh.vertices[p + 2]

            when (mode) {
                UvProjectionMode.PLANAR -> {
                    outUvs[v * 2] = (x - aabb.min.x) / sizeX
                    outUvs[v * 2 + 1] = (z - aabb.min.z) / sizeZ
                }
                UvProjectionMode.BOX -> {
                    val ax = abs(mesh.normals[p])
                    val ay = abs(mesh.normals[p + 1])
                    val az = abs(mesh.normals[p + 2])
                    when {
                        ax >= ay && ax >= az -> {
                            outUvs[v * 2] = (z - aabb.min.z) / sizeZ
                            outUvs[v * 2 + 1] = (y - aabb.min.y) / sizeY
                        }
                        ay >= ax && ay >= az -> {
                            outUvs[v * 2] = (x - aabb.min.x) / sizeX
                            outUvs[v * 2 + 1] = (z - aabb.min.z) / sizeZ
                        }
                        else -> {
                            outUvs[v * 2] = (x - aabb.min.x) / sizeX
                            outUvs[v * 2 + 1] = (y - aabb.min.y) / sizeY
                        }
                    }
                }
                UvProjectionMode.SPHERICAL -> {
                    val dx = x - centerX
                    val dy = y - centerY
                    val dz = z - centerZ
                    val r = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-6f)
                    outUvs[v * 2] = 0.5f + atan2(dz, dx) / TWO_PI
                    outUvs[v * 2 + 1] = 0.5f - asin((dy / r).coerceIn(-1f, 1f)) / PI.toFloat()
                }
            }
        }
        return mesh.copy(uvs = outUvs)
    }

    /**
     * Applies a sculpt brush dab centered at [localHit] in mesh-local space.
     * Delegates to [NativeMeshEngine]'s C++17 BVH 14-brush sculpt engine with pure-Kotlin parity fallback.
     */
    fun applySculptStroke(
        mesh: MeshData,
        localHit: Vec3,
        brush: SculptBrush,
        radius: Float,
        strength: Float,
        invert: Boolean = false,
        symmetryX: Boolean = false,
        symmetryY: Boolean = false,
        symmetryZ: Boolean = false,
        falloff: SculptFalloff = SculptFalloff.SMOOTH,
        dragDelta: Vec3 = Vec3.ZERO,
        hitNormal: Vec3 = Vec3.UP,
        radialSymmetry: Int = 1,
        frontFacesOnly: Boolean = false,
        autoSmoothStrength: Float = 0f
    ): MeshData {
        val vCount = mesh.vertexCount
        if (vCount == 0 || radius <= 1e-6f || abs(strength) <= 1e-6f) return mesh.deepCopy()

        val symFlags =
            (if (symmetryX) NativeMeshEngine.SYM_X else 0) or
            (if (symmetryY) NativeMeshEngine.SYM_Y else 0) or
            (if (symmetryZ) NativeMeshEngine.SYM_Z else 0)

        val handle = NativeMeshEngine.createSculptSession(
            vertices = mesh.vertices,
            indices = mesh.indices,
            normals = mesh.normals,
            mask = mesh.sculptMask
        )
        if (handle == 0L) return mesh.deepCopy()

        return try {
            NativeMeshEngine.beginSculptStroke(
                handle = handle,
                hx = localHit.x, hy = localHit.y, hz = localHit.z,
                nx = hitNormal.x, ny = hitNormal.y, nz = hitNormal.z,
                brushType = brush.nativeId,
                radius = radius,
                falloffType = falloff.nativeId,
                symmetryFlags = symFlags,
                radialCount = radialSymmetry.coerceIn(1, 8),
                frontFacesOnly = frontFacesOnly
            )
            NativeMeshEngine.applySculptDab(
                handle = handle,
                hx = localHit.x, hy = localHit.y, hz = localHit.z,
                dx = dragDelta.x, dy = dragDelta.y, dz = dragDelta.z,
                nx = hitNormal.x, ny = hitNormal.y, nz = hitNormal.z,
                brushType = brush.nativeId,
                radius = radius,
                strength = strength,
                falloffType = falloff.nativeId,
                invert = invert,
                symmetryFlags = symFlags,
                radialCount = radialSymmetry.coerceIn(1, 8),
                frontFacesOnly = frontFacesOnly,
                autoSmoothStrength = autoSmoothStrength
            )
            NativeMeshEngine.endSculptStroke(handle)
            val outV = FloatArray(mesh.vertices.size)
            val outN = FloatArray(mesh.normals.size)
            val outM = if (brush == SculptBrush.MASK || mesh.sculptMask != null) FloatArray(vCount) else null
            NativeMeshEngine.copySessionData(handle, outV, outN, outM)
            mesh.copy(
                vertices = outV,
                normals = outN,
                sculptMask = outM,
                revision = mesh.revision + 1
            )
        } finally {
            NativeMeshEngine.destroySculptSession(handle)
        }
    }

    /**
     * Applies volume-preserving global Taubin smoothing (positive lambda pass followed by negative mu pass).
     */
    fun taubinSmooth(
        mesh: MeshData,
        lambda: Float = 0.5f,
        mu: Float = -0.53f,
        iterations: Int = 3
    ): MeshData {
        val vCount = mesh.vertexCount
        if (vCount < 3 || mesh.triangleCount == 0 || iterations <= 0) return mesh.deepCopy()
        val handle = NativeMeshEngine.createSculptSession(
            vertices = mesh.vertices,
            indices = mesh.indices,
            normals = mesh.normals,
            mask = mesh.sculptMask
        )
        if (handle == 0L) return mesh.deepCopy()
        return try {
            NativeMeshEngine.taubinSmoothSession(handle, lambda, mu, iterations.coerceIn(1, 20))
            val outV = FloatArray(mesh.vertices.size)
            val outN = FloatArray(mesh.normals.size)
            NativeMeshEngine.copySessionData(handle, outV, outN, null)
            mesh.copy(vertices = outV, normals = outN, revision = mesh.revision + 1)
        } finally {
            NativeMeshEngine.destroySculptSession(handle)
        }
    }

    /**
     * Fast spatial-grid vertex-clustering decimation targeting approximately [targetRatio] of triangles.
     */
    fun decimateMesh(mesh: MeshData, targetRatio: Float = 0.5f): MeshData {
        val vCount = mesh.vertexCount
        val triCount = mesh.triangleCount
        if (vCount < 4 || triCount < 4) return mesh.deepCopy()

        val ratio = targetRatio.coerceIn(0.1f, 0.95f)
        val aabb = mesh.cachedAABB
        val extX = max(aabb.max.x - aabb.min.x, 1e-4f)
        val extY = max(aabb.max.y - aabb.min.y, 1e-4f)
        val extZ = max(aabb.max.z - aabb.min.z, 1e-4f)
        val maxExt = max(extX, max(extY, extZ))

        // Estimate grid resolution from target vertex count relative to bounding-box volume ratio
        val targetVerts = max(4, (vCount * ratio).roundToInt())
        val volRatio = ((extX * extY * extZ) / (maxExt * maxExt * maxExt)).coerceIn(0.02f, 1.0f)
        val gridDim = kotlin.math.cbrt(targetVerts.toDouble() / volRatio).coerceIn(3.0, 256.0).toFloat()
        val cellSize = (maxExt / gridDim).coerceAtLeast(1e-4f)
        val invCell = 1f / cellSize

        val clusterMap = HashMap<PosKey, Int>(targetVerts * 2)
        val remap = IntArray(vCount)
        val sumPos = FloatBuf(initialCapacity = targetVerts * 3)
        val sumUv = FloatBuf(initialCapacity = targetVerts * 2)
        val sumMask = FloatBuf(initialCapacity = targetVerts)
        val counts = IntBuf(initialCapacity = targetVerts)
        val hasMask = mesh.sculptMask != null

        for (v in 0 until vCount) {
            val p = v * 3
            val x = mesh.vertices[p]
            val y = mesh.vertices[p + 1]
            val z = mesh.vertices[p + 2]
            val key = PosKey(
                floor((x - aabb.min.x) * invCell).toInt(),
                floor((y - aabb.min.y) * invCell).toInt(),
                floor((z - aabb.min.z) * invCell).toInt()
            )
            val u = if (v * 2 + 1 < mesh.uvs.size) mesh.uvs[v * 2] else 0f
            val uv = if (v * 2 + 1 < mesh.uvs.size) mesh.uvs[v * 2 + 1] else 0f
            val mv = if (hasMask && v < mesh.sculptMask!!.size) mesh.sculptMask[v] else 0f

            val cid = clusterMap[key]
            if (cid == null) {
                val newId = counts.size
                clusterMap[key] = newId
                sumPos.add3(x, y, z)
                sumUv.add2(u, uv)
                sumMask.add(mv)
                counts.add(1)
                remap[v] = newId
            } else {
                sumPos.data[cid * 3] += x
                sumPos.data[cid * 3 + 1] += y
                sumPos.data[cid * 3 + 2] += z
                sumUv.data[cid * 2] += u
                sumUv.data[cid * 2 + 1] += uv
                sumMask.data[cid] += mv
                counts.data[cid] += 1
                remap[v] = cid
            }
        }

        val outInds = IntBuf(initialCapacity = mesh.indices.size)
        var t = 0
        while (t + 2 < mesh.indices.size) {
            val a = remap[mesh.indices[t]]
            val b = remap[mesh.indices[t + 1]]
            val c = remap[mesh.indices[t + 2]]
            t += 3
            if (a != b && b != c && c != a) {
                outInds.add3(a, b, c)
            }
        }
        if (outInds.size < 3) return mesh.deepCopy()

        val newVCount = counts.size
        val outVerts = FloatArray(newVCount * 3)
        val outUvs = FloatArray(newVCount * 2)
        val outMask = if (hasMask) FloatArray(newVCount) else null
        for (cid in 0 until newVCount) {
            val inv = 1f / counts.data[cid]
            outVerts[cid * 3] = sumPos.data[cid * 3] * inv
            outVerts[cid * 3 + 1] = sumPos.data[cid * 3 + 1] * inv
            outVerts[cid * 3 + 2] = sumPos.data[cid * 3 + 2] * inv
            outUvs[cid * 2] = sumUv.data[cid * 2] * inv
            outUvs[cid * 2 + 1] = sumUv.data[cid * 2 + 1] * inv
            if (outMask != null) outMask[cid] = (sumMask.data[cid] * inv).coerceIn(0f, 1f)
        }

        return MeshData(
            vertices = outVerts,
            normals = FloatArray(outVerts.size),
            uvs = outUvs,
            indices = outInds.toArray(),
            sculptMask = outMask,
            revision = mesh.revision + 1
        ).recomputeNormals()
    }

    /**
     * Shifts vertices so the bounding-box center sits at local origin and returns the offset
     * to apply to the node's transform position so the object stays put in world space.
     */
    fun centerPivot(mesh: MeshData): Pair<MeshData, Vec3> {
        if (mesh.vertexCount == 0) return mesh.deepCopy() to Vec3.ZERO
        val aabb = mesh.cachedAABB
        val cx = (aabb.min.x + aabb.max.x) * 0.5f
        val cy = (aabb.min.y + aabb.max.y) * 0.5f
        val cz = (aabb.min.z + aabb.max.z) * 0.5f
        val outVerts = FloatArray(mesh.vertices.size)
        var i = 0
        while (i + 2 < mesh.vertices.size) {
            outVerts[i] = mesh.vertices[i] - cx
            outVerts[i + 1] = mesh.vertices[i + 1] - cy
            outVerts[i + 2] = mesh.vertices[i + 2] - cz
            i += 3
        }
        return mesh.copy(vertices = outVerts, revision = mesh.revision + 1) to Vec3(cx, cy, cz)
    }

    /**
     * Symmetrizes [mesh] across [axis] by keeping the selected side and mirroring it with
     * corrected winding so asymmetrical sculpt edits can be snapped back to symmetry.
     */
    fun symmetrizeMesh(
        mesh: MeshData,
        axis: Axis = Axis.X,
        positiveToNegative: Boolean = true
    ): MeshData {
        val triCount = mesh.triangleCount
        if (triCount == 0) return mesh.deepCopy()
        val comp = when (axis) {
            Axis.X -> 0
            Axis.Y -> 1
            Axis.Z -> 2
        }
        val sign = if (positiveToNegative) 1f else -1f
        val halfVerts = FloatBuf(initialCapacity = mesh.vertices.size)
        val halfNorms = FloatBuf(initialCapacity = mesh.normals.size)
        val halfUvs = FloatBuf(initialCapacity = mesh.uvs.size)
        val halfInds = IntBuf(initialCapacity = mesh.indices.size)
        val halfMask = if (mesh.sculptMask != null) FloatBuf(initialCapacity = mesh.vertexCount) else null
        val remap = IntArray(mesh.vertexCount) { -1 }

        fun copyVert(v: Int): Int {
            val existing = remap[v]
            if (existing >= 0) return existing
            val ni = halfVerts.size / 3
            val p = v * 3
            var x = mesh.vertices[p]; var y = mesh.vertices[p + 1]; var z = mesh.vertices[p + 2]
            // Snap vertices right near the symmetry plane onto 0
            if (comp == 0 && abs(x) < 1e-3f) x = 0f
            if (comp == 1 && abs(y) < 1e-3f) y = 0f
            if (comp == 2 && abs(z) < 1e-3f) z = 0f
            halfVerts.add3(x, y, z)
            halfNorms.add3(mesh.normals[p], mesh.normals[p + 1], mesh.normals[p + 2])
            val up = v * 2
            halfUvs.add2(
                if (up < mesh.uvs.size) mesh.uvs[up] else 0f,
                if (up + 1 < mesh.uvs.size) mesh.uvs[up + 1] else 0f
            )
            halfMask?.add(if (v < mesh.sculptMask!!.size) mesh.sculptMask[v] else 0f)
            remap[v] = ni
            return ni
        }

        for (t in 0 until triCount) {
            val tb = t * 3
            val i0 = mesh.indices[tb]; val i1 = mesh.indices[tb + 1]; val i2 = mesh.indices[tb + 2]
            val c = (mesh.vertices[i0 * 3 + comp] + mesh.vertices[i1 * 3 + comp] + mesh.vertices[i2 * 3 + comp]) / 3f
            if (c * sign >= -1e-4f) {
                halfInds.add3(copyVert(i0), copyVert(i1), copyVert(i2))
            }
        }
        if (halfInds.size < 3) return mesh.deepCopy()

        val halfMesh = MeshData(
            vertices = halfVerts.toArray(),
            normals = halfNorms.toArray(),
            uvs = halfUvs.toArray(),
            indices = halfInds.toArray(),
            sculptMask = halfMask?.toArray(),
            revision = mesh.revision + 1
        )
        return mirrorMesh(halfMesh, axis = axis, mergeOriginal = true)
    }
}

