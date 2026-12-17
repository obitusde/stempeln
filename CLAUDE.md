# Stempeln — Projektstand für Claude

**Stand 17.12.2026** · **Gemeinsame Version 5.8**: App (`app/`, `logik/`) 5.8 · Skripte (`skripte/`, `SKV` in `kopf.sh`) 5.8 · Makros (`makros/`) „Stempeln“ + „Stempeln Stand“ 5.8 (GUID 744110180000/190000, `MAKRO_NOETIG` 5.8) · Workflow `.github/workflows/app.yml` v1.0.0

## 1. Nutzer und Arbeitsweise (unbedingt beachten)
- **Christof** (GitHub `obitusde`), Pixel 8 (Android 17), MacroDroid Pro + Shizuku. Will so wenig wie möglich selbst machen, kein Terminal.
- **Erst kurz high-level besprechen, dann bauen** (nach „los“/„ja“). Fragen als Text mit a/b/c. **Deutsch** überall. **Versionsnummer bei jeder Änderung.** Unsicherheit ehrlich benennen. Direkt auf `main`.
- Möglichst wenig Hintergrundaktivität: nichts darf laufen, wenn nichts zu tun ist (nachts, Wochenende, Urlaub).
- **Privat, nie ins Repo:** Orte/Koordinaten (`orte.txt` nur auf dem Handy; private Makro-Fassung mit Orten nur in Christofs Drive), Seiten-Dumps (Name + Login-Ticket), Screenshots/Logs nur im Chat, Signierschlüssel (nur GitHub-Secrets).
- **Makro-Dateien** gehören in Christofs Drive-Ordner `1EE216VJXRqmXnno7-ks51n-ufNmaBQBP` (Drive-Connector, `create_file` mit `parentId`, JSON mit Zeilenumbruch nach `},{` hochladen, Größe gegen lokale Datei prüfen). Gut abschreibbare IDs (`7441101200nn`).
- `m_description` jedes Makros aus Nutzersicht (wie läuft es, was muss er tun, was nicht).
- **Eine gemeinsame Version (Christof 13.11., a):** App (`versionName`) und Skripte (`SKV`) bekommen bei jeder Änderung **dieselbe** Nummer (5.0, 5.1, …), auch wenn sich nur eins ändert. Makros heißen ohne Nummer („Stempeln“, „Stempeln Stand“), Version in `m_description` und `MV="…"` in jeder Hülle (start.sh schreibt `makro-version.txt`); Makros nur neu, wenn sich die Hülle ändert, dann `MAKRO_NOETIG` in `MainActivity` hochsetzen. Dateien `makros/Stempeln-<version>.macro`. App warnt, wenn Skripte ≠ App oder Makros < `MAKRO_NOETIG`.

## 2. Aufbau
```
App "Stempeln" (io.github.obitusde.stempeln)        MacroDroid (Huellen)            Shell-Skripte (Download/stempeln/skripte)
 Anzeige, Knoepfe, Planen, Urlaub                    Stempeln v4.3 / Stand v4.3      start, pruef, haupt, tipp, ende ...
 Waechter: Wecker + Ortszonen ──Befehl──────────────► NotificationTrigger            ◄─ Bildschirm lesen, Shizuku input tap
   (stille Meldung BEFEHL-STEMPELN / BEFEHL-STAND)    "BEFEHL-..." (Paket der App)    ende.sh: zustand.txt, konto.txt
 StandEmpfaenger ◄──────────── am broadcast -n io.github.obitusde.stempeln/.StandEmpfaenger (app_melden in kopf.sh)
```
- **Dateien** in `Download/stempeln/`: `zustand.txt` (Z_*), `konto.txt` (K_SOLDE/K_JOUR/K_RATT/K_HS), `orte.txt` (`TYP;lat;lon;Name;Radius|…`), `vorschlag.txt` (App schreibt bei Erinnerung, `haupt.sh` prüft), `spaeter.txt`, `heute-nicht.txt`, `skripte/`, `lauf/` (letzter Lauf: Seiten vor/nach, aktion.txt).
- **App-Waechter** (`logik/.../Waechter.kt`, getestet in `WaechterTest.kt`): Mo–Fr ohne VD-Feiertage und Urlaub; Ortszonen (Geofences) nur morgens bis zum ersten Einstempeln (Di/Fr ab 07:15, Mo/Mi/Do ab 07:45, bis 11:00), sonst nur Wecker auf feste Zeiten: Mittag 11:45, Pause vorbei +30 min (HO/HUB) / +45 min (SS), Nachfrage nach 60 min einmal, 8 h 25 voll; Wiederholung 15 min; nach 19:30 / Feierabend / Urlaub nur ein Wecker auf den nächsten Arbeitstag. Planen = exakter Wecker → Befehl Stempeln.
- **Updates:** Skripte = `SKV` hochzählen, `python3 werkzeug/paket-bauen.py`, pushen → in der App „Skripte aktualisieren“. App = `versionName`/`versionCode` in `app/build.gradle.kts` hochzählen, pushen → Workflow baut + Release `app-v<version>` → in der App „App aktualisieren“.
- **Signieren:** Secrets `STEMPELN_KEYSTORE` (Base64) + `STEMPELN_PASSWORT`; ohne sie Debug-Schlüssel (Update nur per Neuinstallation). Schlüssel nie ins Repo/Chat.
- Bauen in der Cloud: kein Android-SDK lokal → nur `logik` lokal testen (eigenes settings mit nur `:logik`), APK baut GitHub Actions (`curl https://api.github.com/repos/obitusde/stempeln/actions/runs?per_page=1`).

