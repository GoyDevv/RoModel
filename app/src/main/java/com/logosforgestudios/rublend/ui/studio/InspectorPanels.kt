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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.logosforgestudios.rublend.engine.scene.EnvironmentPreset
import com.logosforgestudios.rublend.engine.scene.LightData
import com.logosforgestudios.rublend.engine.scene.LightKind
import com.logosforgestudios.rublend.engine.scene.MaterialData
import com.logosforgestudios.rublend.engine.scene.NodeType
import com.logosforgestudios.rublend.engine.scene.PostProcessSettings
import com.logosforgestudios.rublend.engine.scene.SceneNode
import com.logosforgestudios.rublend.engine.scene.SculptBrush
import com.logosforgestudios.rublend.engine.scene.ShadingMode
import com.logosforgestudios.rublend.engine.scene.ToneMappingMode
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private fun InspectorTab.displayIcon(): ImageVector = when (this) {
    InspectorTab.OUTLINER -> Icons.Rounded.AccountTree
    InspectorTab.POST_FX -> Icons.Rounded.AutoAwesome
    InspectorTab.TRANSFORM -> Icons.Rounded.Tune
    InspectorTab.MATERIAL -> Icons.Rounded.Palette
    InspectorTab.SCULPT -> Icons.Rounded.Brush
    InspectorTab.RIG -> Icons.Rounded.AccessibilityNew
}

