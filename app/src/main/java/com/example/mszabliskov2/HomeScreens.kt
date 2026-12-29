package com.example.mszabliskov2

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.mszabliskov2.Texts.capitalized
import java.time.DayOfWeek
import java.time.LocalDate

/** Cała aplikacja: wybrany ekran, dolne zakładki i okienka z komunikatami. */
@Composable
fun MszaApp(model: AppModel) = MszaTheme(model.colors, model.textSize) {
    val screen = model.screen
    // Zapamiętuje przewinięcie listy po powrocie z ekranu kościoła
    val screens = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize().background(palette.background)) {
        Box(Modifier.weight(1f)) {
            screens.SaveableStateProvider(screen.toString()) { ScreenContent(model, screen) }
        }
        val isTab = screen == Screen.Home || screen == Screen.Favourites || screen == Screen.Settings
        if (isTab && model.place != null) BottomTabs(screen, model::openTab)
    }

    model.message?.let { message ->
        when (message.action) {
            null -> BigDialog(message.title, message.text, "Dobrze", model::dismissMessage, null, model::dismissMessage)
            Action.LOCATION_SETTINGS -> BigDialog(
                message.title, message.text, "Otwórz ustawienia", model::runMessageAction, "Zamknij", model::dismissMessage
            )
            Action.ENTER_PLACE -> BigDialog(
                message.title, message.text, "Wpisz miejscowość", model::runMessageAction, "Zamknij", model::dismissMessage
            )
        }
    }
    model.reminder?.let { reminder ->
        val start = reminder.plan.start
        val day = Texts.day(start.toLocalDate(), model.today()).capitalized()
        val hour = Texts.time(start.toLocalTime())
        BigDialog(
            title = if (reminder.byAlarm) "Ustawić budzik?" else "Zapisać w kalendarzu?",
            text = if (reminder.byAlarm) {
                "Msza: ${day.lowercase()} o $hour. Budzik zadzwoni o ${Texts.time(reminder.alarmAt.toLocalTime())}: " +
                    "${AppModel.PREPARATION_MINUTES} minut na przygotowanie i ${Texts.duration(reminder.plan.travelMinutes)} drogi."
            } else {
                "$day o $hour, ${reminder.plan.church.name}. Otworzy się kalendarz telefonu, w nim naciśnij Zapisz."
            },
            confirm = if (reminder.byAlarm) "Ustaw budzik" else "Otwórz kalendarz",
            onConfirm = model::confirmReminder,
            dismiss = "Nie teraz",
            onDismiss = model::dismissReminder
        )
    }
}

@Composable
private fun ScreenContent(model: AppModel, screen: Screen) = when (screen) {
    Screen.Home -> if (model.place == null) WelcomeScreen(model) else HomeScreen(model)
    Screen.Favourites -> FavouritesScreen(model)
    Screen.Settings -> SettingsScreen(model)
    Screen.Where -> WhereScreen(model)
    Screen.When -> WhenScreen(model)
    is Screen.Hour -> HourScreen(model, screen.date)
    Screen.Missing -> MissingScreen(model)
    Screen.Broadcasts -> BroadcastsScreen(model)
    is Screen.Details -> DetailsScreen(model, screen)
    is Screen.Hours -> HoursScreen(model, screen.churchId)
    is Screen.AddHour -> AddHourScreen(model, screen)
}

