package com.example.mszabliskov2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertNull
import org.junit.Test

class ChurchIndexTest {
    private val file = dataFile(churchLine("daleki", 51.20, "09:00"), churchLine("bliski", 51.11, "10:00"))

    @Test
    fun `kościoły są od najbliższego`() {
        val found = ChurchIndex.read(file).near(WROCLAW, radiusKm = 20.0, limit = 10)
        assertEquals(listOf("bliski", "daleki"), found.map { (church, _) -> church.id })
    }

    @Test
    fun `promień odcina dalekie kościoły`() {
        val found = ChurchIndex.read(file).near(WROCLAW, radiusKm = 5.0, limit = 10)
        assertEquals(listOf("bliski"), found.map { (church, _) -> church.id })
    }

    @Test
    fun `ucięty plik jest odrzucany`() {
        assertThrows(Exception::class.java) { ChurchIndex.read(file.copyOf(file.size - 20)) }
    }

    @Test
    fun `nieznany kościół to null, a nie błąd`() {
        assertNull(ChurchIndex.read(file).byId("nie ma takiego"))
    }
}