private fun InspectorTab.displayLabel(): String = when (this) {
    InspectorTab.OUTLINER -> "Hierarchy"
    InspectorTab.POST_FX -> "Post-FX"
    InspectorTab.TRANSFORM -> "Transform"
    InspectorTab.MATERIAL -> "Material"
    InspectorTab.SCULPT -> "Sculpt"
    InspectorTab.RIG -> "Rig"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InspectorPanel(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val tabs = remember { InspectorTab.entries.filter { it != InspectorTab.OUTLINER } }
    val effectiveTab = if (state.activeTab == InspectorTab.OUTLINER) {
        InspectorTab.TRANSFORM
    } else {
        state.activeTab
    }
    val selectedTabIndex = tabs.indexOf(effectiveTab).coerceAtLeast(0)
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
                                    text = tab.displayLabel(),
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
                targetState = effectiveTab,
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
                        postProcess = state.scene.postProcess,
                        postProcessSelected = state.postProcessSelected,
                        onSelectPostProcess = { viewModel.selectPostProcess() },
                        onTogglePostProcessEnabled = { enabled ->
                            viewModel.updatePostProcess { it.copy(enabled = enabled) }
                        },
                        onSelectNode = { viewModel.selectNode(it) },
                        onToggleVisibility = { viewModel.toggleVisibility(it) },
                        onToggleLocked = { viewModel.toggleLock(it) },
                        onAddChild = { parentId, typeId -> viewModel.addChildPrimitive(parentId, typeId) },
                        onRenameNode = { nodeId, newName -> viewModel.renameNode(nodeId, newName) },
                        onReparentNode = { nodeId, newParentId -> viewModel.reparentNode(nodeId, newParentId) },
                        onDuplicateNode = { viewModel.duplicateNode(it) },
                        onDeleteNode = { viewModel.deleteNode(it) }
                    )

                    InspectorTab.POST_FX -> PostFxTabContent(
                        postProcess = state.scene.postProcess,
                        onUpdatePostProcess = { transform -> viewModel.updatePostProcess(transform) },
                        onApplyEnvironmentPreset = { preset -> viewModel.applyEnvironmentPreset(preset) }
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
                        onUpdateLight = { transform -> viewModel.updateSelectedLight(transform) },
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
// 1. HIERARCHY EXPLORER (OUTLINER TAB)
// ============================================================================

private data class FlattenedTreeNode(
    val node: SceneNode,
    val depth: Int,
    val hasChildren: Boolean,
    val childCount: Int
)

private fun buildHierarchyList(
    nodes: List<SceneNode>,
    expandedMap: Map<String, Boolean>,
    searchQuery: String
): List<FlattenedTreeNode> {
    if (nodes.isEmpty()) return emptyList()
    val byId = nodes.associateBy { it.id }
    val childrenMap = nodes.groupBy { node ->
        if (node.parentId != null && byId.containsKey(node.parentId)) node.parentId else null
    }
    val query = searchQuery.trim()
    val visibleSet: Set<String>? = if (query.isEmpty()) {
        null
    } else {
        val matching = HashSet<String>()
        for (node in nodes) {
            if (node.name.contains(query, ignoreCase = true) ||
                node.type.name.contains(query, ignoreCase = true)
            ) {
                var cur: SceneNode? = node
                val guard = HashSet<String>()
                while (cur != null && guard.add(cur.id)) {
                    matching.add(cur.id)
                    val pid = cur.parentId
                    cur = if (pid != null) byId[pid] else null
                }
            }
        }
        matching
    }

    val result = ArrayList<FlattenedTreeNode>(nodes.size)
    val visited = HashSet<String>(nodes.size)

    fun dfs(parentId: String?, depth: Int) {
        val children = childrenMap[parentId].orEmpty()
        for (child in children) {
            if (visibleSet != null && child.id !in visibleSet) continue
            if (visited.add(child.id)) {
                val directChildren = childrenMap[child.id].orEmpty()
                val visibleChildCount = if (visibleSet == null) {
                    directChildren.size
                } else {
                    directChildren.count { it.id in visibleSet }
                }
                result.add(
                    FlattenedTreeNode(
                        node = child,
                        depth = depth,
                        hasChildren = directChildren.isNotEmpty(),
                        childCount = directChildren.size
                    )
                )
                val isExpanded = if (visibleSet != null) {
                    visibleChildCount > 0
                } else {
                    expandedMap[child.id] ?: true
                }
                if (directChildren.isNotEmpty() && isExpanded) {
                    dfs(child.id, depth + 1)
                }
            }
        }
    }

    dfs(null, 0)
    for (node in nodes) {
        if (visibleSet != null && node.id !in visibleSet) continue
        if (visited.add(node.id)) {
            val directChildren = childrenMap[node.id].orEmpty()
            result.add(
                FlattenedTreeNode(
                    node = node,
                    depth = 0,
                    hasChildren = directChildren.isNotEmpty(),
                    childCount = directChildren.size
                )
            )
        }
    }
    return result
}

private fun collectDescendantIds(nodes: List<SceneNode>, rootId: String): Set<String> {
    val childrenMap = nodes.groupBy { it.parentId }
    val result = HashSet<String>()
    val queue = ArrayDeque<String>()
    queue.add(rootId)
    while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        if (result.add(cur)) {
            childrenMap[cur].orEmpty().forEach { child -> queue.add(child.id) }
        }
    }
    return result
}

private fun nodeDisplayIcon(node: SceneNode, isExpanded: Boolean, hasChildren: Boolean): ImageVector =
    when (node.type) {
        NodeType.MESH -> Icons.Rounded.ViewInAr
        NodeType.LIGHT -> when (node.light?.kind) {
            LightKind.DIRECTIONAL -> Icons.Rounded.WbSunny
            LightKind.POINT -> Icons.Rounded.Lightbulb
            LightKind.SPOT -> Icons.Rounded.FlashlightOn
            LightKind.AREA -> Icons.Rounded.GridView
            LightKind.HEMISPHERE -> Icons.Rounded.Brightness6
            null -> Icons.Rounded.Lightbulb
        }
        NodeType.CAMERA -> Icons.Rounded.Videocam
        NodeType.BONE -> Icons.Rounded.LinearScale
        NodeType.EMPTY -> if (hasChildren && isExpanded) Icons.Rounded.FolderOpen else Icons.Rounded.Folder
    }

private fun toneMappingShortLabel(mode: ToneMappingMode): String = when (mode) {
    ToneMappingMode.ACES_FILMIC -> "ACES"
    ToneMappingMode.AGX -> "AgX"
    ToneMappingMode.FILMIC -> "Filmic"
    ToneMappingMode.LINEAR -> "Linear"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PinnedPostProcessCard(
    postProcess: PostProcessSettings,
    selected: Boolean,
    onSelect: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (postProcess.enabled) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    modifier = Modifier.size(28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Filament Post-Processing",
                            tint = if (postProcess.enabled) {
                                MaterialTheme.colorScheme.onTertiary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Filament Post-Processing",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (postProcess.enabled) "Global Pipeline Active" else "Pipeline Bypassed",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }

                Switch(
                    checked = postProcess.enabled,
                    onCheckedChange = onToggleEnabled
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                PostFxBadgeChip(
                    label = toneMappingShortLabel(postProcess.toneMapping),
                    active = postProcess.enabled
                )
                if (postProcess.bloomEnabled) {
                    PostFxBadgeChip(label = "Bloom", active = postProcess.enabled)
                }
                if (postProcess.ssaoEnabled) {
                    PostFxBadgeChip(label = "SSAO", active = postProcess.enabled)
                }
                if (postProcess.fogEnabled) {
                    PostFxBadgeChip(label = "Fog", active = postProcess.enabled)
                }
            }
        }
    }
}

@Composable
private fun PostFxBadgeChip(
    label: String,
    active: Boolean
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.6f)
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            fontWeight = FontWeight.SemiBold,
            color = if (active) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            },
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun HierarchyExplorerPanel(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        OutlinerTabContent(
            nodes = state.scene.nodes,
            selectedNodeId = state.selectedNodeId,
            postProcess = state.scene.postProcess,
            postProcessSelected = state.postProcessSelected,
            onSelectPostProcess = { viewModel.selectPostProcess() },
            onTogglePostProcessEnabled = { enabled ->
                viewModel.updatePostProcess { it.copy(enabled = enabled) }
            },
            onSelectNode = { viewModel.selectNode(it) },
            onToggleVisibility = { viewModel.toggleVisibility(it) },
            onToggleLocked = { viewModel.toggleLock(it) },
            onAddChild = { parentId, typeId -> viewModel.addChildPrimitive(parentId, typeId) },
            onRenameNode = { nodeId, newName -> viewModel.renameNode(nodeId, newName) },
            onReparentNode = { nodeId, newParentId -> viewModel.reparentNode(nodeId, newParentId) },
            onDuplicateNode = { viewModel.duplicateNode(it) },
            onDeleteNode = { viewModel.deleteNode(it) }
        )
    }
}

