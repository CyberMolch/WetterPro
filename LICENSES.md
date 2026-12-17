# Lizenzen und Quellen

Stand der Prüfung: 16.12.2026. WetterPro ist ein privates, nichtkommerzielles Projekt und kein Angebot der genannten Stellen.

## Daten

| Quelle | Verwendung | Bedingungen |
|---|---|---|
| [Open-Meteo](https://open-meteo.com/en/terms) | Wetter, Schneemodell, Luftqualität, Ortssuche | Daten CC BY 4.0, freie API nur nichtkommerziell, < 10.000 Abrufe/Tag, 5.000/Stunde, 600/Minute |
| [Deutscher Wetterdienst](https://opendata.dwd.de/) | Radar, Karten, Warnungen, Pollen, Stationswerte | CC BY 4.0. Quelle: Deutscher Wetterdienst; Farben und Darstellung verändert |
| [Bright Sky](https://brightsky.dev/) | DWD-Stationen und MOSMIX als JSON | Datenbasis DWD |
| [MET Norway](https://api.met.no/doc/TermsOfService) | Wetter | CC BY 4.0, kennzeichnender User-Agent, Cache nach `Expires` |
| Copernicus DEM GLO-90 (über Open-Meteo) | Landschaftsform der Startseite | © DLR e.V. 2010–2014 und © Airbus Defence and Space GmbH 2014–2018, bereitgestellt unter COPERNICUS durch die Europäische Union und die ESA; alle Rechte vorbehalten |
| Copernicus CAMS (über Open-Meteo) | Pollen, Luftqualität | Enthält veränderte Copernicus-Informationen; weder EU-Kommission noch ECMWF haften |
| [RainViewer](https://www.rainviewer.com/api.html) | Radar außerhalb Deutschlands | persönliche/kleine nichtkommerzielle Nutzung, Quellenangabe, keine Verfügbarkeitszusage |
| [GeoSphere Austria](https://data.hub.geosphere.at/) | Schneehöhen, Warnungen | CC BY 4.0 |
| [SLF](https://measurement-api.slf.ch/) | Schneehöhen Schweiz (IMIS) | CC BY 4.0 |
| EUMETSAT / DWD | Satellitenbild | © EUMETSAT / DWD |
| [Natural Earth](https://www.naturalearthdata.com/) | Grundkarte, Küsten und Seen | gemeinfrei |
| BKG (über DWD) | Kreisgrenzen | © GeoBasis-DE / BKG 2021 (Daten verändert) |
| [GeoNames](https://www.geonames.org/) | Orte, Postleitzahlen | CC BY 4.0 (gekürzt, Namen teils eingedeutscht) |

## Software

Apache-Lizenz 2.0: Kotlin, kotlinx.coroutines, kotlinx.serialization, AndroidX (Core, Activity, Lifecycle, Navigation, Room, DataStore, WorkManager, Glance, SplashScreen), Jetpack Compose, Material 3, Retrofit, OkHttp, Okio. Nur für Tests: Robolectric (MIT), Roborazzi (Apache 2.0), JUnit 4 (EPL 1.0).

## Gestaltung

- Schrift **Figtree**, SIL Open Font License 1.1: [licenses/OFL-Figtree.txt](licenses/OFL-Figtree.txt)
- Liniensymbole **Lucide**, ISC: [licenses/Lucide-ISC.txt](licenses/Lucide-ISC.txt)
- Logo, App-Icon, Wettersymbole, Landschaften und Kartenvorschauen: für WetterPro erstellt
- Pusteblume und Blumenwiese: aus der Designvorlage des Projektinhabers
