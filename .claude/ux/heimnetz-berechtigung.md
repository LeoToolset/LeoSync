# Heimnetz-Berechtigung (Android 17): Designvorschlag (SYNC-20261126-645, DEC-308)

Stand 2026-11-27: **Vom Benutzer freigegeben am 2026-11-27 (Chat UX), mit Variante A** (Abschnitt 8; B ist verworfen). Das Umschalten der Produktion auf targetSdk 37 ist damit nicht freigegeben. Grundlage: DEC-308 und Code (`PermissionRows`); nichts im Emulator geprüft. Alles gilt nur ab Android 17 in Ständen mit targetSdk 37; sonst ist nichts sichtbar.

## 1. Ablauf
**Erklärung vor dem Systemdialog** (eigener Dialog), nur wenn der Benutzer selbst etwas anstösst, das den PC braucht: «PC im Heimnetz suchen», «PC neu suchen», «Verbindung testen», Freigabenliste, Speichern mit PC-Kontakt, «Synchronisieren», sowie «Zugriff erlauben» auf Karte, Berechtigungszeile und Meldung. Nie von selbst beim App-Start.

- «Weiter» -> Systemdialog. Erteilt: Die angestossene Aktion läuft ohne zweiten Tipp weiter.
- «Nicht jetzt» oder abgelehnt: kein Verbindungsversuch; an Ort und Stelle die Meldung aus Abschnitt 5. **Speichern bleibt möglich.**
- Android fragt nicht mehr: bestehender Dialog «Berechtigung gesperrt» mit eigenem Text und «App-Info».

## 2. Texte der Erklärung
| | DE | EN |
|---|---|---|
| Titel | Zugriff aufs Heimnetz erlauben | Allow access to your home network |
| Text | LeoSync braucht diesen Zugriff, um deinen PC im Heimnetz zu finden und deine Dateien mit ihm zu synchronisieren. Android nennt die Berechtigung „Geräte in der Nähe“. | LeoSync needs this access to find your PC on your home network and to sync your files with it. Android calls this permission “Nearby devices”. |
| Knöpfe | Weiter · Nicht jetzt | Continue · Not now |
| Gesperrt | Android fragt nicht mehr. Öffne App-Info → Berechtigungen → „Geräte in der Nähe“ und erlaube den Zugriff. | Android no longer asks. Open App info → Permissions → “Nearby devices” and allow access. |

## 3. Karte auf der Startseite
In der Kachel «Meldungen» als Meldung, die auf den Benutzer wartet, mit höchstem Rang (sie blockiert alle Profile mit PC im Heimnetz); keine zweite Karte in der Einrichtungskarte. Bedingung: Berechtigung fehlt und mindestens ein aktives Profil mit PC im Heimnetz. Nicht wegwischbar, verschwindet mit der Erteilung. Zeile «Betrifft: …» wie bei anderen Meldungen. Statuskarte: «Wartet auf dich».

| | DE | EN |
|---|---|---|
| Titel | Zugriff aufs Heimnetz fehlt | No access to your home network |
| Text | LeoSync darf deinen PC zurzeit nicht erreichen. Bis du den Zugriff erlaubst, wird mit ihm nichts synchronisiert. | LeoSync is currently not allowed to reach your PC. Nothing is synced with it until you allow access. |
| Knopf | Zugriff erlauben | Allow access |

## 4. Benachrichtigung (einmalig)
Einmal, sobald ein automatischer Lauf oder der Start nach einem Update die fehlende Berechtigung feststellt; erneut erst, wenn sie erteilt war und wieder fehlt. Kanal der bisherigen Hinweise. Antippen öffnet die App mit der Erklärung. Verschwindet mit der Erteilung. Die Erinnerung «lange nicht gesichert» läuft weiter (DEC-308).
- Titel: DE «Zugriff aufs Heimnetz fehlt» / EN «No access to your home network»
- Text: DE «LeoSync kann deinen PC nicht erreichen. Tippe, um den Zugriff zu erlauben.» / EN «LeoSync can’t reach your PC. Tap to allow access.»

Ob die App ohne Öffnen nach einem Update prüfen und benachrichtigen kann, klärt Development; ohne erteilte Benachrichtigungs-Berechtigung bleibt nur die Karte.

## 5. Meldung bei einem Versuch ohne Berechtigung
Ersetzt «PC nicht erreichbar» und «PC nicht gefunden» (PC-Suche, Verbindungstest, Freigabenliste, Editor, Assistent). Darunter Knopf «Zugriff erlauben» / «Allow access».
- DE «Kein Zugriff aufs Heimnetz. Erlaube ihn, damit LeoSync deinen PC erreicht.»
- EN «No access to your home network. Allow it so that LeoSync can reach your PC.»
- Verlauf eines ausgelassenen Laufs: DE «Nicht gestartet: Zugriff aufs Heimnetz fehlt» / EN «Not started: no access to your home network»

## 6. Berechtigungszeile
In `PermissionRows` (Einstellungen und Einrichtungskarte nach DEC-190, sobald es Profile gibt). Auf der Startseite nicht zusätzlich zur Meldung aus Abschnitt 3 zeigen.
| | DE | EN |
|---|---|---|
| Zeile | Zugriff aufs Heimnetz (Geräte in der Nähe) | Home network access (Nearby devices) |
| Kurzerklärung | Damit LeoSync deinen PC erreicht. | So that LeoSync can reach your PC. |
| Knopf / erledigt | vorhandene Texte «Erteilen», «✓ erledigt» | existing texts |

## 7. Offen für Development
- Welche Ziele «im Heimnetz» sind (Adressbereiche, VPN, mobile Daten) ist laut DEC-308 nicht dokumentiert. Die Karte darf Profile, die nachweislich ohne Berechtigung funktionieren, nicht als blockiert melden; lässt sich das nicht unterscheiden, gilt sie für alle Profile.
- Die Aussage «im Heimnetz finden» setzt voraus, dass die Berechtigung nur dafür genutzt wird.

## 8. Variante zur Erklärung
- **A (Empfehlung):** Dialog wie oben, erscheint genau dann, wenn der Zugriff gebraucht wird.
- **B:** Erklärkarte fest im Assistenten, Schritt «Ziel», mit «Zugriff erlauben»; früher sichtbar, aber mehr Inhalt auf einem schon langen Schritt und trotzdem ein Dialog für alle anderen Einstiege nötig.

## 9. Abnahmekriterien
Unter Android 16 oder targetSdk 36 ist nichts sichtbar · ohne Berechtigung nie «PC nicht erreichbar» · nach Erteilung läuft die angestossene Aktion weiter · eine Benachrichtigung je Verlust · Schrift 2,0, DE/EN, hell/dunkel ohne abgeschnittene Texte.
