package org.foonix.core.scripting

import org.foonix.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class QueryEngineTest {
    private val evaluator = QueryEvaluator()

    private fun ms(date: String): Long =
        LocalDate.parse(date).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    private val nowMs = ms("2026-12-23")

    private val tracks = listOf(
        Track(
            id = 1L,
            path = "/music/a.flac",
            title = "Neon Drift",
            artists = listOf("Synthwave Hero"),
            album = "Night Drive",
            genres = listOf("Electronic"),
            year = 2022,
            bitrate = 980,
            rating = 5f,
            playCount = 20,
            lastPlayedMs = ms("2026-12-20"),
            comment = "Favorite",
        ),
        Track(
            id = 2L,
            path = "/music/b.mp3",
            title = "Quiet Rain",
            artists = listOf("LoFi Cat"),
            album = "Study Beats",
            genres = listOf("Ambient"),
            year = 2019,
            bitrate = 320,
            rating = 3f,
            playCount = 2,
            lastPlayedMs = ms("2025-05-01"),
            comment = "",
        ),
        Track(
            id = 3L,
            path = "/music/c.flac",
            title = "Starlight Echo",
            artists = listOf("Synthwave Hero"),
            album = "Night Drive",
            genres = listOf("Synthwave", "Electronic"),
            year = 2024,
            bitrate = 1100,
            rating = 4f,
            playCount = 9,
            lastPlayedMs = ms("2026-12-22"),
            comment = "Great bass",
        ),
    )

    @Test
    fun booleanAndComparisonQueries() {
        val r1 = evaluator.evaluate("genre HAS electronic AND rating >= 4 SORT BY bitrate DESC", tracks, nowMs)
        assertEquals(listOf(3L, 1L), r1.map { it.id })

        val r2 = evaluator.evaluate("(artist IS \"Synthwave Hero\" OR year < 2020) AND NOT title HAS Neon", tracks, nowMs)
        assertEquals(listOf(2L, 3L), r2.map { it.id })

        val r3 = evaluator.evaluate("comment PRESENT", tracks, nowMs)
        assertEquals(listOf(1L, 3L), r3.map { it.id })

        val r4 = evaluator.evaluate("comment MISSING", tracks, nowMs)
        assertEquals(listOf(2L), r4.map { it.id })
    }

    @Test
    fun dateLimitAndEqualityQueries() {
        val recent = evaluator.evaluate("lastplayed DURING LAST 7 DAYS SORT BY lastplayed DESC LIMIT 1", tracks, nowMs)
        assertEquals(listOf(3L), recent.map { it.id })

        val after2020 = evaluator.evaluate("year AFTER 2020", tracks, nowMs)
        assertEquals(listOf(1L, 3L), after2020.map { it.id })

        val before2021 = evaluator.evaluate("year BEFORE 2021", tracks, nowMs)
        assertEquals(listOf(2L), before2021.map { it.id })

        val exact = evaluator.evaluate("bitrate = 320", tracks, nowMs)
        assertEquals(listOf(2L), exact.map { it.id })

        val notEqual = evaluator.evaluate("rating != 5", tracks, nowMs)
        assertEquals(listOf(2L, 3L), notEqual.map { it.id })

        val phrase = evaluator.evaluate("\"Quiet Rain\"", tracks, nowMs)
        assertEquals(listOf(2L), phrase.map { it.id })
    }
}
