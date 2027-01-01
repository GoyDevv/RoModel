package com.logosforgestudios.romodel

import com.logosforgestudios.romodel.engine.mesh.Axis
import com.logosforgestudios.romodel.engine.mesh.MeshOperations
import com.logosforgestudios.romodel.engine.mesh.PrimitiveGenerator
import com.logosforgestudios.romodel.engine.scene.SculptBrush
import com.logosforgestudios.romodel.engine.scene.SculptFalloff
import com.logosforgestudios.romodel.nativebridge.NativeMeshEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class SculptAndMeshTest {

    @Test
    fun sculptSpherePreset_hasExpectedTopologyAndBounds() {
        val sphere = PrimitiveGenerator.createSculptSphere(radius = 0.85f, subdivisions = 4)
        assertTrue("Sculpt sphere should have high triangle count", sphere.triangleCount >= 5000)
        assertEquals(sphere.vertexCount * 3, sphere.vertices.size)
        assertEquals(sphere.vertexCount * 3, sphere.normals.size)
        val aabb = sphere.cachedAABB
        assertEquals(-0.85f, aabb.min.x, 0.05f)
        assertEquals(0.85f, aabb.max.x, 0.05f)
    }

    @Test
    fun meshOperations_extrudeInsetSubdivideBevelSmoothDecimateSymmetrizePivot() {
        val cube = PrimitiveGenerator.createCube(1.0f)

        val extruded = MeshOperations.extrudeFaces(cube, setOf(0, 1), 0.25f)
        assertTrue(extruded.triangleCount > cube.triangleCount)

        val inset = MeshOperations.insetFaces(cube, setOf(0), 0.2f)
        assertTrue(inset.triangleCount > cube.triangleCount)

        assertTrue(MeshOperations.canSubdivide(cube))
        val subdivided = MeshOperations.subdivideSimple(cube, smooth = false)
        assertEquals(cube.triangleCount * 4, subdivided.triangleCount)

        val beveled = MeshOperations.bevelMesh(cube, 0.08f)
        assertTrue(beveled.triangleCount > cube.triangleCount)

        val sphere = PrimitiveGenerator.createUVSphere(radius = 1.0f, segments = 16, rings = 12)
        val smoothed = MeshOperations.taubinSmooth(sphere, iterations = 3)
        assertEquals(sphere.vertexCount, smoothed.vertexCount)
        assertEquals(sphere.triangleCount, smoothed.triangleCount)

        val decimated = MeshOperations.decimateMesh(sphere, targetRatio = 0.5f)
        assertTrue(
            "Decimated tri count (${decimated.triangleCount}) should shrink below input (${sphere.triangleCount})",
            decimated.triangleCount < sphere.triangleCount
        )

        // Pivot centering shifts vertices so AABB center is at origin and returns exact offset
        val shiftedVerts = cube.vertices.copyOf()
        var i = 0
        while (i < shiftedVerts.size) {
            shiftedVerts[i] += 3f
            shiftedVerts[i + 1] -= 2f
            shiftedVerts[i + 2] += 1f
            i += 3
        }
        val (centered, shift) = MeshOperations.centerPivot(cube.copy(vertices = shiftedVerts))
        assertEquals(3f, shift.x, 1e-4f)
        assertEquals(-2f, shift.y, 1e-4f)
        assertEquals(1f, shift.z, 1e-4f)
        val cAabb = centered.computeAABB()
        assertEquals(0f, (cAabb.min.x + cAabb.max.x) * 0.5f, 1e-4f)
        assertEquals(0f, (cAabb.min.y + cAabb.max.y) * 0.5f, 1e-4f)
        assertEquals(0f, (cAabb.min.z + cAabb.max.z) * 0.5f, 1e-4f)

        val sym = MeshOperations.symmetrizeMesh(sphere, Axis.X, positiveToNegative = true)
        assertTrue(sym.triangleCount > 0)
        assertEquals(0, sym.triangleCount % 2)
    }

    @Test
    fun sculptFallback_supportsAllBrushesFalloffsRaycastSymmetryAndMasking() {
        // Ensure host JVM tests exercise the Kotlin fallback cleanly
        assertFalse(NativeMeshEngine.isNativeLoaded)

        // Verify all 6 falloff curves evaluate cleanly within [0, 1]
        for (falloff in SculptFalloff.entries) {
            assertEquals(1f, NativeMeshEngine.evalFalloff(0f, 1f, falloff.nativeId), 1e-4f)
            assertEquals(0f, NativeMeshEngine.evalFalloff(1f, 1f, falloff.nativeId), 1e-4f)
            val mid = NativeMeshEngine.evalFalloff(0.5f, 1f, falloff.nativeId)
            assertTrue("Falloff $falloff mid=$mid out of [0,1]", mid in 0f..1f)
        }

        val base = PrimitiveGenerator.createUVSphere(radius = 1.0f, segments = 20, rings = 14)
        val handle = NativeMeshEngine.createSculptSession(base.vertices, base.indices, base.normals, null)
        assertTrue("Expected non-zero fallback handle", handle != 0L)

        try {
            // Raycast from +Z towards origin must hit front surface near (0, 0, 1)
            val hit = FloatArray(8)
            val didHit = NativeMeshEngine.raycastSession(handle, 0f, 0f, 3f, 0f, 0f, -1f, hit)
            assertTrue("Expected raycast hit on sphere", didHit)
            assertTrue("Hit distance should be near 2.0, got ${hit[0]}", abs(hit[0] - 2.0f) < 0.08f)
            assertTrue("Hit position z should be near 1.0, got ${hit[3]}", abs(hit[3] - 1.0f) < 0.08f)
            assertTrue("Hit normal z should point towards +Z, got ${hit[6]}", hit[6] > 0.9f)

            val outV = FloatArray(base.vertices.size)
            val outN = FloatArray(base.normals.size)
            val outM = FloatArray(base.vertexCount)

            // Every single one of the 14 brushes should run without throwing or producing NaN
            for (brush in SculptBrush.entries) {
                NativeMeshEngine.updateSculptMesh(handle, base.vertices, base.normals, null)
                NativeMeshEngine.beginSculptStroke(
                    handle = handle,
                    hx = 0f, hy = 0f, hz = 1f,
                    nx = 0f, ny = 0f, nz = 1f,
                    brushType = brush.nativeId,
                    radius = 0.45f,
                    falloffType = SculptFalloff.SMOOTH.nativeId,
                    symmetryFlags = NativeMeshEngine.SYM_X,
                    radialCount = if (brush == SculptBrush.DRAW) 4 else 1,
                    frontFacesOnly = false
                )
                NativeMeshEngine.applySculptDab(
                    handle = handle,
                    hx = 0.02f, hy = 0.01f, hz = 1f,
                    dx = 0.02f, dy = 0.01f, dz = 0.05f,
                    nx = 0f, ny = 0f, nz = 1f,
                    brushType = brush.nativeId,
                    radius = 0.45f,
                    strength = 0.4f,
                    falloffType = SculptFalloff.SMOOTH.nativeId,
                    invert = false,
                    symmetryFlags = NativeMeshEngine.SYM_X,
                    radialCount = if (brush == SculptBrush.DRAW) 4 else 1,
                    frontFacesOnly = false,
                    autoSmoothStrength = 0.1f
                )
                NativeMeshEngine.endSculptStroke(handle)
                NativeMeshEngine.copySessionData(handle, outV, outN, outM)
                for (f in outV) assertTrue("NaN/Inf in vertices for brush $brush", f.isFinite())
                for (f in outN) assertTrue("NaN/Inf in normals for brush $brush", f.isFinite())
                if (brush == SculptBrush.DRAW) {
                    var maxDisp = 0f
                    var v = 0
                    while (v + 2 < outV.size) {
                        val dx = outV[v] - base.vertices[v]
                        val dy = outV[v + 1] - base.vertices[v + 1]
                        val dz = outV[v + 2] - base.vertices[v + 2]
                        val d = sqrt(dx * dx + dy * dy + dz * dz)
                        if (d > maxDisp) maxDisp = d
                        v += 3
                    }
                    assertTrue("Draw brush should displace surface, maxDisp=$maxDisp", maxDisp > 0.01f)
                }
            }

            // Mask paint -> protect vertex -> invert -> clear
            NativeMeshEngine.updateSculptMesh(handle, base.vertices, base.normals, null)
            NativeMeshEngine.beginSculptStroke(
                handle, 0f, 0f, 1f, 0f, 0f, 1f,
                SculptBrush.MASK.nativeId, 0.8f, SculptFalloff.CONSTANT.nativeId,
                0, 1, false
            )
            NativeMeshEngine.applySculptDab(
                handle, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 0f, 1f,
                SculptBrush.MASK.nativeId, 0.8f, 1.0f, SculptFalloff.CONSTANT.nativeId,
                false, 0, 1, false, 0f
            )
            NativeMeshEngine.endSculptStroke(handle)
            NativeMeshEngine.copySessionData(handle, null, null, outM)
            assertTrue("Mask brush should paint > 0.5 near hit", outM.any { it > 0.5f })

            NativeMeshEngine.smoothMask(handle, 2)
            NativeMeshEngine.invertMask(handle)
            NativeMeshEngine.copySessionData(handle, null, null, outM)
            assertTrue("Inverted mask should have masked vertices on back", outM.any { it > 0.9f })

            NativeMeshEngine.clearMask(handle)
            NativeMeshEngine.copySessionData(handle, null, null, outM)
            assertTrue("Cleared mask should be all zero", outM.all { it == 0f })

            // Taubin smooth runs cleanly in session
            NativeMeshEngine.taubinSmoothSession(handle, 0.5f, -0.53f, 2)
            NativeMeshEngine.copySessionData(handle, outV, outN, null)
            for (f in outV) assertTrue("NaN/Inf after Taubin smooth", f.isFinite())
        } finally {
            NativeMeshEngine.destroySculptSession(handle)
        }
    }
}
