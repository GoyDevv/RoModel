package com.logosforgestudios.romodel.engine.render

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import android.view.PixelCopy
import android.view.Surface
import android.view.SurfaceView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.filament.Box as FilamentBox
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Colors
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndexBuffer
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.RenderableManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.Texture
import com.google.android.filament.ToneMapper
import com.google.android.filament.VertexBuffer
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import com.logosforgestudios.romodel.engine.io.ModelExchange
import com.logosforgestudios.romodel.engine.math.Mat4
import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.math.Vec4
import com.logosforgestudios.romodel.engine.scene.EnvironmentPreset
import com.logosforgestudios.romodel.engine.scene.FilamentAoType
import com.logosforgestudios.romodel.engine.scene.FilamentBloomBlendMode
import com.logosforgestudios.romodel.engine.scene.FilamentQuality
import com.logosforgestudios.romodel.engine.scene.FilamentShadowType
import com.logosforgestudios.romodel.engine.scene.GizmoTool
import com.logosforgestudios.romodel.engine.scene.InteractionMode
import com.logosforgestudios.romodel.engine.scene.LightKind
import com.logosforgestudios.romodel.engine.scene.MaterialData
import com.logosforgestudios.romodel.engine.scene.MeshData
import com.logosforgestudios.romodel.engine.scene.NodeType
import com.logosforgestudios.romodel.engine.scene.PostProcessSettings
import com.logosforgestudios.romodel.engine.scene.RenderEngine
import com.logosforgestudios.romodel.engine.scene.SceneNode
import com.logosforgestudios.romodel.engine.scene.SculptBrush
import com.logosforgestudios.romodel.engine.scene.ShadingMode
import com.logosforgestudios.romodel.engine.scene.StudioScene
import com.logosforgestudios.romodel.engine.scene.StudioSettings
import com.logosforgestudios.romodel.engine.scene.ToneMappingMode
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val FILAMENT_TAG = "RoModelFilament"
private const val FILAMENT_DEG_TO_RAD = (PI / 180.0).toFloat()
private const val FILAMENT_FPS_INTERVAL_NS = 650_000_000L
private const val CUBEMAP_SIZE = 64
private const val CUBEMAP_LEVELS = 7

private object FilamentBootstrap {
    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    runCatching { Filament.init() }
                    runCatching { Utils.init() }
                    initialized = true
                }
            }
        }
    }
}

