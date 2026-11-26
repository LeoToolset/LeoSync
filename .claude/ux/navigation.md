# Navigation durch LeoSync (UX und QA)

Wegbeschreibungen zu Zielfenstern der App für **blinde Navigation** per adb: Wer der Beschreibung folgt, braucht keine Screenshots, um sich zurechtzufinden. Pflege: UX-Specialist **und** QA & Testing (Pflicht für beide). Hier stehen nur Wegbeschreibungen, keine anderen Informationen.

Start-Intent: `ch.leo.sync.debug/com.sync2pc.app.ui.MainActivity`

## Regeln (diesen Kopf einmal je Sitzung lesen)
0. **Zuerst das Skript (spart die meisten Tokens):** `powershell -NoProfile -ExecutionPolicy Bypass -File tools\navigiere.ps1 -Ziel "<Teil der Überschrift>"` erkennt das aktuelle Fenster, wählt den kürzesten bekannten Weg im Wegnetz (Regel 10), prüft jeden Übergang, plant bei Abweichung neu und meldet nur «angekommen» (mit Weg) oder «NICHT angekommen» mit kompakter Diagnose (wo die App steht, sichtbare Texte) (`-Geraet <Seriennummer>` bei mehreren Geräten; Übersicht `-Liste`; Schritte ansehen `-Trockenlauf`). Abschnitt und Dump dann nicht lesen. Nur wenn der Abschnitt keine Weg-Zeile hat oder das Skript scheitert: nach den Regeln 1–9 von Hand und danach Regel 10.
1. **Nicht vollständig einlesen:** den Abschnitt des Zielfensters per Grep nach seiner Überschrift suchen und nur diesen lesen.
2. **Ausgangslage einmal je Sitzung bestimmen:** Gerät/AVD und Auflösung (`adb shell wm size`) sowie Schriftgrösse (`adb shell settings get system font_scale`). Koordinaten gelten nur für Gerät **und** Schriftgrösse; Hell/Dunkel ändert sie nicht. Schriftgrösse wechseln: `adb shell settings put system font_scale <1.0|1.5|2.0>`; die App startet dabei neu, jeder Weg beginnt danach wieder auf der Startseite.
3. **Blind folgen:** Stehen Koordinaten für das aktuelle Gerät und die aktuelle Schriftgrösse da, die Schritte ohne Screenshot ausführen (`adb shell input tap x y`, Scrollen mit `adb shell input swipe x1 y1 x2 y2 300`).
4. **Ankunft billig prüfen:** nach dem letzten Schritt `uiautomator dump` und nur nach dem **Prüftext** des Zielfensters suchen (z. B. `Select-String`). Ein Screenshot nur, wenn diese Prüfung fehlschlägt oder ohnehin ein visueller Test ansteht.
5. **Fehlt etwas, sofort ergänzen:** Fehlen Koordinaten für die aktuelle Schriftgrösse, den Weg per uiautomator ermitteln (Mittelpunkt der `bounds`) und im selben Abschnitt ergänzen. Stimmt ein Schritt nicht mehr, nur diesen korrigieren und «Stand» aktualisieren. Fehlt ein Zielfenster, einen neuen Abschnitt nach dem Aufbau unten anlegen. Jeder neu ermittelte Weg wird vor Ende des Auftrags eingetragen.
6. Wer gleichzeitig mit einer anderen Rolle arbeitet: vor dem Eintragen den Abschnitt neu lesen und nur den eigenen Schritt ändern.
7. **Systemdialoge und Ordnerauswahlen** (Dateiauswahl, «Ordner wählen», Speichern-Dialog) nur bis zum Einstieg dokumentieren (wie man sie öffnet, woran man sie erkennt), nie deren Inhalt, Ordner oder Dateien.
8. **Scrollen:** «Wischer» = `swipe 30 1900 30 600 300` (am linken Rand, damit keine Schaltfläche getroffen wird); auf der Startseite «Ende» = 2× `swipe 540 1900 540 400 300`. Nach einem Fling schwanken Positionen um bis zu 200 px: bei Werten mit «ca.» die Karte kurz per uiautomator bestätigen.
9. **Ganz nach unten (Langwischer, 0.20.14, Medium_Phone_API_37.0, 1080x2400):** `swipe 30 2100 30 250 150` (Start bei y ≤ 2100, sonst trifft der Wischer die untere Leiste «Abbrechen/Speichern» und scrollt nicht; 150 ms gibt Schwung). Profil-Editor: 2× statt bisher 4 bis 8 kurze Wischer, Startseite: 2×, Einstellungsseiten meist 1×. Nie blind eine feste Zahl wischen, sondern nach jedem Wischer 1 s warten und abbrechen, sobald der uiautomator-Dump unverändert ist (Seitenende). Zu einem Element: Abstand zum Zielpunkt als Wischlänge (bis 1800 px) statt vieler kurzer Wischer. Umschalten von hell/dunkel (`cmd uimode night yes|no`) und Sprache (`cmd locale set-app-locales <Paket> --locales de|en`) behält Seite und Position, kein erneutes Öffnen und Navigieren nötig.
10. **Wegnetz pflegen** (Pflicht nach jedem Weg von Hand): Jeder Abschnitt ist ein Fenster mit drei Zeilen: `Erkennung: <Auswahl> …` (woran das Fenster im Dump erkannt wird; eine genügt), `Von: <Fenster>` bzw. `Von: Start` (App frisch gestartet) und `Weg: <Schritt> | …` (nur der Übergang vom Von-Fenster hierher; der Rückweg `zurueck` ist implizit). Danach mit `navigiere.ps1 -Ziel …` bestätigen; `-Liste` meldet Lücken im Netz. **Auswahl** in dieser Reihenfolge: `#resource-id` (Compose: `testTag`, unabhängig von Sprache, Schrift und Gerät) · `«Text|Alternative»` (Text oder Beschreibung, DE und EN als Alternativen) · Koordinaten nur, wenn beides fehlt (`tippe x,y` bzw. `tippe 1.0=x,y 1.5=x,y 2.0=x,y`). Schritte: `tippe <Auswahl>` · `wische`, `wische lang`, `wische bis <Auswahl>` · `zurueck` · `warte [s]` · `shell <adb-shell-Befehl>` · `start` · `pruefe <Auswahl>`. Ältere Zeilen `Weg: start | … | pruefe «…»` gelten weiter (Von: Start). Die beschreibenden Schritte bleiben für Menschen und Sonderfälle stehen.

## Aufbau eines Abschnitts

```text
## <Name des Zielfensters>
Stand: <App-Version> · Gerät: <AVD> (<Breite>x<Höhe>)
Erkennung: #<resource-id> «<Prüftext DE>|<Prüftext EN>»
Von: <Ausgangsfenster> | Start
Weg: tippe #<resource-id> | tippe «<Element DE>|<Element EN>»
1. Start: Startseite
2. <Element> antippen (Scrollposition) – Schrift 1,0: x=…, y=… · 1,5: x=…, y=… · 2,0: x=…, y=…
3. <Element> antippen – Schrift 1,0: x=…, y=… · 1,5: ? · 2,0: ? -> Zielfenster (Prüftext: «<Text, der nur im Zielfenster steht>»)
```
Unbekannte Werte mit «?» kennzeichnen, nie raten. Ältere Abschnitte ohne Gerät oder Schriftgrösse: Koordinaten bei der nächsten Benutzung einmal per uiautomator bestätigen und dann im neuen Aufbau ergänzen.

---

## Startseite: «Sync» / «Start anyway» (Achtung vor dem Antippen)
Stand: 0.27.0 · Gerät: Medium_Phone_API_37.0 (1080x2400)
1. «Sync» und der Dialog «First sync» -> «Start anyway» starten **alle aktiven Profile**, auch solche mit echten Netzadressen. Vorher (nach Profilexport) alle Profile deaktivieren, die nicht auf eine freigegebene Testfreigabe zeigen; für ein einzelnes neues Testprofil nicht verwenden, solange andere aktiv sind

