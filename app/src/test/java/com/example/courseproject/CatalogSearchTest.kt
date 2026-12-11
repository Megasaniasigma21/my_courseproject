package com.example.courseproject

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogSearchTest {
    private val titles = listOf("Другой фильм", "Главный герой", "The Matrix", "Ёлки", "Герой")

    private fun search(query: String) = CatalogSearch.filter(titles, query) { it }

    @Test fun findsRussianTitleTypedInEnglishLayout() {
        assertEquals(listOf("Главный герой"), search("ukfdysq uthjq"))
    }

    @Test fun findsEnglishTitleTypedInRussianLayout() {
        assertEquals(listOf("The Matrix"), search("еру ьфекшч"))
    }

    @Test fun findsCommonTransliterationsAndPartialQueries() {
        assertEquals(listOf("Главный герой"), search("Glavniy geroy"))
        assertEquals(listOf("Главный герой"), search("glavnyy geroy"))
        assertEquals(listOf("Главный герой"), search("glavniy"))
    }

    @Test fun ignoresCasePunctuationAndYo() {
        assertEquals(listOf("Ёлки"), search("елки"))
        assertEquals(listOf("Главный герой"), search("ГЛАВНЫЙ, ГЕРОЙ"))
    }

    @Test fun toleratesOneTypoButNotShortOrUnrelatedQueries() {
        assertEquals(listOf("Главный герой"), search("главныи герой"))
        assertEquals(emptyList<String>(), search("ал"))
        assertEquals(emptyList<String>(), search("несуществующий"))
        assertEquals(emptyList<String>(), search("!!!"))
    }

    @Test fun exactMatchesComeBeforePartialMatchesAndEmptyQueryKeepsOrder() {
        assertEquals(listOf("Герой", "Главный герой"), search("герой"))
        assertEquals(titles, search("  "))
    }
}
