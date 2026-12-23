package org.foonix.core.plugins

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.foonix.core.model.RunServicePreset
import org.foonix.core.model.Track
import org.foonix.core.scripting.TitleFormatter
import java.net.URLEncoder

class RunServicesExecutor(
    private val titleFormatter: TitleFormatter = TitleFormatter(),
) {
    fun buildTarget(preset: RunServicePreset, track: Track): String {
        val raw = titleFormatter.format(preset.targetTemplate, track)
        return if (preset.actionType.equals("uri", ignoreCase = true) && raw.contains(" ")) {
            val parts = raw.split("?", limit = 2)
            if (parts.size == 2) "${parts[0]}?${parts[1].replace(" ", URLEncoder.encode(" ", "UTF-8"))}" else raw
        } else raw
    }

    fun execute(context: Context, preset: RunServicePreset, tracks: List<Track>): Result<Unit> = runCatching {
        if (tracks.isEmpty()) return@runCatching
        val target = buildTarget(preset, tracks.first())
        val intent = when (preset.actionType.lowercase()) {
            "uri", "browser", "search" -> Intent(Intent.ACTION_VIEW, Uri.parse(target))
            "share" -> Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, target)
            }
            "intent" -> Intent(target)
            else -> Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, target)
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
