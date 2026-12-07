package com.logosforgestudios.rublend.engine.render

import android.annotation.SuppressLint
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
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
import com.google.android.filament.Camera
import com.google.android.filament.ColorGrading
import com.google.android.filament.Engine
import com.google.android.filament.EntityManager
import com.google.android.filament.Filament
import com.google.android.filament.IndirectLight
import com.google.android.filament.LightManager
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.Skybox
import com.google.android.filament.SwapChain
import com.google.android.filament.ToneMapper
import com.google.android.filament.View
import com.google.android.filament.Viewport
import com.google.android.filament.android.DisplayHelper
import com.google.android.filament.android.UiHelper
import com.google.android.filament.gltfio.AssetLoader
import com.google.android.filament.gltfio.FilamentAsset
import com.google.android.filament.gltfio.ResourceLoader
import com.google.android.filament.gltfio.UbershaderProvider
import com.google.android.filament.utils.Utils
import com.logosforgestudios.rublend.engine.io.ModelExchange
import com.logosforgestudios.rublend.engine.math.Mat4
import com.logosforgestudios.rublend.engine.math.Vec3
import com.logosforgestudios.rublend.engine.math.Vec4
import com.logosforgestudios.rublend.engine.scene.EnvironmentPreset
import com.logosforgestudios.rublend.engine.scene.GizmoTool
import com.logosforgestudios.rublend.engine.scene.InteractionMode
import com.logosforgestudios.rublend.engine.scene.LightKind
import com.logosforgestudios.rublend.engine.scene.NodeType
import com.logosforgestudios.rublend.engine.scene.PostProcessSettings
import com.logosforgestudios.rublend.engine.scene.SceneNode
import com.logosforgestudios.rublend.engine.scene.StudioScene
import com.logosforgestudios.rublend.engine.scene.StudioSettings
import com.logosforgestudios.rublend.engine.scene.ToneMappingMode
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val FILAMENT_TAG = "RuBlendFilament"
private const val FILAMENT_DEG_TO_RAD = (PI / 180.0).toFloat()
private const val FILAMENT_FPS_INTERVAL_NS = 400_000_000L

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
 * Hardware-accelerated Google Filament 1.76.0 PBR Viewport Host.
 * Renders glTF/GLB scene geometry, dynamic multi-light rigs (Directional, Point, Spot,
 * Area -> Focused Spot, Hemisphere -> 3-band SH IndirectLight + Skybox), and live
 * PostProcessSettings (ColorGrading/ToneMapper, Bloom, SSAO, Vignette, Fog, FXAA, Dithering)
 * at unlocked display refresh rate, paired with a lightweight Compose Canvas overlay for
 * the studio floor grid, crisp blue selection outline, 3D transform gizmos, and light icons.
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun FilamentViewportHost(
    scene: StudioScene,
    selectedNodeId: String?,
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
    val currentInteractionMode by rememberUpdatedState(interactionMode)
    val currentGizmoTool by rememberUpdatedState(gizmoTool)
    val currentShowGrid by rememberUpdatedState(showGrid)
    val currentSettings by rememberUpdatedState(settings)
    val currentOnTouchEvent by rememberUpdatedState(onTouchEvent)
    val currentOnFpsUpdate by rememberUpdatedState(onFpsUpdate)
    val currentOnFilamentUnavailable by rememberUpdatedState(onFilamentUnavailable)

    var overlayFrameTick by remember { mutableLongStateOf(0L) }
    var initFailed by remember { mutableStateOf(false) }

    val session = remember(context) {
        FilamentBootstrap.ensureInitialized()
        runCatching {
            FilamentSession.create(context.cacheDir)
        }.onFailure { err ->
            Log.e(FILAMENT_TAG, "Filament Engine.create() failed; falling back to OpenGL ES 3.0", err)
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

        var surfaceWidth = max(surfaceView.width, 1)
        var surfaceHeight = max(surfaceView.height, 1)
        var frameCount = 0
        var lastFpsTimestampNs = System.nanoTime()
        var isRunning = true
        var lastOverlayStateHash = 0

        uiHelper.renderCallback = object : UiHelper.RendererCallback {
            override fun onNativeWindowChanged(surface: Surface) {
                runCatching {
                    session.swapChain?.let { old -> session.engine.destroySwapChain(old) }
                    session.swapChain = session.engine.createSwapChain(surface)
                    displayHelper.attach(session.filamentRenderer, surfaceView.display)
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
                renderer.updateViewportSize(surfaceWidth, surfaceHeight)
                overlayFrameTick++
            }
        }
        uiHelper.attachTo(surfaceView)

        val frameCallback = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!isRunning) return
                choreographer.postFrameCallback(this)

                val activeScene = currentScene
                val cam = renderer.camera

                // Sync Filament camera every frame from OrbitCamera
                val eye = cam.getEyePosition()
                val target = cam.target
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

                // Incrementally sync geometry, lights, and post-processing only when signatures change
                session.syncSceneIfNeeded(activeScene)
                session.syncLightsAndEnvironmentIfNeeded(activeScene)
                session.syncPostProcessIfNeeded(activeScene.postProcess)

                // Render Filament frame at unlocked display refresh rate
                val sc = session.swapChain
                if (uiHelper.isReadyToRender && sc != null) {
                    if (session.filamentRenderer.beginFrame(sc, frameTimeNanos)) {
                        session.filamentRenderer.render(session.view)
                        session.filamentRenderer.endFrame()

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

                // Trigger Compose Canvas overlay redraw only when camera or overlay state changed
                var overlayHash = eye.x.toBits()
                overlayHash = overlayHash * 31 + eye.y.toBits()
                overlayHash = overlayHash * 31 + eye.z.toBits()
                overlayHash = overlayHash * 31 + target.x.toBits()
                overlayHash = overlayHash * 31 + target.y.toBits()
                overlayHash = overlayHash * 31 + target.z.toBits()
                overlayHash = overlayHash * 31 + cam.fovDeg.toBits()
                overlayHash = overlayHash * 31 + (currentSelectedNodeId?.hashCode() ?: 0)
                overlayHash = overlayHash * 31 + currentGizmoTool.ordinal
                overlayHash = overlayHash * 31 + renderer.activeGizmoAxis
                overlayHash = overlayHash * 31 + if (currentShowGrid) 1 else 0
                overlayHash = overlayHash * 31 + session.lastGeometrySignature
                overlayHash = overlayHash * 31 + currentSettings.outlineColorHex.hashCode()
                overlayHash = overlayHash * 31 + currentSettings.outlineThickness.toBits()

                if (overlayHash != lastOverlayStateHash) {
                    lastOverlayStateHash = overlayHash
                    overlayFrameTick++
                }
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    if (!isRunning) {
                        isRunning = true
                        frameCount = 0
                        lastFpsTimestampNs = System.nanoTime()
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
            choreographer.removeFrameCallback(frameCallback)
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { uiHelper.detach() }
            runCatching { displayHelper.detach() }
            session.destroy()
        }
    }

    Box(modifier = modifier) {
        AndroidView(
            factory = { surfaceView },
            modifier = Modifier.fillMaxSize()
        )

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read tick so overlay stays frame-locked to OrbitCamera and active drags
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

            // 1. Studio Floor Grid
            if (currentShowGrid) {
                drawFilamentFloorGrid(vp, w, h)
            }

            // 2. Crisp Blue Selection Outline (no orange tint)
            val selId = currentSelectedNodeId
            if (selId != null) {
                val selNode = currentScene.findNode(selId)
                if (selNode != null && selNode.visible) {
                    val outlineColor = Color(currentSettings.outlineColorHex)
                    val strokePx = (2.4f * currentSettings.outlineThickness).coerceIn(1.2f, 6.0f)
                    drawSelectedOutlineOverlay(
                        scene = currentScene,
                        node = selNode,
                        vp = vp,
                        eye = eye,
                        width = w,
                        height = h,
                        outlineColor = outlineColor,
                        strokeWidth = strokePx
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
                        height = h
                    )
                }
            }
        }
    }
}

/**
 * Encapsulates Filament 1.76.0 engine resources, incremental GLB scene rebuilding,
 * multi-light + IBL/Skybox synchronization, and live PostProcessSettings application.
 */
private class FilamentSession private constructor(
    val engine: Engine,
    val filamentRenderer: Renderer,
    val filamentScene: Scene,
    val view: View,
    val cameraEntity: Int,
    val filamentCamera: Camera,
    val materialProvider: UbershaderProvider,
    val assetLoader: AssetLoader,
    val resourceLoader: ResourceLoader,
    private val tempGlbFile: File
) {
    var swapChain: SwapChain? = null
    private var currentAsset: FilamentAsset? = null
    private val activeLightEntities = ArrayList<Int>()
    private var currentIndirectLight: IndirectLight? = null
    private var currentSkybox: Skybox? = null
    private var currentColorGrading: ColorGrading? = null

    var lastGeometrySignature: Int = 0
        private set
    private var lastLightEnvSignature: Int = 0
    private var lastPostProcessSignature: Int = 0
    private var destroyed = false

    companion object {
        fun create(cacheDir: File): FilamentSession {
            val engine = Engine.create()
            val filamentRenderer = engine.createRenderer()
            val filamentScene = engine.createScene()
            val view = engine.createView()
            val cameraEntity = EntityManager.get().create()
            val filamentCamera = engine.createCamera(cameraEntity)

            view.scene = filamentScene
            view.camera = filamentCamera

            val materialProvider = UbershaderProvider(engine)
            val assetLoader = AssetLoader(engine, materialProvider, EntityManager.get())
            val resourceLoader = ResourceLoader(engine)
            val tempGlb = File(cacheDir, "rublend_filament_stage.glb")

            return FilamentSession(
                engine = engine,
                filamentRenderer = filamentRenderer,
                filamentScene = filamentScene,
                view = view,
                cameraEntity = cameraEntity,
                filamentCamera = filamentCamera,
                materialProvider = materialProvider,
                assetLoader = assetLoader,
                resourceLoader = resourceLoader,
                tempGlbFile = tempGlb
            )
        }
    }

    fun syncSceneIfNeeded(scene: StudioScene) {
        if (destroyed) return
        val sig = computeGeometrySignature(scene)
        if (sig == lastGeometrySignature && currentAsset != null) return
        lastGeometrySignature = sig

        runCatching {
            ModelExchange.exportGlb(scene, tempGlbFile)
            val glbBytes = tempGlbFile.readBytes()
            if (glbBytes.isEmpty()) return

            currentAsset?.let { oldAsset ->
                filamentScene.removeEntities(oldAsset.entities)
                assetLoader.destroyAsset(oldAsset)
                currentAsset = null
            }

            val asset = assetLoader.createAsset(ByteBuffer.wrap(glbBytes))
            if (asset != null) {
                resourceLoader.loadResources(asset)
                asset.releaseSourceData()
                filamentScene.addEntities(asset.entities)
                currentAsset = asset
            }
        }.onFailure { err ->
            Log.w(FILAMENT_TAG, "Skipped malformed mesh during GLB sync: ${err.message}")
        }
    }

    fun syncLightsAndEnvironmentIfNeeded(scene: StudioScene) {
        if (destroyed) return
        val sig = computeLightEnvSignature(scene)
        if (sig == lastLightEnvSignature && currentIndirectLight != null && currentSkybox != null) return
        lastLightEnvSignature = sig

        runCatching {
            // Destroy previous light entities cleanly
            for (entity in activeLightEntities) {
                filamentScene.removeEntity(entity)
                engine.destroyEntity(entity)
                EntityManager.get().destroy(entity)
            }
            activeLightEntities.clear()

            val visibleLights = scene.nodes.filter { it.visible && it.type == NodeType.LIGHT && it.light != null }
            var directLightCount = 0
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
                            .build(engine, entity)
                    }
                    LightKind.HEMISPHERE -> Unit
                }

                filamentScene.addEntity(entity)
                activeLightEntities.add(entity)
                directLightCount++
            }

            // Fallback studio key light if scene has no directional/point/spot/area lights
            if (directLightCount == 0) {
                val fallbackEntity = EntityManager.get().create()
                LightManager.Builder(LightManager.Type.DIRECTIONAL)
                    .color(1.0f, 0.98f, 0.95f)
                    .intensity(85_000f)
                    .direction(-0.48f, -0.78f, -0.40f)
                    .castShadows(true)
                    .build(engine, fallbackEntity)
                filamentScene.addEntity(fallbackEntity)
                activeLightEntities.add(fallbackEntity)
            }

            // 3-Band Spherical Harmonics IndirectLight (27 floats = 9 RGB bands)
            val (skyRgb, groundRgb) = presetEnvironmentRgb(scene.postProcess.environmentPreset)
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

            val iblIntensity = (28_000f * scene.postProcess.ambientIntensity.coerceAtLeast(0.05f)) +
                (hemiWeight * 10_000f)
            val newIbl = IndirectLight.Builder()
                .irradiance(3, shBands)
                .intensity(iblIntensity)
                .build(engine)
            filamentScene.indirectLight = newIbl
            currentIndirectLight?.let { old -> engine.destroyIndirectLight(old) }
            currentIndirectLight = newIbl

            // Skybox color synced to scene background & subtle hemisphere tint
            val bgR = scene.backgroundColor.getOrElse(0) { 0.11f }.coerceIn(0f, 1f)
            val bgG = scene.backgroundColor.getOrElse(1) { 0.12f }.coerceIn(0f, 1f)
            val bgB = scene.backgroundColor.getOrElse(2) { 0.15f }.coerceIn(0f, 1f)
            val skyBoxR = if (hemiWeight > 0f) (bgR * 0.78f + mixSkyR * 0.22f).coerceIn(0f, 1f) else bgR
            val skyBoxG = if (hemiWeight > 0f) (bgG * 0.78f + mixSkyG * 0.22f).coerceIn(0f, 1f) else bgG
            val skyBoxB = if (hemiWeight > 0f) (bgB * 0.78f + mixSkyB * 0.22f).coerceIn(0f, 1f) else bgB

            val newSkybox = Skybox.Builder()
                .color(skyBoxR, skyBoxG, skyBoxB, 1.0f)
                .build(engine)
            filamentScene.skybox = newSkybox
            currentSkybox?.let { old -> engine.destroySkybox(old) }
            currentSkybox = newSkybox
        }.onFailure { err ->
            Log.w(FILAMENT_TAG, "Failed updating Filament lights/IBL: ${err.message}")
        }
    }

    fun syncPostProcessIfNeeded(pp: PostProcessSettings) {
        if (destroyed) return
        val sig = pp.hashCode()
        if (sig == lastPostProcessSignature && currentColorGrading != null) return
        lastPostProcessSignature = sig

        runCatching {
            view.isPostProcessingEnabled = pp.enabled

            val toneMapper: ToneMapper = when (pp.toneMapping) {
                ToneMappingMode.ACES_FILMIC -> ToneMapper.ACES()
                ToneMappingMode.AGX -> ToneMapper.Agx()
                ToneMappingMode.FILMIC -> ToneMapper.Filmic()
                ToneMappingMode.LINEAR -> ToneMapper.Linear()
            }
            val newGrading = ColorGrading.Builder()
                .toneMapper(toneMapper)
                .exposure(pp.exposure)
                .contrast(pp.contrast)
                .saturation(pp.saturation)
                .whiteBalance(pp.temperature, 0f)
                .build(engine)
            view.colorGrading = newGrading
            currentColorGrading?.let { old -> engine.destroyColorGrading(old) }
            currentColorGrading = newGrading

            view.bloomOptions = view.bloomOptions.apply {
                enabled = pp.bloomEnabled
                strength = pp.bloomStrength
                threshold = pp.bloomThreshold
            }
            view.ambientOcclusionOptions = view.ambientOcclusionOptions.apply {
                enabled = pp.ssaoEnabled
                radius = pp.ssaoRadius
                intensity = pp.ssaoIntensity
            }
            view.vignetteOptions = view.vignetteOptions.apply {
                enabled = pp.vignetteEnabled
                midPoint = 0.5f
                roundness = 0.5f
                feather = 0.5f
                color = floatArrayOf(0f, 0f, 0f, pp.vignetteStrength)
            }
            view.fogOptions = view.fogOptions.apply {
                enabled = pp.fogEnabled
                density = pp.fogDensity
                distance = pp.fogDistance
                color = pp.fogColor.copyOf(3)
            }
            view.antiAliasing = if (pp.fxaaEnabled) View.AntiAliasing.FXAA else View.AntiAliasing.NONE
            view.dithering = if (pp.ditheringEnabled) View.Dithering.TEMPORAL else View.Dithering.NONE
        }.onFailure { err ->
            Log.w(FILAMENT_TAG, "Failed applying Filament PostProcessSettings: ${err.message}")
        }
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        runCatching {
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

    private fun computeGeometrySignature(scene: StudioScene): Int {
        var h = scene.nodes.size * 31
        for (node in scene.nodes) {
            if (!node.visible || node.type != NodeType.MESH) continue
            h = h * 31 + node.id.hashCode()
            h = h * 31 + (node.parentId?.hashCode() ?: 0)
            h = h * 31 + node.transform.position.x.toBits()
            h = h * 31 + node.transform.position.y.toBits()
            h = h * 31 + node.transform.position.z.toBits()
            h = h * 31 + node.transform.rotationDeg.x.toBits()
            h = h * 31 + node.transform.rotationDeg.y.toBits()
            h = h * 31 + node.transform.rotationDeg.z.toBits()
            h = h * 31 + node.transform.scale.x.toBits()
            h = h * 31 + node.transform.scale.y.toBits()
            h = h * 31 + node.transform.scale.z.toBits()
            h = h * 31 + node.material.hashCode()
            val mesh = node.mesh
            if (mesh != null) {
                h = h * 31 + mesh.vertices.size
                h = h * 31 + mesh.indices.size
                val step = max(1, mesh.vertices.size / 16)
                var i = 0
                while (i < mesh.vertices.size) {
                    h = h * 31 + mesh.vertices[i].toBits()
                    i += step
                }
            }
        }
        return h
    }

    private fun computeLightEnvSignature(scene: StudioScene): Int {
        var h = scene.backgroundColor.contentHashCode()
        h = h * 31 + scene.postProcess.ambientIntensity.toBits()
        h = h * 31 + scene.postProcess.environmentPreset.ordinal
        for (node in scene.nodes) {
            if (!node.visible || node.type != NodeType.LIGHT) continue
            h = h * 31 + node.id.hashCode()
            h = h * 31 + node.transform.hashCode()
            h = h * 31 + (node.light?.hashCode() ?: 0)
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

private fun DrawScope.drawFilamentFloorGrid(vp: Mat4, width: Float, height: Float) {
    val halfExtent = 12
    val minorColor = Color(0x30586274)
    val majorColor = Color(0x557A869A)
    val xAxisColor = Color(0xD8EB4040)
    val zAxisColor = Color(0xD83D85F5)

    for (i in -halfExtent..halfExtent) {
        val isMajor = (i % 5 == 0)
        // Line parallel to Z (constant X = i)
        val zColor = when {
            i == 0 -> zAxisColor
            isMajor -> majorColor
            else -> minorColor
        }
        val zStroke = if (i == 0) 2.2f else if (isMajor) 1.4f else 1.0f
        drawProjectedSegment(
            Vec3(i.toFloat(), 0f, -halfExtent.toFloat()),
            Vec3(i.toFloat(), 0f, halfExtent.toFloat()),
            vp, width, height, zColor, zStroke
        )

        // Line parallel to X (constant Z = i)
        val xColor = when {
            i == 0 -> xAxisColor
            isMajor -> majorColor
            else -> minorColor
        }
        val xStroke = if (i == 0) 2.2f else if (isMajor) 1.4f else 1.0f
        drawProjectedSegment(
            Vec3(-halfExtent.toFloat(), 0f, i.toFloat()),
            Vec3(halfExtent.toFloat(), 0f, i.toFloat()),
            vp, width, height, xColor, xStroke
        )
    }
}

private fun DrawScope.drawSelectedOutlineOverlay(
    scene: StudioScene,
    node: SceneNode,
    vp: Mat4,
    eye: Vec3,
    width: Float,
    height: Float,
    outlineColor: Color,
    strokeWidth: Float
) {
    val world = scene.getWorldMatrix(node.id)
    val mesh = node.mesh

    if (node.type == NodeType.MESH && mesh != null && mesh.vertexCount > 0 && mesh.triangleCount > 0) {
        // Draw true silhouette edges for interactive meshes; fall back to OBB for dense sculpts
        if (mesh.triangleCount <= 6000) {
            val vCount = mesh.vertexCount
            val worldVerts = Array(vCount) { idx ->
                val b = idx * 3
                world.transformPoint(Vec3(mesh.vertices[b], mesh.vertices[b + 1], mesh.vertices[b + 2]))
            }
            val edgeFrontMask = HashMap<Long, Int>(mesh.triangleCount * 2)
            var t = 0
            while (t + 2 < mesh.indices.size) {
                val i0 = mesh.indices[t]
                val i1 = mesh.indices[t + 1]
                val i2 = mesh.indices[t + 2]
                t += 3
                if (i0 !in 0 until vCount || i1 !in 0 until vCount || i2 !in 0 until vCount) continue

                val p0 = worldVerts[i0]
                val p1 = worldVerts[i1]
                val p2 = worldVerts[i2]
                val normal = (p1 - p0).cross(p2 - p0)
                val center = (p0 + p1 + p2) * (1f / 3f)
                val frontBit = if (normal.dot(eye - center) >= 0f) 1 else 2

                recordSilhouetteEdge(edgeFrontMask, i0, i1, frontBit)
                recordSilhouetteEdge(edgeFrontMask, i1, i2, frontBit)
                recordSilhouetteEdge(edgeFrontMask, i2, i0, frontBit)
            }

            var drawn = 0
            for ((key, mask) in edgeFrontMask) {
                if (mask == 3 || mask == 1 && edgeFrontMask.size < 24) {
                    val a = (key ushr 32).toInt()
                    val b = (key and 0xFFFFFFFFL).toInt()
                    val pa = projectWorldToCanvas(worldVerts[a], vp, width, height) ?: continue
                    val pb = projectWorldToCanvas(worldVerts[b], vp, width, height) ?: continue
                    drawLine(
                        color = outlineColor,
                        start = pa,
                        end = pb,
                        strokeWidth = strokeWidth,
                        cap = StrokeCap.Round
                    )
                    drawn++
                }
            }
            if (drawn > 0) return
        }

        // Crisp world-space oriented bounding box wireframe fallback
        val aabb = mesh.computeAABB()
        val mn = aabb.min
        val mx = aabb.max
        val corners = arrayOf(
            world.transformPoint(Vec3(mn.x, mn.y, mn.z)),
            world.transformPoint(Vec3(mx.x, mn.y, mn.z)),
            world.transformPoint(Vec3(mx.x, mx.y, mn.z)),
            world.transformPoint(Vec3(mn.x, mx.y, mn.z)),
            world.transformPoint(Vec3(mn.x, mn.y, mx.z)),
            world.transformPoint(Vec3(mx.x, mn.y, mx.z)),
            world.transformPoint(Vec3(mx.x, mx.y, mx.z)),
            world.transformPoint(Vec3(mn.x, mx.y, mx.z))
        )
        val edges = arrayOf(
            0 to 1, 1 to 2, 2 to 3, 3 to 0,
            4 to 5, 5 to 6, 6 to 7, 7 to 4,
            0 to 4, 1 to 5, 2 to 6, 3 to 7
        )
        for ((a, b) in edges) {
            drawProjectedSegment(corners[a], corners[b], vp, width, height, outlineColor, strokeWidth)
        }
    } else {
        // Non-mesh node selection ring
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

private fun recordSilhouetteEdge(map: HashMap<Long, Int>, a: Int, b: Int, bit: Int) {
    val lo = min(a, b)
    val hi = max(a, b)
    val key = (lo.toLong() shl 32) or (hi.toLong() and 0xFFFFFFFFL)
    val prev = map[key] ?: 0
    map[key] = prev or bit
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

        // Soft halo + crisp core bulb
        drawCircle(color = tint.copy(alpha = 0.24f), radius = 16f, center = center)
        drawCircle(color = tint, radius = 6.5f, center = center)
        drawCircle(
            color = if (isSelected) outlineColor else tint.copy(alpha = 0.85f),
            radius = if (isSelected) 15f else 11f,
            center = center,
            style = Stroke(width = if (isSelected) 2.6f else 1.6f)
        )

        // Radiating rays around the light icon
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
    height: Float
) {
    val world = scene.getWorldMatrix(node.id)
    val origin = Vec3(world.m[12], world.m[13], world.m[14])
    val scale = renderer.computeGizmoWorldScale(origin)
    val origin2d = projectWorldToCanvas(origin, vp, width, height) ?: return

    val axes = arrayOf(Vec3.UNIT_X, Vec3.UNIT_Y, Vec3.UNIT_Z)
    val colors = arrayOf(
        Color(0xFFF23D3D), // X Red
        Color(0xFF3DE057), // Y Green
        Color(0xFF3D8AFA)  // Z Blue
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
                drawArrowhead(origin2d, tip2d, col)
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
                val segments = 36
                var prev: Offset? = null
                for (s in 0..segments) {
                    val a = (2.0 * PI * s / segments).toFloat()
                    val pt3d = origin + (u * (cos(a) * scale)) + (v * (sin(a) * scale))
                    val pt2d = projectWorldToCanvas(pt3d, vp, width, height)
                    if (prev != null && pt2d != null) {
                        drawLine(
                            color = col,
                            start = prev,
                            end = pt2d,
                            strokeWidth = if (axis == activeAxis) 4.8f else 3.2f,
                            cap = StrokeCap.Round
                        )
                    }
                    prev = pt2d
                }
            }
            GizmoTool.SELECT -> Unit
        }
    }
}

private fun DrawScope.drawArrowhead(start: Offset, tip: Offset, color: Color) {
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

    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(left.x, left.y)
        lineTo(right.x, right.y)
        close()
    }
    drawPath(path = path, color = color)
}

private fun DrawScope.drawProjectedSegment(
    a: Vec3,
    b: Vec3,
    vp: Mat4,
    width: Float,
    height: Float,
    color: Color,
    strokeWidth: Float
) {
    val pa = projectWorldToCanvas(a, vp, width, height) ?: return
    val pb = projectWorldToCanvas(b, vp, width, height) ?: return
    drawLine(
        color = color,
        start = pa,
        end = pb,
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round
    )
}