/**
 * Hardware-accelerated Google Filament 1.69.5 PBR Viewport Host (Vulkan + OpenGL ES).
 * Renders in-memory glTF/GLB scene geometry + depth-tested 3D floor grid, incremental
 * TransformManager updates (zero GLB rebuild on gizmo drag / bone move), procedural HDRI
 * cubemap reflections, multi-light rigs, ShadingModes (PBR, Solid, MatCap, Wireframe, X-Ray),
 * and mobile-tuned PostProcessSettings, paired with a clipped Compose Canvas overlay for
 * selection outlines, 3D transform gizmos, light icons, and wireframe/X-ray edges.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun FilamentViewportHost(
    scene: StudioScene,
    selectedNodeId: String?,
    shadingMode: ShadingMode,
    interactionMode: InteractionMode,
    gizmoTool: GizmoTool,
    showGrid: Boolean,
    renderer: ViewportRenderer,
    settings: StudioSettings,
    onTouchEvent: (MotionEvent) -> Boolean,
    onFpsUpdate: (Int) -> Unit,
    onFilamentUnavailable: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val currentScene by rememberUpdatedState(scene)
    val currentSelectedNodeId by rememberUpdatedState(selectedNodeId)
    val currentShadingMode by rememberUpdatedState(shadingMode)
    val currentInteractionMode by rememberUpdatedState(interactionMode)
    val currentGizmoTool by rememberUpdatedState(gizmoTool)
    val currentShowGrid by rememberUpdatedState(showGrid)
    val currentSettings by rememberUpdatedState(settings)
    val currentOnTouchEvent by rememberUpdatedState(onTouchEvent)
    val currentOnFpsUpdate by rememberUpdatedState(onFpsUpdate)
    val currentOnFilamentUnavailable by rememberUpdatedState(onFilamentUnavailable)

    val selectedNode = remember(scene, selectedNodeId) {
        selectedNodeId?.let { scene.findNode(it) }
    }
    val outlineCacheKeyMesh = selectedNode?.mesh?.takeUnless { renderer.sculptIsStrokeActive }
    val selectedOutlineCache = remember(selectedNodeId, outlineCacheKeyMesh) {
        outlineCacheKeyMesh?.let { buildSelectedOutlineCache(it) }
    }
    val currentSelectedOutlineCache by rememberUpdatedState(selectedOutlineCache)

    var overlayFrameTick by remember { mutableLongStateOf(0L) }
    var initFailed by remember { mutableStateOf(false) }
    val arrowheadPath = remember { Path() }
    val outlinePath = remember { Path() }
    val edgePath = remember { Path() }
    val gizmoPath = remember { Path() }
    val cursorPath = remember { Path() }
    val edgeScratch = remember { WireframeScratch() }

    val session = remember(context, settings.renderEngine) {
        FilamentBootstrap.ensureInitialized()
        runCatching {
            FilamentSession.create(context, settings.renderEngine)
        }.onFailure { err ->
            Log.e(FILAMENT_TAG, "Filament Engine.create() failed", err)
        }.getOrNull()
    }

    if (session == null || initFailed) {
        LaunchedEffect(Unit) {
            currentOnFilamentUnavailable()
        }
        return
    }

    val surfaceView = remember(context) {
        SurfaceView(context).apply {
            setOnTouchListener { _, event ->
                currentOnTouchEvent(event)
            }
        }
    }

    DisposableEffect(lifecycleOwner, surfaceView, session) {
        val choreographer = Choreographer.getInstance()
        val displayHelper = DisplayHelper(context)
        val uiHelper = UiHelper(UiHelper.ContextErrorPolicy.DONT_CHECK)
        val mainHandler = Handler(Looper.getMainLooper())

        var rawSurfaceWidth = max(surfaceView.width, 1)
        var rawSurfaceHeight = max(surfaceView.height, 1)
        var surfaceWidth = rawSurfaceWidth
        var surfaceHeight = rawSurfaceHeight
        var appliedRenderScale = -1f
        var frameCount = 0
        var lastFpsTimestampNs = System.nanoTime()
        var lastRenderedFrameNs = 0L
        var isRunning = true
        var dirtyFramesRemaining = 6

        renderer.filamentCaptureHandler = { onComplete ->
            mainHandler.post {
                val w = surfaceView.width
                val h = surfaceView.height
                if (w <= 0 || h <= 0) {
                    val empty = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
                    onComplete(empty)
                    return@post
                }
                dirtyFramesRemaining = max(dirtyFramesRemaining, 3)
                val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                runCatching {
                    PixelCopy.request(
                        surfaceView,
                        bitmap,
                        { copyResult ->
                            if (copyResult == PixelCopy.SUCCESS) {
                                onComplete(bitmap)
                            } else {
                                Log.w(FILAMENT_TAG, "PixelCopy returned status $copyResult")
                                onComplete(bitmap)
                            }
                        },
                        mainHandler
                    )
                }.onFailure { err ->
                    Log.e(FILAMENT_TAG, "PixelCopy capture failed", err)
                    onComplete(bitmap)
                }
            }
        }

        var lastCamHash = 0
        var hasLastCamSnapshot = false
        var lastOverlayStateHash = 0
        var hasLastOverlaySnapshot = false
        var lastEyeX = Float.NaN
        var lastEyeY = Float.NaN
        var lastEyeZ = Float.NaN
        var lastTargetX = Float.NaN
        var lastTargetY = Float.NaN
        var lastTargetZ = Float.NaN
        var lastFovDeg = Float.NaN
        var lastSelectedId: String? = null
        var lastShadingOrd = -1
        var lastGizmoOrd = -1
        var lastActiveGizmoAxis = -1
        var lastStructSig = 0
        var lastTransSig = 0
        var lastOutlineColorHex = 0L
        var lastOutlineThickness = Float.NaN
        var lastSculptOverlaySig = 0
        var lastInteractionOrd = -1

        fun applyRenderScaleIfNeeded(): Boolean {
            val rawW = surfaceView.width
            val rawH = surfaceView.height
            if (rawW <= 0 || rawH <= 0) return false
            val scale = currentSettings.renderScale.coerceIn(0.5f, 1.0f)
            if (rawW == rawSurfaceWidth && rawH == rawSurfaceHeight && scale == appliedRenderScale) {
                return false
            }
            rawSurfaceWidth = rawW
            rawSurfaceHeight = rawH
            appliedRenderScale = scale
            renderer.updateViewportSize(rawSurfaceWidth, rawSurfaceHeight)
            val desiredW = max(1, (rawSurfaceWidth * scale).toInt())
            val desiredH = max(1, (rawSurfaceHeight * scale).toInt())
            uiHelper.setDesiredSize(desiredW, desiredH)
            return true
        }

        val layoutListener = android.view.View.OnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            val w = right - left
            val h = bottom - top
            if (w > 0 && h > 0) {
                if (applyRenderScaleIfNeeded()) {
                    dirtyFramesRemaining = 6
                }
            }
        }
        surfaceView.addOnLayoutChangeListener(layoutListener)

        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                runCatching {
                    session.swapChain?.let { old -> session.engine.destroySwapChain(old) }
                    session.swapChain = session.engine.createSwapChain(surface)
                    displayHelper.attach(session.filamentRenderer, surfaceView.display)
                    dirtyFramesRemaining = 6
                }.onFailure { err ->
                    Log.e(FILAMENT_TAG, "Failed creating Filament SwapChain", err)
                    initFailed = true
                }
            }

            override fun onDetachedFromSurface() {
                runCatching {
                    displayHelper.detach()
                    session.swapChain?.let { old ->
                        session.engine.destroySwapChain(old)
                        session.swapChain = null
                        session.engine.flushAndWait()
                    }
                }
            }

            override fun onResized(width: Int, height: Int) {
                surfaceWidth = max(width, 1)
                surfaceHeight = max(height, 1)
                session.view.viewport = Viewport(0, 0, surfaceWidth, surfaceHeight)
                val rawW = surfaceView.width
                val rawH = surfaceView.height
                if (rawW > 0 && rawH > 0) {
                    renderer.updateViewportSize(rawW, rawH)
                } else {
                    renderer.updateViewportSize(surfaceWidth, surfaceHeight)
                }
                applyRenderScaleIfNeeded()
                dirtyFramesRemaining = 6
                overlayFrameTick++
            }
        }
        uiHelper.attachTo(surfaceView)
        applyRenderScaleIfNeeded()

        val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!isRunning) return
                choreographer.postFrameCallback(this)

                val activeSettings = currentSettings
                val targetFps = activeSettings.targetFps
                if (targetFps > 0) {
                    val minFrameIntervalNs = 1_000_000_000L / targetFps
                    if (lastRenderedFrameNs != 0L && (frameTimeNanos - lastRenderedFrameNs) < minFrameIntervalNs) {
                        return
                    }
                }

                // Apply explicit user renderScale whenever settings.renderScale or surface layout changes
                if (applyRenderScaleIfNeeded()) {
                    dirtyFramesRemaining = 6
                }

                val activeScene = currentScene
                val activeShadingMode = currentShadingMode
                val cam = renderer.camera

                // Sync Filament camera from OrbitCamera only when camera or viewport actually changed
                val eye = cam.getEyePosition()
                val target = cam.target
                var camHash = eye.x.toBits()
                camHash = camHash * 31 + eye.y.toBits()
                camHash = camHash * 31 + eye.z.toBits()
                camHash = camHash * 31 + target.x.toBits()
                camHash = camHash * 31 + target.y.toBits()
                camHash = camHash * 31 + target.z.toBits()
                camHash = camHash * 31 + cam.fovDeg.toBits()
                camHash = camHash * 31 + cam.nearPlane.toBits()
                camHash = camHash * 31 + cam.farPlane.toBits()
                camHash = camHash * 31 + surfaceWidth
                camHash = camHash * 31 + surfaceHeight

                if (!hasLastCamSnapshot || camHash != lastCamHash) {
                    hasLastCamSnapshot = true
                    lastCamHash = camHash
                    dirtyFramesRemaining = 5
                    val aspect = surfaceWidth.toDouble() / max(surfaceHeight, 1).toDouble()
                    session.filamentCamera.lookAt(
                        eye.x.toDouble(), eye.y.toDouble(), eye.z.toDouble(),
                        target.x.toDouble(), target.y.toDouble(), target.z.toDouble(),
                        0.0, 1.0, 0.0
                    )
                    session.filamentCamera.setProjection(
                        cam.fovDeg.toDouble(),
                        if (aspect.isFinite() && aspect > 0.05) aspect else 1.0,
                        cam.nearPlane.toDouble(),
                        cam.farPlane.toDouble(),
                        Camera.Fov.VERTICAL
                    )
                }

                // Incrementally sync structure/live-buffers/transforms, lights/IBL, and post-processing
                val sceneMutated = session.syncSceneIfNeeded(activeScene, currentShowGrid)
                val lightsMutated = session.syncLightsAndEnvironmentIfNeeded(activeScene, activeShadingMode, activeSettings.shadowMapSize)
                val ppMutated = session.syncPostProcessIfNeeded(activeScene.postProcess, activeShadingMode, activeSettings)
                if (sceneMutated || lightsMutated || ppMutated || renderer.renderDirtyFlag) {
                    renderer.renderDirtyFlag = false
                    dirtyFramesRemaining = max(dirtyFramesRemaining, 5)
                }

                val continuousMode = activeSettings.taaEnabled ||
                    renderer.isAnimating ||
                    renderer.activeGizmoAxis >= 0 ||
                    renderer.sculptIsStrokeActive

                if (continuousMode || dirtyFramesRemaining > 0) {
                    lastRenderedFrameNs = frameTimeNanos
                    val sc = session.swapChain
                    if (uiHelper.isReadyToRender && sc != null) {
                        if (session.filamentRenderer.beginFrame(sc, frameTimeNanos)) {
                            session.filamentRenderer.render(session.view)
                            session.filamentRenderer.endFrame()
                            if (!continuousMode && dirtyFramesRemaining > 0) {
                                dirtyFramesRemaining--
                            }

                            frameCount++
                            val elapsedNs = frameTimeNanos - lastFpsTimestampNs
                            if (elapsedNs >= FILAMENT_FPS_INTERVAL_NS) {
                                val fps = ((frameCount * 1_000_000_000L) / elapsedNs)
                                    .toInt()
                                    .coerceAtLeast(1)
                                currentOnFpsUpdate(fps)
                                frameCount = 0
                                lastFpsTimestampNs = frameTimeNanos
                            }
                        }
                    }
                } else {
                    // Reset FPS timer while completely idle so next burst reports true active FPS
                    lastFpsTimestampNs = frameTimeNanos
                    frameCount = 0
                }

                // Only recompute overlayHash and increment overlayFrameTick when visual overlay state changed
                val selId = currentSelectedNodeId
                val shadingOrd = activeShadingMode.ordinal
                val interactionOrd = currentInteractionMode.ordinal
                val gizmoOrd = currentGizmoTool.ordinal
                val activeAxis = renderer.activeGizmoAxis
                val structSig = session.lastStructureSignature
                val transSig = session.lastTransformSignature
                val outlineColorHex = activeSettings.outlineColorHex
                val outlineThickness = activeSettings.outlineThickness
                val scCursor = renderer.sculptCursor
                var sculptOverlaySig = renderer.sculptRadius.toBits()
                sculptOverlaySig = sculptOverlaySig * 31 + renderer.sculptStrength.toBits()
                sculptOverlaySig = sculptOverlaySig * 31 + renderer.sculptBrush.ordinal
                sculptOverlaySig = sculptOverlaySig * 31 + (if (renderer.sculptInvert) 1 else 0)
                sculptOverlaySig = sculptOverlaySig * 31 + (if (renderer.sculptSymX) 2 else 0)
                sculptOverlaySig = sculptOverlaySig * 31 + (if (renderer.sculptSymY) 4 else 0)
                sculptOverlaySig = sculptOverlaySig * 31 + (if (renderer.sculptSymZ) 8 else 0)
                sculptOverlaySig = sculptOverlaySig * 31 + renderer.sculptRadialSymmetry
                if (scCursor != null) {
                    sculptOverlaySig = sculptOverlaySig * 31 + scCursor.worldPos.x.toBits()
                    sculptOverlaySig = sculptOverlaySig * 31 + scCursor.worldPos.y.toBits()
                    sculptOverlaySig = sculptOverlaySig * 31 + scCursor.worldPos.z.toBits()
                    sculptOverlaySig = sculptOverlaySig * 31 + scCursor.worldNormal.x.toBits()
                    sculptOverlaySig = sculptOverlaySig * 31 + scCursor.worldNormal.y.toBits()
                    sculptOverlaySig = sculptOverlaySig * 31 + scCursor.worldNormal.z.toBits()
                }

                val overlayChanged = !hasLastOverlaySnapshot ||
                    eye.x != lastEyeX ||
                    eye.y != lastEyeY ||
                    eye.z != lastEyeZ ||
                    target.x != lastTargetX ||
                    target.y != lastTargetY ||
                    target.z != lastTargetZ ||
                    cam.fovDeg != lastFovDeg ||
                    selId != lastSelectedId ||
                    shadingOrd != lastShadingOrd ||
                    interactionOrd != lastInteractionOrd ||
                    gizmoOrd != lastGizmoOrd ||
                    activeAxis != lastActiveGizmoAxis ||
                    structSig != lastStructSig ||
                    transSig != lastTransSig ||
                    outlineColorHex != lastOutlineColorHex ||
                    outlineThickness != lastOutlineThickness ||
                    sculptOverlaySig != lastSculptOverlaySig

                if (overlayChanged) {
                    hasLastOverlaySnapshot = true
                    lastEyeX = eye.x
                    lastEyeY = eye.y
                    lastEyeZ = eye.z
                    lastTargetX = target.x
                    lastTargetY = target.y
                    lastTargetZ = target.z
                    lastFovDeg = cam.fovDeg
                    lastSelectedId = selId
                    lastShadingOrd = shadingOrd
                    lastInteractionOrd = interactionOrd
                    lastGizmoOrd = gizmoOrd
                    lastActiveGizmoAxis = activeAxis
                    lastStructSig = structSig
                    lastTransSig = transSig
                    lastOutlineColorHex = outlineColorHex
                    lastOutlineThickness = outlineThickness
                    lastSculptOverlaySig = sculptOverlaySig

                    var overlayHash = eye.x.toBits()
                    overlayHash = overlayHash * 31 + eye.y.toBits()
                    overlayHash = overlayHash * 31 + eye.z.toBits()
                    overlayHash = overlayHash * 31 + target.x.toBits()
                    overlayHash = overlayHash * 31 + target.y.toBits()
                    overlayHash = overlayHash * 31 + target.z.toBits()
                    overlayHash = overlayHash * 31 + cam.fovDeg.toBits()
                    overlayHash = overlayHash * 31 + (selId?.hashCode() ?: 0)
                    overlayHash = overlayHash * 31 + shadingOrd
                    overlayHash = overlayHash * 31 + interactionOrd
                    overlayHash = overlayHash * 31 + gizmoOrd
                    overlayHash = overlayHash * 31 + activeAxis
                    overlayHash = overlayHash * 31 + structSig
                    overlayHash = overlayHash * 31 + transSig
                    overlayHash = overlayHash * 31 + outlineColorHex.hashCode()
                    overlayHash = overlayHash * 31 + outlineThickness.toBits()
                    overlayHash = overlayHash * 31 + sculptOverlaySig

                    if (overlayHash != lastOverlayStateHash) {
                        lastOverlayStateHash = overlayHash
                        overlayFrameTick++
                    }
                }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (!isRunning) {
                        isRunning = true
                        dirtyFramesRemaining = 6
                        frameCount = 0
                        lastFpsTimestampNs = System.nanoTime()
                        lastRenderedFrameNs = 0L
                        choreographer.postFrameCallback(frameCallback)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isRunning = false
                    choreographer.removeFrameCallback(frameCallback)
                }
                else -> Unit
            }
        }

        lifecycleOwner.lifecycle.addObserver(observer)
        choreographer.postFrameCallback(frameCallback)

        onDispose {
            isRunning = false
            renderer.filamentCaptureHandler = null
            choreographer.removeFrameCallback(frameCallback)
            lifecycleOwner.lifecycle.removeObserver(observer)
            surfaceView.removeOnLayoutChangeListener(layoutListener)
            runCatching { uiHelper.detach() }
            runCatching { displayHelper.detach() }
            session.destroy()
        }
    }

    Box(modifier = modifier.clipToBounds()) {
        AndroidView(
            factory = { surfaceView },
            modifier = Modifier.fillMaxSize()
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            @Suppress("UNUSED_VARIABLE")
            val tick = overlayFrameTick
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            val aspect = w / h
            val viewMat = renderer.camera.getViewMatrix()
            val projMat = renderer.camera.getProjectionMatrix(aspect)
            val vp = projMat * viewMat
            val eye = renderer.camera.getEyePosition()

            // 1. Batched Wireframe / X-Ray Projected Mesh Edges Overlay
            if (currentShadingMode == ShadingMode.WIREFRAME || currentShadingMode == ShadingMode.XRAY) {
                drawMeshEdgesOverlay(
                    scene = currentScene,
                    vp = vp,
                    width = w,
                    height = h,
                    isXray = (currentShadingMode == ShadingMode.XRAY),
                    outlineColor = Color(currentSettings.outlineColorHex),
                    edgePath = edgePath,
                    scratch = edgeScratch
                )
            }

            // 2. Crisp Batched Selection Outline
            val selId = currentSelectedNodeId
            if (selId != null) {
                val selNode = currentScene.findNode(selId)
                if (selNode != null && selNode.visible) {
                    val outlineColor = Color(currentSettings.outlineColorHex)
                    val strokePx = (2.4f * currentSettings.outlineThickness).coerceIn(1.2f, 6.0f)
                    val cache = currentSelectedOutlineCache?.takeIf { it.mesh === selNode.mesh }
                    drawSelectedOutlineOverlay(
                        scene = currentScene,
                        node = selNode,
                        outlineCache = cache,
                        vp = vp,
                        eye = eye,
                        width = w,
                        height = h,
                        outlineColor = outlineColor,
                        strokeWidth = strokePx,
                        outlinePath = outlinePath
                    )
                }
            }

            // 3. 3D Light Icons for all visible light nodes
            drawLightIconsOverlay(
                scene = currentScene,
                selectedNodeId = selId,
                vp = vp,
                width = w,
                height = h,
                outlineColor = Color(currentSettings.outlineColorHex)
            )

            // 4. Interactive 3D Move / Rotate / Scale Gizmo
            if (selId != null &&
                currentGizmoTool != GizmoTool.SELECT &&
                currentInteractionMode != InteractionMode.SCULPT
            ) {
                val selNode = currentScene.findNode(selId)
                if (selNode != null && selNode.visible) {
                    drawTransformGizmoOverlay(
                        scene = currentScene,
                        node = selNode,
                        tool = currentGizmoTool,
                        activeAxis = renderer.activeGizmoAxis,
                        renderer = renderer,
                        vp = vp,
                        width = w,
                        height = h,
                        arrowheadPath = arrowheadPath,
                        ringPath = gizmoPath
                    )
                }
            }

            // 5. 3D Surface-Aligned Sculpt Brush Cursor + Symmetry Ghost Rings & Mask Preview
            if (currentInteractionMode == InteractionMode.SCULPT && selId != null) {
                val selNode = currentScene.findNode(selId)
                if (selNode != null && selNode.visible && selNode.mesh != null) {
                    drawSculptCursorOverlay(
                        scene = currentScene,
                        node = selNode,
                        renderer = renderer,
                        vp = vp,
                        width = w,
                        height = h,
                        cursorPath = cursorPath
                    )
                }
            }
        }
    }
}

/**
 * Encapsulates Filament 1.69.5 engine resources, in-memory GLB structure rebuilding,
 * zero-rebuild TransformManager updates, procedural cubemap IBL/Skybox synchronization,
 * and mobile-optimized PostProcessSettings + ShadingMode application.
 */