@Composable
private fun OutlinerTabContent(
    nodes: List<SceneNode>,
    selectedNodeId: String?,
    postProcess: PostProcessSettings,
    postProcessSelected: Boolean,
    onSelectPostProcess: () -> Unit,
    onTogglePostProcessEnabled: (Boolean) -> Unit,
    onSelectNode: (String) -> Unit,
    onToggleVisibility: (String) -> Unit,
    onToggleLocked: (String) -> Unit,
    onAddChild: (parentId: String, typeId: String) -> Unit,
    onRenameNode: (nodeId: String, newName: String) -> Unit,
    onReparentNode: (nodeId: String, newParentId: String?) -> Unit,
    onDuplicateNode: (String) -> Unit,
    onDeleteNode: (String) -> Unit
) {
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }
    var searchQuery by remember { mutableStateOf("") }
    var renamingNode by remember { mutableStateOf<SceneNode?>(null) }
    var reparentingNode by remember { mutableStateOf<SceneNode?>(null) }

    val flattened = remember(nodes, expandedMap.toMap(), searchQuery) {
        buildHierarchyList(nodes, expandedMap, searchQuery)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // PINNED ABOVE EVERYTHING IN THE HIERARCHY: Google Filament Post-Processing
        Box(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 8.dp)) {
            PinnedPostProcessCard(
                postProcess = postProcess,
                selected = postProcessSelected,
                onSelect = onSelectPostProcess,
                onToggleEnabled = onTogglePostProcessEnabled
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

        // Compact Search Filter Field
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = {
                Text(
                    text = "Filter hierarchy...",
                    style = MaterialTheme.typography.labelMedium
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Filter hierarchy",
                    modifier = Modifier.size(16.dp)
                )
            },
            trailingIcon = if (searchQuery.isNotEmpty()) {
                {
                    IconButton(
                        onClick = { searchQuery = "" },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear filter",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            } else {
                null
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.labelMedium,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SectionHeader("Scene Hierarchy")
            Text(
                text = if (searchQuery.isBlank()) {
                    "${nodes.size} objects"
                } else {
                    "${flattened.size} / ${nodes.size}"
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (flattened.isEmpty()) {
            EmptyInspectorCard(
                if (nodes.isEmpty()) {
                    "Scene is empty. Tap + Add in the top bar to insert an object."
                } else {
                    "No hierarchy objects match \"$searchQuery\"."
                }
            )
        } else {
            flattened.forEach { entry ->
                val node = entry.node
                val isSelected = node.id == selectedNodeId && !postProcessSelected
                val isExpanded = expandedMap[node.id] ?: true
                OutlinerNodeRow(
                    node = node,
                    depth = entry.depth,
                    hasChildren = entry.hasChildren,
                    childCount = entry.childCount,
                    isExpanded = isExpanded,
                    selected = isSelected,
                    onToggleExpand = { expandedMap[node.id] = !isExpanded },
                    onSelect = { onSelectNode(node.id) },
                    onToggleVisibility = { onToggleVisibility(node.id) },
                    onToggleLocked = { onToggleLocked(node.id) },
                    onAddChild = { typeId ->
                        expandedMap[node.id] = true
                        onAddChild(node.id, typeId)
                    },
                    onOpenRename = { renamingNode = node },
                    onOpenReparent = { reparentingNode = node },
                    onDuplicate = { onDuplicateNode(node.id) },
                    onDelete = { onDeleteNode(node.id) }
                )
            }
        }
        }
    }

    // Rename Dialog
    renamingNode?.let { target ->
        RenameNodeDialog(
            currentName = target.name,
            onDismiss = { renamingNode = null },
            onConfirm = { newName ->
                onRenameNode(target.id, newName)
                renamingNode = null
            }
        )
    }

    // Reparent / Move to Root Dialog
    reparentingNode?.let { target ->
        val blockedIds = remember(nodes, target.id) { collectDescendantIds(nodes, target.id) }
        val validParents = remember(nodes, blockedIds) {
            nodes.filter { it.id !in blockedIds }
        }
        ReparentNodeDialog(
            node = target,
            validParents = validParents,
            onDismiss = { reparentingNode = null },
            onSelectParent = { newParentId ->
                if (newParentId != null) {
                    expandedMap[newParentId] = true
                }
                onReparentNode(target.id, newParentId)
                reparentingNode = null
            }
        )
    }
}

@Composable
private fun OutlinerNodeRow(
    node: SceneNode,
    depth: Int,
    hasChildren: Boolean,
    childCount: Int,
    isExpanded: Boolean,
    selected: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
    onToggleVisibility: () -> Unit,
    onToggleLocked: () -> Unit,
    onAddChild: (String) -> Unit,
    onOpenRename: () -> Unit,
    onOpenReparent: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val typeIcon = nodeDisplayIcon(node, isExpanded, hasChildren)
    val indentDp = (depth.coerceAtMost(6) * 14).dp
    var addChildMenuExpanded by remember { mutableStateOf(false) }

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
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                // Expand / Collapse Chevron
                if (hasChildren) {
                    IconButton(
                        onClick = onToggleExpand,
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Icon(
                    imageVector = typeIcon,
                    contentDescription = node.type.name,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else if (node.type == NodeType.LIGHT) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    modifier = Modifier.size(15.dp)
                )

                Spacer(modifier = Modifier.width(2.dp))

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

                if (childCount > 0) {
                    Text(
                        text = "$childCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 2.dp)
                    )
                }

                // Add Child (+) menu
                Box {
                    IconButton(
                        onClick = { addChildMenuExpanded = true },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add Child",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = addChildMenuExpanded,
                        onDismissRequest = { addChildMenuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Cube", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(Icons.Rounded.ViewInAr, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            onClick = {
                                addChildMenuExpanded = false
                                onAddChild("Cube")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Wedge", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            onClick = {
                                addChildMenuExpanded = false
                                onAddChild("Wedge")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Point Light", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            onClick = {
                                addChildMenuExpanded = false
                                onAddChild("PointLight")
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Empty Group", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            onClick = {
                                addChildMenuExpanded = false
                                onAddChild("Empty")
                            }
                        )
                    }
                }

                // Visibility Eye
                IconButton(
                    onClick = onToggleVisibility,
                    modifier = Modifier.size(24.dp)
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

                // Lock
                IconButton(
                    onClick = onToggleLocked,
                    modifier = Modifier.size(24.dp)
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
                Spacer(modifier = Modifier.height(5.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        NodeQuickActionChip(
                            label = "Rename",
                            icon = Icons.Rounded.Edit,
                            onClick = onOpenRename,
                            modifier = Modifier.weight(1f)
                        )
                        NodeQuickActionChip(
                            label = "Reparent",
                            icon = Icons.Rounded.DriveFileMove,
                            onClick = onOpenReparent,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        NodeQuickActionChip(
                            label = "Duplicate",
                            icon = Icons.Rounded.ContentCopy,
                            onClick = onDuplicate,
                            modifier = Modifier.weight(1f)
                        )
                        NodeQuickActionChip(
                            label = "Delete",
                            icon = Icons.Rounded.Delete,
                            destructive = true,
                            onClick = onDelete,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeQuickActionChip(
    label: String,
    icon: ImageVector,
    destructive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bg = if (destructive) {
        MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.85f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (destructive) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(8.dp),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(vertical = 4.dp, horizontal = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun RenameNodeDialog(
    currentName: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var draft by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Rename Object",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
        },
        text = {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                singleLine = true,
                label = { Text("Object Name") },
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(draft.trim()) },
                enabled = draft.isNotBlank()
            ) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun ReparentNodeDialog(
    node: SceneNode,
    validParents: List<SceneNode>,
    onDismiss: () -> Unit,
    onSelectParent: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Reparent \"${node.name}\"",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val isAtRoot = node.parentId == null
                Surface(
                    onClick = { onSelectParent(null) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isAtRoot) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainer
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountTree,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Scene Root",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (isAtRoot) {
                            Text(
                                text = "Current",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                validParents.forEach { candidate ->
                    val isCurrentParent = node.parentId == candidate.id
                    Surface(
                        onClick = { onSelectParent(candidate.id) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isCurrentParent) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = nodeDisplayIcon(candidate, isExpanded = false, hasChildren = false),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = candidate.name,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isCurrentParent) {
                                Text(
                                    text = "Current",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

// ============================================================================
// 2. FILAMENT POST-PROCESSING TAB (POST_FX)
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostFxTabContent(
    postProcess: PostProcessSettings,
    onUpdatePostProcess: ((PostProcessSettings) -> PostProcessSettings) -> Unit,
    onApplyEnvironmentPreset: (EnvironmentPreset) -> Unit
) {
    val envPresets = remember {
        listOf(
            EnvironmentPreset.STUDIO_NEUTRAL to "Studio Neutral",
            EnvironmentPreset.SUNSET_WARM to "Sunset Warm",
            EnvironmentPreset.CYBERPUNK_NEON to "Cyberpunk Neon",
            EnvironmentPreset.NIGHT_MOON to "Night Moon",
            EnvironmentPreset.OVERCAST_SOFT to "Overcast Soft"
        )
    }
    val toneMappers = remember {
        listOf(
            ToneMappingMode.ACES_FILMIC to "ACES Filmic",
            ToneMappingMode.AGX to "AgX",
            ToneMappingMode.FILMIC to "Filmic",
            ToneMappingMode.LINEAR to "Linear"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Master Post-Processing Card
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "Filament Post-Processing",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Master HDR & screen-space pipeline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = postProcess.enabled,
                    onCheckedChange = { enabled ->
                        onUpdatePostProcess { it.copy(enabled = enabled) }
                    }
                )
            }
        }

        // Environment Presets & Ambient Intensity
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
                SectionHeader("Environment & IBL")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    envPresets.forEach { (preset, label) ->
                        val selected = postProcess.environmentPreset == preset
                        FilterChip(
                            selected = selected,
                            onClick = { onApplyEnvironmentPreset(preset) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
                LabeledCompactSlider(
                    label = "Ambient Intensity",
                    value = postProcess.ambientIntensity.coerceIn(0f, 3.0f),
                    valueRange = 0f..3.0f,
                    valueText = String.format("%.2f", postProcess.ambientIntensity),
                    onValueChange = { v -> onUpdatePostProcess { it.copy(ambientIntensity = v) } }
                )
            }
        }

        // Tone Mapping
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
                SectionHeader("Tone Mapping")
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    toneMappers.forEach { (mode, label) ->
                        val selected = postProcess.toneMapping == mode
                        FilterChip(
                            selected = selected,
                            enabled = postProcess.enabled,
                            onClick = { onUpdatePostProcess { it.copy(toneMapping = mode) } },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
        }

        // Color Grading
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
                SectionHeader("Color Grading")
                LabeledCompactSlider(
                    label = "Exposure",
                    value = postProcess.exposure.coerceIn(0.2f, 3.0f),
                    valueRange = 0.2f..3.0f,
                    valueText = String.format("%.2f EV", postProcess.exposure),
                    enabled = postProcess.enabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(exposure = v) } }
                )
                LabeledCompactSlider(
                    label = "Contrast",
                    value = postProcess.contrast.coerceIn(0.5f, 1.8f),
                    valueRange = 0.5f..1.8f,
                    valueText = String.format("%.2f", postProcess.contrast),
                    enabled = postProcess.enabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(contrast = v) } }
                )
                LabeledCompactSlider(
                    label = "Saturation",
                    value = postProcess.saturation.coerceIn(0.0f, 2.0f),
                    valueRange = 0.0f..2.0f,
                    valueText = "${(postProcess.saturation * 100).roundToInt()}%",
                    enabled = postProcess.enabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(saturation = v) } }
                )
                LabeledCompactSlider(
                    label = "Temperature",
                    value = postProcess.temperature.coerceIn(-1.0f, 1.0f),
                    valueRange = -1.0f..1.0f,
                    valueText = String.format("%+.2f", postProcess.temperature),
                    enabled = postProcess.enabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(temperature = v) } }
                )
            }
        }

        // Bloom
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Bloom")
                    Switch(
                        checked = postProcess.bloomEnabled,
                        enabled = postProcess.enabled,
                        onCheckedChange = { checked ->
                            onUpdatePostProcess { it.copy(bloomEnabled = checked) }
                        }
                    )
                }
                LabeledCompactSlider(
                    label = "Strength",
                    value = postProcess.bloomStrength.coerceIn(0f, 1.2f),
                    valueRange = 0f..1.2f,
                    valueText = String.format("%.2f", postProcess.bloomStrength),
                    enabled = postProcess.enabled && postProcess.bloomEnabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(bloomStrength = v) } }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Highlight Threshold",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Switch(
                        checked = postProcess.bloomThreshold,
                        enabled = postProcess.enabled && postProcess.bloomEnabled,
                        onCheckedChange = { checked ->
                            onUpdatePostProcess { it.copy(bloomThreshold = checked) }
                        }
                    )
                }
            }
        }

        // Ambient Occlusion (SSAO)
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Ambient Occlusion (SSAO)")
                    Switch(
                        checked = postProcess.ssaoEnabled,
                        enabled = postProcess.enabled,
                        onCheckedChange = { checked ->
                            onUpdatePostProcess { it.copy(ssaoEnabled = checked) }
                        }
                    )
                }
                LabeledCompactSlider(
                    label = "Radius",
                    value = postProcess.ssaoRadius.coerceIn(0.05f, 1.5f),
                    valueRange = 0.05f..1.5f,
                    valueText = String.format("%.2f m", postProcess.ssaoRadius),
                    enabled = postProcess.enabled && postProcess.ssaoEnabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(ssaoRadius = v) } }
                )
                LabeledCompactSlider(
                    label = "Intensity",
                    value = postProcess.ssaoIntensity.coerceIn(0f, 2.0f),
                    valueRange = 0f..2.0f,
                    valueText = String.format("%.2f", postProcess.ssaoIntensity),
                    enabled = postProcess.enabled && postProcess.ssaoEnabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(ssaoIntensity = v) } }
                )
            }
        }

        // Vignette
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Vignette")
                    Switch(
                        checked = postProcess.vignetteEnabled,
                        enabled = postProcess.enabled,
                        onCheckedChange = { checked ->
                            onUpdatePostProcess { it.copy(vignetteEnabled = checked) }
                        }
                    )
                }
                LabeledCompactSlider(
                    label = "Strength",
                    value = postProcess.vignetteStrength.coerceIn(0f, 1.0f),
                    valueRange = 0f..1.0f,
                    valueText = "${(postProcess.vignetteStrength * 100).roundToInt()}%",
                    enabled = postProcess.enabled && postProcess.vignetteEnabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(vignetteStrength = v) } }
                )
            }
        }

        // Fog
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeader("Atmospheric Fog")
                    Switch(
                        checked = postProcess.fogEnabled,
                        enabled = postProcess.enabled,
                        onCheckedChange = { checked ->
                            onUpdatePostProcess { it.copy(fogEnabled = checked) }
                        }
                    )
                }
                LabeledCompactSlider(
                    label = "Density",
                    value = postProcess.fogDensity.coerceIn(0f, 0.3f),
                    valueRange = 0f..0.3f,
                    valueText = String.format("%.3f", postProcess.fogDensity),
                    enabled = postProcess.enabled && postProcess.fogEnabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(fogDensity = v) } }
                )
                LabeledCompactSlider(
                    label = "Start Distance",
                    value = postProcess.fogDistance.coerceIn(0f, 30f),
                    valueRange = 0f..30f,
                    valueText = String.format("%.1f m", postProcess.fogDistance),
                    enabled = postProcess.enabled && postProcess.fogEnabled,
                    onValueChange = { v -> onUpdatePostProcess { it.copy(fogDistance = v) } }
                )
            }
        }

        // Anti-Aliasing & Dithering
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
                SectionHeader("Output Quality")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FXAA Anti-Aliasing",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Smooth jagged silhouette edges",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = postProcess.fxaaEnabled,
                        enabled = postProcess.enabled,
                        onCheckedChange = { checked ->
                            onUpdatePostProcess { it.copy(fxaaEnabled = checked) }
                        }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Temporal Dithering",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Reduce 8-bit gradient banding",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = postProcess.ditheringEnabled,
                        enabled = postProcess.enabled,
                        onCheckedChange = { checked ->
                            onUpdatePostProcess { it.copy(ditheringEnabled = checked) }
                        }
                    )
                }
            }
        }
    }
}

