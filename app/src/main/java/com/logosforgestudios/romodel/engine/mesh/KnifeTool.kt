package com.logosforgestudios.romodel.engine.mesh

import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.scene.MeshData
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Knife Tool: cuts mesh geometry along a user-defined line (start → end) in local mesh space.
 *
 * Usage:
 *   val result = KnifeTool.cut(mesh, Vec3(-1f, 0f, 0f), Vec3(1f, 0f, 0f))
 *
 * - Triangles fully on one side are kept intact.
 * - Triangles that the knife plane crosses are split at the intersection edge.
 * - The cut plane normal is derived from the knife direction and the view-up axis (Y).
 * - Returns a new MeshData with normals recomputed.
 */
object KnifeTool {

    /**
     * Cuts [mesh] along the plane that contains the line [start]→[end] and
     * whose normal is perpendicular to that line within the XZ plane.
     *
     * @param planeUp  Secondary up vector used to compute the cut plane normal (default Y).
     */
    fun cut(
        mesh: MeshData,
        start: Vec3,
        end: Vec3,
        planeUp: Vec3 = Vec3(0f, 1f, 0f)
    ): MeshData {
        val dir = (end - start).normalized()
        if (dir.lengthSquared() < 1e-10f) return mesh.deepCopy()

        // Plane normal = dir × up, then normalise
        var nx = dir.y * planeUp.z - dir.z * planeUp.y
        var ny = dir.z * planeUp.x - dir.x * planeUp.z
        var nz = dir.x * planeUp.y - dir.y * planeUp.x
        val nLen = sqrt(nx * nx + ny * ny + nz * nz)
        if (nLen < 1e-8f) return mesh.deepCopy()
        nx /= nLen; ny /= nLen; nz /= nLen

        // Plane equation: dot(N, P - start) = 0
        val pd = nx * start.x + ny * start.y + nz * start.z

        fun signedDist(vIdx: Int): Float {
            val b = vIdx * 3
            return nx * mesh.vertices[b] + ny * mesh.vertices[b + 1] + nz * mesh.vertices[b + 2] - pd
        }

        val outVerts = mesh.vertices.toMutableList()
        val outNorms = mesh.normals.toMutableList()
        val outUvs  = mesh.uvs.toMutableList()
        val outInds = ArrayList<Int>(mesh.indices.size + 128)

        // Edge-midpoint cache: canonical key (lo,hi) → new vertex index
        val edgeCache = HashMap<Long, Int>()

        fun edgeKey(a: Int, b: Int): Long {
            val lo = minOf(a, b).toLong()
            val hi = maxOf(a, b).toLong()
            return (lo shl 32) or hi
        }

        fun interpolatedVertex(aIdx: Int, bIdx: Int): Int {
            val key = edgeKey(aIdx, bIdx)
            edgeCache[key]?.let { return it }

            val da = signedDist(aIdx)
            val db = signedDist(bIdx)
            val denom = db - da
            val t = if (abs(denom) < 1e-8f) 0.5f else (-da / denom).coerceIn(0f, 1f)

            val newIdx = outVerts.size / 3
            val pa = aIdx * 3; val pb = bIdx * 3
            outVerts.add(outVerts[pa] + (outVerts[pb] - outVerts[pa]) * t)
            outVerts.add(outVerts[pa + 1] + (outVerts[pb + 1] - outVerts[pa + 1]) * t)
            outVerts.add(outVerts[pa + 2] + (outVerts[pb + 2] - outVerts[pa + 2]) * t)

            if (pa < outNorms.size && pb < outNorms.size) {
                outNorms.add(outNorms[pa] + (outNorms[pb] - outNorms[pa]) * t)
                outNorms.add(outNorms[pa + 1] + (outNorms[pb + 1] - outNorms[pa + 1]) * t)
                outNorms.add(outNorms[pa + 2] + (outNorms[pb + 2] - outNorms[pa + 2]) * t)
            } else {
                outNorms.add(0f); outNorms.add(1f); outNorms.add(0f)
            }

            val ua = aIdx * 2; val ub = bIdx * 2
            if (ua + 1 < outUvs.size && ub + 1 < outUvs.size) {
                outUvs.add(outUvs[ua] + (outUvs[ub] - outUvs[ua]) * t)
                outUvs.add(outUvs[ua + 1] + (outUvs[ub + 1] - outUvs[ua + 1]) * t)
            } else {
                outUvs.add(0f); outUvs.add(0f)
            }

            edgeCache[key] = newIdx
            return newIdx
        }

        val triCount = mesh.triangleCount
        val vCount = mesh.vertexCount
        val EPS = 1e-5f

        for (f in 0 until triCount) {
            val base = f * 3
            val i0 = mesh.indices[base]
            val i1 = mesh.indices[base + 1]
            val i2 = mesh.indices[base + 2]
            if (i0 !in 0 until vCount || i1 !in 0 until vCount || i2 !in 0 until vCount) continue

            val d0 = signedDist(i0)
            val d1 = signedDist(i1)
            val d2 = signedDist(i2)

            val s0 = if (d0 > EPS) 1 else if (d0 < -EPS) -1 else 0
            val s1 = if (d1 > EPS) 1 else if (d1 < -EPS) -1 else 0
            val s2 = if (d2 > EPS) 1 else if (d2 < -EPS) -1 else 0

            // All on same side — keep as-is
            if (s0 >= 0 && s1 >= 0 && s2 >= 0) {
                outInds.add(i0); outInds.add(i1); outInds.add(i2); continue
            }
            if (s0 <= 0 && s1 <= 0 && s2 <= 0) {
                outInds.add(i0); outInds.add(i1); outInds.add(i2); continue
            }

            // Triangle straddles plane — triangulate both halves
            val tris = listOf(i0 to d0, i1 to d1, i2 to d2)
            splitTriangleByPlane(tris, outInds, ::interpolatedVertex, EPS)
        }

        return MeshData(
            vertices = outVerts.toFloatArray(),
            normals  = outNorms.toFloatArray(),
            uvs      = outUvs.toFloatArray(),
            indices  = outInds.toIntArray()
        ).recomputeNormals()
    }