private class FilamentSession private constructor(
    val appContext: Context,
    val engine: Engine,
    val filamentRenderer: Renderer,
    val filamentScene: Scene,
    val view: View,
    val cameraEntity: Int,
    val filamentCamera: Camera,
    val materialProvider: UbershaderProvider,
    val assetLoader: AssetLoader,
    val resourceLoader: ResourceLoader
) {
    private class LiveMeshOverride(
        val vertexBuffer: VertexBuffer,
        val indexBuffer: IndexBuffer,
        val posBufs: Array<ByteBuffer>,
        val tanBufs: Array<ByteBuffer>,
        val uvBuf: ByteBuffer,
        val idxBuf: ByteBuffer,
        val vertexCount: Int,
        val indexCount: Int,
        var bufToggle: Int = 0,
        var lastRevision: Int = -1
    )

    var swapChain: SwapChain? = null
    private var currentAsset: FilamentAsset? = null
    private val nodeEntityMap = HashMap<String, Int>()
    private val liveMeshOverrides = HashMap<String, LiveMeshOverride>()
    private var lastLoadedNodesById = HashMap<String, SceneNode>()
    private val activeLightEntities = ArrayList<Int>()
    private var currentIndirectLight: IndirectLight? = null
    private var currentSkybox: Skybox? = null
    private val envCubemapCache = HashMap<EnvironmentPreset, Texture>()
    private var currentColorGrading: ColorGrading? = null

    var lastStructureSignature: Int = 0
        private set
    var lastTransformSignature: Int = 0
        private set
    private var lastTopologySignature: Int = 0
    private var lastCheckedScene: StudioScene? = null
    private var lastCheckedShowGrid: Boolean = true
    private var lastLightScene: StudioScene? = null
    private var lastLightShadingMode: ShadingMode? = null
    private var lastShadowMapSize: Int = -1
    private var lastLightEnvSignature: Int = 0
    private var lastPostProcessRef: PostProcessSettings? = null
    private var lastPostProcessSnapshot: PostProcessSettings? = null
    private var lastPostProcessShadingMode: ShadingMode? = null
    private var lastPostProcessStudioSettings: StudioSettings? = null
    private var destroyed = false

    private fun clearLiveMeshOverrides() {
        for (ov in liveMeshOverrides.values) {
            runCatching { engine.destroyVertexBuffer(ov.vertexBuffer) }
            runCatching { engine.destroyIndexBuffer(ov.indexBuffer) }
        }
        liveMeshOverrides.clear()
    }

    private fun packPositionsAndTangents(
        mesh: MeshData,
        posBuf: ByteBuffer,
        tanBuf: ByteBuffer
    ) {
        posBuf.clear()
        val pf = posBuf.asFloatBuffer()
        pf.put(mesh.vertices, 0, mesh.vertexCount * 3)
        posBuf.position(0)
        posBuf.limit(mesh.vertexCount * 12)

        tanBuf.clear()
        val tf = tanBuf.asFloatBuffer()
        val normals = mesh.normals
        val vCount = mesh.vertexCount
        for (v in 0 until vCount) {
            val o = v * 3
            var nx = if (o + 2 < normals.size) normals[o] else 0f
            var ny = if (o + 2 < normals.size) normals[o + 1] else 1f
            var nz = if (o + 2 < normals.size) normals[o + 2] else 0f
            val nLenSq = nx * nx + ny * ny + nz * nz
            if (nLenSq > 1e-10f) {
                val inv = 1f / sqrt(nLenSq)
                nx *= inv; ny *= inv; nz *= inv
            } else {
                nx = 0f; ny = 1f; nz = 0f
            }
            // Orthonormal right-handed TBN basis -> unit quaternion (qx, qy, qz, qw)
            val upX = if (abs(ny) < 0.99f) 0f else 1f
            val upY = if (abs(ny) < 0.99f) 1f else 0f
            var tx = upY * nz
            var ty = -upX * nz
            var tz = upX * ny - upY * nx
            val tLenSq = tx * tx + ty * ty + tz * tz
            if (tLenSq > 1e-10f) {
                val inv = 1f / sqrt(tLenSq)
                tx *= inv; ty *= inv; tz *= inv
            } else {
                tx = 1f; ty = 0f; tz = 0f
            }
            val bx = ny * tz - nz * ty
            val by = nz * tx - nx * tz
            val bz = nx * ty - ny * tx

            // Shepperd's method for 3x3 rotation [T, B, N] -> quaternion
            val trace = tx + by + nz
            val qx: Float
            val qy: Float
            val qz: Float
            val qw: Float
            if (trace > 0f) {
                val s = sqrt(trace + 1f) * 2f
                qw = 0.25f * s
                qx = (bz - ny) / s
                qy = (nx - tz) / s
                qz = (ty - bx) / s
            } else if (tx > by && tx > nz) {
                val s = sqrt(max(1e-6f, 1f + tx - by - nz)) * 2f
                qw = (bz - ny) / s
                qx = 0.25f * s
                qy = (bx + ty) / s
                qz = (nx + tz) / s
            } else if (by > nz) {
                val s = sqrt(max(1e-6f, 1f + by - tx - nz)) * 2f
                qw = (nx - tz) / s
                qx = (bx + ty) / s
                qy = 0.25f * s
                qz = (ny + bz) / s
            } else {
                val s = sqrt(max(1e-6f, 1f + nz - tx - by)) * 2f
                qw = (ty - bx) / s
                qx = (nx + tz) / s
                qy = (ny + bz) / s
                qz = 0.25f * s
            }
            tf.put(qx).put(qy).put(qz).put(qw)
        }
        tanBuf.position(0)
        tanBuf.limit(vCount * 16)
    }

    private fun updateMeshInPlace(nodeId: String, entity: Int, mesh: MeshData): Boolean {
        val rm = engine.renderableManager
        if (!rm.hasComponent(entity)) return false
        val vCount = mesh.vertexCount
        val iCount = mesh.indices.size
        if (vCount <= 0 || iCount <= 0) return false

        var ov = liveMeshOverrides[nodeId]
        val isNew = ov == null || ov.vertexCount != vCount || ov.indexCount != iCount
        if (isNew) {
            if (ov != null) {
                runCatching { engine.destroyVertexBuffer(ov.vertexBuffer) }
                runCatching { engine.destroyIndexBuffer(ov.indexBuffer) }
                liveMeshOverrides.remove(nodeId)
            }
            val pos0 = ByteBuffer.allocateDirect(vCount * 12).order(ByteOrder.nativeOrder())
            val pos1 = ByteBuffer.allocateDirect(vCount * 12).order(ByteOrder.nativeOrder())
            val tan0 = ByteBuffer.allocateDirect(vCount * 16).order(ByteOrder.nativeOrder())
            val tan1 = ByteBuffer.allocateDirect(vCount * 16).order(ByteOrder.nativeOrder())
            val uvBuf = ByteBuffer.allocateDirect(vCount * 8).order(ByteOrder.nativeOrder())
            val uvFloat = uvBuf.asFloatBuffer()
            if (mesh.uvs.size >= vCount * 2) {
                uvFloat.put(mesh.uvs, 0, vCount * 2)
            } else {
                for (k in 0 until vCount * 2) uvFloat.put(0f)
            }
            uvBuf.position(0)
            val idxBuf = ByteBuffer.allocateDirect(iCount * 4).order(ByteOrder.nativeOrder())
            idxBuf.asIntBuffer().put(mesh.indices, 0, iCount)
            idxBuf.position(0)

            val vb = VertexBuffer.Builder()
                .vertexCount(vCount)
                .bufferCount(3)
                .attribute(VertexBuffer.VertexAttribute.POSITION, 0, VertexBuffer.AttributeType.FLOAT3)
                .attribute(VertexBuffer.VertexAttribute.TANGENTS, 1, VertexBuffer.AttributeType.FLOAT4)
                .attribute(VertexBuffer.VertexAttribute.UV0, 2, VertexBuffer.AttributeType.FLOAT2)
                .build(engine)
            val ib = IndexBuffer.Builder()
                .indexCount(iCount)
                .bufferType(IndexBuffer.Builder.IndexType.UINT)
                .build(engine)
            vb.setBufferAt(engine, 2, uvBuf)
            ib.setBuffer(engine, idxBuf)

            ov = LiveMeshOverride(
                vertexBuffer = vb,
                indexBuffer = ib,
                posBufs = arrayOf(pos0, pos1),
                tanBufs = arrayOf(tan0, tan1),
                uvBuf = uvBuf,
                idxBuf = idxBuf,
                vertexCount = vCount,
                indexCount = iCount
            )
            liveMeshOverrides[nodeId] = ov
        }

        val slot = ov!!.bufToggle
        ov.bufToggle = slot xor 1
        val posBuf = ov.posBufs[slot]
        val tanBuf = ov.tanBufs[slot]
        packPositionsAndTangents(mesh, posBuf, tanBuf)
        ov.vertexBuffer.setBufferAt(engine, 0, posBuf)
        ov.vertexBuffer.setBufferAt(engine, 1, tanBuf)
        ov.lastRevision = mesh.revision

        val ri = rm.getInstance(entity)
        if (isNew) {
            rm.setGeometryAt(ri, 0, RenderableManager.PrimitiveType.TRIANGLES, ov.vertexBuffer, ov.indexBuffer)
        }
        val aabb = mesh.cachedAABB
        val cx = (aabb.min.x + aabb.max.x) * 0.5f
        val cy = (aabb.min.y + aabb.max.y) * 0.5f
        val cz = (aabb.min.z + aabb.max.z) * 0.5f
        val hx = max((aabb.max.x - aabb.min.x) * 0.5f, 0.01f)
        val hy = max((aabb.max.y - aabb.min.y) * 0.5f, 0.01f)
        val hz = max((aabb.max.z - aabb.min.z) * 0.5f, 0.01f)
        rm.setAxisAlignedBoundingBox(ri, FilamentBox(cx, cy, cz, hx, hy, hz))
        return true
    }

    private fun tryUpdateMaterialScalars(entity: Int, mat: MaterialData): Boolean {
        val rm = engine.renderableManager
        if (!rm.hasComponent(entity)) return false
        val ri = rm.getInstance(entity)
        val mi = runCatching { rm.getMaterialInstanceAt(ri, 0) }.getOrNull() ?: return false
        val filamentMat = mi.material
        if (!filamentMat.hasParameter("baseColorFactor")) return false
        val r = mat.baseColor.getOrElse(0) { 0.8f }.coerceIn(0f, 1f)
        val g = mat.baseColor.getOrElse(1) { 0.8f }.coerceIn(0f, 1f)
        val b = mat.baseColor.getOrElse(2) { 0.8f }.coerceIn(0f, 1f)
        val a = (mat.baseColor.getOrElse(3) { 1f } * mat.opacity).coerceIn(0f, 1f)
        mi.setParameter("baseColorFactor", Colors.RgbaType.SRGB, r, g, b, a)
        if (filamentMat.hasParameter("metallicFactor") && mat.metallicTextureUri.isNullOrBlank()) {
            mi.setParameter("metallicFactor", mat.metallic.coerceIn(0f, 1f))
        }
        if (filamentMat.hasParameter("roughnessFactor") && mat.roughnessTextureUri.isNullOrBlank()) {
            mi.setParameter("roughnessFactor", mat.roughness.coerceIn(0f, 1f))
        }
        if (filamentMat.hasParameter("emissiveFactor")) {
            val er = (mat.emissiveColor.getOrElse(0) { 0f } * mat.emissiveStrength).coerceIn(0f, 1f)
            val eg = (mat.emissiveColor.getOrElse(1) { 0f } * mat.emissiveStrength).coerceIn(0f, 1f)
            val eb = (mat.emissiveColor.getOrElse(2) { 0f } * mat.emissiveStrength).coerceIn(0f, 1f)
            mi.setParameter("emissiveFactor", Colors.RgbType.SRGB, er, eg, eb)
        }
        rm.setCastShadows(ri, mat.castShadows)
        rm.setReceiveShadows(ri, mat.receiveShadows)
        return true
    }

    companion object {
        fun create(context: Context, renderEngine: RenderEngine): FilamentSession {
            val engine = when (renderEngine) {
                RenderEngine.FILAMENT_VULKAN -> {
                    runCatching { Engine.create(Engine.Backend.VULKAN) }
                        .getOrElse { err ->
                            Log.w(FILAMENT_TAG, "Vulkan backend unavailable, falling back to OpenGL ES", err)
                            Engine.create(Engine.Backend.OPENGL)
                        }
                }
                RenderEngine.FILAMENT_OPENGL -> Engine.create(Engine.Backend.OPENGL)
                RenderEngine.FILAMENT_AUTO -> {
                    runCatching { Engine.create(Engine.Backend.VULKAN) }
                        .getOrElse { err ->
                            Log.i(FILAMENT_TAG, "Vulkan unavailable (${err.message}); using OpenGL ES backend")
                            Engine.create(Engine.Backend.OPENGL)
                        }
                }
            }

            val filamentRenderer = engine.createRenderer()
            val filamentScene = engine.createScene()
            val view = engine.createView()
            val cameraEntity = EntityManager.get().create()
            val filamentCamera = engine.createCamera(cameraEntity)

            view.scene = filamentScene
            view.camera = filamentCamera

            // Disable automatic dynamic resolution downgrade; use explicit settings.renderScale instead
            view.dynamicResolutionOptions = view.dynamicResolutionOptions.apply {
                enabled = false
            }
            view.renderQuality = view.renderQuality.apply {
                hdrColorBuffer = View.QualityLevel.MEDIUM
            }
            view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
                enabled = false
            }

            val materialProvider = UbershaderProvider(engine)
            val assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
            val resourceLoader = ResourceLoader(engine)

            return FilamentSession(
                appContext = context.applicationContext,
                engine = engine,
                filamentRenderer = filamentRenderer,
                filamentScene = filamentScene,
                view = view,
                cameraEntity = cameraEntity,
                filamentCamera = filamentCamera,
                materialProvider = materialProvider,
                assetLoader = assetLoader,
                resourceLoader = resourceLoader
            )
        }
    }

    fun syncSceneIfNeeded(scene: StudioScene, showGrid: Boolean): Boolean {
        if (destroyed) return false
        if (scene === lastCheckedScene && showGrid == lastCheckedShowGrid && currentAsset != null) return false
        lastCheckedScene = scene
        lastCheckedShowGrid = showGrid

        val topoSig = computeTopologySignature(scene, showGrid)
        val structSig = computeStructureSignature(scene, showGrid)

        if (topoSig != lastTopologySignature || currentAsset == null) {
            lastTopologySignature = topoSig
            lastStructureSignature = structSig
            lastTransformSignature = computeTransformSignature(scene)

            var rebuilt = false
            runCatching {
                val glbBytes = ModelExchange.exportGlbToBytes(
                    scene = scene,
                    useNodeIdsAsNames = true,
                    includeStudioGrid = showGrid,
                    context = appContext
                )
                if (glbBytes.isEmpty()) return false

                clearLiveMeshOverrides()
                nodeEntityMap.clear()
                currentAsset?.let { oldAsset ->
                    filamentScene.removeEntities(oldAsset.entities)
                    assetLoader.destroyAsset(oldAsset)
                    currentAsset = null
                }

                val asset = assetLoader.createAsset(ByteBuffer.wrap(glbBytes))
                if (asset != null) {
                    resourceLoader.loadResources(asset)
                    asset.releaseSourceData()
                    val gridEntity = asset.getFirstEntityByName("__ROMODEL_FLOOR_GRID__")
                    val rm = engine.renderableManager
                    val nextMap = HashMap<String, SceneNode>(scene.nodes.size * 2)
                    val nodeByEntity = HashMap<Int, SceneNode>()
                    for (n in scene.nodes) {
                        val ent = asset.getFirstEntityByName(n.id)
                        if (ent != 0) {
                            nodeEntityMap[n.id] = ent
                            nodeByEntity[ent] = n
                        }
                        nextMap[n.id] = n
                    }
                    lastLoadedNodesById = nextMap
                    for (ent in asset.entities) {
                        if (rm.hasComponent(ent)) {
                            val ri = rm.getInstance(ent)
                            val isGrid = (ent == gridEntity)
                            val nodeMat = nodeByEntity[ent]?.material
                            rm.setCastShadows(ri, !isGrid && (nodeMat?.castShadows ?: true))
                            rm.setReceiveShadows(ri, !isGrid && (nodeMat?.receiveShadows ?: true))
                        }
                    }
                    filamentScene.addEntities(asset.entities)
                    currentAsset = asset
                    rebuilt = true
                }
            }.onFailure { err ->
                Log.w(FILAMENT_TAG, "Skipped malformed mesh during GLB sync: ${err.message}")
            }
            return rebuilt
        }

        var mutated = false

        // Fast path: live in-place VertexBuffer/MaterialInstance updates without GLB rebuild!
        if (structSig != lastStructureSignature) {
            lastStructureSignature = structSig
            val updatedNodesById = HashMap<String, SceneNode>(scene.nodes.size * 2)
            for (node in scene.nodes) {
                updatedNodesById[node.id] = node
                if (!node.visible || node.type != NodeType.MESH) continue
                val prev = lastLoadedNodesById[node.id] ?: continue
                val entity = nodeEntityMap[node.id] ?: continue

                val mesh = node.mesh
                val prevMesh = prev.mesh
                if (mesh != null && prevMesh != null &&
                    (mesh.revision != prevMesh.revision || mesh.vertices !== prevMesh.vertices || mesh.normals !== prevMesh.normals)
                ) {
                    if (updateMeshInPlace(node.id, entity, mesh)) {
                        mutated = true
                    }
                }
                if (node.material != prev.material) {
                    if (tryUpdateMaterialScalars(entity, node.material)) {
                        mutated = true
                    }
                }
            }
            lastLoadedNodesById = updatedNodesById
        }

        val transSig = computeTransformSignature(scene)
        if (transSig != lastTransformSignature) {
            lastTransformSignature = transSig
            val tm = engine.transformManager
            tm.openLocalTransformTransaction()
            try {
                for (node in scene.nodes) {
                    if (!node.visible) continue
                    val entity = nodeEntityMap[node.id] ?: continue
                    if (tm.hasComponent(entity)) {
                        val ti = tm.getInstance(entity)
                        tm.setTransform(ti, node.transform.toMatrix().m)
                    }
                }
            } finally {
                tm.commitLocalTransformTransaction()
            }
            mutated = true
        }
        return mutated
    }

    fun syncLightsAndEnvironmentIfNeeded(scene: StudioScene, shadingMode: ShadingMode, shadowMapSize: Int): Boolean {
        if (destroyed) return false
        val clampedShadowMapSize = shadowMapSize.coerceIn(512, 4096)
        if (scene === lastLightScene &&
            shadingMode == lastLightShadingMode &&
            clampedShadowMapSize == lastShadowMapSize &&
            currentIndirectLight != null &&
            currentSkybox != null
        ) return false
        lastLightScene = scene
        lastLightShadingMode = shadingMode
        lastShadowMapSize = clampedShadowMapSize

        val sig = computeLightEnvSignature(scene, shadingMode, clampedShadowMapSize)
        if (sig == lastLightEnvSignature && currentIndirectLight != null && currentSkybox != null) return false
        lastLightEnvSignature = sig

        runCatching {
            // Destroy previous light entities cleanly
            for (entity in activeLightEntities) {
                filamentScene.removeEntity(entity)
                engine.destroyEntity(entity)
                EntityManager.get().destroy(entity)
            }
            activeLightEntities.clear()

            fun buildShadowOptions(
                bias: Float = 0.0008f,
                nBias: Float = 0.55f,
                farHint: Float = 26f,
                cascades: Int = 4
            ): LightManager.ShadowOptions = LightManager.ShadowOptions().apply {
                mapSize = clampedShadowMapSize
                constantBias = bias.coerceIn(0.0001f, 0.05f)
                normalBias = nBias.coerceIn(0.0f, 3.0f)
                shadowNearHint = 0.25f
                shadowFarHint = farHint.coerceIn(6f, 120f)
                shadowCascades = cascades.coerceIn(1, 4)
                stable = true
                lispsm = true
                screenSpaceContactShadows = false
            }
            val defaultShadowOpts = buildShadowOptions()

            val isMatCap = shadingMode == ShadingMode.MATCAP
            val isSolid = shadingMode == ShadingMode.SOLID

            if (isMatCap) {
                // Studio key light for warm clay MatCap look
                val keyEntity = EntityManager.get().create()
                LightManager.Builder(LightManager.Type.DIRECTIONAL)
                    .color(1.0f, 0.94f, 0.86f)
                    .intensity(95_000f)
                    .direction(-0.42f, -0.78f, -0.46f)
                    .castShadows(true)
                    .shadowOptions(defaultShadowOpts)
                    .build(engine, keyEntity)
                filamentScene.addEntity(keyEntity)
                activeLightEntities.add(keyEntity)
            }

            val visibleLights = if (isMatCap) emptyList() else {
                scene.nodes.filter { it.visible && it.type == NodeType.LIGHT && it.light != null }
            }
            var directLightCount = if (isMatCap) 1 else 0
            var hemiR = 0f
            var hemiG = 0f
            var hemiB = 0f
            var hemiWeight = 0f

            for (node in visibleLights) {
                val light = node.light ?: continue
                val r = light.color.getOrElse(0) { 1.0f }.coerceIn(0f, 1f)
                val g = light.color.getOrElse(1) { 0.98f }.coerceIn(0f, 1f)
                val b = light.color.getOrElse(2) { 0.94f }.coerceIn(0f, 1f)

                if (light.kind == LightKind.HEMISPHERE) {
                    hemiR += r * light.intensity
                    hemiG += g * light.intensity
                    hemiB += b * light.intensity
                    hemiWeight += light.intensity
                    continue
                }

                val world = scene.getWorldMatrix(node.id)
                val pos = Vec3(world.m[12], world.m[13], world.m[14])
                val rawDir = world.transformDir(Vec3(0f, 0f, -1f))
                val dir = when {
                    light.kind == LightKind.DIRECTIONAL &&
                        abs(node.transform.rotationDeg.x) < 0.01f &&
                        abs(node.transform.rotationDeg.y) < 0.01f &&
                        abs(node.transform.rotationDeg.z) < 0.01f &&
                        pos.lengthSquared() > 1e-4f -> (Vec3.ZERO - pos).normalized()
                    rawDir.lengthSquared() > 1e-5f -> rawDir.normalized()
                    else -> Vec3(-0.45f, -0.82f, -0.36f).normalized()
                }

                val entity = EntityManager.get().create()
                when (light.kind) {
                    LightKind.DIRECTIONAL -> {
                        LightManager.Builder(LightManager.Type.DIRECTIONAL)
                            .color(r, g, b)
                            .intensity(light.intensity.coerceAtLeast(0.05f) * 65_000f)
                            .direction(dir.x, dir.y, dir.z)
                            .castShadows(light.castShadows)
                            .shadowOptions(buildShadowOptions(light.shadowBias, light.shadowNormalBias, light.shadowFar, 4))
                            .build(engine, entity)
                    }
                    LightKind.POINT -> {
                        LightManager.Builder(LightManager.Type.POINT)
                            .color(r, g, b)
                            .intensity(light.intensity.coerceAtLeast(0.05f) * 18_000f)
                            .position(pos.x, pos.y, pos.z)
                            .falloff(light.range.coerceAtLeast(1.0f))
                            .build(engine, entity)
                    }
                    LightKind.SPOT -> {
                        val innerRad = light.spotInnerAngleDeg.coerceIn(1f, 85f) * FILAMENT_DEG_TO_RAD
                        val outerRad = max(light.spotOuterAngleDeg, light.spotInnerAngleDeg + 1f)
                            .coerceIn(2f, 89f) * FILAMENT_DEG_TO_RAD
                        LightManager.Builder(LightManager.Type.SPOT)
                            .color(r, g, b)
                            .intensity(light.intensity.coerceAtLeast(0.05f) * 28_000f)
                            .position(pos.x, pos.y, pos.z)
                            .direction(dir.x, dir.y, dir.z)
                            .falloff(light.range.coerceAtLeast(1.0f))
                            .spotLightCone(innerRad, outerRad)
                            .castShadows(light.castShadows)
                            .shadowOptions(buildShadowOptions(light.shadowBias, light.shadowNormalBias, light.range.coerceIn(6f, 120f), 1))
                            .build(engine, entity)
                    }
                    LightKind.AREA -> {
                        LightManager.Builder(LightManager.Type.FOCUSED_SPOT)
                            .color(r, g, b)
                            .intensity(light.intensity.coerceAtLeast(0.05f) * 32_000f)
                            .position(pos.x, pos.y, pos.z)
                            .direction(dir.x, dir.y, dir.z)
                            .falloff(light.range.coerceAtLeast(1.5f))
                            .spotLightCone(0.42f, 1.15f)
                            .castShadows(light.castShadows)
                            .shadowOptions(buildShadowOptions(light.shadowBias, light.shadowNormalBias, light.range.coerceIn(6f, 120f), 1))
                            .build(engine, entity)
                    }
                    LightKind.HEMISPHERE -> Unit
                }

                filamentScene.addEntity(entity)
                activeLightEntities.add(entity)
                directLightCount++
            }

            // Only spawn a fallback studio light if the scene has NO light nodes at all.
            // If the user explicitly disabled (unchecked) their lights in Hierarchy, respect that!
            val hasAnyLightNode = scene.nodes.any { it.type == NodeType.LIGHT }
            if (directLightCount == 0 && !hasAnyLightNode) {
                val fallbackEntity = EntityManager.get().create()
                LightManager.Builder(LightManager.Type.DIRECTIONAL)
                    .color(1.0f, 0.98f, 0.95f)
                    .intensity(85_000f)
                    .direction(-0.48f, -0.78f, -0.40f)
                    .castShadows(true)
                    .shadowOptions(defaultShadowOpts)
                    .build(engine, fallbackEntity)
                filamentScene.addEntity(fallbackEntity)
                activeLightEntities.add(fallbackEntity)
            }

            val effectivePreset = if (isSolid) EnvironmentPreset.STUDIO_NEUTRAL else scene.postProcess.environmentPreset
            val (skyRgb, groundRgb) = presetEnvironmentRgb(effectivePreset)
            val mixSkyR = if (hemiWeight > 0f) (skyRgb[0] * 0.5f + (hemiR / hemiWeight) * 0.5f) else skyRgb[0]
            val mixSkyG = if (hemiWeight > 0f) (skyRgb[1] * 0.5f + (hemiG / hemiWeight) * 0.5f) else skyRgb[1]
            val mixSkyB = if (hemiWeight > 0f) (skyRgb[2] * 0.5f + (hemiB / hemiWeight) * 0.5f) else skyRgb[2]

            val avgR = (mixSkyR + groundRgb[0]) * 0.5f
            val avgG = (mixSkyG + groundRgb[1]) * 0.5f
            val avgB = (mixSkyB + groundRgb[2]) * 0.5f
            val diffR = (mixSkyR - groundRgb[0]) * 0.35f
            val diffG = (mixSkyG - groundRgb[1]) * 0.35f
            val diffB = (mixSkyB - groundRgb[2]) * 0.35f

            val shBands = floatArrayOf(
                // Band 0 (DC ambient)
                avgR, avgG, avgB,
                // Band 1 (Y, Z, X linear directional)
                diffR, diffG, diffB,
                avgR * 0.14f, avgG * 0.14f, avgB * 0.16f,
                avgR * 0.10f, avgG * 0.10f, avgB * 0.12f,
                // Band 2 (5 quadratic harmonics for smooth studio fill)
                0.04f, 0.04f, 0.05f,
                0.03f, 0.03f, 0.04f,
                diffR * 0.25f, diffG * 0.25f, diffB * 0.25f,
                0.02f, 0.02f, 0.03f,
                0.03f, 0.03f, 0.03f
            )

            // Cached 64x64 RGBA8 Studio Cubemap per EnvironmentPreset for zero-reallocation preset switching
            val cubemap = envCubemapCache.getOrPut(effectivePreset) {
                buildStudioCubemapTexture(
                    engine = engine,
                    preset = effectivePreset,
                    skyRgb = floatArrayOf(mixSkyR, mixSkyG, mixSkyB),
                    groundRgb = groundRgb,
                    bgRgb = scene.backgroundColor
                )
            }

            val iblIntensity = if (isSolid) {
                42_000f
            } else {
                (28_000f * scene.postProcess.ambientIntensity.coerceAtLeast(0.05f)) +
                    (hemiWeight * 10_000f)
            }
            val newIbl = IndirectLight.Builder()
                .reflections(cubemap)
                .irradiance(3, shBands)
                .intensity(iblIntensity)
                .build(engine)
            filamentScene.indirectLight = newIbl
            currentIndirectLight?.let { old -> engine.destroyIndirectLight(old) }
            currentIndirectLight = newIbl

            val newSkybox = Skybox.Builder()
                .environment(cubemap)
                .intensity(if (isSolid) 35_000f else 22_000f)
                .build(engine)
            filamentScene.skybox = if (scene.postProcess.showSkybox) newSkybox else null
            currentSkybox?.let { old -> engine.destroySkybox(old) }
            currentSkybox = newSkybox
        }.onFailure { err ->
            Log.w(FILAMENT_TAG, "Failed updating Filament lights/IBL: ${err.message}")
        }
        return true
    }

    fun syncPostProcessIfNeeded(
        pp: PostProcessSettings,
        shadingMode: ShadingMode,
        settings: StudioSettings
    ): Boolean {
        if (destroyed) return false
        if (pp === lastPostProcessRef &&
            shadingMode == lastPostProcessShadingMode &&
            settings === lastPostProcessStudioSettings &&
            currentColorGrading != null
        ) return false

        val prevSettings = lastPostProcessStudioSettings
        if (pp == lastPostProcessSnapshot &&
            shadingMode == lastPostProcessShadingMode &&
            prevSettings != null &&
            settings.shadowType == prevSettings.shadowType &&
            settings.hdrQuality == prevSettings.hdrQuality &&
            settings.aoQuality == prevSettings.aoQuality &&
            settings.msaaSamples == prevSettings.msaaSamples &&
            settings.taaEnabled == prevSettings.taaEnabled &&
            settings.fxaaEnabled == prevSettings.fxaaEnabled &&
            settings.ditheringEnabled == prevSettings.ditheringEnabled &&
            settings.ssrEnabled == prevSettings.ssrEnabled &&
            settings.guardBandEnabled == prevSettings.guardBandEnabled &&
            settings.frustumCullingEnabled == prevSettings.frustumCullingEnabled &&
            currentColorGrading != null
        ) {
            lastPostProcessRef = pp
            lastPostProcessStudioSettings = settings
            return false
        }

        lastPostProcessRef = pp
        lastPostProcessSnapshot = pp.deepCopy()
        lastPostProcessShadingMode = shadingMode
        lastPostProcessStudioSettings = settings

        runCatching {
            val isSolid = shadingMode == ShadingMode.SOLID
            val isMatCap = shadingMode == ShadingMode.MATCAP
            view.isPostProcessingEnabled = if (isSolid || isMatCap) true else pp.enabled

            // Skybox visibility toggle
            filamentScene.skybox = if (pp.showSkybox) currentSkybox else null

            // Color Grading & Tone Mapping (all 7 Filament 1.69.5 tone mappers)
            val toneMapper: ToneMapper = when {
                isSolid || isMatCap -> ToneMapper.ACES()
                else -> when (pp.toneMapping) {
                    ToneMappingMode.ACES_FILMIC -> ToneMapper.ACES()
                    ToneMappingMode.AGX -> ToneMapper.Agx()
                    ToneMappingMode.FILMIC -> ToneMapper.Filmic()
                    ToneMappingMode.PBR_NEUTRAL -> ToneMapper.PBRNeutralToneMapper()
                    ToneMappingMode.GT7 -> ToneMapper.GT7ToneMapper()
                    ToneMappingMode.GENERIC -> ToneMapper.Generic()
                    ToneMappingMode.LINEAR -> ToneMapper.Linear()
                }
            }

            val gradingBuilder = ColorGrading.Builder()
                .toneMapper(toneMapper)
                .quality(pp.colorGradingQuality.toColorGradingQuality())
            when {
                isSolid -> {
                    gradingBuilder
                        .exposure(1.12f)
                        .contrast(1.0f)
                        .saturation(1.0f)
                        .vibrance(1.0f)
                        .whiteBalance(0f, 0f)
                        .nightAdaptation(0f)
                        .luminanceScaling(false)
                        .gamutMapping(false)
                }
                isMatCap -> {
                    // Warm clay tint
                    gradingBuilder
                        .exposure(1.08f)
                        .contrast(1.12f)
                        .saturation(0.45f)
                        .vibrance(1.0f)
                        .whiteBalance(0.22f, 0.04f)
                        .nightAdaptation(0f)
                        .luminanceScaling(false)
                        .gamutMapping(false)
                }
                else -> {
                    gradingBuilder
                        .exposure(pp.exposure)
                        .contrast(pp.contrast)
                        .saturation(pp.saturation)
                        .vibrance(pp.vibrance)
                        .whiteBalance(pp.temperature, pp.tint)
                        .nightAdaptation(pp.nightAdaptation)
                        .luminanceScaling(pp.luminanceScaling)
                        .gamutMapping(pp.gamutMapping)
                }
            }
            val newGrading = gradingBuilder.build(engine)
            view.colorGrading = newGrading
            currentColorGrading?.let { old -> engine.destroyColorGrading(old) }
            currentColorGrading = newGrading

            // Ambient Occlusion (SSAO / GTAO + SSCT) with anti-banding bias & bilateral filter
            view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply {
                enabled = pp.ssaoEnabled
                aoType = if (pp.aoType == FilamentAoType.GTAO) {
                    View.AmbientOcclusionOptions.AmbientOcclusionType.GTAO
                } else {
                    View.AmbientOcclusionOptions.AmbientOcclusionType.SAO
                }
                quality = pp.ssaoQuality.toFilamentQuality()
                lowPassFilter = pp.ssaoLowPassFilter.toFilamentQuality()
                upsampling = pp.ssaoUpsampling.toFilamentQuality()
                radius = pp.ssaoRadius
                intensity = pp.ssaoIntensity
                power = pp.ssaoPower
                bias = pp.ssaoBias // default 0.025f eliminates flat-face banding
                bilateralThreshold = pp.ssaoBilateralThreshold
                minHorizonAngleRad = pp.ssaoMinHorizonAngleRad
                resolution = pp.ssaoResolution
                bentNormals = pp.ssaoBentNormals
                ssctEnabled = pp.ssctEnabled
                ssctIntensity = pp.ssctIntensity
            }

            // Global Filament Shadows (PCF / VSM / DPCF / PCSS) — Properties panel always drives view directly
            view.setShadowingEnabled(pp.shadowingEnabled)
            view.setShadowType(pp.shadowType.toFilamentShadowType())
            view.softShadowOptions = view.softShadowOptions.apply {
                penumbraScale = pp.softShadowPenumbraScale
                penumbraRatioScale = pp.softShadowPenumbraRatioScale
            }
            view.vsmShadowOptions = view.vsmShadowOptions.apply {
                lightBleedReduction = pp.vsmLightBleedReduction
                anisotropy = pp.vsmAnisotropy
                mipmapping = pp.vsmMipmapping
                highPrecision = pp.vsmHighPrecision
            }

            // Bloom & Lens Flare
            view.bloomOptions = view.bloomOptions.apply {
                enabled = if (isSolid) false else pp.bloomEnabled
                strength = pp.bloomStrength
                threshold = pp.bloomThreshold
                highlight = pp.bloomHighlight
                levels = pp.bloomLevels.coerceIn(3, 11)
                resolution = pp.bloomResolution.coerceIn(64, 2048)
                quality = pp.bloomQuality.toFilamentQuality()
                blendMode = pp.bloomBlendMode.toFilamentBloomBlendMode()
                lensFlare = pp.bloomLensFlare
                starburst = pp.bloomStarburst
                chromaticAberration = pp.bloomChromaticAberration
                ghostCount = pp.bloomGhostCount.coerceIn(0, 8)
                haloRadius = pp.bloomHaloRadius
                haloThickness = pp.bloomHaloThickness
            }

            // Depth of Field (DOF)
            view.depthOfFieldOptions = view.depthOfFieldOptions.apply {
                enabled = if (isSolid || isMatCap) false else pp.dofEnabled
                cocScale = pp.dofCocScale
                maxApertureDiameter = pp.dofMaxApertureDiameter
                nativeResolution = pp.dofNativeResolution
            }

            // Screen-Space Reflections (SSR) & Refraction
            view.screenSpaceReflectionsOptions = view.screenSpaceReflectionsOptions.apply {
                enabled = if (isSolid) false else (pp.ssrEnabled || settings.ssrEnabled)
                thickness = pp.ssrThickness
                bias = pp.ssrBias
                maxDistance = pp.ssrMaxDistance
                stride = pp.ssrStride
            }
            view.setScreenSpaceRefractionEnabled(pp.screenSpaceRefraction)

            // Vignette
            view.vignetteOptions = view.vignetteOptions.apply {
                enabled = if (isSolid) false else pp.vignetteEnabled
                midPoint = pp.vignetteMidPoint
                roundness = pp.vignetteRoundness
                feather = pp.vignetteFeather
                color = floatArrayOf(0f, 0f, 0f, pp.vignetteStrength)
            }

            // Fog
            view.fogOptions = view.fogOptions.apply {
                enabled = pp.fogEnabled
                density = pp.fogDensity
                distance = pp.fogDistance
                cutOffDistance = if (pp.fogCutOffDistance >= 9000f) Float.POSITIVE_INFINITY else pp.fogCutOffDistance
                height = pp.fogHeight
                heightFalloff = pp.fogHeightFalloff
                maximumOpacity = pp.fogMaxOpacity
                fogColorFromIbl = pp.fogColorFromIbl
                inScatteringStart = pp.fogInScatteringStart
                inScatteringSize = pp.fogInScatteringSize
                color = pp.fogColor.copyOf(3)
            }

            // Anti-Aliasing, Dithering & Pipeline
            view.antiAliasing = if (pp.fxaaEnabled && settings.fxaaEnabled) {
                View.AntiAliasing.FXAA
            } else {
                View.AntiAliasing.NONE
            }
            view.multiSampleAntiAliasingOptions = view.multiSampleAntiAliasingOptions.apply {
                val samples = if (pp.msaaEnabled) pp.msaaSampleCount else settings.msaaSamples
                enabled = samples >= 2
                sampleCount = samples.coerceIn(2, 4)
                customResolve = pp.msaaCustomResolve
            }
            view.temporalAntiAliasingOptions = view.temporalAntiAliasingOptions.apply {
                enabled = pp.taaEnabled || settings.taaEnabled
                feedback = pp.taaFeedback
                sharpness = pp.taaSharpness
                preventFlickering = pp.taaPreventFlickering
                historyReprojection = pp.taaHistoryReprojection
            }
            view.dithering = if (pp.ditheringEnabled && settings.ditheringEnabled) {
                View.Dithering.TEMPORAL
            } else {
                View.Dithering.NONE
            }
            view.guardBandOptions = view.guardBandOptions.apply {
                enabled = pp.guardBandEnabled || settings.guardBandEnabled
            }
            view.isFrustumCullingEnabled = pp.frustumCullingEnabled && settings.frustumCullingEnabled
            view.renderQuality = view.renderQuality.apply {
                hdrColorBuffer = pp.hdrQuality.toFilamentQuality()
            }
        }.onFailure { err ->
            Log.w(FILAMENT_TAG, "Failed applying Filament PostProcessSettings: ${err.message}")
        }
        return true
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        runCatching {
            clearLiveMeshOverrides()
            nodeEntityMap.clear()
            currentAsset?.let { asset ->
                filamentScene.removeEntities(asset.entities)
                assetLoader.destroyAsset(asset)
                currentAsset = null
            }
            for (entity in activeLightEntities) {
                filamentScene.removeEntity(entity)
                engine.destroyEntity(entity)
                EntityManager.get().destroy(entity)
            }
            activeLightEntities.clear()

            currentIndirectLight?.let { engine.destroyIndirectLight(it) }
            currentIndirectLight = null
            currentSkybox?.let { engine.destroySkybox(it) }
            currentSkybox = null
            for (tex in envCubemapCache.values) {
                engine.destroyTexture(tex)
            }
            envCubemapCache.clear()
            currentColorGrading?.let { engine.destroyColorGrading(it) }
            currentColorGrading = null

            resourceLoader.destroy()
            assetLoader.destroy()
            materialProvider.destroyMaterials()
            materialProvider.destroy()

            engine.destroyView(view)
            engine.destroyScene(filamentScene)
            engine.destroyCameraComponent(cameraEntity)
            EntityManager.get().destroy(cameraEntity)
            engine.destroyRenderer(filamentRenderer)
            swapChain?.let { engine.destroySwapChain(it) }
            swapChain = null
            engine.destroy()
        }
    }

    private fun buildStudioCubemapTexture(
        engine: Engine,
        preset: EnvironmentPreset,
        skyRgb: FloatArray,
        groundRgb: FloatArray,
        bgRgb: FloatArray
    ): Texture {
        val tex = Texture.Builder()
            .width(CUBEMAP_SIZE)
            .height(CUBEMAP_SIZE)
            .levels(CUBEMAP_LEVELS)
            .sampler(Texture.Sampler.SAMPLER_CUBEMAP)
            .format(Texture.InternalFormat.RGBA8)
            .usage(Texture.Usage.SAMPLEABLE or Texture.Usage.GEN_MIPMAPPABLE)
            .build(engine)

        val faceBytes = CUBEMAP_SIZE * CUBEMAP_SIZE * 4
        val buf = ByteBuffer.allocateDirect(faceBytes * 6)
        val faceOffsets = IntArray(6) { it * faceBytes }

        val horizonR = bgRgb.getOrElse(0) { 0.14f }.coerceIn(0f, 1f) * 0.65f + skyRgb[0] * 0.35f
        val horizonG = bgRgb.getOrElse(1) { 0.16f }.coerceIn(0f, 1f) * 0.65f + skyRgb[1] * 0.35f
        val horizonB = bgRgb.getOrElse(2) { 0.20f }.coerceIn(0f, 1f) * 0.65f + skyRgb[2] * 0.35f

        val keyDir = Vec3(0.45f, 0.78f, 0.43f).normalized()
        val rimDir = Vec3(-0.60f, 0.45f, -0.66f).normalized()
        val (keyTint, rimTint) = when (preset) {
            EnvironmentPreset.SUNSET_WARM -> floatArrayOf(1.0f, 0.72f, 0.45f) to floatArrayOf(0.55f, 0.62f, 0.95f)
            EnvironmentPreset.CYBERPUNK_NEON -> floatArrayOf(0.25f, 0.90f, 1.0f) to floatArrayOf(0.95f, 0.25f, 0.85f)
            EnvironmentPreset.NIGHT_MOON -> floatArrayOf(0.68f, 0.78f, 1.0f) to floatArrayOf(0.25f, 0.35f, 0.60f)
            EnvironmentPreset.OVERCAST_SOFT -> floatArrayOf(0.95f, 0.97f, 1.0f) to floatArrayOf(0.75f, 0.78f, 0.85f)
            EnvironmentPreset.STUDIO_NEUTRAL -> floatArrayOf(1.0f, 0.98f, 0.95f) to floatArrayOf(0.72f, 0.82f, 1.0f)
        }

        for (face in 0 until 6) {
            for (py in 0 until CUBEMAP_SIZE) {
                val v = 2.0f * ((py + 0.5f) / CUBEMAP_SIZE) - 1.0f
                for (px in 0 until CUBEMAP_SIZE) {
                    val u = 2.0f * ((px + 0.5f) / CUBEMAP_SIZE) - 1.0f
                    val (dx, dy, dz) = cubemapDirection(face, u, v)
                    val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
                    val nx = dx / len
                    val ny = dy / len
                    val nz = dz / len

                    var r: Float
                    var g: Float
                    var b: Float
                    if (ny >= 0f) {
                        val t = ny.pow(0.65f)
                        r = horizonR + (skyRgb[0] - horizonR) * t
                        g = horizonG + (skyRgb[1] - horizonG) * t
                        b = horizonB + (skyRgb[2] - horizonB) * t
                    } else {
                        val t = (-ny).pow(0.70f)
                        r = horizonR + (groundRgb[0] - horizonR) * t
                        g = horizonG + (groundRgb[1] - horizonG) * t
                        b = horizonB + (groundRgb[2] - horizonB) * t
                    }

                    // Crisp overhead & key/rim studio softboxes for specular reflections
                    val keyDot = max(0f, nx * keyDir.x + ny * keyDir.y + nz * keyDir.z)
                    val keyPanel = keyDot.pow(18f) * 0.95f + keyDot.pow(4f) * 0.18f
                    val rimDot = max(0f, nx * rimDir.x + ny * rimDir.y + nz * rimDir.z)
                    val rimPanel = rimDot.pow(14f) * 0.65f

                    r = (r + keyTint[0] * keyPanel + rimTint[0] * rimPanel).coerceIn(0f, 1f)
                    g = (g + keyTint[1] * keyPanel + rimTint[1] * rimPanel).coerceIn(0f, 1f)
                    b = (b + keyTint[2] * keyPanel + rimTint[2] * rimPanel).coerceIn(0f, 1f)

                    buf.put((r * 255f).toInt().coerceIn(0, 255).toByte())
                    buf.put((g * 255f).toInt().coerceIn(0, 255).toByte())
                    buf.put((b * 255f).toInt().coerceIn(0, 255).toByte())
                    buf.put(255.toByte())
                }
            }
        }
        buf.flip()

        val pbd = Texture.PixelBufferDescriptor(buf, Texture.Format.RGBA, Texture.Type.UBYTE)
        tex.setImage(engine, 0, pbd, faceOffsets)
        tex.generateMipmaps(engine)
        return tex
    }

    private fun cubemapDirection(face: Int, u: Float, v: Float): Triple<Float, Float, Float> = when (face) {
        0 -> Triple(1f, -v, -u)   // +X
        1 -> Triple(-1f, -v, u)   // -X
        2 -> Triple(u, 1f, v)     // +Y
        3 -> Triple(u, -1f, -v)   // -Y
        4 -> Triple(u, -v, 1f)    // +Z
        else -> Triple(-u, -v, -1f) // -Z
    }

    /**
     * Topology + shader-variant signature: changes only when nodes, visibility, parent hierarchy,
     * mesh vertex/index counts, or material shader/texture flags change (requiring GLB reload).
     */
    private fun computeTopologySignature(scene: StudioScene, showGrid: Boolean): Int {
        var h = if (showGrid) 1009 else 37
        h = h * 31 + scene.nodes.size
        for (node in scene.nodes) {
            if (!node.visible) continue
            h = h * 31 + node.id.hashCode()
            h = h * 31 + node.type.ordinal
            h = h * 31 + (node.parentId?.hashCode() ?: 0)
            if (node.type == NodeType.MESH) {
                val m = node.material
                h = h * 31 + m.alphaMode.ordinal
                h = h * 31 + m.alphaCutoff.toBits()
                h = h * 31 + (if (m.doubleSided) 1 else 0)
                h = h * 31 + (if (m.unshaded) 2 else 0)
                h = h * 31 + m.normalScale.toBits()
                h = h * 31 + m.aoStrength.toBits()
                h = h * 31 + m.uvScaleX.toBits()
                h = h * 31 + m.uvScaleY.toBits()
                h = h * 31 + m.uvOffsetX.toBits()
                h = h * 31 + m.uvOffsetY.toBits()
                h = h * 31 + (m.albedoTextureUri?.hashCode() ?: 0)
                h = h * 31 + (m.normalTextureUri?.hashCode() ?: 0)
                h = h * 31 + (m.roughnessTextureUri?.hashCode() ?: 0)
                h = h * 31 + (m.metallicTextureUri?.hashCode() ?: 0)
                h = h * 31 + (m.aoTextureUri?.hashCode() ?: 0)
                h = h * 31 + (m.emissiveTextureUri?.hashCode() ?: 0)
                val mesh = node.mesh
                if (mesh != null) {
                    h = h * 31 + mesh.vertices.size
                    h = h * 31 + mesh.indices.size
                }
            }
        }
        return h
    }

    /**
     * Full content signature including monotonic [MeshData.revision] and scalar material props
     * so every sculpt dab triggers an in-place VertexBuffer update without GLB rebuild.
     */
    private fun computeStructureSignature(scene: StudioScene, showGrid: Boolean): Int {
        var h = if (showGrid) 1009 else 37
        h = h * 31 + scene.nodes.size
        for (node in scene.nodes) {
            if (!node.visible) continue
            h = h * 31 + node.id.hashCode()
            h = h * 31 + node.type.ordinal
            h = h * 31 + (node.parentId?.hashCode() ?: 0)
            if (node.type == NodeType.MESH) {
                h = h * 31 + node.material.hashCode()
                val mesh = node.mesh
                if (mesh != null) {
                    h = h * 31 + mesh.vertices.size
                    h = h * 31 + mesh.indices.size
                    h = h * 31 + mesh.revision
                    h = h * 31 + System.identityHashCode(mesh.vertices)
                    h = h * 31 + System.identityHashCode(mesh.normals)
                }
            }
        }
        return h
    }

    private fun computeTransformSignature(scene: StudioScene): Int {
        var h = 17
        for (node in scene.nodes) {
            if (!node.visible) continue
            h = h * 31 + node.id.hashCode()
            h = h * 31 + node.transform.position.x.toBits()
            h = h * 31 + node.transform.position.y.toBits()
            h = h * 31 + node.transform.position.z.toBits()
            h = h * 31 + node.transform.rotationDeg.x.toBits()
            h = h * 31 + node.transform.rotationDeg.y.toBits()
            h = h * 31 + node.transform.rotationDeg.z.toBits()
            h = h * 31 + node.transform.scale.x.toBits()
            h = h * 31 + node.transform.scale.y.toBits()
            h = h * 31 + node.transform.scale.z.toBits()
        }
        return h
    }

    private fun computeLightEnvSignature(scene: StudioScene, shadingMode: ShadingMode, shadowMapSize: Int): Int {
        var h = scene.backgroundColor.contentHashCode()
        h = h * 31 + shadingMode.ordinal
        h = h * 31 + shadowMapSize
        h = h * 31 + scene.postProcess.ambientIntensity.toBits()
        h = h * 31 + scene.postProcess.environmentPreset.ordinal
        for (node in scene.nodes) {
            if (node.type != NodeType.LIGHT) continue
            h = h * 31 + node.id.hashCode()
            h = h * 31 + if (node.visible) 1 else 0
            if (node.visible) {
                h = h * 31 + node.transform.hashCode()
                h = h * 31 + (node.light?.hashCode() ?: 0)
            }
        }
        return h
    }

    private fun presetEnvironmentRgb(preset: EnvironmentPreset): Pair<FloatArray, FloatArray> =
        when (preset) {
            EnvironmentPreset.STUDIO_NEUTRAL ->
                floatArrayOf(0.55f, 0.58f, 0.65f) to floatArrayOf(0.20f, 0.21f, 0.24f)
            EnvironmentPreset.SUNSET_WARM ->
                floatArrayOf(0.88f, 0.52f, 0.34f) to floatArrayOf(0.28f, 0.16f, 0.12f)
            EnvironmentPreset.CYBERPUNK_NEON ->
                floatArrayOf(0.24f, 0.55f, 0.85f) to floatArrayOf(0.42f, 0.12f, 0.44f)
            EnvironmentPreset.NIGHT_MOON ->
                floatArrayOf(0.18f, 0.26f, 0.44f) to floatArrayOf(0.06f, 0.08f, 0.12f)
            EnvironmentPreset.OVERCAST_SOFT ->
                floatArrayOf(0.66f, 0.69f, 0.73f) to floatArrayOf(0.30f, 0.31f, 0.34f)
        }
}

