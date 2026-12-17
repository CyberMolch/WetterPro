# Änderungen

## 1.2.0 (versionCode 6) – 17.12.2026

- Startseite: 24 neue Landschaftsbilder und 20 neue große Wetterillustrationen aus dem gelieferten Grafikpaket, unverändert und offline in der App
- Landschaft passt zum Ort: Flachland, Hügelland, Gebirge, Küste, Stadt oder See. Bestimmt aus Koordinaten, Relief der Umgebung, Küsten, Seen und Einwohnerzahl, nicht aus Ortsnamen und nicht allein aus der Höhe; je Ort gespeichert
- Bildvariante nach Wetter, gemessener bzw. berechneter Schneedecke und Tageszeit (Dämmerung, Sonnenauf- und -untergang, Tag, Nacht) aus den Sonnenzeiten des Ortes
- Alle Animationen und Effekte der Testversionen 1.2.0-test1 und -test2 bleiben unverändert; die Live-Wolken ziehen jetzt vor dem Himmel des Fotos und hinter Bergen, Bäumen und Dächern
- Fehlen Wetterdaten, erscheint keine Illustration; fehlt die Landschaft, ein ruhiger dunkelblauer Hintergrund
- Höhenabfrage für die Landschaft: eine je Ort, höchstens drei je Minute, im Hintergrund; die Wetterabfrage hat Vorrang
- Die Illustration hält Abstand zu Temperatur, Wettertext und Sonnenzeiten, auch auf schmalen Geräten und mit großer Schrift

## 1.2.0-test2 (versionCode 5) – 17.12.2026, Testversion, nicht über die Update-Suche verteilt

- Schnee im Vollbild mit echten Kristallformen, der auf der unteren Leiste liegen bleibt; bei starkem Wind als Schneesturm
- Eisblumen wachsen vom Rand herein: ab −3 °C und bei gefrierendem Regen
- Hagelkörner fallen, springen auf der Leiste und schmelzen; nur wenn der Wetterdienst Hagel ausdrücklich meldet
- Nebelschwaden über der ganzen App; Blitze erhellen kurz die ganze Startseite
- Effekt-Vorschau um Schnee, Schneesturm, Frost, Eisregen, Hagel und Nebel erweitert

## 1.2.0-test1 (versionCode 4) – 17.12.2026, Testversion, nicht über die Update-Suche verteilt

- Himmel wird live berechnet: räumliche, von der Sonne beleuchtete Wolken, die ziehen und ihre Form ändern; Bedeckung, Windrichtung und Tempo nach den Wetterdaten
- Regen im Vollbild: Tropfen laufen wie auf einer Glasscheibe über die App, verschmelzen und brechen das Bild dahinter (ab Android 13 den ganzen Inhalt, darunter das Landschaftsbild); nach 8 Sekunden Rückzug an die Ränder
- Einstellung „Animationen“: Aus, Dezent oder Voll; „Effekte ansehen“ zeigt die Effekte unabhängig vom echten Wetter
- Kleine Wettersymbole in Listen stehen wieder ruhig

## 1.1.1 (versionCode 3) – 16.12.2026

- Startseite zeigt oben unter dem Ort, wann die Wetterdaten zuletzt aktualisiert wurden (Uhrzeit und vergangene Zeit, läuft von selbst mit); Antippen lädt neu
- Daten, die älter als 3 Stunden sind, werden dort farbig hervorgehoben
- Behoben: Manuelles Aktualisieren wurde in den ersten 2 Minuten ohne Hinweis übersprungen, jetzt nur noch in den ersten 20 Sekunden

## 1.1.0 (versionCode 2) – 16.12.2026

- Startseite: „Stündliche Vorhersage“ steht jetzt über der „5-Tage-Vorhersage“
- 5-Tage-Vorhersage zeigt Pollen nur von Februar bis Oktober und Schnee nur von November bis März, automatisch nach Datum am Ort (Südhalbkugel um ein halbes Jahr versetzt)
- Bewegte Wettersymbole: drehende Sonne, ziehende Wolken, fallender Regen und Schnee, Blitze
- Neue Himmelseffekte: Regen und Schnee folgen Windrichtung und Windstärke, Sonnenstrahlen, ziehende Wolken und Nebel, Sternschnuppen, Blitze, langsame Kamerafahrt
- Karten gleiten herein, Diagramme und Balken bauen sich auf, Temperatur zählt hoch, Antippen federt nach
- Glocke schwingt und Warnhinweis pulsiert bei aktiver Warnung; Pollenflug je nach Belastung; Schneefall auf der Schneekarte nur bei erwartetem Neuschnee
- Alle Effekte ruhen bei ausgeschalteten Animationen, im Energiesparmodus und im Hintergrund

## 1.0.0 (versionCode 1) – 16.12.2026

Erste Version.

- Startseite nach Design B mit 12 dynamischen Wetterhintergründen
- Stundenprognose (24 h), 5-Tage-Vorhersage, Tagesansicht, Wetterdetails
- Interaktives Radar (DWD mit Vorhersage, RainViewer weltweit) und 8 Kartenebenen
- Pollen (8 Arten), Schnee (Messung und Modell), amtliche Warnungen (DE, AT)
- 4 umschaltbare Wetteranbieter mit gekennzeichnetem Ersatzanbieter
- Standorte mit GPS, Suche, Postleitzahlen und Favoriten
- 5 Widgets, Benachrichtigungen, Offline-Anzeige
- Updates über GitHub mit Prüfung von Prüfsumme und Signatur