@Composable
private fun BottomTabs(current: Screen, onOpen: (Screen) -> Unit) = Row(
    Modifier
        .fillMaxWidth()
        .background(palette.frame)
        .windowInsetsPadding(WindowInsets.navigationBars)
        .padding(6.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    Tab("Msze", AppIcons.Church, current == Screen.Home, Modifier.weight(1f)) { onOpen(Screen.Home) }
    Tab("Moje", AppIcons.Star, current == Screen.Favourites, Modifier.weight(1f)) { onOpen(Screen.Favourites) }
    Tab("Opcje", AppIcons.Gear, current == Screen.Settings, Modifier.weight(1f)) { onOpen(Screen.Settings) }
}

@Composable
private fun Tab(text: String, icon: ImageVector, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) = Column(
    modifier = modifier
        .clip(RoundedCornerShape(14.dp))
        .background(if (isSelected) palette.picked else palette.frame)
        .clickable(role = Role.Tab, onClick = onClick)
        .semantics { selected = isSelected }
        .heightIn(min = 60.dp)
        .padding(vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
) {
    val color = if (isSelected) palette.onPicked else palette.onFrame
    Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(28.dp))
    Label(text, style = fonts.small, color = color, align = TextAlign.Center)
}

// ---------- Pierwsze uruchomienie ----------

@Composable
private fun WelcomeScreen(model: AppModel) = LazyColumn(
    modifier = Modifier
        .fillMaxSize()
        .background(palette.frame)
        .windowInsetsPadding(WindowInsets.safeDrawing),
    contentPadding = PaddingValues(20.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    item { Icon(AppIcons.Church, contentDescription = null, tint = palette.gold, modifier = Modifier.size(104.dp)) }
    item { Label("Znajdź mszę blisko siebie", style = fonts.title, color = palette.onFrame, align = TextAlign.Center) }
    item {
        Label(
            "Pokażemy najbliższe msze i powiemy, o której wyjść z domu.",
            color = palette.onFrame, align = TextAlign.Center
        )
    }
    item {
        InfoCard {
            if (model.isLocating) {
                Waiting("Szukam, gdzie jesteś")
            } else {
                BigButton("Użyj mojej lokalizacji", model::useMyLocation, icon = AppIcons.Pin)
                Label(
                    "Telefon zapyta o zgodę. Dokładne położenie zostaje w telefonie.",
                    style = fonts.small, color = palette.textSoft
                )
            }
            BigButton("Wpisz miejscowość", { model.open(Screen.Where) }, icon = AppIcons.Search, filled = false)
        }
    }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Label("Wielkość liter", color = palette.onFrame)
            TileGrid(TextSize.values().toList(), columns = 3) { size, modifier ->
                TextSizeTile(size, model.textSize == size, modifier) { model.changeTextSize(size) }
            }
        }
    }
}

/** Litera "A" w trzech wielkościach; dla czytnika ekranu ma pełną nazwę. */
@Composable
private fun TextSizeTile(size: TextSize, isSelected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (isSelected) palette.picked else palette.frame)
            .border(2.dp, if (isSelected) palette.picked else palette.onFrame.copy(alpha = 0.6f), shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics(mergeDescendants = true) {
                selected = isSelected
                contentDescription = "Litery: ${size.label.lowercase()}"
            }
            .height(68.dp),
        contentAlignment = Alignment.Center
    ) {
        val fixed = with(LocalDensity.current) { (24 * size.scale * size.scale).dp.toSp() }
        Label(
            "A", style = fonts.heading.copy(fontSize = fixed, lineHeight = fixed),
            color = if (isSelected) palette.onPicked else palette.onFrame
        )
    }
}

// ---------- Ekran główny ----------

private fun choiceText(choice: WhenChoice, today: LocalDate): String = when (choice) {
    is WhenChoice.Now -> "Teraz"
    is WhenChoice.Day -> {
        val day = when {
            choice.date == today -> "Dziś"
            choice.date == today.plusDays(1) -> "Jutro"
            choice.date < today.plusDays(7) -> Texts.weekday(choice.date).capitalized()
            else -> Texts.date(choice.date)
        }
        if (choice.fromHour == null) day else "$day, od ${choice.fromHour}:00"
    }
}

@Composable
private fun SearchHeader(model: AppModel) = Column(
    Modifier
        .fillMaxWidth()
        .background(palette.frame)
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp)
) {
    HeaderField("Gdzie", model.place?.label.orEmpty(), AppIcons.Pin, { model.open(Screen.Where) }, Modifier.fillMaxWidth())
    WhenButtons(model)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Triple("Pieszo", AppIcons.Walk, Travel.WALK), Triple("Autem", AppIcons.Car, Travel.CAR)).forEach { (text, icon, travel) ->
            HeaderButton(text, model.profile.travel == travel, Modifier.weight(1f), icon) { model.setTravel(travel) }
        }
    }
}

/** Najczęstsze wybory jednym dotknięciem; reszta dni i godzin jest pod trzecim przyciskiem. */
@Composable
private fun WhenButtons(model: AppModel) {
    val today = model.today()
    val sunday = WhenChoice.Day(nextSunday(today))
    val isOther = model.choice != WhenChoice.Now && model.choice != sunday
    TileGrid(listOf(WhenChoice.Now, sunday, null), columns = if (room < 285f) 2 else 3) { choice, modifier ->
        if (choice == null) {
            HeaderButton(if (isOther) choiceText(model.choice, today) else "Inny dzień", isOther, modifier) { model.open(Screen.When) }
        } else {
            HeaderButton(choiceText(choice, today), model.choice == choice, modifier) { model.chooseWhen(choice) }
        }
    }
}

