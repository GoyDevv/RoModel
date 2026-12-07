package com.logosforgestudios.romodel.ui.studio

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Grid4x4
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.GridOff
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.logosforgestudios.romodel.engine.math.AABB
import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.render.ViewportRenderer
import com.logosforgestudios.romodel.engine.render.ViewportView
import com.logosforgestudios.romodel.engine.scene.GizmoTool
import com.logosforgestudios.romodel.engine.scene.InteractionMode
import com.logosforgestudios.romodel.engine.scene.ShadingMode
import com.logosforgestudios.romodel.ui.theme.RoModelIcons
import com.logosforgestudios.romodel.engine.scene.StudioSettings
import kotlinx.coroutines.delay

@Composable
fun StudioScreen(
    viewModel: StudioViewModel,
    settings: StudioSettings = StudioSettings(),
    onSettingsChanged: (StudioSettings) -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onBackToHub: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val renderer = remember { ViewportRenderer() }
    var showAddDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showHierarchy by remember { mutableStateOf(true) }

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
        val scene = state.scene
        val selected = state.selectedNodeId?.let { id -> scene.findNode(id) }
        fun collectSubtree(rootId: String): List<com.logosforgestudios.romodel.engine.scene.SceneNode> {
            val result = ArrayList<com.logosforgestudios.romodel.engine.scene.SceneNode>()
            val queue = ArrayDeque<String>()
            queue.add(rootId)
            val visited = HashSet<String>()
            while (queue.isNotEmpty()) {
                val cid = queue.removeFirst()
                if (!visited.add(cid)) continue
                val n = scene.findNode(cid) ?: continue
                result.add(n)
                for (child in scene.getChildren(cid)) {
                    queue.add(child.id)
                }
            }
            return result
        }
        val targetNodes = if (selected != null) {
            collectSubtree(selected.id)
        } else {
            scene.nodes.filter { it.visible && it.type == com.logosforgestudios.romodel.engine.scene.NodeType.MESH }
        }
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        var foundBounds = false
        for (node in targetNodes) {
            val mesh = node.mesh ?: continue
            if (!node.visible || mesh.vertexCount <= 0) continue
            val localAabb = mesh.computeAABB()
            val world = scene.getWorldMatrix(node.id)
            val mn = localAabb.min
            val mx = localAabb.max
            val corners = arrayOf(
                Vec3(mn.x, mn.y, mn.z), Vec3(mx.x, mn.y, mn.z),
                Vec3(mx.x, mx.y, mn.z), Vec3(mn.x, mx.y, mn.z),
                Vec3(mn.x, mn.y, mx.z), Vec3(mx.x, mn.y, mx.z),
                Vec3(mx.x, mx.y, mx.z), Vec3(mn.x, mx.y, mx.z)
            )
            for (c in corners) {
                val wp = world.transformPoint(c)
                if (wp.x < minX) minX = wp.x
                if (wp.y < minY) minY = wp.y
                if (wp.z < minZ) minZ = wp.z
                if (wp.x > maxX) maxX = wp.x
                if (wp.y > maxY) maxY = wp.y
                if (wp.z > maxZ) maxZ = wp.z
                foundBounds = true
            }
        }
        if (foundBounds) {
            renderer.camera.frameAABB(AABB(Vec3(minX, minY, minZ), Vec3(maxX, maxY, maxZ)))
        } else if (selected != null) {
            val wp = scene.getWorldMatrix(selected.id).transformPoint(Vec3.ZERO)
            renderer.camera.frameAABB(AABB(wp - Vec3(0.6f, 0.6f, 0.6f), wp + Vec3(0.6f, 0.6f, 0.6f)))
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
                showGrid = state.showGrid,
                showTimeline = state.timelineExpanded,
                showHierarchy = showHierarchy,
                showInspector = state.inspectorExpanded,
                onBackToHub = onBackToHub,
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onSelectShading = { viewModel.setShadingMode(it) },
                onOpenAddDialog = { showAddDialog = true },
                onOpenExportDialog = { showExportDialog = true },
                onSave = { viewModel.saveProject() },
                onToggleGrid = { viewModel.toggleGrid() },
                onOpenSettings = onOpenSettings,
                onToggleTimeline = { viewModel.toggleTimeline() },
                onToggleHierarchy = { showHierarchy = !showHierarchy },
                onToggleInspector = { viewModel.toggleInspector() }
            )

            // Main 3-Pane Workspace: Left Hierarchy | Center 3D Viewport | Right Properties
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                // LEFT DOCKED HIERARCHY PANEL (220.dp wide, collapsible)
                AnimatedVisibility(
                    visible = showHierarchy,
                    enter = slideInHorizontally(
                        initialOffsetX = { -it },
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioNoBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ) + fadeIn(tween(150)),
                    exit = slideOutHorizontally(
                        targetOffsetX = { -it },
                        animationSpec = tween(180, easing = FastOutSlowInEasing)
                    ) + fadeOut(tween(140))
                ) {
                    Surface(
                        modifier = Modifier
                            .width(220.dp)
                            .fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            HierarchyExplorerPanel(
                                state = state,
                                viewModel = viewModel,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                            VerticalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                        }
                    }
                }

                // CENTER 3D VIEWPORT
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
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

                    // Top-Left Floating Mode Pill & Stats Chip
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ModeSelectorPill(
                            mode = state.interactionMode,
                            onSelectMode = { viewModel.setInteractionMode(it) }
                        )

                        if (settings.showStatsOverlay) {
                            ViewportStatsChip(
                                fps = state.renderFps,
                                vertexCount = sceneStats.first,
                                triangleCount = sceneStats.second
                            )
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

                    // Left-Edge Vertical Floating Tool Strip (Select, Move, Rotate, Scale, Snap)
                    FloatingToolRail(
                        gizmoTool = state.gizmoTool,
                        snapToGrid = state.snapToGrid,
                        onSelectGizmo = { viewModel.setGizmoTool(it) },
                        onToggleSnap = {
                            onSettingsChanged(settings.copy(snapToGrid = !state.snapToGrid))
                        },
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 10.dp)
                    )

                    // Right-Edge Vertical Floating Camera/View Strip (Frame, Reset 1:1, Grid, Post-FX)
                    FloatingCameraStrip(
                        showGrid = state.showGrid,
                        postFxActive = state.postProcessSelected ||
                            (state.inspectorExpanded && state.activeTab == InspectorTab.POST_FX),
                        onFrameCamera = onFrameCamera,
                        onResetCamera = { renderer.camera.reset() },
                        onToggleGrid = { viewModel.toggleGrid() },
                        onOpenPostFx = { viewModel.selectPostProcess() },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                    )

                    // Bottom-Center Floating Quick-Action Bar
                    val actionBarBottomPad by animateDpAsState(
                        targetValue = if (state.timelineExpanded) 160.dp else 12.dp,
                        animationSpec = tween(180, easing = FastOutSlowInEasing),
                        label = "actionBarBottomPad"
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = actionBarBottomPad, start = 12.dp, end = 12.dp)
                    ) {
                        if (isEditMode) {
                            EditModeActionBar(
                                interactionMode = state.interactionMode,
                                onSelectSubMode = { viewModel.setInteractionMode(it) },
                                onMeshOp = { op -> viewModel.runMeshOp(op) }
                            )
                        } else {
                            ObjectQuickActionBar(
                                hasSelection = state.selectedNodeId != null,
                                onDelete = { viewModel.deleteSelected() },
                                onAdd = { showAddDialog = true },
                                onDuplicate = { viewModel.duplicateSelected() }
                            )
                        }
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
                }

                // RIGHT DOCKED PROPERTIES PANEL (280.dp wide, collapsible)
                AnimatedVisibility(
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
                    ) + fadeOut(tween(140))
                ) {
                    Surface(
                        modifier = Modifier
                            .width(280.dp)
                            .fillMaxHeight(),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 1.dp
                    ) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            VerticalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            )
                            InspectorPanel(
                                state = state,
                                viewModel = viewModel,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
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

}

