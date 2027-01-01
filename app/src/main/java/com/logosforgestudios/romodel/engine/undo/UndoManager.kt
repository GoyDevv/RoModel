package com.logosforgestudios.romodel.engine.undo

import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.scene.AnimationClip
import com.logosforgestudios.romodel.engine.scene.SceneNode
import com.logosforgestudios.romodel.engine.scene.StudioScene

/**
 * Immutable snapshot of a [StudioScene]'s nodes and animation clips.
 * Uses structural sharing for immutable [com.logosforgestudios.romodel.engine.scene.MeshData]
 * arrays so pushing undo history on high-poly sculpt scenes takes microseconds and avoids
 * duplicating unchanged vertex buffers across the entire scene.
 */
data class SceneSnapshot(
    val label: String,
    val nodes: List<SceneNode>,
    val clips: List<AnimationClip>
)

/**
 * Bounded undo/redo history manager for RoModel scenes.
 */
class UndoManager(
    maxSteps: Int = DEFAULT_MAX_STEPS
) {
    private var maxStepsLimit: Int = maxSteps.coerceAtLeast(1)
    private val undoStack = ArrayDeque<SceneSnapshot>()
    private val redoStack = ArrayDeque<SceneSnapshot>()
    private var lastCoalesceKey: String? = null
    private var lastCoalesceTimeMs: Long = 0L

    val maxSteps: Int
        get() = maxStepsLimit

    val canUndo: Boolean
        get() = undoStack.isNotEmpty()

    val canRedo: Boolean
        get() = redoStack.isNotEmpty()

    val undoLabel: String?
        get() = undoStack.lastOrNull()?.label

    val redoLabel: String?
        get() = redoStack.lastOrNull()?.label

    fun setMaxSteps(limit: Int) {
        maxStepsLimit = limit.coerceIn(5, 500)
        trimToLimit(undoStack)
        trimToLimit(redoStack)
    }

    /**
     * Captures a structurally shared snapshot of [scene]'s nodes and clips onto the undo stack.
     * Clears the redo stack and evicts the oldest entry if the stack exceeds [maxSteps].
     */
    fun pushSnapshot(label: String, scene: StudioScene) {
        pushSnapshot(label, scene.nodes, scene.clips)
    }

    /**
     * Captures a snapshot coalescing rapid repeated edits (such as slider drags) sharing the
     * same [coalesceKey] within [windowMs] into a single undo step.
     */
    fun pushCoalescedSnapshot(
        label: String,
        scene: StudioScene,
        coalesceKey: String,
        windowMs: Long = 600L
    ) {
        val now = System.currentTimeMillis()
        if (lastCoalesceKey == coalesceKey && (now - lastCoalesceTimeMs) <= windowMs && undoStack.isNotEmpty()) {
            lastCoalesceTimeMs = now
            return
        }
        lastCoalesceKey = coalesceKey
        lastCoalesceTimeMs = now
        pushSnapshot(label, scene.nodes, scene.clips)
    }

    fun breakCoalesce() {
        lastCoalesceKey = null
        lastCoalesceTimeMs = 0L
    }

    /**
     * Pushes a [SceneSnapshot] onto the undo stack while structurally sharing unchanged
     * [com.logosforgestudios.romodel.engine.scene.MeshData] buffers.
     */
    fun pushSnapshot(
        label: String,
        nodes: List<SceneNode>,
        clips: List<AnimationClip>
    ) {
        val snapshot = createSnapshot(label, nodes, clips)
        undoStack.addLast(snapshot)
        trimToLimit(undoStack)
        redoStack.clear()
    }

    /**
     * Undoes the most recent action: saves [currentNodes]/[currentClips] onto the redo stack
     * and returns the restored [SceneSnapshot], or `null` if the undo stack is empty.
     */
    fun undo(
        currentNodes: List<SceneNode>,
        currentClips: List<AnimationClip>
    ): SceneSnapshot? {
        if (undoStack.isEmpty()) return null
        breakCoalesce()

        val target = undoStack.removeLast()
        val redoEntry = createSnapshot(target.label, currentNodes, currentClips)
        redoStack.addLast(redoEntry)
        trimToLimit(redoStack)

        return createSnapshot(target.label, target.nodes, target.clips)
    }

    fun undo(scene: StudioScene): StudioScene? {
        val restored = undo(scene.nodes, scene.clips) ?: return null
        return scene.copy(nodes = restored.nodes, clips = restored.clips)
    }

    /**
     * Re-applies the most recently undone action: saves [currentNodes]/[currentClips] onto
     * the undo stack and returns the restored [SceneSnapshot], or `null` if redo is empty.
     */
    fun redo(
        currentNodes: List<SceneNode>,
        currentClips: List<AnimationClip>
    ): SceneSnapshot? {
        if (redoStack.isEmpty()) return null
        breakCoalesce()

        val target = redoStack.removeLast()
        val undoEntry = createSnapshot(target.label, currentNodes, currentClips)
        undoStack.addLast(undoEntry)
        trimToLimit(undoStack)

        return createSnapshot(target.label, target.nodes, target.clips)
    }

    fun redo(scene: StudioScene): StudioScene? {
        val restored = redo(scene.nodes, scene.clips) ?: return null
        return scene.copy(nodes = restored.nodes, clips = restored.clips)
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
        breakCoalesce()
    }

    private fun trimToLimit(stack: ArrayDeque<SceneSnapshot>) {
        val limit = maxStepsLimit.coerceAtLeast(1)
        while (stack.size > limit) {
            stack.removeFirst()
        }
    }

    private fun createSnapshot(
        label: String,
        nodes: List<SceneNode>,
        clips: List<AnimationClip>
    ): SceneSnapshot = SceneSnapshot(
        label = label,
        // MeshData, MaterialData, LightData, and BoneData arrays are immutable across edits;
        // cloning lightweight wrapper objects preserves isolation without copying large buffers.
        nodes = nodes.map { node ->
            node.copy(
                transform = node.transform.deepCopy(),
                material = node.material.deepCopy(),
                light = node.light?.deepCopy(),
                bone = node.bone?.deepCopy(),
                metadata = if (node.metadata.isEmpty()) emptyMap() else node.metadata.toMap()
            )
        },
        clips = clips.map { deepCopyClip(it) }
    )

    private fun deepCopyClip(clip: AnimationClip): AnimationClip = clip.copy(
        tracks = clip.tracks.map { track ->
            track.copy(
                keyframes = track.keyframes.map { kf ->
                    kf.copy(value = Vec3(kf.value.x, kf.value.y, kf.value.z))
                }
            )
        }
    )

    companion object {
        const val DEFAULT_MAX_STEPS = 40
    }
}