/** Dzisiaj, jeśli jest niedziela. */
private fun nextSunday(today: LocalDate): LocalDate =
    today.plusDays((DayOfWeek.SUNDAY.value - today.dayOfWeek.value).toLong())

@Composable
private fun HeaderButton(
    text: String, isSelected: Boolean, modifier: Modifier, icon: ImageVector? = null, onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val color = if (isSelected) palette.onPicked else palette.onFrame
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (isSelected) palette.picked else palette.frame)
            .border(2.dp, if (isSelected) palette.picked else palette.onFrame.copy(alpha = 0.6f), shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { selected = isSelected }
            .heightIn(min = 56.dp)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        if (icon != null && (isSelected || room > 230f)) {
            Icon(if (isSelected) AppIcons.Check else icon, contentDescription = null, tint = color, modifier = Modifier.size(26.dp))
        }
        Label(text, style = fonts.button, color = color, align = TextAlign.Center)
    }
}

@Composable
private fun HomeScreen(model: AppModel) = Column(Modifier.fillMaxSize()) {
    // Pasek pod zegarem i baterią telefonu; reszta nagłówka przewija się z listą
    Spacer(
        Modifier
            .fillMaxWidth()
            .background(palette.frame)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
    )
    val data = model.home
    val list = rememberLazyListState()
    var shown by remember(model.place, model.choice) { mutableStateOf(FIRST_ROWS) }
    LaunchedEffect(model.place, model.choice) { if (data == null) list.scrollToItem(0) }

    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") { SearchHeader(model) }
        if (data == null) {
            item { Waiting("Szukam mszy") }
            return@LazyColumn
        }
        val hasResults = data.plans.isNotEmpty() || data.wholeDay.isNotEmpty()
        when {
            !hasResults -> card { NothingFound(model) }
            data.wholeDay.isNotEmpty() -> wholeDay(model, data, shown) { shown += MORE_ROWS }
            else -> byHour(model, data, shown) { shown += MORE_ROWS }
        }
        if (hasResults && data.searchedFurther) card {
            Label(
                "W pobliżu znamy godziny tylko kilku kościołów, dlatego pokazujemy też dalsze.",
                style = fonts.small, color = palette.textSoft
            )
        }
        if (data.plans.isEmpty()) feastCard(model, data)
        more(model, data)
    }
}

/** Element listy z bocznym marginesem; nagłówek jako jedyny zajmuje całą szerokość. */
private fun LazyListScope.card(key: Any? = null, content: @Composable () -> Unit) =
    item(key = key) { Box(Modifier.padding(horizontal = 14.dp)) { content() } }

private const val FIRST_ROWS = 5
private const val MORE_ROWS = 10

private fun LazyListScope.byHour(model: AppModel, data: HomeData, shown: Int, onMore: () -> Unit) {
    card(key = "first") { FirstMass(model, data, data.plans.first()) }
    feastCard(model, data)
    val next = data.plans.drop(1)
    if (next.isEmpty()) return
    card { Heading("Następne msze", Modifier.padding(start = 4.dp, top = 8.dp)) }
    next.take(shown).forEach { plan -> card(key = plan.church.id) { MassRow(plan, data) { model.openPlan(plan) } } }
    if (next.size > shown) card { BigButton("Pokaż więcej", onMore, filled = false) }
}

private fun AppModel.openPlan(plan: Plan) = open(Screen.Details(plan.church.id, plan.start))

@Composable
private fun FirstMass(model: AppModel, data: HomeData, plan: Plan) = InfoCard {
    val today = data.now.toLocalDate()
    val date = plan.start.toLocalDate()
    val isNow = data.choice is WhenChoice.Now
    val hour = (data.choice as? WhenChoice.Day)?.fromHour
    Heading(if (hour == null) "Najbliższa msza" else "Pierwsza msza od $hour:00")

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Label(Texts.time(plan.start.toLocalTime()), style = fonts.hero, color = palette.primary)
            Label(
                if (isNow && date == today) "Dziś, ${Texts.startsIn(plan.minutesUntil)}" else Texts.dayTitle(date, today),
                style = fonts.heading
            )
        }
        if (room > 310f) ClockFace(plan.start.toLocalTime(), Modifier.size(92.dp))
    }
    Column {
        Heading(plan.church.name, style = fonts.title)
        if (plan.church.address.isNotBlank()) Label(plan.church.address, color = palette.textSoft)
    }
    TravelLine(plan.travelMinutes, plan.distanceKm, data.profile.travel)
    LeaveStrip(plan, data.profile.travel, isNow)
    MassNotes(plan.church, plan.start.toLocalDate(), plan.mass, today)
    BigButton("Prowadź mnie", { model.navigate(plan.church) }, icon = if (data.profile.travel == Travel.CAR) AppIcons.Car else AppIcons.Walk)
    BigButton("Przypomnij mi", { model.askReminder(plan) }, icon = AppIcons.Bell, filled = false)
    BigButton(
        if (plan.church.phone.isBlank()) "Inne godziny" else "Telefon i inne godziny",
        { model.openPlan(plan) }, filled = false
    )
}