## Startseite: Meldung «PC nicht erreichbar» mit «PC neu suchen»
Stand: 0.27.0 · Gerät: LeoSync_API35 (1080x2400, EN, Schrift 1,0)
1. Start: Startseite -> Meldungskarte, mit «Next message»/«Previous message» (Text per uiautomator) blättern bis «PC not reachable – <Adresse>» (erscheint erst nach mindestens einem Tag ohne Verbindung)
2. «Find PC again» antippen -> Suchdialog (Prüftext «Find PC again»; ohne Treffer «Search again» und «Close»)

## Kopfzeile der Startseite (Pause, Statistik, Verlauf, Einstellungen)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite (`am start -n ch.leo.sync.debug/com.sync2pc.app.ui.MainActivity`; Release `ch.leo.sync`; bis 0.18.x: `com.sync2pc.app`); die vier Symbole liegen bei jeder Schriftgrösse auf y=171
2. Pause x=607 · Statistik x=739 · Verlauf x=871 · Einstellungen x=1003 (Schrift 1,0 · 1,5 · 2,0 identisch)
3. Prüftexte: Pause «Wie lange pausieren?» · Statistik «Pro Jahr» · Verlauf «Übertragungen» · Einstellungen (Menü) «Benachrichtigungen»

## Pause (Startseite)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite -> Pausensymbol oben (x=607 y=171) -> Dialog (Prüftext: «Wie lange pausieren?»)
2. «Abbrechen» – Schrift 1,0: x=530, y=1644 · 1,5: x=381, y=1894 · 2,0: x=705, y=2008
3. Nur 1,0: «1 h» x=236 y=873 · «Für immer» x=420 y=1225 · «Pausieren» x=795 y=1643; 1,5 und 2,0: ? (nicht benötigt, bei Bedarf per uiautomator)
4. Achtung: Bei aktiver Pause öffnet dasselbe Symbol («▶») nicht den Dialog, sondern hebt die Pause auf

## Statistik
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite
2. Symbol «Statistik» (x=739 y=171, alle Schriftgrössen) antippen -> Statistik (Prüftext: «Pro Jahr»)

## Verlauf (Protokoll)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite
2. Symbol «Verlauf» (x=871 y=171, alle Schriftgrössen) antippen, oder per Intent `am start -n ch.leo.sync.debug/com.sync2pc.app.ui.MainActivity --es open log` -> Verlauf (Prüftext: «Übertragungen»)
3. Achtung: das Papierkorbsymbol rechts daneben (x=1003 y=171) öffnet «Gesamten Verlauf löschen?»

## Verlauf löschen (Dialog)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite -> «Verlauf» (x=871 y=171)
2. Papierkorbsymbol oben rechts (x=1003 y=171) -> Dialog (Prüftext: «Gesamten Verlauf löschen?»)
3. «Abbrechen» – Schrift 1,0: x=436, y=1368 · 1,5: x=736, y=1660 · 2,0: x=705, y=1752
4. «Verlauf löschen» (löscht wirklich) – 1,0: x=748, y=1368 · 1,5: ? · 2,0: x=626, y=1572

## Einstellungen: Eintragsliste (seit 0.19.0 ohne «Updates»)
Stand: 0.19.7 · Gerät: Medium_Phone_API_37.0 (1080x2400, Sprache EN, Schrift 1,0)
1. Start: Startseite -> Zahnrad (x=1006 y=148) -> Liste (Prüftext «Notifications»): Notifications y=294 · Transfer y=420 · App permissions y=546 · Language & backup y=672 · Diagnostics y=798 · Help & product page y=924 (x≈800) – **bis 0.21.x**; ab 0.22.0 siehe Abschnitt «Einstellungen ab 0.22.0» unten
2. «Transfer»: Schalter «Also sync over mobile data or VPN» x=928 y=1096 (nach 2× Rückwisch `swipe 30 700 30 1900 300` ganz oben); Schalterzustand per Pixel (78,94,139 = an)
3. Der Weg «Updates» entfällt (Play-only-Build); `--es open update` hat keine Wirkung

## Neues Profil: Ordnerwahl auf dem Handy (Systemdialog) und Ziel (EN, 1080x2400, Schrift 1,0)
Stand: 0.19.7 · Gerät: Medium_Phone_API_37.0 (1080x2400)
1. Startseite «Create first profile» (nach «Set up fresh») -> «Sync a folder» (x=244 y=806) -> «Next» (x=936 y=980) -> «Choose folder…» (x=273 y=770); Systemdialog «Can’t use this folder» = Speicherwurzel: «Download» (x=757 y=1152), Zielordner antippen, «USE THIS FOLDER» (x=540 y=2274), «ALLOW» (x=879 y=1336); Zeilenhöhen im Dialog wechseln, Ordnername per uiautomator suchen
2. Schritt 3: Freigabepfad-Feld x=540 y=780 (Backslashes bei `input text`: `\\\\127.0.0.1\\QA\\Ordner`, Feld leeren mit `input keycombination KEYCODE_CTRL_LEFT KEYCODE_A` + DEL), Benutzer y=1106, Passwort y=1295, Tastatur mit Zurück schliessen (nie Zurück doppelt), «Test connection» x=278 y=1904; «Next» erst nach 1× Wischer sichtbar (x=936 y=2232)
3. Schritt 4 «Both ways» x=313 y=1352, «Apply deletions»-Schalter x=928 y=1541 (Schritt 4 nach Wischer; Position per uiautomator bestätigen); Schritt 5 «Save» x=935 y=1274; Dialog «Profile saved»: «Later» x=540 y=1374

## Einstellungen ab 0.22.0 (Menü, «Sprache & Farben», «Diagnose & Sicherung», Heimatland)
Stand: 0.23.0 · Gerät: LeoSync_API35 (1080x2400, EN, Schrift 1,0; Menü auf API 29 (1080x2280) gleich, y ca. 24 px höher)
1. Start: Startseite -> Zahnrad (x=1006 y=210 auf 2400er Höhe, bei leerer Startseite; sonst x=1003 y=171/148 je nach Gerät) -> Menü (Prüftext «Notifications»/«Benachrichtigungen»): Notifications y=360 · Transfer y=486 · App permissions y=612 · Language & colours y=737 · Diagnostics & backup y=863 · Help & product page y=989 (x≈800). Das Menü ist ein Aufklappmenü, Zurück-Pfeil der Unterseite (x=77 y=211) führt zur Startseite
2. «Language & colours» (Prüftexte «Country folders», «System colours (Android 12+)»; DE «Sprache & Farben», «Länderordner»): Karten Sprache · Länderordner · Farben. Heimatland-Feld x=540 y=1200 (Land gesetzt, 1,0) -> Auswahldialog (Prüftext «Choose home country»/«Heimatland wählen»): Suchfeld x=540 y=410, «No home country» y≈548, Treffer der Suche erscheint bei y≈885 (Dialog rutscht mit Tastatur nach oben), «Cancel» x=700 y≈2204 ohne Suche. Wertwechsel mit vorhandenem Länder-Fotoprofil -> Dialog «Change home country?» (Abbrechen x=598 y≈1614, «Change» x=812)
3. Farben: «LeoSync design» x=500 y=1797 · «System colours» x=500 y=1925 (Zeilen rutschen um ca. 100 px, sobald der Hinweis «Mehr dazu» unter dem Heimatland steht); wirkt sofort ohne Neustart. Auf Android 10/11 (API 29) fehlt «System colours»
4. «Diagnostics & backup» (Prüftext «Backup», «Beta / Diagnostics»): «Export…» x=540 y=674 · «Import…» x=540 y=821 · «More» x=123 y=1246
5. Profilassistent Fotoprofil (EN, Schrift 1,0, API 35): Startseite «Create first profile» x=295 y=1757 -> «Back up photos & videos» x=300 y=520 -> «Next» x=936 y=1045 -> «Add folder…» x=244 y=1023 (Systemdialog, «USE THIS FOLDER» x=540 y=2274, «ALLOW» x=879 y=1388) -> «Next» x=936 y=1825; Schritt 3: Freigabefelder nur bei geschlossener Tastatur antippen (Tastatur zuerst mit Zurück schliessen), Pfad x=540 y=855, «Test connection» x=278 y=1969, ein Wischer `swipe 30 2100 30 600 600` zeigt die Karte «Folder structure» mit dem Heimatland-Pflichtblock (nur wenn Heimatland nicht gesetzt: Feld «Choose…» x=540 y=1810; «Next» x=936 y=2232 weist ohne Wahl ab)
6. Snackbar-Test: Profil bearbeiten -> ans Ende -> «Maintenance» aufklappen -> «Delete profile» -> «Delete» (x=812 y=1406) -> Snackbar «Profile … deleted» mit «Undo» (x=950 y=2237) unten rechts; sie verschwindet nach wenigen Sekunden