private fun FilamentQuality.toFilamentQuality(): View.QualityLevel = when (this) {
    FilamentQuality.LOW -> View.QualityLevel.LOW
    FilamentQuality.MEDIUM -> View.QualityLevel.MEDIUM
    FilamentQuality.HIGH -> View.QualityLevel.HIGH
    FilamentQuality.ULTRA -> View.QualityLevel.ULTRA
}

private fun FilamentQuality.toColorGradingQuality(): ColorGrading.QualityLevel = when (this) {
    FilamentQuality.LOW -> ColorGrading.QualityLevel.LOW
    FilamentQuality.MEDIUM -> ColorGrading.QualityLevel.MEDIUM
    FilamentQuality.HIGH -> ColorGrading.QualityLevel.HIGH
    FilamentQuality.ULTRA -> ColorGrading.QualityLevel.ULTRA
}

private fun FilamentShadowType.toFilamentShadowType(): View.ShadowType = when (this) {
    FilamentShadowType.PCF -> View.ShadowType.PCF
    FilamentShadowType.VSM -> View.ShadowType.VSM
    FilamentShadowType.DPCF -> View.ShadowType.DPCF
    FilamentShadowType.PCSS -> View.ShadowType.PCSS
}

private fun FilamentBloomBlendMode.toFilamentBloomBlendMode(): View.BloomOptions.BlendMode = when (this) {
    FilamentBloomBlendMode.ADD -> View.BloomOptions.BlendMode.ADD
    FilamentBloomBlendMode.INTERPOLATE -> View.BloomOptions.BlendMode.INTERPOLATE
}