@Composable
fun TravelLine(minutes: Int, distanceKm: Double, travel: Travel) = IconLine(
    if (travel == Travel.CAR) AppIcons.Car else AppIcons.Walk,
    "${Texts.travel(minutes, travel).capitalized()} (${Texts.distance(distanceKm)})"
)

/** Najważniejsza wskazówka: konkretna godzina wyjścia zamiast "zapasu". */
@Composable
fun LeaveStrip(plan: Plan, travel: Travel, isNow: Boolean) {
    val verb = if (travel == Travel.CAR) "Wyjedź" else "Wyjdź"
    if (isNow && plan.isTight) Strip("$verb teraz, żeby zdążyć", isUrgent = true, icon = AppIcons.Clock)
    else Strip("$verb najpóźniej o ${Texts.time(plan.leaveAt.toLocalTime())}", isUrgent = false, icon = AppIcons.Check)
}

/** Dopiski do mszy: opis, źródło godziny i ostrzeżenia. */
@Composable
fun MassNotes(church: Church, date: LocalDate, mass: MassTime, today: LocalDate) {
    if (mass.note.isNotBlank()) Label(mass.note)
    if (mass.addedByUsers) {
        Label("Godzina podana przez użytkowników. Głosów: ${mass.userScore}.", style = fonts.small, color = palette.textSoft)
    }
    church.warningOn(date)?.let { Strip(it, isUrgent = true, icon = AppIcons.Clock) }
    if (church.isStale(today) && mass.userScore < VoteRules.CONFIRMED_SCORE) {
        Label(
            "Ta godzina nie była ostatnio potwierdzona. Najlepiej sprawdź w parafii.",
            style = fonts.small, color = palette.textSoft
        )
    }
}

@Composable
private fun MassRow(plan: Plan, data: HomeData, onClick: () -> Unit) {
    val today = data.now.toLocalDate()
    val date = plan.start.toLocalDate()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            if (room < 230f) {
                Label(Texts.time(plan.start.toLocalTime()), style = fonts.time, color = palette.primary)
                Label(Texts.day(date, today), style = fonts.button, color = palette.primary)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Label(Texts.time(plan.start.toLocalTime()), Modifier.alignByBaseline(), fonts.time, palette.primary)
                    Label(Texts.day(date, today), Modifier.weight(1f).alignByBaseline(), fonts.button, palette.primary)
                }
            }
            Label(plan.church.name, style = fonts.button)
            Label(Texts.travel(plan.travelMinutes, data.profile.travel).capitalized(), style = fonts.small, color = palette.textSoft)
        }
        Icon(AppIcons.Next, contentDescription = null, tint = palette.primary, modifier = Modifier.size(28.dp))
    }
}

private fun LazyListScope.wholeDay(model: AppModel, data: HomeData, shown: Int, onMore: () -> Unit) {
    val date = (data.choice as WhenChoice.Day).date
    card {
        Column(Modifier.padding(horizontal = 4.dp)) {
            Heading(Texts.dayTitle(date, data.now.toLocalDate()), style = fonts.title)
            Label(ChurchCalendar.nameOf(date) ?: "Wszystkie msze, od najbliższego kościoła", color = palette.textSoft)
        }
    }
    ChurchCalendar.warningFor(date)?.let { card { Strip(it, isUrgent = true, icon = AppIcons.Clock) } }
    data.wholeDay.take(shown).forEach { day -> card(key = day.near.church.id) {
        InfoCard(
            Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) {
                model.open(Screen.Details(day.near.church.id, date.atTime(day.masses.first().time)))
            }
        ) {
            Column {
                Label(day.near.church.name, style = fonts.heading)
                Label(Texts.travel(day.near.travelMinutes, data.profile.travel).capitalized(), style = fonts.small, color = palette.textSoft)
            }
            Wrap { day.masses.map { it.time }.distinct().forEach { HourChip(Texts.time(it)) } }
        }
    } }
    if (data.wholeDay.size > shown) card { BigButton("Pokaż więcej", onMore, filled = false) }
}

