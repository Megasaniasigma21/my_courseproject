package com.example.courseproject

import java.util.Locale

/** Local search over the catalogue already loaded for the current section. */
internal object CatalogSearch {
    private const val EN_KEYS = "`qwertyuiop[]asdfghjkl;'zxcvbnm,."
    private const val RU_KEYS = "ёйцукенгшщзхъфывапролджэячсмитьбю"
    private val transliteration = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d",
        'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i",
        'й' to "y", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n",
        'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
        'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "",
        'э' to "e", 'ю' to "yu", 'я' to "ya"
    )

    fun <T> filter(items: List<T>, query: String, title: (T) -> String): List<T> {
        if (query.isBlank()) return items
        val rawQuery = normalize(query)
        val phoneticQuery = phonetic(query)
        val layoutQuery = swapLayout(query)
        val layoutNormalized = normalize(layoutQuery)
        val layoutPhonetic = phonetic(layoutQuery)
        return items.mapNotNull { item ->
            val name = title(item)
            val directTitle = normalize(name)
            val phoneticTitle = phonetic(name)
            val score = listOfNotNull(
                score(directTitle, rawQuery),
                score(phoneticTitle, phoneticQuery)?.plus(1),
                score(directTitle, layoutNormalized)?.plus(2),
                score(phoneticTitle, layoutPhonetic)?.plus(3)
            ).minOrNull()
            score?.let { item to it }
        }.sortedBy { it.second }.map { it.first }
    }

    private fun normalize(value: String): String = value.lowercase(Locale.ROOT)
        .replace('ё', 'е')
        .map { if (it.isLetterOrDigit()) it else ' ' }
        .joinToString("")
        .trim()
        .replace(Regex("\\s+"), " ")

    private fun swapLayout(value: String): String = value.lowercase(Locale.ROOT).map { char ->
        val english = EN_KEYS.indexOf(char)
        val russian = RU_KEYS.indexOf(char)
        when {
            english >= 0 -> RU_KEYS[english]
            russian >= 0 -> EN_KEYS[russian]
            else -> char
        }
    }.joinToString("")

    private fun phonetic(value: String): String {
        val text = normalize(value).map { transliteration[it] ?: it.toString() }.joinToString("")
        // Common spellings of Russian sounds: glavnyy / glavnyi / glavny, shch / sch.
        return text.replace("shch", "sch").replace("iy", "y").replace("yy", "y")
    }

    private fun score(title: String, query: String): Int? {
        if (query.isEmpty()) return null
        if (title == query) return 0
        if (title.startsWith(query)) return 10
        if (title.contains(query)) return 20
        val titleWords = title.split(' ')
        val queryWords = query.split(' ')
        if (queryWords.all { word -> titleWords.any { it.startsWith(word) } }) return 30
        // A single typo in a word of at least five characters; short words must match.
        if (queryWords.all { word -> titleWords.any { candidate ->
                candidate.startsWith(word) || (word.length >= 5 && oneEditApart(word, candidate))
            } }) return 40
        return null
    }

    private fun oneEditApart(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0
        var j = 0
        var edits = 0
        while (i < a.length && j < b.length) {
            if (a[i] == b[j]) {
                i++
                j++
            } else {
                if (++edits > 1) return false
                if (a.length >= b.length) i++
                if (b.length >= a.length) j++
            }
        }
        return edits + (a.length - i) + (b.length - j) <= 1
    }
}
