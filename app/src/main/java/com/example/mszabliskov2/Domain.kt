package com.example.mszabliskov2

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.asin
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// Czysta logika, bez Androida i bez ekranów.

data class GeoPoint(val lat: Double, val lng: Double) {
    fun distanceKmTo(other: GeoPoint): Double {
        val dLat = Math.toRadians(other.lat - lat)
        val dLng = Math.toRadians(other.lng - lng)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat)) * cos(Math.toRadians(other.lat)) * sin(dLng / 2) * sin(dLng / 2)
        return 2 * EARTH_RADIUS_KM * asin(sqrt(a))
    }

    private companion object {
        const val EARTH_RADIUS_KM = 6371.0
    }
}

// ---------- Kościół i jego msze ----------

data class MassTime(
    val time: LocalTime,
    val days: Set<DayOfWeek>,
    /** Miesiące, w których msza jest odprawiana, np. bez lipca i sierpnia. */
    val months: Set<Int> = ALL_MONTHS,
    val note: String = "",
    /** Potwierdzenia minus zaprzeczenia użytkowników. */
    val userScore: Int = 0,
    val addedByUsers: Boolean = false
) {
    companion object {
        val ALL_MONTHS: Set<Int> = (1..12).toSet()
        val ALL_DAYS: Set<DayOfWeek> = DayOfWeek.values().toSet()
    }
}

/** Wyjątek na konkretny dzień. Zastępuje cały zwykły porządek; pusta lista = brak mszy. */
data class MassException(val date: LocalDate, val masses: List<MassTime>)

enum class Wheelchair(val code: String, val label: String) {
    YES("yes", "Wejście dostępne dla wózków"),
    LIMITED("limited", "Wejście częściowo dostępne dla wózków"),
    NO("no", "Wejście niedostępne dla wózków")
}

data class Church(
    val id: String,
    val name: String,
    val address: String,
    val point: GeoPoint,
    val masses: List<MassTime> = emptyList(),
    val exceptions: List<MassException> = emptyList(),
    val verifiedOn: LocalDate? = null,
    val phone: String = "",
    val website: String = "",
    val wheelchair: Wheelchair? = null
) {
    val hasHours: Boolean get() = masses.isNotEmpty() || exceptions.isNotEmpty()

    fun massesOn(date: LocalDate): List<MassTime> {
        val exception = exceptions.firstOrNull { it.date == date }
        val list = when {
            exception != null -> exception.masses
            // W Triduum nie ma zwykłego porządku mszy, liczą się tylko wpisane wyjątki.
            ChurchCalendar.isTriduum(date) -> emptyList()
            else -> {
                val day = if (ChurchCalendar.hasSundayOrder(date)) DayOfWeek.SUNDAY else date.dayOfWeek
                masses.filter { day in it.days && date.monthValue in it.months }
            }
        }
        return list.sortedBy { it.time }
    }

    fun warningOn(date: LocalDate): String? =
        if (exceptions.any { it.date == date }) null else ChurchCalendar.warningFor(date)

    /** Godziny niepotwierdzone od ponad pół roku. */
    fun isStale(today: LocalDate): Boolean = verifiedOn == null || verifiedOn.isBefore(today.minusMonths(6))
}

/** Msza w telewizji albo radiu, dla osób, które nie mogą wyjść z domu. */
data class Broadcast(val time: LocalTime, val station: String, val place: String)

// ---------- Kalendarz ----------

/** Święta i dni, w których obowiązuje inny porządek mszy niż w zwykły dzień tygodnia. */
object ChurchCalendar {
    private val easterCache = ConcurrentHashMap<Int, LocalDate>()

    fun easter(year: Int): LocalDate = easterCache.getOrPut(year) { computeEaster(year) }

    /** Algorytm Meeusa/Jonesa/Butchera dla kalendarza gregoriańskiego. */
    private fun computeEaster(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val n = h + l - 7 * m + 114
        return LocalDate.of(year, n / 31, n % 31 + 1)
    }