// ============================================================================
// 3. TRANSFORM & MESH MODELING TAB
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
            EmptyInspectorCard("Select an object in the viewport or Hierarchy to edit its transform.")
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
// 4. MATERIAL & LIGHT PROPERTIES TAB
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

private val LIGHT_COLOR_SWATCHES: List<FloatArray> = listOf(
    floatArrayOf(1.00f, 1.00f, 1.00f), // Pure Daylight
    floatArrayOf(1.00f, 0.95f, 0.84f), // Warm Studio
    floatArrayOf(1.00f, 0.78f, 0.50f), // Sunset Gold
    floatArrayOf(1.00f, 0.52f, 0.30f), // Amber Tungsten
    floatArrayOf(0.76f, 0.88f, 1.00f), // Cool Sky
    floatArrayOf(0.32f, 0.84f, 1.00f), // Cyan Rim
    floatArrayOf(0.94f, 0.36f, 0.86f), // Neon Magenta
    floatArrayOf(0.45f, 0.96f, 0.62f)  // Emerald Accent
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialTabContent(
    selectedNode: SceneNode?,
    isWireframeMode: Boolean,
    onUpdateMaterial: ((MaterialData) -> MaterialData) -> Unit,
    onUpdateLight: ((LightData) -> LightData) -> Unit,
    onToggleWireframeOverlay: (Boolean) -> Unit
) {
    if (selectedNode?.type == NodeType.LIGHT && selectedNode.light != null) {
        LightInspectorContent(
            node = selectedNode,
            light = selectedNode.light,
            onUpdateLight = onUpdateLight
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (selectedNode == null) {
            EmptyInspectorCard("Select a mesh or light object to customize its PBR material or light properties.")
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LightInspectorContent(
    node: SceneNode,
    light: LightData,
    onUpdateLight: ((LightData) -> LightData) -> Unit
) {
    val lr = light.color.getOrElse(0) { 1f }.coerceIn(0f, 1f)
    val lg = light.color.getOrElse(1) { 0.98f }.coerceIn(0f, 1f)
    val lb = light.color.getOrElse(2) { 0.94f }.coerceIn(0f, 1f)
    val lightKinds = remember {
        listOf(
            LightKind.DIRECTIONAL to "Directional",
            LightKind.POINT to "Point",
            LightKind.SPOT to "Spot",
            LightKind.AREA to "Area",
            LightKind.HEMISPHERE to "Hemisphere"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                SectionHeader("Light Inspector")
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(Color(lr, lg, lb, 1f))
                    .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
            )
        }

        // Light Kind Selector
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
                    text = "Light Type",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    lightKinds.forEach { (kind, label) ->
                        val selected = light.kind == kind
                        FilterChip(
                            selected = selected,
                            enabled = !node.locked,
                            onClick = { onUpdateLight { it.copy(kind = kind) } },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier.height(30.dp)
                        )
                    }
                }
            }
        }

        // Light Color Swatches + R/G/B Sliders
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
                    text = "Light Color",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LIGHT_COLOR_SWATCHES.forEach { swatch ->
                        val isMatch = abs(lr - swatch[0]) < 0.03f &&
                            abs(lg - swatch[1]) < 0.03f &&
                            abs(lb - swatch[2]) < 0.03f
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
                                .clickable(enabled = !node.locked) {
                                    onUpdateLight { cur ->
                                        cur.copy(color = floatArrayOf(swatch[0], swatch[1], swatch[2]))
                                    }
                                }
                        )
                    }
                }

                LabeledCompactSlider(
                    label = "Red",
                    value = lr,
                    valueRange = 0f..1f,
                    valueText = "${(lr * 255).roundToInt()}",
                    accentColor = Color(0xFFFF6B6B),
                    enabled = !node.locked,
                    onValueChange = { nr ->
                        onUpdateLight { cur -> cur.copy(color = floatArrayOf(nr, lg, lb)) }
                    }
                )
                LabeledCompactSlider(
                    label = "Green",
                    value = lg,
                    valueRange = 0f..1f,
                    valueText = "${(lg * 255).roundToInt()}",
                    accentColor = Color(0xFF69DB7C),
                    enabled = !node.locked,
                    onValueChange = { ng ->
                        onUpdateLight { cur -> cur.copy(color = floatArrayOf(lr, ng, lb)) }
                    }
                )
                LabeledCompactSlider(
                    label = "Blue",
                    value = lb,
                    valueRange = 0f..1f,
                    valueText = "${(lb * 255).roundToInt()}",
                    accentColor = Color(0xFF4DABF7),
                    enabled = !node.locked,
                    onValueChange = { nb ->
                        onUpdateLight { cur -> cur.copy(color = floatArrayOf(lr, lg, nb)) }
                    }
                )
            }
        }

        // Photometric Intensity, Range & Cone Angles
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
                    text = "Photometrics & Falloff",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                LabeledCompactSlider(
                    label = "Intensity",
                    value = light.intensity.coerceIn(0.1f, 20.0f),
                    valueRange = 0.1f..20.0f,
                    valueText = String.format("%.2f", light.intensity),
                    enabled = !node.locked,
                    onValueChange = { v -> onUpdateLight { it.copy(intensity = v) } }
                )

                LabeledCompactSlider(
                    label = "Range",
                    value = light.range.coerceIn(1.0f, 100.0f),
                    valueRange = 1.0f..100.0f,
                    valueText = String.format("%.1f m", light.range),
                    enabled = !node.locked,
                    onValueChange = { v -> onUpdateLight { it.copy(range = v) } }
                )

                if (light.kind == LightKind.SPOT || light.kind == LightKind.AREA) {
                    LabeledCompactSlider(
                        label = "Inner Cone Angle",
                        value = light.spotInnerAngleDeg.coerceIn(1f, 85f),
                        valueRange = 1f..85f,
                        valueText = "${light.spotInnerAngleDeg.roundToInt()}°",
                        enabled = !node.locked,
                        onValueChange = { inner ->
                            onUpdateLight { cur ->
                                cur.copy(
                                    spotInnerAngleDeg = inner,
                                    spotOuterAngleDeg = max(cur.spotOuterAngleDeg, inner + 1f).coerceAtMost(90f)
                                )
                            }
                        }
                    )
                    LabeledCompactSlider(
                        label = "Outer Cone Angle",
                        value = light.spotOuterAngleDeg.coerceIn(5f, 90f),
                        valueRange = 5f..90f,
                        valueText = "${light.spotOuterAngleDeg.roundToInt()}°",
                        enabled = !node.locked,
                        onValueChange = { outer ->
                            onUpdateLight { cur ->
                                cur.copy(
                                    spotOuterAngleDeg = outer,
                                    spotInnerAngleDeg = min(cur.spotInnerAngleDeg, outer - 1f).coerceAtLeast(1f)
                                )
                            }
                        }
                    )
                }
            }
        }

        // Cast Shadows Toggle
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
                        text = "Cast Shadows",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Enable real-time shadow map projection",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = light.castShadows,
                    enabled = !node.locked,
                    onCheckedChange = { cast ->
                        onUpdateLight { it.copy(castShadows = cast) }
                    }
                )
            }
        }
    }
}

// ============================================================================
// 5. SCULPT TAB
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
// 6. RIG TAB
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