## Papierkorb
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite
2. Ganz nach unten (2× `swipe 540 1900 540 400 300`)
3. «Papierkorb» antippen – Schrift 1,0: x=313, y=1844 · 1,5: x=366, y=1696 · 2,0: x=398, y=1512 -> Papierkorb (Prüftext: «Welchen Papierkorb möchtest du öffnen?»)

## Speicher freigeben
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite
2. Ganz nach unten (2× `swipe 540 1900 540 400 300`)
3. «Speicher freigeben» antippen – Schrift 1,0: x=379, y=1584 · 1,5: x=472, y=1360 · 2,0: x=528, y=1028 -> Speicher freigeben (Prüftext: «Verschiebt Fotos und Videos»)

## Profil bearbeiten
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite
2. Profilkarte antippen, hier «Folder» (Schrift 1,0: ohne Wischen x=498, y=2116 · 1,5: nach 1 kurzem Wisch `swipe 30 1900 30 1000 300` ca. x=498, y=1050 · 2,0: nach 1 kurzem Wisch ca. x=498, y=1660–1890, per uiautomator bestätigen) -> Profil bearbeiten (Prüftext: «Profilname»)
3. Zurück: Pfeil oben links (x=77 y=171, alle Schriftgrössen); ohne Änderungen kommt keine Rückfrage

## Profil bearbeiten: Karten am Formularende (Filter, Schutzbremse, Wartung)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Profil bearbeiten (siehe oben), danach ans Formularende (2× Langwischer, Regel 9; früher 8× Wischer; Wartung noch zugeklappt)
2. «Filter (optional)» (zugeklappt) – Schrift 1,0: x=507, y=772 · 1,5: x=507, y=340 · 2,0: nach 1 kurzem Rückwisch `swipe 30 700 30 1500 300`: x=507, y=1003
3. «Schutzbremse (optional)» – 1,0: x=507, y=1025 · 1,5: x=507, y=710 · 2,0: x=507, y=308
4. «Wartung» – 1,0: x=507, y=1729 · 1,5: x=507, y=1670 · 2,0: x=507, y=1513 (Prüftext nach Aufklappen: «Profil löschen»)
5. Aufgeklappter Filter (nur 1,0): «Nur diese Dateien» x=314 y=926 · «Diese Dateien ausschliessen» x=425 y=1124 (Prüftext: «Mehrere Muster mit Komma»); 1,5 und 2,0: ?

## Profil bearbeiten: Richtung und Änderungen
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Profil bearbeiten, ans Formularende (2× Langwischer, Regel 9; früher 8× Wischer), dann Rückwisch `swipe 30 700 30 1900 300` – 1,0: 1×, 1,5: 2×, 2,0: 3×
2. Kartentitel «Richtung und Änderungen» – Schrift 1,0: x=352, y=655 · 1,5: x=466, y=1318 · 2,0: x=540, y=1330 (Prüftext: «In welche Richtung wird abgeglichen?»)
3. Radiobutton «Handy → PC» – 1,0: x=350, y=842 · 1,5: x=408, y=1542 · 2,0: x=452, y=1732
4. Radiobutton «Beidseitig» – 1,0: x=322, y=1150 · 1,5: x=368, y=1850 · 2,0: ? (liegt unter dem sichtbaren Bereich, ein weiterer kurzer Wisch nötig)
5. Speichern: Haken oben rechts (x=1003 y=171) nach einer Änderung -> Dialog «Änderung bestätigen» (Koordinaten der Dialogtasten: ?, nicht ausgelöst, um das Profil nicht zu ändern)

## Profil bearbeiten: WLAN-Karte, PC-Kennung, Verschlüsselung, Verbindung testen
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Profil bearbeiten (siehe oben); Reihenfolge von oben: Allgemein, Ordner auf dem Handy, Ziel (Freigabe, Benutzer, Passwort, «Verbindung testen»), PC-Kennung, Verschlüsselung (einklappbar), «WLAN (automatische Synchronisierung)» mit rotem Hinweis, Richtung und Änderungen, Filter, Schutzbremse, Wartung
2. «PC-Kennung» (Prüftext «PC-Kennung»): Schrift 1,5 nach Formularende und 3× Rückwisch x=269, y=1280; 1,0 und 2,0: ? (per uiautomator suchen)
3. Wischen am linken Rand (x=30), damit keine Schaltfläche getroffen wird; auf der Startseite löst ein Wisch über «Synchronisieren» sonst den Dialog «Erste Synchronisierung» aus

## Profil löschen (Dialog)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Profil bearbeiten, ans Formularende (2× Langwischer, Regel 9; früher 8× Wischer), «Wartung» antippen (Koordinaten siehe «Karten am Formularende»)
2. Danach bei 1,0 und 1,5 1×, bei 2,0 3× Wischer; «Profil löschen» antippen – Schrift 1,0: x=359, y=1806 · 1,5: x=426, y=1806 · 2,0: x=466, y=1784 -> Dialog (Prüftext: «Profil löschen?»)
3. «Abbrechen» – 1,0: x=556, y=1298 · 1,5: x=421, y=1440 · 2,0: x=705, y=1636
4. «Löschen» (löscht wirklich; der Dialog nennt den Profilnamen nicht, vorher oben im Formular den Namen prüfen) – 1,0: x=808, y=1298 · 1,5: x=768, y=1440 · 2,0: x=743, y=1456
5. «Abgleichstand zurücksetzen» (daneben in «Wartung», selbe Scrollposition) – 1,0: x=395, y=1542 · 1,5: x=532, y=1432 · 2,0: x=540, y=1189

## Neues Profil (Assistent)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite
2. «Profil hinzufügen» (rechts neben «Profile») – Schrift 1,0: x=858, y=1514 · 1,5: x=776, y=1628 · 2,0: x=726, y=1772 -> Typwahl (Prüftext: «Was möchtest du synchronisieren?»)
3. «Ordner synchronisieren» – 1,0: x=360, y=914 · 1,5: x=476, y=1286 · 2,0: x=540, y=1833 -> Assistent (Prüftext: «Schritt 1 von 6: Profilname»); «Fotos & Videos sichern» liegt darüber (1,0: y=490)
4. Namensfeld antippen (Schritt 1) – 1,0: x=540, y=743 · 1,5: x=540, y=1037 · 2,0: x=540, y=1149; Name mit `adb shell input text <Name>`, danach `input keyevent 111` (Tastatur schliessen); Achtung: das Feld ist mit «Ordner» vorbelegt, getippter Text wird angehängt (Profilname «Ordner<Text>»)
5. «Weiter» (Schritt 1) – 1,0: x=916, y=1084 · 1,5: x=884, y=1468 · 2,0: x=864, y=1740 -> Schritt 2 (Prüftext: «Schritt 2 von 6: Quelle»)
6. «Ordner wählen…» (Schritt 2) – 1,0: x=290, y=876 · 1,5: x=368, y=1138 · 2,0: x=416, y=1376 -> Systemdialog (Prüftext: «Show roots»; weiter nicht beschrieben)
7. Verlassen ohne Speichern: Systemtaste Zurück 1× je Schritt, im Schritt 1 nochmals -> Dialog «Änderungen speichern?» (Prüftext); «Verwerfen» – 1,0: x=540, y=1270 · 1,5: x=540, y=1404 · 2,0: x=540, y=1456 (1,0: «Speichern» x=540 y=1138, «Abbrechen» x=540 y=1402)
8. Hinweis Test: «Zugangsdaten übernehmen…» in Schritt 3 füllt Benutzer, Passwort und Domäne aus einem vorhandenen Profil und den Pfad, wenn er leer ist

