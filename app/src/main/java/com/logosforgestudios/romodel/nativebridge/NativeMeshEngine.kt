package com.logosforgestudios.romodel.nativebridge

import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * JNI bridge to the `romodel_native` C++17 BVH & 14-brush sculpting library with
 * deterministic pure-Kotlin fallbacks for host unit tests and Compose previews.
 */
object NativeMeshEngine {

    // Brush IDs synchronized with romodel_native.cpp & SculptBrush enum
    const val BRUSH_GRAB: Int = 0
    const val BRUSH_INFLATE: Int = 1
    const val BRUSH_SMOOTH: Int = 2
    const val BRUSH_CREASE: Int = 3
    const val BRUSH_FLATTEN: Int = 4
    const val BRUSH_DRAW: Int = 5
    const val BRUSH_CLAY: Int = 6
    const val BRUSH_CLAY_STRIPS: Int = 7
    const val BRUSH_PINCH: Int = 8
    const val BRUSH_SCRAPE: Int = 9
    const val BRUSH_LAYER: Int = 10
    const val BRUSH_TWIST: Int = 11
    const val BRUSH_SNAKE_HOOK: Int = 12
    const val BRUSH_MASK: Int = 13

    // Falloff IDs synchronized with romodel_native.cpp & SculptFalloff enum
    const val FALLOFF_SMOOTH: Int = 0
    const val FALLOFF_SHARP: Int = 1
    const val FALLOFF_CONSTANT: Int = 2
    const val FALLOFF_LINEAR: Int = 3
    const val FALLOFF_ROOT: Int = 4
    const val FALLOFF_SPHERE: Int = 5

    // Symmetry bit flags
    const val SYM_X: Int = 1 shl 0
    const val SYM_Y: Int = 1 shl 1
    const val SYM_Z: Int = 1 shl 2

    private val nextFallbackHandle = AtomicLong(-1L)
    private val fallbackSessions = ConcurrentHashMap<Long, KotlinSculptSession>()

    @Volatile
    var isNativeLoaded: Boolean = false

