package com.logosforgestudios.romodel.engine.render

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ViewConfiguration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.scene.GizmoTool
import com.logosforgestudios.romodel.engine.scene.InteractionMode
import com.logosforgestudios.romodel.engine.scene.ShadingMode
import com.logosforgestudios.romodel.engine.scene.StudioScene
import com.logosforgestudios.romodel.engine.scene.StudioSettings
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Composable 3D Viewport powered by Google Filament 1.69.5 (Vulkan + OpenGL ES backends),
 * with automatic fallback to the built-in OpenGL ES 3.0 [GLSurfaceView] + [ViewportRenderer]
 * if Filament initialization fails on a device.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun ViewportView(
    scene: StudioScene,
    selectedNodeId: String?,
    shadingMode: ShadingMode,
    interactionMode: InteractionMode,
    gizmoTool: GizmoTool,
    showGrid: Boolean,
    renderer: ViewportRenderer,
    modifier: Modifier = Modifier,
    settings: StudioSettings = StudioSettings(),
    onFpsUpdate: (Int) -> Unit = {},
    onSelectNode: (String?) -> Unit = {},
    onGizmoDrag: (axis: Int, delta: Float, tool: GizmoTool) -> Unit = { _, _, _ -> },
    onGizmoDragEnd: () -> Unit = {},
    onSculptStroke: (nodeId: String, worldHitPos: Vec3) -> Unit = { _, _ -> },
    onSculptDab: ((nodeId: String, worldHitPos: Vec3, worldNormal: Vec3, isBegin: Boolean) -> Unit)? = null,
    onSculptStrokeEnd: () -> Unit = {}
) {
    val context = LocalContext.current

    val currentSelectedNodeId by rememberUpdatedState(selectedNodeId)
    val currentInteractionMode by rememberUpdatedState(interactionMode)
    val currentGizmoTool by rememberUpdatedState(gizmoTool)
    val currentSettings by rememberUpdatedState(settings)
    val currentOnFpsUpdate by rememberUpdatedState(onFpsUpdate)
    val currentOnSelectNode by rememberUpdatedState(onSelectNode)
    val currentOnGizmoDrag by rememberUpdatedState(onGizmoDrag)
    val currentOnGizmoDragEnd by rememberUpdatedState(onGizmoDragEnd)
    val currentOnSculptStroke by rememberUpdatedState(onSculptStroke)
    val currentOnSculptDab by rememberUpdatedState(onSculptDab)
    val currentOnSculptStrokeEnd by rememberUpdatedState(onSculptStrokeEnd)

    var filamentFailed by remember { mutableStateOf(false) }

    // Keep shared ViewportRenderer state synchronized for picking, camera, and gizmo math
    SideEffect {
        renderer.updateScene(scene)
        renderer.selectedNodeId = selectedNodeId
        renderer.shadingMode = shadingMode
        renderer.interactionMode = interactionMode
        renderer.gizmoTool = gizmoTool
        renderer.showGrid = showGrid
        renderer.outlineColorHex = settings.outlineColorHex
        renderer.outlineThickness = settings.outlineThickness
        renderer.gizmoSensitivity = settings.gizmoSensitivity
        renderer.orbitSensitivity = settings.orbitSensitivity
        renderer.onFpsUpdate = { fps -> currentOnFpsUpdate(fps) }
        renderer.requestRender()
    }

    val touchSlop = remember(context) {
        ViewConfiguration.get(context).scaledTouchSlop.toFloat().coerceAtLeast(10f)
    }

    val touchController = remember(renderer, touchSlop) {
        ViewportTouchController(
            renderer = renderer,
            touchSlop = touchSlop,
            getSelectedNodeId = { currentSelectedNodeId },
            getInteractionMode = { currentInteractionMode },
            getGizmoTool = { currentGizmoTool },
            getGizmoSensitivity = { currentSettings.gizmoSensitivity },
            getOrbitSensitivity = { currentSettings.orbitSensitivity },
            onSelectNode = { currentOnSelectNode(it) },
            onGizmoDrag = { axis, delta, tool -> currentOnGizmoDrag(axis, delta, tool) },
            onGizmoDragEnd = { currentOnGizmoDragEnd() },
            onSculptStroke = { nodeId, hit -> currentOnSculptStroke(nodeId, hit) },
            onSculptDab = { nodeId, hit, normal, isBegin ->
                val handler = currentOnSculptDab
                if (handler != null) {
                    handler(nodeId, hit, normal, isBegin)
                } else {
                    currentOnSculptStroke(nodeId, hit)
                }
            },
            onSculptStrokeEnd = { currentOnSculptStrokeEnd() }
        )
    }

    if (filamentFailed) {
        // Automatic OpenGL ES 3.0 fallback when Filament cannot initialize on this device
        AndroidView(
            modifier = modifier.fillMaxSize(),
            factory = { ctx ->
                renderer.filamentCaptureHandler = null
                GLSurfaceView(ctx).apply {
                    setEGLContextClientVersion(3)
                    setRenderer(renderer)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    setOnTouchListener { _, event ->
                        touchController.onTouchEvent(event)
                    }
                }
            }
        )
    } else {
        FilamentViewportHost(
            scene = scene,
            selectedNodeId = selectedNodeId,
            shadingMode = shadingMode,
            interactionMode = interactionMode,
            gizmoTool = gizmoTool,
            showGrid = showGrid,
            renderer = renderer,
            settings = settings,
            onTouchEvent = { event -> touchController.onTouchEvent(event) },
            onFpsUpdate = { fps -> currentOnFpsUpdate(fps) },
            onFilamentUnavailable = { filamentFailed = true },
            modifier = modifier
        )
    }
}

