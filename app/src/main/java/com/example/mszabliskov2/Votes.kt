package com.example.mszabliskov2

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs

enum class DayType(val code: Int, val label: String, val days: Set<DayOfWeek>) {
    SUNDAY(3, "Niedziela i święta", setOf(DayOfWeek.SUNDAY)),
    SATURDAY(2, "Sobota", setOf(DayOfWeek.SATURDAY)),
    WEEKDAY(
        1, "Od poniedziałku do piątku",
        setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY)
    )
}

data class MassSlot(val dayType: DayType, val time: LocalTime)

data class VoteTotal(val yes: Int, val no: Int)

typealias ChurchVotes = Map<MassSlot, VoteTotal>

data class HourRow(
    val slot: MassSlot,
    val total: VoteTotal,
    val fromSource: Boolean,
    val visible: Boolean
)

/**
 * Zasady wyboru godzin:
 *  - wynik = głosy "jest" minus głosy "nie ma"; godzina ze źródła startuje z +2,
 *  - godzina jest widoczna, gdy wynik jest większy od zera,
 *  - gdy dwie godziny dzieli mniej niż 30 minut, zostaje ta z lepszym wynikiem
 *    (chyba że obie pochodzą ze źródła).
 */
object VoteRules {
    const val CONFIRMED_SCORE = 3
    private const val SOURCE_BONUS = 2
    private const val CONFLICT_MINUTES = 30

    fun rows(church: Church, totals: ChurchVotes): List<HourRow> {
        val source = DayType.values().flatMap { type ->
            church.masses.filter { mass -> mass.days.any { it in type.days } }.map { MassSlot(type, it.time) }
        }.toSet()

        fun total(slot: MassSlot) = totals[slot] ?: VoteTotal(0, 0)
        fun score(slot: MassSlot) = total(slot).yes - total(slot).no + if (slot in source) SOURCE_BONUS else 0

        val accepted = mutableSetOf<MassSlot>()
        (source + totals.keys)
            .filter { score(it) > 0 }
            .sortedWith(compareByDescending<MassSlot> { score(it) }.thenBy { it !in source }.thenBy { it.time })
            .forEach { slot ->
                val conflict = accepted.any { other ->
                    other.dayType == slot.dayType &&
                        abs(other.time.toSecondOfDay() - slot.time.toSecondOfDay()) < CONFLICT_MINUTES * 60 &&
                        !(other in source && slot in source)
                }
                if (!conflict) accepted += slot
            }

        return (source + totals.keys)
            .sortedWith(compareBy({ it.dayType }, { it.time }))
            .map { HourRow(it, total(it), it in source, it in accepted) }
    }

    /** Zwraca kościół z godzinami po uwzględnieniu głosów. */
    fun apply(church: Church, totals: ChurchVotes?): Church {
        if (totals.isNullOrEmpty()) return church
        val visible = rows(church, totals).filter { it.visible }.associateBy { it.slot }

        val fromSource = church.masses.flatMap { mass ->
            DayType.values().mapNotNull { type ->
                val days = mass.days intersect type.days
                val row = visible[MassSlot(type, mass.time)]
                if (days.isEmpty() || row == null) null
                else mass.copy(days = days, userScore = row.total.yes - row.total.no)
            }
        }
        val added = visible.values.filter { !it.fromSource }.map { row ->
            MassTime(
                time = row.slot.time,
                days = row.slot.dayType.days,
                userScore = row.total.yes - row.total.no,
                addedByUsers = true
            )
        }
        return church.copy(masses = fromSource + added)
    }
}

/** Ostatnio pobrane głosy, żeby poprawione godziny były widoczne także bez internetu. */
class VoteCache(private val file: File) {
    fun load(): Map<String, ChurchVotes> = runCatching {
        val root = JSONObject(file.readText())
        root.keys().asSequence().associateWith { id ->
            val rows = root.getJSONArray(id)
            (0 until rows.length()).associate { i ->
                val row = rows.getJSONArray(i)
                val type = DayType.values().first { it.code == row.getInt(0) }
                MassSlot(type, LocalTime.parse(row.getString(1))) to VoteTotal(row.getInt(2), row.getInt(3))
            }
        }
    }.getOrDefault(emptyMap())

