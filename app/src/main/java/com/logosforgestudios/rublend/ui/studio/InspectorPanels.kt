package com.logosforgestudios.rublend.ui.studio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logosforgestudios.rublend.engine.math.Vec3
import com.logosforgestudios.rublend.engine.scene.MaterialData
import com.logosforgestudios.rublend.engine.scene.NodeType
import com.logosforgestudios.rublend.engine.scene.SceneNode
import com.logosforgestudios.rublend.engine.scene.SculptBrush
import com.logosforgestudios.rublend.engine.scene.ShadingMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun InspectorTab.displayIcon(): ImageVector = when (this) {
    InspectorTab.OUTLINER -> Icons.Rounded.AccountTree
    InspectorTab.TRANSFORM -> Icons.Rounded.Tune
    InspectorTab.MATERIAL -> Icons.Rounded.Palette
    InspectorTab.SCULPT -> Icons.Rounded.Brush
    InspectorTab.RIG -> Icons.Rounded.AccessibilityNew
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectorPanel(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val tabs = InspectorTab.entries
    val selectedTabIndex = tabs.indexOf(state.activeTab).coerceAtLeast(0)
    val selectedNode = remember(state.scene.nodes, state.selectedNodeId, state.sceneVersion) {
        state.selectedNodeId?.let { id -> state.scene.findNode(id) }
    }

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selectedTabIndex,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 6.dp,
                divider = {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = selectedTabIndex == index
                    Tab(
                        selected = selected,
                        onClick = { viewModel.setInspectorTab(tab) },
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = tab.displayIcon(),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = tab.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    )
                }
            }

            AnimatedContent(
                targetState = state.activeTab,
                transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(110))) },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                label = "inspectorTabContent"
            ) { tab ->
                when (tab) {
                    InspectorTab.OUTLINER -> OutlinerTabContent(
                        nodes = state.scene.nodes,
                        selectedNodeId = state.selectedNodeId,
                        onSelectNode = { viewModel.selectNode(it) },
                        onToggleVisibility = { viewModel.toggleVisibility(it) },
                        onToggleLocked = { viewModel.toggleLock(it) },
                        onDuplicateSelected = { viewModel.duplicateSelected() },
                        onDeleteSelected = { viewModel.deleteSelected() }
                    )

                    InspectorTab.TRANSFORM -> TransformTabContent(
                        selectedNode = selectedNode,
                        onUpdatePosition = { pos -> viewModel.updateTransform(pos = pos, pushUndo = false) },
                        onUpdateRotation = { rot -> viewModel.updateTransform(rotDeg = rot, pushUndo = false) },
                        onUpdateScale = { scl -> viewModel.updateTransform(scale = scl, pushUndo = false) },
                        onResetTransform = {
                            viewModel.updateTransform(
                                pos = Vec3.ZERO,
                                rotDeg = Vec3.ZERO,
                                scale = Vec3.ONE,
                                pushUndo = true
                            )
                        },
                        onMeshOp = { op -> viewModel.runMeshOp(op) }
                    )

                    InspectorTab.MATERIAL -> MaterialTabContent(
                        selectedNode = selectedNode,
                        isWireframeMode = state.shadingMode == ShadingMode.WIREFRAME,
                        onUpdateMaterial = { transform -> viewModel.updateMaterial(transform) },
                        onToggleWireframeOverlay = { enabled ->
                            viewModel.setShadingMode(
                                if (enabled) ShadingMode.WIREFRAME else ShadingMode.PBR
                            )
                        }
                    )

                    InspectorTab.SCULPT -> SculptTabContent(
                        activeBrush = state.sculptBrush,
                        brushRadius = state.sculptRadius,
                        brushStrength = state.sculptStrength,
                        onSelectBrush = { viewModel.setSculptBrush(it) },
                        onChangeRadius = { viewModel.setSculptRadius(it) },
                        onChangeStrength = { viewModel.setSculptStrength(it) }
                    )

                    InspectorTab.RIG -> RigTabContent(
                        nodes = state.scene.nodes,
                        selectedNodeId = state.selectedNodeId,
                        onSelectBone = { viewModel.selectNode(it) },
                        onAddBone = { viewModel.addPrimitive("Bone") },
                        onAddR6Rig = { viewModel.addPrimitive("R6Rig") },
                        onAddR15Rig = { viewModel.addPrimitive("R15Rig") },
                        onAutoBindWeights = { viewModel.autoBindSelectedRig() }
                    )
                }
            }
        }
    }
}

