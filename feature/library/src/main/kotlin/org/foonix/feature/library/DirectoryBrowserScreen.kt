package org.foonix.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File

enum class DirectoryEntryKind {
    FOLDER,
    ARCHIVE,
    CUE_SHEET,
    AUDIO_FILE,
}

data class DirectoryBrowserEntry(
    val name: String,
    val path: String,
    val kind: DirectoryEntryKind,
    val sizeBytes: Long = 0L,
    val parentContainerPath: String? = null,
)

private val ArchiveExtensions = setOf("zip", "7z", "rar", "tar", "gz", "tgz", "bz2", "xz")
private val AudioExtensions = setOf(
    "flac", "mp3", "m4a", "aac", "ogg", "opus", "wav", "wv", "ape", "mpc", "aiff", "aif",
    "dsf", "dff", "wma", "mod", "xm", "it", "s3m", "spc", "nsf", "vgm", "vgz", "psf",
)

fun defaultListDirectoryEntries(dirPath: String): List<DirectoryBrowserEntry> {
    val dir = File(dirPath)
    if (!dir.exists() || !dir.isDirectory) return emptyList()
    return dir.listFiles().orEmpty()
        .filterNot { it.name.startsWith(".") }
        .mapNotNull { file ->
            val ext = file.extension.lowercase()
            val kind = when {
                file.isDirectory -> DirectoryEntryKind.FOLDER
                ext in ArchiveExtensions -> DirectoryEntryKind.ARCHIVE
                ext == "cue" -> DirectoryEntryKind.CUE_SHEET
                ext in AudioExtensions -> DirectoryEntryKind.AUDIO_FILE
                else -> return@mapNotNull null
            }
            DirectoryBrowserEntry(
                name = file.name,
                path = file.absolutePath,
                kind = kind,
                sizeBytes = if (file.isFile) file.length() else 0L,
            )
        }
        .sortedWith(compareBy({ it.kind.ordinal }, { it.name.lowercase() }))
}

private data class BreadcrumbSegment(
    val label: String,
    val path: String,
    val kind: DirectoryEntryKind,
)

