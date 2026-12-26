package org.foonix.feature.layout

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.foonix.core.model.FylLayout
import org.foonix.core.model.FylWidgetNode

/**
 * Callback slot that renders a concrete Foonix widget for a given [FylWidgetNode].
 */
typealias WidgetRegistry = @Composable (node: FylWidgetNode, modifier: Modifier) -> Unit

data class WidgetCatalogEntry(
    val type: String,
    val displayName: String,
    val category: String,
    val icon: ImageVector,
)

object FoonixWidgetCatalog {
    val entries: List<WidgetCatalogEntry> = listOf(
        WidgetCatalogEntry("PlaylistView", "Playlist", "Playlist", Icons.Default.PlaylistPlay),
        WidgetCatalogEntry("PlaylistTabs", "Playlist Tabs", "Playlist", Icons.Default.PlaylistPlay),
        WidgetCatalogEntry("PlaylistOrganiser", "Playlists", "Playlist", Icons.Default.QueueMusic),
        WidgetCatalogEntry("QueueViewer", "Queue", "Playlist", Icons.Default.QueueMusic),
        WidgetCatalogEntry("LibraryTree", "Library Tree", "Library", Icons.Default.AccountTree),
        WidgetCatalogEntry("LibraryFilters", "Filter Panels", "Library", Icons.Default.FilterList),
        WidgetCatalogEntry("DirectoryBrowser", "Folders", "Library", Icons.Default.Folder),
        WidgetCatalogEntry("AlbumGallery", "Gallery", "Library", Icons.Default.Album),
        WidgetCatalogEntry("SearchBar", "Search", "Library", Icons.Default.Search),
        WidgetCatalogEntry("ArtworkPanel", "Artwork", "Player", Icons.Default.Album),
        WidgetCatalogEntry("LyricsView", "Lyrics", "Player", Icons.Default.Lyrics),
        WidgetCatalogEntry("WaveBar", "WaveBar", "Player", Icons.Default.GraphicEq),
        WidgetCatalogEntry("PlayerControls", "Controls", "Player", Icons.Default.MusicNote),
        WidgetCatalogEntry("ScriptDisplay", "Script Display", "Player", Icons.Default.Widgets),
        WidgetCatalogEntry("SelectionInfo", "Selection Info", "Tools", Icons.Default.Info),
        WidgetCatalogEntry("Spectrum", "Spectrum", "Visualiser", Icons.Default.Equalizer),
        WidgetCatalogEntry("Spectrogram", "Spectrogram", "Visualiser", Icons.Default.Equalizer),
        WidgetCatalogEntry("Oscilloscope", "Oscilloscope", "Visualiser", Icons.Default.GraphicEq),
        WidgetCatalogEntry("VUMeter", "VU Meter", "Visualiser", Icons.Default.Equalizer),
        WidgetCatalogEntry("ProjectM", "ProjectM", "Visualiser", Icons.Default.GraphicEq),
    )

    fun iconFor(type: String): ImageVector =
        entries.firstOrNull { it.type.equals(type, ignoreCase = true) }?.icon ?: Icons.Default.Widgets

    fun labelFor(node: FylWidgetNode): String =
        node.title.ifBlank {
            entries.firstOrNull { it.type.equals(node.type, ignoreCase = true) }?.displayName ?: node.type
        }
}

/**
 * Responsive Compose layout engine.
 * - Compact phone widths (`< 600.dp`): renders touch-first bottom navigation across leaf widgets
 *   with an optional pinned player bar slot.
 * - Medium / Expanded tablet & landscape widths (`>= 600.dp`): renders true recursive multi-pane
 *   splitters (`SplitterHorizontal` / `SplitterVertical`) with draggable handles and `TabStack`s.
 */
@Composable
fun LayoutRenderer(
    layout: FylLayout,
    widgetRegistry: WidgetRegistry,
    modifier: Modifier = Modifier,
    compactThresholdDp: Int = 600,
    onNodeWeightsChanged: ((parentId: String, updatedWeights: List<Float>) -> Unit)? = null,
    bottomControlsSlot: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompact = maxWidth < compactThresholdDp.dp
        if (isCompact) {
            CompactLayoutView(
                layout = layout,
                widgetRegistry = widgetRegistry,
                bottomControlsSlot = bottomControlsSlot,
            )
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    ExpandedNodeView(
                        node = layout.root,
                        widgetRegistry = widgetRegistry,
                        onNodeWeightsChanged = onNodeWeightsChanged,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                if (bottomControlsSlot != null && FylCodec.flattenLeafWidgets(layout.root).none { it.type == "PlayerControls" }) {
                    bottomControlsSlot()
                }
            }
        }
    }
}

