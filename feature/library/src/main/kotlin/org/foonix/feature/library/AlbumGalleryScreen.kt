package org.foonix.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import org.foonix.core.model.Album
import org.foonix.core.model.Artist
import org.foonix.core.model.Track
import org.foonix.core.scripting.TitleFormatter

private enum class GalleryMode {
    ALBUMS,
    ARTISTS,
}

@Composable
fun AlbumGalleryScreen(
    albums: List<Album>,
    artists: List<Artist>,
    onAlbumClick: (Album) -> Unit,
    onArtistClick: (Artist) -> Unit,
    modifier: Modifier = Modifier,
    captionScript: String = "%album%",
    subtitleScript: String = "%album artist%[ (%year%)]",
    tileSizeDp: Int = 148,
    titleFormatter: TitleFormatter = remember { TitleFormatter() },
) {
    var mode by rememberSaveable { mutableStateOf(GalleryMode.ALBUMS) }
    var sortByYear by rememberSaveable { mutableStateOf(false) }

    val sortedAlbums = remember(albums, sortByYear) {
        if (sortByYear) albums.sortedByDescending { it.year } else albums.sortedBy { it.title.lowercase() }
    }
    val sortedArtists = remember(artists) {
        artists.sortedBy { it.name.lowercase() }
    }

    Surface(modifier = modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = mode == GalleryMode.ALBUMS,
                    onClick = { mode = GalleryMode.ALBUMS },
                    label = { Text("Albums (${albums.size})") },
                )
                FilterChip(
                    selected = mode == GalleryMode.ARTISTS,
                    onClick = { mode = GalleryMode.ARTISTS },
                    label = { Text("Artists (${artists.size})") },
                )
                if (mode == GalleryMode.ALBUMS) {
                    FilterChip(
                        selected = sortByYear,
                        onClick = { sortByYear = !sortByYear },
                        label = { Text(if (sortByYear) "Year" else "A–Z") },
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = tileSizeDp.coerceIn(112, 220).dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (mode == GalleryMode.ALBUMS) {
                    items(sortedAlbums, key = { it.id }) { album ->
                        val syntheticTrack = remember(album) {
                            Track(
                                path = album.id,
                                album = album.title,
                                albumArtist = album.albumArtist,
                                artists = listOf(album.albumArtist),
                                year = album.year,
                                date = album.date,
                                genres = album.genres,
                            )
                        }
                        val caption = remember(captionScript, syntheticTrack) {
                            titleFormatter.format(captionScript, syntheticTrack).ifBlank { album.title }
                        }
                        val subtitle = remember(subtitleScript, syntheticTrack) {
                            titleFormatter.format(subtitleScript, syntheticTrack).ifBlank { album.albumArtist }
                        }
                        GalleryCard(
                            imageUri = album.coverUri,
                            title = caption,
                            subtitle = subtitle,
                            isArtist = false,
                            onClick = { onAlbumClick(album) },
                        )
                    }
                } else {
                    items(sortedArtists, key = { it.name }) { artist ->
                        GalleryCard(
                            imageUri = artist.coverUri,
                            title = artist.name,
                            subtitle = "${artist.albumCount} albums • ${artist.trackCount} tracks",
                            isArtist = true,
                            onClick = { onArtistClick(artist) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GalleryCard(
    imageUri: String?,
    title: String,
    subtitle: String,
    isArtist: Boolean,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (isArtist) Icons.Default.Person else Icons.Default.Album,
                    contentDescription = null,
                    modifier = Modifier.size(48.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
                if (!imageUri.isNullOrBlank()) {
                    AsyncImage(
                        model = imageUri,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
