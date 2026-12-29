package com.example.mszabliskov2

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.cos

/** Zamiana wpisów z pliku na obiekty. Rzuca wyjątek przy błędnych danych. */
object ChurchJson {
    fun church(o: JSONObject) = Church(
        id = o.getString("id"),
        name = o.getString("name"),
        address = o.optString("address"),
        point = GeoPoint(o.getDouble("lat"), o.getDouble("lng")),
        masses = o.getJSONArray("masses").objects().map { mass(it, it.getJSONArray("days")) },
        exceptions = o.optJSONArray("exceptions")?.objects().orEmpty().map { e ->
            MassException(LocalDate.parse(e.getString("date")), e.getJSONArray("masses").objects().map { mass(it, null) })
        },
        verifiedOn = o.optString("verifiedOn").takeIf { it.isNotBlank() }?.let(LocalDate::parse),
        phone = o.optString("phone"),
        website = o.optString("website"),
        wheelchair = Wheelchair.values().firstOrNull { it.code == o.optString("wheelchair") }
    )

    private fun mass(o: JSONObject, days: JSONArray?) = MassTime(
        time = LocalTime.parse(o.getString("time")),
        days = days?.ints()?.map { DayOfWeek.of(it) }?.toSet() ?: MassTime.ALL_DAYS,
        months = o.optJSONArray("months")?.ints()?.toSet() ?: MassTime.ALL_MONTHS,
        note = o.optString("note")
    )

    fun broadcasts(header: JSONObject): List<Broadcast> =
        header.optJSONArray("broadcasts")?.objects().orEmpty().map {
            Broadcast(LocalTime.parse(it.getString("time")), it.getString("station"), it.optString("place"))
        }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.ints(): List<Int> = (0 until length()).map { getInt(it) }
}

/**
 * Szybki spis kościołów z całej Polski.
 *
 * Plik jest zwykłym JSON-em, ale każdy kościół stoi w osobnej linii i zaczyna się od id, lat i lng.
 * Dzięki temu przy starcie czytamy tylko położenie, a resztę (godziny, adres) dopiero dla kościołów,
 * które naprawdę pokazujemy. Oszczędza to pamięć i czas na starszych telefonach.
 */
class ChurchIndex private constructor(
    private val bytes: ByteArray,
    private val starts: IntArray,
    private val ends: IntArray,
    private val points: Array<GeoPoint>,
    val updatedOn: LocalDate?,
    val broadcasts: List<Broadcast>
) {
    val size: Int get() = starts.size

    private val parsed = object : LinkedHashMap<Int, Church>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, Church>?) = size > 800
    }
    private val rowOfId = HashMap<String, Int>()

    /** Kościoły w promieniu, od najbliższego. */
    fun near(origin: GeoPoint, radiusKm: Double, limit: Int): List<Pair<Church, Double>> {
        val latMargin = radiusKm / 111.0
        val lngMargin = radiusKm / (111.0 * cos(Math.toRadians(origin.lat)))
        val rows = ArrayList<Pair<Int, Double>>()
        for (row in points.indices) {
            val p = points[row]
            if (p.lat < origin.lat - latMargin || p.lat > origin.lat + latMargin) continue
            if (p.lng < origin.lng - lngMargin || p.lng > origin.lng + lngMargin) continue
            val km = origin.distanceKmTo(p)
            if (km <= radiusKm) rows += row to km
        }
        rows.sortBy { it.second }
        return rows.take(limit).mapNotNull { (row, km) -> church(row)?.let { it to km } }
    }

    fun byId(id: String): Church? {
        val known = synchronized(rowOfId) { rowOfId[id] }
        val row = known ?: findRow("{\"id\":\"$id\"".toByteArray()) ?: return null
        synchronized(rowOfId) { rowOfId[id] = row }
        return church(row)
    }

    private fun findRow(prefix: ByteArray): Int? =
        starts.indices.firstOrNull { row ->
            ends[row] - starts[row] > prefix.size && prefix.indices.all { bytes[starts[row] + it] == prefix[it] }
        }

    /** Null, gdy wpis tego jednego kościoła jest uszkodzony; pozostałe działają dalej. */
    private fun church(row: Int): Church? = synchronized(parsed) {
        parsed[row] ?: runCatching {
            ChurchJson.church(JSONObject(String(bytes, starts[row], ends[row] - starts[row], Charsets.UTF_8)))
        }.getOrNull()?.also { parsed[row] = it }
    }

    companion object {
        private const val SCHEMA = 2
        private val LAT = ",\"lat\":".toByteArray()
        private val LNG = ",\"lng\":".toByteArray()

        /** Rzuca wyjątek przy uciętym lub zepsutym pliku, żeby nigdy nie zastąpił dobrych danych. */
        fun read(source: ByteArray): ChurchIndex {
            val firstEnd = lineEnd(source, 0)
            val firstLine = String(source, 0, firstEnd, Charsets.UTF_8).trim()
            if (!firstLine.endsWith("\"churches\":[")) return read(upgrade(JSONObject(String(source, Charsets.UTF_8))))

            val header = JSONObject("$firstLine]}")
            require(header.getInt("schema") == SCHEMA) { "Nieobsługiwana wersja pliku" }
            val count = header.getInt("count")
            require(count > 0) { "Pusta lista kościołów" }

            val starts = IntArray(count)
            val ends = IntArray(count)
            var position = firstEnd + 1
            val points = Array(count) { row ->
                val end = lineEnd(source, position)
                val last = if (end > position && source[end - 1] == ','.code.toByte()) end - 1 else end
                starts[row] = position
                ends[row] = last
                position = end + 1
                point(source, starts[row], last)
            }
            require(position < source.size && source[position] == ']'.code.toByte()) { "Ucięty plik" }
            return ChurchIndex(
                bytes = source,
                starts = starts,
                ends = ends,
                points = points,
                updatedOn = header.optString("updatedAt").takeIf { it.isNotBlank() }?.let(LocalDate::parse),
                broadcasts = ChurchJson.broadcasts(header)
            )
        }

        /** Starszy układ pliku: przepisuje go na nowy, po jednym kościele w linii. */
        private fun upgrade(old: JSONObject): ByteArray {
            val churches = old.getJSONArray("churches")
            val text = StringBuilder("{\"schema\":$SCHEMA,\"updatedAt\":\"${old.optString("updatedAt")}\",")
                .append("\"count\":${churches.length()},\"churches\":[\n")
            for (i in 0 until churches.length()) {
                val o = churches.getJSONObject(i)
                text.append("{\"id\":\"${o.getString("id")}\",\"lat\":${o.getDouble("lat")},\"lng\":${o.getDouble("lng")},")
                listOf("id", "lat", "lng").forEach { o.remove(it) }
                text.append(o.toString().drop(1)).append(if (i < churches.length() - 1) ",\n" else "\n")
            }
            return text.append("]}\n").toString().toByteArray()
        }

        private fun lineEnd(source: ByteArray, from: Int): Int {
            var i = from
            while (i < source.size && source[i] != '\n'.code.toByte()) i++
            return i
        }

        private fun point(source: ByteArray, start: Int, end: Int): GeoPoint {
            var i = start + 7 // {"id":"
            while (i < end && source[i] != '"'.code.toByte()) i++
            val lat = number(source, i + 1, end, LAT)
            val lng = number(source, lat.second, end, LNG)
            require(lat.first in 48.0..56.0 && lng.first in 13.0..25.0) { "Współrzędne spoza Polski" }
            return GeoPoint(lat.first, lng.first)
        }

        /** Czyta liczbę dodatnią stojącą za [key]; zwraca ją razem z pozycją za ostatnią cyfrą. */
        private fun number(source: ByteArray, at: Int, end: Int, key: ByteArray): Pair<Double, Int> {
            require(at + key.size < end && key.indices.all { source[at + it] == key[it] }) { "Błędna linia kościoła" }
            var i = at + key.size
            var value = 0.0
            var scale = 0.0
            while (i < end) {
                val c = source[i].toInt().toChar()
                if (c == '.' && scale == 0.0) {
                    scale = 1.0
                } else if (c in '0'..'9') {
                    value = value * 10 + (c - '0')
                    scale *= 10
                } else {
                    break
                }
                i++
            }
            return (if (scale > 0) value / scale else value) to i
        }
    }
}

