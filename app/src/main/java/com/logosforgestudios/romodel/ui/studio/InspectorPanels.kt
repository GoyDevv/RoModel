package com.logosforgestudios.romodel.ui.studio

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileMove
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LinearScale
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Vignette
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.logosforgestudios.romodel.engine.math.Vec3
import com.logosforgestudios.romodel.engine.scene.EnvironmentPreset
import com.logosforgestudios.romodel.engine.scene.InteractionMode
import com.logosforgestudios.romodel.engine.scene.LightData
import com.logosforgestudios.romodel.engine.scene.LightKind
import com.logosforgestudios.romodel.engine.scene.MaterialData
import com.logosforgestudios.romodel.engine.scene.NodeType
import com.logosforgestudios.romodel.engine.scene.PostProcessSettings
import com.logosforgestudios.romodel.engine.scene.SceneNode
import com.logosforgestudios.romodel.engine.scene.SculptBrush
import com.logosforgestudios.romodel.engine.scene.ShadingMode
import com.logosforgestudios.romodel.engine.scene.ToneMappingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// ============================================================================
// 1. COMPACT LEFT HIERARCHY EXPLORER PANEL (ROOT POST-FX + TICK CHECKBOXES)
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

@Composable
fun HierarchyExplorerPanel(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val nodes = state.scene.nodes
    val postProcess = state.scene.postProcess
    val expandedMap = remember { mutableStateMapOf<String, Boolean>() }
    var postProcessExpanded by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var renamingNode by remember { mutableStateOf<SceneNode?>(null) }
    var reparentingNode by remember { mutableStateOf<SceneNode?>(null) }

    val flattened = remember(nodes, expandedMap.toMap(), searchQuery) {
        buildHierarchyList(nodes, expandedMap, searchQuery)
    }

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Panel Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountTree,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Hierarchy",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Text(
                    text = "${nodes.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Compact Search Bar
            CompactSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            )

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Scrollable Tree: Post-Processing Root -> All Scene Objects indented underneath
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                // ROOT PARENT ROW: Post-Processing
                PostProcessRootRow(
                    enabled = postProcess.enabled,
                    selected = state.postProcessSelected,
                    expanded = postProcessExpanded,
                    onToggleExpand = { postProcessExpanded = !postProcessExpanded },
                    onSelect = { viewModel.selectPostProcess() },
                    onToggleEnabled = { checked ->
                        viewModel.updatePostProcess { it.copy(enabled = checked) }
                    }
                )

                // SCENE OBJECTS INDENTED UNDER POST-PROCESSING
                if (postProcessExpanded || searchQuery.isNotBlank()) {
                    if (flattened.isEmpty()) {
                        Text(
                            text = if (nodes.isEmpty()) "No objects in scene" else "No matches",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 4.dp)
                        )
                    } else {
                        flattened.forEach { entry ->
                            val node = entry.node
                            val isSelected = node.id == state.selectedNodeId && !state.postProcessSelected
                            val isExpanded = expandedMap[node.id] ?: true
                            CompactHierarchyNodeRow(
                                node = node,
                                depth = entry.depth,
                                hasChildren = entry.hasChildren,
                                isExpanded = isExpanded,
                                selected = isSelected,
                                onToggleExpand = { expandedMap[node.id] = !isExpanded },
                                onSelect = { viewModel.selectNode(node.id) },
                                onToggleVisibility = { viewModel.toggleVisibility(node.id) },
                                onAddChild = { typeId ->
                                    expandedMap[node.id] = true
                                    viewModel.addChildPrimitive(node.id, typeId)
                                },
                                onOpenRename = { renamingNode = node },
                                onOpenReparent = { reparentingNode = node },
                                onDuplicate = { viewModel.duplicateNode(node.id) },
                                onDelete = { viewModel.deleteNode(node.id) }
                            )
                        }
                    }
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
                viewModel.renameNode(target.id, newName)
                renamingNode = null
            }
        )
    }

    // Reparent Dialog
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
                viewModel.reparentNode(target.id, newParentId)
                reparentingNode = null
            }
        )
    }
}

@Composable
private fun CompactSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        modifier = modifier.height(30.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = "Search",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = "Filter...",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        maxLines = 1
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.labelSmall.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Clear",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(14.dp)
                        .clickable { onQueryChange("") }
                )
            }
        }
    }
}

@Composable
private fun CompactTickCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    contentDescription: String = "Toggle"
) {
    Box(
        modifier = Modifier
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) accentColor else Color.Transparent)
                .border(
                    width = 1.5.dp,
                    color = if (checked) accentColor else MaterialTheme.colorScheme.outline,
                    shape = RoundedCornerShape(4.dp)
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

@Composable
private fun PostProcessRootRow(
    enabled: Boolean,
    selected: Boolean,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(9.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.tertiary
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(onClick = onToggleExpand),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }

            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = "Post-Processing",
                tint = if (enabled) {
                    MaterialTheme.colorScheme.tertiary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
                modifier = Modifier.size(15.dp)
            )

            Text(
                text = "Post-Processing",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (selected) {
                    MaterialTheme.colorScheme.onTertiaryContainer
                } else if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )

            CompactTickCheckbox(
                checked = enabled,
                onCheckedChange = onToggleEnabled,
                accentColor = MaterialTheme.colorScheme.tertiary,
                contentDescription = "Toggle Post-Processing"
            )
        }
    }
}

