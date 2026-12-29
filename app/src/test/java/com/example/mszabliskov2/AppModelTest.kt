package com.example.mszabliskov2

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalDateTime

class AppModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store = MemoryStore()
    private val platform = FakePlatform()
    private val now = LocalDateTime.of(2026, 12, 28, 16, 0)
    private lateinit var model: AppModel

    /** Ten sam AppModel co w aplikacji, tylko z udawanym telefonem i stałym zegarem. */
    private fun newModel() = AppModel(
        store = store,
        repository = ChurchRepository(folder.root, dataUrl = "") {
            dataFile(churchLine("a", 51.11, "17:00"), churchLine("b", 51.115, "18:00"))
        },
        voteClient = null,
        voteCache = VoteCache(folder.newFile()),
        readPlaces = { "Wrocław;dolnośląskie;51.11;17.03;670000" },
        platform = platform,
        scope = CoroutineScope(Dispatchers.Unconfined),
        worker = Dispatchers.Unconfined,
        clock = { now }
    ).also { it.start() }

    @Before
    fun setUp() {
        model = newModel()
    }

    @Test
    fun `po wybraniu miejsca pokazuje msze po kolei`() {
        model.choosePlace(Place("Wrocław", WROCLAW))
        assertEquals(listOf("a", "b"), model.home?.plans?.map { it.church.id })
    }

    @Test
    fun `lokalizacja z telefonu dostaje nazwę miejscowości`() {
        platform.location = LocationResult.Found(WROCLAW)
        model.useMyLocation()
        assertEquals("Wrocław", model.place?.label)
    }

    @Test
    fun `brak zgody na lokalizację daje komunikat, a nie awarię`() {
        platform.location = LocationResult.Denied
        model.useMyLocation()
        assertEquals(Action.ENTER_PLACE, model.message?.action)
    }

    @Test
    fun `położenie poza Polską daje komunikat i nie zmienia miejsca`() {
        platform.location = LocationResult.Found(GeoPoint(37.42, -122.08))
        model.useMyLocation()
        assertEquals("Jesteś poza Polską", model.message?.title)
        assertNull(model.place)
    }

    @Test
    fun `budzik dzwoni 15 minut przed wyjściem`() {
        model.choosePlace(Place("Wrocław", WROCLAW))
        val plan = model.home!!.plans.first()
        model.askReminder(plan)
        model.confirmReminder()
        assertEquals(listOf("budzik ${plan.leaveAt.minusMinutes(15).toLocalTime()}"), platform.calls)
    }

    @Test
    fun `ulubione zostają po ponownym uruchomieniu`() {
        assertFalse(model.hasFavourites)
        model.toggleFavourite("a")
        assertTrue(newModel().hasFavourites)
    }

    @Test
    fun `przycisk Wróć zamyka ostatni ekran`() {
        model.open(Screen.When)
        assertTrue(model.canGoBack)
        model.back()
        assertEquals(Screen.Home, model.screen)
        assertFalse(model.canGoBack)
    }
}