sealed class SyncResult {
    class Updated(val index: ChurchIndex) : SyncResult()
    object UpToDate : SyncResult()
    object Failed : SyncResult()
}

/**
 * Kolejność źródeł: ostatnio pobrany plik, a gdy go nie ma, plik wbudowany w aplikację.
 * Dane na serwerze odświeżają się w piątek rano, więc aplikacja sprawdza je przy pierwszym
 * uruchomieniu po piątku, godz. 8:00. ETag sprawia, że niezmieniony plik się nie pobiera.
 * Wszystkie metody wywołuj poza głównym wątkiem.
 */
class ChurchRepository(
    private val directory: File,
    private val dataUrl: String,
    private val readBundled: () -> ByteArray
) {
    private val dataFile = File(directory, "churches.json")
    private val etagFile = File(directory, "churches.etag")
    private val checkedFile = File(directory, "churches.checked")

    fun loadLocal(): ChurchIndex {
        val downloaded = if (dataFile.exists()) {
            runCatching { ChurchIndex.read(dataFile.readBytes()) }.getOrNull()
        } else null
        return downloaded ?: ChurchIndex.read(readBundled())
    }

    fun sync(force: Boolean = false, nowMillis: Long = System.currentTimeMillis()): SyncResult {
        if (dataUrl.isBlank()) return SyncResult.UpToDate
        val lastCheck = runCatching { checkedFile.readText().toLong() }.getOrDefault(0L)
        if (!force && lastCheck >= lastUpdateMillis(nowMillis)) return SyncResult.UpToDate
        return runCatching { download(nowMillis) }.getOrDefault(SyncResult.Failed)
    }

    private fun download(nowMillis: Long): SyncResult {
        val connection = URL(dataUrl).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 20_000
            if (dataFile.exists() && etagFile.exists()) {
                connection.setRequestProperty("If-None-Match", etagFile.readText())
            }
            when (connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    checkedFile.writeText(nowMillis.toString())
                    return SyncResult.UpToDate
                }
                HttpURLConnection.HTTP_OK -> Unit
                else -> return SyncResult.Failed
            }
            val data = connection.inputStream.use { it.readBytes() }
            val index = ChurchIndex.read(data)

            val temp = File(directory, "churches.tmp")
            temp.writeBytes(data)
            etagFile.delete()
            check(temp.renameTo(dataFile)) { "Nie udało się zapisać danych" }
            connection.getHeaderField("ETag")?.let { etagFile.writeText(it) }
            checkedFile.writeText(nowMillis.toString())
            return SyncResult.Updated(index)
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        private val WARSAW: ZoneId = ZoneId.of("Europe/Warsaw")

        /** Ostatni piątek, godz. 8:00 czasu polskiego. */
        fun lastUpdateMillis(nowMillis: Long): Long {
            val now = Instant.ofEpochMilli(nowMillis).atZone(WARSAW)
            val friday = now.with(TemporalAdjusters.previousOrSame(DayOfWeek.FRIDAY)).with(LocalTime.of(8, 0))
            return (if (friday.isAfter(now)) friday.minusWeeks(1) else friday).toInstant().toEpochMilli()
        }
    }
}
