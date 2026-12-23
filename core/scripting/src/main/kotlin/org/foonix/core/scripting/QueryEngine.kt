package org.foonix.core.scripting

import org.foonix.core.model.Track
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

enum class QueryOp {
    HAS,
    IS,
    EQ,
    NEQ,
    GT,
    GTE,
    LT,
    LTE,
    BEFORE,
    AFTER,
    DURING,
    PRESENT,
    MISSING,
}

sealed interface QueryExpr {
    data class Comparison(
        val field: String,
        val op: QueryOp,
        val value: String = "",
    ) : QueryExpr

    data class GlobalSearch(val term: String) : QueryExpr
    data class And(val left: QueryExpr, val right: QueryExpr) : QueryExpr
    data class Or(val left: QueryExpr, val right: QueryExpr) : QueryExpr
    data class Not(val inner: QueryExpr) : QueryExpr
    data object All : QueryExpr
}

data class SortField(
    val field: String,
    val ascending: Boolean = true,
)

data class SortSpec(
    val fields: List<SortField> = emptyList(),
)

data class ParsedQuery(
    val expression: QueryExpr = QueryExpr.All,
    val sortSpec: SortSpec = SortSpec(),
    val limit: Int? = null,
)

private sealed interface QToken {
    data class Word(val text: String, val quoted: Boolean = false) : QToken
    data object LParen : QToken
    data object RParen : QToken
    data object Comma : QToken
}

class QueryParser {
    fun parse(query: String): ParsedQuery {
        val tokens = tokenize(query)
        if (tokens.isEmpty()) return ParsedQuery()

        // Split off SORT BY ... and LIMIT ...
        var limit: Int? = null
        val sortFields = mutableListOf<SortField>()
        var exprEnd = tokens.size

        // Scan for top-level SORT BY or LIMIT outside parentheses
        var depth = 0
        var i = 0
        var sortStart = -1
        var limitStart = -1
        while (i < tokens.size) {
            val t = tokens[i]
            when {
                t is QToken.LParen -> depth++
                t is QToken.RParen -> depth = (depth - 1).coerceAtLeast(0)
                depth == 0 && t is QToken.Word && !t.quoted -> {
                    val up = t.text.uppercase(Locale.ROOT)
                    if (up == "SORT" && i + 1 < tokens.size &&
                        tokens[i + 1] is QToken.Word &&
                        (tokens[i + 1] as QToken.Word).text.equals("BY", ignoreCase = true)
                    ) {
                        sortStart = i
                        if (exprEnd > i) exprEnd = i
                    } else if (up == "LIMIT") {
                        limitStart = i
                        if (exprEnd > i) exprEnd = i
                    }
                }
            }
            i++
        }

        if (sortStart >= 0) {
            val sortEnd = if (limitStart > sortStart) limitStart else tokens.size
            var j = sortStart + 2
            while (j < sortEnd) {
                val tk = tokens[j]
                if (tk is QToken.Comma) {
                    j++
                    continue
                }
                if (tk is QToken.Word) {
                    val field = tk.text.trim().removeSurrounding("%")
                    var asc = true
                    if (j + 1 < sortEnd && tokens[j + 1] is QToken.Word) {
                        val dir = (tokens[j + 1] as QToken.Word).text.uppercase(Locale.ROOT)
                        if (dir == "DESC" || dir == "DESCENDING") {
                            asc = false
                            j++
                        } else if (dir == "ASC" || dir == "ASCENDING") {
                            asc = true
                            j++
                        }
                    }
                    sortFields.add(SortField(field = field, ascending = asc))
                }
                j++
            }
        }

        if (limitStart >= 0 && limitStart + 1 < tokens.size) {
            val numTok = tokens[limitStart + 1]
            if (numTok is QToken.Word) {
                limit = numTok.text.toIntOrNull()?.coerceAtLeast(0)
            }
        }

        val exprTokens = tokens.subList(0, exprEnd)
        val expr = if (exprTokens.isEmpty()) QueryExpr.All else ExprParser(exprTokens).parseOr()
        return ParsedQuery(
            expression = expr,
            sortSpec = SortSpec(sortFields),
            limit = limit,
        )
    }

