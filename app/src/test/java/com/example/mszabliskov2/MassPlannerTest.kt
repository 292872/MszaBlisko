package com.example.mszabliskov2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime

class MassPlannerTest {
    private val monday = LocalDateTime.of(2026, 12, 28, 16, 50)

    private fun firstMass(church: Church, travelMinutes: Int) =
        MassPlanner.firstReachable(NearChurch(church, 1.0, travelMinutes), monday)?.start

    @Test
    fun `wybiera mszę, na którą da się dojść`() {
        val church = church("17:00", "19:00")
        assertEquals(monday.withHour(17).withMinute(0), firstMass(church, travelMinutes = 10))
        assertEquals(monday.withHour(19).withMinute(0), firstMass(church, travelMinutes = 11))
    }

    @Test
    fun `gdy dziś już nic nie ma, szuka następnego dnia`() {
        assertEquals(monday.plusDays(1).withHour(8).withMinute(0), firstMass(church("08:00"), travelMinutes = 5))
    }

    @Test
    fun `kościół bez godzin nie daje planu`() {
        assertNull(firstMass(church(), travelMinutes = 5))
    }

    @Test
    fun `w święto obowiązuje porządek niedzielny`() {
        val onlySunday = church("10:00", days = setOf(DayOfWeek.SUNDAY))
        assertEquals(LocalDateTime.of(2027, 1, 1, 10, 0), firstMass(onlySunday, travelMinutes = 5))
    }

    @Test
    fun `w Wielki Piątek nie ma zwykłych mszy`() {
        assertTrue(church("18:00").massesOn(ChurchCalendar.easter(2027).minusDays(2)).isEmpty())
    }

    @Test
    fun `samochodem jest szybciej niż pieszo`() {
        val walk = TravelProfile(Travel.WALK).minutes(5.0)
        val car = TravelProfile(Travel.CAR).minutes(5.0)
        assertTrue("pieszo $walk min, autem $car min", car < walk)
    }
}