// ============================================================================
// 1. OUTLINER TAB
// ============================================================================

private data class FlattenedTreeNode(
    val node: SceneNode,
    val depth: Int
)

private fun buildHierarchyList(nodes: List<SceneNode>): List<FlattenedTreeNode> {
    if (nodes.isEmpty()) return emptyList()
    val byId = nodes.associateBy { it.id }
    val childrenMap = nodes.groupBy { node ->
        if (node.parentId != null && byId.containsKey(node.parentId)) node.parentId else null
    }
    val result = ArrayList<FlattenedTreeNode>(nodes.size)
    val visited = HashSet<String>(nodes.size)

    fun dfs(parentId: String?, depth: Int) {
        val children = childrenMap[parentId].orEmpty()
        for (child in children) {
            if (visited.add(child.id)) {
                result.add(FlattenedTreeNode(child, depth))
                dfs(child.id, depth + 1)
            }
        }
    }

    dfs(null, 0)
    for (node in nodes) {
        if (visited.add(node.id)) {
            result.add(FlattenedTreeNode(node, 0))
        }
    }
    return result
}

@Composable
private fun OutlinerTabContent(
    nodes: List<SceneNode>,
    selectedNodeId: String?,
    onSelectNode: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLocked: (String) -> Unit,
    onDuplicateSelected: () -> Unit,
    onDeleteSelected: () -> Unit
) {
    val flattened = remember(nodes) { buildHierarchyList(nodes) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader("Scene Hierarchy")
            Text(
                text = "${nodes.size} objects",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (flattened.isEmpty()) {
            EmptyInspectorCard("Scene is empty. Tap + Add in the top bar to insert an object.")
        } else {
            flattened.forEach { entry ->
                val node = entry.node
                val isSelected = node.id == selectedNodeId
                OutlinerNodeRow(
                    node = node,
                    depth = entry.depth,
                    selected = isSelected,
                    onSelect = { onSelectNode(node.id) },
                    onToggleVisibility = { onToggleVisibility(node.id) },
                    onToggleLocked = { onToggleLocked(node.id) },
                    onDuplicate = onDuplicateSelected,
                    onDelete = onDeleteSelected
                )
            }
        }
    }
}

@Composable
private fun OutlinerNodeRow(
    node: SceneNode,
    depth: Int,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleLocked: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val typeIcon = when (node.type) {
        NodeType.MESH -> Icons.Rounded.ViewInAr
        NodeType.LIGHT -> Icons.Rounded.Lightbulb
        NodeType.CAMERA -> Icons.Rounded.Videocam
        NodeType.BONE -> Icons.Rounded.LinearScale
        NodeType.EMPTY -> Icons.Rounded.Category
    }
    val indentDp = (depth.coerceAtMost(5) * 14).dp

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = BorderStroke(
            1.dp,
            if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onSelect)
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = typeIcon,
                    contentDescription = node.type.name,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    modifier = Modifier.size(16.dp)
                )

                Text(
                    text = node.name,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (node.visible) {
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                IconButton(
                    onClick = onToggleVisibility,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = if (node.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                        contentDescription = if (node.visible) "Hide" else "Show",
                        tint = if (node.visible) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        },
                        modifier = Modifier.size(15.dp)
                    )
                }

                IconButton(
                    onClick = onToggleLocked,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = if (node.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (node.locked) "Unlock" else "Lock",
                        tint = if (node.locked) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        },
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            if (selected) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        onClick = onDuplicate,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Duplicate",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Duplicate",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Surface(
                        onClick = onDelete,
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Delete",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// 2. TRANSFORM & MESH MODELING TAB
// ============================================================================

private data class QuickMeshOp(
    val opId: String,
    val label: String
)

private val QUICK_MESH_OPS = listOf(
    QuickMeshOp("extrude", "Extrude"),
    QuickMeshOp("inset", "Inset"),
    QuickMeshOp("subdivide", "Subdivide"),
    QuickMeshOp("bevel", "Bevel"),
    QuickMeshOp("flipnormals", "Flip"),
    QuickMeshOp("mirrorx", "Mirror X"),
    QuickMeshOp("arrayx", "Array X"),
    QuickMeshOp("uvbox", "UV Box")
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransformTabContent(
    selectedNode: SceneNode?,
    onUpdatePosition: (Vec3) -> Unit,
    onUpdateRotation: (Vec3) -> Unit,
    onUpdateScale: (Vec3) -> Unit,
    onResetTransform: () -> Unit,
    onMeshOp: (String) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (selectedNode == null) {
            EmptyInspectorCard("Select an object in the viewport or Outliner to edit its transform.")
            return
        }

        val t = selectedNode.transform

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SectionHeader("Transform")
                Text(
                    text = selectedNode.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FilledTonalButton(
                onClick = onResetTransform,
                enabled = !selectedNode.locked,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "Reset Transform",
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Reset", style = MaterialTheme.typography.labelSmall)
            }
        }

        // Position
        TransformVec3Card(
            title = "Position",
            vec = t.position,
            valueRange = -15f..15f,
            unitSuffix = "",
            enabled = !selectedNode.locked,
            onChange = onUpdatePosition
        )

        // Rotation
        TransformVec3Card(
            title = "Rotation",
            vec = t.rotationDeg,
            valueRange = -180f..180f,
            unitSuffix = "°",
            enabled = !selectedNode.locked,
            onChange = onUpdateRotation
        )

        // Scale
        TransformVec3Card(
            title = "Scale",
            vec = t.scale,
            valueRange = 0.05f..5f,
            unitSuffix = "x",
            enabled = !selectedNode.locked,
            onChange = onUpdateScale
        )

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        // Quick Mesh Modeling Operations
        SectionHeader("Mesh Modeling")
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_MESH_OPS.forEach { op ->
                FilledTonalButton(
                    onClick = { onMeshOp(op.opId) },
                    enabled = selectedNode.mesh != null && !selectedNode.locked,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        text = op.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun TransformVec3Card(
    title: String,
    vec: Vec3,
    valueRange: ClosedFloatingPointRange<Float>,
    unitSuffix: String,
    enabled: Boolean,
    onChange: (Vec3) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            AxisCompactSlider(
                axis = "X",
                axisColor = Color(0xFFFF6B6B),
                value = vec.x.coerceIn(valueRange.start, valueRange.endInclusive),
                valueRange = valueRange,
                unitSuffix = unitSuffix,
                enabled = enabled,
                onValueChange = { onChange(Vec3(it, vec.y, vec.z)) }
            )
            AxisCompactSlider(
                axis = "Y",
                axisColor = Color(0xFF69DB7C),
                value = vec.y.coerceIn(valueRange.start, valueRange.endInclusive),
                valueRange = valueRange,
                unitSuffix = unitSuffix,
                enabled = enabled,
                onValueChange = { onChange(Vec3(vec.x, it, vec.z)) }
            )
            AxisCompactSlider(
                axis = "Z",
                axisColor = Color(0xFF4DABF7),
                value = vec.z.coerceIn(valueRange.start, valueRange.endInclusive),
                valueRange = valueRange,
                unitSuffix = unitSuffix,
                enabled = enabled,
                onValueChange = { onChange(Vec3(vec.x, vec.y, it)) }
            )
        }
    }
}

@Composable
private fun AxisCompactSlider(
    axis: String,
    axisColor: Color,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unitSuffix: String,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(axisColor.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = axis,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = axisColor
            )
        }

        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = axisColor,
                activeTrackColor = axisColor
            ),
            modifier = Modifier
                .weight(1f)
                .height(26.dp)
        )

        Text(
            text = String.format("%.2f%s", value, unitSuffix),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(44.dp)
        )
    }
}

// ============================================================================
// 3. MATERIAL TAB
// ============================================================================

private val MATERIAL_SWATCHES: List<FloatArray> = listOf(
    floatArrayOf(0.84f, 0.86f, 0.90f, 1.0f), // Studio Clay
    floatArrayOf(0.95f, 0.34f, 0.34f, 1.0f), // Vermilion
    floatArrayOf(0.98f, 0.65f, 0.22f, 1.0f), // Amber Gold
    floatArrayOf(0.96f, 0.84f, 0.28f, 1.0f), // Warm Yellow
    floatArrayOf(0.32f, 0.82f, 0.56f, 1.0f), // Mint Emerald
    floatArrayOf(0.24f, 0.78f, 0.88f, 1.0f), // Studio Cyan
    floatArrayOf(0.35f, 0.54f, 0.96f, 1.0f), // Cobalt Blue
    floatArrayOf(0.68f, 0.44f, 0.96f, 1.0f), // Electric Violet
    floatArrayOf(0.92f, 0.44f, 0.74f, 1.0f), // Rose Magenta
    floatArrayOf(0.56f, 0.40f, 0.28f, 1.0f), // Terracotta Wood
    floatArrayOf(0.24f, 0.26f, 0.31f, 1.0f), // Graphite
    floatArrayOf(0.08f, 0.09f, 0.11f, 1.0f)  // Obsidian
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialTabContent(
    selectedNode: SceneNode?,
    isWireframeMode: Boolean,
    onUpdateMaterial: ((MaterialData) -> MaterialData) -> Unit,
    onToggleWireframeOverlay: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (selectedNode == null) {
            EmptyInspectorCard("Select a mesh object to customize its PBR material and shading.")
            return
        }

        val mat = selectedNode.material
        val r = mat.baseColor.getOrElse(0) { 0.8f }.coerceIn(0f, 1f)
        val g = mat.baseColor.getOrElse(1) { 0.8f }.coerceIn(0f, 1f)
        val b = mat.baseColor.getOrElse(2) { 0.8f }.coerceIn(0f, 1f)
        val a = mat.baseColor.getOrElse(3) { 1.0f }.coerceIn(0f, 1f)
        val currentHue = remember(r, g, b) { rgbToHue(r, g, b) }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SectionHeader("PBR Material")
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(r, g, b, 1f))
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
        }

        // Swatch Palette
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Base Color Swatches",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MATERIAL_SWATCHES.forEach { swatch ->
                        val isMatch = abs(r - swatch[0]) < 0.03f &&
                            abs(g - swatch[1]) < 0.03f &&
                            abs(b - swatch[2]) < 0.03f
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(swatch[0], swatch[1], swatch[2], 1f))
                                .border(
                                    width = if (isMatch) 2.5.dp else 1.dp,
                                    color = if (isMatch) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    },
                                    shape = CircleShape
                                )
                                .clickable(enabled = !selectedNode.locked) {
                                    onUpdateMaterial { cur ->
                                        cur.copy(baseColor = floatArrayOf(swatch[0], swatch[1], swatch[2], a))
                                    }
                                }
                        )
                    }
                }

                // Hue & RGB Sliders
                LabeledCompactSlider(
                    label = "Hue",
                    value = currentHue,
                    valueRange = 0f..360f,
                    valueText = "${currentHue.roundToInt()}°",
                    enabled = !selectedNode.locked,
                    onValueChange = { newHue ->
                        val (nr, ng, nb) = hsvToRgb(
                            newHue,
                            max(rgbSaturation(r, g, b), 0.65f),
                            max(max(r, max(g, b)), 0.75f)
                        )
                        onUpdateMaterial { cur ->
                            cur.copy(baseColor = floatArrayOf(nr, ng, nb, a))
                        }
                    }
                )
                LabeledCompactSlider(
                    label = "Red",
                    value = r,
                    valueRange = 0f..1f,
                    valueText = "${(r * 255).roundToInt()}",
                    accentColor = Color(0xFFFF6B6B),
                    enabled = !selectedNode.locked,
                    onValueChange = { nr ->
                        onUpdateMaterial { cur ->
                            cur.copy(baseColor = floatArrayOf(nr, g, b, a))
                        }
                    }
                )
                LabeledCompactSlider(
                    label = "Green",
                    value = g,
                    valueRange = 0f..1f,
                    valueText = "${(g * 255).roundToInt()}",
                    accentColor = Color(0xFF69DB7C),
                    enabled = !selectedNode.locked,
                    onValueChange = { ng ->
                        onUpdateMaterial { cur ->
                            cur.copy(baseColor = floatArrayOf(r, ng, b, a))
                        }
                    }
                )
                LabeledCompactSlider(
                    label = "Blue",
                    value = b,
                    valueRange = 0f..1f,
                    valueText = "${(b * 255).roundToInt()}",
                    accentColor = Color(0xFF4DABF7),
                    enabled = !selectedNode.locked,
                    onValueChange = { nb ->
                        onUpdateMaterial { cur ->
                            cur.copy(baseColor = floatArrayOf(r, g, nb, a))
                        }
                    }
                )
            }
        }

        // Surface PBR Parameters
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Surface Properties",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                LabeledCompactSlider(
                    label = "Metallic",
                    value = mat.metallic.coerceIn(0f, 1f),
                    valueRange = 0f..1f,
                    valueText = "${(mat.metallic * 100).roundToInt()}%",
                    enabled = !selectedNode.locked,
                    onValueChange = { v -> onUpdateMaterial { cur -> cur.copy(metallic = v) } }
                )

                LabeledCompactSlider(
                    label = "Roughness",
                    value = mat.roughness.coerceIn(0.04f, 1f),
                    valueRange = 0.04f..1f,
                    valueText = "${(mat.roughness * 100).roundToInt()}%",
                    enabled = !selectedNode.locked,
                    onValueChange = { v -> onUpdateMaterial { cur -> cur.copy(roughness = v) } }
                )

                LabeledCompactSlider(
                    label = "Emissive Strength",
                    value = mat.emissiveStrength.coerceIn(0f, 5f),
                    valueRange = 0f..5f,
                    valueText = String.format("%.2f", mat.emissiveStrength),
                    enabled = !selectedNode.locked,
                    onValueChange = { strength ->
                        onUpdateMaterial { cur ->
                            cur.copy(
                                emissiveStrength = strength,
                                emissiveColor = floatArrayOf(r, g, b)
                            )
                        }
                    }
                )

                LabeledCompactSlider(
                    label = "Opacity",
                    value = mat.opacity.coerceIn(0.05f, 1f),
                    valueRange = 0.05f..1f,
                    valueText = "${(mat.opacity * 100).roundToInt()}%",
                    enabled = !selectedNode.locked,
                    onValueChange = { opacity ->
                        onUpdateMaterial { cur ->
                            cur.copy(
                                opacity = opacity,
                                baseColor = floatArrayOf(r, g, b, opacity)
                            )
                        }
                    }
                )
            }
        }

        // Wireframe Overlay Switch
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Wireframe Overlay",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Inspect mesh topology in wireframe shading",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isWireframeMode,
                    onCheckedChange = onToggleWireframeOverlay
                )
            }
        }
    }
}