@Composable
private fun CompactLayoutView(
    layout: FylLayout,
    widgetRegistry: WidgetRegistry,
    bottomControlsSlot: (@Composable () -> Unit)?,
) {
    val leaves = remember(layout) {
        FylCodec.flattenLeafWidgets(layout.root).filter { it.type != "PlayerControls" }
    }
    val navTabs = remember(leaves) {
        if (leaves.size <= 5) leaves else leaves.take(5)
    }
    var selectedIndex by rememberSaveable(layout.id) { mutableIntStateOf(0) }
    val safeIndex = selectedIndex.coerceIn(0, (navTabs.size - 1).coerceAtLeast(0))

    Column(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (navTabs.isNotEmpty()) {
                AnimatedContent(
                    targetState = safeIndex,
                    transitionSpec = {
                        (fadeIn() + slideInVertically { it / 28 }) togetherWith fadeOut()
                    },
                    label = "compactLayoutTab",
                ) { idx ->
                    widgetRegistry(navTabs[idx.coerceIn(0, navTabs.lastIndex)], Modifier.fillMaxSize())
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No widgets in layout \"${layout.name}\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (bottomControlsSlot != null) {
            bottomControlsSlot()
        }

        if (navTabs.size > 1) {
            NavigationBar {
                navTabs.forEachIndexed { index, node ->
                    NavigationBarItem(
                        selected = index == safeIndex,
                        onClick = { selectedIndex = index },
                        icon = {
                            Icon(
                                imageVector = FoonixWidgetCatalog.iconFor(node.type),
                                contentDescription = FoonixWidgetCatalog.labelFor(node),
                            )
                        },
                        label = {
                            Text(
                                text = FoonixWidgetCatalog.labelFor(node),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedNodeView(
    node: FylWidgetNode,
    widgetRegistry: WidgetRegistry,
    onNodeWeightsChanged: ((parentId: String, updatedWeights: List<Float>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    when {
        FylCodec.isSplitterType(node.type) -> {
            val isHorizontal = node.type == FylCodec.TYPE_SPLITTER_HORIZONTAL ||
                node.orientation.equals("horizontal", ignoreCase = true)
            SplitterPane(
                node = node,
                isHorizontal = isHorizontal,
                widgetRegistry = widgetRegistry,
                onNodeWeightsChanged = onNodeWeightsChanged,
                modifier = modifier,
            )
        }
        FylCodec.isTabStackType(node.type) -> {
            TabStackPane(
                node = node,
                widgetRegistry = widgetRegistry,
                onNodeWeightsChanged = onNodeWeightsChanged,
                modifier = modifier,
            )
        }
        else -> {
            widgetRegistry(node, modifier)
        }
    }
}

@Composable
private fun SplitterPane(
    node: FylWidgetNode,
    isHorizontal: Boolean,
    widgetRegistry: WidgetRegistry,
    onNodeWeightsChanged: ((parentId: String, updatedWeights: List<Float>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val children = node.children
    if (children.isEmpty()) {
        Box(modifier)
        return
    }
    if (children.size == 1) {
        ExpandedNodeView(children.first(), widgetRegistry, onNodeWeightsChanged, modifier)
        return
    }

    val locked = FylCodec.isLocked(node)
    val density = LocalDensity.current
    val weightMap = remember(node.id, children.size) {
        mutableStateMapOf<Int, Float>().apply {
            children.forEachIndexed { i, child -> this[i] = child.weight.coerceAtLeast(0.08f) }
        }
    }

    BoxWithConstraints(modifier = modifier) {
        val totalPx = with(density) {
            (if (isHorizontal) maxWidth else maxHeight).toPx().coerceAtLeast(1f)
        }
        val totalWeight = (0 until children.size).sumOf { (weightMap[it] ?: children[it].weight).toDouble() }
            .toFloat().coerceAtLeast(0.01f)

        val handleSize = 8.dp
        val dragModifier: (Int) -> Modifier = { dividerIndex ->
            if (locked) {
                Modifier
            } else {
                Modifier.pointerInput(node.id, dividerIndex, totalPx) {
                    val onDrag: (Float) -> Unit = { deltaPx ->
                        val deltaWeight = (deltaPx / totalPx) * totalWeight
                        val wA = (weightMap[dividerIndex] ?: 1f)
                        val wB = (weightMap[dividerIndex + 1] ?: 1f)
                        val minW = 0.08f * totalWeight
                        val newA = (wA + deltaWeight).coerceIn(minW, (wA + wB) - minW)
                        val newB = (wA + wB) - newA
                        weightMap[dividerIndex] = newA
                        weightMap[dividerIndex + 1] = newB
                        onNodeWeightsChanged?.invoke(
                            node.id,
                            children.indices.map { weightMap[it] ?: children[it].weight },
                        )
                    }
                    if (isHorizontal) {
                        detectHorizontalDragGestures { _, dragAmount -> onDrag(dragAmount) }
                    } else {
                        detectVerticalDragGestures { _, dragAmount -> onDrag(dragAmount) }
                    }
                }
            }
        }

        if (isHorizontal) {
            Row(Modifier.fillMaxSize()) {
                children.forEachIndexed { index, child ->
                    val w = (weightMap[index] ?: child.weight).coerceAtLeast(0.05f)
                    ExpandedNodeView(
                        node = child,
                        widgetRegistry = widgetRegistry,
                        onNodeWeightsChanged = onNodeWeightsChanged,
                        modifier = Modifier
                            .weight(w)
                            .fillMaxHeight(),
                    )
                    if (index < children.lastIndex) {
                        SplitterHandle(
                            isHorizontal = true,
                            locked = locked,
                            modifier = Modifier
                                .width(handleSize)
                                .fillMaxHeight()
                                .then(dragModifier(index)),
                        )
                    }
                }
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                children.forEachIndexed { index, child ->
                    val w = (weightMap[index] ?: child.weight).coerceAtLeast(0.05f)
                    ExpandedNodeView(
                        node = child,
                        widgetRegistry = widgetRegistry,
                        onNodeWeightsChanged = onNodeWeightsChanged,
                        modifier = Modifier
                            .weight(w)
                            .fillMaxWidth(),
                    )
                    if (index < children.lastIndex) {
                        SplitterHandle(
                            isHorizontal = false,
                            locked = locked,
                            modifier = Modifier
                                .height(handleSize)
                                .fillMaxWidth()
                                .then(dragModifier(index)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SplitterHandle(
    isHorizontal: Boolean,
    locked: Boolean,
    modifier: Modifier = Modifier,
) {
    val barColor = if (locked) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    }
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = if (isHorizontal) {
                Modifier
                    .width(2.dp)
                    .height(32.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            } else {
                Modifier
                    .height(2.dp)
                    .width(32.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(barColor)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabStackPane(
    node: FylWidgetNode,
    widgetRegistry: WidgetRegistry,
    onNodeWeightsChanged: ((parentId: String, updatedWeights: List<Float>) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (node.children.isEmpty()) {
        Box(modifier)
        return
    }
    val initialTab = Regex("activeTab=(\\d+)")
        .find(node.properties["State"].orEmpty())
        ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
    var activeTab by rememberSaveable(node.id) { mutableIntStateOf(initialTab) }
    val safeIndex = activeTab.coerceIn(0, node.children.lastIndex)

    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.fillMaxSize()) {
            SecondaryScrollableTabRow(
                selectedTabIndex = safeIndex,
                edgePadding = 8.dp,
            ) {
                node.children.forEachIndexed { index, child ->
                    Tab(
                        selected = index == safeIndex,
                        onClick = { activeTab = index },
                        text = {
                            Text(
                                text = FoonixWidgetCatalog.labelFor(child),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                ExpandedNodeView(
                    node = node.children[safeIndex],
                    widgetRegistry = widgetRegistry,
                    onNodeWeightsChanged = onNodeWeightsChanged,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