    init {
        isNativeLoaded = try {
            System.loadLibrary("romodel_native")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    // -------------------------------------------------------------------------
    // Exact JNI declarations matching romodel_native.cpp
    // -------------------------------------------------------------------------

    external fun nativeGetEngineInfo(): String

    external fun nativeSelfTest(): Boolean

    external fun nativeRecomputeNormals(vertices: FloatArray, indices: IntArray): FloatArray

    external fun nativeRaycastMesh(
        rayOrigin: FloatArray,
        rayDir: FloatArray,
        vertices: FloatArray,
        indices: IntArray
    ): Float

    external fun nativeApplySculptBrush(
        vertices: FloatArray,
        normals: FloatArray,
        hitPos: FloatArray,
        brushType: Int,
        radius: Float,
        strength: Float
    ): FloatArray

    external fun nativeCreateSculptSession(
        vertices: FloatArray,
        indices: IntArray,
        normals: FloatArray?,
        mask: FloatArray?
    ): Long

    external fun nativeDestroySculptSession(handle: Long)

    external fun nativeUpdateSculptMesh(
        handle: Long,
        vertices: FloatArray,
        normals: FloatArray?,
        mask: FloatArray?
    )

    external fun nativeBeginSculptStroke(
        handle: Long,
        hx: Float, hy: Float, hz: Float,
        nx: Float, ny: Float, nz: Float,
        brushType: Int,
        radius: Float,
        falloffType: Int,
        symmetryFlags: Int,
        radialCount: Int,
        frontFacesOnly: Boolean
    )

    external fun nativeApplySculptDab(
        handle: Long,
        hx: Float, hy: Float, hz: Float,
        dx: Float, dy: Float, dz: Float,
        nx: Float, ny: Float, nz: Float,
        brushType: Int,
        radius: Float,
        strength: Float,
        falloffType: Int,
        invert: Boolean,
        symmetryFlags: Int,
        radialCount: Int,
        frontFacesOnly: Boolean,
        autoSmoothStrength: Float
    ): Int

    external fun nativeEndSculptStroke(handle: Long)

    external fun nativeRaycastSession(
        handle: Long,
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        outHit8: FloatArray
    ): Boolean

    external fun nativeCopySessionData(
        handle: Long,
        outVertices: FloatArray?,
        outNormals: FloatArray?,
        outMask: FloatArray?
    )

    external fun nativeClearMask(handle: Long)

    external fun nativeInvertMask(handle: Long)

    external fun nativeSmoothMask(handle: Long, iterations: Int)

    external fun nativeTaubinSmoothSession(
        handle: Long,
        lambda: Float,
        mu: Float,
        iterations: Int
    )

    external fun nativeCopySessionToDirectBuffers(
        handle: Long,
        posByteBuf: ByteBuffer?,
        normByteBuf: ByteBuffer?,
        maskByteBuf: ByteBuffer?
    ): Boolean

    // -------------------------------------------------------------------------
    // Safe public API with pure-Kotlin fallbacks
    // -------------------------------------------------------------------------

    fun getEngineInfo(): String {
        if (isNativeLoaded) {
            try {
                return nativeGetEngineInfo()
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return "RoModel NativeMeshEngine Kotlin-Fallback (14-Brush Sculpt) | JVM=${System.getProperty("java.vm.name") ?: "unknown"}"
    }

    fun selfTest(): Boolean {
        if (isNativeLoaded) {
            try {
                return nativeSelfTest()
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return fallbackSelfTest()
    }

    fun recomputeNormals(vertices: FloatArray, indices: IntArray): FloatArray {
        if (isNativeLoaded) {
            try {
                return nativeRecomputeNormals(vertices, indices)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return fallbackRecomputeNormals(vertices, indices)
    }

    fun raycastMesh(
        rayOrigin: FloatArray,
        rayDir: FloatArray,
        vertices: FloatArray,
        indices: IntArray
    ): Float {
        if (isNativeLoaded) {
            try {
                return nativeRaycastMesh(rayOrigin, rayDir, vertices, indices)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return fallbackRaycastMesh(rayOrigin, rayDir, vertices, indices)
    }

    fun applySculptBrush(
        vertices: FloatArray,
        normals: FloatArray,
        hitPos: FloatArray,
        brushType: Int,
        radius: Float,
        strength: Float
    ): FloatArray {
        if (isNativeLoaded) {
            try {
                return nativeApplySculptBrush(vertices, normals, hitPos, brushType, radius, strength)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return fallbackApplySculptBrush(vertices, normals, hitPos, brushType, radius, strength)
    }

    fun createSculptSession(
        vertices: FloatArray,
        indices: IntArray,
        normals: FloatArray? = null,
        mask: FloatArray? = null
    ): Long {
        if (vertices.size < 9 || vertices.size % 3 != 0 || indices.size < 3) return 0L
        if (isNativeLoaded) {
            try {
                val ptr = nativeCreateSculptSession(vertices, indices, normals, mask)
                if (ptr != 0L) return ptr
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        val id = nextFallbackHandle.getAndDecrement()
        fallbackSessions[id] = KotlinSculptSession(vertices, indices, normals, mask)
        return id
    }

    fun destroySculptSession(handle: Long) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions.remove(handle)
            return
        }
        if (isNativeLoaded) {
            try {
                nativeDestroySculptSession(handle)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun updateSculptMesh(
        handle: Long,
        vertices: FloatArray,
        normals: FloatArray? = null,
        mask: FloatArray? = null
    ) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.updateState(vertices, normals, mask)
            return
        }
        if (isNativeLoaded) {
            try {
                nativeUpdateSculptMesh(handle, vertices, normals, mask)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun beginSculptStroke(
        handle: Long,
        hx: Float, hy: Float, hz: Float,
        nx: Float, ny: Float, nz: Float,
        brushType: Int,
        radius: Float,
        falloffType: Int,
        symmetryFlags: Int,
        radialCount: Int,
        frontFacesOnly: Boolean
    ) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.beginStroke(
                hx, hy, hz, nx, ny, nz, brushType, radius, falloffType,
                symmetryFlags, radialCount, frontFacesOnly
            )
            return
        }
        if (isNativeLoaded) {
            try {
                nativeBeginSculptStroke(
                    handle, hx, hy, hz, nx, ny, nz, brushType, radius,
                    falloffType, symmetryFlags, radialCount, frontFacesOnly
                )
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun applySculptDab(
        handle: Long,
        hx: Float, hy: Float, hz: Float,
        dx: Float, dy: Float, dz: Float,
        nx: Float, ny: Float, nz: Float,
        brushType: Int,
        radius: Float,
        strength: Float,
        falloffType: Int,
        invert: Boolean,
        symmetryFlags: Int,
        radialCount: Int,
        frontFacesOnly: Boolean,
        autoSmoothStrength: Float
    ): Int {
        if (handle == 0L) return 0
        if (handle < 0L) {
            return fallbackSessions[handle]?.applyDab(
                hx, hy, hz, dx, dy, dz, nx, ny, nz, brushType, radius, strength,
                falloffType, invert, symmetryFlags, radialCount, frontFacesOnly, autoSmoothStrength
            ) ?: 0
        }
        if (isNativeLoaded) {
            try {
                return nativeApplySculptDab(
                    handle, hx, hy, hz, dx, dy, dz, nx, ny, nz, brushType, radius, strength,
                    falloffType, invert, symmetryFlags, radialCount, frontFacesOnly, autoSmoothStrength
                )
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return 0
    }

    fun endSculptStroke(handle: Long) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.endStroke()
            return
        }
        if (isNativeLoaded) {
            try {
                nativeEndSculptStroke(handle)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun raycastSession(
        handle: Long,
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        outHit8: FloatArray
    ): Boolean {
        if (handle == 0L || outHit8.size < 8) return false
        if (handle < 0L) {
            return fallbackSessions[handle]?.raycast(ox, oy, oz, dx, dy, dz, outHit8) ?: false
        }
        if (isNativeLoaded) {
            try {
                return nativeRaycastSession(handle, ox, oy, oz, dx, dy, dz, outHit8)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return false
    }

    fun copySessionData(
        handle: Long,
        outVertices: FloatArray? = null,
        outNormals: FloatArray? = null,
        outMask: FloatArray? = null
    ) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.copyTo(outVertices, outNormals, outMask)
            return
        }
        if (isNativeLoaded) {
            try {
                nativeCopySessionData(handle, outVertices, outNormals, outMask)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun clearMask(handle: Long) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.clearMask()
            return
        }
        if (isNativeLoaded) {
            try {
                nativeClearMask(handle)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun invertMask(handle: Long) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.invertMask()
            return
        }
        if (isNativeLoaded) {
            try {
                nativeInvertMask(handle)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun smoothMask(handle: Long, iterations: Int = 2) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.smoothMask(iterations)
            return
        }
        if (isNativeLoaded) {
            try {
                nativeSmoothMask(handle, iterations)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun taubinSmoothSession(
        handle: Long,
        lambda: Float = 0.5f,
        mu: Float = -0.53f,
        iterations: Int = 2
    ) {
        if (handle == 0L) return
        if (handle < 0L) {
            fallbackSessions[handle]?.applyTaubinSmooth(lambda, mu, iterations)
            return
        }
        if (isNativeLoaded) {
            try {
                nativeTaubinSmoothSession(handle, lambda, mu, iterations)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
    }

    fun copySessionToDirectBuffers(
        handle: Long,
        posByteBuf: ByteBuffer?,
        normByteBuf: ByteBuffer?,
        maskByteBuf: ByteBuffer?
    ): Boolean {
        if (handle == 0L) return false
        if (handle < 0L) {
            val s = fallbackSessions[handle] ?: return false
            if (posByteBuf != null && posByteBuf.capacity() >= s.vertices.size * 4) {
                val fb = posByteBuf.duplicate().order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
                fb.put(s.vertices)
            }
            if (normByteBuf != null && normByteBuf.capacity() >= s.normals.size * 4) {
                val fb = normByteBuf.duplicate().order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
                fb.put(s.normals)
            }
            if (maskByteBuf != null && maskByteBuf.capacity() >= s.mask.size * 4) {
                val fb = maskByteBuf.duplicate().order(java.nio.ByteOrder.nativeOrder()).asFloatBuffer()
                fb.put(s.mask)
            }
            return true
        }
        if (isNativeLoaded) {
            try {
                return nativeCopySessionToDirectBuffers(handle, posByteBuf, normByteBuf, maskByteBuf)
            } catch (_: UnsatisfiedLinkError) {
                isNativeLoaded = false
            }
        }
        return false
    }

    // -------------------------------------------------------------------------
    // Shared math & pure-Kotlin fallback implementations mirroring romodel_native.cpp
    // -------------------------------------------------------------------------

    private const val EPSILON = 1e-6f
    private const val HALF_PI = (Math.PI * 0.5).toFloat()
    private const val TWO_PI = (Math.PI * 2.0).toFloat()

    internal fun evalFalloff(dist: Float, radius: Float, falloffType: Int): Float {
        if (dist >= radius || radius <= EPSILON) return 0f
        val u = (dist / radius).coerceIn(0f, 1f)
        val inv = 1f - u
        return when (falloffType) {
            FALLOFF_SHARP -> inv * inv * inv
            FALLOFF_CONSTANT -> 1f
            FALLOFF_LINEAR -> inv
            FALLOFF_ROOT -> sqrt(max(0f, 1f - u * u))
            FALLOFF_SPHERE -> cos(u * HALF_PI)
            else -> 1f - (u * u * (3f - 2f * u))
        }
    }

    private fun intersectRayTriangle(
        ox: Float, oy: Float, oz: Float,
        dx: Float, dy: Float, dz: Float,
        v0x: Float, v0y: Float, v0z: Float,
        v1x: Float, v1y: Float, v1z: Float,
        v2x: Float, v2y: Float, v2z: Float
    ): Float {
        val e1x = v1x - v0x; val e1y = v1y - v0y; val e1z = v1z - v0z
        val e2x = v2x - v0x; val e2y = v2y - v0y; val e2z = v2z - v0z
        val px = dy * e2z - dz * e2y
        val py = dz * e2x - dx * e2z
        val pz = dx * e2y - dy * e2x
        val det = e1x * px + e1y * py + e1z * pz
        if (abs(det) < EPSILON) return -1f
        val invDet = 1f / det
        val tx = ox - v0x; val ty = oy - v0y; val tz = oz - v0z
        val u = (tx * px + ty * py + tz * pz) * invDet
        if (u < -EPSILON || u > 1f + EPSILON) return -1f
        val qx = ty * e1z - tz * e1y
        val qy = tz * e1x - tx * e1z
        val qz = tx * e1y - ty * e1x
        val v = (dx * qx + dy * qy + dz * qz) * invDet
        if (v < -EPSILON || (u + v) > 1f + EPSILON) return -1f
        val t = (e2x * qx + e2y * qy + e2z * qz) * invDet
        return if (t >= 0f) t else -1f
    }

    private fun fallbackSelfTest(): Boolean {
        val hitCenter = intersectRayTriangle(0f, 0f, 5f, 0f, 0f, -1f, -1f, -1f, 0f, 1f, -1f, 0f, 0f, 1f, 0f)
        if (hitCenter < 0f || abs(hitCenter - 5f) > 1e-4f) return false
        val hitMiss = intersectRayTriangle(2.5f, 2.5f, 5f, 0f, 0f, -1f, -1f, -1f, 0f, 1f, -1f, 0f, 0f, 1f, 0f)
        if (hitMiss >= 0f) return false
        val hitBehind = intersectRayTriangle(0f, 0f, 5f, 0f, 0f, 1f, -1f, -1f, 0f, 1f, -1f, 0f, 0f, 1f, 0f)
        if (hitBehind >= 0f) return false
        val hitInterior = intersectRayTriangle(0.25f, -0.25f, 3f, 0f, 0f, -1f, -1f, -1f, 0f, 1f, -1f, 0f, 0f, 1f, 0f)
        return hitInterior >= 0f && abs(hitInterior - 3f) <= 1e-4f
    }

    private fun fallbackRecomputeNormals(vertices: FloatArray, indices: IntArray): FloatArray {
        if (vertices.size < 3 || vertices.size % 3 != 0) return FloatArray(0)
        val vertexCount = vertices.size / 3
        val normals = FloatArray(vertices.size)
        var i = 0
        while (i + 2 < indices.size) {
            val i0 = indices[i]; val i1 = indices[i + 1]; val i2 = indices[i + 2]
            i += 3
            if (i0 !in 0 until vertexCount || i1 !in 0 until vertexCount || i2 !in 0 until vertexCount) continue
            val o0 = i0 * 3; val o1 = i1 * 3; val o2 = i2 * 3
            val e1x = vertices[o1] - vertices[o0]; val e1y = vertices[o1 + 1] - vertices[o0 + 1]; val e1z = vertices[o1 + 2] - vertices[o0 + 2]
            val e2x = vertices[o2] - vertices[o0]; val e2y = vertices[o2 + 1] - vertices[o0 + 1]; val e2z = vertices[o2 + 2] - vertices[o0 + 2]
            val nx = e1y * e2z - e1z * e2y; val ny = e1z * e2x - e1x * e2z; val nz = e1x * e2y - e1y * e2x
            normals[o0] += nx; normals[o0 + 1] += ny; normals[o0 + 2] += nz
            normals[o1] += nx; normals[o1 + 1] += ny; normals[o1 + 2] += nz
            normals[o2] += nx; normals[o2 + 1] += ny; normals[o2 + 2] += nz
        }
        for (v in 0 until vertexCount) {
            val o = v * 3
            val nx = normals[o]; val ny = normals[o + 1]; val nz = normals[o + 2]
            val lenSq = nx * nx + ny * ny + nz * nz
            if (lenSq > 1e-12f) {
                val inv = 1f / sqrt(lenSq)
                normals[o] = nx * inv; normals[o + 1] = ny * inv; normals[o + 2] = nz * inv
            } else {
                normals[o] = 0f; normals[o + 1] = 1f; normals[o + 2] = 0f
            }
        }
        return normals
    }

    private fun fallbackRaycastMesh(
        rayOrigin: FloatArray,
        rayDir: FloatArray,
        vertices: FloatArray,
        indices: IntArray
    ): Float {
        if (rayOrigin.size < 3 || rayDir.size < 3 || vertices.size < 9 || vertices.size % 3 != 0 || indices.size < 3) return -1f
        val dirLenSq = rayDir[0] * rayDir[0] + rayDir[1] * rayDir[1] + rayDir[2] * rayDir[2]
        if (dirLenSq <= 1e-12f) return -1f
        val invDirLen = 1f / sqrt(dirLenSq)
        val dx = rayDir[0] * invDirLen; val dy = rayDir[1] * invDirLen; val dz = rayDir[2] * invDirLen
        val ox = rayOrigin[0]; val oy = rayOrigin[1]; val oz = rayOrigin[2]
        val vertexCount = vertices.size / 3
        var closestT = Float.MAX_VALUE
        var hasHit = false
        var i = 0
        while (i + 2 < indices.size) {
            val i0 = indices[i]; val i1 = indices[i + 1]; val i2 = indices[i + 2]
            i += 3
            if (i0 !in 0 until vertexCount || i1 !in 0 until vertexCount || i2 !in 0 until vertexCount) continue
            val o0 = i0 * 3; val o1 = i1 * 3; val o2 = i2 * 3
            val t = intersectRayTriangle(
                ox, oy, oz, dx, dy, dz,
                vertices[o0], vertices[o0 + 1], vertices[o0 + 2],
                vertices[o1], vertices[o1 + 1], vertices[o1 + 2],
                vertices[o2], vertices[o2 + 1], vertices[o2 + 2]
            )
            if (t >= 0f && t < closestT) { closestT = t; hasHit = true }
        }
        return if (hasHit) closestT else -1f
    }

    private fun fallbackApplySculptBrush(
        vertices: FloatArray,
        normals: FloatArray,
        hitPos: FloatArray,
        brushType: Int,
        radius: Float,
        strength: Float
    ): FloatArray {
        if (vertices.size < 3 || vertices.size % 3 != 0 || normals.size < vertices.size || hitPos.size < 3) {
            return FloatArray(0)
        }
        val dummyIndices = IntArray(0)
        val s = KotlinSculptSession(vertices, dummyIndices, normals, null)
        s.beginStroke(hitPos[0], hitPos[1], hitPos[2], 0f, 1f, 0f, brushType, radius, FALLOFF_SMOOTH, 0, 1, false)
        s.applyDab(
            hitPos[0], hitPos[1], hitPos[2], 0f, 0f, 0f, 0f, 1f, 0f,
            brushType, radius, strength, FALLOFF_SMOOTH, false, 0, 1, false, 0f
        )
        s.endStroke()
        return s.vertices
    }

    /**
     * Pure-Kotlin parity mirror of C++ `SculptSession` so host JVM tests, Robolectric,
     * and Compose previews support all 14 brushes, 6 falloffs, masking, radial symmetry,
     * seam welding, and Taubin smooth identically.
     */
    private class KotlinSculptSession(
        inVerts: FloatArray,
        inIndices: IntArray,
        inNormals: FloatArray?,
        inMask: FloatArray?
    ) {
        val vertexCount = inVerts.size / 3
        val triCount = inIndices.size / 3
        val vertices = inVerts.copyOf(vertexCount * 3)
        val indices = IntArray(triCount * 3) { k ->
            val v = inIndices[k]
            if (v in 0 until vertexCount) v else 0
        }
        val normals = if (inNormals != null && inNormals.size >= vertexCount * 3) {
            inNormals.copyOf(vertexCount * 3)
        } else {
            FloatArray(vertexCount * 3)
        }
        val mask = if (inMask != null && inMask.size >= vertexCount) {
            inMask.copyOf(vertexCount)
        } else {
            FloatArray(vertexCount)
        }

        private data class CellKey(val x: Int, val y: Int, val z: Int)
        private data class GrabEntry(val v: Int, val w: Float, val sx: Float, val sy: Float, val sz: Float)
        private data class DabTarget(
            val hx: Float, val hy: Float, val hz: Float,
            val dx: Float, val dy: Float, val dz: Float,
            val sx: Float, val sy: Float, val sz: Float,
            val cosY: Float, val sinY: Float
        )

        private val weldGroup = IntArray(vertexCount)
        private val groupVerts: Array<IntArray>
        private val groupAdj: Array<IntArray>
        private var strokeStartVerts: FloatArray? = null
        private var strokeStartNorms: FloatArray? = null
        private var strokeOrigins: List<DabTarget> = emptyList()
        private var strokeGrabSets: List<List<GrabEntry>> = emptyList()
        private var strokeActive = false

        init {
            val quant = 10000.0
            fun q(c: Float): Int = if (c.isFinite()) (c.toDouble() * quant).coerceIn(-2e9, 2e9).roundToLong().toInt() else 0
            val posMap = HashMap<CellKey, Int>(vertexCount)
            val tmpGroups = ArrayList<ArrayList<Int>>(vertexCount)
            for (v in 0 until vertexCount) {
                val o = v * 3
                val key = CellKey(q(vertices[o]), q(vertices[o + 1]), q(vertices[o + 2]))
                val gid = posMap.getOrPut(key) {
                    tmpGroups.add(ArrayList(2))
                    tmpGroups.size - 1
                }
                weldGroup[v] = gid
                tmpGroups[gid].add(v)
            }
            groupVerts = Array(tmpGroups.size) { tmpGroups[it].toIntArray() }
            val adjSets = Array(tmpGroups.size) { HashSet<Int>(8) }
            for (t in 0 until triCount) {
                val tb = t * 3
                val ga = weldGroup[indices[tb]]
                val gb = weldGroup[indices[tb + 1]]
                val gc = weldGroup[indices[tb + 2]]
                if (ga != gb) { adjSets[ga].add(gb); adjSets[gb].add(ga) }
                if (gb != gc) { adjSets[gb].add(gc); adjSets[gc].add(gb) }
                if (gc != ga) { adjSets[gc].add(ga); adjSets[ga].add(gc) }
            }
            groupAdj = Array(tmpGroups.size) { adjSets[it].toIntArray() }
            if (inNormals == null && triCount > 0) {
                recomputeAllNormals()
            }
        }

        fun updateState(inVerts: FloatArray, inNormals: FloatArray?, inMask: FloatArray?) {
            val copyLen = min(inVerts.size, vertices.size)
            inVerts.copyInto(vertices, 0, 0, copyLen)
            if (inNormals != null && inNormals.size >= copyLen) {
                inNormals.copyInto(normals, 0, 0, copyLen)
            } else if (triCount > 0) {
                recomputeAllNormals()
            }
            if (inMask != null && inMask.size >= vertexCount) {
                inMask.copyInto(mask, 0, 0, vertexCount)
            }
            strokeActive = false
            strokeGrabSets = emptyList()
        }

        private fun recomputeAllNormals() {
            normals.fill(0f)
            for (t in 0 until triCount) {
                val tb = t * 3
                val o0 = indices[tb] * 3; val o1 = indices[tb + 1] * 3; val o2 = indices[tb + 2] * 3
                val e1x = vertices[o1] - vertices[o0]; val e1y = vertices[o1 + 1] - vertices[o0 + 1]; val e1z = vertices[o1 + 2] - vertices[o0 + 2]
                val e2x = vertices[o2] - vertices[o0]; val e2y = vertices[o2 + 1] - vertices[o0 + 1]; val e2z = vertices[o2 + 2] - vertices[o0 + 2]
                val nx = e1y * e2z - e1z * e2y; val ny = e1z * e2x - e1x * e2z; val nz = e1x * e2y - e1y * e2x
                normals[o0] += nx; normals[o0 + 1] += ny; normals[o0 + 2] += nz
                normals[o1] += nx; normals[o1 + 1] += ny; normals[o1 + 2] += nz
                normals[o2] += nx; normals[o2 + 1] += ny; normals[o2 + 2] += nz
            }
            for (grp in groupVerts) {
                var sx = 0f; var sy = 0f; var sz = 0f
                for (v in grp) {
                    val o = v * 3
                    sx += normals[o]; sy += normals[o + 1]; sz += normals[o + 2]
                }
                val lSq = sx * sx + sy * sy + sz * sz
                if (lSq > 1e-12f) {
                    val inv = 1f / sqrt(lSq)
                    sx *= inv; sy *= inv; sz *= inv
                } else {
                    sx = 0f; sy = 1f; sz = 0f
                }
                for (v in grp) {
                    val o = v * 3
                    normals[o] = sx; normals[o + 1] = sy; normals[o + 2] = sz
                }
            }
        }

        private fun buildTargets(
            hx: Float, hy: Float, hz: Float,
            dx: Float, dy: Float, dz: Float,
            symFlags: Int, radialCount: Int
        ): List<DabTarget> {
            val rCount = radialCount.coerceIn(1, 8)
            val xs = if ((symFlags and SYM_X) != 0) floatArrayOf(1f, -1f) else floatArrayOf(1f)
            val ys = if ((symFlags and SYM_Y) != 0) floatArrayOf(1f, -1f) else floatArrayOf(1f)
            val zs = if ((symFlags and SYM_Z) != 0) floatArrayOf(1f, -1f) else floatArrayOf(1f)
            val list = ArrayList<DabTarget>(xs.size * ys.size * zs.size * rCount)
            for (ri in 0 until rCount) {
                val ang = TWO_PI * ri / rCount
                val c = cos(ang); val s = sin(ang)
                val rhx = if (ri == 0) hx else hx * c + hz * s
                val rhz = if (ri == 0) hz else -hx * s + hz * c
                val rdx = if (ri == 0) dx else dx * c + dz * s
                val rdz = if (ri == 0) dz else -dx * s + dz * c
                for (sx in xs) for (sy in ys) for (sz in zs) {
                    list.add(DabTarget(rhx * sx, hy * sy, rhz * sz, rdx * sx, dy * sy, rdz * sz, sx, sy, sz, c, s))
                }
            }
            return list
        }

        private fun collectAffected(
            cx: Float, cy: Float, cz: Float,
            radius: Float, falloffType: Int,
            rnx: Float, rny: Float, rnz: Float,
            frontFacesOnly: Boolean,
            srcV: FloatArray, srcN: FloatArray
        ): Pair<IntArray, FloatArray> {
            val rSq = radius * radius
            val idxList = ArrayList<Int>(64)
            val wList = ArrayList<Float>(64)
            for (v in 0 until vertexCount) {
                val o = v * 3
                val ex = srcV[o] - cx; val ey = srcV[o + 1] - cy; val ez = srcV[o + 2] - cz
                val dSq = ex * ex + ey * ey + ez * ez
                if (dSq >= rSq) continue
                if (frontFacesOnly && (srcN[o] * rnx + srcN[o + 1] * rny + srcN[o + 2] * rnz) < -0.15f) continue
                val w = evalFalloff(sqrt(dSq), radius, falloffType)
                if (w <= 0f) continue
                idxList.add(v); wList.add(w)
            }
            return idxList.toIntArray() to wList.toFloatArray()
        }

        fun beginStroke(
            hx: Float, hy: Float, hz: Float,
            nx: Float, ny: Float, nz: Float,
            brushType: Int, radius: Float, falloffType: Int,
            symmetryFlags: Int, radialCount: Int, frontFacesOnly: Boolean
        ) {
            val startV = vertices.copyOf()
            val startN = normals.copyOf()
            strokeStartVerts = startV
            strokeStartNorms = startN
            strokeOrigins = buildTargets(hx, hy, hz, 0f, 0f, 0f, symmetryFlags, radialCount)
            strokeActive = true
            if (brushType == BRUSH_GRAB) {
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                val nnx = if (nLen > 1e-6f) nx / nLen else 0f
                val nny = if (nLen > 1e-6f) ny / nLen else 1f
                val nnz = if (nLen > 1e-6f) nz / nLen else 0f
                strokeGrabSets = strokeOrigins.map { dt ->
                    val rnx = nnx * dt.sx; val rny = nny * dt.sy; val rnz = nnz * dt.sz
                    val snx = rnx * dt.cosY + rnz * dt.sinY
                    val snz = -rnx * dt.sinY + rnz * dt.cosY
                    val (idxs, ws) = collectAffected(dt.hx, dt.hy, dt.hz, radius, falloffType, snx, rny, snz, frontFacesOnly, startV, startN)
                    val entries = ArrayList<GrabEntry>(idxs.size)
                    for (i in idxs.indices) {
                        val v = idxs[i]
                        val w = ws[i] * (1f - mask[v].coerceIn(0f, 1f))
                        if (w > 0f) {
                            val o = v * 3
                            entries.add(GrabEntry(v, w, startV[o], startV[o + 1], startV[o + 2]))
                        }
                    }
                    entries
                }
            } else {
                strokeGrabSets = emptyList()
            }
        }

        fun applyDab(
            hx: Float, hy: Float, hz: Float,
            dx: Float, dy: Float, dz: Float,
            nx: Float, ny: Float, nz: Float,
            brushType: Int, radius: Float, strength: Float,
            falloffType: Int, invert: Boolean,
            symmetryFlags: Int, radialCount: Int,
            frontFacesOnly: Boolean, autoSmoothStrength: Float
        ): Int {
            if (vertexCount == 0 || radius <= EPSILON || abs(strength) <= 1e-7f) return 0
            if (!strokeActive) beginStroke(hx, hy, hz, nx, ny, nz, brushType, radius, falloffType, symmetryFlags, radialCount, frontFacesOnly)
            val signed = if (invert) -strength else strength
            val targets = buildTargets(hx, hy, hz, dx, dy, dz, symmetryFlags, radialCount)
            val nLen = sqrt(nx * nx + ny * ny + nz * nz)
            val nnx = if (nLen > 1e-6f) nx / nLen else 0f
            val nny = if (nLen > 1e-6f) ny / nLen else 1f
            val nnz = if (nLen > 1e-6f) nz / nLen else 0f
            val touched = HashSet<Int>()
            val baseV = strokeStartVerts ?: vertices
            val baseN = strokeStartNorms ?: normals

            for ((ti, dt) in targets.withIndex()) {
                if (brushType == BRUSH_GRAB && ti < strokeGrabSets.size) {
                    val gs = strokeGrabSets[ti]
                    val startT = strokeOrigins[ti]
                    val tx = dt.hx - startT.hx; val ty = dt.hy - startT.hy; val tz = dt.hz - startT.hz
                    val gain = (abs(strength) * 1.35f).coerceIn(0.1f, 2.5f)
                    for (e in gs) {
                        val o = e.v * 3
                        vertices[o] = e.sx + tx * e.w * gain
                        vertices[o + 1] = e.sy + ty * e.w * gain
                        vertices[o + 2] = e.sz + tz * e.w * gain
                        touched.add(e.v)
                    }
                    continue
                }
                val rnx = nnx * dt.sx; val rny = nny * dt.sy; val rnz = nnz * dt.sz
                val snx = rnx * dt.cosY + rnz * dt.sinY
                val snz = -rnx * dt.sinY + rnz * dt.cosY
                val (idxs, ws) = collectAffected(dt.hx, dt.hy, dt.hz, radius, falloffType, snx, rny, snz, frontFacesOnly, vertices, normals)
                if (idxs.isEmpty()) continue
                var wpx = 0f; var wpy = 0f; var wpz = 0f
                var wnx = 0f; var wny = 0f; var wnz = 0f
                var tw = 0f
                for (i in idxs.indices) {
                    val o = idxs[i] * 3; val w = ws[i]
                    wpx += vertices[o] * w; wpy += vertices[o + 1] * w; wpz += vertices[o + 2] * w
                    wnx += normals[o] * w; wny += normals[o + 1] * w; wnz += normals[o + 2] * w
                    tw += w
                }
                if (tw <= EPSILON) continue
                val pcx = wpx / tw; val pcy = wpy / tw; val pcz = wpz / tw
                val al = sqrt(wnx * wnx + wny * wny + wnz * wnz)
                val anx = if (al > 1e-6f) wnx / al else snx
                val any = if (al > 1e-6f) wny / al else rny
                val anz = if (al > 1e-6f) wnz / al else snz
                val dLen = sqrt(dt.dx * dt.dx + dt.dy * dt.dy + dt.dz * dt.dz)
                val mdx = if (dLen > 1e-4f) dt.dx / dLen else 0f
                val mdy = if (dLen > 1e-4f) dt.dy / dLen else 0f
                val mdz = if (dLen > 1e-4f) dt.dz / dLen else 0f

                if (brushType == BRUSH_MASK) {
                    for (i in idxs.indices) {
                        val v = idxs[i]
                        mask[v] = (mask[v] + signed * ws[i] * 0.65f).coerceIn(0f, 1f)
                    }
                    continue
                }
                if (brushType == BRUSH_SMOOTH && triCount > 0) {
                    val tgt = FloatArray(idxs.size * 3)
                    for (i in idxs.indices) {
                        val g = weldGroup[idxs[i]]
                        val nbs = groupAdj[g]
                        if (nbs.isEmpty()) {
                            val o = idxs[i] * 3
                            tgt[i * 3] = vertices[o]; tgt[i * 3 + 1] = vertices[o + 1]; tgt[i * 3 + 2] = vertices[o + 2]
                        } else {
                            var sx = 0f; var sy = 0f; var sz = 0f
                            for (ng in nbs) {
                                val no = groupVerts[ng][0] * 3
                                sx += vertices[no]; sy += vertices[no + 1]; sz += vertices[no + 2]
                            }
                            tgt[i * 3] = sx / nbs.size; tgt[i * 3 + 1] = sy / nbs.size; tgt[i * 3 + 2] = sz / nbs.size
                        }
                    }
                    for (i in idxs.indices) {
                        val v = idxs[i]; val b = (abs(strength) * ws[i] * (1f - mask[v].coerceIn(0f, 1f))).coerceIn(0f, 1f)
                        if (b <= 0f) continue
                        val o = v * 3
                        vertices[o] += (tgt[i * 3] - vertices[o]) * b
                        vertices[o + 1] += (tgt[i * 3 + 1] - vertices[o + 1]) * b
                        vertices[o + 2] += (tgt[i * 3 + 2] - vertices[o + 2]) * b
                        touched.add(v)
                    }
                    continue
                }

                // Tangent frame for clay strips
                val dotMD = mdx * anx + mdy * any + mdz * anz
                var stx = mdx - anx * dotMD; var sty = mdy - any * dotMD; var stz = mdz - anz * dotMD
                if (stx * stx + sty * sty + stz * stz < 1e-8f) {
                    val rx = if (abs(any) < 0.9f) 0f else 1f
                    val ry = if (abs(any) < 0.9f) 1f else 0f
                    stx = any * 0f - anz * ry; sty = anz * rx - anx * 0f; stz = anx * ry - any * rx
                }
                val stl = sqrt(stx * stx + sty * sty + stz * stz).coerceAtLeast(1e-6f)
                stx /= stl; sty /= stl; stz /= stl
                val sbx = any * stz - anz * sty; val sby = anz * stx - anx * stz; val sbz = anx * sty - any * stx

                for (i in idxs.indices) {
                    val v = idxs[i]
                    val unm = 1f - mask[v].coerceIn(0f, 1f)
                    val w = ws[i] * unm
                    if (w <= 0f) continue
                    val o = v * 3
                    val px = vertices[o]; val py = vertices[o + 1]; val pz = vertices[o + 2]
                    val vnl = sqrt(normals[o] * normals[o] + normals[o + 1] * normals[o + 1] + normals[o + 2] * normals[o + 2])
                    val vnx = if (vnl > 1e-6f) normals[o] / vnl else anx
                    val vny = if (vnl > 1e-6f) normals[o + 1] / vnl else any
                    val vnz = if (vnl > 1e-6f) normals[o + 2] / vnl else anz
                    var nxP = px; var nyP = py; var nzP = pz
                    when (brushType) {
                        BRUSH_DRAW -> { val d = signed * w * 0.25f; nxP = px + anx * d; nyP = py + any * d; nzP = pz + anz * d }
                        BRUSH_INFLATE -> { val d = signed * w * 0.25f; nxP = px + vnx * d; nyP = py + vny * d; nzP = pz + vnz * d }
                        BRUSH_CLAY -> {
                            val sd = (px - pcx) * anx + (py - pcy) * any + (pz - pcz) * anz
                            val d = (signed * 0.28f - sd) * w * 0.48f
                            nxP = px + anx * d; nyP = py + any * d; nzP = pz + anz * d
                        }
                        BRUSH_CLAY_STRIPS -> {
                            val rx = px - dt.hx; val ry = py - dt.hy; val rz = pz - dt.hz
                            val along = abs(rx * stx + ry * sty + rz * stz) / radius
                            val across = abs(rx * sbx + ry * sby + rz * sbz) / radius
                            val bm = max(along, across * 1.15f)
                            val sm = (1f - bm * bm).coerceIn(0f, 1f) * unm
                            if (sm > 0f) {
                                val sd = (px - pcx) * anx + (py - pcy) * any + (pz - pcz) * anz
                                val d = (signed * 0.32f - sd) * sm * 0.62f
                                nxP = px + anx * d; nyP = py + any * d; nzP = pz + anz * d
                            }
                        }
                        BRUSH_PINCH -> {
                            val p = (signed * w * 0.38f).coerceIn(-0.6f, 0.6f)
                            nxP = px + (dt.hx - px) * p; nyP = py + (dt.hy - py) * p; nzP = pz + (dt.hz - pz) * p
                        }
                        BRUSH_CREASE -> {
                            val tcx = dt.hx - px; val tcy = dt.hy - py; val tcz = dt.hz - pz
                            val dn = tcx * vnx + tcy * vny + tcz * vnz
                            val p = (abs(strength) * w * 0.32f).coerceIn(0f, 0.48f)
                            val c = signed * w * w * 0.34f
                            nxP = px + (tcx - vnx * dn) * p - vnx * c
                            nyP = py + (tcy - vny * dn) * p - vny * c
                            nzP = pz + (tcz - vnz * dn) * p - vnz * c
                        }
                        BRUSH_FLATTEN -> {
                            val sd = (px - pcx) * anx + (py - pcy) * any + (pz - pcz) * anz
                            val b = (abs(strength) * w).coerceIn(0f, 1f)
                            nxP = px - anx * sd * b; nyP = py - any * sd * b; nzP = pz - anz * sd * b
                        }
                        BRUSH_SCRAPE -> {
                            val sd = (px - pcx) * anx + (py - pcy) * any + (pz - pcz) * anz
                            if ((!invert && sd > 0f) || (invert && sd < 0f)) {
                                val b = (abs(strength) * w).coerceIn(0f, 1f)
                                nxP = px - anx * sd * b; nyP = py - any * sd * b; nzP = pz - anz * sd * b
                            }
                        }
                        BRUSH_LAYER -> {
                            val bx = baseV[o]; val by = baseV[o + 1]; val bz = baseV[o + 2]
                            val bnl = sqrt(baseN[o] * baseN[o] + baseN[o + 1] * baseN[o + 1] + baseN[o + 2] * baseN[o + 2])
                            val bnx = if (bnl > 1e-6f) baseN[o] / bnl else anx
                            val bny = if (bnl > 1e-6f) baseN[o + 1] / bnl else any
                            val bnz = if (bnl > 1e-6f) baseN[o + 2] / bnl else anz
                            val curDisp = (px - bx) * bnx + (py - by) * bny + (pz - bz) * bnz
                            val step = (signed * radius * 0.42f * w - curDisp) * 0.55f
                            nxP = px + bnx * step; nyP = py + bny * step; nzP = pz + bnz * step
                        }
                        BRUSH_TWIST -> {
                            val rx = px - dt.hx; val ry = py - dt.hy; val rz = pz - dt.hz
                            val ax = rx * anx + ry * any + rz * anz
                            val plx = rx - anx * ax; val ply = ry - any * ax; val plz = rz - anz * ax
                            val ang = signed * w * 0.65f
                            val c = cos(ang); val s = sin(ang)
                            val cxp = any * plz - anz * ply; val cyp = anz * plx - anx * plz; val czp = anx * ply - any * plx
                            nxP = dt.hx + anx * ax + plx * c + cxp * s
                            nyP = dt.hy + any * ax + ply * c + cyp * s
                            nzP = dt.hz + anz * ax + plz * c + czp * s
                        }
                        BRUSH_SNAKE_HOOK -> {
                            if (dLen > 1e-4f) {
                                val pull = (dLen * abs(strength) * 1.45f).coerceIn(0f, radius * 0.85f) * w
                                nxP = px + mdx * pull + anx * signed * w * 0.04f
                                nyP = py + mdy * pull + any * signed * w * 0.04f
                                nzP = pz + mdz * pull + anz * signed * w * 0.04f
                            } else {
                                nxP = px + anx * signed * w * 0.18f
                                nyP = py + any * signed * w * 0.18f
                                nzP = pz + anz * signed * w * 0.18f
                            }
                        }
                    }
                    if (nxP != px || nyP != py || nzP != pz) {
                        vertices[o] = nxP; vertices[o + 1] = nyP; vertices[o + 2] = nzP
                        touched.add(v)
                    }
                }
                if (autoSmoothStrength > 0.001f && brushType != BRUSH_SMOOTH && triCount > 0) {
                    val sAmt = autoSmoothStrength.coerceIn(0f, 0.45f)
                    val tgt = FloatArray(idxs.size * 3)
                    for (i in idxs.indices) {
                        val nbs = groupAdj[weldGroup[idxs[i]]]
                        if (nbs.isNotEmpty()) {
                            var sx = 0f; var sy = 0f; var sz = 0f
                            for (ng in nbs) {
                                val no = groupVerts[ng][0] * 3
                                sx += vertices[no]; sy += vertices[no + 1]; sz += vertices[no + 2]
                            }
                            tgt[i * 3] = sx / nbs.size; tgt[i * 3 + 1] = sy / nbs.size; tgt[i * 3 + 2] = sz / nbs.size
                        } else {
                            val o = idxs[i] * 3
                            tgt[i * 3] = vertices[o]; tgt[i * 3 + 1] = vertices[o + 1]; tgt[i * 3 + 2] = vertices[o + 2]
                        }
                    }
                    for (i in idxs.indices) {
                        val v = idxs[i]; val b = sAmt * ws[i] * (1f - mask[v].coerceIn(0f, 1f))
                        if (b <= 0f) continue
                        val o = v * 3
                        vertices[o] += (tgt[i * 3] - vertices[o]) * b
                        vertices[o + 1] += (tgt[i * 3 + 1] - vertices[o + 1]) * b
                        vertices[o + 2] += (tgt[i * 3 + 2] - vertices[o + 2]) * b
                        touched.add(v)
                    }
                }
            }
            if (touched.isNotEmpty() && triCount > 0) recomputeAllNormals()
            return touched.size
        }

        fun endStroke() {
            strokeActive = false
            strokeGrabSets = emptyList()
        }

        fun raycast(
            ox: Float, oy: Float, oz: Float,
            dx: Float, dy: Float, dz: Float,
            outHit8: FloatArray
        ): Boolean {
            val dLenSq = dx * dx + dy * dy + dz * dz
            if (dLenSq <= 1e-12f || triCount == 0) return false
            val inv = 1f / sqrt(dLenSq)
            val ndx = dx * inv; val ndy = dy * inv; val ndz = dz * inv
            var bestT = Float.MAX_VALUE
            var bestTri = -1
            for (t in 0 until triCount) {
                val tb = t * 3
                val o0 = indices[tb] * 3; val o1 = indices[tb + 1] * 3; val o2 = indices[tb + 2] * 3
                val ht = intersectRayTriangle(
                    ox, oy, oz, ndx, ndy, ndz,
                    vertices[o0], vertices[o0 + 1], vertices[o0 + 2],
                    vertices[o1], vertices[o1 + 1], vertices[o1 + 2],
                    vertices[o2], vertices[o2 + 1], vertices[o2 + 2]
                )
                if (ht >= 0f && ht < bestT) { bestT = ht; bestTri = t }
            }
            if (bestTri < 0) return false
            val tb = bestTri * 3
            val o0 = indices[tb] * 3; val o1 = indices[tb + 1] * 3; val o2 = indices[tb + 2] * 3
            val e1x = vertices[o1] - vertices[o0]; val e1y = vertices[o1 + 1] - vertices[o0 + 1]; val e1z = vertices[o1 + 2] - vertices[o0 + 2]
            val e2x = vertices[o2] - vertices[o0]; val e2y = vertices[o2 + 1] - vertices[o0 + 1]; val e2z = vertices[o2 + 2] - vertices[o0 + 2]
            var fnx = e1y * e2z - e1z * e2y; var fny = e1z * e2x - e1x * e2z; var fnz = e1x * e2y - e1y * e2x
            val fl = sqrt(fnx * fnx + fny * fny + fnz * fnz)
            if (fl > 1e-6f) { fnx /= fl; fny /= fl; fnz /= fl } else { fnx = 0f; fny = 1f; fnz = 0f }
            if (fnx * ndx + fny * ndy + fnz * ndz > 0f) { fnx = -fnx; fny = -fny; fnz = -fnz }
            outHit8[0] = bestT
            outHit8[1] = ox + ndx * bestT
            outHit8[2] = oy + ndy * bestT
            outHit8[3] = oz + ndz * bestT
            outHit8[4] = fnx
            outHit8[5] = fny
            outHit8[6] = fnz
            outHit8[7] = bestTri.toFloat()
            return true
        }

        fun copyTo(outV: FloatArray?, outN: FloatArray?, outM: FloatArray?) {
            if (outV != null && outV.size >= vertices.size) vertices.copyInto(outV)
            if (outN != null && outN.size >= normals.size) normals.copyInto(outN)
            if (outM != null && outM.size >= mask.size) mask.copyInto(outM)
        }

        fun clearMask() = mask.fill(0f)
        fun invertMask() { for (i in mask.indices) mask[i] = 1f - mask[i].coerceIn(0f, 1f) }

        fun smoothMask(iterations: Int) {
            val gCount = groupVerts.size
            if (gCount == 0 || iterations <= 0) return
            var a = FloatArray(gCount) { mask[groupVerts[it][0]] }
            var b = FloatArray(gCount)
            repeat(min(iterations, 10)) {
                for (g in 0 until gCount) {
                    val nbs = groupAdj[g]
                    if (nbs.isEmpty()) b[g] = a[g]
                    else {
                        var sum = 0f
                        for (ng in nbs) sum += a[ng]
                        b[g] = a[g] * 0.5f + (sum / nbs.size) * 0.5f
                    }
                }
                val tmp = a; a = b; b = tmp
            }
            for (g in 0 until gCount) {
                val m = a[g].coerceIn(0f, 1f)
                for (v in groupVerts[g]) mask[v] = m
            }
        }

        fun applyTaubinSmooth(lambda: Float, mu: Float, iterations: Int) {
            val gCount = groupVerts.size
            if (gCount == 0 || iterations <= 0) return
            var a = FloatArray(gCount * 3)
            var b = FloatArray(gCount * 3)
            for (g in 0 until gCount) {
                val o = groupVerts[g][0] * 3
                a[g * 3] = vertices[o]; a[g * 3 + 1] = vertices[o + 1]; a[g * 3 + 2] = vertices[o + 2]
            }
            fun step(factor: Float) {
                for (g in 0 until gCount) {
                    val nbs = groupAdj[g]
                    val go = g * 3
                    if (nbs.isEmpty()) { b[go] = a[go]; b[go + 1] = a[go + 1]; b[go + 2] = a[go + 2]; continue }
                    var sx = 0f; var sy = 0f; var sz = 0f
                    for (ng in nbs) {
                        val no = ng * 3
                        sx += a[no]; sy += a[no + 1]; sz += a[no + 2]
                    }
                    val inv = 1f / nbs.size
                    val unm = 1f - mask[groupVerts[g][0]].coerceIn(0f, 1f)
                    val f = factor * unm
                    b[go] = a[go] + (sx * inv - a[go]) * f
                    b[go + 1] = a[go + 1] + (sy * inv - a[go + 1]) * f
                    b[go + 2] = a[go + 2] + (sz * inv - a[go + 2]) * f
                }
                val tmp = a; a = b; b = tmp
            }
            repeat(min(iterations, 20)) {
                step(lambda)
                step(mu)
            }
            for (g in 0 until gCount) {
                val go = g * 3
                for (v in groupVerts[g]) {
                    val o = v * 3
                    vertices[o] = a[go]; vertices[o + 1] = a[go + 1]; vertices[o + 2] = a[go + 2]
                }
            }
            if (triCount > 0) recomputeAllNormals()
        }
    }
}