## Assistent: Schritt Filter und Schutzbremse
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Neues Profil (Assistent) bis Schritt 2; Schritt 2 verlangt einen Ordner (nur Einstieg der Auswahl dokumentiert); die folgenden Schritte nur bei Schrift 1,0 gemessen, 1,5 und 2,0: ? (Grund: erst nach Ordnerauswahl erreichbar)
2. Schritt 3 «Ziel»: «Zugangsdaten übernehmen…» (1,0: x=401, y=864), danach ans Seitenende (1× Wischer): «Weiter» x=916, y=2038 (Prüftext: «Schritt 3 von 6: Ziel»)
3. Schritt 4 (Optionen, Papierkorb-Tage, Prüfintervall): ans Seitenende (4× Wischer), «Weiter» x=916, y=2038 (Prüftext: «Papierkorb leeren nach … Tagen»)
4. Schritt 5 «Filter (optional)»: «Weiter» x=592, y=1404 · «Speichern» x=885, y=1404 (Prüftext: «Schritt 5 von 6: Filter (optional)»)
5. Schritt 6 «Schutzbremse (optional)»: «Speichern» x=885, y=1240 · «Zurück» x=170, y=1240 · Haken oben rechts x=1003, y=171 (Prüftext: «Schritt 6 von 6: Schutzbremse (optional)»)

## Profil testweise anlegen und löschen
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Anlegen: siehe «Neues Profil (Assistent)» und «Assistent: Schritt Filter und Schutzbremse»; vorher Sicherung exportieren (Pflicht). Schritt 3: unerreichbarer Host z. B. \\<IP>\Fotos für «PC nicht erreichbar»; Schritt 5 oder 6 «Speichern» -> Dialog «Profil gespeichert» (Koordinaten: ?, nicht ausgelöst, um keine Testprofile zu erzeugen)
2. Löschen: Profilkarte -> ganz nach oben scrollen und Namen prüfen -> ganz nach unten, «Wartung» -> «Profil löschen» -> «Löschen»: Koordinaten siehe «Profil löschen (Dialog)»

## Sicherung exportieren (Dialog)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite -> Zahnrad (x=1003 y=171) -> «Sprache & Sicherung» (Schrift 1,0: x=860, y=722 · 1,5: x=758, y=722 · 2,0: x=697, y=722; Prüftext: «Länderordner») – **ab 0.22.0 veraltet:** Export/Import liegen auf «Diagnose & Sicherung» (Prüftext «Sicherung», Koordinaten siehe «Einstellungen ab 0.22.0»; Position der Schaltflächen auf der neuen Seite beim nächsten Einsatz eintragen)
2. «Exportieren…» – Schrift 1,0: x=540, y=1910 (ohne Wischer) · 1,5: x=540, y=1840 (nach 1 Wischer) · 2,0: x=540, y=1818 (nach 1 Wischer) -> Dialog (Prüftext: «Sicherung exportieren»)
3. «Datei wählen…» – 1,0: x=758, y=1500 · 1,5: x=688, y=1738 · 2,0: x=646, y=1828 -> Systemdialog zum Speichern (Prüftext: «SAVE»; weiter nicht beschrieben)
4. «Abbrechen» (im Dialog) – 1,0: x=454, y=1500 · 1,5: x=736, y=1904 · 2,0: x=705, y=2008
5. Achtung: Wird im Dialog ein Export-Passwort getippt, kommt ein Wiederholungsfeld hinzu und die Schaltflächen rutschen nach unten; die obigen Werte gelten dann nicht

## Sicherung importieren (Dialog)
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite -> Zahnrad -> «Sprache & Sicherung» (siehe Export)
2. «Importieren…» – Schrift 1,0: x=540, y=2064 (ohne Wischer) · 1,5: x=540, y=1994 (nach 1 Wischer) · 2,0: x=540, y=1986 (nach 1 Wischer) -> Systemdialog zur Dateiauswahl (Prüftext: «Show roots», Symbol links oben x=99 y=171); weiter nicht beschrieben
3. Nach der Dateiwahl erscheint der App-Dialog «Sicherung importieren» (Prüftext: «Hinzufügen»); «Abbrechen» – 1,0: x=540, y=1394 · 1,5: ? · 2,0: ? (nur nach Dateiwahl erreichbar, bewusst nicht dokumentiert); «Ersetzen» löscht alle Profile

## Konflikte (Konfliktkarten, Dialog «Alle: neuere»)
Stand: 0.16.37 · Gerät: LeoSync_API29 (1080x2280)
1. Konflikt herstellen: Datei in Download/Testsync (Handy) und X:\testsync (PC) nach dem ersten Abgleich auf beiden Seiten mit unterschiedlichem Inhalt ändern; Handy-Datei danach `am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/Testsync/<Datei>`; gleicher Zeitstempel = «(gleich alt)»
2. Startseite: «Synchronisieren» (unter dem Statuskasten) – Schrift 1,0: x=540, y=1304 · 1,5: x=540, y=1570 · 2,0: x=540, y=2048 -> Karte «Konflikte bei der Ordner-Synchronisierung» -> «Entscheiden» -> Liste «Konflikte»
3. «Entscheiden» (Karte oben auf der Startseite, ohne Wischen) – Schrift 1,0: x=258, y=656 · 1,5: x=318, y=932 · 2,0: x=354, y=1160 -> Liste (Prüftext: «Konflikte»)
4. «Alle: neuere» (Schaltfläche unter dem Hinweis, nicht mehr in der Kopfzeile) – 1,0: x=540, y=612 · 1,5: x=540, y=853 · 2,0: x=540, y=1278 -> Dialog (Prüftext: «Fortfahren?»); «Abbrechen» im Dialog – 1,0: x=540, y=1380 · 1,5: ? · 2,0: x=540, y=1583
5. Auflösen ohne Entscheidung (Testzustand beenden): Testdatei auf beiden Seiten löschen und «Synchronisieren» antippen

## Dunkelmodus im Emulator umschalten
Stand: 0.16.35 · Gerät: LeoSync_API29 (1080x2280)
1. `adb shell cmd uimode night yes` wirkt hier nicht (System meldet «NightModeLocked», Stand bleibt «no»).
2. Stattdessen: `adb shell am start -a android.settings.DISPLAY_SETTINGS` (Prüftext: «Dark theme») -> Schalter «Dark theme» antippen – Schrift 1,0: x=972, y=657 · 1,5: x=972, y=755 · 2,0: x=972, y=852 -> `adb shell cmd uimode night` zur Kontrolle.

## Papierkorb: Filter «Anzeigen» und «Tag»
Stand: 0.16.38 · Gerät: LeoSync_API29 (1080x2280)
1. Start: Startseite -> ganz nach unten (2× `swipe 540 1900 540 400 300`; mit offenem Konflikt 5×) -> «Papierkorb» (siehe Abschnitt «Papierkorb») -> Profil «Folder» antippen (x=154 y=457 bei 1,0; 1,5: x=180 y=494; 2,0: x=200 y=614)
2. Feld «Anzeigen» (Wert «Handy und PC», unter dem Hinweis, ohne Wischen) – Schrift 1,0: x=228, y=1190 · 1,5: x=295, y=1489 · 2,0: x=343, y=1894 -> Dialog (Prüftext: «Anzeigen» mit den Zeilen «Handy und PC», «Nur Handy», «Nur PC»)
3. Dialogzeilen (Schrift 1,0): «Handy und PC» x=423 y=950 · «Nur Handy» x=392 y=1082 · «Nur PC» x=361 y=1214 · «Abbrechen» x=790 y=1412; 1,5 und 2,0: ? (per uiautomator, Zeilen untereinander)
4. Feld «Tag» (Wert «Alle Tage») – 1,0: x=178, y=1384 · 1,5 und 2,0: ? (je nach Wisch) -> Dialog «Tag wählen»; Leerzustand: «Nur PC» mit Tag «11/10/2026» zeigt «Keine Einträge auf dem PC an diesem Tag.» und «Filter zurücksetzen» (1,0: x=540 y=1634 · 1,5: x=540 y=1746 · 2,0: x=540 y=1562)
5. Auswahl: Checkbox einer Version antippen -> unten erscheint die Leiste (Prüftext: «ausgewählt»); «Wiederherstellen» (1,0: x=540 y=1906) und «Endgültig löschen» (1,0: x=540 y=2054) öffnen Dialoge, «Abbrechen» im Dialog 1,0: Wiederherstellen x=416 y=1638, Löschen x=396 y=1380
6. «Papierkorb aufräumen…» (Karte oben, ohne Wischen) – 1,0: x=540 y=678 · 1,5: x=540 y=764 · 2,0: x=540 y=886 -> Sheet (Prüftext: «Wo?»)
7. Ergänzt 0.16.39 (Gerät LeoSync_API29, 1080x2280; Zeilen können je nach Profilzahl wandern, Ankunft per uiautomator bestätigen): bei mehreren Ordnerprofilen zeigt «Papierkorb» zuerst «Welchen Papierkorb möchtest du öffnen?» (Profilzeile 1,0: x=154 y=457 für das erste Profil, 1,5: x=180 y=494, 2,0: x=300 y=614); ganz nach unten wischen: 1,0 und 1,5 je 3×, 2,0 bis 6× `swipe 540 1900 540 400 300`, «Papierkorb»-Karte 1,5: x=295 y=1696, 2,0: x=310 y=1512 (mit vier Profilen). Profilwechsel im Papierkorb: Auswahlfeld oben rechts (1,5: x=790 y=150; Einträge 1,5: erstes Profil y=325, zweites y=457). «Anzeigen»-Dialog 1,5: «Handy und PC» y=957, «Nur Handy» y=1090, «Nur PC» y=1222 (x≈450), «Abbrechen» x=790 y=1420; 2,0: «Nur PC» x=422 y=1230. Auswahlleiste unten: «Wiederherstellen» 1,0: x=540 y=1927, «Endgültig löschen» 1,0: x=540 y=2065 (sie öffnen Dialoge; bei 2,0 scrollt der Wiederherstellen-Dialog, Prüftext «Wird zurückgeschrieben auf» bzw. «Will be written back to»). Zurück-Taste im Papierkorb geht zur Startseite, ein zweites Zurück verlässt die App.

