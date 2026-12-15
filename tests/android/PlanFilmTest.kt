package com.example.courseproject

import org.junit.Assert.*
import org.junit.Test

class PlanFilmTest {
    private fun film(id: Int, season: Int? = null, episode: Int? = null, pnr: String? = null) = Film(
        id = id, title = "Сериал", description = "", year = 2026, genre = "", duration = "",
        rating = 0.0, posterUrl = "", videoUrl = "video", creator = "", license = "", sourceUrl = "",
        pnr = pnr, season = season, episode = episode
    )

    @Test fun ut04_seriesWithSameTitleRemainSeparate() {
        val groups = groupSeries(listOf(film(1, 1, 1), film(2, 1, 1), film(1, 1, 2)))
        assertEquals(2, groups.size)
        assertEquals(listOf(2, 1), groups.map { it.episodes.size })
    }

    @Test fun ut05_episodesSortedBySeasonThenEpisode() {
        val input = listOf(film(1, 2, 1), film(1, 1, 10), film(1, 1, 2))
        val actual = groupSeries(input).single().episodes.map { it.film.season to it.film.episode }
        assertEquals(listOf(1 to 2, 1 to 10, 2 to 1), actual)
    }

    @Test fun ut10_downloadKeysDistinguishContent() {
        val keys = listOf(film(7), film(7, 1, 1), film(7, 1, 2), film(7, 2, 1)).map { it.downloadKey }
        assertEquals(listOf("7", "7:1:1", "7:1:2", "7:2:1"), keys)
        assertEquals(keys.size, keys.toSet().size)
        assertEquals("ABC123:2:1", film(7, 2, 1, "ABC123").downloadKey)
    }

    @Test fun ut14_dtoPreservesMovieAndEpisodeFields() {
        val dto = FilmDto(7, "Title", "Description", 2026, "Genre", "10 min", 8.0, "poster", "video", "Creator", "License", "Source", "ABC123", 2, 1, "Episode")
        val actual = dto.toFilm()
        assertEquals(7, actual.id)
        assertEquals("ABC123", actual.pnr)
        assertEquals("video", actual.videoUrl)
        assertEquals(2, actual.season)
        assertEquals(1, actual.episode)
        assertEquals("Episode", actual.episodeTitle)
        val movie = dto.copy(season = null, episode = null, episodeTitle = null).toFilm()
        assertEquals(7, movie.id)
        assertEquals("ABC123", movie.pnr)
        assertEquals("video", movie.videoUrl)
        assertNull(movie.season)
        assertNull(movie.episode)
        assertNull(movie.episodeTitle)
    }
}