@Composable
fun DirectoryBrowserScreen(
    rootPaths: List<String>,
    onPlayFile: (DirectoryBrowserEntry, List<DirectoryBrowserEntry>) -> Unit,
    onEnqueueFolder: (String) -> Unit = {},
    onListDirectory: (String) -> List<DirectoryBrowserEntry> = ::defaultListDirectoryEntries,
    onListArchiveEntries: (String) -> List<DirectoryBrowserEntry> = { emptyList() },
    onListCueTracks: (String) -> List<DirectoryBrowserEntry> = { emptyList() },
    modifier: Modifier = Modifier,
) {
    val initialRoot = rootPaths.firstOrNull().orEmpty()
    val backStack = remember(initialRoot) {
        mutableStateListOf<BreadcrumbSegment>().apply {
            if (initialRoot.isNotBlank()) {
                add(
                    BreadcrumbSegment(
                        label = initialRoot.substringAfterLast('/').ifBlank { initialRoot },
                        path = initialRoot,
                        kind = DirectoryEntryKind.FOLDER,
                    ),
                )
            }
        }
    }
    var currentRefreshKey by remember { mutableStateOf(0) }
    val currentSegment = backStack.lastOrNull()

    val entries = remember(currentSegment, currentRefreshKey) {
        when (currentSegment?.kind) {
            DirectoryEntryKind.FOLDER -> onListDirectory(currentSegment.path)
            DirectoryEntryKind.ARCHIVE -> onListArchiveEntries(currentSegment.path)
            DirectoryEntryKind.CUE_SHEET -> onListCueTracks(currentSegment.path)
            else -> emptyList()
        }
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Root switcher chips when multiple library roots exist
            if (rootPaths.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rootPaths.forEach { root ->
                        AssistChip(
                            onClick = {
                                backStack.clear()
                                backStack.add(
                                    BreadcrumbSegment(
                                        label = root.substringAfterLast('/').ifBlank { root },
                                        path = root,
                                        kind = DirectoryEntryKind.FOLDER,
                                    ),
                                )
                            },
                            label = { Text(root.substringAfterLast('/').ifBlank { root }) },
                            leadingIcon = {
                                Icon(Icons.Default.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }
            }

            // Breadcrumb bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (backStack.size > 1) {
                    IconButton(onClick = { backStack.removeAt(backStack.lastIndex) }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Up")
                    }
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    backStack.forEachIndexed { idx, seg ->
                        if (idx > 0) {
                            Icon(
                                Icons.Default.ChevronRight,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = seg.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (idx == backStack.lastIndex) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier
                                .clickable {
                                    while (backStack.size > idx + 1) {
                                        backStack.removeAt(backStack.lastIndex)
                                    }
                                }
                                .padding(horizontal = 4.dp, vertical = 6.dp),
                        )
                    }
                }
                if (currentSegment != null && currentSegment.kind == DirectoryEntryKind.FOLDER) {
                    IconButton(onClick = { onEnqueueFolder(currentSegment.path) }) {
                        Icon(Icons.Default.QueueMusic, contentDescription = "Queue folder")
                    }
                }
            }
            HorizontalDivider()

            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when (currentSegment?.kind) {
                            DirectoryEntryKind.ARCHIVE -> "No audio entries in archive"
                            DirectoryEntryKind.CUE_SHEET -> "No CUE subtracks parsed"
                            else -> "Empty folder"
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp),
                ) {
                    items(entries, key = { "${it.kind}_${it.path}" }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    when (entry.kind) {
                                        DirectoryEntryKind.FOLDER,
                                        DirectoryEntryKind.ARCHIVE,
                                        DirectoryEntryKind.CUE_SHEET,
                                        -> {
                                            backStack.add(
                                                BreadcrumbSegment(
                                                    label = entry.name,
                                                    path = entry.path,
                                                    kind = entry.kind,
                                                ),
                                            )
                                            currentRefreshKey++
                                        }
                                        DirectoryEntryKind.AUDIO_FILE -> {
                                            onPlayFile(entry, entries.filter { it.kind == DirectoryEntryKind.AUDIO_FILE })
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = when (entry.kind) {
                                    DirectoryEntryKind.FOLDER -> Icons.Default.Folder
                                    DirectoryEntryKind.ARCHIVE -> Icons.Default.FolderZip
                                    DirectoryEntryKind.CUE_SHEET -> Icons.Default.Album
                                    DirectoryEntryKind.AUDIO_FILE -> Icons.Default.MusicNote
                                },
                                contentDescription = null,
                                tint = when (entry.kind) {
                                    DirectoryEntryKind.FOLDER -> MaterialTheme.colorScheme.primary
                                    DirectoryEntryKind.ARCHIVE -> MaterialTheme.colorScheme.tertiary
                                    DirectoryEntryKind.CUE_SHEET -> MaterialTheme.colorScheme.secondary
                                    DirectoryEntryKind.AUDIO_FILE -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                val subtitle = when (entry.kind) {
                                    DirectoryEntryKind.ARCHIVE -> "Archive • Tap to browse"
                                    DirectoryEntryKind.CUE_SHEET -> "CUE Sheet • Tap to expand tracks"
                                    DirectoryEntryKind.AUDIO_FILE -> formatFileSize(entry.sizeBytes)
                                    DirectoryEntryKind.FOLDER -> "Folder"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (entry.kind == DirectoryEntryKind.AUDIO_FILE) {
                                IconButton(onClick = {
                                    onPlayFile(entry, entries.filter { it.kind == DirectoryEntryKind.AUDIO_FILE })
                                }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = "Play")
                                }
                            } else {
                                Icon(
                                    Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatFileSize(bytes: Long): String = when {
    bytes <= 0L -> "Audio"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
    else -> "%.1f MB".format(java.util.Locale.US, bytes / (1024.0 * 1024.0))
}