## 3. Sammelliste – erst bauen, wenn Christof es sagt
(leer)

Umgesetzt 17.12. (Christof: „bauen“) – **5.8** (App + Skripte + Makros, **Makro-Import nötig**):
- **Protokoll immer an:** `t()` schreibt nach `log/<Datum>.txt` (nur Entscheidungen/Zeiten, keine Seiteninhalte); `start.sh` löscht Dateien > 7 Tage (`find -mtime +7`); App-Knopf „Protokoll teilen“ (alle log-Dateien → `cache/update/protokoll.txt` per FileProvider). `DEBUG` gilt nur noch für waechter.sh.
- **Robuste Nachkontrolle:** Stand nach Tipp unverändert → `nachlesen.txt` (NL_ERW/NL_ZAHL/NL_ZEIT, 5 min) + Broadcast `NACHLESEN` an die App → App startet nach 4 s „Stand lesen“ (bis 3 Nachlesen; bestätigt → ok-Meldung, sonst ACHTUNG). **Kein Zweittipp** binnen 90 s (`getippt.txt`, tipp.sh). Anlass 17.12.: Buchung noch nicht sichtbar → Christof stempelte zweimal.
- **Schneller:** `pruef.sh` ruft die langsame `gesperrt` (dumpsys) nicht mehr, wenn die Stempelseite schon erkannt ist (im Log 6,3 s pro Runde), Warten 2→1 s; Makros: Pause nach dem Öffnen 4→2 s. Tab-Schließen entfällt beim Nachlesen.
- Test: Skriptlogik mit Stub-Harness (Seiten selbst gebaut), App/Makros nur in CI/unbenutzt auf dem Handy.

Umgesetzt 8.12. (Christof: „A, nein so lassen … baue diesen Button“) – **5.7** (App; Skripte nur Nummer):
- **Knopf „Heute nicht stempeln“** (nur heute, bis Mitternacht): `Speicher.heuteAus` (Datum), `Lage.heuteAus`; `Waechter.entscheide` → ruhe (keine Erinnerungen, keine Ortszonen, Wecker erst nächster Arbeitstag); Plan wird gelöscht; Band „HEUTE NICHT STEMPELN“ (braun); Knopf wird zu „Heute wieder stempeln“; großer Stempeln-Knopf bleibt benutzbar. Geplantes Stempeln bleibt ohne Bestätigung (Christof: A). Einziges automatisches Stempeln = Plan; alles andere nur auf Tipp.
- Hinweis: neue Cloud-Umgebung hatte kein Maven (429) → `logik`-Tests liefen nur in der CI.