// =============================================================================
// Lightweight Compose Canvas 3D Projection Overlay Helpers
// =============================================================================

private fun projectWorldToCanvas(world: Vec3, vp: Mat4, width: Float, height: Float): Offset? {
    val clip = vp * Vec4(world.x, world.y, world.z, 1f)
    if (clip.w <= 0.001f) return null
    val invW = 1f / clip.w
    val ndcX = clip.x * invW
    val ndcY = clip.y * invW
    if (ndcX < -2.5f || ndcX > 2.5f || ndcY < -2.5f || ndcY > 2.5f) return null
    val sx = (ndcX + 1f) * 0.5f * width
    val sy = (1f - ndcY) * 0.5f * height
    return Offset(sx, sy)
}

private class WireframeScratch {
    var xs: FloatArray = FloatArray(0)
    var ys: FloatArray = FloatArray(0)
    var valid: BooleanArray = BooleanArray(0)

    fun ensure(vCount: Int) {
        if (xs.size < vCount) {
            val next = max(vCount, max(256, xs.size * 2))
            xs = FloatArray(next)
            ys = FloatArray(next)
            valid = BooleanArray(next)
        }
    }
}

private fun DrawScope.drawMeshEdgesOverlay(
    scene: StudioScene,
    vp: Mat4,
    width: Float,
    height: Float,
    isXray: Boolean,
    outlineColor: Color,
    edgePath: Path,
    scratch: WireframeScratch
) {
    val edgeColor = if (isXray) outlineColor.copy(alpha = 0.28f) else Color(0xCCDAE3F0)
    val strokeW = if (isXray) 1.2f else 1.5f
    val halfW = width * 0.5f
    val halfH = height * 0.5f

    for (node in scene.nodes) {
        if (!node.visible || node.type != NodeType.MESH) continue
        val mesh = node.mesh ?: continue
        if (mesh.triangleCount <= 0 || mesh.triangleCount > 16000) continue
        val mvp = (vp * scene.getWorldMatrix(node.id)).m
        val vCount = mesh.vertexCount
        val verts = mesh.vertices
        scratch.ensure(vCount)
        val xs = scratch.xs
        val ys = scratch.ys
        val valid = scratch.valid

        for (v in 0 until vCount) {
            val b = v * 3
            val vx = verts[b]; val vy = verts[b + 1]; val vz = verts[b + 2]
            val cw = mvp[3] * vx + mvp[7] * vy + mvp[11] * vz + mvp[15]
            if (cw <= 0.001f) {
                valid[v] = false
                continue
            }
            val invW = 1f / cw
            val ndcX = (mvp[0] * vx + mvp[4] * vy + mvp[8] * vz + mvp[12]) * invW
            val ndcY = (mvp[1] * vx + mvp[5] * vy + mvp[9] * vz + mvp[13]) * invW
            if (ndcX < -2.5f || ndcX > 2.5f || ndcY < -2.5f || ndcY > 2.5f) {
                valid[v] = false
                continue
            }
            xs[v] = (ndcX + 1f) * halfW
            ys[v] = (1f - ndcY) * halfH
            valid[v] = true
        }

        edgePath.reset()
        val indices = mesh.indices
        var t = 0
        while (t + 2 < indices.size) {
            val i0 = indices[t]
            val i1 = indices[t + 1]
            val i2 = indices[t + 2]
            t += 3
            if (i0 !in 0 until vCount || i1 !in 0 until vCount || i2 !in 0 until vCount) continue
            val v0 = valid[i0]; val v1 = valid[i1]; val v2 = valid[i2]
            if (v0 && v1) { edgePath.moveTo(xs[i0], ys[i0]); edgePath.lineTo(xs[i1], ys[i1]) }
            if (v1 && v2) { edgePath.moveTo(xs[i1], ys[i1]); edgePath.lineTo(xs[i2], ys[i2]) }
            if (v2 && v0) { edgePath.moveTo(xs[i2], ys[i2]); edgePath.lineTo(xs[i0], ys[i0]) }
        }
        drawPath(path = edgePath, color = edgeColor, style = Stroke(width = strokeW))
    }
}

