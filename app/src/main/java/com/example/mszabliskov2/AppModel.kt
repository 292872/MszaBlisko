package com.example.mszabliskov2

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// Stan aplikacji. Nie zna Androida: telefon jest schowany za interfejsami Platform i Store.

interface Store {
    fun get(key: String): String?
    fun put(key: String, value: String)
}

sealed class LocationResult {
    class Found(val point: GeoPoint) : LocationResult()
    object Denied : LocationResult()
    object Disabled : LocationResult()
    object Unavailable : LocationResult()
}

enum class Route { WALK, CAR, TRANSIT }

/** Wszystko, co wymaga telefonu. Metody Boolean zwracają false, gdy brakuje potrzebnej aplikacji. */
interface Platform {
    fun canLocateWithoutAsking(): Boolean
    fun locate(onResult: (LocationResult) -> Unit)
    fun openLocationSettings(): Boolean
    suspend fun findAddress(query: String): List<Place>
    fun navigate(target: GeoPoint, route: Route): Boolean
    fun showMap(center: GeoPoint): Boolean
    fun dial(phone: String): Boolean
    fun openWeb(url: String): Boolean
    fun share(text: String): Boolean
    fun email(address: String, subject: String): Boolean
    fun setAlarm(at: LocalTime, label: String): Boolean
    fun addToCalendar(start: LocalDateTime, title: String, place: String): Boolean
}

sealed class Screen {
    object Home : Screen()
    object Favourites : Screen()
    object Settings : Screen()
    object Where : Screen()
    object When : Screen()
    data class Hour(val date: LocalDate) : Screen()
    object Missing : Screen()
    object Broadcasts : Screen()
    data class Details(val churchId: String, val start: LocalDateTime? = null) : Screen()
    data class Hours(val churchId: String) : Screen()
    data class AddHour(val churchId: String, val dayType: DayType) : Screen()
}

enum class TextSize(val label: String, val scale: Float) {
    NORMAL("Zwykłe", 1f), LARGE("Duże", 1.2f), HUGE("Bardzo duże", 1.4f)
}

enum class Colors(val label: String) { SYSTEM("Jak w telefonie"), LIGHT("Jasne"), DARK("Ciemne") }

data class HomeData(
    val now: LocalDateTime,
    val choice: WhenChoice,
    val profile: TravelProfile,
    /** Msze po kolei (szukanie "teraz" albo od wybranej godziny). */
    val plans: List<Plan>,
    /** Kościoły z godzinami z całego dnia. */
    val wholeDay: List<ChurchDay>,
    val missing: List<NearChurch>,
    /** Prawda, gdy w pobliżu było za mało kościołów i szukaliśmy dalej. */
    val searchedFurther: Boolean
)

data class ChurchDetails(
    val near: NearChurch,
    val plan: Plan?,
    val schedule: List<ScheduleGroup>,
    val isFavourite: Boolean
)

data class Reminder(val plan: Plan, val alarmAt: LocalDateTime, val byAlarm: Boolean)

enum class Action { LOCATION_SETTINGS, ENTER_PLACE }

data class Message(val title: String, val text: String, val action: Action? = null)

enum class AddressSearch { IDLE, SEARCHING, EMPTY, FAILED }

