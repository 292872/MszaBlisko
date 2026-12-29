# MszaBlisko

Aplikacja na Androida, która pokazuje najbliższą mszę na daną godzinę i dane miejsce i podpowiada, o której wyjść z domu. Kotlin, Jetpack Compose, bez zewnętrznych bibliotek poza AndroidX.

- 19 tys. kościołów z całej Polski, dane odświeżane co piątek
- szukanie po lokalizacji, miejscowości albo adresie, pieszo lub samochodem
- duże litery, tryb ciemny, ulubione kościoły, budzik i kalendarz
- poprawianie godzin przez użytkowników: wygrywa godzina z największą liczbą zgodnych głosów

## Uruchomienie

1. Zainstaluj [Android Studio](https://developer.android.com/studio).
2. Wybierz **Open** i wskaż ten folder. Pierwsze otwarcie trwa kilka minut, bo pobierają się biblioteki.
3. Wybierz telefon albo emulator (**Device Manager**) i naciśnij zielony trójkąt **Run**.

Testy: prawy przycisk na folderze `app/src/test/java` i **Run Tests**, albo w terminalu `gradlew testDebugUnitTest`.

Gotowy plik APK powstaje po każdej zmianie: zakładka **Actions**, ostatnie zadanie **Aplikacja**, sekcja **Artifacts**.

## Budowa

| Plik | Odpowiada za |
|---|---|
| `Domain.kt` | kościoły, msze, kalendarz świąt, droga, wyszukiwanie |
| `Votes.kt` | zasady głosowania i połączenie z serwerem głosów |
| `ChurchRepository.kt` | wczytywanie danych i piątkowa aktualizacja |
| `Places.kt` | spis miejscowości bez internetu |
| `Texts.kt` | polskie teksty z odmianą |
| `AppModel.kt` | stan aplikacji i wszystkie działania użytkownika |
| `AndroidPlatform.kt`, `MainActivity.kt` | połączenie z telefonem |
| `Theme.kt`, `Components.kt`, `HomeScreens.kt`, `OtherScreens.kt` | wygląd |

```mermaid
classDiagram
    direction LR
    class AppModel {
        -store: Store
        -platform: Platform
        +home: HomeData
        +refresh()
        +vote()
    }
    class Store {
        <<interface>>
        +get(key) String
        +put(key, value)
    }
    class Platform {
        <<interface>>
        +locate(onResult)
        +navigate(target, route) Boolean
        +setAlarm(at, label) Boolean
    }
    class Screen {
        <<sealed>>
    }
    class Church {
        +masses: List~MassTime~
        +massesOn(date) List~MassTime~
    }
    Store <|.. PreferencesStore
    Store <|.. MemoryStore : testy
    Platform <|.. AndroidPlatform
    Platform <|.. FakePlatform : testy
    AppModel o-- Store
    AppModel o-- Platform
    AppModel o-- ChurchRepository
    AppModel o-- VoteClient
    AppModel --> MassPlanner
    AppModel --> VoteRules
    AppModel --> Screen
    ChurchRepository --> ChurchIndex
    ChurchIndex *-- Church
    Church *-- MassTime
    MassPlanner --> ChurchCalendar
    Screen <|-- Home
    Screen <|-- Details
    AndroidViewModel <|-- MszaViewModel
    ComponentActivity <|-- MainActivity
    MszaViewModel *-- AppModel
```

## Dane

W każdy piątek GitHub uruchamia `serwer/aktualizuj.py` (zadanie **Aktualizacja mszy**), pobiera kościoły z OpenStreetMap i zapisuje plik na gałęzi `dane`. Aplikacja pobiera go sama. Własne parafie można dopisać w `serwer/parafie_reczne.json`, a msze w telewizji i radiu w `serwer/transmisje.json`.

## Głosowanie (opcjonalne)

Bez serwera aplikacja działa, tylko nie ma przycisków do poprawiania godzin. Żeby je włączyć:

1. Załóż darmowy projekt w [Supabase](https://supabase.com), otwórz SQL Editor, wklej `serwer/supabase.sql` i uruchom.
2. W ustawieniach Authentication włącz **Anonymous sign-ins**.
3. Adres projektu i klucz **publishable** (nigdy **secret**) wpisz w `Config.kt`.

## Licencje danych

Kościoły: © autorzy OpenStreetMap, ODbL. Miejscowości: GeoNames, CC BY 4.0. Kształty ikon: Material Icons, Apache 2.0.
