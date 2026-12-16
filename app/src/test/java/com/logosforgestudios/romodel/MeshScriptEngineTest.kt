package com.logosforgestudios.romodel

import com.logosforgestudios.romodel.engine.scene.StudioScene
import com.logosforgestudios.romodel.engine.script.MeshScriptEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MeshScriptEngineTest {

    @Test
    fun executesBlenderStyleLoopAndCreatesNamedSceneNodes() {
        val script = """
            import bpy
            import math

            count = 4
            for i in range(count):
                a = math.radians(i * 90)
                x = math.cos(a) * 2.0
                z = math.sin(a) * 2.0
                bpy.ops.mesh.primitive_cylinder_add(vertices=16, radius=0.25, depth=1.8, location=(x, 0.9, z))
                obj = bpy.context.active_object
                obj.name = f"Post_{i + 1}"
            print("Done", count)
        """.trimIndent()

        val result = MeshScriptEngine.execute(script)
        assertTrue(result.error ?: "Expected success", result.success)
        assertEquals(4, result.nodes.size)
        assertEquals("Post_1", result.nodes[0].name)
        assertEquals("Post_4", result.nodes[3].name)
        assertEquals(2.0f, result.nodes[0].transform.position.x, 1e-3f)
        assertEquals(2.0f, result.nodes[1].transform.position.z, 1e-3f)
        assertEquals(listOf("Done 4"), result.logs)
        assertTrue(result.totalTriangles > 0)

        val updatedScene = MeshScriptEngine.applyToScene(StudioScene(), result)
        assertEquals(4, updatedScene.nodes.size)
    }

    @Test
    fun supportsPrimitivesModifiersAndJoin() {
        val script = """
            cube(name="Base", size_x=2.0, size_y=0.5, size_z=1.0, bevel=0.08, location=(0, 0.25, 0))
            subdivide(cuts=1)
            torus(name="Ring", major_radius=0.8, minor_radius=0.15, location=(0, 1.0, 0))
            cone(name="Tip", radius1=0.4, radius2=0.0, depth=0.8, location=(0, 1.6, 0))
            wedge(name="Ramp", size=1.0, location=(1.5, 0.5, 0))
            mirror(axis="X")
            join(name="CombinedAsset")
        """.trimIndent()

        val result = MeshScriptEngine.execute(script)
        assertTrue(result.error ?: "Expected success", result.success)
        assertEquals(1, result.nodes.size)
        assertEquals("CombinedAsset", result.nodes[0].name)
        val mesh = result.nodes[0].mesh!!
        assertTrue(mesh.vertexCount > 100)
        assertTrue(mesh.triangleCount > 100)
        for (idx in mesh.indices) {
            assertTrue(idx in 0 until mesh.vertexCount)
        }
    }

    @Test
    fun rejectsEmptyOrUnknownCommandsCleanly() {
        val empty = MeshScriptEngine.execute("   ")
        assertFalse(empty.success)

        val invalid = MeshScriptEngine.execute("unknown_mesh_command(123)")
        assertFalse(invalid.success)
        assertTrue(invalid.error?.contains("unsupported command") == true)
    }
}
