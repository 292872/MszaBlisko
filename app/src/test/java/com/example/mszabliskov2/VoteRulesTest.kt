package com.example.mszabliskov2

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class VoteRulesTest {
    private val sunday = LocalDate.of(2027, 1, 10)

    /** Godziny niedzielne kościoła z mszą o 18:00 po uwzględnieniu głosów. */
    private fun hoursAfter(vararg votes: Pair<String, VoteTotal>): List<String> {
        val totals = votes.associate { (hour, total) -> MassSlot(DayType.SUNDAY, LocalTime.parse(hour)) to total }
        return VoteRules.apply(church("18:00"), totals).massesOn(sunday).map { it.time.toString() }
    }

    @Test
    fun `godzina ze strony parafii ma na starcie 2 punkty`() {
        assertEquals(listOf("18:00"), hoursAfter("18:00" to VoteTotal(yes = 0, no = 1)))
        assertEquals(emptyList<String>(), hoursAfter("18:00" to VoteTotal(yes = 0, no = 2)))
    }

    @Test
    fun `trzy zgodne głosy zmieniają godzinę`() {
        assertEquals(listOf("18:00"), hoursAfter("18:15" to VoteTotal(yes = 2, no = 0)))
        assertEquals(listOf("18:15"), hoursAfter("18:15" to VoteTotal(yes = 3, no = 0)))
    }

    @Test
    fun `wygrywa godzina, którą potwierdza więcej osób`() {
        val hours = hoursAfter("14:00" to VoteTotal(2, 0), "14:15" to VoteTotal(5, 0))
        assertEquals(listOf("14:15", "18:00"), hours)
    }
}