    private fun tokenize(input: String): List<QToken> {
        val result = mutableListOf<QToken>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c == '(' -> { result.add(QToken.LParen); i++ }
                c == ')' -> { result.add(QToken.RParen); i++ }
                c == ',' -> { result.add(QToken.Comma); i++ }
                c == '"' || c == '\'' -> {
                    val quote = c
                    i++
                    val sb = StringBuilder()
                    while (i < input.length) {
                        val qc = input[i++]
                        if (qc == '\\' && i < input.length) {
                            sb.append(input[i++])
                        } else if (qc == quote) {
                            break
                        } else {
                            sb.append(qc)
                        }
                    }
                    result.add(QToken.Word(sb.toString(), quoted = true))
                }
                (c == '!' || c == '<' || c == '>') && i + 1 < input.length && input[i + 1] == '=' -> {
                    result.add(QToken.Word(input.substring(i, i + 2)))
                    i += 2
                }
                c == '=' || c == '<' || c == '>' -> {
                    result.add(QToken.Word(c.toString()))
                    i++
                }
                else -> {
                    val sb = StringBuilder()
                    while (i < input.length) {
                        val ch = input[i]
                        if (ch.isWhitespace() || ch == '(' || ch == ')' || ch == ',' ||
                            ch == '"' || ch == '\'' || ch == '=' || ch == '<' || ch == '>' ||
                            (ch == '!' && i + 1 < input.length && input[i + 1] == '=')
                        ) break
                        sb.append(ch)
                        i++
                    }
                    result.add(QToken.Word(sb.toString()))
                }
            }
        }
        return result
    }

    private class ExprParser(private val tokens: List<QToken>) {
        private var pos = 0

        private fun peek(): QToken? = tokens.getOrNull(pos)
        private fun consume(): QToken? = tokens.getOrNull(pos++)

        fun parseOr(): QueryExpr {
            var left = parseAnd()
            while (true) {
                val tk = peek()
                if (tk is QToken.Word && !tk.quoted && tk.text.equals("OR", ignoreCase = true)) {
                    consume()
                    val right = parseAnd()
                    left = QueryExpr.Or(left, right)
                } else {
                    break
                }
            }
            return left
        }

        private fun parseAnd(): QueryExpr {
            var left = parseNot()
            while (true) {
                val tk = peek() ?: break
                if (tk is QToken.RParen) break
                if (tk is QToken.Word && !tk.quoted && tk.text.equals("OR", ignoreCase = true)) break
                if (tk is QToken.Word && !tk.quoted && tk.text.equals("AND", ignoreCase = true)) {
                    consume()
                }
                val right = parseNot()
                left = QueryExpr.And(left, right)
            }
            return left
        }

        private fun parseNot(): QueryExpr {
            val tk = peek()
            if (tk is QToken.Word && !tk.quoted && tk.text.equals("NOT", ignoreCase = true)) {
                consume()
                return QueryExpr.Not(parseNot())
            }
            return parsePrimary()
        }

        private fun parsePrimary(): QueryExpr {
            val tk = peek() ?: return QueryExpr.All
            if (tk is QToken.LParen) {
                consume()
                val inner = parseOr()
                if (peek() is QToken.RParen) consume()
                return inner
            }
            if (tk is QToken.Word) {
                val next = tokens.getOrNull(pos + 1)
                if (next is QToken.Word && !next.quoted) {
                    val op = parseOp(next.text)
                    if (op != null) {
                        val field = tk.text.removeSurrounding("%")
                        consume() // field
                        consume() // op
                        return when (op) {
                            QueryOp.PRESENT, QueryOp.MISSING -> QueryExpr.Comparison(field, op)
                            QueryOp.DURING -> {
                                val value = collectDuringValue()
                                QueryExpr.Comparison(field, op, value)
                            }
                            else -> {
                                val valTok = consume()
                                val value = if (valTok is QToken.Word) valTok.text else ""
                                QueryExpr.Comparison(field, op, value)
                            }
                        }
                    }
                }
                consume()
                return QueryExpr.GlobalSearch(tk.text)
            }
            consume()
            return QueryExpr.All
        }

        private fun collectDuringValue(): String {
            val parts = mutableListOf<String>()
            val first = peek()
            if (first is QToken.Word && first.text.equals("LAST", ignoreCase = true)) {
                consume()
                parts.add("LAST")
                val num = peek()
                if (num is QToken.Word) {
                    consume()
                    parts.add(num.text)
                }
                val unit = peek()
                if (unit is QToken.Word) {
                    consume()
                    parts.add(unit.text)
                }
            } else if (first is QToken.Word) {
                consume()
                parts.add(first.text)
            }
            return parts.joinToString(" ")
        }

        private fun parseOp(text: String): QueryOp? = when (text.uppercase(Locale.ROOT)) {
            "HAS" -> QueryOp.HAS
            "IS" -> QueryOp.IS
            "=" -> QueryOp.EQ
            "!=" -> QueryOp.NEQ
            ">" -> QueryOp.GT
            ">=" -> QueryOp.GTE
            "<" -> QueryOp.LT
            "<=" -> QueryOp.LTE
            "BEFORE" -> QueryOp.BEFORE
            "AFTER" -> QueryOp.AFTER
            "DURING" -> QueryOp.DURING
            "PRESENT" -> QueryOp.PRESENT
            "MISSING" -> QueryOp.MISSING
            else -> null
        }
    }
}

