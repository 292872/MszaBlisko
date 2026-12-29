package com.example.mszabliskov2

import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.LocalTime

// Udawane części aplikacji. Testy działają na komputerze, bez telefonu i bez internetu,
// bo AppModel zna tylko interfejsy Store i Platform, a nie konkretne klasy.

/** Ustawienia trzymane w pamięci zamiast w telefonie. */
class MemoryStore : Store {
    private val values = mutableMapOf<String, String>()
    override fun get(key: String): String? = values[key]
    override fun put(key: String, value: String) {
        values[key] = value
    }
}

/** Telefon, który niczego nie robi, tylko zapisuje, o co go poproszono. */
class FakePlatform(var location: LocationResult = LocationResult.Unavailable) : Platform {
    val calls = mutableListOf<String>()

    private fun remember(call: String): Boolean = calls.add(call)

    override fun canLocateWithoutAsking() = true
    override fun locate(onResult: (LocationResult) -> Unit) = onResult(location)
    override fun openLocationSettings() = remember("ustawienia lokalizacji")
    override suspend fun findAddress(query: String): List<Place> = emptyList()
    override fun navigate(target: GeoPoint, route: Route) = remember("trasa $route")
    override fun showMap(center: GeoPoint) = remember("mapa")
    override fun dial(phone: String) = remember("telefon $phone")
    override fun openWeb(url: String) = remember("strona $url")
    override fun share(text: String) = remember("wyślij $text")
    override fun email(address: String, subject: String) = remember("e-mail $address")
    override fun setAlarm(at: LocalTime, label: String) = remember("budzik $at")
    override fun addToCalendar(start: LocalDateTime, title: String, place: String) = remember("kalendarz $start")
}

val WROCLAW = GeoPoint(51.11, 17.03)

/** Kościół do testów: podane godziny obowiązują we wszystkie dni z [days]. */
fun church(vararg hours: String, id: String = "a", days: Set<DayOfWeek> = MassTime.ALL_DAYS) = Church(
    id = id,
    name = "Kościół $id",
    address = "",
    point = WROCLAW,
    masses = hours.map { MassTime(LocalTime.parse(it), days) }
)

/** Plik z danymi w takim samym układzie, jaki zapisuje skrypt aktualizuj.py. */
fun dataFile(vararg churches: String): ByteArray =
    """{"schema":2,"updatedAt":"2026-12-29","count":${churches.size},"churches":[
${churches.joinToString(",\n")}
]}
""".toByteArray()

fun churchLine(id: String, lat: Double, hour: String) =
    """{"id":"$id","lat":$lat,"lng":17.03,"name":"Kościół $id","masses":[{"time":"$hour","days":[1,2,3,4,5,6,7]}]}"""
