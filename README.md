# Abfahrt

Die Abfahrts-Ampel fürs Rad-Pendeln. Die App sagt dir, **wann** du losfahren solltest, um trocken und mit möglichst wenig Gegenwind anzukommen.

## So funktioniert's

1. Sie holt die echte Radroute zwischen Zuhause und Arbeit (OpenStreetMap).
2. Die Strecke wird in 6 Abschnitte geteilt. Für jeden Abschnitt wird die 15-Minuten-Vorhersage geladen (Open-Meteo / DWD ICON-D2): Regen, Wind, Windrichtung, Böen und Temperatur.
3. Für jede mögliche Abfahrt in den nächsten 2 Stunden (alle 5 Minuten) rechnet sie aus, wann du an welchem Abschnitt bist. Daraus ergeben sich:
   - die Regenmenge, die dich unterwegs trifft,
   - der Gegen- bzw. Rückenwind passend zu deiner Fahrtrichtung,
   - die stärksten Böen.
4. Ampel:
   - 🟢 trocken, Gegenwind unter 15 km/h, Böen unter 45 km/h
   - 🟡 leichter Regen (ab 0,1 mm/h) oder Gegenwind ab 15 km/h oder Böen ab 45 km/h
   - 🔴 Regen ab 1 mm/h oder Gegenwind ab 25 km/h oder Böen ab 60 km/h
5. Empfehlung: Ist es jetzt grün, fährst du sofort. Sonst zeigt die App die erste grüne Abfahrt an. Gibt es keine, nimmt sie die Abfahrt mit dem wenigsten Regen und Wind.

Vor 12 Uhr ist automatisch „Zur Arbeit“ gewählt, danach „Nach Hause“. Adressen und Tempo (Standard: 20 km/h) änderst du über ⚙.

Für alle Dienste wird kein API-Schlüssel gebraucht.

## Installieren

Bei jedem Push auf `main` baut GitHub Actions die APK und hängt sie an ein neues Release:
**Releases → neueste Version → `Abfahrt-1.0.x.apk`**

Alle Versionen sind mit demselben Schlüssel (`app/abfahrt.keystore`) signiert. Deshalb lassen sich Updates einfach über die alte Version installieren.