    fun nameOf(date: LocalDate): String? {
        when (date.monthValue to date.dayOfMonth) {
            1 to 1 -> return "Nowy Rok"
            1 to 6 -> return "Trzech Króli"
            8 to 15 -> return "Wniebowzięcie NMP"
            11 to 1 -> return "Wszystkich Świętych"
            12 to 24 -> return "Wigilia"
            12 to 25 -> return "Boże Narodzenie"
            12 to 26 -> return "Drugi dzień świąt"
            12 to 31 -> return "Sylwester"
        }
        return when (ChronoUnit.DAYS.between(easter(date.year), date).toInt()) {
            -46 -> "Środa Popielcowa"
            -7 -> "Niedziela Palmowa"
            -3 -> "Wielki Czwartek"
            -2 -> "Wielki Piątek"
            -1 -> "Wielka Sobota"
            0 -> "Wielkanoc"
            1 -> "Poniedziałek Wielkanocny"
            49 -> "Zielone Świątki"
            60 -> "Boże Ciało"
            else -> null
        }
    }

    /** Święta nakazane poza niedzielą: udział we mszy obowiązuje jak w niedzielę. */
    fun isObligatory(date: LocalDate): Boolean = when (date.monthValue to date.dayOfMonth) {
        1 to 1, 1 to 6, 8 to 15, 11 to 1, 12 to 25 -> true
        else -> date == easter(date.year).plusDays(60)
    }

    /** Dni z niedzielnym porządkiem mszy. */
    fun hasSundayOrder(date: LocalDate): Boolean =
        isObligatory(date) ||
            (date.monthValue == 12 && date.dayOfMonth == 26) ||
            date == easter(date.year).plusDays(1)

    /** Wielki Czwartek, Wielki Piątek i Wielka Sobota. */
    fun isTriduum(date: LocalDate): Boolean {
        val easter = easter(date.year)
        return date >= easter.minusDays(3) && date < easter
    }

    /** Ostrzeżenie dla dni, w które godziny często odbiegają od porządku. */
    fun warningFor(date: LocalDate): String? = when {
        isTriduum(date) -> "W Triduum Paschalne nie ma zwykłych mszy. Sprawdź godziny w parafii."
        date.monthValue == 12 && date.dayOfMonth == 24 ->
            "W Wigilię wieczorne msze są zwykle odwołane. Sprawdź w parafii."
        date.monthValue == 12 && date.dayOfMonth == 31 -> "W Sylwestra godziny mogą być inne. Sprawdź w parafii."
        date == easter(date.year) || hasSundayOrder(date) ->
            "W święto godziny mogą być trochę inne niż w niedzielę."
        else -> null
    }

    /** Najbliższe święto nakazane w ciągu [days] dni, jeśli nie wypada w niedzielę. */
    fun nextObligatory(today: LocalDate, days: Long = 7): LocalDate? =
        (0..days).map { today.plusDays(it) }.firstOrNull { isObligatory(it) && it.dayOfWeek != DayOfWeek.SUNDAY }
}

// ---------- Droga do kościoła ----------

enum class Travel { WALK, CAR }

enum class Pace(val label: String, val kmh: Double) {
    SLOW("Powoli", 3.0),
    NORMAL("Zwykle", 4.0),
    FAST("Szybko", 5.0)
}

data class TravelProfile(val travel: Travel = Travel.WALK, val pace: Pace = Pace.NORMAL) {
    /** Pierwszy promień szukania: godzina marszu albo 15 km samochodem. */
    val radiusKm: Double get() = if (travel == Travel.CAR) 15.0 else pace.kmh * 0.8

    /** Szacunek: ulice są dłuższe niż linia prosta, a do jazdy dochodzi 5 minut na wsiadanie i parking. */
    fun minutes(directKm: Double): Int = when (travel) {
        Travel.WALK -> max(1, ceil(directKm * 1.25 / pace.kmh * 60).toInt())
        Travel.CAR -> {
            val roadKm = directKm * 1.35
            val city = minOf(roadKm, 6.0) / 30.0
            val outside = max(0.0, roadKm - 6.0) / 55.0
            5 + ceil((city + outside) * 60).toInt()
        }
    }
}

// ---------- Wyszukiwanie ----------

/** Kiedy szukamy: teraz albo w wybranym dniu (cały dzień lub od podanej godziny). */
sealed class WhenChoice {
    object Now : WhenChoice()
    data class Day(val date: LocalDate, val fromHour: Int? = null) : WhenChoice()
}

data class NearChurch(val church: Church, val distanceKm: Double, val travelMinutes: Int)

