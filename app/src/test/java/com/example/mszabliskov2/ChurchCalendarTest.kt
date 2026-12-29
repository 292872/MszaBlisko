package com.example.mszabliskov2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ChurchCalendarTest {
    @Test
    fun `Wielkanoc wypada w znanych datach`() {
        assertEquals(LocalDate.of(2026, 4, 5), ChurchCalendar.easter(2026))
        assertEquals(LocalDate.of(2027, 3, 28), ChurchCalendar.easter(2027))
        assertEquals(LocalDate.of(2038, 4, 25), ChurchCalendar.easter(2038))
    }

    @Test
    fun `Boże Ciało jest 60 dni po Wielkanocy i jest nakazane`() {
        val date = LocalDate.of(2027, 5, 27)
        assertEquals("Boże Ciało", ChurchCalendar.nameOf(date))
        assertTrue(ChurchCalendar.isObligatory(date))
    }

    @Test
    fun `drugi dzień świąt ma niedzielny porządek, ale nie jest nakazany`() {
        val date = LocalDate.of(2026, 12, 26)
        assertTrue(ChurchCalendar.hasSundayOrder(date))
        assertFalse(ChurchCalendar.isObligatory(date))
    }
}
