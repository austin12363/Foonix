package org.foonix.feature.layout

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.FylLayout
import org.foonix.core.model.FylWidgetNode
import java.util.UUID

/**
 * Miniature Canvas wireframe preview of any [FylLayout] tree, shared between
 * `LayoutEditorScreen` and `QuickSetupWizard`.
 */
@Composable
fun LayoutMiniPreview(
    layout: FylLayout,
    modifier: Modifier = Modifier,
    primaryColor: Color = MaterialTheme.colorScheme.primary,
    paneColor: Color = MaterialTheme.colorScheme.surfaceVariant,
) {
    Canvas(modifier = modifier) {
        fun drawNode(node: FylWidgetNode, left: Float, top: Float, width: Float, height: Float) {
            val gap = 3f
            if (FylCodec.isSplitterType(node.type) && node.children.isNotEmpty()) {
                val isHoriz = node.type == FylCodec.TYPE_SPLITTER_HORIZONTAL ||
                    node.orientation.equals("horizontal", ignoreCase = true)
                val totalW = node.children.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(0.01f)
                var cursor = if (isHoriz) left else top
                node.children.forEach { child ->
                    val frac = (child.weight / totalW).coerceAtLeast(0.08f)
                    if (isHoriz) {
                        val cw = width * frac - gap
                        drawNode(child, cursor, top, cw.coerceAtLeast(2f), height)
                        cursor += width * frac
                    } else {
                        val ch = height * frac - gap
                        drawNode(child, left, cursor, width, ch.coerceAtLeast(2f))
                        cursor += height * frac
                    }
                }
            } else {
                val fill = when (node.type) {
                    "PlayerControls", "WaveBar" -> primaryColor.copy(alpha = 0.72f)
                    "ArtworkPanel", "AlbumGallery" -> primaryColor.copy(alpha = 0.35f)
                    else -> paneColor
                }
                drawRoundRect(
                    color = fill,
                    topLeft = Offset(left, top),
                    size = Size(width.coerceAtLeast(2f), height.coerceAtLeast(2f)),
                    cornerRadius = CornerRadius(4f, 4f),
                )
            }
        }
        drawNode(layout.root, 0f, 0f, size.width, size.height)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutEditorScreen(
    activeLayout: FylLayout,
    onLayoutChange: (FylLayout) -> Unit,
    presets: List<FylLayout> = FoonixPresets.allPresets,
    onExportFylJson: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var addTargetParentId by remember { mutableStateOf<String?>(null) }
    var showImportDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf<String?>(null) }

    val flattenedTree = remember(activeLayout) {
        buildList {
            fun walk(node: FylWidgetNode, parentId: String?, depth: Int, index: Int, siblingCount: Int) {
                add(FlatTreeItem(node, parentId, depth, index, siblingCount))
                node.children.forEachIndexed { i, child ->
                    walk(child, node.id, depth + 1, i, node.children.size)
                }
            }
            walk(activeLayout.root, null, 0, 0, 1)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Layout Editor") },
                actions = {
                    IconButton(onClick = {
                        importText = ""
                        importError = null
                        showImportDialog = true
                    }) {
                        Icon(Icons.Default.FileDownload, contentDescription = "Import .fyl")
                    }
                    IconButton(onClick = { showExportDialog = true }) {
                        Icon(Icons.Default.FileUpload, contentDescription = "Export .fyl")
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Presets", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(presets, key = { it.id }) { preset ->
                        val selected = preset.id == activeLayout.id
                        Card(
                            modifier = Modifier
                                .width(136.dp)
                                .border(
                                    width = if (selected) 2.dp else 0.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { onLayoutChange(preset) },
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                LayoutMiniPreview(
                                    layout = preset,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(64.dp),
                                )
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Widget Tree (${activeLayout.name})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    OutlinedButton(onClick = { addTargetParentId = activeLayout.root.id }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Widget")
                    }
                }
            }

            items(flattenedTree, key = { "${it.node.id}_${it.depth}_${it.index}" }) { item ->
                val locked = FylCodec.isLocked(item.node)
                val isContainer = FylCodec.isContainerType(item.node.type)
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = (item.depth * 14).dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isContainer) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = FoonixWidgetCatalog.iconFor(item.node.type),
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = FoonixWidgetCatalog.labelFor(item.node),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = buildString {
                                    append(item.node.type)
                                    append(" • w=")
                                    append("%.2f".format(java.util.Locale.US, item.node.weight))
                                    if (locked) append(" • Locked")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (isContainer) {
                            IconButton(onClick = { addTargetParentId = item.node.id }) {
                                Icon(Icons.Default.Add, contentDescription = "Add child")
                            }
                        }
                        if (FylCodec.isSplitterType(item.node.type)) {
                            IconButton(onClick = {
                                onLayoutChange(
                                    activeLayout.copy(
                                        root = transformNode(activeLayout.root, item.node.id) { n ->
                                            val nextHoriz = n.type != FylCodec.TYPE_SPLITTER_HORIZONTAL
                                            n.copy(
                                                type = if (nextHoriz) FylCodec.TYPE_SPLITTER_HORIZONTAL else FylCodec.TYPE_SPLITTER_VERTICAL,
                                                orientation = if (nextHoriz) "horizontal" else "vertical",
                                            )
                                        },
                                    ),
                                )
                            }) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = "Toggle orientation")
                            }
                        }
                        IconButton(onClick = {
                            onLayoutChange(
                                activeLayout.copy(
                                    root = transformNode(activeLayout.root, item.node.id) { n ->
                                        FylCodec.withLocked(n, !locked)
                                    },
                                ),
                            )
                        }) {
                            Icon(
                                imageVector = if (locked) Icons.Default.Lock else Icons.Default.LockOpen,
                                contentDescription = if (locked) "Unlock pane" else "Lock pane",
                            )
                        }
                        if (item.parentId != null && item.index > 0) {
                            IconButton(onClick = {
                                onLayoutChange(
                                    activeLayout.copy(
                                        root = moveChild(activeLayout.root, item.parentId, item.index, -1),
                                    ),
                                )
                            }) {
                                Icon(Icons.Default.ArrowUpward, contentDescription = "Move up")
                            }
                        }
                        if (item.parentId != null && item.index < item.siblingCount - 1) {
                            IconButton(onClick = {
                                onLayoutChange(
                                    activeLayout.copy(
                                        root = moveChild(activeLayout.root, item.parentId, item.index, +1),
                                    ),
                                )
                            }) {
                                Icon(Icons.Default.ArrowDownward, contentDescription = "Move down")
                            }
                        }
                        if (item.parentId != null) {
                            IconButton(onClick = {
                                onLayoutChange(
                                    activeLayout.copy(
                                        root = removeNode(activeLayout.root, item.node.id),
                                    ),
                                )
                            }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove")
                            }
                        }
                    }
                }
            }
        }
    }

    if (addTargetParentId != null) {
        val targetId = addTargetParentId!!
        AlertDialog(
            onDismissRequest = { addTargetParentId = null },
            title = { Text("Add Widget or Container") },
            text = {
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    val containerOptions = listOf(
                        "SplitterHorizontal" to "Horizontal Splitter",
                        "SplitterVertical" to "Vertical Splitter",
                        "TabStack" to "Tab Stack",
                    )
                    items(containerOptions) { (type, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newNode = FylWidgetNode(
                                        id = "${type.lowercase()}_${UUID.randomUUID().toString().take(6)}",
                                        type = type,
                                        title = label,
                                        orientation = if (type == "SplitterHorizontal") "horizontal" else "vertical",
                                        properties = mapOf("Locked" to "false"),
                                    )
                                    onLayoutChange(
                                        activeLayout.copy(
                                            root = addChildNode(activeLayout.root, targetId, newNode),
                                        ),
                                    )
                                    addTargetParentId = null
                                }
                                .padding(vertical = 10.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("$label ($type)", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    items(FoonixWidgetCatalog.entries) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val newNode = FylWidgetNode(
                                        id = "${entry.type.lowercase()}_${UUID.randomUUID().toString().take(6)}",
                                        type = entry.type,
                                        title = entry.displayName,
                                        properties = mapOf("Locked" to "false"),
                                    )
                                    onLayoutChange(
                                        activeLayout.copy(
                                            root = addChildNode(activeLayout.root, targetId, newNode),
                                        ),
                                    )
                                    addTargetParentId = null
                                }
                                .padding(vertical = 8.dp, horizontal = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(entry.icon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Column {
                                Text(entry.displayName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    entry.category,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { addTargetParentId = null }) { Text("Close") }
            },
        )
    }

    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text("Import Fooyin .fyl JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = importText,
                        onValueChange = {
                            importText = it
                            importError = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        placeholder = { Text("Paste .fyl JSON here...") },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                    if (importError != null) {
                        Text(
                            text = importError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    FylCodec.decode(importText)
                        .onSuccess {
                            onLayoutChange(it)
                            showImportDialog = false
                        }
                        .onFailure {
                            importError = it.message ?: "Invalid .fyl JSON"
                        }
                }) { Text("Import") }
            },
            dismissButton = {
                TextButton(onClick = { showImportDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showExportDialog) {
        val encoded = remember(activeLayout) { FylCodec.encode(activeLayout, pretty = true) }
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export .fyl JSON") },
            text = {
                Box(modifier = Modifier.height(260.dp)) {
                    OutlinedTextField(
                        value = encoded,
                        onValueChange = {},
                        readOnly = true,
                        modifier = Modifier.fillMaxSize(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onExportFylJson?.invoke(encoded)
                    showExportDialog = false
                }) { Text(if (onExportFylJson != null) "Share / Save" else "Done") }
            },
            dismissButton = {
                if (onExportFylJson != null) {
                    TextButton(onClick = { showExportDialog = false }) { Text("Close") }
                }
            },
        )
    }
}

private data class FlatTreeItem(
    val node: FylWidgetNode,
    val parentId: String?,
    val depth: Int,
    val index: Int,
    val siblingCount: Int,
)

private fun transformNode(
    root: FylWidgetNode,
    targetId: String,
    fn: (FylWidgetNode) -> FylWidgetNode,
): FylWidgetNode {
    val updated = if (root.id == targetId) fn(root) else root
    return updated.copy(children = updated.children.map { transformNode(it, targetId, fn) })
}

private fun addChildNode(
    root: FylWidgetNode,
    parentId: String,
    child: FylWidgetNode,
): FylWidgetNode {
    if (root.id == parentId) {
        return root.copy(children = root.children + child)
    }
    return root.copy(children = root.children.map { addChildNode(it, parentId, child) })
}

private fun removeNode(root: FylWidgetNode, targetId: String): FylWidgetNode =
    root.copy(
        children = root.children
            .filterNot { it.id == targetId }
            .map { removeNode(it, targetId) },
    )

private fun moveChild(root: FylWidgetNode, parentId: String, index: Int, delta: Int): FylWidgetNode {
    if (root.id == parentId) {
        val list = root.children.toMutableList()
        val dest = (index + delta).coerceIn(0, list.lastIndex)
        if (dest != index) {
            val item = list.removeAt(index)
            list.add(dest, item)
        }
        return root.copy(children = list)
    }
    return root.copy(children = root.children.map { moveChild(it, parentId, index, delta) })
}
