# ParkTube

[Polski](README.md) | **English**

ParkTube shows YouTube and other video services on the Android Auto screen while the car is parked. The video fills the whole screen, like Google Maps. While driving, the picture is covered and playback is paused.

This is an unofficial app and it is not on Google Play. Install it at your own risk.

## What you need

- An Android phone running Android 11 or newer (wireless debugging is required).
- A car with Android Auto (wired or wireless).
- A Wi-Fi network for the one-time setup (your home network is fine).
- About 10 minutes.

## Download

Latest version: **[ParkTube.apk](https://github.com/CjxPL/mitv-launcher/releases/download/parktube-latest/ParkTube.apk)**

Release page: <https://github.com/CjxPL/mitv-launcher/releases/tag/parktube-latest>

## Installation

The app's interface is in Polish. Button names are given below in Polish with an English translation.

### 1. Install the APK

1. Open the `ParkTube.apk` link on your phone and download the file.
2. Open the downloaded file. If asked, allow your browser (or file manager) to install unknown apps.
3. Tap "Install".

### 2. Grant permissions

Open ParkTube on your phone and tap **"Nadaj zgody (lokalizacja i prędkość auta)"** (Grant permissions: location and car speed). Location is needed for the driving lock.

Optional: **"Tło podczas jazdy: tapeta telefonu"** (Background while driving: phone wallpaper) shows your wallpaper instead of the video while you drive. It needs file access.

### 3. Run the setup wizard (once)

Android Auto only shows apps installed from Google Play. The wizard reinstalls ParkTube marked as installed from Google Play. It does this over wireless debugging, without a computer or any extra apps.

1. Turn on developer options: **Settings → About phone → tap "Build number" 10 times** (on Xiaomi phones: "OS version").
2. In ParkTube tap **"Konfiguracja / instalacja"** (Setup / installation). Allow notifications, because you will type the code there. Then tap **"Rozpocznij parowanie"** (Start pairing). Wireless debugging settings will open. Turn it on.
3. Tap **"Pair device with pairing code"**. A 6-digit code appears.
4. **Keep the code window open.** Pull down the notification shade and type the code into the ParkTube notification.
5. When the notification says "Połączono" (Connected), go back to ParkTube and tap **"Zainstaluj ParkTube z oznaczeniem Google Play"** (Install ParkTube marked as Google Play). Confirm the installation on your phone.
6. Once you see "Gotowe" (Done), you can turn wireless debugging off.

### 4. Enable ParkTube in Android Auto

1. Open Android Auto settings on your phone (Settings → Connected devices → Android Auto, or search for "Android Auto").
2. Tap **"Customize launcher"** and tick **ParkTube**.

### 5. Start it in the car

1. Connect your phone to the car and open ParkTube on the Android Auto screen.
2. The video appears once the car has been stationary for at least 3 seconds.

## Using the app

- **Signing in:** sign in to a service in the app on your phone, then tap "Odśwież" (Refresh) in the car. The service list on the phone shows each service's icon and status: "Zalogowano" (signed in). The app checks YouTube and Netflix by itself. For other services it asks whether you are signed in when you leave the sign-in window and remembers your answer. In the car, signed-in services come first.
- **Services:** the house button opens the service list (YouTube, Netflix, Prime Video, Disney+, HBO Max, Canal+, SkyShowtime, Player, TVP VOD, CDA). Not every service will work, as some require their own app.
- **Controls:** the ParkTube logo button or a tap on the picture opens the ParkTube menu bar at the top of the screen: Back, Services, Search, Reload, Panel or Video, Mode and Car data. The bar hides after 5 seconds. While it is open, a tap on the picture clicks the page. Scrolling works after turning on pan mode (Android Auto button).
- **Audio while driving:** in the phone app you can keep the sound on after you pull away. The picture is still covered.

## Your own services

In the phone app tap "+ Dodaj serwis" (Add service) under the service list, enter the website address (e.g. pluto.tv) and a name. The service shows up in the grid in the car. Tap your service in the list to log in, rename it, move it to the start of the grid or remove it. Only services that let you watch on their website (not only in their app) work.

## Updating

From version 0.14.0 a new version shows up on the app's main screen. Tap "Aktualizuj" (Update): ParkTube downloads the file, turns on wireless debugging, connects without a code, installs itself with the Google Play attribution and turns debugging off again. You only confirm the system install dialog. The phone has to be on Wi-Fi.

Requirement: ParkTube must have been paired once through the "Konfiguracja / instalacja" setup wizard. During that install it grants itself permission to switch wireless debugging. On Xiaomi phones this needs the "USB debugging (Security settings)" toggle in developer options; without it updating still works, but you turn wireless debugging on by hand.

## Trip panel while driving

Once you pull away, a trip panel replaces the video. The whole screen changes colour with the mode (Eco teal, Normal navy, Sport red) and the road in the background moves at the speed of the car. The three main panels are slightly translucent: the centre one is pushed forward, the side ones angle outwards.

- **Weather on top:** temperature, description, wind, a warning (for example possible black ice) and a heads-up about rain or snow in the next 2 hours.

- **G-meter:** the dot shows the force you feel when braking (up), accelerating (down) and cornering. Green is smooth, orange is noticeable, red is harsh.
- **Driving smoothness (0–100):** fewer hard braking, acceleration and cornering moments mean a higher score. It appears after 30 seconds of driving.
- **Trip:** time, distance and average moving speed.
- **Altitude horizon:** an instrument styled like an aircraft attitude indicator, except the line is sea level. The higher you drive, the further the "sea" drops below the car symbol; below sea level the symbol goes underwater. The symbol tilts with the road, and the readout shows altitude (above or below sea level), road gradient ("pod górę 4%" = uphill 4%) and heading. Altitude and gradient come from GPS, so they are approximate (usually off by a few to a dozen or so metres).

**Map window:** the right side of the panel shows a map of your surroundings (OpenStreetMap), rotated to your heading, with your position and a 250 m ring. It shows no route and no traffic. You can switch it back to the altitude horizon in the phone app.

**Preview without a car:** on the app's main screen tap "Podgląd panelu podróży (bez auta)" (trip panel preview). The panel opens in landscape on your phone with a simulated drive (pull-away, corner, braking, stop). You can switch modes with the slider and turn on the sound.

**Car data test:** in the car, the "i" button on the right of the screen opens a list of the data your car shares through Android Auto (model, fuel and range, odometer, speed, sensors, location). The latest result is also shown on the app's main screen on your phone.

**Panel modes:** Eco, Normal and Sport. Switch them with the slider at the bottom left of the panel (tap a mode name), in the car also with the dial button on the right side of the screen, or in the phone app.

- **Eco:** stricter smoothness thresholds (0.10 and 0.20 g) and the share of time driven smoothly.
- **Normal:** thresholds of 0.15 and 0.30 g, with the smoothness score in the centre.
- **Sport:** live g-force in the centre on a 1.0 g scale, with trip maximums (braking, cornering, launch) beside it. Optional fighter-jet engine sound that follows your acceleration. Turn it on and set its volume in the phone app; it is synthesised on the phone and plays alongside your music. It goes silent when you stop.

The phone has to stay still, for example on a wireless charging pad or in a mount. The app works out which way the car is facing during the first few kilometres (the panel shows "ustalam kierunek jazdy…", i.e. "finding driving direction…"). If you move the phone, it starts again.

You can turn the panel off in the phone app. You will then see your wallpaper or your own picture while driving.

## Driving lock

- Speed comes from the car, with the phone's GPS as a fallback.
- Above about 5 km/h the picture is covered immediately and playback stops.
- No speed data for 10 seconds also turns the lock on.
- Android Auto does not give apps the gear or handbrake state, so stopping at traffic lights will unlock the picture. Do not watch videos while you drive.

## Updating

1. Download the new `ParkTube.apk` from the link above and install it over the old version.
2. Installing from a browser removes the Google Play marking, so repeat step 3 (the wizard). If your phone is already paired, it is usually enough to turn wireless debugging on and tap "Zainstaluj ParkTube z oznaczeniem Google Play".

## Troubleshooting

| Problem | Fix |
| --- | --- |
| You can't type the code in the notification | On Xiaomi phones: Settings → Notifications → Notification style → "Android". Or open Settings and ParkTube in split screen and type the code into the field in the wizard. |
| "Pairing port not found" | The "Pair device" window must stay open and the phone must be on Wi-Fi. Wait a few seconds. |
| ParkTube doesn't show up in Android Auto | Check step 4. If it's still missing: in Android Auto settings tap "Version" 10 times, then the menu (three dots) → Developer settings → tick "Unknown sources". |
| Black screen or a parking message | Make sure ParkTube has location permission. |
| A service doesn't load | Tap "Odśwież" (Refresh). Some services don't work in a browser and need their own app. |

## Known limitations

- The app will not be on Google Play, because Google does not allow video in Android Auto.
- YouTube ads are shown as usual.
- While ParkTube is open it takes the navigation slot, so Google Maps can't guide you on the car screen at the same time.

## Privacy

ParkTube sends no data to any server run by its author. For the weather it fetches data from the free Open-Meteo service, sending only your position rounded to about 1 km, at most every 15 minutes. The map comes from OpenStreetMap. You sign in to services directly on their own websites. Wireless debugging is only needed for installation and can be turned off afterwards.

## Building from source

The code lives in the `parktube` branch. Every push runs GitHub Actions, which builds the APK and publishes it in the `parktube-latest` release.

Locally:

```bash
git clone -b parktube https://github.com/CjxPL/mitv-launcher.git
cd mitv-launcher
./gradlew assembleDebug
```

Output file: `app/build/outputs/apk/debug/app-debug.apk`.
