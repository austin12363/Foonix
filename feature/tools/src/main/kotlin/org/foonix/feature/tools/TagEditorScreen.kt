package org.foonix.feature.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import org.foonix.core.model.Track

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagEditorScreen(
    tracks: List<Track>,
    onSaveTags: (updatedTracks: List<Track>) -> Unit = {},
    onEmbedArtwork: (tracks: List<Track>) -> Unit = {},
    onExtractArtwork: (tracks: List<Track>) -> Unit = {},
    onRemoveArtwork: (tracks: List<Track>) -> Unit = {},
    onLookupMusicBrainz: (tracks: List<Track>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isBatch = tracks.size > 1
    fun commonOrMulti(selector: (Track) -> String): String {
        val values = tracks.map(selector).distinct()
        return when {
            values.isEmpty() -> ""
            values.size == 1 -> values.first()
            else -> "<multiple values>"
        }
    }

    var title by remember(tracks) { mutableStateOf(commonOrMulti { it.title }) }
    var artist by remember(tracks) { mutableStateOf(commonOrMulti { it.artistDisplay }) }
    var albumArtist by remember(tracks) { mutableStateOf(commonOrMulti { it.albumArtist }) }
    var album by remember(tracks) { mutableStateOf(commonOrMulti { it.album }) }
    var genre by remember(tracks) { mutableStateOf(commonOrMulti { it.genreDisplay }) }
    var date by remember(tracks) { mutableStateOf(commonOrMulti { it.date.ifBlank { if (it.year > 0) it.year.toString() else "" } }) }
    var trackNumber by remember(tracks) { mutableStateOf(commonOrMulti { it.trackNumber }) }
    var trackTotal by remember(tracks) { mutableStateOf(commonOrMulti { it.trackTotal }) }
    var discNumber by remember(tracks) { mutableStateOf(commonOrMulti { it.discNumber }) }
    var composer by remember(tracks) { mutableStateOf(commonOrMulti { it.composer }) }
    var comment by remember(tracks) { mutableStateOf(commonOrMulti { it.comment }) }

    val customFields = remember(tracks) {
        val map = mutableStateMapOf<String, String>()
        val keys = tracks.flatMap { it.extraTags.keys }.distinct().sorted()
        keys.forEach { k ->
            val vals = tracks.map { it.extraTags[k]?.joinToString("; ").orEmpty() }.distinct()
            map[k] = if (vals.size == 1) vals.first() else "<multiple values>"
        }
        map
    }

    var showAddField by remember { mutableStateOf(false) }
    var newFieldKey by remember { mutableStateOf("") }
    var newFieldVal by remember { mutableStateOf("") }
    var showAutoNumber by remember { mutableStateOf(false) }
    var autoStartNum by remember { mutableStateOf("1") }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(if (isBatch) "Tag Editor (${tracks.size} files)" else "Tag Editor") },
                actions = {
                    IconButton(onClick = { onLookupMusicBrainz(tracks) }) {
                        Icon(Icons.Default.Search, contentDescription = "MusicBrainz Lookup")
                    }
                    IconButton(onClick = { showAutoNumber = true }) {
                        Icon(Icons.Default.FormatListNumbered, contentDescription = "Auto-number tracks")
                    }
                },
            )
        },
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(onClick = { onLookupMusicBrainz(tracks) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Text("MusicBrainz")
                }
                Button(
                    modifier = Modifier.weight(1f),
                    enabled = tracks.isNotEmpty(),
                    onClick = {
                        val updated = tracks.mapIndexed { idx, t ->
                            val keepMulti = "<multiple values>"
                            val newArtists = if (artist == keepMulti) t.artists else artist.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            val newGenres = if (genre == keepMulti) t.genres else genre.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            val extra = t.extraTags.toMutableMap()
                            customFields.forEach { (k, v) ->
                                if (v != keepMulti) {
                                    extra[k] = v.split(";").map { it.trim() }.filter { it.isNotEmpty() }
                                }
                            }
                            t.copy(
                                title = if (title == keepMulti) t.title else title,
                                artists = newArtists,
                                albumArtist = if (albumArtist == keepMulti) t.albumArtist else albumArtist,
                                album = if (album == keepMulti) t.album else album,
                                genres = newGenres,
                                date = if (date == keepMulti) t.date else date,
                                year = if (date == keepMulti) t.year else date.take(4).toIntOrNull() ?: t.year,
                                trackNumber = if (trackNumber == keepMulti) t.trackNumber else trackNumber,
                                trackTotal = if (trackTotal == keepMulti) t.trackTotal else trackTotal,
                                discNumber = if (discNumber == keepMulti) t.discNumber else discNumber,
                                composer = if (composer == keepMulti) t.composer else composer,
                                comment = if (comment == keepMulti) t.comment else comment,
                                extraTags = extra,
                            )
                        }
                        onSaveTags(updated)
                    },
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Text("Save Tags")
                }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Artwork actions
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Text("Embedded Artwork", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onEmbedArtwork(tracks) }) { Text("Embed") }
                        OutlinedButton(onClick = { onExtractArtwork(tracks) }) { Text("Extract") }
                        OutlinedButton(onClick = { onRemoveArtwork(tracks) }) { Text("Remove") }
                    }
                }
            }

            TagTextField("Title", title) { title = it }
            TagTextField("Artist (comma-separated)", artist) { artist = it }
            TagTextField("Album Artist", albumArtist) { albumArtist = it }
            TagTextField("Album", album) { album = it }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TagTextField("Track #", trackNumber, Modifier.weight(1f)) { trackNumber = it }
                TagTextField("Total Tracks", trackTotal, Modifier.weight(1f)) { trackTotal = it }
                TagTextField("Disc #", discNumber, Modifier.weight(1f)) { discNumber = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TagTextField("Date / Year", date, Modifier.weight(1f)) { date = it }
                TagTextField("Genre", genre, Modifier.weight(1f)) { genre = it }
            }
            TagTextField("Composer", composer) { composer = it }
            TagTextField("Comment", comment) { comment = it }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Custom Fields", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                TextButton(onClick = { showAddField = true }) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text("Add field")
                }
            }

            customFields.forEach { (key, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = value,
                        onValueChange = { customFields[key] = it },
                        label = { Text(key) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                    )
                    IconButton(onClick = { customFields.remove(key) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Remove $key")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (showAddField) {
        AlertDialog(
            onDismissRequest = { showAddField = false },
            title = { Text("Add Custom Tag Field") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = newFieldKey, onValueChange = { newFieldKey = it.uppercase() }, label = { Text("Field Name (e.g. MOOD, LABEL)") }, singleLine = true)
                    OutlinedTextField(value = newFieldVal, onValueChange = { newFieldVal = it }, label = { Text("Value") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { showAddField = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    if (newFieldKey.isNotBlank()) customFields[newFieldKey.trim()] = newFieldVal
                    newFieldKey = ""
                    newFieldVal = ""
                    showAddField = false
                }) { Text("Add") }
            },
        )
    }

    if (showAutoNumber) {
        AlertDialog(
            onDismissRequest = { showAutoNumber = false },
            title = { Text("Auto-Number Tracks") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Assign sequential track numbers 1..${tracks.size} across selected files.")
                    OutlinedTextField(value = autoStartNum, onValueChange = { autoStartNum = it.filter(Char::isDigit) }, label = { Text("Starting Number") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { showAutoNumber = false }) { Text("Cancel") } },
            confirmButton = {
                Button(onClick = {
                    val start = autoStartNum.toIntOrNull() ?: 1
                    val numbered = tracks.mapIndexed { idx, t ->
                        t.copy(
                            trackNumber = (start + idx).toString(),
                            trackTotal = tracks.size.toString(),
                        )
                    }
                    onSaveTags(numbered)
                    showAutoNumber = false
                }) { Text("Apply") }
            },
        )
    }
}

@Composable
private fun TagTextField(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    onValueChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        modifier = modifier,
        singleLine = true,
    )
}
