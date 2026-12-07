package com.logosforgestudios.rublend.ui.studio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logosforgestudios.rublend.engine.math.AABB
import com.logosforgestudios.rublend.engine.math.Vec3
import com.logosforgestudios.rublend.engine.render.ViewportRenderer
import com.logosforgestudios.rublend.engine.render.ViewportView
import com.logosforgestudios.rublend.engine.scene.GizmoTool
import com.logosforgestudios.rublend.engine.scene.InteractionMode
import com.logosforgestudios.rublend.engine.scene.ShadingMode
import com.logosforgestudios.rublend.engine.scene.StudioSettings
import kotlinx.coroutines.delay

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    settings: StudioSettings = StudioSettings(),
    onSettingsChanged: (StudioSettings) -> Unit = {},
    onBackToHub: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val renderer = remember { ViewportRenderer() }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(settings) {
        viewModel.applySettings(settings)
    }

    // Auto-dismiss status toast after a short delay
    LaunchedEffect(state.statusMessage) {
        if (!state.statusMessage.isNullOrBlank()) {
            delay(3200L)
            viewModel.clearStatusMessage()
        }
    }

    val isEditMode = state.interactionMode == InteractionMode.EDIT_VERTEX ||
        state.interactionMode == InteractionMode.EDIT_EDGE ||
        state.interactionMode == InteractionMode.EDIT_FACE

    val sceneStats = remember(state.scene.nodes, state.sceneVersion) {
        var verts = 0
        var tris = 0
        for (node in state.scene.nodes) {
            if (node.visible && node.mesh != null) {
                verts += node.mesh.vertexCount
                tris += node.mesh.triangleCount
            }
        }
        verts to tris
    }

    val onFrameCamera: () -> Unit = {
        val selected = state.selectedNodeId?.let { id -> state.scene.findNode(id) }
        val mesh = selected?.mesh
        if (selected != null && mesh != null) {
            val localAabb = mesh.computeAABB()
            val pos = selected.transform.position
            val scl = selected.transform.scale
            val worldMin = Vec3(
                pos.x + localAabb.min.x * scl.x,
                pos.y + localAabb.min.y * scl.y,
                pos.z + localAabb.min.z * scl.z
            )
            val worldMax = Vec3(
                pos.x + localAabb.max.x * scl.x,
                pos.y + localAabb.max.y * scl.y,
                pos.z + localAabb.max.z * scl.z
            )
            renderer.camera.frameAABB(AABB(worldMin, worldMax))
        } else {
            renderer.camera.reset()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Material You Top Studio Bar
            StudioTopBar(
                projectName = state.scene.metadata.name,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                shadingMode = state.shadingMode,
                showTimeline = state.timelineExpanded,
                showInspector = state.inspectorExpanded,
                onBackToHub = onBackToHub,
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onSelectShading = { viewModel.setShadingMode(it) },
                onOpenAddDialog = { showAddDialog = true },
                onOpenExportDialog = { showExportDialog = true },
                onSave = { viewModel.saveProject() },
                onOpenSettings = { showSettingsDialog = true },
                onToggleTimeline = { viewModel.toggleTimeline() },
                onToggleInspector = { viewModel.toggleInspector() }
            )

            // Main Workspace Row: Left Tool Rail | Center Viewport + Bottom Timeline | Right Inspector
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // Left Expressive M3 Tool Rail
                StudioToolRail(
                    gizmoTool = state.gizmoTool,
                    interactionMode = state.interactionMode,
                    showGrid = state.showGrid,
                    onSelectGizmo = { viewModel.setGizmoTool(it) },
                    onSelectMode = { viewModel.setInteractionMode(it) },
                    onToggleGrid = { viewModel.toggleGrid() },
                    onFrameCamera = onFrameCamera
                )

                // Fixed-size 3D Viewport Host with GPU-composited sliding overlays
                // Keeping ViewportView at a constant size prevents surface reallocation
                // on every animation frame, delivering butter-smooth 60-120fps motion.
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                ) {
                    ViewportView(
                        scene = state.scene,
                        selectedNodeId = state.selectedNodeId,
                        shadingMode = state.shadingMode,
                        interactionMode = state.interactionMode,
                        gizmoTool = state.gizmoTool,
                        showGrid = state.showGrid,
                        renderer = renderer,
                        settings = settings,
                        modifier = Modifier.fillMaxSize(),
                        onFpsUpdate = { viewModel.setRenderFps(it) },
                        onSelectNode = { viewModel.selectNode(it) },
                        onGizmoDrag = { axis, delta, _ -> viewModel.applyGizmoDelta(axis, delta) },
                        onGizmoDragEnd = { viewModel.commitGizmoDrag() },
                        onSculptStroke = { _, worldHitPos -> viewModel.applySculptAt(worldHitPos) },
                        onSculptStrokeEnd = { viewModel.commitSculptStroke() }
                    )

                    // Top-Left Floating Live Stats & Mode Pill
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (settings.showStatsOverlay) {
                            ViewportStatsChip(
                                fps = state.renderFps,
                                vertexCount = sceneStats.first,
                                triangleCount = sceneStats.second
                            )
                        }

                        AnimatedContent(
                            targetState = state.interactionMode,
                            transitionSpec = {
                                (fadeIn(tween(160)) + slideInVertically { -it / 2 })
                                    .togetherWith(fadeOut(tween(120)))
                            },
                            label = "modeBadge"
                        ) { mode ->
                            ModeHudBadge(mode = mode)
                        }
                    }

                    // Top-Center Floating Status Toast Pill
                    androidx.compose.animation.AnimatedVisibility(
                        visible = !state.statusMessage.isNullOrBlank(),
                        enter = fadeIn(tween(160)) + slideInVertically { -it },
                        exit = fadeOut(tween(180)) + slideOutVertically { -it },
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                    ) {
                        StatusToastPill(message = state.statusMessage.orEmpty())
                    }

                    // Bottom-Center Contextual Edit-Mode Action Bar
                    val editBarBottomPad by animateDpAsState(
                        targetValue = if (state.timelineExpanded) 160.dp else 12.dp,
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        label = "editBarBottomPad"
                    )
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isEditMode,
                        enter = fadeIn(tween(180)) + slideInVertically(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) { it },
                        exit = fadeOut(tween(150)) + slideOutVertically { it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = editBarBottomPad, start = 12.dp, end = 12.dp)
                    ) {
                        EditModeActionBar(
                            interactionMode = state.interactionMode,
                            onSelectSubMode = { viewModel.setInteractionMode(it) },
                            onMeshOp = { op -> viewModel.runMeshOp(op) }
                        )
                    }

                    // Bottom Sliding Timeline Drawer (GPU-composited translationY + alpha)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.timelineExpanded,
                        enter = slideInVertically(
                            initialOffsetY = { it },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeIn(tween(150)),
                        exit = slideOutVertically(
                            targetOffsetY = { it },
                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                        ) + fadeOut(tween(140)),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(152.dp)
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 2.dp,
                            shadowElevation = 6.dp
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )
                                TimelinePanel(
                                    state = state,
                                    viewModel = viewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    // Right Sliding Inspector Drawer (GPU-composited translationX + alpha)
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.inspectorExpanded,
                        enter = slideInHorizontally(
                            initialOffsetX = { it },
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        ) + fadeIn(tween(150)),
                        exit = slideOutHorizontally(
                            targetOffsetX = { it },
                            animationSpec = tween(180, easing = FastOutSlowInEasing)
                        ) + fadeOut(tween(140)),
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .width(292.dp)
                            .fillMaxHeight()
                    ) {
                        Surface(
                            modifier = Modifier.fillMaxSize(),
                            shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            tonalElevation = 2.dp,
                            shadowElevation = 8.dp
                        ) {
                            Row(modifier = Modifier.fillMaxSize()) {
                                VerticalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                )
                                InspectorPanel(
                                    state = state,
                                    viewModel = viewModel,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddObjectDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { typeId -> viewModel.addPrimitive(typeId) },
            onAddCustomPart = { name, shape, width, height, depth, segments, wallThickness ->
                viewModel.addCustomPart(
                    name = name,
                    shape = shape,
                    width = width,
                    height = height,
                    depth = depth,
                    segments = segments,
                    wallThickness = wallThickness
                )
            }
        )
    }

    if (showExportDialog) {
        ExportRenderDialog(
            onDismiss = { showExportDialog = false },
            onExport = { formatId -> viewModel.exportScene(formatId) },
            onRenderPng = {
                renderer.requestRenderPng { bitmap ->
                    viewModel.saveRenderedBitmap(bitmap)
                }
            }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            settings = settings,
            onSettingsChanged = onSettingsChanged,
            onDismiss = { showSettingsDialog = false }
        )
    }
}