private val AABB_EDGE_INDICES = intArrayOf(
    0, 1, 1, 2, 2, 3, 3, 0,
    4, 5, 5, 6, 6, 7, 7, 4,
    0, 4, 1, 5, 2, 6, 3, 7
)

private class SelectedOutlineCache(
    val mesh: MeshData,
    val localAabbCorners: FloatArray, // 8 corners * 3 floats
    val edgeV0: IntArray,
    val edgeV1: IntArray,
    val edgeTri0: IntArray,
    val edgeTri1: IntArray,
    val triNormals: FloatArray,       // triCount * 3 floats (local space)
    val triCenters: FloatArray,       // triCount * 3 floats (local space)
    val triFrontFacing: BooleanArray  // reusable per-frame scratch (zero GC)
) {
    val edgeCount: Int get() = edgeV0.size
    val triCount: Int get() = triFrontFacing.size
}

private fun buildSelectedOutlineCache(mesh: MeshData): SelectedOutlineCache {
    val aabb = mesh.computeAABB()
    val mn = aabb.min
    val mx = aabb.max
    val corners = floatArrayOf(
        mn.x, mn.y, mn.z,
        mx.x, mn.y, mn.z,
        mx.x, mx.y, mn.z,
        mn.x, mx.y, mn.z,
        mn.x, mn.y, mx.z,
        mx.x, mn.y, mx.z,
        mx.x, mx.y, mx.z,
        mn.x, mx.y, mx.z
    )

    val vCount = mesh.vertexCount
    val triCount = mesh.triangleCount
    if (vCount <= 0 || triCount <= 0 || triCount > 6000) {
        return SelectedOutlineCache(
            mesh = mesh,
            localAabbCorners = corners,
            edgeV0 = IntArray(0),
            edgeV1 = IntArray(0),
            edgeTri0 = IntArray(0),
            edgeTri1 = IntArray(0),
            triNormals = FloatArray(0),
            triCenters = FloatArray(0),
            triFrontFacing = BooleanArray(0)
        )
    }

    val verts = mesh.vertices
    val indices = mesh.indices
    val triNormals = FloatArray(triCount * 3)
    val triCenters = FloatArray(triCount * 3)

    // Precompute unique edge -> adjacent triangle pairs ONCE per selection/mesh change
    val edgeMap = HashMap<Long, Int>(triCount * 2)
    val eV0 = ArrayList<Int>(triCount * 2)
    val eV1 = ArrayList<Int>(triCount * 2)
    val eT0 = ArrayList<Int>(triCount * 2)
    val eT1 = ArrayList<Int>(triCount * 2)

    fun addEdge(a: Int, b: Int, triIdx: Int) {
        val lo = min(a, b)
        val hi = max(a, b)
        val key = (lo.toLong() shl 32) or (hi.toLong() and 0xFFFFFFFFL)
        val existingIdx = edgeMap[key]
        if (existingIdx == null) {
            edgeMap[key] = eV0.size
            eV0.add(lo)
            eV1.add(hi)
            eT0.add(triIdx)
            eT1.add(-1)
        } else if (eT1[existingIdx] < 0) {
            eT1[existingIdx] = triIdx
        }
    }

    var validTris = 0
    var idxPos = 0
    while (idxPos + 2 < indices.size && validTris < triCount) {
        val i0 = indices[idxPos]
        val i1 = indices[idxPos + 1]
        val i2 = indices[idxPos + 2]
        idxPos += 3
        if (i0 !in 0 until vCount || i1 !in 0 until vCount || i2 !in 0 until vCount) continue

        val b0 = i0 * 3
        val b1 = i1 * 3
        val b2 = i2 * 3
        val x0 = verts[b0]; val y0 = verts[b0 + 1]; val z0 = verts[b0 + 2]
        val x1 = verts[b1]; val y1 = verts[b1 + 1]; val z1 = verts[b1 + 2]
        val x2 = verts[b2]; val y2 = verts[b2 + 1]; val z2 = verts[b2 + 2]

        val e1x = x1 - x0; val e1y = y1 - y0; val e1z = z1 - z0
        val e2x = x2 - x0; val e2y = y2 - y0; val e2z = z2 - z0

        val tb = validTris * 3
        triNormals[tb] = e1y * e2z - e1z * e2y
        triNormals[tb + 1] = e1z * e2x - e1x * e2z
        triNormals[tb + 2] = e1x * e2y - e1y * e2x

        triCenters[tb] = (x0 + x1 + x2) * (1f / 3f)
        triCenters[tb + 1] = (y0 + y1 + y2) * (1f / 3f)
        triCenters[tb + 2] = (z0 + z1 + z2) * (1f / 3f)

        addEdge(i0, i1, validTris)
        addEdge(i1, i2, validTris)
        addEdge(i2, i0, validTris)
        validTris++
    }

    return SelectedOutlineCache(
        mesh = mesh,
        localAabbCorners = corners,
        edgeV0 = eV0.toIntArray(),
        edgeV1 = eV1.toIntArray(),
        edgeTri0 = eT0.toIntArray(),
        edgeTri1 = eT1.toIntArray(),
        triNormals = triNormals,
        triCenters = triCenters,
        triFrontFacing = BooleanArray(validTris)
    )
}