@Composable
private fun CompactHierarchyNodeRow(
    node: SceneNode,
    depth: Int,
    hasChildren: Boolean,
    isExpanded: Boolean,
    selected: Boolean,
    onToggleExpand: () -> Unit,
    onSelect: () -> Unit,
    onToggleVisibility: () -> Unit,
    onAddChild: (String) -> Unit,
    onOpenRename: () -> Unit,
    onOpenReparent: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val typeIcon = nodeDisplayIcon(node, isExpanded, hasChildren)
    val indentDp = ((depth + 1).coerceAtMost(6) * 12).dp
    var addChildMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.78f)
            } else {
                Color.Transparent
            },
            border = if (selected) {
                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onSelect)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (hasChildren) {
                    Box(
                        modifier = Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .clickable(onClick = onToggleExpand),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isExpanded) Icons.Rounded.ExpandMore else Icons.Rounded.ChevronRight,
                            contentDescription = if (isExpanded) "Collapse" else "Expand",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(12.dp))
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
                    modifier = Modifier.size(14.dp)
                )

                Text(
                    text = node.name,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (node.visible) {
                        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (node.locked) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.75f),
                        modifier = Modifier.size(12.dp)
                    )
                }

                CompactTickCheckbox(
                    checked = node.visible,
                    onCheckedChange = { onToggleVisibility() },
                    accentColor = MaterialTheme.colorScheme.primary,
                    contentDescription = if (node.visible) "Hide ${node.name}" else "Show ${node.name}"
                )
            }
        }

        // Compact inline action strip ONLY for the currently selected node (+, Rename, Reparent, Copy, Del)
        if (selected) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 2.dp, vertical = 1.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box {
                    MiniActionPill(
                        label = "+",
                        onClick = { addChildMenuExpanded = true }
                    )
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

                MiniActionPill(
                    label = "Rename",
                    onClick = onOpenRename,
                    modifier = Modifier.weight(1f)
                )
                MiniActionPill(
                    label = "Reparent",
                    onClick = onOpenReparent,
                    modifier = Modifier.weight(1f)
                )
                MiniActionPill(
                    label = "Copy",
                    onClick = onDuplicate
                )
                MiniActionPill(
                    label = "Del",
                    destructive = true,
                    onClick = onDelete
                )
            }
        }
    }
}

@Composable
private fun MiniActionPill(
    label: String,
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
        shape = RoundedCornerShape(6.dp),
        color = bg,
        modifier = modifier.height(22.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 5.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.SemiBold,
                color = fg,
                maxLines = 1
            )
        }
    }
}

// ============================================================================
// 2. UNIFIED COLLAPSIBLE RIGHT PROPERTIES PANEL (NO HORIZONTAL TAB BAR!)
// ============================================================================