## Papierkorb: Zeile «Öffnen» (Handy-Versionen)
Stand: 0.16.45 · Gerät: Medium_Phone_API_37.0 (1080x2400, App-Sprache EN, Paket com.sync2pc.app.debug)
1. Start: Startseite -> 2× Wischer ganz nach unten -> «Trash» (x=257 y=2090 bei 1,0) -> «Which trash do you want to open?»; Profil «Folder» x=146 y=420 (1,0) · x=171 y=456 (1,5) · x=190 y=570 (2,0)
2. «Open» (nur Zeilen mit «Phone», nie bei «PC») – 1,0: x=930, y=1794 für die erste Zeile; weitere Zeilen +300 px; Wiederherstellen/Löschen-Leiste nach Auswahl: «Restore» x=540 y=2128 · «Delete permanently» x=540 y=2258 (1,0)
3. Das Öffnen verlässt die App (Fotos-App usw.); Zurück-Taste führt in den Papierkorb zurück; Achtung: Zurück aus der Fotos-App landet in «Which trash do you want to open?», das Profil muss neu gewählt werden
4. Ergänzt 0.16.45 (Schrift 1,5 und 2,0): «Trash»-Karte bei 1,5 nach 3× Wischer ganz unten x=210 y=1865 (Textanfang; per uiautomator bestätigen), bei 2,0 x=298 y=1731 nach 7× Wischer; im Papierkorb ein Wischer `swipe 30 1900 30 900 300` (1,5) bzw. `swipe 30 1900 30 600 300` (2,0) zeigt die Zeile; «Open» (Tippfläche) 1,5: x=905 y=1936 · 2,0: x=893 y=1716

## Einstellungen: Übertragung (Mindestalter, Prüfintervall)
Stand: 0.17.0 · Gerät: Medium_Phone_API_37.0 (1080x2400, Paket com.sync2pc.app.debug, Sprache EN/DE)
1. Start: Startseite -> Zahnrad (x=1003 y=171) -> Einstellungsliste; Eintrag «Transfer» (DE «Übertragung») – Schrift 1,0: x≈774 y=420 -> Seite (Prüftext: «Minimum photo age (minutes)» bzw. «Mindestalter für Fotos (Minuten)»)
2. Felder: Mindestalter (1,0 ohne Wischen y≈1264–1432), darunter «Folder profiles: check for changes every … minutes» (1,0: y≈1590–1758); Hinweise je «More» (DE «Mehr dazu»)/«Less» (DE «Weniger») zum Aufklappen, Textlink 126 px hoch. 1,5: Wisch `swipe 30 1900 30 700 300`, «More» x≈143 y≈913 und y≈1530; 2,0: «More» x≈162 y≈1130 und y≈2071.
3. Eingabefehler Prüfintervall (Wert < 15): «Enter a number from 15 to 1440.» unter dem Feld.
4. Achtung: Das Mindestalter in der Debug-App steht auf 1, in der Release-App auf 5; Werte vor dem Test notieren.
## Import und Export einer Sicherung (EN, Schrift 1,0)
Stand: 0.20.2 · Gerät: Medium_Phone_API_37.0 (1080x2400)
1. Start: Startseite -> Zahnrad (x=1006 y=148) -> **ab 0.22.0** «Diagnostics & backup» (x=800 y=863; Prüftext «Backup») -> «Export…» x=540 y=674 oder «Import…» x=540 y=821 (Schrift 1,0, ohne Wischer, ganz oben; bis 0.21.x: «Language & backup», y=672, «Export…» y=1808, «Import…» y=1954); Import öffnet sofort die Dateiwahl
2. Export-Dialog: Passwortfeld x=540 y=1200, nach Eingabe Tastatur mit Zurück schliessen, «Repeat export password» liegt ca. 11 px unter seiner Beschriftung, «Choose file…» x=760 (y per uiautomator), Dateiname im Systemdialog x=495 y=2274, «SAVE» x=928 y=2274; der Systemdialog startet im zuletzt benutzten Ordner (nicht in einem Sync-Ordner speichern)
3. Import: Dateiwahl «Show roots» x=74 y=126 -> «Downloads» x=441 y=578 -> Datei; Exportpasswort Feld x=540 y=1260, «Next» x=822 y=1474; «Add» x=540 y=1594 (überspringt vorhandene Profile mit gleichem Ziel), «Replace» x=540 y=1720; Ergebnisdialog «Import finished», «OK» x=821 y=1428; zurück zur Startseite 2× Pfeil x=74 y=148

## Sammelkachel «Messages» (Startseite, 0.20.x)
Stand: 0.20.2 · Gerät: Medium_Phone_API_37.0 (1080x2400)
1. Start: Startseite, Kachel unter der Statuskarte (Prüftext «Messages, 1 of n»); «Previous message» x=808 / «Next message» x=934 (y per uiautomator, Zeile mit «n of m»); Wischen waagrecht auf der Kachel blättert, D-Pad-Tasten per adb nicht
2. Aktionen je Seite (Texte): «Enter password again», «Try again», «Open profile», «Decide», «Reduce protection: <Profil>», «+ n more» (zu-/aufklappen tippt auf die Zeile «Affects:»); Hinweis «A more important message arrived» mit «Show»
3. Bei Schrift 2,0 liegt «Affects:» und die Knöpfe unterhalb des ersten Bildschirms: erst 1 bis 2× `swipe 30 1700 30 900 300`