// ============================================================================
// 4. SCULPT TAB
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SculptTabContent(
    activeBrush: SculptBrush,
    brushRadius: Float,
    brushStrength: Float,
    onSelectBrush: (SculptBrush) -> Unit,
    onChangeRadius: (Float) -> Unit,
    onChangeStrength: (Float) -> Unit
) {
    val brushLabels = remember {
        listOf(
            SculptBrush.GRAB to "Grab",
            SculptBrush.INFLATE to "Inflate",
            SculptBrush.SMOOTH to "Smooth",
            SculptBrush.CREASE to "Crease",
            SculptBrush.FLATTEN to "Flatten"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader("Sculpt Brushes")

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                brushLabels.forEach { (brush, label) ->
                    val selected = activeBrush == brush
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectBrush(brush) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = if (selected) {
                            {
                                Icon(
                                    imageVector = Icons.Rounded.AutoFixHigh,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        } else {
                            null
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Brush Dynamics",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                LabeledCompactSlider(
                    label = "Radius",
                    value = brushRadius.coerceIn(0.05f, 3.0f),
                    valueRange = 0.05f..3.0f,
                    valueText = String.format("%.2f m", brushRadius),
                    onValueChange = onChangeRadius
                )

                LabeledCompactSlider(
                    label = "Strength",
                    value = brushStrength.coerceIn(0.05f, 1.0f),
                    valueRange = 0.05f..1.0f,
                    valueText = "${(brushStrength * 100).roundToInt()}%",
                    onValueChange = onChangeStrength
                )
            }
        }
    }
}

// ============================================================================
// 5. RIG TAB
// ============================================================================

@Composable
private fun RigTabContent(
    nodes: List<SceneNode>,
    selectedNodeId: String?,
    onSelectBone: (String) -> Unit,
    onAddBone: () -> Unit,
    onAddR6Rig: () -> Unit,
    onAddR15Rig: () -> Unit,
    onAutoBindWeights: () -> Unit
) {
    val bones = remember(nodes) { nodes.filter { it.type == NodeType.BONE } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SectionHeader("Skeletal Rigging")

        // Quick Rig Builders
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilledTonalButton(
                onClick = onAddBone,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text("Bone", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }

            FilledTonalButton(
                onClick = onAddR6Rig,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Person,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text("R6 Rig", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }

            FilledTonalButton(
                onClick = onAddR15Rig,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccessibilityNew,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
                Spacer(modifier = Modifier.width(3.dp))
                Text("R15 Rig", style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }

        // Auto-Bind Weights CTA
        Button(
            onClick = onAutoBindWeights,
            enabled = bones.isNotEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Link,
                contentDescription = null,
                modifier = Modifier.size(17.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Auto-Bind Weights",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Armature Bones",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${bones.size} bones",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (bones.isEmpty()) {
            EmptyInspectorCard("No bones in scene. Add a single Bone or generate an R6 / R15 rig preset.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                bones.forEach { bone ->
                    val selected = bone.id == selectedNodeId
                    Surface(
                        onClick = { onSelectBone(bone.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LinearScale,
                                contentDescription = null,
                                tint = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.secondary
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = bone.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            val len = bone.bone?.length ?: 0.5f
                            Text(
                                text = String.format("%.2fm", len),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================================
// SHARED UI & COLOR HELPERS
// ============================================================================

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.4.sp),
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun EmptyInspectorCard(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp)
        )
    }
}

@Composable
private fun LabeledCompactSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueText: String,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
        )
    }
}

private fun rgbToHue(r: Float, g: Float, b: Float): Float {
    val maxVal = max(r, max(g, b))
    val minVal = min(r, min(g, b))
    val delta = maxVal - minVal
    if (delta < 1e-5f) return 0f
    val rawHue = when (maxVal) {
        r -> 60f * (((g - b) / delta) % 6f)
        g -> 60f * (((b - r) / delta) + 2f)
        else -> 60f * (((r - g) / delta) + 4f)
    }
    return if (rawHue < 0f) rawHue + 360f else rawHue
}

private fun rgbSaturation(r: Float, g: Float, b: Float): Float {
    val maxVal = max(r, max(g, b))
    val minVal = min(r, min(g, b))
    return if (maxVal < 1e-5f) 0f else (maxVal - minVal) / maxVal
}

private fun hsvToRgb(h: Float, s: Float, v: Float): Triple<Float, Float, Float> {
    val hue = ((h % 360f) + 360f) % 360f
    val c = v * s
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = v - c
    val (r1, g1, b1) = when {
        hue < 60f -> Triple(c, x, 0f)
        hue < 120f -> Triple(x, c, 0f)
        hue < 180f -> Triple(0f, c, x)
        hue < 240f -> Triple(0f, x, c)
        hue < 300f -> Triple(x, 0f, c)
        else -> Triple(c, 0f, x)
    }
    return Triple(
        (r1 + m).coerceIn(0f, 1f),
        (g1 + m).coerceIn(0f, 1f),
        (b1 + m).coerceIn(0f, 1f)
    )
}