class AppModel(
    private val store: Store,
    private val repository: ChurchRepository,
    private val voteClient: VoteClient?,
    private val voteCache: VoteCache,
    private val readPlaces: () -> String,
    private val platform: Platform,
    private val scope: CoroutineScope,
    private val worker: CoroutineDispatcher,
    private val clock: () -> LocalDateTime = { LocalDateTime.now() }
) {
    // ---------- Stan dla ekranów ----------

    val stack = mutableStateListOf<Screen>(Screen.Home)
    val screen: Screen get() = stack.last()
    val canGoBack: Boolean get() = stack.size > 1 || screen != Screen.Home

    var isStarted by mutableStateOf(false)
        private set
    var place by mutableStateOf<Place?>(null)
        private set
    var recentPlaces by mutableStateOf<List<Place>>(emptyList())
        private set
    var isLocating by mutableStateOf(false)
        private set
    var choice by mutableStateOf<WhenChoice>(WhenChoice.Now)
        private set
    var profile by mutableStateOf(TravelProfile())
        private set
    var textSize by mutableStateOf(TextSize.NORMAL)
        private set
    var colors by mutableStateOf(Colors.SYSTEM)
        private set
    var home by mutableStateOf<HomeData?>(null)
        private set
    var favourites by mutableStateOf<List<ChurchDetails>>(emptyList())
        private set
    var hasFavourites by mutableStateOf(false)
        private set
    var message by mutableStateOf<Message?>(null)
        private set
    var reminder by mutableStateOf<Reminder?>(null)
        private set
    var addressSearch by mutableStateOf(AddressSearch.IDLE)
        private set
    var foundAddresses by mutableStateOf<List<Place>>(emptyList())
        private set
    var suggestions by mutableStateOf<List<Place>>(emptyList())
        private set
    var updatedOn by mutableStateOf<LocalDate?>(null)
        private set
    var broadcasts by mutableStateOf<List<Broadcast>>(emptyList())
        private set
    var isSyncing by mutableStateOf(false)
        private set
    var isVoting by mutableStateOf(false)
        private set
    /** Rośnie po każdej zmianie danych; ekrany szczegółów liczą się wtedy od nowa. */
    var dataVersion by mutableStateOf(0)
        private set

    val votingEnabled: Boolean get() = voteClient != null
    val reportingEnabled: Boolean get() = Config.REPORT_EMAIL.isNotBlank()

    // ---------- Dane ----------

    @Volatile private var index: ChurchIndex? = null
    @Volatile private var votes: Map<String, ChurchVotes> = emptyMap()
    private var votesFetchedAt: Map<String, LocalDateTime> = emptyMap()
    private var myVotes: Map<String, Boolean> = emptyMap()
    private var favouriteIds: List<String> = emptyList()
    private val places by lazy { PlaceIndex(readPlaces()) }
    private var locatedAt: LocalDateTime? = null
    private var refreshJob: Job? = null
    private var suggestionJob: Job? = null
    private var tickJob: Job? = null

    fun start() {
        if (isStarted) return
        restore()
        isStarted = true
        scope.launch {
            val loaded = withContext(worker) {
                votes = voteCache.load()
                repository.loadLocal()
            }
            useIndex(loaded)
            sync(force = false)
        }
    }

    private fun useIndex(loaded: ChurchIndex) {
        index = loaded
        updatedOn = loaded.updatedOn
        broadcasts = loaded.broadcasts
        refresh()
    }

    /** Wywoływane, gdy aplikacja pojawia się na ekranie i gdy z niego znika. */
    fun onVisible(visible: Boolean) {
        tickJob?.cancel()
        if (!visible) return
        tickJob = scope.launch {
            while (true) {
                refresh()
                val now = clock()
                delay(60_000L - now.second * 1000L - now.nano / 1_000_000L + 50L)
            }
        }
        val isOld = locatedAt?.let { Duration.between(it, clock()).toMinutes() >= 10 } ?: true
        if (place?.isMine == true && isOld && platform.canLocateWithoutAsking()) locate(quiet = true)
    }

    // ---------- Nawigacja ----------

    fun open(target: Screen) {
        if (screen != target) stack.add(target)
        if (target == Screen.Where) resetAddressSearch()
    }

    fun openTab(target: Screen) {
        stack.clear()
        stack.add(target)
        refresh()
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.size - 1) else if (screen != Screen.Home) openTab(Screen.Home)
    }

    // ---------- Gdzie ----------

    fun useMyLocation() = locate(quiet = false)

    private fun locate(quiet: Boolean) {
        if (isLocating) return
        isLocating = true
        platform.locate { result ->
            isLocating = false
            when (result) {
                is LocationResult.Found -> {
                    locatedAt = clock()
                    scope.launch {
                        val isAbroad = withContext(worker) { index?.near(result.point, MAX_RADIUS_KM, 1)?.isEmpty() == true }
                        if (isAbroad && !quiet) {
                            message = ABROAD
                            return@launch
                        }
                        val name = withContext(worker) { places.nameFor(result.point) }
                        usePlace(Place(name ?: "Moja okolica", result.point, isMine = true), closeScreen = !quiet)
                    }
                }
                else -> if (!quiet) message = locationMessage(result)
            }
        }
    }

    private fun locationMessage(result: LocationResult): Message = when (result) {
        LocationResult.Denied -> Message(
            "Brak zgody na lokalizację",
            "Nic nie szkodzi. Wpisz miejscowość, w której szukasz mszy.",
            Action.ENTER_PLACE
        )
        LocationResult.Disabled -> Message(
            "Lokalizacja jest wyłączona",
            "Włącz lokalizację w ustawieniach telefonu albo wpisz miejscowość.",
            Action.LOCATION_SETTINGS
        )
        else -> Message(
            "Nie udało się ustalić położenia",
            "Wpisz miejscowość albo spróbuj ponownie bliżej okna.",
            Action.ENTER_PLACE
        )
    }

    fun choosePlace(chosen: Place) = usePlace(chosen, closeScreen = true)

    private fun usePlace(chosen: Place, closeScreen: Boolean) {
        place = chosen
        if (!chosen.isMine) {
            recentPlaces = (listOf(chosen) + recentPlaces.filter { it.label != chosen.label }).take(4)
            save(KEY_RECENT, JSONArray(recentPlaces.map { it.toJson() }).toString())
        }
        save(KEY_PLACE, chosen.toJson().toString())
        if (closeScreen && screen == Screen.Where) back()
        home = null
        refresh()
    }

    fun onPlaceTyped(text: String) {
        addressSearch = AddressSearch.IDLE
        foundAddresses = emptyList()
        suggestionJob?.cancel()
        suggestionJob = scope.launch { suggestions = withContext(worker) { places.search(text) } }
    }

    /** Dokładna nazwa miejscowości działa bez internetu; adresu szukamy przez telefon. */
    fun searchAddress(text: String) {
        val query = text.trim()
        if (query.length < 2) return
        scope.launch {
            val exact = withContext(worker) { places.search(query) }
                .filter { PlaceIndex.fold(it.label.substringBefore(" (")) == PlaceIndex.fold(query) }
            if (exact.size == 1) {
                choosePlace(exact.first())
                return@launch
            }
            addressSearch = AddressSearch.SEARCHING
            val found = runCatching { platform.findAddress(query) }
            foundAddresses = found.getOrDefault(emptyList())
            addressSearch = when {
                found.isFailure -> AddressSearch.FAILED
                foundAddresses.isEmpty() -> AddressSearch.EMPTY
                else -> AddressSearch.IDLE
            }
        }
    }

    private fun resetAddressSearch() {
        suggestions = emptyList()
        foundAddresses = emptyList()
        addressSearch = AddressSearch.IDLE
    }

    // ---------- Kiedy i jak ----------

    fun today(): LocalDate = clock().toLocalDate()

    fun chooseWhen(chosen: WhenChoice) {
        choice = chosen
        while (screen == Screen.When || screen is Screen.Hour) back()
        home = null
        refresh()
    }

    fun setTravel(travel: Travel) = updateProfile(profile.copy(travel = travel))

    fun setPace(pace: Pace) = updateProfile(profile.copy(pace = pace))

    private fun updateProfile(changed: TravelProfile) {
        profile = changed
        save(KEY_TRAVEL, changed.travel.name)
        save(KEY_PACE, changed.pace.name)
        refresh()
    }

    fun changeTextSize(size: TextSize) {
        textSize = size
        save(KEY_TEXT, size.name)
    }

    fun changeColors(chosen: Colors) {
        colors = chosen
        save(KEY_COLORS, chosen.name)
    }

    // ---------- Wyszukiwanie ----------

    fun refresh() {
        val data = index ?: return
        // Wybrany dzień minął, np. aplikacja została otwarta do rana
        (choice as? WhenChoice.Day)?.let { if (it.date < today()) choice = WhenChoice.Now }
        val origin = place?.point
        val request = Request(origin, choice, profile, clock(), favouriteIds)
        refreshJob?.cancel()
        refreshJob = scope.launch {
            val (newHome, newFavourites) = withContext(worker) { compute(data, request) }
            home = newHome
            favourites = newFavourites
            dataVersion++
            fetchVotes(data, origin)
        }
    }

    private class Request(
        val origin: GeoPoint?,
        val choice: WhenChoice,
        val profile: TravelProfile,
        val now: LocalDateTime,
        val favouriteIds: List<String>
    )

    private fun compute(data: ChurchIndex, r: Request): Pair<HomeData?, List<ChurchDetails>> {
        val home = r.origin?.let { search(data, it, r) }
        val favourites = r.favouriteIds.mapNotNull { id -> details(data, id, r.origin, r.profile, r.now, null) }
            .sortedBy { it.near.distanceKm }
        return home to favourites
    }

    private fun search(data: ChurchIndex, origin: GeoPoint, r: Request): HomeData {
        var radius = r.profile.radiusKm
        var near = nearby(data, origin, radius, r.profile)
        val first = near
        while (near.count { it.church.hasHours } < MIN_RESULTS && radius < MAX_RADIUS_KM) {
            radius *= 2
            near = nearby(data, origin, radius, r.profile)
        }
        val open = near.filter { it.church.hasHours }.take(MAX_CHURCHES)
        val choice = r.choice
        val day = (choice as? WhenChoice.Day)?.takeIf { it.fromHour == null }
        val from = when (choice) {
            is WhenChoice.Now -> r.now
            is WhenChoice.Day -> maxOf(r.now, choice.date.atTime(choice.fromHour ?: 0, 0))
        }
        return HomeData(
            now = r.now,
            choice = choice,
            profile = r.profile,
            plans = if (day == null) MassPlanner.upcoming(open, from) else emptyList(),
            wholeDay = if (day != null) MassPlanner.wholeDay(open, day.date, r.now) else emptyList(),
            missing = near.filter { !it.church.hasHours }.take(30),
            searchedFurther = near.size > first.size && first.count { it.church.hasHours } < MIN_RESULTS
        )
    }

    private fun nearby(data: ChurchIndex, origin: GeoPoint, radiusKm: Double, profile: TravelProfile) =
        data.near(origin, radiusKm, limit = 400).map { (church, km) -> near(church, km, profile) }

    private fun near(church: Church, km: Double, profile: TravelProfile) =
        NearChurch(VoteRules.apply(church, votes[church.id]), km, profile.minutes(km))

    /** Dane ekranu kościoła. [start] to msza wybrana na liście; bez niej bierzemy najbliższą. */
    fun details(churchId: String, start: LocalDateTime?): ChurchDetails? =
        index?.let { details(it, churchId, place?.point, profile, clock(), start) }

    private fun details(
        data: ChurchIndex, id: String, origin: GeoPoint?, profile: TravelProfile, now: LocalDateTime, start: LocalDateTime?
    ): ChurchDetails? {
        val church = data.byId(id) ?: return null
        val near = near(church, origin?.distanceKmTo(church.point) ?: 0.0, profile)
        val chosen = start?.takeIf { it > now }?.let { at ->
            near.church.massesOn(at.toLocalDate()).firstOrNull { it.time == at.toLocalTime() }
                ?.let { MassPlanner.plan(near, at, it, now) }
        }
        return ChurchDetails(
            near = near,
            plan = chosen ?: MassPlanner.firstReachable(near, now),
            schedule = Schedule.of(near.church, now.monthValue),
            isFavourite = id in favouriteIds
        )
    }

    // ---------- Moje kościoły ----------

    fun toggleFavourite(churchId: String) {
        favouriteIds = if (churchId in favouriteIds) favouriteIds - churchId else favouriteIds + churchId
        hasFavourites = favouriteIds.isNotEmpty()
        save(KEY_FAVOURITES, favouriteIds.joinToString(","))
        dataVersion++
        refresh()
    }

    // ---------- Telefon ----------

    fun navigate(church: Church, route: Route? = null) {
        val chosen = route ?: if (profile.travel == Travel.CAR) Route.CAR else Route.WALK
        if (!platform.navigate(church.point, chosen)) message = NO_APP
    }

    fun showMap() {
        place?.let { if (!platform.showMap(it.point)) message = NO_APP }
    }

    fun call(church: Church) {
        if (!platform.dial(church.phone)) message = NO_APP
    }

    fun openWebsite(url: String) {
        if (!platform.openWeb(url)) message = NO_APP
    }

    fun share(details: ChurchDetails) {
        val church = details.near.church
        val mass = details.plan?.let {
            "Msza: ${Texts.weekday(it.start.toLocalDate())}, ${Texts.date(it.start.toLocalDate())}, " +
                "godz. ${Texts.time(it.start.toLocalTime())}. "
        }.orEmpty()
        val address = if (church.address.isBlank()) "" else ", ${church.address}"
        if (!platform.share("$mass${church.name}$address")) message = NO_APP
    }

    fun report(church: Church) {
        if (!platform.email(Config.REPORT_EMAIL, "Błędne godziny: ${church.name}")) message = NO_APP
    }

    /** Budzik w telefonie działa na najbliższą dobę; dalsze msze trafiają do kalendarza. */
    fun askReminder(plan: Plan) {
        val now = clock()
        val alarmAt = plan.leaveAt.minusMinutes(PREPARATION_MINUTES)
        if (alarmAt <= now.plusMinutes(1)) {
            message = Message("Czas wychodzić", "Na budzik jest już za późno. Droga zajmie ${Texts.duration(plan.travelMinutes)}.")
        } else {
            reminder = Reminder(plan, alarmAt, byAlarm = alarmAt < now.plusHours(23))
        }
    }

    fun confirmReminder() {
        val r = reminder ?: return
        reminder = null
        val church = r.plan.church
        val hour = Texts.time(r.plan.start.toLocalTime())
        val done = if (r.byAlarm) {
            platform.setAlarm(r.alarmAt.toLocalTime(), "Msza o $hour, ${church.name}")
        } else {
            platform.addToCalendar(r.plan.start, "Msza, ${church.name}", church.address)
        }
        message = when {
            !done -> NO_APP
            r.byAlarm -> Message("Budzik ustawiony", "Zadzwoni o ${Texts.time(r.alarmAt.toLocalTime())}.")
            else -> null // kalendarz otwiera własny ekran z przyciskiem zapisu
        }
    }

    fun dismissReminder() {
        reminder = null
    }

    fun dismissMessage() {
        message = null
    }

    fun runMessageAction() {
        val action = message?.action
        message = null
        when (action) {
            Action.LOCATION_SETTINGS -> if (!platform.openLocationSettings()) message = NO_APP
            Action.ENTER_PLACE -> open(Screen.Where)
            null -> Unit
        }
    }

    // ---------- Aktualizacja danych ----------

    fun syncNow() {
        scope.launch { sync(force = true) }
    }

    private suspend fun sync(force: Boolean) {
        if (isSyncing) return
        isSyncing = true
        val result = withContext(worker) { repository.sync(force) }
        isSyncing = false
        if (result is SyncResult.Updated) useIndex(result.index)
        if (!force) return
        message = when (result) {
            is SyncResult.Updated -> Message("Gotowe", "Godziny mszy zostały zaktualizowane.")
            SyncResult.UpToDate -> Message("Wszystko aktualne", "Masz najnowsze godziny mszy.")
            SyncResult.Failed -> Message("Nie udało się pobrać danych", "Sprawdź internet i spróbuj ponownie. Zapisane godziny nadal działają.")
        }
    }

    // ---------- Głosowanie ----------

    fun hourRows(churchId: String): List<HourRow> {
        val church = index?.byId(churchId) ?: return emptyList()
        return VoteRules.rows(church, votes[churchId].orEmpty())
    }

    fun myVote(churchId: String, slot: MassSlot): Boolean? = myVotes[voteKey(churchId, slot)]

    fun vote(churchId: String, slot: MassSlot, exists: Boolean) {
        val client = voteClient ?: return
        if (isVoting) return
        isVoting = true
        scope.launch {
            val result = withContext(worker) {
                runCatching {
                    client.vote(churchId, slot, exists)
                    client.fetchTotals(listOf(churchId))
                }
            }
            isVoting = false
            result.onSuccess {
                myVotes = myVotes + (voteKey(churchId, slot) to exists)
                save(KEY_MY_VOTES, JSONObject(myVotes).toString())
                useVotes(it)
            }.onFailure {
                message = Message("Nie udało się wysłać", "Sprawdź internet i spróbuj ponownie.")
            }
        }
    }

    private fun voteKey(churchId: String, slot: MassSlot) = "$churchId ${slot.dayType.code} ${slot.time}"

    /** Pyta serwer tylko o kościoły z okolicy i ulubione, każdy najwyżej raz na 6 godzin. */
    private fun fetchVotes(data: ChurchIndex, origin: GeoPoint?) {
        val client = voteClient ?: return
        scope.launch {
            val now = clock()
            val ids = withContext(worker) {
                val near = origin?.let { o -> data.near(o, profile.radiusKm * 2, 150).map { it.first.id } }.orEmpty()
                (near + favouriteIds).distinct()
            }.filter { id -> votesFetchedAt[id]?.let { Duration.between(it, now).toHours() >= 6 } ?: true }
            if (ids.isEmpty()) return@launch
            votesFetchedAt = votesFetchedAt + ids.associateWith { now }
            withContext(worker) { runCatching { client.fetchTotals(ids) } }
                .onSuccess { useVotes(it) }
                // Po błędzie sieci spróbujemy znowu za 15 minut, a nie za 6 godzin
                .onFailure { votesFetchedAt = votesFetchedAt + ids.associateWith { now.minusHours(6).plusMinutes(15) } }
        }
    }

    private suspend fun useVotes(fresh: Map<String, ChurchVotes>) {
        if (fresh.all { (id, slots) -> votes[id].orEmpty() == slots }) return
        votes = votes + fresh
        withContext(worker) { voteCache.save(votes) }
        refresh()
    }

    // ---------- Pamięć ustawień ----------

    private fun save(key: String, value: String) = store.put(key, value)

    private fun restore() {
        place = store.get(KEY_PLACE)?.let { runCatching { placeOf(JSONObject(it)) }.getOrNull() }
        recentPlaces = store.get(KEY_RECENT)?.let {
            runCatching { JSONArray(it).let { a -> (0 until a.length()).map { i -> placeOf(a.getJSONObject(i)) } } }.getOrNull()
        }.orEmpty()
        profile = TravelProfile(
            travel = Travel.values().firstOrNull { it.name == store.get(KEY_TRAVEL) } ?: Travel.WALK,
            pace = Pace.values().firstOrNull { it.name == store.get(KEY_PACE) } ?: Pace.NORMAL
        )
        textSize = TextSize.values().firstOrNull { it.name == store.get(KEY_TEXT) } ?: TextSize.NORMAL
        colors = Colors.values().firstOrNull { it.name == store.get(KEY_COLORS) } ?: Colors.SYSTEM
        favouriteIds = store.get(KEY_FAVOURITES).orEmpty().split(",").filter { it.isNotBlank() }
        hasFavourites = favouriteIds.isNotEmpty()
        myVotes = store.get(KEY_MY_VOTES)?.let {
            runCatching { JSONObject(it).let { o -> o.keys().asSequence().associateWith { k -> o.getBoolean(k) } } }.getOrNull()
        }.orEmpty()
    }

    private fun Place.toJson(): JSONObject =
        JSONObject().put("label", label).put("lat", point.lat).put("lng", point.lng).put("mine", isMine)

    private fun placeOf(o: JSONObject) =
        Place(o.getString("label"), GeoPoint(o.getDouble("lat"), o.getDouble("lng")), o.optBoolean("mine"))

    companion object {
        const val PREPARATION_MINUTES = 15L
        private const val MIN_RESULTS = 3
        private const val MAX_RADIUS_KM = 40.0
        private const val MAX_CHURCHES = 150

        private const val KEY_PLACE = "place"
        private const val KEY_RECENT = "recent"
        private const val KEY_TRAVEL = "travel"
        private const val KEY_PACE = "pace"
        private const val KEY_TEXT = "text"
        private const val KEY_COLORS = "colors"
        private const val KEY_FAVOURITES = "favourites"
        private const val KEY_MY_VOTES = "myVotes"

        private val ABROAD = Message(
            "Jesteś poza Polską",
            "Aplikacja zna tylko polskie kościoły. Wpisz miejscowość, w której szukasz mszy.",
            Action.ENTER_PLACE
        )
        private val NO_APP = Message("Nie udało się otworzyć", "W tym telefonie brakuje potrzebnej aplikacji.")
    }
}