    fun save(votes: Map<String, ChurchVotes>) {
        val root = JSONObject()
        votes.filterValues { it.isNotEmpty() }.forEach { (id, slots) ->
            val rows = JSONArray()
            slots.forEach { (slot, total) ->
                rows.put(JSONArray().put(slot.dayType.code).put(slot.time.toString()).put(total.yes).put(total.no))
            }
            root.put(id, rows)
        }
        runCatching { file.writeText(root.toString()) }
    }
}

/**
 * Połączenie z Supabase przez zwykłe REST, bez dodatkowych bibliotek.
 * Każda instalacja dostaje anonimowe konto, żeby na jedną godzinę przypadał jeden głos.
 * Wszystkie metody wywołuj poza głównym wątkiem.
 */
class VoteClient(baseUrl: String, private val apiKey: String, private val sessionFile: File) {
    private val base = baseUrl.trimEnd('/')

    /** Baza zwraca sumy dla najwyżej 200 kościołów naraz. */
    fun fetchTotals(churchIds: List<String>): Map<String, ChurchVotes> {
        val result = churchIds.associateWith { mutableMapOf<MassSlot, VoteTotal>() }
        churchIds.chunked(200).forEach { part ->
            val body = JSONObject().put("church_ids", JSONArray(part))
            val rows = JSONArray(request("/rest/v1/rpc/mass_totals", body.toString()))
            for (i in 0 until rows.length()) {
                val row = rows.getJSONObject(i)
                val type = DayType.values().firstOrNull { it.code == row.getInt("day_type") } ?: continue
                val slot = MassSlot(type, LocalTime.parse(row.getString("mass_time")))
                result[row.getString("church_id")]?.put(slot, VoteTotal(row.getInt("yes_votes"), row.getInt("no_votes")))
            }
        }
        return result
    }

    /** Ponowny głos tej samej osoby na tę samą godzinę zastępuje poprzedni. */
    @Synchronized
    fun vote(churchId: String, slot: MassSlot, exists: Boolean) {
        val body = JSONObject()
            .put("church_id", churchId)
            .put("day_type", slot.dayType.code)
            .put("mass_time", "%02d:%02d".format(Locale.ROOT, slot.time.hour, slot.time.minute))
            .put("vote", if (exists) 1 else -1)
        request(
            path = "/rest/v1/mass_votes?on_conflict=user_id,church_id,day_type,mass_time",
            body = body.toString(),
            token = accessToken(),
            prefer = "resolution=merge-duplicates,return=minimal"
        )
    }

    private fun accessToken(): String {
        val saved = runCatching { JSONObject(sessionFile.readText()) }.getOrNull()
        if (saved != null) {
            if (saved.getLong("expiresAt") > System.currentTimeMillis() + 60_000) return saved.getString("access")
            try {
                val body = JSONObject().put("refresh_token", saved.getString("refresh"))
                return store(request("/auth/v1/token?grant_type=refresh_token", body.toString()))
            } catch (e: HttpException) {
                // Nowe konto tylko wtedy, gdy serwer odrzucił stare, a nie przy awarii sieci
                if (e.code !in 400..403) throw e
            }
        }
        return store(request("/auth/v1/signup", "{}"))
    }

    private fun store(response: String): String {
        val json = JSONObject(response)
        val access = json.getString("access_token")
        sessionFile.writeText(
            JSONObject()
                .put("access", access)
                .put("refresh", json.getString("refresh_token"))
                .put("expiresAt", System.currentTimeMillis() + json.getLong("expires_in") * 1000)
                .toString()
        )
        return access
    }

    private class HttpException(val code: Int) : IOException("HTTP $code")

    private fun request(path: String, body: String, token: String? = null, prefer: String? = null): String {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.doOutput = true
            connection.setRequestProperty("apikey", apiKey)
            connection.setRequestProperty("Content-Type", "application/json")
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            prefer?.let { connection.setRequestProperty("Prefer", it) }
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            if (code !in 200..299) throw HttpException(code)
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }
}