## Neues Fotoprofil (Assistent, 5 Schritte) und Profil bearbeiten: Ziel und Verschlüsselung (EN, Schrift 1,0)
Stand: 0.20.14 · Gerät: Medium_Phone_API_37.0 (1080x2400)
1. Start: Startseite, 2× Wischer `swipe 30 1900 30 700 300` -> «Add profile» (x=917 y≈1966 ohne Wischen) -> Typwahl (Prüftext «What do you want to sync?») -> «Back up photos & videos» x=300 y=452 -> Schritt 1 (Prüftext «Step 1 of 5: Profile name»); Namensfeld vorbelegt «Photos»: x=540 y=700, leeren mit `KEYCODE_MOVE_END` + mehrmals DEL (Ctrl+A markiert hier nicht zuverlässig); «Next» x=936 y=980
2. Schritt 2 «Source»: «Grant» (Medienberechtigung) x=918 y=706 -> «Allow all» x=540 y=1421; «Add folder…» x=244 y=770 (nach der Berechtigung) -> Systemdialog: «DCIM» x=233 y=1151, «Camera» x=250 y=548, «USE THIS FOLDER» x=540 y=2274, «ALLOW» x=879 y=1336; «Next» x=936 y=1760
3. Schritt 3 «Target»: «Copy credentials…» x=296 y=759 -> Konto antippen (z. B. erste Zeile x=380 y=1115); Pfadfeld x=540 y=930, Tastatur schliessen mit Zurück (1×, Wischen geht erst danach); «Next» nach 1× `swipe 600 2000 600 600 400` x=936 y=2232
4. Schritt 4: «Encryption · …» (Kopfzeile, zuklappt) x=500 y=490; Radiobuttons nach dem Aufklappen: «Off» x=147, «If possible» x=147, «Required» x=147 (y per uiautomator: Zeilenmitte der Beschriftung, ca. 190 px Abstand); Tipp auf einen Radiobutton unterhalb der aktuellen Stufe öffnet «Less protection?» (Prüftext), «Reduce protection» x=540 y=1463; «Next» ganz unten x=936 y=2232
5. Schritt 5 «Filter»: «Save» x=935 y=1274 -> bei überlappendem PC-Ordner «Profiles overlap» («Save anyway» x=760 y=1480) -> «Profile saved»: «Later» x=540 y=1555; Speichern im Editor: Haken x=1003 y=148; Pfadwechsel auf einen anderen Host zeigt «Use a different PC?» («Send sign-in data» x=723 y=1427)
6. Profil bearbeiten (Karte antippen): «Profile active»-Schalter x=927 y=662; Zielfelder nach 1× `swipe 600 1900 600 500 400`: Pfad y≈248, Benutzer y≈620, Passwort y≈809 (Feldlage wechselt je nach Pfadlänge, per uiautomator bestätigen); Verschlüsselung weiter unten (nach 2× Wischer); «Maintenance» ganz unten (2× Langwischer, Regel 9) x=500 y=1980 -> «Delete profile» x=340 y=2012 -> «Delete» x=812 y=1374 (Prüftext «Delete profile?»)

## Fotoprofil: Karte «Folder structure» (Assistent Schritt 3, Profil-Editor) und Ordnerrückfrage (EN, Schrift 1,0)
Stand: 0.21.1 · Gerät: Medium_Phone_API_37.0 (1080x2400)
1. Assistent: Startseite «Add profile» x=917 y=1346 -> «Back up photos & videos» -> Name -> «Next» -> «Add folder…» -> «Next» (Schritt 3, Pfad/Benutzer/Passwort wie im Abschnitt «Neues Fotoprofil»); die Karte «Folder structure» liegt unterhalb von «Test connection»: 1× Langwischer (Regel 9), dann: Schalter «Sort by country» x=930 y≈1518, Strukturfeld «Folder structure» x=300 y≈1806 (Prüftext «Choose folder structure»); im Editor derselbe Aufbau weit unten bei «Target»
2. Strukturdialog: Schalter an = 6 Zeilen (Year\MM - Country, Year\Country\MM, Year\MM\Country, Year - Country, Year\Country, Keep structure), aus = 3 Zeilen (Year\MM, Year only, Keep structure); Zeile antippen wählt, «Cancel» x=808 y≈1564 bzw. x=752 y=1811; bei Schrift 2,0 scrollt der Dialog (1 Wischer `swipe 540 1700 540 700 500`, «Keep structure» y≈930, «Cancel» x=759 y=2204)
3. Standortabfrage (nur bei den vier Länder-Strukturen und ohne Medienstandort-Recht, Prüftext «Read where your photos were taken?»): «Continue» x=540 y=1460 · «Not now» x=540 y=1586; Recht entziehen zum Testen: `adb shell pm revoke <Paket> android.permission.ACCESS_MEDIA_LOCATION` (beendet die App, danach neu starten)
4. Gesperrt nach der ersten Synchronisierung: im Editor «The structure is fixed because files of this profile have already been synchronised…» unter der Karte (Struktur und Schalter nicht bedienbar)
5. Ordnerrückfrage: Startseite, Kachel «Messages» (Prüftext «renamed folders») -> «Assign» x=540 y=1914 -> Liste (Prüftext «For these months or years, renamed folders…», Zeilen «<Jahr>, whole year · n files»): Optionen antippen, «Apply» je Gruppe oder «Apply all» x=967 y=148 + Bestätigung «Apply all» x=795 y=1348; «Custom name…» zeigt ein Feld mit Prüftext «must start with 2026»
6. Speicher freigeben: Startseite 2× Langwischer -> «Free up space» x=324 y=1842 -> Profil antippen -> «12 months» (x=228 y=996) -> «Any age» -> «Apply» (x=818 y=1768) -> «Check on the PC and move to trash» x=540 y=1784 -> Systemdialog «Allow LeoSync to move n photos to trash?» («Allow» x=894 y=1424, «Deny» x=726 y=1424)
7. Hinweis Testdaten: ein Foto wird nach einem `touch` erst nach ca. 5 bis 10 Minuten (Mindestalter 5) übertragen; ein Backdate (`touch -d`) genügt nur für die erste Synchronisierung eines neuen Profils

