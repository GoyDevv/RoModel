package com.logosforgestudios.romodel

import com.logosforgestudios.romodel.engine.anim.AnimationEngine
import com.logosforgestudios.romodel.engine.math.Mat4
import com.logosforgestudios.romodel.engine.math.Quat
import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.mesh.PrimitiveGenerator
import com.logosforgestudios.romodel.engine.rig.RiggingEngine
import com.logosforgestudios.romodel.engine.scene.AnimationClip
import com.logosforgestudios.romodel.engine.scene.BoneData
import com.logosforgestudios.romodel.engine.scene.EasingType
import com.logosforgestudios.romodel.engine.scene.NodeType
import com.logosforgestudios.romodel.engine.scene.PostProcessSettings
import com.logosforgestudios.romodel.engine.scene.SceneNode
import com.logosforgestudios.romodel.engine.scene.StudioScene
import com.logosforgestudios.romodel.engine.scene.Transform
import com.logosforgestudios.romodel.engine.undo.UndoManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RoModelEngineTest {

    @Test
    fun math3d_trsInverseAndQuatRoundTrip() {
        val pos = Vec3(2.5f, -1.25f, 4.0f)
        val rot = Quat.fromEulerDegrees(25f, -40f, 15f)
        val scale = Vec3(1.5f, 0.75f, 2.0f)
        val mat = Mat4.fromTRS(pos, rot, scale)
        val inv = mat.inverse()
        val p = Vec3(0.3f, 1.1f, -0.7f)
        val roundTrip = inv.transformPoint(mat.transformPoint(p))
        assertEquals(p.x, roundTrip.x, 1e-4f)
        assertEquals(p.y, roundTrip.y, 1e-4f)
        assertEquals(p.z, roundTrip.z, 1e-4f)
    }

    @Test
    fun studioScene_indexesHierarchyAndComputesWorldMatrix() {
        val root = SceneNode(
            id = "root",
            name = "Root",
            type = NodeType.EMPTY,
            transform = Transform(position = Vec3(1f, 2f, 3f))
        )
        val child = SceneNode(
            id = "child",
            name = "Child",
            type = NodeType.MESH,
            parentId = "root",
            transform = Transform(position = Vec3(4f, 0f, -1f)),
            mesh = PrimitiveGenerator.createCube(1f)
        )
        val scene = StudioScene(nodes = listOf(root, child))
        assertEquals("Root", scene.findNode("root")?.name)
        assertEquals(1, scene.getChildren("root").size)
        assertEquals("child", scene.getChildren("root").first().id)

        val worldPos = scene.getWorldMatrix("child").transformPoint(Vec3.ZERO)
        assertEquals(5f, worldPos.x, 1e-4f)
        assertEquals(2f, worldPos.y, 1e-4f)
        assertEquals(2f, worldPos.z, 1e-4f)
    }

    @Test
    fun postProcessSettings_hashCodeTracksFields() {
        val a = PostProcessSettings()
        val b = a.copy()
        val c = a.copy(bloomStrength = 0.77f)
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        assertNotEquals(a, c)
        assertNotEquals(a.hashCode(), c.hashCode())
    }

    @Test
    fun undoManager_structuralSharingMaxStepsAndCoalesce() {
        val cube = PrimitiveGenerator.createCube(1f)
        val node = SceneNode(id = "n1", name = "Cube", mesh = cube)
        val scene0 = StudioScene(nodes = listOf(node))

        val manager = UndoManager(maxSteps = 4)
        manager.pushSnapshot("move1", scene0)
        val moved1 = scene0.copy(nodes = listOf(node.copy(transform = Transform(position = Vec3(1f, 0f, 0f)))))

        val undone = manager.undo(moved1)
        assertNotNull(undone)
        assertEquals(0f, undone!!.nodes[0].transform.position.x, 1e-5f)
        // Immutable mesh array reference should be structurally shared, not cloned
        assertSame(cube.vertices, undone.nodes[0].mesh!!.vertices)

        // Coalesced slider snapshots collapse into one undo step
        manager.clear()
        manager.pushCoalescedSnapshot("slide", scene0, "exposure")
        manager.pushCoalescedSnapshot("slide", moved1, "exposure")
        manager.pushCoalescedSnapshot(
            "slide",
            scene0.copy(nodes = listOf(node.copy(transform = Transform(position = Vec3(2f, 0f, 0f))))),
            "exposure"
        )
        manager.breakCoalesce()
        val afterUndo = manager.undo(
            scene0.copy(nodes = listOf(node.copy(transform = Transform(position = Vec3(3f, 0f, 0f)))))
        )
        assertNotNull(afterUndo)
        assertEquals(0f, afterUndo!!.nodes[0].transform.position.x, 1e-5f)
        assertFalse(manager.canUndo)

        // Dynamic maxSteps clamp & trim (minimum supported limit is 5)
        manager.clear()
        manager.setMaxSteps(2)
        assertEquals(5, manager.maxSteps)
        manager.setMaxSteps(6)
        repeat(10) { idx ->
            val s = scene0.copy(nodes = listOf(node.copy(transform = Transform(position = Vec3(idx.toFloat(), 0f, 0f)))))
            manager.pushSnapshot("step$idx", s)
        }
        var cur: StudioScene? = scene0
        var count = 0
        while (true) {
            val prev = manager.undo(cur!!) ?: break
            cur = prev
            count++
        }
        assertEquals(6, count)
        assertNull(manager.undo(cur!!))
    }

    @Test
    fun animationEngine_insertEvaluateLoopAndDelete() {
        val node0 = SceneNode(
            id = "box",
            name = "Box",
            transform = Transform(position = Vec3(0f, 0f, 0f)),
            mesh = PrimitiveGenerator.createCube(1f)
        )
        val node30 = node0.copy(transform = Transform(position = Vec3(10f, 0f, 0f)))
        var clip = AnimationClip(id = "c1", name = "Slide", durationSec = 1.0f, fps = 30, loop = true)
        clip = AnimationEngine.insertKeyframe(clip, node0, 0, EasingType.LINEAR)
        clip = AnimationEngine.insertKeyframe(clip, node30, 30, EasingType.LINEAR)

        val scene = StudioScene(nodes = listOf(node0), clips = listOf(clip), activeClipId = clip.id)
        val mid = AnimationEngine.applyClipAtFrame(scene, clip, 15f)
        assertEquals(5f, mid.nodes[0].transform.position.x, 1e-2f)

        // Loop wraps frame 45 back to frame 15
        val looped = AnimationEngine.applyClipAtFrame(scene, clip, 45f)
        assertEquals(5f, looped.nodes[0].transform.position.x, 1e-2f)

        // Deleting frame 30 removes its key
        val trimmed = AnimationEngine.deleteKeyframe(clip, "box", 30)
        val afterDel = AnimationEngine.applyClipAtFrame(scene, trimmed, 30f)
        assertEquals(0f, afterDel.nodes[0].transform.position.x, 1e-2f)
    }

    @Test
    fun riggingEngine_autoBindWeightsNormalizesAndCoversAllVertices() {
        val mesh = PrimitiveGenerator.createBox(1f, 2f, 1f)
        val meshNode = SceneNode(id = "body", name = "Body", type = NodeType.MESH, mesh = mesh)
        val boneLow = SceneNode(
            id = "b_low",
            name = "Lower",
            type = NodeType.BONE,
            transform = Transform(position = Vec3(0f, -1f, 0f)),
            bone = BoneData(length = 1.0f, headOffset = Vec3.ZERO, tailOffset = Vec3(0f, 1f, 0f))
        )
        val boneHigh = SceneNode(
            id = "b_high",
            name = "Upper",
            type = NodeType.BONE,
            transform = Transform(position = Vec3(0f, 0f, 0f)),
            bone = BoneData(length = 1.0f, headOffset = Vec3.ZERO, tailOffset = Vec3(0f, 1f, 0f))
        )
        val scene = StudioScene(nodes = listOf(meshNode, boneLow, boneHigh))
        val bound = RiggingEngine.autoBindWeights(meshNode, listOf(boneLow, boneHigh), scene)
        val weights = bound.mesh!!.weights
        assertEquals(mesh.vertexCount, weights.size)
        for (v in 0 until mesh.vertexCount) {
            val list = weights[v]
            assertNotNull(list)
            val sum = list!!.sumOf { it.weight.toDouble() }.toFloat()
            assertTrue("Expected normalized weights near 1.0, got $sum", abs(sum - 1f) < 1e-3f)
        }
    }
}
