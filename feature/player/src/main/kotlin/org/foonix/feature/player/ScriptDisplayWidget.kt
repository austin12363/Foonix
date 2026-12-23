package org.foonix.feature.player

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import org.foonix.core.model.Track
import org.foonix.core.scripting.FormatContext
import org.foonix.core.scripting.TitleFormatter

@Composable
fun ScriptDisplayWidget(
    track: Track?,
    script: String,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    positionMs: Long = 0L,
    onScriptChange: ((String) -> Unit)? = null,
    titleFormatter: TitleFormatter = remember { TitleFormatter() },
) {
    var showEditor by remember { mutableStateOf(false) }
    var draftScript by remember(script) { mutableStateOf(script) }

    val baseColor = MaterialTheme.colorScheme.onSurface
    val dimColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)

    val formatted = remember(track, script, isPlaying, positionMs / 1000L) {
        if (track == null) {
            null
        } else {
            titleFormatter.formatRich(
                script = script,
                track = track,
                context = FormatContext(isPlaying = isPlaying, positionMs = positionMs),
            )
        }
    }

    val annotated = remember(formatted, baseColor, dimColor) {
        buildAnnotatedString {
            if (formatted == null || formatted.spans.isEmpty()) {
                append("No active track")
            } else {
                formatted.spans.forEach { span ->
                    val color = span.colorHex?.let { parseSpanColor(it) }
                        ?: if (span.dimmed) dimColor else baseColor
                    withStyle(SpanStyle(color = color)) {
                        append(span.text.replace("\\n", "\n"))
                    }
                }
            }
        }
    }

    Card(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = annotated,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            if (onScriptChange != null) {
                IconButton(
                    onClick = {
                        draftScript = script
                        showEditor = true
                    },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(Icons.Default.Edit, contentDescription = "Edit display script", modifier = Modifier.size(18.dp))
                }
            }
        }
    }

    if (showEditor && onScriptChange != null) {
        AlertDialog(
            onDismissRequest = { showEditor = false },
            title = { Text("Edit Script Display") },
            text = {
                OutlinedTextField(
                    value = draftScript,
                    onValueChange = { draftScript = it },
                    label = { Text("Fooyin Title-Formatting Script") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onScriptChange(draftScript)
                    showEditor = false
                }) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) { Text("Cancel") }
            },
        )
    }
}

private fun parseSpanColor(hex: String): Color? {
    val clean = hex.trim().removePrefix("#")
    val value = clean.toLongOrNull(16) ?: return null
    return when (clean.length) {
        6 -> Color(0xFF000000L or value)
        8 -> Color(value)
        else -> null
    }
}