@Composable
fun InspectorPanel(
    state: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val selectedNode = remember(state.scene.nodes, state.selectedNodeId, state.sceneVersion) {
        state.selectedNodeId?.let { id -> state.scene.findNode(id) }
    }
    var renamingNode by remember { mutableStateOf<SceneNode?>(null) }
    var reparentingNode by remember { mutableStateOf<SceneNode?>(null) }

    val subtitleLabel = when {
        state.postProcessSelected -> "Post-Processing"
        selectedNode != null -> selectedNode.name
        else -> "No Selection"
    }

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Unified Properties Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (state.postProcessSelected) Icons.Rounded.AutoAwesome else Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = if (state.postProcessSelected) {
                            MaterialTheme.colorScheme.tertiary
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Properties",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                        Text(
                            text = subtitleLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (state.postProcessSelected) {
                    Switch(
                        checked = state.scene.postProcess.enabled,
                        onCheckedChange = { enabled ->
                            viewModel.updatePostProcess { it.copy(enabled = enabled) }
                        }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Single Vertically Scrollable Column of Collapsible Accordion Boxes
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    state.postProcessSelected -> {
                        PostProcessAccordionContent(
                            postProcess = state.scene.postProcess,
                            onUpdatePostProcess = { transform -> viewModel.updatePostProcess(transform) },
                            onApplyEnvironmentPreset = { preset -> viewModel.applyEnvironmentPreset(preset) }
                        )
                    }

                    selectedNode != null -> {
                        // 1. Transform (expanded by default)
                        CollapsibleSection(
                            title = "Transform",
                            icon = Icons.Rounded.Tune,
                            initiallyExpanded = true
                        ) {
                            TransformSectionContent(
                                selectedNode = selectedNode,
                                onUpdatePosition = { pos, undo ->
                                    viewModel.updateTransform(pos = pos, pushUndo = undo)
                                },
                                onUpdateRotation = { rot, undo ->
                                    viewModel.updateTransform(rotDeg = rot, pushUndo = undo)
                                },
                                onUpdateScale = { scl, undo ->
                                    viewModel.updateTransform(scale = scl, pushUndo = undo)
                                },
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
                        }

                        // 2. Material (MESH) or Light (LIGHT) — expanded by default
                        if (selectedNode.type == NodeType.LIGHT && selectedNode.light != null) {
                            CollapsibleSection(
                                title = "Light",
                                icon = Icons.Rounded.Lightbulb,
                                initiallyExpanded = true
                            ) {
                                LightSectionContent(
                                    node = selectedNode,
                                    light = selectedNode.light,
                                    onUpdateLight = { transform -> viewModel.updateSelectedLight(transform) }
                                )
                            }
                        } else if (selectedNode.type == NodeType.MESH) {
                            CollapsibleSection(
                                title = "Material",
                                icon = Icons.Rounded.Palette,
                                initiallyExpanded = true
                            ) {
                                MaterialSectionContent(
                                    selectedNode = selectedNode,
                                    isWireframeMode = state.shadingMode == ShadingMode.WIREFRAME,
                                    onUpdateMaterial = { transform -> viewModel.updateMaterial(transform) },
                                    onToggleWireframeOverlay = { enabled ->
                                        viewModel.setShadingMode(
                                            if (enabled) ShadingMode.WIREFRAME else ShadingMode.PBR
                                        )
                                    }
                                )
                            }
                        }

                        // 3. Sculpt (collapsed by default, auto-expands in SCULPT mode)
                        CollapsibleSection(
                            title = "Sculpt",
                            icon = Icons.Rounded.Brush,
                            initiallyExpanded = state.interactionMode == InteractionMode.SCULPT,
                            autoExpandTrigger = state.interactionMode == InteractionMode.SCULPT
                        ) {
                            SculptSectionContent(
                                activeBrush = state.sculptBrush,
                                brushRadius = state.sculptRadius,
                                brushStrength = state.sculptStrength,
                                onSelectBrush = { viewModel.setSculptBrush(it) },
                                onChangeRadius = { viewModel.setSculptRadius(it) },
                                onChangeStrength = { viewModel.setSculptStrength(it) }
                            )
                        }

                        // 4. Rigging & Bones (collapsed by default, auto-expands for BONE or POSE mode)
                        val shouldAutoExpandRig = selectedNode.type == NodeType.BONE ||
                            state.interactionMode == InteractionMode.POSE
                        CollapsibleSection(
                            title = "Rigging & Bones",
                            icon = Icons.Rounded.AccessibilityNew,
                            initiallyExpanded = shouldAutoExpandRig,
                            autoExpandTrigger = shouldAutoExpandRig
                        ) {
                            RigSectionContent(
                                nodes = state.scene.nodes,
                                selectedNodeId = state.selectedNodeId,
                                onSelectBone = { viewModel.selectNode(it) },
                                onAddBone = { viewModel.addPrimitive("Bone") },
                                onAddR6Rig = { viewModel.addPrimitive("R6Rig") },
                                onAddR15Rig = { viewModel.addPrimitive("R15Rig") },
                                onAutoBindWeights = { viewModel.autoBindSelectedRig() }
                            )
                        }

                        // 5. Object Actions (Rename, Reparent, Duplicate, Lock, Delete)
                        CollapsibleSection(
                            title = "Object Actions",
                            icon = Icons.Rounded.Build,
                            initiallyExpanded = false
                        ) {
                            ObjectActionsSectionContent(
                                node = selectedNode,
                                onRename = { renamingNode = selectedNode },
                                onReparent = { reparentingNode = selectedNode },
                                onDuplicate = { viewModel.duplicateNode(selectedNode.id) },
                                onToggleLock = { viewModel.toggleLock(selectedNode.id) },
                                onDelete = { viewModel.deleteNode(selectedNode.id) }
                            )
                        }
                    }

                    else -> {
                        EmptyInspectorCard(
                            "Select an object in the viewport or Hierarchy, or tap Post-Processing to edit global render effects."
                        )
                    }
                }
            }
        }
    }

    renamingNode?.let { target ->
        RenameNodeDialog(
            currentName = target.name,
            onDismiss = { renamingNode = null },
            onConfirm = { newName ->
                viewModel.renameNode(target.id, newName)
                renamingNode = null
            }
        )
    }

    reparentingNode?.let { target ->
        val blockedIds = remember(state.scene.nodes, target.id) {
            collectDescendantIds(state.scene.nodes, target.id)
        }
        val validParents = remember(state.scene.nodes, blockedIds) {
            state.scene.nodes.filter { it.id !in blockedIds }
        }
        ReparentNodeDialog(
            node = target,
            validParents = validParents,
            onDismiss = { reparentingNode = null },
            onSelectParent = { newParentId ->
                viewModel.reparentNode(target.id, newParentId)
                reparentingNode = null
            }
        )
    }
}

@Composable
private fun CollapsibleSection(
    title: String,
    icon: ImageVector,
    initiallyExpanded: Boolean = true,
    autoExpandTrigger: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(initiallyExpanded) }
    LaunchedEffect(autoExpandTrigger) {
        if (autoExpandTrigger) {
            expanded = true
        }
    }
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(180),
        label = "collapsibleChevron"
    )

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expanded = !expanded }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse $title" else "Expand $title",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(chevronRotation)
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                exit = shrinkVertically(tween(160)) + fadeOut(tween(120))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = content
                )
            }
        }
    }
}