private fun worldUpper3x3Determinant(world: Mat4): Float {
    val m = world.m
    return m[0] * (m[5] * m[10] - m[9] * m[6]) -
        m[4] * (m[1] * m[10] - m[9] * m[2]) +
        m[8] * (m[1] * m[6] - m[5] * m[2])
}

private fun appendProjectedLocalSegment(
    ax: Float, ay: Float, az: Float,
    bx: Float, by: Float, bz: Float,
    mvp: FloatArray,
    halfW: Float,
    halfH: Float,
    path: Path
): Boolean {
    val aw = mvp[3] * ax + mvp[7] * ay + mvp[11] * az + mvp[15]
    if (aw <= 0.001f) return false
    val bw = mvp[3] * bx + mvp[7] * by + mvp[11] * bz + mvp[15]
    if (bw <= 0.001f) return false

    val invAw = 1f / aw
    val ndcAx = (mvp[0] * ax + mvp[4] * ay + mvp[8] * az + mvp[12]) * invAw
    val ndcAy = (mvp[1] * ax + mvp[5] * ay + mvp[9] * az + mvp[13]) * invAw
    if (ndcAx < -2.5f || ndcAx > 2.5f || ndcAy < -2.5f || ndcAy > 2.5f) return false

    val invBw = 1f / bw
    val ndcBx = (mvp[0] * bx + mvp[4] * by + mvp[8] * bz + mvp[12]) * invBw
    val ndcBy = (mvp[1] * bx + mvp[5] * by + mvp[9] * bz + mvp[13]) * invBw
    if (ndcBx < -2.5f || ndcBx > 2.5f || ndcBy < -2.5f || ndcBy > 2.5f) return false

    path.moveTo((ndcAx + 1f) * halfW, (1f - ndcAy) * halfH)
    path.lineTo((ndcBx + 1f) * halfW, (1f - ndcBy) * halfH)
    return true
}

