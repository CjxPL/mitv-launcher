# ParkTube

**Polski** | [English](README.en.md)

ParkTube pokazuje YouTube i inne serwisy wideo na ekranie Android Auto, gdy samochód stoi. Obraz zajmuje cały ekran, tak jak Mapy Google. W czasie jazdy obraz jest zasłonięty, a wideo zatrzymane.

Aplikacja jest nieoficjalna i nie ma jej w Sklepie Google Play. Instalujesz ją na własną odpowiedzialność.

## Czego potrzebujesz

- Telefon z Androidem 11 lub nowszym (wymagane debugowanie bezprzewodowe).
- Samochód z Android Auto (przewodowym lub bezprzewodowym).
- Sieć Wi-Fi na czas jednorazowej konfiguracji (wystarczy domowa).
- Około 10 minut.

## Pobieranie

Najnowsza wersja: **[ParkTube.apk](https://github.com/CjxPL/mitv-launcher/releases/download/parktube-latest/ParkTube.apk)**

Strona wydania: <https://github.com/CjxPL/mitv-launcher/releases/tag/parktube-latest>

## Instalacja

### 1. Zainstaluj plik APK

1. Otwórz link do `ParkTube.apk` na telefonie i pobierz plik.
2. Otwórz pobrany plik. Jeśli telefon zapyta, zezwól przeglądarce (lub menedżerowi plików) na instalowanie nieznanych aplikacji.
3. Stuknij „Zainstaluj”.

### 2. Nadaj zgody

Otwórz ParkTube na telefonie i stuknij **„Nadaj zgody (lokalizacja i prędkość auta)”**. Lokalizacja jest potrzebna do blokady wideo w czasie jazdy.

Opcjonalnie: **„Tło podczas jazdy: tapeta telefonu”** pokazuje Twoją tapetę zamiast wideo, gdy jedziesz. Wymaga dostępu do plików.

### 3. Przejdź kreator konfiguracji (raz)

Android Auto pokazuje tylko aplikacje zainstalowane ze Sklepu Play. Kreator instaluje ParkTube ponownie, tym razem z oznaczeniem Sklepu Play. Robi to przez debugowanie bezprzewodowe, bez komputera i dodatkowych aplikacji.

1. Włącz opcje programisty: **Ustawienia → O telefonie → stuknij 10 razy w „Numer kompilacji”** (na telefonach Xiaomi: „Wersja systemu”).
2. W ParkTube stuknij **„Konfiguracja / instalacja”**. Zezwól na powiadomienia, bo w nich wpiszesz kod. Potem stuknij **„Rozpocznij parowanie”**. Otworzą się ustawienia debugowania bezprzewodowego. Włącz je.
3. Stuknij **„Sparuj urządzenie przy pomocy kodu”**. Pojawi się 6-cyfrowy kod.
4. **Nie zamykaj okna z kodem.** Ściągnij belkę powiadomień i wpisz kod w powiadomieniu ParkTube.
5. Gdy powiadomienie pokaże „Połączono”, wróć do ParkTube i stuknij **„Zainstaluj ParkTube z oznaczeniem Google Play”**. Potwierdź instalację na telefonie.
6. Po komunikacie „Gotowe” możesz wyłączyć debugowanie bezprzewodowe.

### 4. Włącz ParkTube w Android Auto

1. Otwórz ustawienia Android Auto na telefonie (Ustawienia → Połączone urządzenia → Android Auto, albo wyszukaj „Android Auto”).
2. Stuknij **„Dostosuj program uruchamiający”** i zaznacz **ParkTube**.

### 5. Uruchom w aucie

1. Podłącz telefon do auta i otwórz ParkTube na ekranie Android Auto.
2. Po zatrzymaniu auta (co najmniej 3 sekundy) panel podróży zostaje na ekranie. Wideo włączasz przyciskiem „Wideo” w prawym górnym rogu panelu, a po ruszeniu panel wraca sam. Gdy panel podróży jest wyłączony w aplikacji na telefonie, wideo pojawia się samo po 3 sekundach postoju.

## Korzystanie

- **Logowanie:** zaloguj się do serwisu w aplikacji na telefonie, potem w aucie stuknij „Odśwież”. Lista serwisów na telefonie pokazuje ich ikony i status: „Zalogowano”. YouTube i Netflix aplikacja sprawdza sama. W pozostałych serwisach przy wyjściu z okna logowania pyta, czy jesteś zalogowany, i zapamiętuje odpowiedź. W aucie zalogowane serwisy są na początku listy.
- **Serwisy:** przycisk z domkiem otwiera listę serwisów (YouTube, Netflix, Prime Video, Disney+, HBO Max, Canal+, SkyShowtime, Player, TVP VOD, CDA). Nie każdy serwis zadziała, bo część wymaga własnej aplikacji.
- **Sterowanie:** przycisk z logo ParkTube albo stuknięcie w obraz otwiera pasek menu ParkTube na górze ekranu: Wstecz, Serwisy, Szukaj, Odśwież, Panel lub Wideo, Tryb i Dane z auta. Pasek chowa się po 5 sekundach. Gdy pasek jest otwarty, stuknięcie w obraz klika w stronę. Przewijanie działa po włączeniu trybu przesuwania (przycisk Android Auto).
- **Dźwięk w czasie jazdy:** w aplikacji na telefonie możesz zostawić dźwięk po ruszeniu. Obraz i tak zostanie zasłonięty.

## Własne serwisy

Na liście serwisów w telefonie stuknij „+ Dodaj serwis”, wpisz adres strony (np. pluto.tv) i nazwę. Serwis pojawi się w siatce w aucie. Stuknięcie w swój serwis na liście pozwala go zalogować, zmienić nazwę, przenieść na początek siatki albo usunąć. Działają tylko serwisy, które pozwalają oglądać na swojej stronie internetowej, a nie wyłącznie w aplikacji.

## Aktualizacja

Od wersji 0.14.0 nowa wersja pokazuje się na ekranie głównym aplikacji. Stuknij „Aktualizuj”: ParkTube sam pobierze plik, włączy debugowanie bezprzewodowe, połączy się bez kodu, zainstaluje się z oznaczeniem Google Play i wyłączy debugowanie. Potwierdzasz tylko systemowe okno instalacji. Telefon musi być w Wi-Fi.

Warunek: ParkTube musi być raz sparowany przez kreator „Konfiguracja / instalacja”. Przy tej instalacji nadaje sobie uprawnienie do włączania debugowania. Na telefonach Xiaomi wymaga to przełącznika „Debugowanie USB (ustawienia zabezpieczeń)” w opcjach programisty; bez niego aktualizacja też zadziała, ale debugowanie bezprzewodowe włączasz ręcznie.

## Panel podróży w czasie jazdy

Po ruszeniu zamiast wideo pojawia się panel podróży. Cały ekran zmienia kolory razem z trybem (Eco turkusowy, Normal granatowy, Sport czerwony), a droga w tle porusza się z prędkością auta. Trzy główne panele są lekko przezroczyste: środkowy jest wysunięty do przodu, boczne odchylone na zewnątrz.

- **Pogoda na górze:** temperatura, opis, wiatr, ostrzeżenie (np. możliwa gołoledź) i zapowiedź opadów na najbliższe 2 godziny.

- **G-metr:** kropka pokazuje przeciążenie przy hamowaniu (w górę), przyspieszaniu (w dół) i w zakrętach. Kolor: zielony płynnie, pomarańczowy wyraźnie, czerwony ostro.
- **Płynność jazdy (0–100):** im mniej gwałtownych hamowań, przyspieszeń i ostrych zakrętów, tym wyższy wynik. Pojawia się po 30 sekundach jazdy.
- **Trasa:** czas, dystans i średnia prędkość w ruchu.
- **Horyzont wysokości:** przyrząd jak sztuczny horyzont w samolocie, tylko linia to poziom morza. Im wyżej jedziesz, tym niżej pod symbolem auta jest „morze”; w depresji symbol schodzi pod wodę. Symbol pochyla się z drogą, a pod przyrządem widać wysokość (n.p.m. lub p.p.m.), nachylenie („pod górę 4%”) i kierunek jazdy. Wysokość i nachylenie pochodzą z GPS, więc są orientacyjne (błąd zwykle kilka–kilkanaście metrów).

**Okno mapy:** po prawej stronie panelu jest mapa okolicy (OpenStreetMap) obrócona w kierunku jazdy, z Twoją pozycją i okręgiem 250 m. Nie pokazuje trasy ani korków. W aplikacji na telefonie możesz zamienić ją z powrotem na horyzont wysokości.

**Podgląd bez auta:** na ekranie głównym aplikacji stuknij „Podgląd panelu podróży (bez auta)”. Panel otworzy się poziomo na telefonie z udawaną jazdą (ruszenie, zakręt, hamowanie, postój). Możesz przełączać tryby suwakiem i włączyć dźwięk.

**Test danych z auta:** w aucie pozycja „Dane z auta” w menu ParkTube otwiera listę danych, które samochód przekazuje przez Android Auto (model, paliwo i zasięg, przebieg, prędkość, czujniki, lokalizacja). Wynik ostatniego testu widać też na ekranie głównym aplikacji na telefonie.

**Tryby panelu:** Eco, Normal i Sport. Przełączasz je suwakiem w lewym dolnym rogu panelu (dotknij nazwy trybu), w aucie także pozycją „Tryb” w menu ParkTube albo w aplikacji na telefonie.

- **Eco:** ostrzejsze progi płynności (0,10 i 0,20 g) i udział czasu jazdy płynnej.
- **Normal:** progi 0,15 i 0,30 g, na środku wynik płynności.
- **Sport:** na środku bieżące przeciążenie w skali do 1,0 g, obok maksima z trasy (hamowanie, zakręt, start). Opcjonalnie dźwięk silnika myśliwca zależny od przyspieszenia. Włączasz go i ustawiasz głośność w aplikacji na telefonie; jest syntetyzowany w telefonie i gra razem z muzyką. Na postoju milknie.

Telefon musi leżeć nieruchomo, np. na ładowarce indukcyjnej albo w uchwycie. Kierunek jazdy aplikacja ustala sama na pierwszych kilometrach (napis „ustalam kierunek jazdy…”). Jeśli przełożysz telefon, ustali go od nowa.

Panel można wyłączyć w aplikacji na telefonie. Wtedy w czasie jazdy widać tapetę albo własny obraz.

## Blokada w czasie jazdy

- Prędkość pochodzi z auta, a zapasowo z GPS telefonu.
- Powyżej około 5 km/h obraz jest zasłaniany od razu, a wideo zatrzymywane.
- Brak danych o prędkości przez 10 sekund też włącza blokadę.
- Android Auto nie podaje aplikacjom informacji o biegu ani hamulcu ręcznym, więc postój na światłach odblokuje obraz. Nie oglądaj filmów, gdy prowadzisz.

## Aktualizacja

1. Pobierz nowy `ParkTube.apk` z linku wyżej i zainstaluj go na starą wersję.
2. Instalacja z przeglądarki usuwa oznaczenie Sklepu Play, więc powtórz krok 3 (kreator). Jeśli telefon jest już sparowany, zwykle wystarczy włączyć debugowanie bezprzewodowe i stuknąć „Zainstaluj ParkTube z oznaczeniem Google Play”.

## Gdy coś nie działa

| Problem | Rozwiązanie |
| --- | --- |
| Nie da się wpisać kodu w powiadomieniu | Na telefonach Xiaomi: Ustawienia → Powiadomienia → Styl powiadomień → „Android”. Albo otwórz ustawienia i ParkTube na podzielonym ekranie i wpisz kod w polu w kreatorze. |
| „Nie wykryto portu parowania” | Okno „Sparuj urządzenie” musi być otwarte, a telefon połączony z Wi-Fi. Poczekaj kilka sekund. |
| ParkTube nie pojawia się w Android Auto | Sprawdź krok 4. Jeśli nadal go nie ma: w ustawieniach Android Auto stuknij 10 razy w „Wersja”, potem menu (trzy kropki) → Ustawienia programisty → zaznacz „Nieznane źródła”. |
| Czarny ekran lub komunikat o jeździe na postoju | Sprawdź, czy ParkTube ma zgodę na lokalizację. |
| Serwis się nie ładuje | Stuknij „Odśwież”. Niektóre serwisy nie działają w przeglądarce i wymagają własnej aplikacji. |

## Znane ograniczenia

- Aplikacji nie będzie w Sklepie Google Play, bo Google nie dopuszcza wideo w Android Auto.
- Reklamy YouTube wyświetlają się normalnie.
- Po uruchomieniu ParkTube zajmuje miejsce nawigacji, więc Mapy Google nie prowadzą w tym czasie na ekranie auta.

## Prywatność

ParkTube nie wysyła danych na żadne serwery autora. Do pogody pobiera dane z darmowego serwisu Open-Meteo, wysyłając tylko pozycję zaokrągloną do ok. 1 km, nie częściej niż co 15 minut. Mapa pochodzi z OpenStreetMap. Logowanie do serwisów odbywa się bezpośrednio na ich stronach. Debugowanie bezprzewodowe jest potrzebne tylko do instalacji i można je potem wyłączyć.

## Budowanie ze źródeł

Kod jest w gałęzi `parktube`. Każdy push uruchamia GitHub Actions, które buduje APK i publikuje go w wydaniu `parktube-latest`.

Lokalnie:

```bash
git clone -b parktube https://github.com/CjxPL/mitv-launcher.git
cd mitv-launcher
./gradlew assembleDebug
```

Plik wynikowy: `app/build/outputs/apk/debug/app-debug.apk`.