Umgesetzt 19.11. (Christof: „1a 2a, immer anzeigen … bauen“) – **5.6** (App + Skripte, kein Makro-Import):
- Morgens (heute noch nicht gestempelt, Arbeitstag) holt die App **beim Öffnen** einmal den Standort (`PRIORITY_BALANCED_POWER_ACCURACY`, höchstens alle 3 min, nur solange offen) und vergleicht mit `orte.txt` (`ortFuer`, Haversine, Radius wie `wahl()`); Knopf + Band zeigen „Einstempeln · HOME OFFICE (Name)“ / „Ort unbekannt – nächster: X, 12 km (du wählst)“.
- Tippen: Ort sicher (im Radius, Genauigkeit ≤ 500 m) → sofort; sonst Auswahl „Wo bist du? HOME OFFICE / HUB / SUR SITE / Abbrechen“. Die App schreibt `knopf.txt` (`K_TYP`, `K_NAME`, `K_ZEIT`, gilt 5 min) und löscht `vorschlag.txt`; `wahl EIN` nimmt `K_TYP` vor dem GPS (nur ohne `Z_ORT`); ende.sh löscht `knopf.txt`. Ausstempeln/nach der Pause unverändert (Knopf vom Morgen).

Umgesetzt 17.11. (Christof: „a … jetzt bauen“) – **5.5** (Skripte; App nur Nummer):
- Stempel-Tab schließen: `ende.sh` ruft vor `zurueck` `tab_zu` (kopf.sh): bis zu 4× `KEYCODE_BACK`, nur solange `chrome_vorne` (dumpsys window mCurrentFocus/mFocusedApp enthält com.android.chrome). Ungetestet am Pixel: schließt Chrome den wiederverwendeten Tab wirklich? Sonst Variante b (Custom Tab, Makro-Import).

Umgesetzt 17.11. (Christof: „jetzt bauen“) – **5.4** (App; Skripte nur Nummer):
- Mittagspause-Erinnerung je nach Knopf vom Einstempeln: Home Office **12:15** (`E_MITTAG_HO`, `Regeln.MITTAG_HO`), HUB/SUR SITE **11:45** (`E_MITTAG`); beide in den Einstellungen änderbar (`Einstellungen.mittagFuer`).

Umgesetzt 16.11. (Christof: „b … Bau diese Sachen jetzt“) – **5.3** (App + Skripte, kein Makro-Import):
- Skripte speichern alle Buchungen des Tages: `Z_ZEITEN='07:59 12:03 12:39'` (aus `LISTE` in `stand()`, haupt.sh gibt `A_LISTE` weiter, angenommener Stand hängt die Tippzeit an).
- App-Tabelle: **Angefangen** (erste Buchung), **Pause** (läuft seit … / gemacht … min (12:03–12:39) / geplant), Soll, Bereits, Fehlt, Schluss; „wenn du durcharbeitest“ weg; Zeile „Buchungen heute: 07:59 – 12:03 · 12:39 – jetzt“; grünes Band zeigt „· Schluss 16:54“.