data class Plan(
    val church: Church,
    val start: LocalDateTime,
    val mass: MassTime,
    val distanceKm: Double,
    val travelMinutes: Int,
    /** Minuty od chwili wyszukiwania do początku mszy. */
    val minutesUntil: Int
) {
    val leaveAt: LocalDateTime get() = start.minusMinutes(travelMinutes.toLong())
    val marginMinutes: Int get() = minutesUntil - travelMinutes
    val isTight: Boolean get() = marginMinutes < 10
}

data class ChurchDay(val near: NearChurch, val masses: List<MassTime>)

object MassPlanner {
    private const val LOOKAHEAD_DAYS = 8L

    /** Pierwsza msza, na którą da się dotrzeć, wyruszając o [from]. */
    fun firstReachable(near: NearChurch, from: LocalDateTime): Plan? {
        val arrival = from.plusMinutes(near.travelMinutes.toLong())
        for (offset in 0L..LOOKAHEAD_DAYS) {
            val date = from.toLocalDate().plusDays(offset)
            val mass = near.church.massesOn(date).firstOrNull { !LocalDateTime.of(date, it.time).isBefore(arrival) }
                ?: continue
            return plan(near, LocalDateTime.of(date, mass.time), mass, from)
        }
        return null
    }

    fun plan(near: NearChurch, start: LocalDateTime, mass: MassTime, from: LocalDateTime) = Plan(
        church = near.church,
        start = start,
        mass = mass,
        distanceKm = near.distanceKm,
        travelMinutes = near.travelMinutes,
        minutesUntil = ChronoUnit.MINUTES.between(from, start).toInt()
    )

    /** Po jednej, najwcześniejszej możliwej mszy z każdego kościoła, w kolejności godzin. */
    fun upcoming(churches: List<NearChurch>, from: LocalDateTime): List<Plan> =
        churches.mapNotNull { firstReachable(it, from) }
            .sortedWith(compareBy({ it.start }, { it.travelMinutes }))

    /** Wszystkie msze danego dnia, od najbliższego kościoła. */
    fun wholeDay(churches: List<NearChurch>, date: LocalDate, now: LocalDateTime): List<ChurchDay> =
        churches.mapNotNull { near ->
            val masses = near.church.massesOn(date).filter { LocalDateTime.of(date, it.time) >= now }
            if (masses.isEmpty()) null else ChurchDay(near, masses)
        }
}

// ---------- Porządek mszy na ekranie kościoła ----------

data class ScheduleGroup(val title: String, val masses: List<MassTime>)

object Schedule {
    private val plural = listOf("Poniedziałki", "Wtorki", "Środy", "Czwartki", "Piątki", "Soboty")
    private val from = listOf("poniedziałku", "wtorku", "środy", "czwartku", "piątku", "soboty")

    /** Łączy dni o takim samym porządku, np. "Od poniedziałku do piątku". */
    fun of(church: Church, month: Int): List<ScheduleGroup> {
        fun on(day: DayOfWeek) =
            church.masses.filter { day in it.days && month in it.months }.sortedBy { it.time }

        val result = mutableListOf<ScheduleGroup>()
        on(DayOfWeek.SUNDAY).takeIf { it.isNotEmpty() }?.let { result += ScheduleGroup("Niedziele i święta", it) }

        val weekdays = (0..5).map { DayOfWeek.of(it + 1) }
            .groupBy { day -> on(day).map { it.time to it.note } }
            .filterKeys { it.isNotEmpty() }
            .values
            // Najpierw dni robocze, na końcu sama sobota
            .sortedBy { days -> days.first().value }
        weekdays.forEach { days -> result += ScheduleGroup(title(days.map { it.value - 1 }), on(days.first())) }
        return result
    }

    private fun title(days: List<Int>): String {
        val isRun = days.last() - days.first() == days.size - 1
        return when {
            days.size >= 3 && isRun -> "Od ${from[days.first()]} do ${from[days.last()]}"
            days.size == 1 -> plural[days.first()]
            else -> {
                val names = days.mapIndexed { i, day -> if (i == 0) plural[day] else plural[day].lowercase() }
                Texts.list(names)
            }
        }
    }

    /** Dopisek dla mszy odprawianych tylko przez część roku. */
    fun monthsNote(mass: MassTime): String {
        val missing = MassTime.ALL_MONTHS - mass.months
        return when {
            missing.isEmpty() -> ""
            missing.size <= 4 -> Texts.inMonths(missing) + " nie ma tej mszy"
            else -> "tylko " + Texts.inMonths(mass.months)
        }
    }
}