// ============================================================================
// 3. POST-PROCESSING COLLAPSIBLE SECTIONS
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PostProcessAccordionContent(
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

    // 1. Environment & Sky
    CollapsibleSection(
        title = "Environment & Sky",
        icon = Icons.Rounded.Public,
        initiallyExpanded = true
    ) {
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
                    modifier = Modifier.height(28.dp)
                )
            }
        }
        LabeledCompactSlider(
            label = "Ambient Intensity",
            value = postProcess.ambientIntensity.coerceIn(0f, 3.0f),
            valueRange = 0f..3.0f,
            valueText = String.format(Locale.US, "%.2f", postProcess.ambientIntensity),
            onValueChange = { v -> onUpdatePostProcess { it.copy(ambientIntensity = v) } }
        )
    }

    // 2. Tone Mapping & Color
    CollapsibleSection(
        title = "Tone Mapping & Color",
        icon = Icons.Rounded.ColorLens,
        initiallyExpanded = true
    ) {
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
                    modifier = Modifier.height(28.dp)
                )
            }
        }
        LabeledCompactSlider(
            label = "Exposure",
            value = postProcess.exposure.coerceIn(0.2f, 3.0f),
            valueRange = 0.2f..3.0f,
            valueText = String.format(Locale.US, "%.2f EV", postProcess.exposure),
            enabled = postProcess.enabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(exposure = v) } }
        )
        LabeledCompactSlider(
            label = "Contrast",
            value = postProcess.contrast.coerceIn(0.5f, 1.8f),
            valueRange = 0.5f..1.8f,
            valueText = String.format(Locale.US, "%.2f", postProcess.contrast),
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
            valueText = String.format(Locale.US, "%+.2f", postProcess.temperature),
            enabled = postProcess.enabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(temperature = v) } }
        )
    }

    // 3. Bloom & SSAO
    CollapsibleSection(
        title = "Bloom & SSAO",
        icon = Icons.Rounded.BlurOn,
        initiallyExpanded = false
    ) {
        CompactSwitchRow(
            label = "Bloom",
            checked = postProcess.bloomEnabled,
            enabled = postProcess.enabled,
            onCheckedChange = { checked -> onUpdatePostProcess { it.copy(bloomEnabled = checked) } }
        )
        LabeledCompactSlider(
            label = "Bloom Strength",
            value = postProcess.bloomStrength.coerceIn(0f, 1.2f),
            valueRange = 0f..1.2f,
            valueText = String.format(Locale.US, "%.2f", postProcess.bloomStrength),
            enabled = postProcess.enabled && postProcess.bloomEnabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(bloomStrength = v) } }
        )
        CompactSwitchRow(
            label = "Highlight Threshold",
            checked = postProcess.bloomThreshold,
            enabled = postProcess.enabled && postProcess.bloomEnabled,
            onCheckedChange = { checked -> onUpdatePostProcess { it.copy(bloomThreshold = checked) } }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        CompactSwitchRow(
            label = "Ambient Occlusion (SSAO)",
            checked = postProcess.ssaoEnabled,
            enabled = postProcess.enabled,
            onCheckedChange = { checked -> onUpdatePostProcess { it.copy(ssaoEnabled = checked) } }
        )
        LabeledCompactSlider(
            label = "SSAO Radius",
            value = postProcess.ssaoRadius.coerceIn(0.05f, 1.5f),
            valueRange = 0.05f..1.5f,
            valueText = String.format(Locale.US, "%.2f m", postProcess.ssaoRadius),
            enabled = postProcess.enabled && postProcess.ssaoEnabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(ssaoRadius = v) } }
        )
        LabeledCompactSlider(
            label = "SSAO Intensity",
            value = postProcess.ssaoIntensity.coerceIn(0f, 2.0f),
            valueRange = 0f..2.0f,
            valueText = String.format(Locale.US, "%.2f", postProcess.ssaoIntensity),
            enabled = postProcess.enabled && postProcess.ssaoEnabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(ssaoIntensity = v) } }
        )
    }

    // 4. Vignette & Fog
    CollapsibleSection(
        title = "Vignette & Fog",
        icon = Icons.Rounded.Vignette,
        initiallyExpanded = false
    ) {
        CompactSwitchRow(
            label = "Vignette",
            checked = postProcess.vignetteEnabled,
            enabled = postProcess.enabled,
            onCheckedChange = { checked -> onUpdatePostProcess { it.copy(vignetteEnabled = checked) } }
        )
        LabeledCompactSlider(
            label = "Vignette Strength",
            value = postProcess.vignetteStrength.coerceIn(0f, 1.0f),
            valueRange = 0f..1.0f,
            valueText = "${(postProcess.vignetteStrength * 100).roundToInt()}%",
            enabled = postProcess.enabled && postProcess.vignetteEnabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(vignetteStrength = v) } }
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        CompactSwitchRow(
            label = "Atmospheric Fog",
            checked = postProcess.fogEnabled,
            enabled = postProcess.enabled,
            onCheckedChange = { checked -> onUpdatePostProcess { it.copy(fogEnabled = checked) } }
        )
        LabeledCompactSlider(
            label = "Fog Density",
            value = postProcess.fogDensity.coerceIn(0f, 0.3f),
            valueRange = 0f..0.3f,
            valueText = String.format(Locale.US, "%.3f", postProcess.fogDensity),
            enabled = postProcess.enabled && postProcess.fogEnabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(fogDensity = v) } }
        )
        LabeledCompactSlider(
            label = "Start Distance",
            value = postProcess.fogDistance.coerceIn(0f, 30f),
            valueRange = 0f..30f,
            valueText = String.format(Locale.US, "%.1f m", postProcess.fogDistance),
            enabled = postProcess.enabled && postProcess.fogEnabled,
            onValueChange = { v -> onUpdatePostProcess { it.copy(fogDistance = v) } }
        )
    }

    // 5. Anti-Aliasing
    CollapsibleSection(
        title = "Anti-Aliasing",
        icon = Icons.Rounded.HighQuality,
        initiallyExpanded = false
    ) {
        CompactSwitchRow(
            label = "FXAA Anti-Aliasing",
            checked = postProcess.fxaaEnabled,
            enabled = postProcess.enabled,
            onCheckedChange = { checked -> onUpdatePostProcess { it.copy(fxaaEnabled = checked) } }
        )
        CompactSwitchRow(
            label = "Temporal Dithering",
            checked = postProcess.ditheringEnabled,
            enabled = postProcess.enabled,
            onCheckedChange = { checked -> onUpdatePostProcess { it.copy(ditheringEnabled = checked) } }
        )
    }
}