@Composable
private fun StudioTopBar(
    projectName: String,
    canUndo: Boolean,
    canRedo: Boolean,
    shadingMode: ShadingMode,
    showTimeline: Boolean,
    showInspector: Boolean,
    onBackToHub: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectShading: (ShadingMode) -> Unit,
    onOpenAddDialog: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onSave: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleTimeline: () -> Unit,
    onToggleInspector: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Back to Hub
                IconButton(
                    onClick = onBackToHub,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Hub",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }

                // Project Name
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 4.dp)
                )

                VerticalDivider(
                    modifier = Modifier
                        .height(22.dp)
                        .padding(horizontal = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                // Undo / Redo
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(22.dp)
                        .padding(horizontal = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                // Shading Mode Segmented Pills
                ShadingSegmentedPills(
                    selected = shadingMode,
                    onSelect = onSelectShading
                )

                Spacer(modifier = Modifier.width(6.dp))

                // + Add Tonal Button
                FilledTonalButton(
                    onClick = onOpenAddDialog,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Export / Render Button
                Surface(
                    onClick = onOpenExportDialog,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.height(32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = "Export / Render",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Export / Render",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Save Button
                Surface(
                    onClick = onSave,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.height(32.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = "Save Project",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                VerticalDivider(
                    modifier = Modifier
                        .height(22.dp)
                        .padding(horizontal = 2.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                // Studio Settings
                IconButton(
                    onClick = onOpenSettings,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Studio Settings",
                        modifier = Modifier.size(18.dp)
                    )
                }

                // Timeline Toggle
                TopBarToggleIcon(
                    icon = Icons.Rounded.Timeline,
                    contentDescription = "Toggle Timeline",
                    active = showTimeline,
                    onClick = onToggleTimeline
                )

                // Inspector Toggle
                TopBarToggleIcon(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Toggle Inspector",
                    active = showInspector,
                    onClick = onToggleInspector
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun TopBarToggleIcon(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        label = "topToggleBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (active) {
            MaterialTheme.colorScheme.onPrimaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        label = "topToggleFg"
    )

    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = containerColor,
            contentColor = contentColor
        ),
        modifier = Modifier.size(32.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp)
        )
    }
}

private data class ShadingPillSpec(
    val mode: ShadingMode,
    val label: String
)

private val SHADING_PILLS = listOf(
    ShadingPillSpec(ShadingMode.PBR, "PBR"),
    ShadingPillSpec(ShadingMode.SOLID, "Solid"),
    ShadingPillSpec(ShadingMode.MATCAP, "MatCap"),
    ShadingPillSpec(ShadingMode.WIREFRAME, "Wire")
)

@Composable
private fun ShadingSegmentedPills(
    selected: ShadingMode,
    onSelect: (ShadingMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SHADING_PILLS.forEach { spec ->
                val isSelected = selected == spec.mode
                val bg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    label = "shadingPillBg"
                )
                val fg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "shadingPillFg"
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .clickable { onSelect(spec.mode) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = spec.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = fg,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

private data class ToolRailItem(
    val label: String,
    val icon: ImageVector
)

@Composable
private fun StudioToolRail(
    gizmoTool: GizmoTool,
    interactionMode: InteractionMode,
    showGrid: Boolean,
    onSelectGizmo: (GizmoTool) -> Unit,
    onSelectMode: (InteractionMode) -> Unit,
    onToggleGrid: () -> Unit,
    onFrameCamera: () -> Unit
) {
    val isEditMode = interactionMode == InteractionMode.EDIT_VERTEX ||
        interactionMode == InteractionMode.EDIT_EDGE ||
        interactionMode == InteractionMode.EDIT_FACE

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
        modifier = Modifier
            .width(64.dp)
            .fillMaxHeight()
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Gizmo Tools Section
                RailSectionLabel("TOOLS")

                RailActionButton(
                    item = ToolRailItem("Select", Icons.Rounded.NearMe),
                    selected = gizmoTool == GizmoTool.SELECT,
                    useSecondaryAccent = false,
                    onClick = { onSelectGizmo(GizmoTool.SELECT) }
                )
                RailActionButton(
                    item = ToolRailItem("Move", Icons.Rounded.OpenWith),
                    selected = gizmoTool == GizmoTool.MOVE,
                    useSecondaryAccent = false,
                    onClick = { onSelectGizmo(GizmoTool.MOVE) }
                )
                RailActionButton(
                    item = ToolRailItem("Rotate", Icons.Rounded.Autorenew),
                    selected = gizmoTool == GizmoTool.ROTATE,
                    useSecondaryAccent = false,
                    onClick = { onSelectGizmo(GizmoTool.ROTATE) }
                )
                RailActionButton(
                    item = ToolRailItem("Scale", Icons.Rounded.OpenInFull),
                    selected = gizmoTool == GizmoTool.SCALE,
                    useSecondaryAccent = false,
                    onClick = { onSelectGizmo(GizmoTool.SCALE) }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                // Interaction Mode Switcher
                RailSectionLabel("MODE")

                RailActionButton(
                    item = ToolRailItem("Object", Icons.Rounded.ViewInAr),
                    selected = interactionMode == InteractionMode.OBJECT,
                    useSecondaryAccent = true,
                    onClick = { onSelectMode(InteractionMode.OBJECT) }
                )
                RailActionButton(
                    item = ToolRailItem("Edit", Icons.Rounded.Edit),
                    selected = isEditMode,
                    useSecondaryAccent = true,
                    onClick = {
                        if (!isEditMode) {
                            onSelectMode(InteractionMode.EDIT_FACE)
                        }
                    }
                )
                RailActionButton(
                    item = ToolRailItem("Sculpt", Icons.Rounded.Brush),
                    selected = interactionMode == InteractionMode.SCULPT,
                    useSecondaryAccent = true,
                    onClick = { onSelectMode(InteractionMode.SCULPT) }
                )
                RailActionButton(
                    item = ToolRailItem("Pose", Icons.Rounded.AccessibilityNew),
                    selected = interactionMode == InteractionMode.POSE,
                    useSecondaryAccent = true,
                    onClick = { onSelectMode(InteractionMode.POSE) }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp, horizontal = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                )

                // Viewport Helpers: Grid & Frame Camera
                RailActionButton(
                    item = ToolRailItem("Grid", if (showGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff),
                    selected = showGrid,
                    useSecondaryAccent = false,
                    onClick = onToggleGrid
                )
                RailActionButton(
                    item = ToolRailItem("Frame", Icons.Rounded.CenterFocusStrong),
                    selected = false,
                    useSecondaryAccent = false,
                    onClick = onFrameCamera
                )
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        }
    }
}

@Composable
private fun RailSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.6.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        modifier = Modifier.padding(vertical = 2.dp)
    )
}

@Composable
private fun RailActionButton(
    item: ToolRailItem,
    selected: Boolean,
    useSecondaryAccent: Boolean,
    onClick: () -> Unit
) {
    val activeBg = if (useSecondaryAccent) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val activeFg = if (useSecondaryAccent) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    val containerColor by animateColorAsState(
        targetValue = if (selected) activeBg else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "railBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "railFg"
    )

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp)
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = item.label,
            tint = contentColor,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = item.label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Clip
        )
    }
}

@Composable
private fun ViewportStatsChip(
    fps: Int,
    vertexCount: Int,
    triangleCount: Int
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiary)
            )
            Text(
                text = "${fps} FPS",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "•",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${formatCompactCount(vertexCount)} verts",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "•",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${formatCompactCount(triangleCount)} tris",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ModeHudBadge(mode: InteractionMode) {
    val label = when (mode) {
        InteractionMode.OBJECT -> "Object Mode"
        InteractionMode.EDIT_VERTEX -> "Edit • Vertex"
        InteractionMode.EDIT_EDGE -> "Edit • Edge"
        InteractionMode.EDIT_FACE -> "Edit • Face"
        InteractionMode.SCULPT -> "Sculpt Mode"
        InteractionMode.POSE -> "Pose Mode"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun StatusToastPill(message: String) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.92f),
        tonalElevation = 4.dp
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

private data class EditActionSpec(
    val opId: String,
    val label: String
)

private val EDIT_MODE_ACTIONS = listOf(
    EditActionSpec("extrude", "Extrude"),
    EditActionSpec("inset", "Inset"),
    EditActionSpec("subdivide", "Subdivide"),
    EditActionSpec("bevel", "Bevel"),
    EditActionSpec("mirrorx", "Mirror"),
    EditActionSpec("smooth", "Smooth")
)

@Composable
private fun EditModeActionBar(
    interactionMode: InteractionMode,
    onSelectSubMode: (InteractionMode) -> Unit,
    onMeshOp: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Sub-element selection pills (Vert / Edge / Face)
            val subModes = listOf(
                InteractionMode.EDIT_VERTEX to "Vert",
                InteractionMode.EDIT_EDGE to "Edge",
                InteractionMode.EDIT_FACE to "Face"
            )
            subModes.forEach { (subMode, label) ->
                val active = interactionMode == subMode
                Surface(
                    onClick = { onSelectSubMode(subMode) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    }
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }

            VerticalDivider(
                modifier = Modifier.height(20.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            // Mesh Operations: Extrude, Inset, Subdivide, Bevel, Mirror, Smooth
            EDIT_MODE_ACTIONS.forEach { action ->
                Surface(
                    onClick = { onMeshOp(action.opId) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                ) {
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1_000_000 -> String.format("%.1fM", count / 1_000_000f)
    count >= 1_000 -> String.format("%.1fk", count / 1_000f)
    else -> count.toString()
}
