package com.example.mszabliskov2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.mszabliskov2.Texts.capitalized
import java.time.LocalTime

// ---------- Gdzie ----------

@Composable
fun WhereScreen(model: AppModel) {
    var text by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    fun search() {
        focus.clearFocus()
        model.searchAddress(text)
    }
    BackScreen("Gdzie szukać mszy?", model::back) {
        item {
            if (model.isLocating) Waiting("Szukam, gdzie jesteś")
            else BigButton("Tam, gdzie teraz jestem", model::useMyLocation, icon = AppIcons.Pin)
        }
        item {
            InfoCard {
                Heading("Albo wpisz miejsce")
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        model.onPlaceTyped(it)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                    textStyle = fonts.button,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    label = { Label("Miejscowość lub adres", style = fonts.small, color = palette.textSoft) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { search() })
                )
                BigButton("Szukaj", ::search, icon = AppIcons.Search, filled = false)
            }
        }
        when (model.addressSearch) {
            AddressSearch.SEARCHING -> item { Waiting("Szukam adresu") }
            AddressSearch.EMPTY -> item { Label("Nie znaleziono takiego miejsca. Sprawdź pisownię albo wpisz samą miejscowość.") }
            AddressSearch.FAILED -> item { Label("Adresu nie można sprawdzić bez internetu. Wpisz samą miejscowość.") }
            AddressSearch.IDLE -> Unit
        }
        val found = model.foundAddresses.ifEmpty { model.suggestions }
        items(found) { place -> LinkCard(place.label, { model.choosePlace(place) }, icon = AppIcons.Pin) }
        if (text.isBlank() && model.recentPlaces.isNotEmpty()) {
            item { Heading("Ostatnio szukane", Modifier.padding(start = 4.dp, top = 8.dp)) }
            items(model.recentPlaces) { place -> LinkCard(place.label, { model.choosePlace(place) }, icon = AppIcons.Clock) }
        }
    }
}

// ---------- Zakładki "Moje" i "Opcje" ----------