private fun DrawScope.drawSelectedOutlineOverlay(
    scene: StudioScene,
    node: SceneNode,
    outlineCache: SelectedOutlineCache?,
    vp: Mat4,
    eye: Vec3,
    width: Float,
    height: Float,
    outlineColor: Color,
    strokeWidth: Float,
    outlinePath: Path
) {
    val world = scene.getWorldMatrix(node.id)
    val mesh = node.mesh

    if (node.type == NodeType.MESH && mesh != null && mesh.vertexCount > 0 && mesh.triangleCount > 0) {
        val mvp = (vp * world).m
        val halfW = width * 0.5f
        val halfH = height * 0.5f
        outlinePath.reset()

        // Zero-allocation silhouette projection batched into a single Path draw call
        if (outlineCache != null && outlineCache.edgeCount > 0 && outlineCache.triCount > 0) {
            val det = worldUpper3x3Determinant(world)
            if (abs(det) > 1e-8f) {
                val detSign = if (det < 0f) -1f else 1f
                val localEye = world.inverse().transformPoint(eye)
                val lex = localEye.x
                val ley = localEye.y
                val lez = localEye.z

                val triNormals = outlineCache.triNormals
                val triCenters = outlineCache.triCenters
                val triFrontFacing = outlineCache.triFrontFacing
                val triCount = outlineCache.triCount

                for (t in 0 until triCount) {
                    val tb = t * 3
                    val dot = triNormals[tb] * (lex - triCenters[tb]) +
                        triNormals[tb + 1] * (ley - triCenters[tb + 1]) +
                        triNormals[tb + 2] * (lez - triCenters[tb + 2])
                    triFrontFacing[t] = (dot * detSign) >= 0f
                }

                val verts = mesh.vertices
                val edgeV0 = outlineCache.edgeV0
                val edgeV1 = outlineCache.edgeV1
                val edgeTri0 = outlineCache.edgeTri0
                val edgeTri1 = outlineCache.edgeTri1
                val edgeCount = outlineCache.edgeCount
                val drawAllFrontBoundary = edgeCount < 24

                var drawn = 0
                for (e in 0 until edgeCount) {
                    val t0 = edgeTri0[e]
                    val t1 = edgeTri1[e]
                    val isSilhouette = if (t1 < 0) {
                        triFrontFacing[t0] || drawAllFrontBoundary
                    } else {
                        triFrontFacing[t0] != triFrontFacing[t1]
                    }
                    if (!isSilhouette) continue

                    val b0 = edgeV0[e] * 3
                    val b1 = edgeV1[e] * 3
                    if (appendProjectedLocalSegment(
                            verts[b0], verts[b0 + 1], verts[b0 + 2],
                            verts[b1], verts[b1 + 1], verts[b1 + 2],
                            mvp, halfW, halfH, outlinePath
                        )
                    ) {
                        drawn++
                    }
                }
                if (drawn > 0) {
                    drawPath(path = outlinePath, color = outlineColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
                    return
                }
            }
        }

        val corners = outlineCache?.localAabbCorners ?: run {
            val aabb = mesh.cachedAABB
            val mn = aabb.min
            val mx = aabb.max
            floatArrayOf(
                mn.x, mn.y, mn.z, mx.x, mn.y, mn.z, mx.x, mx.y, mn.z, mn.x, mx.y, mn.z,
                mn.x, mn.y, mx.z, mx.x, mn.y, mx.z, mx.x, mx.y, mx.z, mn.x, mx.y, mx.z
            )
        }
        var idx = 0
        while (idx + 1 < AABB_EDGE_INDICES.size) {
            val a = AABB_EDGE_INDICES[idx] * 3
            val b = AABB_EDGE_INDICES[idx + 1] * 3
            idx += 2
            appendProjectedLocalSegment(
                corners[a], corners[a + 1], corners[a + 2],
                corners[b], corners[b + 1], corners[b + 2],
                mvp, halfW, halfH, outlinePath
            )
        }
        drawPath(path = outlinePath, color = outlineColor, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    } else {
        val pos = Vec3(world.m[12], world.m[13], world.m[14])
        val pt = projectWorldToCanvas(pos, vp, width, height) ?: return
        drawCircle(
            color = outlineColor,
            radius = 22f,
            center = pt,
            style = Stroke(width = strokeWidth)
        )
    }
}

private fun DrawScope.drawLightIconsOverlay(
    scene: StudioScene,
    selectedNodeId: String?,
    vp: Mat4,
    width: Float,
    height: Float,
    outlineColor: Color
) {
    for (node in scene.nodes) {
        if (!node.visible || node.type != NodeType.LIGHT) continue
        val light = node.light ?: continue
        val world = scene.getWorldMatrix(node.id)
        val pos = Vec3(world.m[12], world.m[13], world.m[14])
        val center = projectWorldToCanvas(pos, vp, width, height) ?: continue

        val r = light.color.getOrElse(0) { 1f }.coerceIn(0f, 1f)
        val g = light.color.getOrElse(1) { 0.95f }.coerceIn(0f, 1f)
        val b = light.color.getOrElse(2) { 0.85f }.coerceIn(0f, 1f)
        val tint = Color(r, g, b, 0.95f)
        val isSelected = node.id == selectedNodeId

        drawCircle(color = tint.copy(alpha = 0.24f), radius = 16f, center = center)
        drawCircle(color = tint, radius = 6.5f, center = center)
        drawCircle(
            color = if (isSelected) outlineColor else tint.copy(alpha = 0.85f),
            radius = if (isSelected) 15f else 11f,
            center = center,
            style = Stroke(width = if (isSelected) 2.6f else 1.6f)
        )

        for (k in 0 until 8) {
            val angle = (k * PI / 4.0).toFloat()
            val inner = 13f
            val outer = 18.5f
            drawLine(
                color = tint.copy(alpha = 0.78f),
                start = Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner),
                end = Offset(center.x + cos(angle) * outer, center.y + sin(angle) * outer),
                strokeWidth = 1.6f,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawTransformGizmoOverlay(
    scene: StudioScene,
    node: SceneNode,
    tool: GizmoTool,
    activeAxis: Int,
    renderer: ViewportRenderer,
    vp: Mat4,
    width: Float,
    height: Float,
    arrowheadPath: Path,
    ringPath: Path
) {
    val world = scene.getWorldMatrix(node.id)
    val origin = Vec3(world.m[12], world.m[13], world.m[14])
    val scale = renderer.computeGizmoWorldScale(origin)
    val origin2d = projectWorldToCanvas(origin, vp, width, height) ?: return

    val axes = arrayOf(Vec3.UNIT_X, Vec3.UNIT_Y, Vec3.UNIT_Z)
    val colors = arrayOf(
        Color(0xFFF23D3D),
        Color(0xFF3DE057),
        Color(0xFF3D8AFA)
    )
    val highlight = Color(0xFFFFEB3D)

    for (axis in 0..2) {
        val col = if (axis == activeAxis) highlight else colors[axis]
        when (tool) {
            GizmoTool.MOVE -> {
                val tip3d = origin + axes[axis] * (scale * 1.15f)
                val tip2d = projectWorldToCanvas(tip3d, vp, width, height) ?: continue
                drawLine(
                    color = col,
                    start = origin2d,
                    end = tip2d,
                    strokeWidth = if (axis == activeAxis) 5.5f else 4.2f,
                    cap = StrokeCap.Round
                )
                drawArrowhead(origin2d, tip2d, col, arrowheadPath)
            }
            GizmoTool.SCALE -> {
                val tip3d = origin + axes[axis] * (scale * 1.08f)
                val tip2d = projectWorldToCanvas(tip3d, vp, width, height) ?: continue
                drawLine(
                    color = col,
                    start = origin2d,
                    end = tip2d,
                    strokeWidth = if (axis == activeAxis) 5.5f else 4.2f,
                    cap = StrokeCap.Round
                )
                val boxHalf = 8f
                drawRect(
                    color = col,
                    topLeft = Offset(tip2d.x - boxHalf, tip2d.y - boxHalf),
                    size = Size(boxHalf * 2f, boxHalf * 2f)
                )
            }
            GizmoTool.ROTATE -> {
                val u = when (axis) {
                    0 -> Vec3.UNIT_Y
                    1 -> Vec3.UNIT_X
                    else -> Vec3.UNIT_X
                }
                val v = when (axis) {
                    0 -> Vec3.UNIT_Z
                    1 -> Vec3.UNIT_Z
                    else -> Vec3.UNIT_Y
                }
                val segments = 40
                ringPath.reset()
                var started = false
                for (s in 0..segments) {
                    val a = (2.0 * PI * s / segments).toFloat()
                    val pt3d = origin + (u * (cos(a) * scale)) + (v * (sin(a) * scale))
                    val pt2d = projectWorldToCanvas(pt3d, vp, width, height)
                    if (pt2d != null) {
                        if (!started) {
                            ringPath.moveTo(pt2d.x, pt2d.y)
                            started = true
                        } else {
                            ringPath.lineTo(pt2d.x, pt2d.y)
                        }
                    } else {
                        started = false
                    }
                }
                drawPath(
                    path = ringPath,
                    color = col,
                    style = Stroke(width = if (axis == activeAxis) 4.8f else 3.2f, cap = StrokeCap.Round)
                )
            }
            GizmoTool.SELECT -> Unit
        }
    }
}

private fun DrawScope.drawSculptCursorOverlay(
    scene: StudioScene,
    node: SceneNode,
    renderer: ViewportRenderer,
    vp: Mat4,
    width: Float,
    height: Float,
    cursorPath: Path
) {
    val world = scene.getWorldMatrix(node.id)
    val mesh = node.mesh ?: return
    val aabb = mesh.cachedAABB
    val symX = renderer.sculptSymX
    val symY = renderer.sculptSymY
    val symZ = renderer.sculptSymZ
    val radial = renderer.sculptRadialSymmetry.coerceIn(1, 8)

    // 1. Subtle symmetry guide lines across active mirror planes
    if (symX || symY || symZ) {
        val ext = max(max(aabb.max.x - aabb.min.x, aabb.max.y - aabb.min.y), aabb.max.z - aabb.min.z) * 0.68f
        if (symX) {
            val a = projectWorldToCanvas(world.transformPoint(Vec3(0f, -ext, 0f)), vp, width, height)
            val b = projectWorldToCanvas(world.transformPoint(Vec3(0f, ext, 0f)), vp, width, height)
            if (a != null && b != null) drawLine(Color(0x66FF5252), a, b, strokeWidth = 1.5f)
        }
        if (symY) {
            val a = projectWorldToCanvas(world.transformPoint(Vec3(-ext, 0f, 0f)), vp, width, height)
            val b = projectWorldToCanvas(world.transformPoint(Vec3(ext, 0f, 0f)), vp, width, height)
            if (a != null && b != null) drawLine(Color(0x664CAF50), a, b, strokeWidth = 1.5f)
        }
        if (symZ) {
            val a = projectWorldToCanvas(world.transformPoint(Vec3(0f, 0f, -ext)), vp, width, height)
            val b = projectWorldToCanvas(world.transformPoint(Vec3(0f, 0f, ext)), vp, width, height)
            if (a != null && b != null) drawLine(Color(0x66448AFF), a, b, strokeWidth = 1.5f)
        }
    }

    // 2. Sculpt mask preview dots (subsampled for fast frame times)
    val mask = mesh.sculptMask
    if (mask != null && mask.isNotEmpty()) {
        val vCount = mesh.vertexCount
        val stride = max(1, vCount / 1400)
        val verts = mesh.vertices
        val mvp = (vp * world).m
        val halfW = width * 0.5f
        val halfH = height * 0.5f
        val maxDots = min(vCount, mask.size)
        var v = 0
        while (v < maxDots) {
            val m = mask[v]
            if (m > 0.08f) {
                val o = v * 3
                val vx = verts[o]; val vy = verts[o + 1]; val vz = verts[o + 2]
                val cw = mvp[3] * vx + mvp[7] * vy + mvp[11] * vz + mvp[15]
                if (cw > 0.01f) {
                    val invW = 1f / cw
                    val nx = (mvp[0] * vx + mvp[4] * vy + mvp[8] * vz + mvp[12]) * invW
                    val ny = (mvp[1] * vx + mvp[5] * vy + mvp[9] * vz + mvp[13]) * invW
                    if (nx in -1.1f..1.1f && ny in -1.1f..1.1f) {
                        drawCircle(
                            color = Color(0xFF8C52FF).copy(alpha = (m * 0.72f).coerceIn(0.15f, 0.78f)),
                            radius = 2.6f,
                            center = Offset((nx + 1f) * halfW, (1f - ny) * halfH)
                        )
                    }
                }
            }
            v += stride
        }
    }

    // 3. 3D Surface-aligned Brush Cursor Ring + Inner Strength Ring + Symmetry Ghosts
    val cursor = renderer.sculptCursor?.takeIf { it.nodeId == node.id } ?: return
    val baseColor = when {
        renderer.sculptBrush == SculptBrush.MASK -> Color(0xFFB388FF)
        renderer.sculptBrush == SculptBrush.SMOOTH -> Color(0xFF4ADE80)
        renderer.sculptInvert -> Color(0xFFFFB020)
        else -> Color(0xFF38BDF8)
    }

    val invWorld = world.inverse()
    val localCenter = invWorld.transformPoint(cursor.worldPos)
    val localNormal = world.transpose().transformDir(cursor.worldNormal).normalized().let {
        if (it.lengthSquared() > 1e-6f) it else Vec3.UP
    }
    val radius = renderer.sculptRadius.coerceAtLeast(0.02f)
    val innerRadius = (radius * renderer.sculptStrength.coerceIn(0.08f, 1.0f)).coerceIn(0.01f, radius * 0.92f)

    fun drawRingAtLocal(lc: Vec3, ln: Vec3, r: Float, color: Color, strokeWidth: Float) {
        val ref = if (abs(ln.y) < 0.92f) Vec3.UP else Vec3.UNIT_X
        val u = ln.cross(ref).normalized()
        val v = ln.cross(u).normalized()
        val segs = 28
        cursorPath.reset()
        var started = false
        for (s in 0..segs) {
            val a = (2.0 * PI * s / segs).toFloat()
            val lp = lc + u * (cos(a) * r) + v * (sin(a) * r)
            val wp = world.transformPoint(lp)
            val pt = projectWorldToCanvas(wp, vp, width, height)
            if (pt != null) {
                if (!started) { cursorPath.moveTo(pt.x, pt.y); started = true }
                else cursorPath.lineTo(pt.x, pt.y)
            } else {
                started = false
            }
        }
        drawPath(path = cursorPath, color = color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
    }

    val xSigns = if (symX) floatArrayOf(1f, -1f) else floatArrayOf(1f)
    val ySigns = if (symY) floatArrayOf(1f, -1f) else floatArrayOf(1f)
    val zSigns = if (symZ) floatArrayOf(1f, -1f) else floatArrayOf(1f)
    for (ri in 0 until radial) {
        val ang = (2.0 * PI * ri / radial).toFloat()
        val ca = cos(ang); val sa = sin(ang)
        val rc = if (ri == 0) localCenter else Vec3(localCenter.x * ca + localCenter.z * sa, localCenter.y, -localCenter.x * sa + localCenter.z * ca)
        val rn = if (ri == 0) localNormal else Vec3(localNormal.x * ca + localNormal.z * sa, localNormal.y, -localNormal.x * sa + localNormal.z * ca)
        for (sx in xSigns) for (sy in ySigns) for (sz in zSigns) {
            val isPrimary = (ri == 0 && sx > 0f && sy > 0f && sz > 0f)
            val c = Vec3(rc.x * sx, rc.y * sy, rc.z * sz)
            val n = Vec3(rn.x * sx, rn.y * sy, rn.z * sz)
            if (isPrimary) {
                drawRingAtLocal(c, n, radius, baseColor, 2.4f)
                drawRingAtLocal(c, n, innerRadius, baseColor.copy(alpha = 0.55f), 1.4f)
                val center2d = projectWorldToCanvas(world.transformPoint(c), vp, width, height)
                if (center2d != null) {
                    drawCircle(color = baseColor, radius = 3.2f, center = center2d)
                }
            } else {
                drawRingAtLocal(c, n, radius, baseColor.copy(alpha = 0.42f), 1.5f)
            }
        }
    }
}

private fun DrawScope.drawArrowhead(start: Offset, tip: Offset, color: Color, path: Path) {
    val dx = tip.x - start.x
    val dy = tip.y - start.y
    val len = hypot(dx, dy)
    if (len < 6f) return
    val ux = dx / len
    val uy = dy / len
    val px = -uy
    val py = ux
    val headLen = 18f
    val headWidth = 8.5f

    val base = Offset(tip.x - ux * headLen, tip.y - uy * headLen)
    val left = Offset(base.x + px * headWidth, base.y + py * headWidth)
    val right = Offset(base.x - px * headWidth, base.y - py * headWidth)

    path.reset()
    path.moveTo(tip.x, tip.y)
    path.lineTo(left.x, left.y)
    path.lineTo(right.x, right.y)
    path.close()
    drawPath(path = path, color = color)
}


