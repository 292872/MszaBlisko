package com.example.mszabliskov2

import kotlin.math.sqrt

data class Place(val label: String, val point: GeoPoint, val isMine: Boolean = false)

/**
 * Spis polskich miejscowości wbudowany w aplikację, żeby wyszukiwanie działało bez internetu.
 * Linia pliku: nazwa;województwo;szerokość;długość;liczba mieszkańców, od największych.
 * Dane: GeoNames, licencja CC BY 4.0.
 */
class PlaceIndex(text: String) {
    private class Entry(val name: String, val region: String, val point: GeoPoint, val population: Int) {
        val folded = fold(name)
    }

    private val entries: List<Entry> = text.lineSequence().filter { it.isNotBlank() }.map { line ->
        val parts = line.split(';')
        Entry(parts[0], parts[1], GeoPoint(parts[2].toDouble(), parts[3].toDouble()), parts[4].toInt())
    }.toList()

    private val repeated: Set<String> =
        entries.groupingBy { it.name }.eachCount().filterValues { it > 1 }.keys

    private val repeatedInRegion: Set<Pair<String, String>> =
        entries.groupingBy { it.name to it.region }.eachCount().filterValues { it > 1 }.keys

    /** Podpowiedzi: najpierw dokładna nazwa, potem początek nazwy, potem początek kolejnego słowa. */
    fun search(query: String, limit: Int = 6): List<Place> {
        val q = fold(query)
        if (q.length < 2) return emptyList()
        return entries.asSequence()
            .mapNotNull { entry ->
                val rank = when {
                    entry.folded == q -> 0
                    entry.folded.startsWith(q) -> 1
                    entry.folded.contains(" $q") -> 2
                    else -> return@mapNotNull null
                }
                rank to entry
            }
            .sortedBy { it.first } // sortowanie stabilne: większe miejscowości zostają wyżej
            .take(limit)
            .map { (_, entry) -> Place(label(entry), entry.point) }
            .toList()
    }

    /** Nazwa okolicy dla położenia z GPS. Duże miasto "przyciąga" z większej odległości niż wieś. */
    fun nameFor(point: GeoPoint): String? = entries.asSequence()
        .map { it to point.distanceKmTo(it.point) / (0.5 + 0.018 * sqrt(it.population.toDouble())) }
        .filter { it.second <= 1.5 }
        .minByOrNull { it.second }
        ?.first?.name

    /** Przy powtarzających się nazwach dopisuje województwo, a w razie potrzeby najbliższe miasto. */
    private fun label(entry: Entry): String = when {
        entry.name !in repeated -> entry.name
        entry.name to entry.region !in repeatedInRegion -> "${entry.name} (${entry.region})"
        else -> {
            val town = entries.asSequence()
                .filter { it.population >= 8000 && it.name != entry.name }
                .minByOrNull { entry.point.distanceKmTo(it.point) }
            "${entry.name} (${entry.region}, blisko: ${town?.name})"
        }
    }

    companion object {
        private const val POLISH = "ąćęłńóśźż"
        private const val PLAIN = "acelnoszz"

        /** Bez wielkich liter, polskich znaków i myślników: "Bielsko-Biała" = "bielsko biala". */
        fun fold(text: String): String = buildString {
            text.trim().lowercase().forEach { c ->
                val i = POLISH.indexOf(c)
                append(if (i >= 0) PLAIN[i] else if (c == '-') ' ' else c)
            }
        }.replace(Regex("\\s+"), " ")
    }
}
