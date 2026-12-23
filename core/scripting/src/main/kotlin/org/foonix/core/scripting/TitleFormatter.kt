package org.foonix.core.scripting

import org.foonix.core.model.Track
import java.text.Normalizer
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

class TitleFormatter(
    private val parser: ScriptParser = ScriptParser(),
) {
    private val astCache = ConcurrentHashMap<String, ScriptDocument>()

    fun format(
        script: String,
        track: Track,
        context: FormatContext = FormatContext(),
    ): String = formatRich(script, track, context).plainText

    fun formatRich(
        script: String,
        track: Track,
        context: FormatContext = FormatContext(),
    ): FormatResult {
        val doc = getOrParse(script)
        val env = EvalEnv(track = track, tracks = listOf(track), context = context)
        val output = evalNodes(doc.nodes, env)
        return output.toResult()
    }

    fun formatTracklist(
        script: String,
        tracks: List<Track>,
        context: FormatContext = FormatContext(listTotal = tracks.size),
    ): String {
        val doc = getOrParse(script)
        val env = EvalEnv(track = tracks.firstOrNull(), tracks = tracks, context = context)
        return evalNodes(doc.nodes, env).plainText()
    }

    private fun getOrParse(script: String): ScriptDocument {
        astCache[script]?.let { return it }
        val doc = parser.parse(script)
        if (astCache.size < 512) {
            astCache[script] = doc
        }
        return doc
    }

    private data class EvalEnv(
        val track: Track?,
        val tracks: List<Track>,
        val context: FormatContext,
        val variables: MutableMap<String, String> = mutableMapOf(),
    )

    private data class EvalPiece(
        val text: String,
        val colorHex: String? = null,
        val dimmed: Boolean = false,
        val isColorReset: Boolean = false,
        val isColorSet: Boolean = false,
    )

    private data class EvalOutput(
        val pieces: List<EvalPiece> = emptyList(),
        val truthy: Boolean = false,
    ) {
        fun plainText(): String = buildString {
            for (p in pieces) append(p.text)
        }

        fun toResult(): FormatResult {
            val spans = mutableListOf<FormattedSpan>()
            var currentColor: String? = null
            val plain = StringBuilder()

            for (p in pieces) {
                when {
                    p.isColorReset -> currentColor = null
                    p.isColorSet -> currentColor = p.colorHex
                    p.text.isNotEmpty() -> {
                        plain.append(p.text)
                        val color = p.colorHex ?: currentColor
                        val prev = spans.lastOrNull()
                        if (prev != null && prev.colorHex == color && prev.dimmed == p.dimmed) {
                            spans[spans.lastIndex] = prev.copy(text = prev.text + p.text)
                        } else {
                            spans.add(FormattedSpan(text = p.text, colorHex = color, dimmed = p.dimmed))
                        }
                    }
                }
            }
            return FormatResult(plainText = plain.toString(), spans = spans)
        }

        companion object {
            val EMPTY = EvalOutput(emptyList(), false)
            fun text(value: String, truthy: Boolean = false): EvalOutput =
                if (value.isEmpty()) EvalOutput(emptyList(), truthy)
                else EvalOutput(listOf(EvalPiece(value)), truthy)
        }
    }

    private fun evalNodes(nodes: List<ScriptNode>, env: EvalEnv): EvalOutput {
        val allPieces = mutableListOf<EvalPiece>()
        var anyTruthy = false
        for (node in nodes) {
            val out = evalNode(node, env)
            if (out.truthy) anyTruthy = true
            allPieces.addAll(out.pieces)
        }
        return EvalOutput(allPieces, anyTruthy)
    }

    private fun evalNode(node: ScriptNode, env: EvalEnv): EvalOutput = when (node) {
        is ScriptNode.Literal -> EvalOutput.text(node.text, truthy = false)

        is ScriptNode.Variable -> {
            val fv = TrackFieldResolver.resolve(node.name, env.track, env.context)
            EvalOutput.text(fv.text, truthy = fv.present)
        }

        is ScriptNode.Conditional -> {
            val inner = evalNodes(node.children, env)
            if (inner.truthy) inner else EvalOutput.EMPTY
        }

        is ScriptNode.Dimmed -> {
            val inner = evalNodes(node.children, env)
            val dimmedPieces = inner.pieces.map { p ->
                if (p.isColorReset || p.isColorSet) p else p.copy(dimmed = true)
            }
            EvalOutput(dimmedPieces, inner.truthy)
        }

        is ScriptNode.FunctionCall -> evalFunction(node.name, node.args, env)
    }

    private fun evalArg(args: List<List<ScriptNode>>, index: Int, env: EvalEnv): EvalOutput {
        val arg = args.getOrNull(index) ?: return EvalOutput.EMPTY
        return evalNodes(arg, env)
    }

    private fun argText(args: List<List<ScriptNode>>, index: Int, env: EvalEnv): String =
        evalArg(args, index, env).plainText()

    private fun evalFunction(name: String, args: List<List<ScriptNode>>, env: EvalEnv): EvalOutput {
        return when (name) {
            // Color
            "rgb" -> {
                if (args.isEmpty()) {
                    EvalOutput(listOf(EvalPiece("", isColorReset = true)), false)
                } else {
                    val r = argText(args, 0, env).toIntOrNull()?.coerceIn(0, 255) ?: 0
                    val g = argText(args, 1, env).toIntOrNull()?.coerceIn(0, 255) ?: 0
                    val b = argText(args, 2, env).toIntOrNull()?.coerceIn(0, 255) ?: 0
                    val hex = String.format(Locale.ROOT, "#%02X%02X%02X", r, g, b)
                    EvalOutput(listOf(EvalPiece("", colorHex = hex, isColorSet = true)), false)
                }
            }

            // Control flow
            "if" -> {
                val cond = evalArg(args, 0, env)
                if (cond.truthy) evalArg(args, 1, env) else evalArg(args, 2, env)
            }
            "if2" -> {
                val first = evalArg(args, 0, env)
                if (first.truthy) first else evalArg(args, 1, env)
            }
            "if3" -> {
                for (i in 0 until args.lastIndex) {
                    val out = evalArg(args, i, env)
                    if (out.truthy) return out
                }
                if (args.isNotEmpty()) evalArg(args, args.lastIndex, env) else EvalOutput.EMPTY
            }
            "ifequal" -> {
                val a = argText(args, 0, env).toLongOrNull() ?: 0L
                val b = argText(args, 1, env).toLongOrNull() ?: 0L
                if (a == b) evalArg(args, 2, env) else evalArg(args, 3, env)
            }
            "ifgreater" -> {
                val a = argText(args, 0, env).toLongOrNull() ?: 0L
                val b = argText(args, 1, env).toLongOrNull() ?: 0L
                if (a > b) evalArg(args, 2, env) else evalArg(args, 3, env)
            }
            "iflonger" -> {
                val a = argText(args, 0, env).length
                val b = argText(args, 1, env).toIntOrNull() ?: 0
                if (a > b) evalArg(args, 2, env) else evalArg(args, 3, env)
            }
            "and" -> {
                val ok = args.isNotEmpty() && args.indices.all { evalArg(args, it, env).truthy }
                EvalOutput(emptyList(), ok)
            }
            "or" -> {
                val ok = args.indices.any { evalArg(args, it, env).truthy }
                EvalOutput(emptyList(), ok)
            }
            "not" -> EvalOutput(emptyList(), !evalArg(args, 0, env).truthy)
            "xor" -> {
                val count = args.indices.count { evalArg(args, it, env).truthy }
                EvalOutput(emptyList(), count % 2 == 1)
            }
            "select" -> {
                val idx = argText(args, 0, env).toIntOrNull() ?: 0
                if (idx in 1 until args.size) evalArg(args, idx, env) else EvalOutput.EMPTY
            }
            "puts" -> {
                val key = argText(args, 0, env)
                val value = argText(args, 1, env)
                if (key.isNotEmpty()) env.variables[key] = value
                EvalOutput.EMPTY
            }
            "get" -> {
                val key = argText(args, 0, env)
                val value = env.variables[key].orEmpty()
                EvalOutput.text(value, truthy = value.isNotEmpty())
            }

            // String functions
            "len" -> {
                val len = argText(args, 0, env).length.toString()
                EvalOutput.text(len, truthy = true)
            }
            "left", "cut" -> {
                val s = argText(args, 0, env)
                val n = argText(args, 1, env).toIntOrNull()?.coerceAtLeast(0) ?: 0
                val res = if (n >= s.length) s else s.substring(0, n)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "right" -> {
                val s = argText(args, 0, env)
                val n = argText(args, 1, env).toIntOrNull()?.coerceAtLeast(0) ?: 0
                val res = if (n >= s.length) s else s.substring(s.length - n)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "pad" -> {
                val s = argText(args, 0, env)
                val n = argText(args, 1, env).toIntOrNull()?.coerceAtLeast(0) ?: 0
                val fill = argText(args, 2, env).firstOrNull() ?: ' '
                val res = if (s.length >= n) s else s + fill.toString().repeat(n - s.length)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "pad_right" -> {
                val s = argText(args, 0, env)
                val n = argText(args, 1, env).toIntOrNull()?.coerceAtLeast(0) ?: 0
                val fill = argText(args, 2, env).firstOrNull() ?: ' '
                val res = if (s.length >= n) s else fill.toString().repeat(n - s.length) + s
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "insert" -> {
                val s = argText(args, 0, env)
                val ins = argText(args, 1, env)
                val idx = argText(args, 2, env).toIntOrNull()?.coerceIn(0, s.length) ?: 0
                val res = s.substring(0, idx) + ins + s.substring(idx)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "replace" -> {
                var s = argText(args, 0, env)
                var i = 1
                while (i + 1 < args.size) {
                    val target = argText(args, i, env)
                    val repl = argText(args, i + 1, env)
                    if (target.isNotEmpty()) s = s.replace(target, repl)
                    i += 2
                }
                EvalOutput.text(s, truthy = s.isNotEmpty())
            }
            "lower" -> {
                val res = argText(args, 0, env).lowercase(Locale.ROOT)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "upper" -> {
                val res = argText(args, 0, env).uppercase(Locale.ROOT)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "caps" -> {
                val res = capitalizeWords(argText(args, 0, env), lowerRest = true)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "caps2" -> {
                val res = capitalizeWords(argText(args, 0, env), lowerRest = false)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "trim" -> {
                val res = argText(args, 0, env).trim()
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "strstr" -> {
                val hay = argText(args, 0, env)
                val needle = argText(args, 1, env)
                val idx = hay.indexOf(needle)
                if (idx >= 0) EvalOutput.text((idx + 1).toString(), truthy = true)
                else EvalOutput.text("0", truthy = false)
            }
            "strchr" -> {
                val hay = argText(args, 0, env)
                val ch = argText(args, 1, env).firstOrNull()
                val idx = if (ch != null) hay.indexOf(ch) else -1
                if (idx >= 0) EvalOutput.text((idx + 1).toString(), truthy = true)
                else EvalOutput.text("0", truthy = false)
            }
            "strrchr" -> {
                val hay = argText(args, 0, env)
                val ch = argText(args, 1, env).firstOrNull()
                val idx = if (ch != null) hay.lastIndexOf(ch) else -1
                if (idx >= 0) EvalOutput.text((idx + 1).toString(), truthy = true)
                else EvalOutput.text("0", truthy = false)
            }
            "substr" -> {
                val s = argText(args, 0, env)
                val from = (argText(args, 1, env).toIntOrNull() ?: 1) - 1
                val to = argText(args, 2, env).toIntOrNull() ?: s.length
                val start = from.coerceIn(0, s.length)
                val end = to.coerceIn(start, s.length)
                val res = s.substring(start, end)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "swapprefix" -> {
                val s = argText(args, 0, env)
                val prefixes = if (args.size > 1) (1 until args.size).map { argText(args, it, env) }
                else DEFAULT_PREFIXES
                val res = swapPrefix(s, prefixes)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "stripprefix" -> {
                val s = argText(args, 0, env)
                val prefixes = if (args.size > 1) (1 until args.size).map { argText(args, it, env) }
                else DEFAULT_PREFIXES
                val res = stripPrefix(s, prefixes)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "abbr" -> {
                val s = argText(args, 0, env)
                val threshold = if (args.size > 1) argText(args, 1, env).toIntOrNull() ?: 0 else 0
                val res = if (threshold <= 0 || s.length > threshold) abbreviate(s) else s
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "num" -> {
                val n = argText(args, 0, env).toLongOrNull() ?: 0L
                val width = argText(args, 1, env).toIntOrNull()?.coerceAtLeast(0) ?: 0
                val formatted = if (n < 0) {
                    "-" + (-n).toString().padStart((width - 1).coerceAtLeast(0), '0')
                } else {
                    n.toString().padStart(width, '0')
                }
                EvalOutput.text(formatted, truthy = true)
            }
            "repeat" -> {
                val s = argText(args, 0, env)
                val count = argText(args, 1, env).toIntOrNull()?.coerceIn(0, 1000) ?: 0
                val res = s.repeat(count)
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "ascii" -> {
                val normalized = Normalizer.normalize(argText(args, 0, env), Normalizer.Form.NFD)
                val res = normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
                    .filter { it.code in 0..127 }
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "elide_end" -> {
                val s = argText(args, 0, env)
                val maxLen = argText(args, 1, env).toIntOrNull()?.coerceAtLeast(1) ?: s.length
                val ellipsis = if (args.size > 2) argText(args, 2, env) else "..."
                val res = if (s.length <= maxLen) s
                else s.take((maxLen - ellipsis.length).coerceAtLeast(0)) + ellipsis
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "elide_mid" -> {
                val s = argText(args, 0, env)
                val maxLen = argText(args, 1, env).toIntOrNull()?.coerceAtLeast(1) ?: s.length
                val ellipsis = if (args.size > 2) argText(args, 2, env) else "..."
                val res = if (s.length <= maxLen || maxLen <= ellipsis.length) {
                    if (s.length <= maxLen) s else ellipsis.take(maxLen)
                } else {
                    val remaining = maxLen - ellipsis.length
                    val leftLen = (remaining + 1) / 2
                    val rightLen = remaining / 2
                    s.take(leftLen) + ellipsis + s.takeLast(rightLen)
                }
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "crlf" -> EvalOutput.text("\n", truthy = false)
            "tab" -> EvalOutput.text("\t", truthy = false)
            "char" -> {
                val code = argText(args, 0, env).toIntOrNull()
                val res = if (code != null && code in 0..0x10FFFF) String(Character.toChars(code)) else ""
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "directory" -> {
                val path = argText(args, 0, env).replace('\\', '/')
                val level = if (args.size > 1) argText(args, 1, env).toIntOrNull()?.coerceAtLeast(1) ?: 1 else 1
                val parts = path.split('/').filter { it.isNotEmpty() }
                val dirIndex = parts.size - 1 - level
                val res = if (dirIndex in parts.indices) parts[dirIndex] else ""
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "filename" -> {
                val path = argText(args, 0, env).replace('\\', '/')
                val base = path.substringAfterLast('/').substringBeforeLast('.')
                EvalOutput.text(base, truthy = base.isNotEmpty())
            }
            "ext" -> {
                val path = argText(args, 0, env).replace('\\', '/')
                val base = path.substringAfterLast('/')
                val ext = if ('.' in base) base.substringAfterLast('.') else ""
                EvalOutput.text(ext, truthy = ext.isNotEmpty())
            }
            "strcmp" -> {
                val eq = argText(args, 0, env) == argText(args, 1, env)
                EvalOutput(emptyList(), eq)
            }
            "stricmp" -> {
                val eq = argText(args, 0, env).equals(argText(args, 1, env), ignoreCase = true)
                EvalOutput(emptyList(), eq)
            }

            // Math functions
            "add" -> {
                val sum = args.indices.sumOf { argText(args, it, env).toLongOrNull() ?: 0L }
                EvalOutput.text(sum.toString(), truthy = true)
            }
            "sub" -> {
                val first = argText(args, 0, env).toLongOrNull() ?: 0L
                val res = (1 until args.size).fold(first) { acc, i ->
                    acc - (argText(args, i, env).toLongOrNull() ?: 0L)
                }
                EvalOutput.text(res.toString(), truthy = true)
            }
            "mul" -> {
                val res = if (args.isEmpty()) 0L else args.indices.fold(1L) { acc, i ->
                    acc * (argText(args, i, env).toLongOrNull() ?: 0L)
                }
                EvalOutput.text(res.toString(), truthy = true)
            }
            "div" -> {
                val first = argText(args, 0, env).toLongOrNull() ?: 0L
                val res = (1 until args.size).fold(first) { acc, i ->
                    val d = argText(args, i, env).toLongOrNull() ?: 0L
                    if (d == 0L) 0L else acc / d
                }
                EvalOutput.text(res.toString(), truthy = true)
            }
            "mod" -> {
                val a = argText(args, 0, env).toLongOrNull() ?: 0L
                val b = argText(args, 1, env).toLongOrNull() ?: 0L
                val res = if (b == 0L) 0L else a % b
                EvalOutput.text(res.toString(), truthy = true)
            }
            "muldiv" -> {
                val a = argText(args, 0, env).toDoubleOrNull() ?: 0.0
                val b = argText(args, 1, env).toDoubleOrNull() ?: 0.0
                val c = argText(args, 2, env).toDoubleOrNull() ?: 0.0
                val res = if (c == 0.0) 0L else kotlin.math.round((a * b) / c).toLong()
                EvalOutput.text(res.toString(), truthy = true)
            }
            "greater" -> {
                val a = argText(args, 0, env).toLongOrNull() ?: 0L
                val b = argText(args, 1, env).toLongOrNull() ?: 0L
                EvalOutput(emptyList(), a > b)
            }
            "longer" -> {
                val a = argText(args, 0, env).length
                val b = argText(args, 1, env).length
                EvalOutput(emptyList(), a > b)
            }

            // Combined math & tracklist aggregate functions
            "min" -> {
                if (args.size == 1 && env.tracks.isNotEmpty()) {
                    val field = argText(args, 0, env)
                    val minVal = env.tracks.mapNotNull { TrackFieldResolver.resolveNumeric(field, it, env.context) }.minOrNull()
                    if (minVal != null) EvalOutput.text(formatNumber(minVal), truthy = true) else EvalOutput.EMPTY
                } else {
                    val vals = args.indices.mapNotNull { argText(args, it, env).toLongOrNull() }
                    val res = vals.minOrNull() ?: 0L
                    EvalOutput.text(res.toString(), truthy = true)
                }
            }
            "max" -> {
                if (args.size == 1 && env.tracks.isNotEmpty()) {
                    val field = argText(args, 0, env)
                    val maxVal = env.tracks.mapNotNull { TrackFieldResolver.resolveNumeric(field, it, env.context) }.maxOrNull()
                    if (maxVal != null) EvalOutput.text(formatNumber(maxVal), truthy = true) else EvalOutput.EMPTY
                } else {
                    val vals = args.indices.mapNotNull { argText(args, it, env).toLongOrNull() }
                    val res = vals.maxOrNull() ?: 0L
                    EvalOutput.text(res.toString(), truthy = true)
                }
            }
            "count" -> EvalOutput.text(env.tracks.size.toString(), truthy = env.tracks.isNotEmpty())
            "sum" -> {
                val field = argText(args, 0, env)
                val sum = env.tracks.sumOf { TrackFieldResolver.resolveNumeric(field, it, env.context) ?: 0.0 }
                EvalOutput.text(formatNumber(sum), truthy = env.tracks.isNotEmpty())
            }
            "avg" -> {
                val field = argText(args, 0, env)
                val vals = env.tracks.mapNotNull { TrackFieldResolver.resolveNumeric(field, it, env.context) }
                val avg = if (vals.isNotEmpty()) vals.average() else 0.0
                EvalOutput.text(formatNumber(avg), truthy = vals.isNotEmpty())
            }
            "pl_total_duration" -> {
                val totalMs = env.tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
                EvalOutput.text(TrackFieldResolver.formatDuration(totalMs), truthy = totalMs > 0L)
            }

            // Time functions
            "time" -> {
                val raw = argText(args, 0, env)
                val ms = raw.toLongOrNull()
                if (ms != null) {
                    val res = if (raw.length > 5) TrackFieldResolver.formatDuration(ms)
                    else TrackFieldResolver.formatDuration(ms * 1000L)
                    EvalOutput.text(res, truthy = true)
                } else {
                    val match = Regex("\\d{2}:\\d{2}(:\\d{2})?").find(raw)
                    val res = match?.value.orEmpty()
                    EvalOutput.text(res, truthy = res.isNotEmpty())
                }
            }
            "ms2hms" -> {
                val ms = argText(args, 0, env).toLongOrNull()?.coerceAtLeast(0L) ?: 0L
                EvalOutput.text(TrackFieldResolver.formatDuration(ms), truthy = true)
            }
            "year" -> {
                val raw = argText(args, 0, env)
                val res = Regex("\\b(\\d{4})\\b").find(raw)?.groupValues?.get(1).orEmpty()
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "date" -> {
                val raw = argText(args, 0, env)
                val res = Regex("\\b(\\d{4}-\\d{2}-\\d{2})\\b").find(raw)?.groupValues?.get(1)
                    ?: Regex("\\b(\\d{4})\\b").find(raw)?.groupValues?.get(1).orEmpty()
                EvalOutput.text(res, truthy = res.isNotEmpty())
            }
            "now" -> {
                val res = NOW_FORMATTER.format(Instant.ofEpochMilli(env.context.nowMs))
                EvalOutput.text(res, truthy = true)
            }

            else -> EvalOutput.EMPTY
        }
    }

    private fun capitalizeWords(input: String, lowerRest: Boolean): String {
        val sb = StringBuilder(input.length)
        var startOfWord = true
        for (ch in input) {
            if (ch.isLetter()) {
                sb.append(if (startOfWord) ch.uppercaseChar() else if (lowerRest) ch.lowercaseChar() else ch)
                startOfWord = false
            } else {
                sb.append(ch)
                startOfWord = ch.isWhitespace() || ch == '-' || ch == '/' || ch == '(' || ch == '['
            }
        }
        return sb.toString()
    }

    private fun swapPrefix(input: String, prefixes: List<String>): String {
        for (prefix in prefixes) {
            val p = "$prefix "
            if (input.startsWith(p, ignoreCase = true) && input.length > p.length) {
                return "${input.substring(p.length)}, ${input.substring(0, prefix.length)}"
            }
        }
        return input
    }

    private fun stripPrefix(input: String, prefixes: List<String>): String {
        for (prefix in prefixes) {
            val p = "$prefix "
            if (input.startsWith(p, ignoreCase = true) && input.length > p.length) {
                return input.substring(p.length)
            }
        }
        return input
    }

    private fun abbreviate(input: String): String {
        return input.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString("") { word ->
            word.first().toString()
        }
    }

    private fun formatNumber(value: Double): String {
        return if (value == kotlin.math.floor(value) && kotlin.math.abs(value) < 1e15) {
            value.toLong().toString()
        } else {
            String.format(Locale.ROOT, "%.2f", value)
        }
    }

    companion object {
        private val DEFAULT_PREFIXES = listOf("A", "The")
        private val NOW_FORMATTER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC)
    }
}