## Startseite: Meldungen, Aufnahme für die Website, Profil-Editor Ziel/Passwort (EN, Schrift 1,0)
Stand: 0.24.8 · Gerät: Medium_Phone_API_37.0 (1080x2400, für Aufnahmen `wm size 1080x2412`)
1. Meldungskachel «Messages»: Seitenzahl «n of m», «Previous/Next message» x=808/934 (y per uiautomator, ca. 1472 ohne Wischen); «A more important message arrived» + «Show» (x=918) springt zur wichtigsten Meldung; Knöpfe der Meldung liegen oft unterhalb: 1× `swipe 30 1900 30 1250 600` zeigt Meldung samt Knöpfen. Der «Sync»-Knopf wandert je nach Statuszeilen (y=1146 bis 1188): per uiautomator-Text «Sync» suchen, nicht blind tippen
2. Meldungen und Knöpfe (Prüftexte): «Access to photos and videos missing» («Allow access», «Try again»); «Encryption not available» («Try again», «Reduce protection: <Profil>» -> Dialog «Less protection?» mit «Cancel» hervorgehoben, «Open profile»); «Sign-in failed» («Enter password again» -> Dialog mit Passwortfeld x=540 y≈1140, «Save and test»); «Many files would be replaced/deleted» («Not now»/«Transfer anyway», «Don't delete»/«Move to trash anyway»); «Different drive detected» («Do not sync», «It is the right drive – continue» -> «Continue with this drive»); «Confirm deletions» («Confirm removal» -> Systemdialog «Allow LeoSync to move n items to trash?», «Allow» x=894 y=1430)
3. Profil-Editor Fotoprofil (EN): nach 2× Wischer `swipe 30 1900 30 500 500` Karte «Target»; «Test connection» steht danach bei y≈2170; Verschlüsselung «Encryption · If possible» (aufklappen, «Required» weiter unten); «Filter (optional)», «Maintenance» ganz unten (nach 4× Langwischer); «After a successful transfer» mit «Keep files/Move to trash/Delete permanently» vor «Check after upload». Tastatur nach Texteingabe mit `KEYCODE_BACK` schliessen (111 genügt hier nicht), sonst tippt «Save» in die Tastatur
4. Aufnahmen: `adb shell wm size 1080x2412`, Demo-Modus (`settings put global sysui_demo_allowed 1`, `am broadcast -a com.android.systemui.demo --es command clock --es hhmm 1020` usw.), Umschalten hell/dunkel und DE/EN ohne Neunavigieren; ungespeicherte Editor-Felder werden dabei auf den gespeicherten Stand zurückgesetzt (Eingabe/Test danach wiederholen). Zurücksetzen: `wm size reset`, Demo `command exit`
5. Systemdialog «Ordner wählen» startet im zuletzt benutzten Ordner: oben im Pfadband den Namen des Speichers (z. B. «sdk_gphone64_x86_64») antippen, dann «Download» bzw. «DCIM»; «Show roots» x=74 y=126 klappt nicht immer

## Testumgebung UX: Import der Sicherung, Aufnahmen 1080x2412, Schutzbremse «ersetzt», «Nächste Prüfung» (EN, Schrift 1,0)
Stand: 0.24.8 · Gerät: LeoSync_API35 (1080x2400, `wm size 1080x2412`; nach jedem Neustart des Emulators `wm size reset` und erneut setzen, sonst ist die Statusleiste abgeschnitten)
1. Profile: Einstellungen (Zahnrad x=1006 y=210) -> «Diagnostics & backup» (x=860 y=864) -> «Import…» (x=540 y=822) -> Dateiauswahl (öffnet in «Downloads», Datei vorher per `adb push` nach `/sdcard/Download/`; Zeile x=346 y=1335) -> Exportpasswort (Feld x=540 y=1311, «Next» x=822 y=1512) -> Vorschau (Prüftext «Import backup»; «Add» x=540 y=1754, «Replace» x=540 y=1880, «Cancel» x=540 y=1628) -> «Import finished» («OK» x=821 y=1492). Bei Schrift 2,0 liegen «Replace» x=540 y=2216 und «OK» x=819 y=1893
2. Testfreigabe: Pfad `\\127.0.0.1\QA\UX\<Ordner>`, Benutzer `qa`; Verschlüsselung der importierten Profile auf «If possible» stellen (Karte «Encryption», Bestätigung «Reduce protection» x=540 y=1502), sonst «Connection not possible: … encrypted connection»; `adb root` + `adb reverse tcp:445 tcp:4445` je Emulator. Für Prüfungen von Fehlerzuständen kann der Testserver (seit 0.25.12, Details in `.claude/roles/qa/smb-testshare.md`) gezielt eingestellt werden, z. B. `-Signing off` (Verlaufswarnung «Der PC unterstützt keine signierten Verbindungen …»), `-LockoutAfter 2` (Kontosperre nach falschem Passwort), `-DenyPath 'Gesperrt','Gesperrt/*'` (Zugriff verweigert), `-DiskFullAfterBytes 100000` (Datenträger voll), `-LatencyMs`/`-DropAfterSeconds` (langsame oder abbrechende Verbindung), `-ReadOnlyShare` (Freigabe `QARO` nur lesen), `-VolumeSerial` (Karte «Anderes Laufwerk erkannt»); `-Status` zeigt die laufende Konfiguration, `-Reset` leert den Freigabeordner. Eigene UX-Server (Port 4446) mit denselben Optionen direkt über `qa-smb-testshare.py --…` starten
3. Eingabe in Formularfeldern: Feld per Koordinaten antippen (nicht über den Schwebetext), `input text`, danach Zurück 1×; der erste Tipp nach Zurück geht oft verloren, die Ankunft per uiautomator prüfen. Auf API 35 erscheint beim ersten Tippen eine Stift-Anleitung («Try out your stylus», «Cancel» x=600 y=2222)
4. Schutzbremse «viele ersetzt»: Ordnerprofil «Beidseitig» mit 10 Dateien, am PC 5 Dateien ändern, Startseite «Sync» (x=540 y=1210) -> Kachel «Meldungen» («Show», falls eine wichtigere Meldung angekündigt wird, sonst sofort «Decision needed · sync stopped»); «Not now» (Hinweis «Nothing was transferred…»), «Transfer anyway» (bei Versionsschutz aus Dialog «Replaced versions will be lost»: «Transfer anyway» x=540 y=1517, «Cancel» zuerst). Simulation: Profil -> ans Ende -> «Simulate» -> «Start simulation» (x=275 y=1010)
5. «Next check at …»: erscheint nur bei zeitversetztem Nachhol-Lauf: neues Foto in den Fotoordner legen (`adb push` + `touch`), «Sync» -> Zeile «Next check at hh:mm» unter «Nothing to do»
6. Medienzugriff: Teilzugriff (Systemdialog «Allow limited access», Fotos wählen, «Allow (2)») -> Zeile «Access to photos & videos · Open app info»; Meldung «Access to photos and videos missing» erst nach einer Synchronisierung; Vollzugriff per `adb shell pm grant <Paket> android.permission.READ_MEDIA_IMAGES` (und `READ_MEDIA_VIDEO`)
7. Dialoge gehen beim Umschalten von hell/dunkel oder DE/EN verloren: je Variante öffnen, per uiautomator auf den Dialogtext prüfen, aufnehmen, mit Zurück schliessen (nie blind Zurück, sonst wandert der Assistent einen Schritt zurück)
8. API 29 (1080x2280): Dateiauswahl «Open from» (Android 10): «Android SDK built for x86_64» -> «DCIM» -> Ordner -> «ALLOW ACCESS TO …» (x=540 y=2082) -> «ALLOW» (x=870 y=1309)

## Website-Aufnahmen mit eigenem SMB-Server und Testprofilen (EN, Schrift 1,0)
Stand: 0.25.0 · Gerät: LeoSync_API35 (1080x2400, für Aufnahmen `wm size 1080x2412`, Port 5556 neben QA auf API 37)
1. Server: `tools\qa-smb-testshare.py --dir D:\testsync\ux536 --share Sicherung --user <Konto> --port 4446` (Passwort `qa-test-1`), dazu `adb -s <Serial> root`, `reverse tcp:445 tcp:4446`, `sysctl -w net.ipv4.conf.all.route_localnet=1`, `iptables -t nat -A OUTPUT -d <IP> -p tcp --dport 445 -j DNAT --to-destination 127.0.0.1:445`; Ordner `Fotos`, `Dokumente`, `Projekte` darin; Drosselung mit `--throttle-kbps` bremst nur gering, für einen sichtbaren Lauf besser 12 Dateien à 250 KB und alle 2 s den Zähler per uiautomator lesen
2. Profile: leere Sicherung importieren («Replace») entfernt alte Profile; Assistent: Startseite «Add profile» (Typwahl-Zeilen haben führende Leerzeichen im Text, per Regex `\s*` suchen) -> «Sync a folder»/«Back up photos & videos»; Ordnerwahl im Systemdialog startet im zuletzt benutzten Ordner: oben «sdk_gphone64_x86_64» antippen, dann «Download»/«DCIM»; Export-Dialog «Choose file…» speichert im zuletzt benutzten Ordner (nie in einen Sync-Ordner speichern, danach ggf. per `adb shell mv` verschieben)
3. «Noch keine Synchronisierung»: Profile ohne Sync-Status importieren (Export mit abgewähltem «Include sync status»), dazu Verlauf löschen (Verlauf -> Papierkorbsymbol x=1003 y=171 -> «Delete history»), sonst bleibt «Last sync …» stehen
4. Fotoprofil überträgt erst nach dem Mindestalter (5 Minuten ab MediaStore-`date_added`): Uhr nicht zurückstellen, erst nach 5 Minuten «Sync»; «Known networks: 1» entsteht erst nach der Berechtigung ACCESS_FINE_LOCATION und einer Synchronisierung (Profil bearbeiten -> Karte «PC ID»)
5. Papierkorb mit Einträgen: Ordnerprofil «Both ways» + «Apply deletions» (Editor, Karte «Direction and changes», Schalter x=928 y≈2135 -> «Confirm change» «Save»), Dateien auf PC und Handy löschen, «Sync»; «Trash» -> Profil -> Auswahl nur per Checkbox links der Zeile (x=136 y≈1859), nicht per Zeilentipp
6. Sprache/Hell-Dunkel wechseln verwirft Papierkorb-Ansicht und Testergebnisse: je Variante neu öffnen bzw. «Test connection»/«Verbindung testen» erneut tippen
7. Start-Bild: `am force-stop`, dann `am start` und in einer Shell-Schleife 6× `screencap`; die Bilder 3 bis 5 zeigen das reine Start-Bild (App-Symbol auf einfarbigem Grund)

## Tablet- und Desktop-Aufnahmen im Emulator (Play-Store, 0.24.8)
Stand: 0.24.8 · Gerät: LeoSync_API35 (Auflösung per `wm size`/`wm density` umgestellt; nach jedem Wechsel App neu starten, Demo-Statusleiste neu setzen)
1. 7 Zoll: `wm size 1200x1920` + `wm density 320` · 10 Zoll: `wm size 1600x2560` + `wm density 360` (bei Dichte 320 passt die Startseite ohne Scrollen, die Fusszeile «Version …-debug» wäre sichtbar) · Die App sperrt das Hochformat (`SCREEN_ORIENTATION_PORTRAIT`): `wm size 2560x1600` ergibt dasselbe Hochformat gedreht, Querformat ist nicht möglich
2. Desktop: `wm size 1920x1080` + `wm density 200`, `settings put global force_resizable_activities 1` und `enable_freeform_support 1`, dann `cmd activity start-activity --windowingMode 5 -n ch.leo.sync.debug/com.sync2pc.app.ui.MainActivity`, Fenstergrösse `am task resize <Task-Id> 360 30 1560 1060` (Task-Id aus `dumpsys activity activities`); danach Einstellungen zurück auf 0 und `wm size reset`/`wm density reset`
3. Fusszeile «Version …-debug» ausblenden: Startseite ans Ende scrollen, dann 70 bis 90 px per langsamem Wischer zurück (`swipe 30 800 30 892 1000`), sodass die Zeile unter der Navigationsleiste liegt
4. Ersatzwerte IP <IP>: `adb root`, `adb reverse tcp:445 tcp:<Port>`, `sysctl -w net.ipv4.conf.all.route_localnet=1`, `iptables -t nat -A OUTPUT -d <IP> -p tcp --dport 445 -j DNAT --to-destination 127.0.0.1:445`; eigener Testserver auf Port 4446 (`qa-smb-testshare.py --share Sicherung --user <Konto>`), Ordner `.build\qa-smb-share\UX\play\{Fotos,Dokumente}`; Uhr: `cmd alarm set-time` (09.11.2026 10:00), danach `settings put global auto_time 1` und Realzeit setzen
5. Papierkorb («Trash»/«Papierkorb», Kachel unten auf der Startseite): erste Zeile antippen markiert sie (Auswahlleiste mit «Restore»/«Delete permanently»); die Kachel nur über den Text exakt «Trash» antippen, nicht über Textteile in Meldungen (sonst wird «Don't delete»/«Move to trash anyway» getroffen)

## Fehler- und Sonderlagen für Website-Aufnahmen herstellen (API 37, rootlos, EN, Schrift 1,0)
Stand: 0.25.0 · Gerät: Medium_Phone_API_37.0 (1080x2400, `wm size 1080x2412`)
1. Ausgangslage: `adb root` geht hier nicht (Produktions-Image), `iptables` fehlt; `adb reverse tcp:445 tcp:<Port>` funktioniert ohne root (Testserver auf Port 4447, dann zeigt die App 127.0.0.1; die Ersatz-IP nur im Bild ersetzen). Demo-Befehl `notifications visible false` wirkt auf API 37 nicht: Symbole links neben der Uhr (Safety Center, LeoSync-Meldung) bleiben, im Bild entfernen
2. Sicherung vorher: Zahnrad (x=1006 y=148) -> «Diagnostics & backup» (x=800 y=798, Prüftext «Backup») -> «Export…» (x=540 y=610): Passwortfeld x=540 y=1200, Wiederholung x=540 y=1311 (je danach `KEYCODE_BACK`), «Choose file…» x=760 y=1626; Dateiwahl öffnet im zuletzt benutzten Ordner: Pfadband ganz links (x=232 y=252) -> «Download», Dateiname x=495 y=2274 (Strg+A, DEL, tippen), «SAVE» bei offener Tastatur x=927 y=1471. Import: «Import…» x=540 y=757, Datei per Wisch `swipe 540 1800 540 700 400` suchen, Exportpasswort x=540 y=1260, «Next» x=822 y=1480, danach «Add» x=540 y≈1783 / «Replace» x=540 y≈1849 (Lage je nach Profilzahl, per uiautomator), «OK» x=821 y≈1460
3. «Access to the phone folder lost – <Host>» (Statuskarte «Errors», Hund stehend): Ordnerprofile verlieren die Ordnerberechtigung durch `pm clear` und Import der Sicherung (Foto-Profile nicht); Tipp «After the import: one step left»; Meldung «Open profile» (x=540 y=1987) -> Profil -> «Choose another folder…» (x=340 y=1230) -> Systemdialog (Speicherstamm x=232 y=252, «Documents» x=768 y=1151, Ordner, «USE THIS FOLDER» x=540 y=2274, «ALLOW» x=879 y=1336) -> Haken x=1003 y=148 stellt es wieder her
4. «Different drive detected»: Ordnerprofil einmal synchronisieren, dann den Testserver mit einem neu kopierten Ordner (andere Erstellungszeit) unter derselben Freigabe neu starten, Startseite «Sync» (x=540 y=1146); nur das Ordnerprofil meldet (Prüftext «Behind the share of»). Zum Ausrichten `swipe 30 1500 30 740 900` (langsam, kein Fling)
5. «No connection» + «Start not possible – … PC not reachable»: Testserver beenden, 2 neue Dateien in den Handy-Ordner des Ordnerprofils legen, «Sync» (x=540 y=1146)
6. Tipps (Kachel «Messages»): «Next message» x=934 y=1471 blättert; «Not now» je Tipp schliesst ihn (Lage per uiautomator, Kachel wandert); Akku-Tipp «Reliable background sync» bleibt als einziger Tipp, wenn «Keep permissions», «Pulling down…» und der Importtipp erledigt sind. `pm grant` für `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO`, `POST_NOTIFICATIONS`, `ACCESS_MEDIA_LOCATION` ersetzt die Systemdialoge nach `pm clear`
7. Verbindungstest verschlüsselt: Profil bearbeiten -> 1× `swipe 30 1900 30 600 400` -> «Test connection» x=278 y=1106; «Known networks» auf 0 halten: vor jedem Test «Forget» (x=911 y≈1611) antippen; nur eine Windows-Freigabe liefert «Encrypted (SMB 3.1.1)» (der Python-Testserver nicht)
## PC-Suche, Trenn-Schalter und Simulation (Fotoprofil)
Stand: 0.26.0 · Gerät: LeoSync_API35 (1080x2400)
1. PC suchen: Assistent Fotoprofil Schritt 3 (Weg siehe «Einstellungen ab 0.22.0», Punkt 5) -> «Find PC on home network»/«PC im Heimnetz suchen» (per uiautomator-Text; Schrift 1,0: x=356 y=1297) -> Dialog (Prüftext «PC on your home network»), Ergebnis nach ca. 10 s
2. Trenn-Schalter: ein Wischer `input swipe 30 2100 30 500 600`; 1,0: «Separate by source» x=929 y=1380, «Separate photos and videos» x=929 y=1655
3. «PC neu suchen»: Fotoprofil mit IP und erkanntem PC öffnen, 2 bis 3x `swipe 30 1900 30 900 700`, Knopf per Text
4. Simulation: Profil-Editor ans Ende (Regel 9) -> «Simulate»/«Simulieren» -> «Start simulation»/«Simulation starten» (Prüftext «Nur die ersten»/«Only the first»)
5. Verlassen des Assistenten ohne Speichern: bis zu 3x Zurück -> «Discard»/«Verwerfen»
6. Nach einem Import oder Dateiänderungen vor `emu kill` immer `adb shell sync` ausführen, sonst können sie verloren gehen

## Meldung «PC nicht erreichbar» mit «PC neu suchen» (Startseite)
Stand: 0.27.0 · Gerät: LeoSync_API35 (1080x2400, root)
1. Voraussetzung: IP-Profil mit erkanntem PC, Testserver aus; die Meldungsseite entsteht erst nach 24 h ohne erfolgreichen Lauf: `settings put global auto_time 0`, `cmd alarm set-time <ms, +25 h>`, App neu starten, nach dem Test Uhr zurückstellen und `auto_time 1`
2. «PC gefunden» herstellen: Testserver auf 4446, `adb reverse tcp:445 tcp:4446`, `sysctl -w net.ipv4.conf.all.route_localnet=1`, `iptables -t nat -A OUTPUT -d <IP> -p tcp --dport 445 -j DNAT --to-destination 127.0.0.1:445` -> «PC neu suchen» meldet <IP>; ohne die Regel «nicht gefunden»; mit `svc wifi disable` «kein WLAN»
3. Vor Tests mit «Synchronisieren» Profile mit echten Netzadressen deaktivieren (Profil öffnen, Schalter «Profil aktiv» x=927 y=727 bei 1,0 EN, Haken oben rechts)