@Composable
private fun NothingFound(model: AppModel) = InfoCard {
    Heading("Nie znamy jeszcze godzin mszy w tej okolicy", style = fonts.title)
    Label("Spróbuj innego miejsca albo innego dnia. Kościoły w pobliżu zobaczysz też na mapie.")
    BigButton("Zmień miejsce", { model.open(Screen.Where) }, icon = AppIcons.Pin)
    BigButton("Zmień dzień", { model.open(Screen.When) }, icon = AppIcons.Clock, filled = false)
}

private fun LazyListScope.feastCard(model: AppModel, data: HomeData) {
    val feast = ChurchCalendar.nextObligatory(data.now.toLocalDate()) ?: return
    val isShown = (data.choice as? WhenChoice.Day)?.date == feast
    if (isShown) return
    card(key = "feast") {
        LinkCard(
            title = "${Texts.day(feast, data.now.toLocalDate()).capitalized()}, ${Texts.date(feast)}: ${ChurchCalendar.nameOf(feast)}",
            subtitle = "Święto nakazane, msza obowiązuje jak w niedzielę. Zobacz godziny.",
            icon = AppIcons.Star,
            onClick = { model.chooseWhen(WhenChoice.Day(feast)) }
        )
    }
}

private fun LazyListScope.more(model: AppModel, data: HomeData) {
    card { Heading("Więcej", Modifier.padding(start = 4.dp, top = 8.dp)) }
    card { LinkCard("Kościoły na mapie", model::showMap, icon = AppIcons.Map) }
    if (model.broadcasts.isNotEmpty()) card {
        LinkCard("Msza w telewizji i radiu", { model.open(Screen.Broadcasts) }, icon = AppIcons.Tv)
    }
    if (data.missing.isNotEmpty()) card {
        LinkCard(
            "Kościoły bez podanych godzin", { model.open(Screen.Missing) },
            subtitle = "W tej okolicy: ${data.missing.size}", icon = AppIcons.Church
        )
    }
}

// ---------- Gdzie i kiedy ----------

@Composable
private fun WhenScreen(model: AppModel) {
    val today = model.today()
    var showAll by remember { mutableStateOf(false) }
    val quick = listOf(today, today.plusDays(1), nextSunday(today)).distinct().sorted()
    val chosen = (model.choice as? WhenChoice.Day)?.date
    val all = (0L..14L).map { today.plusDays(it) }

    BackScreen("Kiedy chcesz iść?", model::back) {
        item {
            ChoiceCard(
                "Teraz", chosen == null, { model.chooseWhen(WhenChoice.Now) },
                subtitle = "Najbliższa msza, na którą zdążysz"
            )
        }
        items(if (showAll) all else quick, key = { it.toString() }) { date ->
            ChoiceCard(
                Texts.dayTitle(date, today), chosen == date, { model.open(Screen.Hour(date)) },
                subtitle = ChurchCalendar.nameOf(date)
            )
        }
        if (!showAll) item { BigButton("Inny dzień", { showAll = true }, filled = false) }
    }
}

@Composable
private fun HourScreen(model: AppModel, date: LocalDate) {
    val today = model.today()
    val firstHour = if (date == today) (model.home?.now?.hour ?: 0) + 1 else 6
    val hours = (maxOf(6, firstHour)..21).toList()
    val current = model.choice as? WhenChoice.Day
    BackScreen(Texts.dayTitle(date, today), model::back) {
        item { BigButton("Pokaż wszystkie msze", { model.chooseWhen(WhenChoice.Day(date)) }) }
        if (hours.isNotEmpty()) {
            item { Heading("Albo wybierz, od której godziny", Modifier.padding(start = 4.dp, top = 10.dp)) }
            item {
                TileGrid(hours, columns = if (room < 230f) 2 else 3) { hour, modifier ->
                    Tile(
                        "$hour:00", current?.date == date && current.fromHour == hour,
                        { model.chooseWhen(WhenChoice.Day(date, hour)) }, modifier
                    )
                }
            }
        }
    }
}
