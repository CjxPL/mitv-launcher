# ParkTube

YouTube na ekranie Android Auto — tylko na postoju.

## Jak to działa

- Aplikacja zgłasza się w Android Auto jako aplikacja z własną powierzchnią rysowania (szablon nawigacyjny z biblioteki Car App Library).
- Na tej powierzchni pokazuje WebView z `m.youtube.com` (wirtualny wyświetlacz + okno Presentation).
- Stuknięcia i przewijanie z ekranu auta trafiają do strony.
- Wyszukiwanie korzysta z klawiatury Android Auto.

## Blokada w czasie jazdy

Obraz jest widoczny tylko wtedy, gdy auto stoi co najmniej 3 sekundy.

- Prędkość bierzemy z auta, a zapasowo z GPS telefonu.
- Powyżej ok. 5 km/h ekran jest zasłaniany od razu, a wideo zatrzymywane.
- Brak danych o prędkości przez 10 s = blokada.
- W aplikacji na telefonie można włączyć opcję „zostaw dźwięk podczas jazdy" — obraz i tak jest zasłonięty.

Ograniczenie: Android Auto nie podaje aplikacjom informacji o biegu ani hamulcu ręcznym, więc postój na światłach też odblokuje obraz.

## Budowanie

Każdy push uruchamia GitHub Actions (`.github/workflows/build.yml`). Gotowy plik APK jest w zakładce Actions → ostatnie uruchomienie → Artifacts → `ParkTube-debug-apk`.

Lokalnie: `./gradlew assembleDebug`.

## Instalacja i włączenie w aucie

1. Zainstaluj APK na telefonie i otwórz ParkTube — nadaj zgody.
2. Ustawienia Android Auto → na dole stuknij 10 razy w „Wersja" (tryb programisty).
3. Menu (trzy kropki) → Ustawienia programisty → zaznacz „Nieznane źródła".
4. Ustawienia Android Auto → „Dostosuj program uruchamiający" → zaznacz ParkTube.
5. W aucie uruchom ParkTube.

## Znane ograniczenia

- Aplikacja tylko do użytku własnego. Sklep Google Play jej nie przyjmie (wideo w Android Auto nie jest dozwoloną kategorią).
- Logowanie na konto Google w WebView zwykle jest blokowane przez Google — działa YouTube bez logowania.
- Reklamy YouTube są wyświetlane normalnie.
- Nietestowane jeszcze na prawdziwym aucie.