Umgesetzt 16.11. (Christof: „c … jetzt bauen“) – **5.2** (App + Skripte, kein Makro-Import):
- **Handy-Ansicht** („n'est pas optimisée“, Ursache 16.11.: Android-Desktop-Modus, nur Chrome-Neustart half): `seite_art` → `SEITE=mobil`; `pruef.sh` beendet einmal pro Lauf Chrome (`am force-stop com.android.chrome`, Merker `lauf/chrome-neu.txt`) und öffnet die Seite neu; bleibt es so → ⚠-Meldung „Beenden erzwingen“ (ende.sh).
- Titel „Stempeln“ oben in der App entfernt.
- **Aufwecken:** start.sh weckt den Bildschirm jetzt immer (vorher nur, wenn „gesperrt“ erkannt wurde); Sperr-Erkennung um `mKeyguardShowing`/`keyguardShowing` erweitert. Entsperren mit PIN geht nicht automatisch (Sicherheit) – Gesichtserkennung oder „Entsperrt lassen“ mit vertrauenswürdigem Gerät.

Umgesetzt 13.11. (Christof: „Neue version“) – **5.1** (App + Skripte, Skripte nur Nummer):
- Farbiges **Status-Band** ganz oben: EINGESTEMPELT (grün), PAUSE (orange, seit … min / vorbei um …), AUSGESTEMPELT (rot), FEIERABEND (dunkelgrün), NOCH NICHT EINGESTEMPELT (blaugrau), URLAUB (lila), FREI (grau).
- **Plan** als hellblaue Zeile oben mit rotem Knopf „Plan löschen“.
- Alte Makros (Wächter, Spaeter, Frei, Heute nicht, v4.x) können weg; „Stempeln Update“ nur ausschalten (enthält Orte).

Umgesetzt 13.11. (Christof: „a, bauen“) – **5.0** (App, Skripte, Makros):
- Gemeinsame Version (siehe 1.), Makros umbenannt „Stempeln“ / „Stempeln Stand“ (GUID 744110150000 / 744110160000, sonst = v4.3-Hülle), App zeigt „Version: App · Skripte · Makros“ + Warnknöpfe.
- Planen „in 35 min“; jedes Stempeln (App-Knopf, Erinnerung, Plan) löscht den Plan (`Steuerung.makro`); Pause läuft = orange Zeile oben; Plan-Hinweis auf derselben Meldung (ID_LAUF).
- Nicht gemacht: Standort von der App (Log 13.11.: GPS 1,5 s parallel zur Wartezeit, bringt nichts).
- Befund 13.11. (MacroDroid-Log): auf dem Handy liefen noch v4.2 (erste Prüfung erst nach ~22 s, am Ende „Startbildschirm“ → App kam nicht nach vorn).

Umgesetzt 12.11. abends (Christof: „Bauen“) – App v0.3.0 + Skripte v4.7, **kein Makro-Import**:
- **Einstellungen** (Knopf „Einstellungen“): Datei `Download/stempeln/einstellungen.txt` (`logik/Einstellungen.kt`, `E_SOLL='2000-01-01=08:25,…'` mit „gültig ab“, `E_ENDE`, `E_PAUSE_KURZ/SS`, `E_HO_TAGE` (ISO-Ziffern, 25 = Di+Fr), `E_START_HO/BUERO`, `E_MITTAG`, `E_WDH`, `E_ABEND`); App legt sie mit den heutigen Werten an; Wächter/Anzeige nehmen `Lage.e`; Skripte laden sie in `kopf.sh` (`soll_am`, `pause_fuer`).
- **Pause** in der Statuskarte: „Pause läuft seit … min · geplant …, vorbei um …“ / „Pause gemacht: … min“ (`Z_PAUSE` in zustand.txt, neu von ende.sh) / „Pause geplant: … min“.
- **Zähler** „Noch Arbeitstage“ bis zum letzten Arbeitstag (Mo–Fr ohne VD-Feiertage, Urlaub zählt mit, heute zählt mit; 12.11.2026 → 395).
- **Großer Knopf** zeigt, was er tut: „Ausstempeln · HUB“, „Einstempeln · SUR SITE (Le Brassus)“, morgens ohne Ortszone „Einstempeln · Ort per Standort“ (`Anzeige.naechstes`).
- **Meldungen mit Ton:** Skripte rufen `note … ART` → `am broadcast … MELDUNG --es art --es text` → App zeigt eine Meldung (ID 4740, wird ersetzt): fortschritt (still), hinweis (Standardton), ok (Kanal „Geklappt“, `res/raw/geklappt.wav`, kurz hell), problem (Kanal „Problem“, `res/raw/problem.wav`, drei tiefe Töne, starke Vibration). App antwortet mit resultCode 7; fehlt `result=7` in der am-Ausgabe → Shell-Meldung wie früher (Rückfall). Problem = nicht nachgeprüft, schon gestempelt/nichts getippt, Seite nicht erreicht, unbekannter Ort.

Umgesetzt 12.11. (Christof: „Setze das alles jetzt um“):
- Makros v4.3: erste Prüfung nach ~5 s, bis zu 8 Runden „Bildschirm lesen → `pruef.sh` (R=1..8) → Agenda da?“; **Wartezeiten stehen in `pruef.sh`** (falsche Seite/gesperrt → sofort neu öffnen + 5 s, ohne Adresse erst ab Runde 3, höchstens 3× neu; lädt noch → 2 s), nach dem Tipp wartet `haupt.sh` 3 s. Kein „Startbildschirm“ mehr: `ende.sh` ruft `zurueck` → **App Stempeln kommt nach jedem Lauf nach vorn**.
- App v0.2.0: Status mit Fortschrittsbalken, Zeilen Arbeitszeit Soll / Bereits gearbeitet / Fehlt noch / Voraussichtlich Schluss (+ Erklärung, `logik/Anzeige.kt`, Pause 30/45 min eingerechnet), „Überstunden“ (= Saldo bis gestern) mit Arbeitstagen zu 8 h 25; Heures du jour, Rattrapage (= Urlaubs-Ansparminuten, egal), HS ausgeblendet; Planen +15/+30/+45 min/+1 h/17:00/17:30/Uhrzeit, Knopf „Zurück“; Urlaub: erster + **letzter Urlaubstag** mit Hinweis, Status zeigt Urlaub und „geht wieder los am …“; Meldungen verschwinden nach 60 s; Umlaute; Inhalt nicht mehr unter der Statusleiste.

## 4. Offen / zu testen (Pixel)
000000000000. 5.8 (17.12.): App + Skripte aktualisieren, Makros „Stempeln-5.8“ + „Stempeln-Stand-5.8“ importieren, alte löschen. Prüfen: Laufzeit (~10–15 s?), Protokoll teilen, Nachlesen.
00000000000. 5.7 (8.12.): App + Skripte aktualisieren; „Heute nicht stempeln" tippen → Band, keine Erinnerung; nochmal tippen → wieder an.
0000000000. 5.6 (19.11.): morgens App öffnen → Knopf zeigt Ort? Unbekannter Ort → Auswahl → richtig gestempelt?
000000000. 5.5 (17.11.): App + Skripte aktualisieren; nach Stempeln/Stand: ist der Stempel-Tab in Chrome weg? (Tab-Übersicht)
00000000. 5.4 (17.11.): App + Skripte aktualisieren; Home Office: Mittag-Erinnerung erst 12:15.
0000000. 5.3 (16.11.): App + Skripte aktualisieren, dann einmal „Stand lesen“ (erst danach gibt es `Z_ZEITEN`).
000000. 5.2 (16.11.): App + Skripte aktualisieren. Prüfen: geplantes Stempeln mit Handy in der Tasche → Bildschirm geht an?
00000. 5.1 (13.11.): App aktualisieren + Skripte aktualisieren (kein Makro-Import). Status-Band und „Plan löschen“ prüfen.
0000. 5.0 (13.11.): App aktualisieren, Skripte aktualisieren, Makros „Stempeln-5.0“ + „Stempeln-Stand-5.0“ importieren, alle alten Stempel-Makros löschen. Prüfen: Dauer (~15–25 s?), App kommt zurück, eine Meldung, Plan verschwindet nach Stempeln, Pause orange, unten „Version: App 5.0 · Skripte 5.0 · Makros 5.0“.
000. v0.3.0 / v4.7 (12.11.): App aktualisieren (Knopf), dann Skripte aktualisieren, Einstellungen prüfen. Prüfen: Ton „geklappt“/„Problem“ kommt, keine doppelte Meldung (sonst liefert `am broadcast` kein result=7 → Rückfall), Knopf-Text, Pause, Zähler 395.
00. ✅ 12.11.2026 „Klappt alles“: v0.2.1 / v4.6 / v4.3: Secrets gesetzt, v0.2.1 = erste fest signierte Version → einmal alte App deinstallieren, v0.2.1 installieren, Rechte neu (danach Updates per Knopf), Skripte aktualisieren, Makros v4.3 importieren, v4.2 löschen. Prüfen: Startseite wird schnell erkannt? App kommt nach Stempeln/Stand zurück? Anzeige verständlich?
0. ✅ 12.11.2026: App v0.1.0 läuft, Import Stempeln/Stand v4.2 ok, „Stand lesen“ aus der App startet MacroDroid, Konto (Saldo 13:25, Rattrapage 71:40) kommt in der App an, Skripte v4.5, Shizuku erkannt.
1. App v0.1.0 installieren, Rechte (Dateien, Benachrichtigungen, Standort „immer“), Skripte v4.5 laden, Makros v4.2 importieren, alte Makros (Wächter, Spaeter, Frei, Heute nicht, Update, Stempeln/Stand v4.1) löschen.
2. Knopf Stempeln/Stand lesen startet MacroDroid? Kommt der neue Stand in der App an (Broadcast aus ende.sh)? Konto-Werte richtig?
3. Morgens: Ortszonen-Erinnerung zu Hause / im Büro; Mittag, Pause, 8 h 25; Planen; Urlaub.
4. Geschichte bis v4.4: `TAGEBUCH.md` (aus cupra-ziel).