@Composable
private fun TabScreen(title: String, content: LazyListScope.() -> Unit) =
    Column(Modifier.fillMaxSize().background(palette.background)) {
        Heading(
            title,
            Modifier
                .fillMaxWidth()
                .background(palette.frame)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(horizontal = 16.dp, vertical = 18.dp),
            fonts.title,
            palette.onFrame
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }

@Composable
fun FavouritesScreen(model: AppModel) = TabScreen("Moje kościoły") {
    if (!model.hasFavourites) {
        item {
            InfoCard {
                Heading("Tu będą Twoje kościoły", style = fonts.title)
                Label("Otwórz kościół z listy mszy i naciśnij „Dodaj do moich kościołów”. Następnym razem od razu zobaczysz jego godziny.")
                BigButton("Pokaż msze", { model.openTab(Screen.Home) }, icon = AppIcons.Church)
            }
        }
    }
    items(model.favourites, key = { it.near.church.id }) { details ->
        val church = details.near.church
        val plan = details.plan
        LinkCard(
            title = church.name,
            subtitle = if (plan == null) "Nie znamy jeszcze godzin mszy" else {
                val day = Texts.day(plan.start.toLocalDate(), model.today()).capitalized()
                "Najbliższa msza: ${day.lowercase()} o ${Texts.time(plan.start.toLocalTime())}"
            },
            icon = AppIcons.Star,
            onClick = { model.open(Screen.Details(church.id)) }
        )
    }
}

@Composable
fun SettingsScreen(model: AppModel) = TabScreen("Opcje") {
    item { Heading("Wielkość liter", Modifier.padding(start = 4.dp)) }
    items(TextSize.values().toList(), key = { it }) { size ->
        ChoiceCard(size.label, model.textSize == size, { model.changeTextSize(size) })
    }
    item { Heading("Jak szybko chodzisz?", Modifier.padding(start = 4.dp, top = 10.dp)) }
    items(Pace.values().toList(), key = { it }) { pace ->
        ChoiceCard(
            pace.label, model.profile.pace == pace, { model.setPace(pace) },
            subtitle = "1 km w około ${(60 / pace.kmh).toInt()} minut"
        )
    }
    item { Heading("Kolory", Modifier.padding(start = 4.dp, top = 10.dp)) }
    items(Colors.values().toList(), key = { it }) { colors ->
        ChoiceCard(colors.label, model.colors == colors, { model.changeColors(colors) })
    }
    item { Heading("Godziny mszy", Modifier.padding(start = 4.dp, top = 10.dp)) }
    item {
        InfoCard {
            model.updatedOn?.let { Label("Dane z dnia ${Texts.fullDate(it)}.") }
            Label("Aplikacja sama sprawdza nowe godziny co piątek.", color = palette.textSoft)
            if (model.isSyncing) Waiting("Sprawdzam")
            else BigButton("Sprawdź teraz", model::syncNow, filled = false)
        }
    }
    item {
        InfoCard {
            Heading("O aplikacji")
            Label(
                "Godziny mogą się zmieniać, zwłaszcza w święta i wakacje. W razie wątpliwości zadzwoń do parafii.",
                color = palette.textSoft
            )
            Label(
                "Dane kościołów: © autorzy OpenStreetMap, licencja ODbL. Miejscowości: GeoNames, CC BY 4.0.",
                style = fonts.small, color = palette.textSoft
            )
            BigButton(
                "Licencja OpenStreetMap", { model.openWebsite("https://www.openstreetmap.org/copyright") }, filled = false
            )
        }
    }
}

// ---------- Kościół ----------

@Composable
fun DetailsScreen(model: AppModel, screen: Screen.Details) {
    val details = remember(screen, model.dataVersion) { model.details(screen.churchId, screen.start) }
    if (details == null) {
        BackScreen("Kościół", model::back) { item { Label("Tego kościoła nie ma już w danych.") } }
        return
    }
    val church = details.near.church
    val plan = details.plan
    val travel = model.profile.travel
    val today = model.today()

    BackScreen(church.name, model::back) {
        if (church.address.isNotBlank() || model.place != null || church.wheelchair != null) item {
            InfoCard {
                if (church.address.isNotBlank()) IconLine(AppIcons.Pin, church.address)
                if (model.place != null) TravelLine(details.near.travelMinutes, details.near.distanceKm, travel)
                church.wheelchair?.let { IconLine(AppIcons.Wheelchair, it.label) }
            }
        }
        item {
            InfoCard {
                if (plan == null) {
                    Heading("Nie znamy jeszcze godzin mszy", style = fonts.title)
                    if (church.phone.isNotBlank()) Label("Zadzwoń do parafii i zapytaj.")
                } else {
                    val date = plan.start.toLocalDate()
                    Heading(if (screen.start != null && screen.start == plan.start) "Wybrana msza" else "Najbliższa msza")
                    Label(
                        "${Texts.time(plan.start.toLocalTime())}, ${Texts.day(date, today)}",
                        style = fonts.title, color = palette.primary
                    )
                    if (model.place != null) LeaveStrip(plan, travel, isNow = date == today)
                    MassNotes(church, date, plan.mass, today)
                }
                BigButton(
                    "Prowadź mnie", { model.navigate(church) },
                    icon = if (travel == Travel.CAR) AppIcons.Car else AppIcons.Walk
                )
                if (plan != null) BigButton("Przypomnij mi", { model.askReminder(plan) }, icon = AppIcons.Bell, filled = false)
                if (church.phone.isNotBlank()) {
                    BigButton("Zadzwoń do parafii", { model.call(church) }, icon = AppIcons.Phone, filled = false)
                }
                BigButton("Dojazd autobusem lub tramwajem", { model.navigate(church, Route.TRANSIT) }, icon = AppIcons.Bus, filled = false)
            }
        }
        item {
            BigButton(
                if (details.isFavourite) "Jest w moich kościołach" else "Dodaj do moich kościołów",
                { model.toggleFavourite(church.id) },
                icon = if (details.isFavourite) AppIcons.Star else AppIcons.StarEmpty,
                filled = false
            )
        }
        if (details.schedule.isNotEmpty()) {
            item { Heading("Godziny mszy", Modifier.padding(start = 4.dp, top = 8.dp), fonts.title) }
            items(details.schedule) { group -> ScheduleCard(group) }
            item {
                Label(
                    church.verifiedOn?.takeIf { !church.isStale(today) }?.let { "Godziny sprawdzone ${Texts.fullDate(it)}." }
                        ?: "Te godziny nie były ostatnio potwierdzone. Najlepiej sprawdź w parafii.",
                    Modifier.padding(horizontal = 4.dp), color = palette.textSoft
                )
            }
        }
        if (model.votingEnabled) item {
            LinkCard("Popraw albo dodaj godziny", { model.open(Screen.Hours(church.id)) }, icon = AppIcons.Edit)
        }
        if (model.reportingEnabled) item { LinkCard("Zgłoś błąd", { model.report(church) }, icon = AppIcons.Edit) }
        if (church.website.isNotBlank()) item {
            LinkCard("Strona parafii", { model.openWebsite(church.website) }, icon = AppIcons.Globe)
        }
        item { LinkCard("Wyślij rodzinie lub znajomym", { model.share(details) }, icon = AppIcons.Share) }
    }
}

@Composable
private fun ScheduleCard(group: ScheduleGroup) = InfoCard {
    Heading(group.title)
    Wrap { group.masses.map { it.time }.distinct().forEach { HourChip(Texts.time(it)) } }
    group.masses.forEach { mass ->
        val notes = listOf(mass.note, Schedule.monthsNote(mass)).filter { it.isNotBlank() }
        if (notes.isNotEmpty()) {
            Label(
                "${Texts.time(mass.time)}: ${notes.joinToString(", ") { it.replaceFirstChar { c -> c.lowercase() } }}",
                style = fonts.small, color = palette.textSoft
            )
        }
    }
}

@Composable
fun MissingScreen(model: AppModel) = BackScreen("Kościoły bez podanych godzin", model::back) {
    item {
        Label(
            if (model.votingEnabled) "Znasz godziny mszy? Wybierz kościół i dodaj je. Pomożesz innym."
            else "Tych godzin jeszcze nie znamy. Możesz zobaczyć, jak dojść i gdzie zadzwonić.",
            Modifier.padding(horizontal = 4.dp)
        )
    }
    items(model.home?.missing.orEmpty(), key = { it.church.id }) { near ->
        LinkCard(
            near.church.name, { model.open(Screen.Details(near.church.id)) },
            subtitle = Texts.travel(near.travelMinutes, model.profile.travel).capitalized(), icon = AppIcons.Church
        )
    }
}

@Composable
fun BroadcastsScreen(model: AppModel) = BackScreen("Msza w telewizji i radiu", model::back) {
    item { Heading("W każdą niedzielę", Modifier.padding(start = 4.dp)) }
    items(model.broadcasts) { broadcast ->
        val time: @Composable () -> Unit = {
            Label(Texts.time(broadcast.time), Modifier.widthIn(min = 92.dp), fonts.time, palette.primary)
        }
        val narrow = room < 260f
        InfoCard {
            if (narrow) time()
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!narrow) time()
                Column(Modifier.weight(1f)) {
                    Label(broadcast.station, style = fonts.button)
                    if (broadcast.place.isNotBlank()) Label(broadcast.place, style = fonts.small, color = palette.textSoft)
                }
            }
        }
    }
    item {
        Label("W święta godziny mogą być inne. Sprawdź program telewizyjny.", Modifier.padding(horizontal = 4.dp), color = palette.textSoft)
    }
}