    /**
     * Splits one triangle (given as 3 (vertexIndex, signedDist) pairs) by the knife plane
     * and appends the resulting sub-triangles to [outInds].
     */
    private fun splitTriangleByPlane(
        verts: List<Pair<Int, Float>>,
        outInds: MutableList<Int>,
        interpolate: (Int, Int) -> Int,
        eps: Float
    ) {
        val pos = verts.filter { it.second >= -eps }
        val neg = verts.filter { it.second < -eps }

        // Collect vertices on each side + the cut edge intersections
        fun buildSide(sideVerts: List<Pair<Int, Float>>, otherVerts: List<Pair<Int, Float>>): List<Int> {
            val poly = ArrayList<Int>()
            for (sv in sideVerts) {
                poly.add(sv.first)
            }
            // Insert cut points on edges from sideVerts to otherVerts
            for (sv in sideVerts) {
                for (ov in otherVerts) {
                    // Only add once per crossing edge
                    if (sv.second * ov.second < 0f || (abs(sv.second) > eps && abs(ov.second) < eps)) {
                        val mid = interpolate(sv.first, ov.first)
                        if (!poly.contains(mid)) poly.add(mid)
                    }
                }
            }
            return poly
        }

        fun fanTriangulate(poly: List<Int>) {
            if (poly.size < 3) return
            val anchor = poly[0]
            for (k in 1 until poly.size - 1) {
                outInds.add(anchor)
                outInds.add(poly[k])
                outInds.add(poly[k + 1])
            }
        }

        fanTriangulate(buildSide(pos, neg))
        fanTriangulate(buildSide(neg, pos))
    }
}
