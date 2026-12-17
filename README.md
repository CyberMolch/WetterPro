# WetterPro

Native Android-Wetter-App (Kotlin, Jetpack Compose) in deutscher Sprache. Keine Werbung, kein Tracking, kein Konto, kein eigener Server.

| | |
|---|---|
| Application-ID | `de.wetterpro.android` (dauerhaft, nie ändern) |
| Version | 1.2.0 (versionCode 6) |
| Android | ab Android 10 (API 29), Ziel Android 16 (API 36) |
| Installation | [Neueste APK im Update-Kanal](https://github.com/CyberMolch/WetterPro/tree/updates) |

| Start | Radar | Pollen | Schnee |
|---|---|---|---|
| ![](docs/screenshots/startseite.png) | ![](docs/screenshots/radar.png) | ![](docs/screenshots/pollen.png) | ![](docs/screenshots/schnee.png) |

Echte Screenshots aus dem automatischen Gerätetest (Android 15).

## Installieren

1. `WetterPro-1.2.0-release.apk` auf das Smartphone laden und antippen.
2. Beim ersten Mal fragt Android, ob Apps aus dieser Quelle installiert werden dürfen. Das einmal erlauben.
3. Ort suchen oder Standort freigeben. Fertig.

Updates werden **über** die vorhandene App installiert. Orte, Favoriten, Einstellungen und gespeicherte Wetterdaten bleiben erhalten. In der App: *Mehr → Über WetterPro und Updates → Nach Updates suchen*.

## Funktionen

- **Startseite (Design B):** Ort, Datum, Zeitpunkt der letzten Aktualisierung (antippen lädt neu), Temperatur, gefühlte Temperatur, Höchst-/Tiefstwert, Wind, Regen, UV, Luftdruck, Pollenbelastung, Schneehöhe, 5-Tage-Vorhersage, Stundenprognose, Details, Radarvorschau, Bergwetter
- **Dynamische Startseite**: Landschaft passend zum Ort (Flachland, Hügelland, Gebirge, Küste, Stadt, See) in vier Varianten und 20 Wetterillustrationen, nach Wetter, Schneedecke und Sonnenstand des Ortes; davor live berechnete Wolken, Regen auf Glas, Schnee, Frost, Hagel und Nebel
- **12 Wetterhintergründe** auf den übrigen Seiten, mit Animationen, die Wind und Niederschlag am Ort folgen (abschaltbar)
- **24-Stunden-Prognose** mit Temperatur- und Niederschlagsdiagramm, **5-Tage-Vorhersage** mit Tagesansicht; Pollen (Februar bis Oktober) und Schnee (November bis März) erscheinen dort automatisch nach Saison
- **Radar:** DWD-Messung (2 h zurück) und DWD-Vorhersage (2 h voraus) klar getrennt; außerhalb Deutschlands RainViewer (nur Messungen)
- **8 Kartenebenen:** Niederschlag, Temperatur, Wind, Bewölkung (Satellit), Luftdruck, Schneehöhe (Stationen), Schneefall, Warnungen
- **Pollen:** 8 Arten, Trend, Prognose, eigene Auswahl · **Schnee:** Messwert und Modellwert getrennt, Stationen, Verlauf, Prognose
- **Amtliche Warnungen:** Deutschland (DWD) und Österreich (GeoSphere Austria)
- **Orte:** GPS (freiwillig), weltweite Suche, Postleitzahlen DE/AT/CH auch offline, Favoriten
- **5 Widgets**, Benachrichtigungen, Offline-Anzeige, dunkles/helles/automatisches Design

Fehlende Werte erscheinen als „n. v.“ (nicht verfügbar), nie als erfundene Zahl.

## Datenquellen und Grenzen

| Bereich | Quelle | Grenze |
|---|---|---|
| Wetter | Open-Meteo (Standard), DWD ICON, DWD über Bright Sky, MET Norway – umschaltbar | Open-Meteo: kostenlos nur **nichtkommerziell**, unter 10.000 Abrufe/Tag je IP-Adresse und App. Bright Sky: nur Deutschland |
| Radar | DWD (RV-Produkt), RainViewer | RainViewer: persönliche und kleine nichtkommerzielle Nutzung, keine Vorhersage |
| Pollen | DWD-Gefahrenindex, CAMS über Open-Meteo | DWD 3 Tage, CAMS ca. 4 Tage: Der 5. Tag ist meist „n. v.“. Außerhalb Europas keine Daten |
| Schnee | Open-Meteo (Modell); DWD, GeoSphere, SLF (Messung) | Messwerte nur DE/AT/CH; keine freie Flächenkarte der Schneehöhe |
| Landschaft | Höhenmodell Copernicus DEM GLO-90 über Open-Meteo (eine Abfrage je Ort, ein halbes Jahr gespeichert); Küsten und Seen aus Natural Earth, Städte aus GeoNames, beides offline in der App | Typische Darstellung, kein Foto des Ortes. Seen erst ab 4 km² |
| Warnungen | DWD, GeoSphere Austria | Andere Länder: keine Quelle eingebunden |

**Wichtig:** Wer die App verkauft oder Werbung einbaut, braucht bei Open-Meteo einen kostenpflichtigen Tarif und bei RainViewer eine Vereinbarung. Vollständige Liste: [LICENSES.md](LICENSES.md).

Hintergrundaktualisierung: Android erlaubt sie frühestens alle 15 Minuten und verschiebt sie beim Stromsparen. Warnungen kommen deshalb nicht garantiert sofort.

## Bauen

Voraussetzungen: JDK 17 oder neuer, Android-SDK 36 (oder Android Studio).

```bash
git clone https://github.com/CyberMolch/WetterPro.git && cd WetterPro
./gradlew assembleDebug                 # Testversion, eigene App-ID mit .debug
./gradlew testDebugUnitTest             # automatische Tests
WP_LIVE=Berlin ./gradlew testDebugUnitTest -Proborazzi.test.record=true   # zusätzlich Live-Datenquellen und Screenshots
./gradlew exportRelease                 # signierte APK → dist/WetterPro-<Version>-release.apk
```

## Signaturschlüssel

Android installiert ein Update nur, wenn Application-ID **und** Signaturschlüssel gleich sind. Der Schlüssel gehört deshalb nie ins Repository, sondern in einen Ordner **neben** dem Projekt:

```
Projekte/
├─ WetterPro/                      (dieses Repository)
└─ WetterPro-signing/              (privat, nie hochladen)
   ├─ WetterPro-Release.p12
   └─ keystore.properties
```

`keystore.properties`:

```properties
storeFile=WetterPro-Release.p12
storePassword=…
keyAlias=wetterpro
```

Alternativ: Umgebungsvariablen `WETTERPRO_KEYSTORE_FILE`, `WETTERPRO_KEYSTORE_PASSWORD`, `WETTERPRO_KEYSTORE_ALIAS`.

SHA-256-Fingerabdruck des Release-Zertifikats (gültig bis 2126):
`E8:31:12:37:2A:C7:57:86:C0:45:97:A4:E2:84:26:A5:7D:07:2C:66:A5:EC:08:81:A5:CD:85:A8:27:83:43:E2`

> **Fehlt der Schlüssel, bricht der Release-Build ab.** Es wird nie automatisch ein neuer erzeugt. Mit einem anderen Schlüssel müssten alle Nutzer die App deinstallieren und verlören ihre Daten.

**Sicherung:** Schlüsseldatei mindestens zweimal an getrennten Orten ablegen (z. B. verschlüsselter USB-Stick und Cloud-Tresor), das Passwort getrennt davon im Passwortmanager. Einmal im Jahr prüfen: `keytool -list -keystore WetterPro-Release.p12`

## Update veröffentlichen

1. In `app/build.gradle.kts` `wpVersionCode` um 1 erhöhen und `wpVersionName` anpassen.
2. Änderungen in `CHANGELOG.md` und im Text „Neu in …“ (`ui/screens/Manage.kt`) ergänzen.
3. Hat sich die Datenbank geändert (`data/local/Database.kt`): `VERSION` erhöhen **und** eine `Migration` ergänzen. `CoreTest` schlägt sonst fehl. Schlüsselnamen in `Settings.kt` nie umbenennen.
4. Testen und bauen: `./gradlew testDebugUnitTest exportRelease`
5. Veröffentlichen: `scripts/publish-update.sh "Änderung 1" "Änderung 2"`

Das Skript prüft Versionsnummer, App-ID und Signatur, legt APK und `update.json` in den Branch `updates` und lädt ihn hoch. Installierte Apps melden das Update beim nächsten Prüfen. Vor dem Installieren vergleicht die App Prüfsumme, App-ID, Version und Signatur.

## Was getestet ist

Bei jedem Hochladen prüft GitHub Actions auf Emulatoren mit Android 10 und Android 15: Installation, alle Seiten mit Live-Daten, Offline-Start, Update alt → neu mit Erhalt von Ort, Einstellung und Favorit, keine Abstürze. Für 1.0.0 zusätzlich von Hand im Emulator (Android 11): Update mit dem echten Release-Schlüssel, Update aus der App heraus, Ablehnung einer fremd signierten APK, Benachrichtigung zu einer echten DWD-Warnung.

Nicht getestet: echte Smartphones, GPS-Ortung unter freiem Himmel, Akkuverbrauch über mehrere Tage, Widgets auf verschiedenen Startbildschirm-Apps.

## Aufbau

```
app/src/main/java/de/wetterpro/android/
├─ data/model     Datenmodelle (null = nicht geliefert)
├─ data/remote    Anbieter (WeatherProvider), Pollen, Schnee, Warnungen, Ortssuche
├─ data/local     Room-Datenbank, mitgelieferte Orte/Regionen
├─ data/repo      Cache, Aktualisierung, Ersatzanbieter, Standort
├─ domain         Astronomie, Einheiten, Skalen
├─ ui             Designsystem, Seiten, native Karte (ui/map)
├─ widget  work  update
```

Neuer Wetteranbieter: `WeatherProvider` implementieren und in `WeatherProviders` eintragen.