class QueryEvaluator(
    private val parser: QueryParser = QueryParser(),
) {
    fun evaluate(
        queryString: String,
        tracks: List<Track>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Track> = evaluate(parser.parse(queryString), tracks, nowMs)

    fun evaluate(
        query: ParsedQuery,
        tracks: List<Track>,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Track> {
        val ctx = FormatContext(nowMs = nowMs)
        var filtered = tracks.filter { matches(query.expression, it, nowMs, ctx) }
        if (query.sortSpec.fields.isNotEmpty()) {
            val comparator = buildComparator(query.sortSpec, ctx)
            filtered = filtered.sortedWith(comparator)
        }
        val limit = query.limit
        return if (limit != null) filtered.take(limit) else filtered
    }

    fun matches(
        expr: QueryExpr,
        track: Track,
        nowMs: Long = System.currentTimeMillis(),
        context: FormatContext = FormatContext(nowMs = nowMs),
    ): Boolean = when (expr) {
        QueryExpr.All -> true
        is QueryExpr.And -> matches(expr.left, track, nowMs, context) && matches(expr.right, track, nowMs, context)
        is QueryExpr.Or -> matches(expr.left, track, nowMs, context) || matches(expr.right, track, nowMs, context)
        is QueryExpr.Not -> !matches(expr.inner, track, nowMs, context)
        is QueryExpr.GlobalSearch -> {
            val needle = expr.term
            listOf(
                track.title,
                track.artistDisplay,
                track.albumArtist,
                track.album,
                track.genreDisplay,
                track.comment,
                track.path,
            ).any { it.contains(needle, ignoreCase = true) }
        }
        is QueryExpr.Comparison -> evalComparison(expr, track, nowMs, context)
    }

    private fun evalComparison(
        cmp: QueryExpr.Comparison,
        track: Track,
        nowMs: Long,
        ctx: FormatContext,
    ): Boolean {
        val fieldVal = TrackFieldResolver.resolve(cmp.field, track, ctx)
        val raw = fieldVal.text
        return when (cmp.op) {
            QueryOp.PRESENT -> fieldVal.present && raw.isNotBlank()
            QueryOp.MISSING -> !fieldVal.present || raw.isBlank()
            QueryOp.HAS -> raw.contains(cmp.value, ignoreCase = true)
            QueryOp.IS, QueryOp.EQ -> {
                val ln = TrackFieldResolver.resolveNumeric(cmp.field, track, ctx)
                val rn = cmp.value.toDoubleOrNull()
                if (ln != null && rn != null && isNumericField(cmp.field)) ln == rn
                else raw.equals(cmp.value, ignoreCase = true)
            }
            QueryOp.NEQ -> {
                val ln = TrackFieldResolver.resolveNumeric(cmp.field, track, ctx)
                val rn = cmp.value.toDoubleOrNull()
                if (ln != null && rn != null && isNumericField(cmp.field)) ln != rn
                else !raw.equals(cmp.value, ignoreCase = true)
            }
            QueryOp.GT -> compareNumericOrString(cmp.field, track, ctx, cmp.value) > 0
            QueryOp.GTE -> compareNumericOrString(cmp.field, track, ctx, cmp.value) >= 0
            QueryOp.LT -> compareNumericOrString(cmp.field, track, ctx, cmp.value) < 0
            QueryOp.LTE -> compareNumericOrString(cmp.field, track, ctx, cmp.value) <= 0
            QueryOp.BEFORE -> {
                val trackMs = resolveDateMs(cmp.field, track) ?: return false
                val targetMs = parseDateMs(cmp.value) ?: return false
                trackMs < targetMs
            }
            QueryOp.AFTER -> {
                val trackMs = resolveDateMs(cmp.field, track) ?: return false
                val targetMs = parseDateMs(cmp.value) ?: return false
                trackMs > targetMs
            }
            QueryOp.DURING -> {
                val trackMs = resolveDateMs(cmp.field, track) ?: return false
                val range = parseDuringRange(cmp.value, nowMs) ?: return false
                trackMs in range.first..range.second
            }
        }
    }

    private fun isNumericField(field: String): Boolean {
        return when (field.trim().lowercase(Locale.ROOT)) {
            "rating", "playcount", "play_count", "bitrate", "samplerate", "bitdepth",
            "channels", "year", "track", "tracknumber", "disc", "discnumber",
            "filesize", "length_ms", "length_seconds", "duration_ms", "duration_seconds",
            -> true
            else -> false
        }
    }

    private fun compareNumericOrString(field: String, track: Track, ctx: FormatContext, target: String): Int {
        val leftNum = TrackFieldResolver.resolveNumeric(field, track, ctx)
        val rightNum = target.toDoubleOrNull()
        if (leftNum != null && rightNum != null) {
            return leftNum.compareTo(rightNum)
        }
        val leftStr = TrackFieldResolver.resolve(field, track, ctx).text
        return leftStr.compareTo(target, ignoreCase = true)
    }

    private fun resolveDateMs(field: String, track: Track): Long? {
        return when (field.trim().lowercase(Locale.ROOT)) {
            "firstplayed", "first_played" -> track.firstPlayedMs.takeIf { it > 0L }
            "lastplayed", "last_played" -> track.lastPlayedMs.takeIf { it > 0L }
            "added", "date_added" -> track.addedTimeMs.takeIf { it > 0L }
            "lastmodified", "last_modified" -> track.modifiedTimeMs.takeIf { it > 0L }
            "date", "year" -> {
                val d = if (track.date.isNotBlank()) track.date else if (track.year > 0) track.year.toString() else return null
                parseDateMs(d)
            }
            else -> null
        }
    }

    private fun parseDateMs(raw: String): Long? {
        val trimmed = raw.trim()
        trimmed.toLongOrNull()?.let { num ->
            return if (trimmed.length == 4) {
                LocalDate.of(num.toInt(), 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            } else num
        }
        return runCatching {
            when {
                Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(trimmed) ->
                    LocalDate.parse(trimmed).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                Regex("^\\d{4}-\\d{2}$").matches(trimmed) ->
                    LocalDate.parse("$trimmed-01").atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                else -> Instant.parse(trimmed).toEpochMilli()
            }
        }.getOrNull()
    }

    private fun parseDuringRange(raw: String, nowMs: Long): Pair<Long, Long>? {
        val trimmed = raw.trim().uppercase(Locale.ROOT)
        val lastMatch = Regex("^LAST\\s+(\\d+)\\s+(MINUTE|MINUTES|HOUR|HOURS|DAY|DAYS|WEEK|WEEKS|MONTH|MONTHS|YEAR|YEARS)$")
            .matchEntire(trimmed)
        if (lastMatch != null) {
            val amount = lastMatch.groupValues[1].toLongOrNull() ?: return null
            val unitMs = when {
                lastMatch.groupValues[2].startsWith("MINUTE") -> 60_000L
                lastMatch.groupValues[2].startsWith("HOUR") -> 3_600_000L
                lastMatch.groupValues[2].startsWith("DAY") -> 86_400_000L
                lastMatch.groupValues[2].startsWith("WEEK") -> 7 * 86_400_000L
                lastMatch.groupValues[2].startsWith("MONTH") -> 30 * 86_400_000L
                lastMatch.groupValues[2].startsWith("YEAR") -> 365 * 86_400_000L
                else -> return null
            }
            return (nowMs - amount * unitMs) to nowMs
        }
        if (Regex("^\\d{4}$").matches(trimmed)) {
            val y = trimmed.toInt()
            val start = LocalDate.of(y, 1, 1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            val end = LocalDate.of(y, 12, 31).atTime(23, 59, 59).toInstant(ZoneOffset.UTC).toEpochMilli()
            return start to end
        }
        return null
    }

    private fun buildComparator(sortSpec: SortSpec, ctx: FormatContext): Comparator<Track> {
        return Comparator { a, b ->
            for (sf in sortSpec.fields) {
                val cmp = if (isNumericField(sf.field)) {
                    val na = TrackFieldResolver.resolveNumeric(sf.field, a, ctx) ?: 0.0
                    val nb = TrackFieldResolver.resolveNumeric(sf.field, b, ctx) ?: 0.0
                    na.compareTo(nb)
                } else {
                    val sa = TrackFieldResolver.resolve(sf.field, a, ctx).text
                    val sb = TrackFieldResolver.resolve(sf.field, b, ctx).text
                    sa.compareTo(sb, ignoreCase = true)
                }
                if (cmp != 0) return@Comparator if (sf.ascending) cmp else -cmp
            }
            0
        }
    }
}