@Composable
private fun StudioTopBar(
    projectName: String,
    canUndo: Boolean,
    canRedo: Boolean,
    shadingMode: ShadingMode,
    showGrid: Boolean,
    showTimeline: Boolean,
    showHierarchy: Boolean,
    showInspector: Boolean,
    onBackToHub: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectShading: (ShadingMode) -> Unit,
    onOpenAddDialog: () -> Unit,
    onOpenExportDialog: () -> Unit,
    onSave: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleTimeline: () -> Unit,
    onToggleHierarchy: () -> Unit,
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
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Back to Hub
                IconButton(
                    onClick = onBackToHub,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Hub",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }

                // Project Name
                Text(
                    text = projectName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 2.dp)
                )

                VerticalDivider(
                    modifier = Modifier.height(22.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                // Undo / Redo
                IconButton(
                    onClick = onUndo,
                    enabled = canUndo,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = onRedo,
                    enabled = canRedo,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                        },
                        modifier = Modifier.size(20.dp)
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(22.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                // Shading Mode Segmented Pills with Icons
                ShadingSegmentedPills(
                    selected = shadingMode,
                    onSelect = onSelectShading
                )

                // + Add Tonal Button
                FilledTonalButton(
                    onClick = onOpenAddDialog,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Add",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                // Export Button
                Surface(
                    onClick = onOpenExportDialog,
                    shape = RoundedCornerShape(17.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = "Export",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Export",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // Save Button
                Surface(
                    onClick = onSave,
                    shape = RoundedCornerShape(17.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.height(34.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Save,
                            contentDescription = "Save Project",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Save",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                VerticalDivider(
                    modifier = Modifier.height(22.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                // Right-side clean icon buttons: Grid, Timeline, Hierarchy, Properties, Settings
                TopBarToggleIcon(
                    icon = if (showGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                    contentDescription = "Toggle Grid",
                    active = showGrid,
                    onClick = onToggleGrid
                )

                TopBarToggleIcon(
                    icon = Icons.Rounded.Timeline,
                    contentDescription = "Toggle Timeline",
                    active = showTimeline,
                    onClick = onToggleTimeline
                )

                TopBarToggleIcon(
                    icon = Icons.Rounded.AccountTree,
                    contentDescription = "Toggle Hierarchy",
                    active = showHierarchy,
                    onClick = onToggleHierarchy
                )

                TopBarToggleIcon(
                    icon = Icons.Rounded.Tune,
                    contentDescription = "Toggle Properties",
                    active = showInspector,
                    onClick = onToggleInspector
                )

                IconButton(
                    onClick = onOpenSettings,
                    colors = IconButtonDefaults.iconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Studio Settings",
                        modifier = Modifier.size(20.dp)
                    )
                }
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
        modifier = Modifier.size(34.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(20.dp)
        )
    }
}

private data class ShadingPillSpec(
    val mode: ShadingMode,
    val label: String,
    val icon: ImageVector
)

private val SHADING_PILLS = listOf(
    ShadingPillSpec(ShadingMode.PBR, "PBR", Icons.Rounded.AutoAwesome),
    ShadingPillSpec(ShadingMode.SOLID, "Solid", Icons.Rounded.ViewInAr),
    ShadingPillSpec(ShadingMode.MATCAP, "MatCap", Icons.Rounded.Contrast),
    ShadingPillSpec(ShadingMode.WIREFRAME, "Wire", Icons.Rounded.Grid4x4)
)

@Composable
private fun ShadingSegmentedPills(
    selected: ShadingMode,
    onSelect: (ShadingMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(17.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.height(34.dp)
    ) {
        Row(
            modifier = Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SHADING_PILLS.forEach { spec ->
                val isSelected = selected == spec.mode
                val bg by animateColorAsState(
                    targetValue = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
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

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(bg)
                        .clickable { onSelect(spec.mode) }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = spec.icon,
                        contentDescription = null,
                        tint = fg,
                        modifier = Modifier.size(14.dp)
                    )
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

@Composable
private fun ModeSelectorPill(
    mode: InteractionMode,
    onSelectMode: (InteractionMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    val (label, icon) = when (mode) {
        InteractionMode.OBJECT -> "Object" to Icons.Rounded.ViewInAr
        InteractionMode.EDIT_VERTEX,
        InteractionMode.EDIT_EDGE,
        InteractionMode.EDIT_FACE -> "Edit" to Icons.Rounded.Edit
        InteractionMode.SCULPT -> "Sculpt" to Icons.Rounded.Brush
        InteractionMode.POSE -> "Pose" to Icons.Rounded.AccessibilityNew
    }

    Box {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.90f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(start = 9.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Switch Mode",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            val modes = listOf(
                Triple(InteractionMode.OBJECT, "Object", Icons.Rounded.ViewInAr),
                Triple(InteractionMode.EDIT_FACE, "Edit", Icons.Rounded.Edit),
                Triple(InteractionMode.SCULPT, "Sculpt", Icons.Rounded.Brush),
                Triple(InteractionMode.POSE, "Pose", Icons.Rounded.AccessibilityNew)
            )
            modes.forEach { (targetMode, title, itemIcon) ->
                val isSelected = when (targetMode) {
                    InteractionMode.EDIT_FACE -> mode == InteractionMode.EDIT_VERTEX ||
                        mode == InteractionMode.EDIT_EDGE ||
                        mode == InteractionMode.EDIT_FACE
                    else -> mode == targetMode
                }
                DropdownMenuItem(
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = itemIcon,
                            contentDescription = null,
                            tint = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    onClick = {
                        expanded = false
                        onSelectMode(targetMode)
                    }
                )
            }
        }
    }
}

@Composable
private fun FloatingToolRail(
    gizmoTool: GizmoTool,
    snapToGrid: Boolean,
    onSelectGizmo: (GizmoTool) -> Unit,
    onToggleSnap: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FloatingRailIconButton(
                icon = Icons.Rounded.NearMe,
                contentDescription = "Select",
                selected = gizmoTool == GizmoTool.SELECT,
                onClick = { onSelectGizmo(GizmoTool.SELECT) }
            )
            FloatingRailIconButton(
                icon = RoModelIcons.GizmoMove,
                contentDescription = "Move",
                selected = gizmoTool == GizmoTool.MOVE,
                onClick = { onSelectGizmo(GizmoTool.MOVE) }
            )
            FloatingRailIconButton(
                icon = RoModelIcons.GizmoRotate,
                contentDescription = "Rotate",
                selected = gizmoTool == GizmoTool.ROTATE,
                onClick = { onSelectGizmo(GizmoTool.ROTATE) }
            )
            FloatingRailIconButton(
                icon = RoModelIcons.GizmoScale,
                contentDescription = "Scale",
                selected = gizmoTool == GizmoTool.SCALE,
                onClick = { onSelectGizmo(GizmoTool.SCALE) }
            )
            HorizontalDivider(
                modifier = Modifier
                    .width(24.dp)
                    .padding(vertical = 2.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
            FloatingRailIconButton(
                icon = Icons.Rounded.GpsFixed,
                contentDescription = "Snap to Grid",
                selected = snapToGrid,
                useSecondaryAccent = true,
                onClick = onToggleSnap
            )
        }
    }
}

@Composable
private fun FloatingCameraStrip(
    showGrid: Boolean,
    postFxActive: Boolean,
    onFrameCamera: () -> Unit,
    onResetCamera: () -> Unit,
    onToggleGrid: () -> Unit,
    onOpenPostFx: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
        tonalElevation = 4.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FloatingRailIconButton(
                icon = Icons.Rounded.CenterFocusStrong,
                contentDescription = "Frame Selected",
                selected = false,
                onClick = onFrameCamera
            )
            FloatingRailIconButton(
                icon = Icons.Rounded.RestartAlt,
                contentDescription = "Reset Camera (1:1)",
                selected = false,
                onClick = onResetCamera
            )
            FloatingRailIconButton(
                icon = if (showGrid) Icons.Rounded.GridOn else Icons.Rounded.GridOff,
                contentDescription = "Toggle Grid",
                selected = showGrid,
                onClick = onToggleGrid
            )
            FloatingRailIconButton(
                icon = Icons.Rounded.AutoAwesome,
                contentDescription = "Post-FX",
                selected = postFxActive,
                useSecondaryAccent = true,
                onClick = onOpenPostFx
            )
        }
    }
}

@Composable
private fun FloatingRailIconButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    useSecondaryAccent: Boolean = false,
    onClick: () -> Unit
) {
    val activeBg = if (useSecondaryAccent) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val activeFg = if (useSecondaryAccent) {
        MaterialTheme.colorScheme.onTertiaryContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    val bg by animateColorAsState(
        targetValue = if (selected) activeBg else Color.Transparent,
        label = "floatingRailBg"
    )
    val fg by animateColorAsState(
        targetValue = if (selected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "floatingRailFg"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = Modifier.size(34.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = fg,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ObjectQuickActionBar(
    hasSelection: Boolean,
    onDelete: () -> Unit,
    onAdd: () -> Unit,
    onDuplicate: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.90f),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onDelete,
                enabled = hasSelection,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Delete,
                    contentDescription = "Delete Selected",
                    tint = if (hasSelection) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            Surface(
                onClick = onAdd,
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add Object",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            IconButton(
                onClick = onDuplicate,
                enabled = hasSelection,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = "Duplicate Selected",
                    tint = if (hasSelection) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                    },
                    modifier = Modifier.size(17.dp)
                )
            }
        }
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