/**
 * Low-latency multi-touch gesture state machine for the 3D viewport:
 * - 1-finger tap: 3D raycast object selection
 * - 1-finger drag: Gizmo axis transform (if hit), Sculpt stroke (in Sculpt Mode with BVH raycast +
 *   grab/snake-hook plane tracking), or Camera Orbit
 * - 2-finger pinch + drag: Simultaneous Camera Zoom & Pan (works seamlessly inside Sculpt Mode)
 */
private class ViewportTouchController(
    private val renderer: ViewportRenderer,
    private val touchSlop: Float,
    private val getSelectedNodeId: () -> String?,
    private val getInteractionMode: () -> InteractionMode,
    private val getGizmoTool: () -> GizmoTool,
    private val getGizmoSensitivity: () -> Float,
    private val getOrbitSensitivity: () -> Float,
    private val onSelectNode: (String?) -> Unit,
    private val onGizmoDrag: (axis: Int, delta: Float, tool: GizmoTool) -> Unit,
    private val onGizmoDragEnd: () -> Unit,
    private val onSculptStroke: (nodeId: String, worldHitPos: Vec3) -> Unit,
    private val onSculptDab: (nodeId: String, worldHitPos: Vec3, worldNormal: Vec3, isBegin: Boolean) -> Unit,
    private val onSculptStrokeEnd: () -> Unit
) {
    private enum class GestureMode {
        NONE,
        ORBIT,
        GIZMO_DRAG,
        SCULPT,
        TWO_FINGER_NAV
    }

    private var mode = GestureMode.NONE
    private var activeGizmoAxis = -1
    private var activeSculptNodeId: String? = null
    private var sculptGrabPlanePoint: Vec3? = null
    private var sculptGrabPlaneNormal: Vec3? = null
    private var sculptLastNormal: Vec3 = Vec3.UP

    private var downX = 0f
    private var downY = 0f
    private var downTimeMs = 0L
    private var movedBeyondSlop = false

    private var lastX = 0f
    private var lastY = 0f

    private var lastMidX = 0f
    private var lastMidY = 0f
    private var lastSpan = 0f

    fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                downTimeMs = event.eventTime
                movedBeyondSlop = false
                activeGizmoAxis = -1
                activeSculptNodeId = null
                sculptGrabPlanePoint = null
                sculptGrabPlaneNormal = null

                val interaction = getInteractionMode()
                val selId = getSelectedNodeId()
                val tool = getGizmoTool()

                if (interaction == InteractionMode.SCULPT && selId != null) {
                    val sessionHandle = if (renderer.activeSculptNodeId == selId) renderer.activeSculptSessionHandle else 0L
                    val hit = renderer.pickMeshHitDetailed(selId, event.x, event.y, sessionHandle)
                    if (hit != null) {
                        mode = GestureMode.SCULPT
                        activeSculptNodeId = selId
                        movedBeyondSlop = true
                        sculptLastNormal = hit.worldNormal
                        val viewForward = (renderer.camera.target - renderer.camera.getEyePosition()).normalized()
                        sculptGrabPlanePoint = hit.worldPos
                        sculptGrabPlaneNormal = if (viewForward.lengthSquared() > 1e-6f) -viewForward else Vec3.UNIT_Z
                        renderer.sculptIsStrokeActive = true
                        renderer.sculptCursor = ViewportRenderer.SculptCursorState(
                            worldPos = hit.worldPos,
                            worldNormal = hit.worldNormal,
                            nodeId = selId
                        )
                        renderer.requestRender()
                        onSculptDab(selId, hit.worldPos, hit.worldNormal, true)
                        return true
                    } else if (renderer.sculptLockOrbit) {
                        // Consume drag when orbit lock is toggled so users don't accidentally spin camera
                        mode = GestureMode.NONE
                        return true
                    }
                }

                if (interaction != InteractionMode.SCULPT && selId != null && tool != GizmoTool.SELECT) {
                    val hitAxis = renderer.pickGizmoAxisAt(event.x, event.y)
                    if (hitAxis != -1) {
                        mode = GestureMode.GIZMO_DRAG
                        activeGizmoAxis = hitAxis
                        renderer.activeGizmoAxis = hitAxis
                        movedBeyondSlop = true
                        renderer.requestRender()
                        return true
                    }
                }

                mode = GestureMode.ORBIT
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    finishSingleFingerActionIfNeeded()
                    mode = GestureMode.TWO_FINGER_NAV
                    movedBeyondSlop = true
                    lastMidX = (event.getX(0) + event.getX(1)) * 0.5f
                    lastMidY = (event.getY(0) + event.getY(1)) * 0.5f
                    lastSpan = hypot(
                        event.getX(1) - event.getX(0),
                        event.getY(1) - event.getY(0)
                    ).coerceAtLeast(1f)
                }
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (mode == GestureMode.TWO_FINGER_NAV && event.pointerCount >= 2) {
                    val midX = (event.getX(0) + event.getX(1)) * 0.5f
                    val midY = (event.getY(0) + event.getY(1)) * 0.5f
                    val span = hypot(
                        event.getX(1) - event.getX(0),
                        event.getY(1) - event.getY(0)
                    ).coerceAtLeast(1f)

                    val dx = midX - lastMidX
                    val dy = midY - lastMidY
                    val orbitSens = getOrbitSensitivity().coerceIn(0.2f, 3.0f)
                    if (abs(dx) > 0.25f || abs(dy) > 0.25f) {
                        renderer.camera.pan(dx * orbitSens, dy * orbitSens)
                        renderer.requestRender()
                    }
                    if (lastSpan > 1f) {
                        val scale = span / lastSpan
                        if (abs(scale - 1f) > 0.002f) {
                            renderer.camera.zoom(scale)
                            renderer.requestRender()
                        }
                    }

                    lastMidX = midX
                    lastMidY = midY
                    lastSpan = span
                    return true
                }

                if (event.pointerCount == 1) {
                    val x = event.x
                    val y = event.y
                    val dx = x - lastX
                    val dy = y - lastY
                    lastX = x
                    lastY = y

                    if (!movedBeyondSlop && hypot(x - downX, y - downY) > touchSlop) {
                        movedBeyondSlop = true
                    }

                    when (mode) {
                        GestureMode.SCULPT -> {
                            val nodeId = activeSculptNodeId
                            if (nodeId != null) {
                                val brush = renderer.sculptBrush
                                val isPlaneDragBrush = brush == com.logosforgestudios.romodel.engine.scene.SculptBrush.GRAB ||
                                    brush == com.logosforgestudios.romodel.engine.scene.SculptBrush.SNAKE_HOOK
                                if (isPlaneDragBrush) {
                                    val pp = sculptGrabPlanePoint
                                    val pn = sculptGrabPlaneNormal
                                    if (pp != null && pn != null) {
                                        val ray = renderer.camera.screenToRay(x, y, renderer.viewportWidth, renderer.viewportHeight)
                                        val denom = ray.direction.dot(pn)
                                        if (abs(denom) > 1e-4f) {
                                            val t = (pp - ray.origin).dot(pn) / denom
                                            if (t > 0f) {
                                                val planeHit = ray.pointAt(t)
                                                renderer.sculptCursor = ViewportRenderer.SculptCursorState(
                                                    worldPos = planeHit,
                                                    worldNormal = sculptLastNormal,
                                                    nodeId = nodeId
                                                )
                                                renderer.requestRender()
                                                onSculptDab(nodeId, planeHit, sculptLastNormal, false)
                                                return true
                                            }
                                        }
                                    }
                                }
                                val sessionHandle = if (renderer.activeSculptNodeId == nodeId) renderer.activeSculptSessionHandle else 0L
                                val hit = renderer.pickMeshHitDetailed(nodeId, x, y, sessionHandle)
                                if (hit != null) {
                                    sculptLastNormal = hit.worldNormal
                                    renderer.sculptCursor = ViewportRenderer.SculptCursorState(
                                        worldPos = hit.worldPos,
                                        worldNormal = hit.worldNormal,
                                        nodeId = nodeId
                                    )
                                    renderer.requestRender()
                                    onSculptDab(nodeId, hit.worldPos, hit.worldNormal, false)
                                }
                            }
                        }

                        GestureMode.GIZMO_DRAG -> {
                            if (activeGizmoAxis in 0..2) {
                                val tool = getGizmoTool()
                                val delta = if (tool == GizmoTool.ROTATE) {
                                    ((dx - dy) * 0.22f * getGizmoSensitivity()).coerceIn(-10f, 10f)
                                } else {
                                    renderer.computeAxisDragDelta(activeGizmoAxis, dx, dy)
                                }
                                if (abs(delta) > 1e-5f) {
                                    onGizmoDrag(activeGizmoAxis, delta, tool)
                                    renderer.requestRender()
                                }
                            }
                        }

                        GestureMode.ORBIT -> {
                            if (movedBeyondSlop) {
                                val orbitSens = getOrbitSensitivity().coerceIn(0.2f, 3.0f)
                                renderer.camera.orbit(dx * orbitSens, dy * orbitSens)
                                renderer.requestRender()
                            }
                        }

                        else -> Unit
                    }
                }
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (mode == GestureMode.TWO_FINGER_NAV && event.pointerCount <= 2) {
                    mode = GestureMode.NONE
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val isTap = !movedBeyondSlop &&
                    mode == GestureMode.ORBIT &&
                    (event.eventTime - downTimeMs) < 320L

                finishSingleFingerActionIfNeeded()
                mode = GestureMode.NONE

                if (isTap) {
                    val hitNodeId = renderer.pickNodeAt(event.x, event.y)
                    onSelectNode(hitNodeId)
                    renderer.requestRender()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                finishSingleFingerActionIfNeeded()
                mode = GestureMode.NONE
                return true
            }
        }
        return false
    }

    private fun finishSingleFingerActionIfNeeded() {
        if (mode == GestureMode.GIZMO_DRAG) {
            renderer.activeGizmoAxis = -1
            activeGizmoAxis = -1
            onGizmoDragEnd()
            renderer.requestRender()
        } else if (mode == GestureMode.SCULPT) {
            activeSculptNodeId = null
            sculptGrabPlanePoint = null
            sculptGrabPlaneNormal = null
            renderer.sculptIsStrokeActive = false
            onSculptStrokeEnd()
            renderer.requestRender()
        }
    }
}
