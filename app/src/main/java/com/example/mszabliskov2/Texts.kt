package com.example.mszabliskov2

import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/** Polskie teksty z odmianą. Bez systemowych formatów, żeby wszędzie wyglądały tak samo. */
object Texts {
    private val weekdays =
        listOf("poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota", "niedziela")
    private val onWeekday = listOf(
        "w poniedziałek", "we wtorek", "w środę", "w czwartek", "w piątek", "w sobotę", "w niedzielę"
    )
    private val monthsOf = listOf(
        "stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca",
        "lipca", "sierpnia", "września", "października", "listopada", "grudnia"
    )
    private val inMonths = listOf(
        "styczniu", "lutym", "marcu", "kwietniu", "maju", "czerwcu",
        "lipcu", "sierpniu", "wrześniu", "październiku", "listopadzie", "grudniu"
    )

    /** "w lipcu, sierpniu i wrześniu" */
    fun inMonths(numbers: Collection<Int>): String = "w " + list(numbers.sorted().map { inMonths[it - 1] })

    fun list(items: List<String>): String =
        if (items.size < 2) items.joinToString() else items.dropLast(1).joinToString(", ") + " i " + items.last()

    fun plural(n: Int, one: String, few: String, many: String): String = when {
        n == 1 -> one
        n % 10 in 2..4 && n % 100 !in 12..14 -> few
        else -> many
    }

    fun time(time: LocalTime): String = "%d:%02d".format(Locale.ROOT, time.hour, time.minute)

    /** Biernik, do "za ...": "45 minut", "1 godzinę 20 minut". */
    fun duration(totalMinutes: Int): String = spell(totalMinutes, "godzinę", "minutę")

    private fun spell(totalMinutes: Int, oneHour: String, oneMinute: String): String {
        val total = max(0, totalMinutes)
        val hours = total / 60
        val rest = total % 60
        val hoursText = "$hours " + plural(hours, oneHour, "godziny", "godzin")
        val minutesText = "$rest " + plural(rest, oneMinute, "minuty", "minut")
        return when {
            hours == 0 -> minutesText
            rest == 0 -> hoursText
            else -> "$hoursText $minutesText"
        }
    }

    fun startsIn(minutes: Int): String = if (minutes <= 0) "teraz" else "za " + duration(minutes)

    fun distance(km: Double): String = when {
        km < 0.95 -> "${max(50, (km * 20).roundToInt() * 50)} m"
        km < 10 -> "%.1f km".format(Locale.ROOT, km).replace('.', ',').replace(",0 km", " km")
        else -> "${km.roundToInt()} km"
    }

    fun travel(minutes: Int, travel: Travel): String = when (travel) {
        Travel.WALK -> spell(minutes, "godzina", "minuta") + " pieszo"
        Travel.CAR -> "około " + minutesOf(minutes) + " samochodem"
    }

    /** Dopełniacz po "około". */
    private fun minutesOf(n: Int): String {
        val hours = n / 60
        val rest = n % 60
        val h = if (hours == 1) "1 godziny" else "$hours godzin"
        val m = if (rest == 1) "1 minuty" else "$rest minut"
        return when {
            hours == 0 -> m
            rest == 0 -> h
            else -> "$h $m"
        }
    }

    fun date(date: LocalDate): String = "${date.dayOfMonth} ${monthsOf[date.monthValue - 1]}"

    fun fullDate(date: LocalDate): String = "${date(date)} ${date.year}"

    fun weekday(date: LocalDate): String = weekdays[date.dayOfWeek.value - 1]

    /** Krótko, do listy: "dziś", "jutro", "w niedzielę", "3 stycznia". */
    fun day(date: LocalDate, today: LocalDate): String =
        when (val days = ChronoUnit.DAYS.between(today, date).toInt()) {
            0 -> "dziś"
            1 -> "jutro"
            in 2..6 -> onWeekday[date.dayOfWeek.value - 1]
            else -> if (days < 0) date(date) else "${weekday(date)}, ${date(date)}"
        }

    /** Nagłówek: "Dziś, poniedziałek 28 grudnia", "Niedziela, 3 stycznia". */
    fun dayTitle(date: LocalDate, today: LocalDate): String =
        when (ChronoUnit.DAYS.between(today, date).toInt()) {
            0 -> "Dziś, ${weekday(date)} ${date(date)}"
            1 -> "Jutro, ${weekday(date)} ${date(date)}"
            else -> "${weekday(date).capitalized()}, ${date(date)}"
        }

    private val hanging = Regex("(?<=^|[\\s(„])([aiouwzAIOUWZ]) ")
    private val numberWithUnit = Regex("(\\d) (?=\\p{L})")

    /** Twarde spacje: "150 m", "3 stycznia" i "w niedzielę" nie rozdzielają się między wiersze. */
    fun glue(text: String): String =
        text.replace(hanging, "$1\u00A0").replace(numberWithUnit, "$1\u00A0")

    fun String.capitalized(): String = replaceFirstChar { it.titlecase(Locale.ROOT) }
}