// ---------- Poprawianie godzin przez użytkowników ----------

@Composable
fun HoursScreen(model: AppModel, churchId: String) {
    val rows = remember(churchId, model.dataVersion) { model.hourRows(churchId) }
    BackScreen("Czy te godziny się zgadzają?", model::back) {
        item {
            Label(
                "Naciśnij „Jest” albo „Nie ma”. Wygrywa godzina, którą potwierdzi najwięcej osób.",
                Modifier.padding(horizontal = 4.dp)
            )
        }
        if (model.isVoting) item { Waiting("Zapisuję") }
        DayType.values().forEach { type ->
            item { Heading(type.label, Modifier.padding(start = 4.dp, top = 10.dp), fonts.title) }
            items(rows.filter { it.slot.dayType == type }, key = { "${it.slot.dayType} ${it.slot.time}" }) { row ->
                VoteCard(row, model.myVote(churchId, row.slot)) { exists -> model.vote(churchId, row.slot, exists) }
            }
            item {
                BigButton(
                    "Dodaj brakującą godzinę", { model.open(Screen.AddHour(churchId, type)) },
                    icon = AppIcons.Plus, filled = false
                )
            }
        }
    }
}

@Composable
private fun VoteCard(row: HourRow, mine: Boolean?, onVote: (Boolean) -> Unit) = InfoCard {
    Column {
        Label(
            Texts.time(row.slot.time) + if (row.visible) "" else " (ukryta)",
            style = fonts.time, color = if (row.visible) palette.primary else palette.textSoft
        )
        val noVotes = row.total.yes + row.total.no == 0
        Label(
            if (noVotes) "Nikt jeszcze nie głosował" else "Jest: ${row.total.yes}, nie ma: ${row.total.no}",
            style = fonts.small, color = palette.textSoft
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Tile(if (mine == true) "✓ Jest" else "Jest", mine == true, { onVote(true) }, Modifier.weight(1f))
        Tile(if (mine == false) "✓ Nie ma" else "Nie ma", mine == false, { onVote(false) }, Modifier.weight(1f))
    }
}

@Composable
fun AddHourScreen(model: AppModel, screen: Screen.AddHour) {
    var hour by remember { mutableStateOf<Int?>(null) }
    var minute by remember { mutableStateOf(0) }
    val columns = if (room < 230f) 3 else 4
    BackScreen("O której jest msza?", model::back) {
        item { Label("${screen.dayType.label}. Wybierz godzinę.", Modifier.padding(horizontal = 4.dp)) }
        item {
            TileGrid((5..22).toList(), columns) { h, modifier -> Tile("$h", hour == h, { hour = h }, modifier) }
        }
        item { Heading("Minuty", Modifier.padding(start = 4.dp, top = 8.dp)) }
        item {
            TileGrid((0..55 step 5).toList(), columns) { m, modifier ->
                Tile(if (m < 10) "0$m" else "$m", minute == m, { minute = m }, modifier)
            }
        }
        hour?.let { h ->
            val time = LocalTime.of(h, minute)
            item {
                BigButton("Dodaj godzinę ${Texts.time(time)}", {
                    model.vote(screen.churchId, MassSlot(screen.dayType, time), exists = true)
                    model.back()
                }, icon = AppIcons.Check)
            }
        }
    }
}
