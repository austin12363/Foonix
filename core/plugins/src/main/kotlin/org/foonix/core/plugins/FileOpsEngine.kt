package org.foonix.core.plugins

import org.foonix.core.model.FileOpMode
import org.foonix.core.model.FileOpPreset
import org.foonix.core.model.Track
import org.foonix.core.scripting.FormatContext
import org.foonix.core.scripting.TitleFormatter
import java.io.File

data class FileOpPlanItem(
    val trackKey: String,
    val sourcePath: String,
    val targetPath: String,
    val mode: FileOpMode,
    val conflict: Boolean = false,
    val isNoOp: Boolean = false,
)

data class FileOpExecutionResult(
    val succeeded: Int,
    val skipped: Int,
    val failed: Int,
    val removedDirectories: List<String> = emptyList(),
    val errors: List<String> = emptyList(),
)

class FileOpsEngine(
    private val titleFormatter: TitleFormatter = TitleFormatter(),
    private val fileExists: (String) -> Boolean = { File(it).exists() },
) {
    /**
     * Generates a dry-run preview plan without touching the filesystem.
     */
    fun plan(preset: FileOpPreset, tracks: List<Track>): List<FileOpPlanItem> {
        val seenTargets = mutableSetOf<String>()
        return tracks.mapIndexed { index, track ->
            val srcFile = File(track.path)
            val baseDir = when (preset.mode) {
                FileOpMode.RENAME -> srcFile.parent.orEmpty()
                FileOpMode.COPY, FileOpMode.MOVE -> preset.destinationDir.ifBlank { srcFile.parent.orEmpty() }
            }.trimEnd('/', '\\')

            val ctx = FormatContext(listIndex = index + 1, listTotal = tracks.size)
            val normalizedRel = preset.filenamePattern
                .replace('\\', '/')
                .split('/')
                .map { patternSegment ->
                    val evaluated = titleFormatter.format(patternSegment, track, ctx)
                    if (preset.replaceIllegalChars) sanitize(evaluated) else evaluated
                }
                .filter { it.isNotBlank() && it != "." && it != ".." }
                .joinToString("/")
                .ifBlank { srcFile.nameWithoutExtension }

            val ext = srcFile.extension
            val relWithExt = if (ext.isNotEmpty() && !normalizedRel.lowercase().endsWith(".${ext.lowercase()}")) {
                "$normalizedRel.$ext"
            } else normalizedRel

            val targetPath = if (baseDir.isEmpty()) relWithExt else "$baseDir/$relWithExt"
            val isNoOp = File(targetPath).path == srcFile.path
            val conflict = !isNoOp && (targetPath in seenTargets || fileExists(targetPath))
            seenTargets.add(targetPath)

            FileOpPlanItem(
                trackKey = track.uniqueKey,
                sourcePath = track.path,
                targetPath = targetPath,
                mode = preset.mode,
                conflict = conflict,
                isNoOp = isNoOp,
            )
        }
    }

    fun execute(
        plan: List<FileOpPlanItem>,
        removeEmptyFolders: Boolean = true,
        overwriteConflicts: Boolean = false,
    ): FileOpExecutionResult {
        var succeeded = 0
        var skipped = 0
        var failed = 0
        val errors = mutableListOf<String>()
        val sourceDirs = mutableSetOf<File>()

        for (item in plan) {
            if (item.isNoOp || (item.conflict && !overwriteConflicts)) {
                skipped++
                continue
            }
            val src = File(item.sourcePath)
            val dst = File(item.targetPath)
            runCatching {
                dst.parentFile?.mkdirs()
                when (item.mode) {
                    FileOpMode.COPY -> {
                        src.copyTo(dst, overwrite = overwriteConflicts)
                    }
                    FileOpMode.MOVE, FileOpMode.RENAME -> {
                        src.parentFile?.let { sourceDirs.add(it) }
                        if (dst.exists() && overwriteConflicts) dst.delete()
                        if (!src.renameTo(dst)) {
                            src.copyTo(dst, overwrite = overwriteConflicts)
                            src.delete()
                        }
                    }
                }
                succeeded++
            }.onFailure { ex ->
                failed++
                errors.add("${item.sourcePath}: ${ex.message}")
            }
        }

        val removedDirs = mutableListOf<String>()
        if (removeEmptyFolders) {
            for (dir in sourceDirs.sortedByDescending { it.path.length }) {
                var current: File? = dir
                while (current != null && current.isDirectory && current.list().isNullOrEmpty()) {
                    if (current.delete()) {
                        removedDirs.add(current.path)
                        current = current.parentFile
                    } else break
                }
            }
        }

        return FileOpExecutionResult(
            succeeded = succeeded,
            skipped = skipped,
            failed = failed,
            removedDirectories = removedDirs,
            errors = errors,
        )
    }

    private fun sanitize(segment: String): String =
        segment.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().trimEnd('.')
}