// ============================================================================
// 4. TRANSFORM SECTION (UNLIMITED NUMERIC INPUT + RELATIVE OFFSET SCRUB + LOCK)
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
private fun TransformSectionContent(
    selectedNode: SceneNode,
    onUpdatePosition: (Vec3, Boolean) -> Unit,
    onUpdateRotation: (Vec3, Boolean) -> Unit,
    onUpdateScale: (Vec3, Boolean) -> Unit,
    onResetTransform: () -> Unit,
    onMeshOp: (String) -> Unit
) {
    val t = selectedNode.transform
    val enabled = !selectedNode.locked
    var uniformScale by remember(selectedNode.id) { mutableStateOf(false) }

    // Top Action Bar: Uniform Scale Lock + Reset Transform
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            onClick = { uniformScale = !uniformScale },
            shape = RoundedCornerShape(10.dp),
            color = if (uniformScale) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            },
            border = BorderStroke(
                1.dp,
                if (uniformScale) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)
                } else {
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                }
            ),
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (uniformScale) Icons.Rounded.Link else Icons.Rounded.LinkOff,
                    contentDescription = "Uniform Scale Lock",
                    tint = if (uniformScale) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (uniformScale) "Uniform Lock" else "Free Scale",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (uniformScale) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
        }

        FilledTonalButton(
            onClick = onResetTransform,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
            modifier = Modifier.height(30.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = "Reset Transform",
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(3.dp))
            Text("Reset", style = MaterialTheme.typography.labelSmall)
        }
    }

    // Position (Unlimited numeric + offset scrub)
    UnlimitedTransformGroup(
        title = "Position",
        vec = t.position,
        nudgeStep = 0.25f,
        baseScrubDelta = 2.0f,
        minValue = null,
        enabled = enabled,
        onChange = { next, pushUndo -> onUpdatePosition(next, pushUndo) }
    )

    // Rotation (Unlimited degrees + offset scrub)
    UnlimitedTransformGroup(
        title = "Rotation (°)",
        vec = t.rotationDeg,
        nudgeStep = 5.0f,
        baseScrubDelta = 45.0f,
        minValue = null,
        enabled = enabled,
        onChange = { next, pushUndo -> onUpdateRotation(next, pushUndo) }
    )

    // Scale (Unlimited upper bound! Relative offset scrub + uniform lock)
    UnlimitedTransformGroup(
        title = if (uniformScale) "Scale (Uniform)" else "Scale",
        vec = t.scale,
        nudgeStep = 0.1f,
        baseScrubDelta = 1.0f,
        minValue = 0.001f,
        proportionalScrub = true,
        enabled = enabled,
        onChange = { next, pushUndo ->
            if (uniformScale) {
                val cur = t.scale
                val ratio = when {
                    abs(next.x - cur.x) > 1e-5f -> if (abs(cur.x) > 1e-4f) next.x / cur.x else next.x
                    abs(next.y - cur.y) > 1e-5f -> if (abs(cur.y) > 1e-4f) next.y / cur.y else next.y
                    abs(next.z - cur.z) > 1e-5f -> if (abs(cur.z) > 1e-4f) next.z / cur.z else next.z
                    else -> 1f
                }
                val scaled = Vec3(
                    x = (cur.x * ratio).coerceAtLeast(0.001f),
                    y = (cur.y * ratio).coerceAtLeast(0.001f),
                    z = (cur.z * ratio).coerceAtLeast(0.001f)
                )
                onUpdateScale(scaled, pushUndo)
            } else {
                onUpdateScale(next, pushUndo)
            }
        }
    )

    if (selectedNode.mesh != null) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        Text(
            text = "Mesh Modeling",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            QUICK_MESH_OPS.forEach { op ->
                FilledTonalButton(
                    onClick = { onMeshOp(op.opId) },
                    enabled = enabled,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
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
private fun UnlimitedTransformGroup(
    title: String,
    vec: Vec3,
    nudgeStep: Float,
    baseScrubDelta: Float,
    minValue: Float?,
    proportionalScrub: Boolean = false,
    enabled: Boolean,
    onChange: (Vec3, Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            UnlimitedAxisRow(
                axis = "X",
                axisColor = Color(0xFFFF6B6B),
                value = vec.x,
                nudgeStep = nudgeStep,
                baseScrubDelta = baseScrubDelta,
                minValue = minValue,
                proportionalScrub = proportionalScrub,
                enabled = enabled,
                onValueChange = { nextX, pushUndo -> onChange(Vec3(nextX, vec.y, vec.z), pushUndo) }
            )
            UnlimitedAxisRow(
                axis = "Y",
                axisColor = Color(0xFF69DB7C),
                value = vec.y,
                nudgeStep = nudgeStep,
                baseScrubDelta = baseScrubDelta,
                minValue = minValue,
                proportionalScrub = proportionalScrub,
                enabled = enabled,
                onValueChange = { nextY, pushUndo -> onChange(Vec3(vec.x, nextY, vec.z), pushUndo) }
            )
            UnlimitedAxisRow(
                axis = "Z",
                axisColor = Color(0xFF4DABF7),
                value = vec.z,
                nudgeStep = nudgeStep,
                baseScrubDelta = baseScrubDelta,
                minValue = minValue,
                proportionalScrub = proportionalScrub,
                enabled = enabled,
                onValueChange = { nextZ, pushUndo -> onChange(Vec3(vec.x, vec.y, nextZ), pushUndo) }
            )
        }
    }
}

private fun formatEditableFloat(value: Float): String {
    val cleaned = if (abs(value) < 1e-4f) 0f else value
    val formatted = String.format(Locale.US, "%.2f", cleaned)
    return if (formatted.endsWith(".00")) {
        formatted.dropLast(3)
    } else if (formatted.endsWith("0") && formatted.contains(".")) {
        formatted.dropLast(1)
    } else {
        formatted
    }
}

@Composable
private fun UnlimitedAxisRow(
    axis: String,
    axisColor: Color,
    value: Float,
    nudgeStep: Float,
    baseScrubDelta: Float,
    minValue: Float?,
    proportionalScrub: Boolean,
    enabled: Boolean,
    onValueChange: (Float, Boolean) -> Unit
) {
    val focusManager = LocalFocusManager.current
    var textValue by remember { mutableStateOf(formatEditableFloat(value)) }
    var isFocused by remember { mutableStateOf(false) }

    // Relative offset scrub state (-1f..1f centered at 0f, snaps back on release)
    var scrubOffset by remember { mutableFloatStateOf(0f) }
    var dragStartValue by remember { mutableStateOf<Float?>(null) }

    LaunchedEffect(value, isFocused) {
        if (!isFocused) {
            textValue = formatEditableFloat(value)
        }
    }

    fun sanitize(v: Float): Float = if (minValue != null) v.coerceAtLeast(minValue) else v

    fun commitTypedValue() {
        val parsed = textValue.trim().replace(',', '.').toFloatOrNull()
        if (parsed != null && parsed.isFinite()) {
            val safe = sanitize(parsed)
            textValue = formatEditableFloat(safe)
            if (abs(safe - value) > 1e-5f) {
                onValueChange(safe, true)
            }
        } else {
            textValue = formatEditableFloat(value)
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            // Axis Badge
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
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

            // Minus Nudge Button
            Surface(
                onClick = {
                    val step = if (proportionalScrub) max(nudgeStep, abs(value) * 0.1f) else nudgeStep
                    onValueChange(sanitize(value - step), true)
                },
                enabled = enabled,
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Decrease $axis",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }

            // Editable Unlimited Numeric Input Pill
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.75f),
                border = BorderStroke(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = if (isFocused) axisColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(26.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp)
                ) {
                    BasicTextField(
                        value = textValue,
                        onValueChange = { textValue = it },
                        enabled = enabled,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        ),
                        cursorBrush = SolidColor(axisColor),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                commitTypedValue()
                                focusManager.clearFocus()
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .onFocusChanged { focusState ->
                                if (isFocused && !focusState.isFocused) {
                                    commitTypedValue()
                                }
                                isFocused = focusState.isFocused
                            }
                    )
                }
            }

            // Plus Nudge Button
            Surface(
                onClick = {
                    val step = if (proportionalScrub) max(nudgeStep, abs(value) * 0.1f) else nudgeStep
                    onValueChange(sanitize(value + step), true)
                },
                enabled = enabled,
                shape = RoundedCornerShape(6.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Increase $axis",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        // Centered Relative Offset Scrub Slider (-1..1 -> snaps back to 0 on release, no upper cap!)
        Slider(
            value = scrubOffset,
            onValueChange = { offset ->
                val anchor = dragStartValue ?: value.also { dragStartValue = it }
                scrubOffset = offset
                val dynamicRange = if (proportionalScrub) {
                    max(baseScrubDelta, abs(anchor) * 0.5f)
                } else {
                    baseScrubDelta
                }
                val candidate = sanitize(anchor + offset * dynamicRange)
                onValueChange(candidate, false)
            },
            onValueChangeFinished = {
                val anchor = dragStartValue
                if (anchor != null) {
                    val dynamicRange = if (proportionalScrub) {
                        max(baseScrubDelta, abs(anchor) * 0.5f)
                    } else {
                        baseScrubDelta
                    }
                    val finalVal = sanitize(anchor + scrubOffset * dynamicRange)
                    onValueChange(finalVal, true)
                }
                scrubOffset = 0f
                dragStartValue = null
            },
            valueRange = -1f..1f,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = axisColor,
                activeTrackColor = axisColor.copy(alpha = 0.65f),
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
        )
    }
}

// ============================================================================
// 5. MATERIAL & LIGHT SECTIONS
// ============================================================================

private val MATERIAL_SWATCHES: List<FloatArray> = listOf(
    floatArrayOf(0.84f, 0.86f, 0.90f, 1.0f),
    floatArrayOf(0.95f, 0.34f, 0.34f, 1.0f),
    floatArrayOf(0.98f, 0.65f, 0.22f, 1.0f),
    floatArrayOf(0.96f, 0.84f, 0.28f, 1.0f),
    floatArrayOf(0.32f, 0.82f, 0.56f, 1.0f),
    floatArrayOf(0.24f, 0.78f, 0.88f, 1.0f),
    floatArrayOf(0.35f, 0.54f, 0.96f, 1.0f),
    floatArrayOf(0.68f, 0.44f, 0.96f, 1.0f),
    floatArrayOf(0.92f, 0.44f, 0.74f, 1.0f),
    floatArrayOf(0.56f, 0.40f, 0.28f, 1.0f),
    floatArrayOf(0.24f, 0.26f, 0.31f, 1.0f),
    floatArrayOf(0.08f, 0.09f, 0.11f, 1.0f)
)

private val LIGHT_COLOR_SWATCHES: List<FloatArray> = listOf(
    floatArrayOf(1.00f, 1.00f, 1.00f),
    floatArrayOf(1.00f, 0.95f, 0.84f),
    floatArrayOf(1.00f, 0.78f, 0.50f),
    floatArrayOf(1.00f, 0.52f, 0.30f),
    floatArrayOf(0.76f, 0.88f, 1.00f),
    floatArrayOf(0.32f, 0.84f, 1.00f),
    floatArrayOf(0.94f, 0.36f, 0.86f),
    floatArrayOf(0.45f, 0.96f, 0.62f)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialSectionContent(
    selectedNode: SceneNode,
    isWireframeMode: Boolean,
    onUpdateMaterial: ((MaterialData) -> MaterialData) -> Unit,
    onToggleWireframeOverlay: (Boolean) -> Unit
) {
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
        Text(
            text = "Base Color",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(Color(r, g, b, 1f))
                .border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape)
        )
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        MATERIAL_SWATCHES.forEach { swatch ->
            val isMatch = abs(r - swatch[0]) < 0.03f &&
                abs(g - swatch[1]) < 0.03f &&
                abs(b - swatch[2]) < 0.03f
            Box(
                modifier = Modifier
                    .size(24.dp)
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
            onUpdateMaterial { cur -> cur.copy(baseColor = floatArrayOf(nr, ng, nb, a)) }
        }
    )
    LabeledCompactSlider(
        label = "Red",
        value = r,
        valueRange = 0f..1f,
        valueText = "${(r * 255).roundToInt()}",
        accentColor = Color(0xFFFF6B6B),
        enabled = !selectedNode.locked,
        onValueChange = { nr -> onUpdateMaterial { cur -> cur.copy(baseColor = floatArrayOf(nr, g, b, a)) } }
    )
    LabeledCompactSlider(
        label = "Green",
        value = g,
        valueRange = 0f..1f,
        valueText = "${(g * 255).roundToInt()}",
        accentColor = Color(0xFF69DB7C),
        enabled = !selectedNode.locked,
        onValueChange = { ng -> onUpdateMaterial { cur -> cur.copy(baseColor = floatArrayOf(r, ng, b, a)) } }
    )
    LabeledCompactSlider(
        label = "Blue",
        value = b,
        valueRange = 0f..1f,
        valueText = "${(b * 255).roundToInt()}",
        accentColor = Color(0xFF4DABF7),
        enabled = !selectedNode.locked,
        onValueChange = { nb -> onUpdateMaterial { cur -> cur.copy(baseColor = floatArrayOf(r, g, nb, a)) } }
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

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
        valueText = String.format(Locale.US, "%.2f", mat.emissiveStrength),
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

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

    CompactSwitchRow(
        label = "Wireframe Overlay",
        checked = isWireframeMode,
        enabled = true,
        onCheckedChange = onToggleWireframeOverlay
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LightSectionContent(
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

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        lightKinds.forEach { (kind, label) ->
            FilterChip(
                selected = light.kind == kind,
                enabled = !node.locked,
                onClick = { onUpdateLight { it.copy(kind = kind) } },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer
                ),
                modifier = Modifier.height(28.dp)
            )
        }
    }

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        LIGHT_COLOR_SWATCHES.forEach { swatch ->
            val isMatch = abs(lr - swatch[0]) < 0.03f &&
                abs(lg - swatch[1]) < 0.03f &&
                abs(lb - swatch[2]) < 0.03f
            Box(
                modifier = Modifier
                    .size(24.dp)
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
        onValueChange = { nr -> onUpdateLight { cur -> cur.copy(color = floatArrayOf(nr, lg, lb)) } }
    )
    LabeledCompactSlider(
        label = "Green",
        value = lg,
        valueRange = 0f..1f,
        valueText = "${(lg * 255).roundToInt()}",
        accentColor = Color(0xFF69DB7C),
        enabled = !node.locked,
        onValueChange = { ng -> onUpdateLight { cur -> cur.copy(color = floatArrayOf(lr, ng, lb)) } }
    )
    LabeledCompactSlider(
        label = "Blue",
        value = lb,
        valueRange = 0f..1f,
        valueText = "${(lb * 255).roundToInt()}",
        accentColor = Color(0xFF4DABF7),
        enabled = !node.locked,
        onValueChange = { nb -> onUpdateLight { cur -> cur.copy(color = floatArrayOf(lr, lg, nb)) } }
    )

    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

    LabeledCompactSlider(
        label = "Intensity",
        value = light.intensity.coerceIn(0.1f, 20.0f),
        valueRange = 0.1f..20.0f,
        valueText = String.format(Locale.US, "%.2f", light.intensity),
        enabled = !node.locked,
        onValueChange = { v -> onUpdateLight { it.copy(intensity = v) } }
    )
    LabeledCompactSlider(
        label = "Range",
        value = light.range.coerceIn(1.0f, 100.0f),
        valueRange = 1.0f..100.0f,
        valueText = String.format(Locale.US, "%.1f m", light.range),
        enabled = !node.locked,
        onValueChange = { v -> onUpdateLight { it.copy(range = v) } }
    )

    if (light.kind == LightKind.SPOT || light.kind == LightKind.AREA) {
        LabeledCompactSlider(
            label = "Inner Cone",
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
            label = "Outer Cone",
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

    CompactSwitchRow(
        label = "Cast Shadows",
        checked = light.castShadows,
        enabled = !node.locked,
        onCheckedChange = { cast -> onUpdateLight { it.copy(castShadows = cast) } }
    )
}

// ============================================================================
// 6. SCULPT, RIGGING & OBJECT ACTIONS SECTIONS
// ============================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SculptSectionContent(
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

    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        brushLabels.forEach { (brush, label) ->
            val selected = activeBrush == brush
            FilterChip(
                selected = selected,
                onClick = { onSelectBrush(brush) },
                label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                leadingIcon = if (selected) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.AutoFixHigh,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                } else {
                    null
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                ),
                modifier = Modifier.height(28.dp)
            )
        }
    }

    LabeledCompactSlider(
        label = "Radius",
        value = brushRadius.coerceIn(0.05f, 3.0f),
        valueRange = 0.05f..3.0f,
        valueText = String.format(Locale.US, "%.2f m", brushRadius),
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

@Composable
private fun RigSectionContent(
    nodes: List<SceneNode>,
    selectedNodeId: String?,
    onSelectBone: (String) -> Unit,
    onAddBone: () -> Unit,
    onAddR6Rig: () -> Unit,
    onAddR15Rig: () -> Unit,
    onAutoBindWeights: () -> Unit
) {
    val bones = remember(nodes) { nodes.filter { it.type == NodeType.BONE } }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        FilledTonalButton(
            onClick = onAddBone,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text("Bone", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        FilledTonalButton(
            onClick = onAddR6Rig,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
        ) {
            Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text("R6", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
        FilledTonalButton(
            onClick = onAddR15Rig,
            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
            modifier = Modifier
                .weight(1f)
                .height(30.dp)
        ) {
            Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(2.dp))
            Text("R15", style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }

    Button(
        onClick = onAutoBindWeights,
        enabled = bones.isNotEmpty(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
    ) {
        Icon(Icons.Rounded.Link, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text("Auto-Bind Weights", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }

    if (bones.isEmpty()) {
        Text(
            text = "No bones yet. Add a Bone or R6/R15 preset.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            bones.forEach { bone ->
                val selected = bone.id == selectedNodeId
                Surface(
                    onClick = { onSelectBone(bone.id) },
                    shape = RoundedCornerShape(8.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LinearScale,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = bone.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val len = bone.bone?.length ?: 0.5f
                        Text(
                            text = String.format(Locale.US, "%.2fm", len),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ObjectActionsSectionContent(
    node: SceneNode,
    onRename: () -> Unit,
    onReparent: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilledTonalButton(
            onClick = onRename,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
        ) {
            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Rename", style = MaterialTheme.typography.labelSmall)
        }
        FilledTonalButton(
            onClick = onReparent,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
        ) {
            Icon(Icons.Rounded.DriveFileMove, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Reparent", style = MaterialTheme.typography.labelSmall)
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        FilledTonalButton(
            onClick = onDuplicate,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
        ) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text("Duplicate", style = MaterialTheme.typography.labelSmall)
        }
        FilledTonalButton(
            onClick = onToggleLock,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
            modifier = Modifier
                .weight(1f)
                .height(32.dp)
        ) {
            Icon(
                imageVector = if (node.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                contentDescription = null,
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(if (node.locked) "Unlock" else "Lock", style = MaterialTheme.typography.labelSmall)
        }
    }
    Button(
        onClick = onDelete,
        enabled = !node.locked,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        ),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .height(32.dp)
    ) {
        Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(15.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text("Delete Object", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

// ============================================================================
// 7. DIALOGS & SHARED HELPERS
// ============================================================================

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

@Composable
private fun CompactSwitchRow(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            },
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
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
                .height(24.dp)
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
