# LeoSync - Übersetzungen Deutsch / Englisch

Erzeugt mit `tools/make-translations.ps1` aus `res/values-de` (Deutsch) und `res/values` (Englisch). Korrekturen bitte mit Zeilennummer melden. Platzhalter wie `%1$s` werden in der App ersetzt (Zahl, Name, Datum ...). Zeilen mit `(one)` / `(other)` sind Einzahl / Mehrzahl.

## Allgemein

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 1 | `common_back` | Zurück | Back |
| 2 | `main_files_removed (one)` | %1$s Datei entfernt | %1$s file removed |
| 3 | `main_files_removed (other)` | %1$s Dateien entfernt | %1$s files removed |
| 4 | `main_nothing_to_remove` | Nichts zu entfernen | Nothing to remove |

## Startseite, Schutzbremse, Berechtigungen

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 5 | `common_cancel` | Abbrechen | Cancel |
| 6 | `common_pause` | Pausieren | Pause |
| 7 | `common_save` | Speichern | Save |
| 8 | `common_ok` | OK | OK |
| 9 | `common_delete` | Löschen | Delete |
| 10 | `common_more` | Mehr dazu | More |
| 11 | `common_less` | Weniger | Less |
| 12 | `common_details` | Technische Details | Technical details |
| 13 | `common_details_hide` | Details ausblenden | Hide details |
| 14 | `home_profile_deleted` | Profil „%1$s“ gelöscht | Profile “%1$s” deleted |
| 15 | `home_undo` | Rückgängig | Undo |
| 16 | `home_pull_tip` | Ganz oben nach unten ziehen startet ebenfalls eine Synchronisierung. | Pulling down at the very top also starts a sync. |
| 17 | `home_eta` | noch ca. %1$s | about %1$s left |
| 18 | `home_eta_calculating` | Restzeit wird berechnet … | Calculating remaining time… |
| 19 | `eta_minutes (one)` | %1$s Min. | %1$s min |
| 20 | `eta_minutes (other)` | %1$s Min. | %1$s min |
| 21 | `eta_hours` | %1$s Std. %2$s Min. | %1$s h %2$s min |
| 22 | `home_wait_wifi` | Wartet auf ein WLAN. | Waiting for a Wi-Fi network. |
| 23 | `home_wait_charger` | Wartet auf das Ladegerät („Nur beim Laden“ ist eingeschaltet). | Waiting for the charger (“Only while charging” is on). |
| 24 | `home_starting` | Synchronisierung startet gleich… | Sync is starting… |
| 25 | `home_tool_trash_text` | Dateien zurückholen oder endgültig löschen | Restore files or delete them permanently |
| 26 | `home_tool_trash_used` | Belegt: Handy %1$s · PC %2$s | Used: phone %1$s · PC %2$s |
| 27 | `home_guard_note_all` | Wartet auf deine Entscheidung (Schutzbremse) – erst danach geht es weiter. | Waiting for your decision (safety brake) – it continues only after that. |
| 28 | `home_guard_note_some` | Bei einem Profil wartet es auf deine Entscheidung (Schutzbremse). | One profile is waiting for your decision (safety brake). |
| 29 | `home_pc_unreachable` | PC nicht erreichbar (%1$s) – nächste Prüfung um %2$s | PC not reachable (%1$s) – next check at %2$s |
| 30 | `home_cd_paused` | Pausiert – tippen zum Fortsetzen | Paused – tap to resume |
| 31 | `home_cd_running` | Läuft – tippen zum Pausieren | Running – tap to pause |
| 32 | `home_cd_stats` | Statistik | Statistics |
| 33 | `home_cd_log` | Verlauf | History |
| 34 | `home_cd_settings` | Einstellungen | Settings |
| 35 | `home_conflicts_title` | Konflikte bei der Ordner-Synchronisierung | Folder sync conflicts |
| 36 | `home_conflicts_text (one)` | %1$s Datei wurde auf Handy und PC geändert. Wähle, welche Version gilt. | %1$s file was changed on both phone and PC. Choose which version wins. |
| 37 | `home_conflicts_text (other)` | %1$s Dateien wurden auf Handy und PC geändert. Wähle, welche Version gilt. | %1$s files were changed on both phone and PC. Choose which version wins. |
| 38 | `home_conflicts_button` | Entscheiden | Decide |
| 39 | `home_decisions_title` | Ordnerauswahl nötig | Folder selection needed |
| 40 | `home_decisions_text (one)` | %1$s Datei in %2$s wartet, weil es umbenannte Ordner gibt. | %1$s file in %2$s is waiting because there are renamed folders. |
| 41 | `home_decisions_text (other)` | %1$s Dateien in %2$s warten, weil es umbenannte Ordner gibt. | %1$s files in %2$s are waiting because there are renamed folders. |
| 42 | `home_groups (one)` | %1$s Gruppe | %1$s group |
| 43 | `home_groups (other)` | %1$s Gruppen | %1$s groups |
| 44 | `home_decisions_button` | Zuordnen | Assign |
| 45 | `home_delete_title` | Gesicherte Dateien entfernen | Remove backed-up files |
| 46 | `home_delete_text (one)` | %1$s Datei ist verifiziert auf dem PC. Android fragt einmal zur Bestätigung. | %1$s file is verified on the PC. Android asks once for confirmation. |
| 47 | `home_delete_text (other)` | %1$s Dateien sind verifiziert auf dem PC. Android fragt einmal zur Bestätigung. | %1$s files are verified on the PC. Android asks once for confirmation. |
| 48 | `home_delete_button` | Entfernen bestätigen | Confirm removal |
| 49 | `home_profiles` | Profile | Profiles |
| 50 | `home_add_profile` | Profil hinzufügen | Add profile |
| 51 | `home_no_profile` | Noch kein Profil. Lege ein Profil mit Ziel-Freigabe und Quellordnern an. | No profile yet. Create a profile with a target Share and source folders. |
| 52 | `home_first_profile` | Erstes Profil anlegen | Create first profile |
| 53 | `home_tool_free` | Speicher freigeben | Free up space |
| 54 | `home_tool_free_text` | Alte, auf dem PC gesicherte Dateien vom Handy entfernen | Remove old files from the phone that are backed up on the PC |
| 55 | `home_tool_free_disabled` | Nur bei Fotos-Profilen und Ordner-Profilen Handy → PC | Only for photo profiles and folder profiles phone → PC |
| 56 | `home_tool_trash` | Papierkorb | Trash |
| 57 | `home_tool_trash_disabled` | Nur bei Ordner-Profilen | Only for folder profiles |
| 58 | `home_tool_trash_hint` | Den Papierkorb gibt es nur bei Ordner-Profilen. | The trash is only available for folder profiles. |
| 59 | `home_tools` | Tools | Tools |
| 60 | `home_purge_pending_title` | Papierkorb leeren vorgemerkt | Emptying the trash is scheduled |
| 61 | `home_restore_failed_text (one)` | %1$s Datei konnte nicht wiederhergestellt werden. Es wurde alles zurückgerollt; die nächste Synchronisierung versucht es erneut. Details stehen im Verlauf. | %1$s file could not be restored. Everything was rolled back; the next sync will try again. Details are in the history. |
| 62 | `home_restore_failed_text (other)` | %1$s Dateien konnten nicht wiederhergestellt werden. Es wurde alles zurückgerollt; die nächste Synchronisierung versucht es erneut. Details stehen im Verlauf. | %1$s files could not be restored. Everything was rolled back; the next sync will try again. Details are in the history. |
| 63 | `home_restore_gaveup_text (one)` | %1$s Datei konnte auch nach mehreren Versuchen nicht wiederhergestellt werden. Es wurde alles zurückgerollt und nichts geht verloren: Vormerkung und Papierkorb-Version bleiben erhalten. „Erneut versuchen“ oder „Verwerfen“ wählen. | %1$s file could not be restored after several attempts. Everything was rolled back and nothing is lost: the request and the trash version are kept. Choose “Try again” or “Discard”. |
| 64 | `home_restore_gaveup_text (other)` | %1$s Dateien konnten auch nach mehreren Versuchen nicht wiederhergestellt werden. Es wurde alles zurückgerollt und nichts geht verloren: Vormerkungen und Papierkorb-Versionen bleiben erhalten. „Erneut versuchen“ oder „Verwerfen“ wählen. | %1$s files could not be restored after several attempts. Everything was rolled back and nothing is lost: the requests and the trash versions are kept. Choose “Try again” or “Discard”. |
| 65 | `home_retry` | Erneut versuchen | Try again |
| 66 | `home_discard` | Verwerfen | Discard |
| 67 | `home_restore_pending_title` | Wiederherstellung vorgemerkt | Restore scheduled |
| 68 | `home_restore_pending_text (one)` | %1$s Datei wird bei der nächsten Synchronisierung mit erreichbarem PC wiederhergestellt. | %1$s file will be restored at the next sync with a reachable PC. |
| 69 | `home_restore_pending_text (other)` | %1$s Dateien werden bei der nächsten Synchronisierung mit erreichbarem PC wiederhergestellt. | %1$s files will be restored at the next sync with a reachable PC. |
| 70 | `home_version` | Version %1$s | Version %1$s |
| 71 | `home_tomorrow` | morgen %1$s | tomorrow %1$s |
| 72 | `home_pause_title` | Wie lange pausieren? | Pause for how long? |
| 73 | `home_pause_hint` | Eine laufende Synchronisierung wird angehalten. Bis zum Ende der Pause startet nichts automatisch. | A running sync is stopped. Nothing starts automatically until the pause ends. |
| 74 | `home_pause_hours` | Eigene Anzahl Stunden (1–168) | Custom number of hours (1–168) |
| 75 | `home_pause_forever` | Für immer (nur manuell) | Forever (manual only) |
| 76 | `home_pause_forever_hint` | Schaltet die Automatik ganz ab: Synchronisiert wird nur noch mit „Synchronisieren“, bis du sie über ▶ oben rechts wieder einschaltest. | Turns automatic syncing off completely: syncing only happens with “Sync” until you turn it back on with ▶ at the top right. |
| 77 | `home_pause_choose` | Wähle eine Dauer. | Choose a duration. |
| 78 | `home_status` | Status | Status |
| 79 | `home_all_saved` | ✓ Alles gesichert und aktuell | ✓ Everything backed up and up to date |
| 80 | `home_progress` | %1$s: %2$s / %3$s Dateien – %4$s von %5$s | %1$s: %2$s / %3$s files – %4$s of %5$s |
| 81 | `home_running` | Synchronisierung läuft… | Sync running… |
| 82 | `home_manual_only` | Pausiert – nur manuell | Paused – manual syncing only |
| 83 | `home_manual_only_hint` | Es wird nur synchronisiert, wenn du „Synchronisieren“ tippst. ▶ oben rechts schaltet die Automatik wieder ein. | Syncing only happens when you tap “Sync”. ▶ at the top right turns automatic syncing back on. |
| 84 | `home_last_sync` | Letzte Synchronisierung: %1$s (%2$s) | Last sync: %1$s (%2$s) |
| 85 | `home_paused_until` | Pausiert bis %1$s | Paused until %1$s |
| 86 | `home_paused_until_hint` | Automatische Synchronisierungen ruhen bis dahin. „Fortsetzen“ oder „Synchronisieren“ beendet die Pause sofort. | Automatic syncs rest until then. “Resume” or “Sync” ends the pause immediately. |
| 87 | `home_paused_wifi` | Wartet auf ein WLAN. | Waiting for a Wi-Fi network. |
| 88 | `home_paused_wifi_hint` | Die Synchronisierung wurde durch einen WLAN-Unterbruch angehalten und läuft automatisch weiter, sobald das WLAN wieder verbunden ist. | The sync was stopped by a Wi-Fi interruption and continues automatically as soon as the Wi-Fi is connected again. |
| 89 | `home_pc_unreachable_hint` | Ist der PC eingeschaltet und die Freigabe aktiv? „Synchronisieren“ prüft sofort. | Is the PC switched on and the Share active? “Sync” checks right away. |
| 90 | `home_nothing_to_do` | Nichts zu tun – alles aktuell | Nothing to do – everything up to date |
| 91 | `home_pc_unreachable_short` | PC nicht erreichbar (%1$s) | PC not reachable (%1$s) |
| 92 | `home_status_paused` | ⏸ Pausiert | ⏸ Paused |
| 93 | `home_status_pending` | ↻ Noch nicht alles gesichert | ↻ Not everything backed up yet |
| 94 | `home_pending_hint (one)` | %1$s Datei wurde während des Laufs geändert und folgt beim nächsten Sync. | %1$s file changed during the run and follows at the next sync. |
| 95 | `home_pending_hint (other)` | %1$s Dateien wurden während des Laufs geändert und folgen beim nächsten Sync. | %1$s files changed during the run and follow at the next sync. |
| 96 | `home_pending_hint_check (one)` | %1$s Datei wurde während des Laufs geändert und folgt mit der nächsten Prüfung. | %1$s file changed during the run and follows with the next check. |
| 97 | `home_pending_hint_check (other)` | %1$s Dateien wurden während des Laufs geändert und folgen mit der nächsten Prüfung. | %1$s files changed during the run and follow with the next check. |
| 98 | `home_profile_access_lost` | ⚠ Handy-Ordner: Zugriff verloren – tippen und neu wählen | ⚠ Phone folder: access lost – tap to choose again |
| 99 | `home_no_sync_yet` | Noch keine Synchronisierung durchgeführt. | No sync yet. |
| 100 | `home_no_success_yet` | Noch keine erfolgreiche Synchronisierung. | No successful sync yet. |
| 101 | `home_next_check` | Nächste Prüfung um %1$s | Next check at %1$s |
| 102 | `home_skipped` | ⚠ Automatischer Start übersprungen – %1$s | ⚠ Automatic start skipped – %1$s |
| 103 | `home_skipped_manual` | ⚠ Start nicht möglich – %1$s | ⚠ Start not possible – %1$s |
| 104 | `home_resume` | Fortsetzen | Resume |
| 105 | `home_sync` | Synchronisieren | Sync |
| 106 | `home_sync_needs_profile` | Lege zuerst ein Profil an. | Create a profile first. |
| 107 | `home_status_no_connection` | Keine Verbindung | No connection |
| 108 | `home_no_connection_wifi` | Kein WLAN – Synchronisierung wartet | No Wi-Fi – sync is waiting |
| 109 | `home_no_connection_hint` | Verbinde dich mit einem WLAN. „Synchronisieren“ versucht es trotzdem sofort. | Connect to a Wi-Fi network. “Sync” still tries right away. |
| 110 | `home_status_errors_hint` | Tippen öffnet den Verlauf. | Tap to open the history. |
| 111 | `home_status_not_configured` | Noch nichts eingerichtet | Nothing set up yet |
| 112 | `home_status_no_active` | Kein aktives Profil | No active profile |
| 113 | `home_no_active_detail` | Aktiviere ein Profil oder schliesse seine Einrichtung ab. | Turn on a profile or finish setting it up. |
| 114 | `home_status_idle` | Bereit | Ready |
| 115 | `home_sync_feedback_wifi` | Kein WLAN – versuche es trotzdem | No Wi-Fi – trying anyway |
| 116 | `home_sync_feedback_pc` | PC nicht erreichbar – prüfe erneut | PC not reachable – checking again now |
| 117 | `home_profile_disabled` | deaktiviert | disabled |
| 118 | `home_profile_no_target` | Kein Ziel festgelegt | No target set |
| 119 | `home_profile_no_local` | kein Handy-Ordner | no phone folder |
| 120 | `home_profile_propagate` | Löschungen übernehmen | apply deletions |
| 121 | `home_profile_sources` | Quellen: %1$s | Sources: %1$s |
| 122 | `home_profile_none` | keine | none |
| 123 | `home_profile_counts` | %1$d gesichert · %2$d offen | %1$d backed up · %2$d open |
| 124 | `home_profile_mirror_synced (one)` | %1$s Datei synchronisiert | %1$s file synced |
| 125 | `home_profile_mirror_synced (other)` | %1$s Dateien synchronisiert | %1$s files synced |
| 126 | `home_profile_open_files` | %1$s offen | %1$s open |
| 127 | `home_waiting_files (one)` | %1$s Datei wartet auf die Synchronisierung. | %1$s file is waiting for synchronization. |
| 128 | `home_waiting_files (other)` | %1$s Dateien warten auf die Synchronisierung. | %1$s files are waiting for synchronization. |
| 129 | `home_profile_open_conflicts (one)` | %1$s Konflikt offen | %1$s conflict open |
| 130 | `home_profile_open_conflicts (other)` | %1$s Konflikte offen | %1$s conflicts open |
| 131 | `home_profile_awaiting` | Wartet auf den ersten Start – zuerst im Profil simulieren oder „Synchronisieren“ tippen | Waiting for the first start – simulate in the profile first or tap “Sync” |
| 132 | `guard_choose_new` | Neuen Ordner wählen | Choose new folder |
| 133 | `guard_recheck` | Erneut prüfen (Ordner wiederhergestellt) | Check again (folder restored) |
| 134 | `guard_reset` | Neu anlegen und abgleichen | Create anew and compare |
| 135 | `guard_reset_hint` | „Neu anlegen“ gleicht alles neu ab, ohne etwas zu löschen. Bis du entscheidest, ruht nur dieses Profil. | “Create anew” compares everything again without deleting anything. Until you decide, only this profile rests. |
| 136 | `guard_keep` | Nicht löschen | Don't delete |
| 137 | `guard_delete_anyway` | Trotzdem in den Papierkorb | Move to trash anyway |
| 138 | `guard_title_volume` | Anderes Laufwerk erkannt | Different drive detected |
| 139 | `guard_text_volume` | Hinter der Freigabe von „%1$s“ liegt ein anderes Laufwerk als bisher. Mögliche Ursachen: Festplatte oder NAS getauscht, Laufwerk neu formatiert oder ein anderes Gerät antwortet unter derselben Adresse. Es wurde nichts verändert. Bis du entscheidest, bleibt das Profil angehalten. | Behind the share of “%1$s” there is a different drive than before. Possible causes: hard disk or NAS replaced, drive reformatted, or another device answers at the same address. Nothing was changed. Until you decide, the profile stays paused. |
| 140 | `guard_volume_continue` | Ist das richtige Laufwerk – weiter | It is the right drive – continue |
| 141 | `guard_volume_hint` | Der nächste Lauf prüft zuerst den PC-Ordner gegen den letzten Sync-Stand, bevor etwas kopiert oder gelöscht wird. | The next sync first checks the PC folder against the last synced state before anything is copied or deleted. |
| 142 | `guard_keep_hint` | „Nicht löschen“ behält die Dateien bzw. stellt sie auf der anderen Seite wieder her. | “Don't delete” keeps the files or restores them on the other side. |
| 143 | `guard_not_now` | Jetzt nicht | Not now |
| 144 | `guard_not_now_stay` | Es wurde nichts übertragen. Das Profil ruht, bis du entscheidest. | Nothing was transferred. The profile rests until you decide. |
| 145 | `guard_change_anyway` | Trotzdem übertragen | Transfer anyway |
| 146 | `guard_change_hint` | „Jetzt nicht“ ändert nichts. Prüfe zuerst am PC oder auf dem Handy, ob die Änderungen gewollt sind. | “Not now” changes nothing. First check on the PC or phone whether the changes are intended. |
| 147 | `guard_change_confirm_title` | Ersetzte Versionen gehen verloren | Replaced versions will be lost |
| 148 | `guard_change_confirm_text (one)` | Ohne Versionsschutz lässt sich die ersetzte Datei nicht wiederherstellen. %1$s Datei jetzt übertragen? | Without version protection the replaced file cannot be restored. Transfer %1$s file now? |
| 149 | `guard_change_confirm_text (other)` | Ohne Versionsschutz lassen sich die ersetzten Dateien nicht wiederherstellen. %1$s Dateien jetzt übertragen? | Without version protection the replaced files cannot be restored. Transfer %1$s files now? |
| 150 | `guard_choose_other` | Anderen Ordner wählen | Choose another folder |
| 151 | `guard_accept` | Trotzdem übernehmen | Accept anyway |
| 152 | `guard_as_new` | Als neuen Ordner behandeln | Treat as a new folder |
| 153 | `perm_incomplete` | Einrichtung unvollständig | Setup incomplete |
| 154 | `perm_grant` | Erteilen | Grant |
| 155 | `perm_granted` | ✓ erledigt | ✓ done |
| 156 | `perm_open` | Öffnen | Open |
| 157 | `perm_media` | Zugriff auf Fotos & Videos | Access to photos & videos |
| 158 | `perm_notifications` | Benachrichtigungen (Fortschritt) | Notifications (progress) |
| 159 | `perm_battery` | Akku: LeoSync in der Liste auf „Nicht optimieren“ stellen (zuverlässige Hintergrund-Synchronisierung) | Battery: set LeoSync to “Not optimised” in the list (reliable background sync) |
| 160 | `home_sync_deferred_snack` | Wird nach der laufenden Synchronisierung gestartet. | Will start after the current sync. |
| 161 | `home_next_all` | Danach: alle Profile | Next: all profiles |
| 162 | `home_next_auto` | Danach folgt eine weitere Synchronisierung. | Another sync follows. |
| 163 | `perm_blocked_title` | Berechtigung gesperrt | Permission blocked |
| 164 | `perm_blocked_text` | Android fragt nicht mehr. Öffne App-Info → Berechtigungen und erlaube den Zugriff. | Android no longer asks. Open App info → Permissions and allow the access. |

## Einstellungen

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 165 | `settings_notifications` | Benachrichtigungen | Notifications |
| 166 | `settings_transfer` | Übertragung | Transfer |
| 167 | `settings_permissions` | App-Berechtigungen | App permissions |
| 168 | `settings_app` | Sprache & Farben | Language & colours |
| 169 | `settings_diagnose` | Diagnose & Sicherung | Diagnostics & backup |
| 170 | `settings_help` | Hilfe & Produktseite | Help & product page |
| 171 | `settings_notify_summary` | Meldung nach jeder Synchronisierung | Message after every sync |
| 172 | `settings_notify_summary_sub` | z. B. „3 Dateien übertragen“ | e.g. “3 files transferred” |
| 173 | `settings_notify_hints` | Hinweise | Hints |
| 174 | `settings_notify_hints_sub` | Ordnerauswahl nötig, Konflikte, Dateien entfernen, Fehler. Erscheinen auch ohne Benachrichtigung auf der Startseite. | Folder selection needed, conflicts, removing files, errors. Also shown on the home screen without a notification. |
| 175 | `settings_notify_fixed` | Die Fortschrittsanzeige während einer Synchronisierung und „Pausiert – wartet auf WLAN“ lassen sich nicht abschalten: Android verlangt sie, damit die Synchronisierung im Hintergrund weiterlaufen bzw. fortgesetzt werden kann. | The progress display during a sync and “Paused – waiting for Wi-Fi” cannot be turned off: Android requires them so the sync can keep running or resume in the background. |
| 176 | `settings_notify_android` | Android-Einstellungen für Benachrichtigungen | Android notification settings |
| 177 | `settings_stale` | Erinnerung | Reminder |
| 178 | `settings_stale_switch` | Erinnern, wenn lange nicht gesichert | Remind me when nothing was backed up for a long time |
| 179 | `settings_stale_sub` | Nur wenn neue Fotos/Videos warten. Wiederholt sich alle %1$s Tage. | Only when new photos/videos are waiting. Repeats every %1$s days. |
| 180 | `settings_stale_days` | Nach … Tagen ohne Sicherung | After … days without backup |
| 181 | `settings_auto` | Automatik | Automatic |
| 182 | `settings_auto_wifi` | Synchronisieren beim Verbinden mit einem WLAN | Sync when connecting to a Wi-Fi network |
| 183 | `settings_auto_wifi_sub` | Startet sofort, sobald das Handy mit einem WLAN verbunden wird | Starts as soon as the phone connects to a Wi-Fi network |
| 184 | `settings_auto_offwifi` | Auch über mobile Daten oder VPN synchronisieren | Also sync over mobile data or VPN |
| 185 | `settings_auto_offwifi_sub` | Auch ausserhalb des WLANs: Startet bei neuen Fotos, über das Sicherheitsnetz und die Prüfung der Ordner-Profile. Kann viel Datenvolumen verbrauchen und Kosten beim Mobilfunkabo verursachen (z. B. im Ausland). Der PC muss erreichbar sein (VPN). | Also away from Wi-Fi: starts on new photos, by the safety net and by folder profile checks. May use a lot of mobile data and cause costs with your mobile plan (e.g. roaming). The PC must be reachable (VPN). |
| 186 | `settings_auto_new` | Neue Fotos/Videos sofort übertragen | Transfer new photos/videos right away |
| 187 | `settings_auto_new_sub` | Nur, wenn gerade ein WLAN verbunden ist (mit dem Schalter für mobile Daten oder VPN auch ohne WLAN) | Only while a Wi-Fi network is connected (also on mobile data or VPN if that switch is on) |
| 188 | `settings_auto_charging` | Nur beim Laden | Only while charging |
| 189 | `settings_auto_charging_sub` | Automatische Synchronisierungen nur am Ladegerät (manuelles Synchronisieren immer möglich) | Automatic syncs only on the charger (manual sync always possible) |
| 190 | `settings_min_age` | Mindestalter für Fotos (Minuten) | Minimum photo age (minutes) |
| 191 | `settings_min_age_hint` | Gilt für Fotoprofile. Neue Fotos und Videos werden übertragen, sobald das neuste davon dieses Alter erreicht hat. So kommt eine ganze Serie in einem Durchgang auf den PC, und Fotos, die gerade bearbeitet werden, werden nicht zu früh übertragen. | Applies to photo profiles. New photos and videos are transferred once the newest of them has reached this age. A whole series is sent in one run, and photos still being edited are not transferred too early. |
| 192 | `settings_folder_check` | Ordner-Profile: Prüfintervall (Minuten) | Folder profiles: check interval (minutes) |
| 193 | `settings_folder_check_hint` | Gilt nur für Ordner-Profile: So oft fragt die App den PC nach Änderungen (mindestens 15), solange das Handy im WLAN ist (mit dem Schalter für mobile Daten oder VPN auch dort), und zusätzlich sofort beim Verbinden. Fotoprofile richten sich nach dem Mindestalter. | Applies only to folder profiles: how often the app asks the PC for changes (at least 15) while the phone is on Wi-Fi (also on mobile data or VPN if that switch is on), and also right when connecting. Photo profiles follow the minimum photo age. |
| 194 | `settings_err_folder_check` | Bitte eine Zahl von 15 bis 1440 eingeben. | Enter a number from 15 to 1440. |
| 195 | `settings_parallel` | Parallele Übertragungen | Parallel transfers |
| 196 | `settings_parallel_value` | Gleichzeitige Übertragungen: %1$s | Simultaneous transfers: %1$s |
| 197 | `settings_parallel_hint` | Mehr Verbindungen beschleunigen viele kleine Dateien. Bei grossen Videos bringt es wenig. Standard: 3 | More connections speed up many small files. For large videos it helps little. Default: 3 |
| 198 | `settings_perm_title` | Berechtigungen | Permissions |
| 199 | `settings_perm_hint` | Diese Berechtigungen braucht LeoSync für die automatische Synchronisierung im Hintergrund. | LeoSync needs these permissions for automatic syncing in the background. |
| 200 | `settings_perm_app_info` | App-Info öffnen | Open app info |
| 201 | `settings_vendor_extra` | Zusätzlich bei %1$s: | Additionally on %1$s: |
| 202 | `settings_vendor_note` | Die Bezeichnungen können je nach Software-Stand leicht abweichen. | The labels may differ slightly depending on the software version. |
| 203 | `settings_vendor_web` | Anleitung im Browser | Instructions in the browser |
| 204 | `settings_language` | Sprache | Language |
| 205 | `settings_language_system` | Systemsprache | System language |
| 206 | `settings_language_hint` | „Systemsprache“ zeigt Deutsch, wenn das Handy auf Deutsch eingestellt ist, sonst Englisch. | “System language” shows German if the phone is set to German, otherwise English. |
| 207 | `settings_colors` | Farben | Colours |
| 208 | `settings_colors_leosync` | LeoSync-Design (Standard) | LeoSync design (default) |
| 209 | `settings_colors_system` | Systemfarben (ab Android 12) | System colours (Android 12+) |
| 210 | `settings_colors_hint` | Systemfarben passen sich deinem Hintergrundbild an. Hell oder dunkel richtet sich immer nach den Handy-Einstellungen. | System colours follow your wallpaper. Light or dark always follows your phone settings. |
| 211 | `settings_geo_loading` | Lade Länderdaten… | Loading country data… |
| 212 | `settings_geo_loaded` | %1$s Länder geladen (offline) | %1$s countries loaded (offline) |
| 213 | `settings_geo_missing` | Länderdaten fehlen – Ordner werden ohne Land angelegt | Country data missing – folders are created without a country |
| 214 | `settings_country_folders` | Länderordner | Country folders |
| 215 | `settings_home_country` | Heimatland | Home country |
| 216 | `settings_home_country_hint` | Fotos aus deinem Heimatland kommen ohne Länderordner in den Monatsordner, Fotos aus anderen Ländern in einen Ordner mit dem Landesnamen. Fotos ohne Standort bleiben immer ohne Land. Gilt für alle Fotoprofile mit Ländersortierung. | Photos from your home country go into the month folder without a country folder, photos from other countries into a folder with the country name. Photos without a location always stay without a country. Applies to all photo profiles that sort by country. |
| 217 | `settings_home_country_hint_none` | Jedes Land mit Standort bekommt einen Ordner, auch dein eigenes. Fotos ohne Standort bleiben ohne Land. Gilt für alle Fotoprofile mit Ländersortierung. | Every country with a location gets a folder, including your own. Photos without a location stay without a country. Applies to all photo profiles that sort by country. |
| 218 | `home_not_set` | Nicht festgelegt | Not set |
| 219 | `home_none` | Kein Heimatland | No home country |
| 220 | `home_none_quoted` | «Kein Heimatland» | “No home country” |
| 221 | `home_none_sub` | Jedes Land bekommt einen Ordner, auch deins | Every country gets a folder, including yours |
| 222 | `home_choose` | Auswählen… | Choose… |
| 223 | `home_dialog_title` | Heimatland wählen | Choose home country |
| 224 | `home_search` | Land suchen | Search country |
| 225 | `home_search_empty` | Kein Land gefunden | No country found |
| 226 | `home_unset_title` | Heimatland nicht festgelegt | Home country not set |
| 227 | `home_unset_text` | Für Fotoprofile mit Länderordnern ist kein Heimatland festgelegt. Wähle es oben aus. | No home country is set for photo profiles that sort by country. Choose it above. |
| 228 | `home_change_title` | Heimatland ändern? | Change home country? |
| 229 | `home_change_intro` | Heimatland neu: %2$s (bisher: %1$s). Gilt ab dem nächsten Lauf für neue Fotos in allen Fotoprofilen mit Ländersortierung. | From %1$s to %2$s. Applies from the next run to new photos in all photo profiles that sort by country. |
| 230 | `home_change_country_to_country` | Neue Fotos aus dem bisherigen Heimatland (%1$s) bekommen einen Länderordner, neue Fotos aus dem neuen Heimatland (%2$s) keinen. | New photos from %1$s get a country folder, new photos from %2$s do not. |
| 231 | `home_change_country_to_none` | Neue Fotos aus allen Ländern bekommen einen Länderordner, auch aus dem bisherigen Heimatland (%1$s). | New photos from every country get a country folder, including %1$s. |
| 232 | `home_change_none_to_country` | Neue Fotos aus dem neuen Heimatland (%1$s) bekommen keinen Länderordner, die aus anderen Ländern weiterhin. | New photos from %1$s get no country folder, those from other countries still do. |
| 233 | `home_change_note` | Bereits abgelegte Fotos werden nicht verschoben, nichts geht verloren und es entstehen keine Dubletten; in einem Monat können beide Ablagen vorkommen. Wo du Ordner umbenannt hast, fragt LeoSync gegebenenfalls nach. | Photos that are already stored are not moved, nothing is lost and no duplicates are created; both layouts can appear in one month. If you renamed folders, LeoSync may ask where files should go. |
| 234 | `home_change_confirm` | Ändern | Change |
| 235 | `settings_diag_title` | Beta / Diagnose | Beta / Diagnostics |
| 236 | `settings_diag_hint` | Sammelt Angaben zu Gerät, Hintergrund-Einschränkungen, Berechtigungen, Profilen und den letzten Läufen und kopiert sie in die Zwischenablage. Passwörter, Benutzernamen, IP-Adressen, Rechner-, WLAN- und Ordnernamen, Pfade und genaue Dateinamen fehlen oder sind maskiert. Geräte-ID: %1$s | Collects details about the device, background restrictions, permissions, profiles and the latest runs and copies them to the clipboard. Passwords, user names, IP addresses, computer, Wi-Fi and folder names, paths and exact file names are left out or masked. Device ID: %1$s |
| 237 | `settings_diag_failed` | Diagnose fehlgeschlagen: %1$s | Diagnostics failed: %1$s |
| 238 | `settings_diag_busy` | Sammle Daten… | Collecting data… |
| 239 | `settings_report` | Problem melden | Report a problem |
| 240 | `settings_report_hint` | Öffnet die Mail-App mit einer Nachricht an %1$s und den Diagnosedaten im Anhang. Es wird nichts automatisch gesendet: Nachricht prüfen und selbst senden. Die Daten können Serveradressen und Dateinamen enthalten (keine Passwörter). | Opens your mail app with a message to %1$s and the diagnostic data attached. Nothing is sent automatically: check the message and send it yourself. The data may contain server addresses and file names (no passwords). |
| 241 | `settings_report_no_mail` | Keine Mail-App gefunden. Die Adresse %1$s wurde in die Zwischenablage kopiert. | No mail app found. The address %1$s was copied to the clipboard. |
| 242 | `report_subject` | LeoSync %1$s – Problembericht | LeoSync %1$s – problem report |
| 243 | `report_body` | Bitte beschreibe hier das Problem (was hast du gemacht, was hast du erwartet, was ist passiert?): /  /  | Please describe the problem here (what did you do, what did you expect, what happened?): /  /  |
| 244 | `report_chooser` | Problem melden | Report a problem |
| 245 | `settings_diag_copy` | Diagnosedaten kopieren | Copy diagnostic data |
| 246 | `settings_diag_share` | Diagnosedaten als Datei teilen | Share diagnostic data as a file |
| 247 | `diag_file_name` | LeoSync-Diagnose_%1$s.txt | LeoSync-Diagnostics_%1$s.txt |
| 248 | `settings_about` | LeoSync %1$s – Open Source (MIT) | LeoSync %1$s – Open Source (MIT) |
| 249 | `settings_diag_copied` | Diagnosedaten in die Zwischenablage kopiert | Diagnostic data copied to the clipboard |
| 250 | `settings_err_days` | Bitte eine Zahl von 1 bis 365 eingeben. | Enter a number from 1 to 365. |
| 251 | `settings_err_minutes` | Bitte eine Zahl von 0 bis 1440 eingeben. | Enter a number from 0 to 1440. |

## Profil und Assistent

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 252 | `profile_default_photos` | Fotos | Photos |
| 253 | `profile_default_folder` | Ordner | Folder |
| 254 | `profile_folder_unusable` | Dieser Ordner kann nicht verwendet werden. Bitte einen Unterordner wählen. | This folder cannot be used. Please choose a subfolder. |
| 255 | `profile_no_persistent_access` | Für diesen Ordner wurde kein dauerhafter Zugriff erteilt. | No permanent access was granted for this folder. |
| 256 | `profile_saved_toast` | Gespeichert | Saved |
| 257 | `profile_title_new` | Neues Profil | New profile |
| 258 | `profile_title_edit` | Profil bearbeiten | Edit profile |
| 259 | `profile_step` | Schritt %1$s von %2$s: %3$s | Step %1$s of %2$s: %3$s |
| 260 | `profile_step_optional` | Schritt %1$s von %2$s: %3$s (optional) | Step %1$s of %2$s: %3$s (optional) |
| 261 | `profile_general` | Allgemein | General |
| 262 | `profile_name` | Profilname | Profile name |
| 263 | `profile_active` | Profil aktiv | Profile active |
| 264 | `profile_type_mirror` | Typ: %1$s – 1:1-Spiegelung mit Unterordnern | Type: %1$s – 1:1 mirror with subfolders |
| 265 | `profile_type_photos` | Typ: %1$s | Type: %1$s |
| 266 | `profile_local_folder` | Ordner auf dem Handy | Folder on the phone |
| 267 | `profile_no_folder_yet` | Noch kein Ordner gewählt. | No folder chosen yet. |
| 268 | `profile_access_lost` | Zugriff verloren – bitte erneut wählen. | Access lost – please choose again. |
| 269 | `profile_choose_folder` | Ordner wählen… | Choose folder… |
| 270 | `profile_choose_other_folder` | Anderen Ordner wählen… | Choose another folder… |
| 271 | `profile_local_folder_hint` | Alle Dateien in diesem Ordner und seinen Unterordnern werden mit dem PC abgeglichen. Android fragt einmalig, ob LeoSync auf den Ordner zugreifen darf (nötig für alle Dateitypen). | All files in this folder and its subfolders are compared with the PC. Android asks once whether LeoSync may access the folder (needed for all file types). |
| 272 | `profile_sources` | Quellordner auf dem Handy | Source folders on the phone |
| 273 | `profile_sources_empty` | Noch kein Ordner gewählt (z. B. DCIM/Camera). | No folder chosen yet (e.g. DCIM/Camera). |
| 274 | `profile_remove` | Entfernen | Remove |
| 275 | `profile_add_folder` | Ordner hinzufügen… | Add folder… |
| 276 | `profile_sources_hint` | Öffnet die Android-Dateiauswahl: Ordner wählen und „Diesen Ordner verwenden“ tippen. Kamera-Fotos liegen meist in „DCIM/Camera“, Bildschirmfotos in „Pictures/Screenshots“. | Opens the Android file picker: choose a folder and tap “Use this folder”. Camera photos are usually in “DCIM/Camera”, screenshots in “Pictures/Screenshots”. |
| 277 | `profile_sources_separate` | Getrennt ablegen, z. B. Kamera und WhatsApp oder Fotos und Videos? Nutze bei der Ordnerstruktur die Trenn-Schalter, oder lege je ein eigenes Profil mit eigenem Zielordner an. | Want to keep things apart, e.g. camera and WhatsApp or photos and videos? Use the separation switches under the folder structure, or create separate profiles, each with its own target folder. |
| 278 | `profile_sources_separate_locked` | Bereits Gesichertes wird nicht umsortiert. Für getrennte Ordner lege ein weiteres Profil mit eigenem Zielordner an und entferne die Quelle oder den Typ hier. Das neue Profil überträgt diese Dateien erneut in den neuen Ordner. | Files already backed up are not re-sorted. For separate folders, create another profile with its own target folder and remove that source or type here. The new profile transfers those files again into the new folder. |
| 279 | `profile_subfolders` | Unterordner einbeziehen | Include subfolders |
| 280 | `profile_subfolders_sub` | Auch Fotos in Ordnern innerhalb der gewählten Ordner sichern | Also back up photos in folders inside the chosen folders |
| 281 | `profile_photos` | Fotos | Photos |
| 282 | `profile_videos` | Videos | Videos |
| 283 | `profile_target` | Ziel (Windows-Freigabe) | Target (Windows Share) |
| 284 | `profile_copy_credentials_button` | Zugangsdaten übernehmen… | Copy credentials… |
| 285 | `profile_copy_credentials_title` | Zugangsdaten übernehmen | Copy credentials |
| 286 | `profile_copy_credentials_hint` | Übernimmt Benutzer, Passwort und Domäne. Der Freigabe-Pfad wird nur eingetragen, wenn er noch leer ist. | Copies user, password and domain. The Share path is only filled in if it is still empty. |
| 287 | `profile_copy_credentials_profiles` | Verwendet in: %1$s | Used in: %1$s |
| 288 | `profile_credentials_copied` | Zugangsdaten von „%1$s“ übernommen | Credentials of “%1$s” copied |
| 289 | `profile_share_path` | Freigabe-Pfad | Share path |
| 290 | `profile_share_example` | Fotos | Photos |
| 291 | `profile_share_format` | Es reicht der PC, z. B. \\192.168.1.20. Freigabe und Ordner wählst du danach mit „Ordner auf dem PC wählen…“. Eintippen geht auch: \\Server\Freigabe\Ordner (IP-Adresse oder Name). | The PC is enough, e.g. \\192.168.1.20. Then pick the Share and folder with “Choose folder on the PC…”. Typing works too: \\Server\Share\Folder (IP address or name). |
| 292 | `profile_pick_pc_folder` | Ordner auf dem PC wählen… | Choose folder on the PC… |
| 293 | `pcsearch_button` | PC im Heimnetz suchen | Find PC on home network |
| 294 | `pcsearch_again_button` | PC neu suchen | Find PC again |
| 295 | `pcsearch_title` | PC im Heimnetz | PC on your home network |
| 296 | `pcsearch_running` | Suche läuft … %1$d von %2$d Adressen | Searching… %1$d of %2$d addresses |
| 297 | `pcsearch_only_wifi` | Nur im WLAN und nur jetzt. Während der Suche werden keine Zugangsdaten gesendet. | Only on Wi-Fi, only now. No sign-in data is sent during the search. |
| 298 | `pcsearch_no_wifi` | Keine WLAN-Verbindung. Verbinde das Handy mit deinem Heimnetz und versuche es erneut. Du kannst die Adresse auch von Hand eingeben. | Not connected to Wi-Fi. Connect the phone to your home network and try again. You can also enter the address by hand. |
| 299 | `pcsearch_no_permission` | Android erlaubt LeoSync den Zugriff aufs lokale Netz nicht. Erlaube für LeoSync in den Handy-Einstellungen «Lokales Netzwerk» (bzw. «Geräte in der Nähe») oder gib die Adresse von Hand ein. | Android does not allow LeoSync to access the local network. Allow “Local network” (or “Nearby devices”) for LeoSync in the phone settings, or enter the address by hand. |
| 300 | `pcsearch_none` | Kein PC gefunden. Prüfe, ob der PC eingeschaltet und die Dateifreigabe aktiv ist, oder gib die Adresse von Hand ein. | No PC found. Check that the PC is switched on and file sharing is enabled, or enter the address by hand. |
| 301 | `pcsearch_pick_hint` | Tippe auf deinen PC. Auch andere Geräte mit Dateifreigabe (zum Beispiel ein NAS) erscheinen: wähle das richtige. | Tap your PC. Other devices with file sharing (for example a NAS) are listed too: pick the right one. |
| 302 | `pcsearch_no_name` | Name unbekannt | Name unknown |
| 303 | `pcsearch_again_title` | PC neu suchen | Find PC again |
| 304 | `pcsearch_again_found_title` | PC gefunden | PC found |
| 305 | `pcsearch_again_none` | Dein PC wurde in diesem Netz nicht gefunden. Es wurde nichts geändert. Prüfe, ob der PC eingeschaltet und das Handy im selben WLAN ist. | Your PC was not found on this network. Nothing was changed. Check that the PC is on and the phone is on the same Wi-Fi. |
| 306 | `pcsearch_again_multiple` | Mehrere Geräte melden sich als dein PC (%1$s). Es wurde nichts geändert. Gib die richtige Adresse von Hand ein. | Several devices answer as your PC (%1$s). Nothing was changed. Enter the correct address by hand. |
| 307 | `pcsearch_again_unchanged` | Dein PC antwortet unter der gespeicherten Adresse %1$s. Nichts zu ändern. | Your PC answers at the saved address %1$s. Nothing to change. |
| 308 | `pcsearch_again_found` | Dein PC wurde unter %1$s gefunden (bisher %2$s). Neue Adresse für alle Profile dieses PCs übernehmen? | Your PC was found at %1$s (so far %2$s). Use the new address for all profiles on this PC? |
| 309 | `pcsearch_again_apply` | Übernehmen | Use address |
| 310 | `pcsearch_again_done` | Adresse aktualisiert: %1$s | Address updated: %1$s |
| 311 | `pcsearch_close` | Schliessen | Close |
| 312 | `pcsearch_retry` | Erneut suchen | Search again |
| 313 | `pcsearch_picked_hint` | Adresse übernommen. Gib Benutzer und Passwort ein und tippe auf «Verbindung testen». | Address added. Enter user and password and tap “Test connection”. |
| 314 | `profile_user` | Benutzer | User |
| 315 | `profile_password` | Passwort | Password |
| 316 | `profile_domain` | Domäne / PC-Name (optional) | Domain / PC name (optional) |
| 317 | `profile_domain_hint` | Bei einem lokalen Windows-Konto meist leer lassen. Microsoft-Konto: E-Mail-Adresse als Benutzer. | Usually leave empty for a local Windows account. Microsoft account: use the e-mail address as user. |
| 318 | `profile_test` | Verbindung testen | Test connection |
| 319 | `profile_add` | Hinzufügen | Add |
| 320 | `profile_direction` | Richtung und Änderungen | Direction and changes |
| 321 | `profile_direction_hint` | In welche Richtung wird abgeglichen? | In which direction should it sync? |
| 322 | `profile_propagate` | Löschungen übernehmen | Apply deletions |
| 323 | `profile_propagate_sub` | Wird eine Datei auf einer Seite gelöscht, kommt sie auf der anderen Seite in den Ordner „%1$s“. Aus: gelöschte Dateien werden wiederhergestellt. | If a file is deleted on one side, it goes to the folder “%1$s” on the other side. Off: deleted files are restored. |
| 324 | `profile_keep_versions` | Alte Versionen im Papierkorb behalten | Keep old versions in the trash |
| 325 | `profile_keep_versions_sub` | Wird eine Datei überschrieben, kommt die alte Version in den Ordner „%1$s“ und lässt sich über den Papierkorb zurückholen. Braucht etwas mehr Speicher. | If a file is overwritten, the old version goes to the folder “%1$s” and can be brought back via the trash. Needs a bit more storage. |
| 326 | `profile_trash_days` | Papierkorb leeren nach … Tagen | Empty trash after … days |
| 327 | `profile_trash_days_hint` | Ältere Einträge in „%1$s“ werden auf Handy und PC endgültig gelöscht. 0 = nie. Standard: 30 | Older entries in “%1$s” are permanently deleted on phone and PC. 0 = never. Default: 30 |
| 328 | `profile_conflict_question` | Wenn eine Datei auf beiden Seiten geändert wurde: | If a file was changed on both sides: |
| 329 | `profile_conflict_newer_hint` | Die ältere Version wird in den Papierkorb verschoben, nicht gelöscht. Liegen die Änderungszeiten weniger als 2 Minuten auseinander oder gab es noch keine Synchronisierung, fragt LeoSync nach. | The older version is moved to the trash, not deleted. If the modification times are less than 2 minutes apart, or there has been no sync yet, LeoSync asks instead. |
| 330 | `profile_after_upload` | Nach erfolgreicher Übertragung | After a successful transfer |
| 331 | `profile_after_upload_hint` | Was passiert mit den Fotos auf dem Handy, wenn sie sicher auf dem PC liegen? | What happens to the photos on the phone once they are safely on the PC? |
| 332 | `profile_delete_hint` | Dateien werden nur entfernt, wenn der Upload geprüft wurde (Grösse + Prüfsumme). Android fragt dabei einmal pro Durchgang nach Bestätigung. | Files are only removed if the upload was verified (size + checksum). Android asks for confirmation once per run. |
| 333 | `profile_delete_final_hint` | Achtung: Endgültig gelöschte Fotos kommen nicht in den Papierkorb der Galerie und lassen sich auf dem Handy nicht wiederherstellen. Sie sind danach nur noch auf dem PC. | Caution: permanently deleted photos do not go to the gallery trash and cannot be restored on the phone. Afterwards they only exist on the PC. |
| 334 | `profile_delete_trash_android10_hint` | Android 10 hat keinen Papierkorb: Die Fotos werden nach der Sicherung endgültig vom Handy gelöscht. | Android 10 has no trash: after the backup the photos are permanently deleted from the phone. |
| 335 | `profile_verify` | Prüfung nach dem Hochladen | Check after upload |
| 336 | `profile_verify_hint` | Liest die Datei auf dem PC zurück und vergleicht sie mit dem Original. Gründlicher heisst sicherer, aber langsamer. | Reads the file back from the PC and compares it with the original. More thorough means safer, but slower. |
| 337 | `profile_verify_required` | Mindestens „Wenig“ ist Pflicht, weil Dateien vom Handy entfernt werden. | At least “Low” is required because files are removed from the phone. |
| 338 | `verify_low` | Wenig | Low |
| 339 | `verify_low_sub` | Anfang, Mitte und Ende (192 KB pro Datei) | Start, middle and end (192 KB per file) |
| 340 | `verify_medium` | Mittel | Medium |
| 341 | `verify_medium_sub` | Bis 32 MB die ganze Datei, darüber 32 Stichproben (2 MB). Standard | Up to 32 MB the whole file, above that 32 samples (2 MB). Default |
| 342 | `verify_high` | Viel | High |
| 343 | `verify_high_sub` | Bis 256 MB die ganze Datei, darüber 128 Stichproben (8 MB) | Up to 256 MB the whole file, above that 128 samples (8 MB) |
| 344 | `verify_full` | Komplett | Complete |
| 345 | `verify_full_sub` | Die ganze Datei. Braucht deutlich mehr Zeit und viel Akku. | The whole file. Takes much more time and a lot of battery. |
| 346 | `verify_full_title` | Komplett prüfen? | Check completely? |
| 347 | `verify_full_text` | Jede Datei wird nach dem Hochladen vollständig vom PC zurückgelesen. Bei Videos dauert die Sicherung dadurch etwa doppelt so lange und braucht deutlich mehr Akku. | Every file is read back completely from the PC after uploading. For videos the backup takes about twice as long and uses considerably more battery. |
| 348 | `verify_full_confirm` | Komplett prüfen | Check completely |
| 349 | `verify_raised` | Prüfung auf „Mittel“ gestellt: Wer Fotos vom Handy entfernt, braucht eine Prüfung. | Check set to “Medium”: removing photos from the phone requires a check. |
| 350 | `profile_filter` | Filter (optional) | Filter (optional) |
| 351 | `profile_filter_include` | Nur diese Dateien | Only these files |
| 352 | `profile_filter_exclude` | Diese Dateien ausschliessen | Exclude these files |
| 353 | `profile_filter_hint` | Mehrere Muster mit Komma oder Zeilenumbruch trennen. * = beliebig, ? = ein Zeichen, Ordner/** = alles in diesem Ordner. Ist „Nur diese Dateien“ leer, gilt alles. „Ausschliessen“ hat Vorrang. | Separate several patterns with a comma or line break. * = anything, ? = one character, folder/** = everything in this folder. If “Only these files” is empty, everything counts. “Exclude” takes precedence. |
| 354 | `profile_section_unset` | Nicht eingestellt – antippen zum Öffnen | Not set – tap to open |
| 355 | `profile_section_collapse` | Einklappen | Collapse |
| 356 | `profile_section_collapsed_value` | Eingeklappt, Wert: %1$s – antippen zum Öffnen | Collapsed, value: %1$s – tap to open |
| 357 | `profile_guard` | Schutzbremse (optional) | Safety brake (optional) |
| 358 | `profile_guard_percent` | Nachfragen, wenn mehr als … % gelöscht oder ersetzt würden | Ask if more than … % would be deleted or replaced |
| 359 | `profile_guard_hint` | Sollen auf einmal mehr als so viele Prozent der Dateien in den Papierkorb oder durch eine geänderte Version der anderen Seite ersetzt werden, hält die Synchronisierung an und fragt dich zuerst. Standard: 20. Unabhängig davon fragt LeoSync immer ab 100 Löschungen oder 100 ersetzten Dateien auf einmal und wenn ein ganzer Unterordner mit mehr als 5 Dateien verschwinden würde. Bei höchstens 5 Dateien im Profil nur, wenn alle gelöscht oder ersetzt würden. | If more than this percentage of files would go to the trash or be replaced by a changed version from the other side at once, the sync stops and asks you first. Default: 20. Regardless of this, LeoSync always asks from 100 deletions or 100 replaced files at once and when a whole subfolder with more than 5 files would disappear. With at most 5 files in the profile only if all would be deleted or replaced. |
| 360 | `profile_next` | Weiter | Next |
| 361 | `profile_optional_hint` | Die weiteren Schritte sind optional – du kannst jetzt schon speichern. | The remaining steps are optional – you can already save now. |
| 362 | `profile_simulation` | Simulation | Simulation |
| 363 | `profile_simulation_hint` | Zeigt, was beim Synchronisieren mit diesem Profil passieren würde – ohne etwas zu übertragen. | Shows what would happen when syncing with this profile – without transferring anything. |
| 364 | `profile_simulate` | Simulieren | Simulate |
| 365 | `profile_simulation_save_first` | Zuerst speichern – simuliert wird der gespeicherte Stand. | Save first – the saved state is simulated. |
| 366 | `profile_maintenance` | Wartung | Maintenance |
| 367 | `profile_maintenance_hint` | Vergisst, welche Dateien bereits übertragen wurden. Bei der nächsten Synchronisierung wird alles mit der Freigabe abgeglichen (identische Dateien werden nicht erneut übertragen). | Forgets which files were already transferred. The next sync compares everything with the Share (identical files are not transferred again). |
| 368 | `profile_reset` | Abgleichstand zurücksetzen | Reset sync status |
| 369 | `profile_delete_button` | Profil löschen | Delete profile |
| 370 | `profile_maintenance_closed` | Abgleichstand zurücksetzen, Profil löschen – antippen zum Öffnen | Reset sync status, delete profile – tap to open |
| 371 | `profile_delete_section_hint` | Löscht Einstellungen und Abgleichstand dieses Profils. Dateien auf Handy und PC bleiben erhalten. | Deletes the settings and sync status of this profile. Files on the phone and PC are kept. |
| 372 | `profile_delete_title` | Profil löschen? | Delete profile? |
| 373 | `profile_delete_text` | Einstellungen und Abgleichstand dieses Profils werden gelöscht. Dateien auf Handy und PC bleiben erhalten. | Settings and sync status of this profile are deleted. Files on the phone and PC are kept. |
| 374 | `profile_created_title` | Profil gespeichert | Profile saved |
| 375 | `profile_created_text` | Wie weiter? Bis du dieses Profil einmal synchronisierst, startet es nicht automatisch. So kannst du zuerst in Ruhe simulieren. | What next? Until you sync this profile once, it does not start automatically. That way you can simulate first. |
| 376 | `profile_later` | Später | Later |
| 377 | `profile_leave_title` | Änderungen speichern? | Save changes? |
| 378 | `profile_leave_text` | Du hast Änderungen an diesem Profil noch nicht gespeichert. | You have unsaved changes to this profile. |
| 379 | `profile_exists_title` | Profil existiert bereits | Profile already exists |
| 380 | `profile_overlap_title` | Profile überschneiden sich | Profiles overlap |
| 381 | `profile_not_saved` | Das Profil wurde nicht gespeichert. | The profile was not saved. |
| 382 | `profile_layout_blocked_title` | Ordnerstruktur passt nicht | Folder structure does not match |
| 383 | `profile_layout_title` | Ordnerstruktur | Folder structure |
| 384 | `profile_layout_pick_title` | Ordnerstruktur wählen | Choose folder structure |
| 385 | `profile_layout_hint` | Struktur, Länder-Schalter und Trenn-Schalter können nach der ersten Synchronisierung nicht mehr geändert werden. | The structure, the country switch and the separation switches can no longer be changed after the first synchronisation. |
| 386 | `profile_layout_example_none` | Ohne Land: 2026\06\IMG_1.jpg | Without a country: 2026\06\IMG_1.jpg |
| 387 | `profile_layout_example_none_year` | Ohne Land: 2026\IMG_1.jpg | Without a country: 2026\IMG_1.jpg |
| 388 | `profile_layout_ex_month_suffix` | Beispiel: 2026\06 - Ägypten\IMG_1.jpg | Example: 2026\06 - Egypt\IMG_1.jpg |
| 389 | `profile_layout_ex_country_folder` | Beispiel: 2026\Ägypten\06\IMG_1.jpg | Example: 2026\Egypt\06\IMG_1.jpg |
| 390 | `profile_layout_ex_country_subfolder` | Beispiel: 2026\06\Ägypten\IMG_1.jpg | Example: 2026\06\Egypt\IMG_1.jpg |
| 391 | `profile_layout_ex_month_only` | Beispiel: 2026\06\IMG_1.jpg | Example: 2026\06\IMG_1.jpg |
| 392 | `profile_layout_ex_year_only` | Beispiel: 2026\IMG_1.jpg | Example: 2026\IMG_1.jpg |
| 393 | `profile_layout_ex_year_country_suffix` | Beispiel: 2026 - Ägypten\IMG_1.jpg | Example: 2026 - Egypt\IMG_1.jpg |
| 394 | `profile_layout_ex_year_country_subfolder` | Beispiel: 2026\Ägypten\IMG_1.jpg | Example: 2026\Egypt\IMG_1.jpg |
| 395 | `profile_layout_ex_flat` | Beispiel: DCIM\Camera\IMG_1.jpg | Example: DCIM\Camera\IMG_1.jpg |
| 396 | `profile_layout_country_switch` | Nach Land sortieren | Sort by country |
| 397 | `profile_layout_country_hint` | Fotos mit Standort im Ausland kommen in einen Ordner mit dem Landesnamen. Heimatland und Fotos ohne Standort bleiben ohne Land. | Photos taken abroad go into a folder with the country name. Home country and photos without a location stay without a country. |
| 398 | `profile_layout_country_hint_none` | Fotos mit Standort kommen in einen Ordner mit dem Landesnamen, auch aus deinem Heimatland. Fotos ohne Standort bleiben ohne Land. | Photos with a location go into a folder with the country name, including those from your home country. Photos without a location stay without a country. |
| 399 | `profile_home_title` | Heimatland | Home country |
| 400 | `profile_home_ask` | Wo ist dein Zuhause? Fotos von hier kommen ohne Länderordner in den Monatsordner, Fotos aus anderen Ländern in einen Ordner mit dem Landesnamen. Wähle «Kein Heimatland», wenn auch Fotos von zu Hause einen Länderordner bekommen sollen. | Where is home? Photos from here go into the month folder without a country folder, photos from other countries into a folder with the country name. Choose “No home country” if photos from home should get a country folder too. |
| 401 | `profile_home_ask_more` | Das gilt für alle Fotoprofile und lässt sich später in «Sprache & Farben» ändern. | This applies to all photo profiles and can be changed later in “Language & colours”. |
| 402 | `profile_home_value` | Heimatland: %1$s | Home country: %1$s |
| 403 | `profile_home_value_none` | Heimatland: keines | Home country: none |
| 404 | `profile_home_set_more` | Gilt für alle Fotoprofile. Änderung unter «Sprache & Farben». | Applies to all photo profiles. Change it under “Language & colours”. |
| 405 | `wizard_missing_home` | Wähle dein Heimatland oder «Kein Heimatland». | Choose your home country or “No home country”. |
| 406 | `profile_layout_country_flat` | Bei «Struktur beibehalten» nicht verfügbar: Die Ordner des Handys werden übernommen. | Not available for “Keep structure”: the phone’s folders are kept. |
| 407 | `profile_layout_flat_hint` | Die Ordner des Handys bleiben erhalten, es gibt keine Jahres-, Monats- oder Länderordner. Verschiebst oder benennst du Fotos auf dem Handy um, werden sie im neuen Ordner erneut gesichert; die alte Kopie bleibt auf dem PC. | The phone’s folders are kept; there are no year, month or country folders. If you move or rename photos on the phone, they are backed up again in the new folder and the old copy stays on the PC. |
| 408 | `profile_layout_adopted` | Von Profil „%1$s“ übernommen, das dasselbe Ziel verwendet. Alle Fotoprofile mit demselben Ziel müssen dieselbe Struktur verwenden. | Taken over from profile “%1$s”, which uses the same target. All photo profiles of one target must use the same structure. |
| 409 | `profile_layout_locked` | Struktur, Länder-Schalter und Trenn-Schalter sind fest, weil von diesem Profil bereits Dateien synchronisiert wurden. Sie können nicht mehr geändert werden. | The structure, the country switch and the separation switches are fixed because files of this profile have already been synchronised. They can no longer be changed. |
| 410 | `profile_layout_running` | Die Struktur kann nicht geändert werden, solange eine Synchronisierung läuft. Versuche es nach deren Ende erneut. | The structure cannot be changed while a synchronisation is running. Try again when it has finished. |
| 411 | `profile_save_anyway` | Trotzdem speichern | Save anyway |
| 412 | `profile_checking_folder` | Prüfe Ordner… | Checking folder… |
| 413 | `profile_checking_folder_text` | Passt der neue Ordner zum bisherigen Abgleichstand? | Does the new folder match the previous sync status? |
| 414 | `profile_folder_warning_title` | Ist das wirklich der richtige Ordner? | Is this really the right folder? |
| 415 | `profile_folder_warning_text` | Der gewählte Ordner passt nicht zum bisherigen Abgleichstand dieses Profils. Nach einer Neuinstallation oder einem Import ist das normal: Wähle dann „Trotzdem übernehmen“. | The chosen folder does not match the previous sync status of this profile. After a reinstall or an import this is expected: choose “Accept anyway”. |
| 416 | `profile_reset_title` | Abgleichstand zurücksetzen? | Reset sync status? |
| 417 | `profile_reset_text` | Die nächste Synchronisierung gleicht alle Dateien erneut mit der Freigabe ab. Das kann bei vielen Dateien länger dauern. | The next sync compares all files with the Share again. With many files this can take a while. |
| 418 | `profile_reset_done` | Zurückgesetzt | Reset |
| 419 | `sync_running_try_later` | Eine Synchronisierung läuft. Versuche es nach deren Ende erneut. | A synchronisation is running. Try again when it has finished. |
| 420 | `profile_reset_button` | Zurücksetzen | Reset |
| 421 | `wizard_intro_name` | Wie soll das Profil heissen? Der Name erscheint auf der Startseite, im Verlauf und in den Benachrichtigungen, z. B. „Kamera“ oder „Dokumente“. | What should the profile be called? The name appears on the home screen, in the history and in notifications, e.g. “Camera” or “Documents”. |
| 422 | `wizard_intro_source_mirror` | Welcher Ordner auf dem Handy soll mit dem PC abgeglichen werden? Alle Dateien und Unterordner darin werden synchronisiert. | Which folder on the phone should be compared with the PC? All files and subfolders in it are synced. |
| 423 | `wizard_intro_source_photos` | Welche Fotos und Videos sollen gesichert werden? Wähle die Ordner auf dem Handy, in denen sie liegen. | Which photos and videos should be backed up? Choose the folders on the phone where they are stored. |
| 424 | `wizard_intro_target` | Wohin auf dem PC? Gib die Windows-Freigabe an und melde dich mit dem Windows-Benutzer an, der darauf zugreifen darf. „Verbindung testen“ zeigt, ob alles stimmt. | Where on the PC? Enter the Windows Share and sign in with the Windows user who may access it. “Test connection” shows whether everything is right. |
| 425 | `wizard_intro_options_mirror` | Wann wird synchronisiert, in welche Richtung, und was passiert mit gelöschten oder geänderten Dateien? | When does it sync, in which direction, and what happens to deleted or changed files? |
| 426 | `wizard_intro_options_photos` | Wann wird synchronisiert, und was passiert danach mit den Fotos auf dem Handy? | When does it sync, and what happens to the photos on the phone afterwards? |
| 427 | `wizard_intro_filter` | Optional: Nur bestimmte Dateien synchronisieren oder einzelne ausschliessen. Ohne Angaben wird alles synchronisiert. | Optional: sync only certain files or exclude some. Without entries everything is synced. |
| 428 | `wizard_intro_guard` | Optional: Ab wann LeoSync bei vielen Löschungen zuerst nachfragt. Der Standard passt für die meisten. | Optional: from when LeoSync asks first when there are many deletions. The default suits most people. |
| 429 | `profile_pc_check` | PC-Kennung | PC ID |
| 430 | `profile_known_nets` | Bekannte Netze: %1$d | Known networks: %1$d |
| 431 | `profile_known_nets_forget` | Vergessen | Forget |
| 432 | `profile_known_nets_hint` | LeoSync merkt sich die WLANs, in denen dein PC erkannt wurde, und versucht dort ausdauernder, ihn zu erreichen. Nach „Vergessen“ lernt LeoSync sie neu. Das Netz entscheidet nie darüber, ob Anmeldedaten gesendet werden; das tut allein die PC-Kennung. | LeoSync remembers the Wi-Fi networks where your PC was recognised and tries harder to reach it there. After “Forget” it learns them again. The network never decides whether sign-in data is sent; only the PC ID does. |
| 433 | `profile_pc_check_hint` | LeoSync erkennt deinen PC an seiner Kennung, bevor es die Anmeldedaten sendet. Das funktioniert in jedem WLAN und über VPN. | LeoSync recognises your PC by its ID before it sends the sign-in data. This works in any Wi-Fi and over VPN. |
| 434 | `profile_pc_status_known` | PC erkannt | PC recognised |
| 435 | `profile_pc_status_unknown` | PC noch nicht erkannt. Einmal „Verbindung testen“ tippen. | PC not recognised yet. Tap “Test connection” once. |
| 436 | `profile_pc_status_new` | Der PC wird beim Speichern erkannt, sobald er erreichbar ist. | The PC is recognised when you save, as soon as it is reachable. |
| 437 | `profile_pc_learning` | PC wird erkannt … | Recognising the PC … |
| 438 | `profile_pc_status_changed` | Ein anderer PC hat geantwortet. Mit „Verbindung testen“ prüfen. | A different PC answered. Tap “Test connection” to check it. |
| 439 | `profile_pc_trust_title` | Anderem PC vertrauen? | Trust a different PC? |
| 440 | `profile_pc_trust_body` | Unter %1$s antwortet ein anderer PC als bisher. Nur fortfahren, wenn du den PC neu installiert oder ersetzt hast. Deine Anmeldedaten werden nur gesendet, wenn du dem neuen PC vertraust. | At %1$s a different PC answers than before. Only continue if you reinstalled the PC or replaced it. Your sign-in data is only sent if you trust the new PC. |
| 441 | `profile_pc_trust_yes` | Neuem PC vertrauen | Trust new PC |
| 442 | `profile_pc_trust_no` | Nicht vertrauen | Do not trust |
| 443 | `profile_host_change_title` | Anderen PC verwenden? | Use a different PC? |
| 444 | `profile_host_change_body` | Du hast den Server von %1$s auf %2$s geändert. Dort ist noch kein PC erkannt. Deine Anmeldedaten werden an diesen PC gesendet, sobald du fortfährst. Nur fortfahren, wenn %2$s dein eigener PC ist. | You changed the server from %1$s to %2$s. No PC is recognised there yet. Your sign-in data will be sent to that PC as soon as you continue. Only continue if %2$s is your own PC. |
| 445 | `profile_host_change_yes` | Anmeldedaten senden | Send sign-in data |
| 446 | `home_profile_pc_known` | PC erkannt | PC recognised |
| 447 | `home_profile_pc_unknown` | PC noch nicht erkannt | PC not recognised yet |
| 448 | `profile_number_range` | Bitte eine Zahl von %1$d bis %2$d eingeben | Please enter a number from %1$d to %2$d |
| 449 | `profile_number_step_blocked` | Bitte zuerst das Zahlenfeld mit Fehler in diesem Schritt korrigieren. | Please correct the number field with an error in this step first. |
| 450 | `profile_number_blocked` | Nicht gespeichert: Bitte zuerst die Zahlenfelder mit Fehler korrigieren. | Not saved: please correct the number fields with errors first. |
| 451 | `profile_test_need_path` | Bitte zuerst den Freigabe-Pfad eingeben, z. B. %1$s. | Please enter the share path first, e.g. %1$s. |
| 452 | `profile_test_bad_input` | Die Eingabe ist ungültig. Bitte Freigabe-Pfad und Benutzer prüfen. | The input is invalid. Please check the share path and user. |
| 453 | `profile_confirm_title` | Änderung bestätigen | Confirm change |
| 454 | `profile_confirm_dir_up` | Die Richtung wird von „%1$s“ auf „%2$s“ geändert. Ab der nächsten Synchronisierung gilt das Handy als Quelle: abweichende Dateien auf dem PC werden durch die Handy-Version ersetzt. Die ersetzte Version kann in den Papierkorb „%3$s“ kommen. | The direction changes from “%1$s” to “%2$s”. From the next sync, the phone is the source: differing files on the PC are replaced by the phone version. The replaced version may go to the trash “%3$s”. |
| 455 | `profile_confirm_dir_down` | Die Richtung wird von „%1$s“ auf „%2$s“ geändert. Ab der nächsten Synchronisierung gilt der PC als Quelle: abweichende Dateien auf dem Handy werden durch die PC-Version ersetzt. Die ersetzte Version kann in den Papierkorb „%3$s“ kommen. | The direction changes from “%1$s” to “%2$s”. From the next sync, the PC is the source: differing files on the phone are replaced by the PC version. The replaced version may go to the trash “%3$s”. |
| 456 | `profile_confirm_dir_both` | Die Richtung wird von „%1$s“ auf „%2$s“ geändert. Ab der nächsten Synchronisierung werden Änderungen in beide Richtungen übertragen. | The direction changes from “%1$s” to “%2$s”. From the next sync, changes are transferred in both directions. |
| 457 | `profile_confirm_propagate` | Gelöschte Dateien werden ab jetzt auf der anderen Seite ebenfalls entfernt (in den Papierkorb „%1$s“). | Files deleted on one side will now also be removed on the other side (to the trash “%1$s”). |
| 458 | `profile_folder_unusable_root` | Der gewählte Ordner ist der oberste Ordner des Speichers und kann nicht verwendet werden. Bitte einen Unterordner wählen. | The selected folder is the top level of the storage and cannot be used. Please choose a subfolder. |
| 459 | `profile_folder_unusable_provider` | Dieser Ordner wird von Android über einen Umweg (z. B. „Downloads“) geliefert und kann für Fotos nicht verwendet werden. Bitte den Ordner direkt im internen Speicher wählen. | Android provides this folder via a detour (e.g. “Downloads”), so it cannot be used for photos. Please choose the folder directly in internal storage. |
| 460 | `profile_filter_include_hint` | Alles andere wird nicht synchronisiert. | Everything else is not synchronized. |
| 461 | `profile_filter_bad` | Ungültiges Muster „%1$s“: Eine Klammer fehlt oder ist zu viel. | Invalid pattern “%1$s”: a bracket is missing or extra. |
| 462 | `profile_filter_summary_include` | Nur: %1$s | Only: %1$s |
| 463 | `profile_filter_summary_exclude` | Ausgeschlossen: %1$d Muster | Excluded: %1$d patterns |
| 464 | `profile_folder_warning_options` | Trotzdem übernehmen: der bisherige Abgleichstand bleibt. / Als neuen Ordner behandeln: der Stand wird zurückgesetzt, alle Dateien werden neu abgeglichen. | Accept anyway: the previous sync status is kept. / Treat as new folder: the state is reset and all files are compared again. |
| 465 | `overlap_nested_remote` | Der Zielordner auf dem PC liegt innerhalb eines Ordners von Profil „%1$s“ (oder umgekehrt). Dieselben Dateien würden von beiden Profilen synchronisiert – das kann zu doppelten Kopien, Konflikten oder ungewollten Löschungen führen. | The target folder on the PC lies inside a folder of profile “%1$s” (or vice versa). The same files would be synchronized by both profiles – this can lead to duplicate copies, conflicts or unwanted deletions. |
| 466 | `overlap_cross_pc_from_photos` | Der Zielordner dieser Fotosicherung liegt im PC-Ordner von Profil „%1$s“ (oder umgekehrt). Das Ordner-Profil behandelt die gesicherten Fotos wie eigene Dateien: Sie können wieder aufs Handy geladen oder bei übernommenen Löschungen in den Papierkorb gelegt werden. | The target folder of this photo backup lies inside the PC folder of profile “%1$s” (or vice versa). The folder profile treats the backed-up photos like its own files: they can be downloaded to the phone again or moved to the recycle bin when deletions are applied. |
| 467 | `overlap_cross_phone_from_photos` | Ein Quellordner dieser Fotosicherung liegt im Handy-Ordner von Profil „%1$s“, das Dateien aufs Handy lädt (oder umgekehrt). Dieses Profil kann dort Dateien ersetzen oder neue Dateien ablegen, die dann als Fotos gesichert würden. | A source folder of this photo backup lies inside the phone folder of profile “%1$s”, which loads files onto the phone (or vice versa). That profile can replace files there or add new files that would then be backed up as photos. |
| 468 | `overlap_cross_phone_from_mirror` | Der Handy-Ordner dieses Profils, das Dateien aufs Handy lädt, liegt in einem Quellordner der Fotosicherung „%1$s“ (oder umgekehrt). Dieses Profil kann dort Dateien ersetzen oder neue Dateien ablegen, die dann als Fotos gesichert würden. | The phone folder of this profile, which loads files onto the phone, lies inside a source folder of photo backup “%1$s” (or vice versa). This profile can replace files there or add new files that would then be backed up as photos. |
| 469 | `overlap_cross_pc_from_mirror` | Der PC-Ordner dieses Profils liegt im Zielordner der Fotosicherung „%1$s“ (oder umgekehrt). Dieses Profil behandelt die gesicherten Fotos wie eigene Dateien: Sie können aufs Handy geladen oder bei übernommenen Löschungen in den Papierkorb gelegt werden. | The PC folder of this profile lies inside the target folder of photo backup “%1$s” (or vice versa). This profile treats the backed-up photos like its own files: they can be downloaded to the phone or moved to the recycle bin when deletions are applied. |
| 470 | `overlap_nested_local` | Der Ordner auf dem Handy liegt innerhalb eines Ordners von Profil „%1$s“ (oder umgekehrt). Dieselben Dateien würden von beiden Profilen synchronisiert – das kann zu doppelten Kopien, Konflikten oder ungewollten Löschungen führen. | The folder on the phone lies inside a folder of profile “%1$s” (or vice versa). The same files would be synchronized by both profiles – this can lead to duplicate copies, conflicts or unwanted deletions. |
| 471 | `home_profile_filter_active` | Filter aktiv | Filter active |
| 472 | `enc_title` | Verschlüsselung | Encryption |
| 473 | `enc_intro` | Schützt die Übertragung zum PC, damit niemand im Netz mitlesen kann. | Protects the transfer to the PC so nobody on the network can read along. |
| 474 | `enc_value_off` | Aus | Off |
| 475 | `enc_value_preferred` | Wenn möglich | If possible |
| 476 | `enc_value_required` | Erforderlich | Required |
| 477 | `enc_off` | Aus | Off |
| 478 | `enc_off_sub` | Keine Verschlüsselung. Nur in einem Netz empfohlen, dem du vertraust. | No encryption. Only recommended on a network you trust. |
| 479 | `enc_preferred` | Wenn möglich (empfohlen) | If possible (recommended) |
| 480 | `enc_preferred_sub` | Verschlüsselt, sobald der PC es kann. Sonst läuft die Verbindung unverschlüsselt weiter. | Encrypted as soon as the PC supports it. Otherwise the connection stays unencrypted. |
| 481 | `enc_required` | Erforderlich | Required |
| 482 | `enc_required_sub` | Verbindet nur verschlüsselt. Kann der PC das nicht, kommt keine Verbindung zustande und es wird kein Passwort gesendet. Am sichersten. | Connects only if encrypted. If the PC cannot do that, no connection is made and no password is sent. Most secure. |
| 483 | `enc_test_ok` | ✓ Verschlüsselt (SMB %1$s) | ✓ Encrypted (SMB %1$s) |
| 484 | `enc_test_warn` | ⚠ Nicht verschlüsselt (%1$s). Dein PC oder NAS kann nicht verschlüsseln oder es ist ausgeschaltet. | ⚠ Not encrypted (%1$s). Your PC or NAS cannot encrypt, or it is switched off. |
| 485 | `enc_test_off` | Nicht verschlüsselt, wie eingestellt. | Not encrypted, as set. |
| 486 | `enc_help` | Hilfe: Verschlüsselung einschalten | Help: turn on encryption |
| 487 | `enc_test_required_fail` | ✗ Verbindung nicht möglich: Dein PC oder NAS kann keine verschlüsselte Verbindung herstellen. Es wurden keine Anmeldedaten gesendet. Schalte die Verschlüsselung am PC oder NAS ein (siehe Hilfe) oder wähle «Wenn möglich». | ✗ Connection not possible: Your PC or NAS cannot make an encrypted connection. No sign-in data was sent. Turn on encryption on the PC or NAS (see help) or choose «If possible». |
| 488 | `icon_encrypted` | Verschlüsselt | Encrypted |

## Profil-Optionen, doppelte Profile, Typwahl

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 489 | `delete_mode_keep` | Dateien behalten | Keep files |
| 490 | `delete_mode_trash` | In den Papierkorb verschieben | Move to trash |
| 491 | `delete_mode_delete` | Endgültig löschen | Delete permanently |
| 492 | `profile_type_label_photos` | Fotos & Videos sichern | Back up photos & videos |
| 493 | `profile_type_label_mirror` | Ordner synchronisieren | Sync a folder |
| 494 | `direction_upload` | Handy → PC | Phone → PC |
| 495 | `direction_upload_short` | → PC | → PC |
| 496 | `direction_download` | PC → Handy | PC → Phone |
| 497 | `direction_download_short` | → Handy | → Phone |
| 498 | `direction_both` | Beidseitig | Both ways |
| 499 | `direction_both_short` | ⇄ | ⇄ |
| 500 | `conflict_mode_ask` | Jedes Mal fragen | Ask every time |
| 501 | `conflict_mode_newer` | Immer die neuere Datei übernehmen | Always take the newer file |
| 502 | `wizard_step_name` | Profilname | Profile name |
| 503 | `wizard_step_source` | Quelle | Source |
| 504 | `wizard_step_target` | Ziel | Target |
| 505 | `wizard_step_options` | Synchronisierungsoptionen | Sync options |
| 506 | `wizard_step_filter` | Filter | Filter |
| 507 | `wizard_step_guard` | Schutzbremse | Safety brake |
| 508 | `wizard_missing_name` | Bitte gib dem Profil einen Namen. | Please give the profile a name. |
| 509 | `profile_name_taken` | Dieser Name wird schon von einem anderen Profil verwendet. Wähle einen anderen Namen. | This name is already used by another profile. Choose a different name. |
| 510 | `profile_name_taken_existing` | Ein anderes Profil hat denselben Namen. Benenne dieses Profil bitte um. | Another profile has the same name. Please rename this profile. |
| 511 | `wizard_missing_local` | Bitte wähle den Ordner auf dem Handy. | Please choose the folder on the phone. |
| 512 | `wizard_missing_sources` | Bitte wähle mindestens einen Ordner auf dem Handy. | Please choose at least one folder on the phone. |
| 513 | `wizard_missing_media` | Bitte schalte Fotos, Videos oder beides ein. | Please turn on photos, videos or both. |
| 514 | `wizard_missing_target` | Bitte gib den Freigabe-Pfad ein, z. B. \\192.168.1.20\Fotos. | Please enter the Share path, e.g. \\192.168.1.20\Photos. |
| 515 | `overlap_identical` | Profil „%1$s“ hat bereits dasselbe Ziel und dieselben Quellen. | Profile “%1$s” already has the same target and the same sources. |
| 516 | `overlap_nested` | Ein Ordner dieses Profils liegt innerhalb eines Ordners von Profil „%1$s“ (oder umgekehrt). Dieselben Dateien würden von beiden Profilen synchronisiert – das kann zu doppelten Kopien, Konflikten oder ungewollten Löschungen führen. | A folder of this profile lies inside a folder of profile “%1$s” (or the other way round). The same files would be synced by both profiles – this can lead to duplicate copies, conflicts or unwanted deletions. |
| 517 | `overlap_shared_folders` | Gleiches Ziel wie Profil „%1$s“ und gemeinsame Quellordner: %2$s. Diese Dateien würden von beiden Profilen geprüft und übertragen. | Same target as profile “%1$s” and shared source folders: %2$s. These files would be checked and transferred by both profiles. |
| 518 | `overlap_blocked_layout` | Profil „%1$s“ verwendet dieses Ziel bereits mit einer anderen Ordnerstruktur (%2$s). Alle Fotoprofile mit demselben Ziel müssen dieselbe Struktur verwenden, deshalb kann dieses Profil nicht gespeichert werden. Wähle dieselbe Struktur oder ein anderes Ziel. | Profile “%1$s” already uses this target with a different folder structure (%2$s). All photo profiles of the same target must use the same structure, so this profile cannot be saved. Choose the same structure or another target. |
| 519 | `folder_layout_month_suffix` | Jahr\MM - Land | Year\MM - Country |
| 520 | `folder_layout_country_folder` | Jahr\Land\MM | Year\Country\MM |
| 521 | `folder_layout_country_subfolder` | Jahr\MM\Land | Year\MM\Country |
| 522 | `folder_layout_month_only` | Jahr\MM | Year\MM |
| 523 | `folder_layout_year_only` | Nur Jahr | Year only |
| 524 | `folder_layout_year_country_suffix` | Jahr - Land | Year - Country |
| 525 | `folder_layout_year_country_subfolder` | Jahr\Land | Year\Country |
| 526 | `folder_layout_flat` | Struktur beibehalten | Keep structure |
| 527 | `folder_type_photos` | Fotos | Photos |
| 528 | `folder_type_videos` | Videos | Videos |
| 529 | `layout_extra_type_short` | Fotos und Videos getrennt | photos/videos separate |
| 530 | `layout_extra_source_short` | nach Quelle | by source |
| 531 | `split_type_title` | Fotos und Videos trennen | Separate photos and videos |
| 532 | `split_type_hint` | Unterordner «Fotos» und «Videos». Das Video eines Live-Fotos bleibt beim Foto. | Subfolders “Photos” and “Videos”. The video of a Live Photo stays with the photo. |
| 533 | `split_source_title` | Nach Quelle trennen | Separate by source |
| 534 | `split_source_hint` | Unterordner je Quellordner, z. B. «Camera» oder «WhatsApp Images». | A subfolder for each source folder, e.g. “Camera” or “WhatsApp Images”. |
| 535 | `split_locked_hint` | Nach der ersten Synchronisierung nicht mehr änderbar. | Cannot be changed after the first synchronisation. |
| 536 | `preview_to_transfer` | Zu übertragen: %1$s | To transfer: %1$s |
| 537 | `preview_to_transfer_photos` | Fotos: %1$d · %2$s | Photos: %1$d · %2$s |
| 538 | `preview_to_transfer_videos` | Videos: %1$d · %2$s | Videos: %1$d · %2$s |
| 539 | `preview_size_at_least` | mindestens %1$s | at least %1$s |
| 540 | `overlap_same_target` | Gleiches Ziel wie Profil „%1$s“. Diese Dateien würden von beiden Profilen geprüft und übertragen. | Same target as profile “%1$s”. These files would be checked and transferred by both profiles. |
| 541 | `type_chooser_title` | Was möchtest du synchronisieren? | What do you want to sync? |
| 542 | `type_chooser_photos` | Fotos und Videos vom Handy auf den PC. Ablage sortiert nach Jahr, Monat und Reiseland, z. B. 2026\06 - Ägypten. Optional danach vom Handy entfernen. | Photos and videos from the phone to the PC. Stored by year, month and travel country, e.g. 2026\06 - Egypt. Optionally remove them from the phone afterwards. |
| 543 | `type_chooser_mirror` | Einen beliebigen Ordner 1:1 spiegeln, mit Unterordnern und allen Dateitypen. Richtung wählbar: Handy → PC, PC → Handy oder beidseitig. | Mirror any folder 1:1, with subfolders and all file types. Direction selectable: phone → PC, PC → phone or both ways. |
| 544 | `remote_picker_title` | Ordner auf der Freigabe | Folder on the Share |
| 545 | `remote_picker_title_shares` | Freigaben auf dem PC | Shares on the PC |
| 546 | `remote_picker_no_shares` | Keine Freigaben gefunden. Ist ein Ordner auf dem PC freigegeben (Eigenschaften → Freigabe)? | No Shares found. Is a folder shared on the PC (Properties → Sharing)? |
| 547 | `remote_picker_empty` | Keine Unterordner | No subfolders |
| 548 | `remote_picker_use` | Diesen Ordner verwenden | Use this folder |
| 549 | `remote_picker_new_folder` | Neuer Ordner | New folder |
| 550 | `remote_picker_new_folder_name` | Ordnername | Folder name |
| 551 | `remote_picker_create` | Anlegen | Create |
| 552 | `remote_picker_name_invalid` | Ungültiger Name. Kein \ / : * ? " < > \|, kein Punkt oder Leerzeichen am Ende. | Invalid name. No \ / : * ? " < > \|, no dot or space at the end. |
| 553 | `remote_picker_name_exists` | Ein Ordner «%1$s» existiert bereits. | A folder named "%1$s" already exists. |
| 554 | `remote_picker_create_failed` | Der Ordner konnte nicht angelegt werden. | The folder could not be created. |
| 555 | `icon_folder` | Ordner | Folder |
| 556 | `icon_camera` | Kamera | Camera |
| 557 | `icon_phone` | Handy | Phone |
| 558 | `icon_pc` | PC | PC |
| 559 | `icon_server` | Server | Server |
| 560 | `icon_add` | Hinzufügen | Add |
| 561 | `icon_up` | Hoch | Up |
| 562 | `icon_down` | Runter | Down |
| 563 | `icon_pause` | Pause | Pause |
| 564 | `icon_play` | Fortsetzen | Play |
| 565 | `icon_ok` | Erledigt | Done |
| 566 | `icon_error` | Fehler | Error |
| 567 | `icon_warn` | Warnung | Warning |
| 568 | `icon_sync` | Synchronisieren | Sync |
| 569 | `icon_bin` | Papierkorb | Trash |
| 570 | `icon_both` | Beidseitig | Both directions |

## Speicher freigeben

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 571 | `free_hint` | Speicher freigeben gibt es nur bei Fotos-Profilen und bei Ordner-Profilen Handy → PC ohne „Löschungen übernehmen“. | Free up space is only available for photo profiles and for folder profiles phone → PC without “Apply deletions”. |
| 572 | `free_no_profile` | Kein passendes Profil. | No suitable profile. |
| 573 | `free_choose_profile` | Für welches Profil möchtest du Speicher freigeben? | For which profile do you want to free up space? |
| 574 | `free_kind_photos` | Fotos & Videos | Photos & videos |
| 575 | `free_kind_folder` | Ordner Handy → PC | Folder phone → PC |
| 576 | `free_read_error` | Fehler beim Einlesen | Error while reading |
| 577 | `free_moved_to_gallery_trash (one)` | %1$s Datei in den Papierkorb der Galerie verschoben. | %1$s file moved to the gallery trash. |
| 578 | `free_moved_to_gallery_trash (other)` | %1$s Dateien in den Papierkorb der Galerie verschoben. | %1$s files moved to the gallery trash. |
| 579 | `free_reading` | Lese Dateien… | Reading files… |
| 580 | `free_checking_pc` | Prüfe auf dem PC… | Checking on the PC… |
| 581 | `free_confirmed (one)` | %1$s Datei auf dem PC bestätigt. | %1$s file confirmed on the PC. |
| 582 | `free_confirmed (other)` | %1$s Dateien auf dem PC bestätigt. | %1$s files confirmed on the PC. |
| 583 | `free_missing (one)` | %1$s wurde auf dem PC nicht gefunden oder ist anders – sie bleibt. | %1$s was not found on the PC or is different – it stays. |
| 584 | `free_missing (other)` | %1$s wurden auf dem PC nicht gefunden oder sind anders – sie bleiben. | %1$s were not found on the PC or are different – they stay. |
| 585 | `free_changed (one)` | %1$s Datei wurde inzwischen auf dem Handy geändert – sie bleibt. | %1$s file was changed on the phone in the meantime – it stays. |
| 586 | `free_changed (other)` | %1$s Dateien wurden inzwischen auf dem Handy geändert – sie bleiben. | %1$s files were changed on the phone in the meantime – they stay. |
| 587 | `free_unreachable_hosts` | PC nicht erreichbar: %1$s. | PC not reachable: %1$s. |
| 588 | `free_other_pc_hosts` | Es antwortet ein anderer oder noch nicht erkannter PC: %1$s. Es wurden keine Anmeldedaten gesendet. | A different or not yet recognised PC answers: %1$s. No sign-in data was sent. |
| 589 | `free_check_failed` | Prüfung fehlgeschlagen: %1$s | Check failed: %1$s |
| 590 | `free_deleted (one)` | %1$s Datei gelöscht, %2$s frei. | %1$s file deleted, %2$s freed. |
| 591 | `free_deleted (other)` | %1$s Dateien gelöscht, %2$s frei. | %1$s files deleted, %2$s freed. |
| 592 | `free_folders_removed (one)` | %1$s leerer Ordner entfernt. | %1$s empty folder removed. |
| 593 | `free_folders_removed (other)` | %1$s leere Ordner entfernt. | %1$s empty folders removed. |
| 594 | `free_kept (one)` | %1$s Datei bleibt (auf dem PC nicht gefunden, anders oder inzwischen geändert). | %1$s file stays (not found on the PC, different or changed in the meantime). |
| 595 | `free_kept (other)` | %1$s Dateien bleiben (auf dem PC nicht gefunden, anders oder inzwischen geändert). | %1$s files stay (not found on the PC, different or changed in the meantime). |
| 596 | `free_pc_lost` | Der PC war nicht (mehr) erreichbar. | The PC was not (or no longer) reachable. |
| 597 | `free_intro_photos` | Verschiebt Fotos und Videos, die nachweislich auf dem PC gesichert sind, in den Papierkorb der Galerie. Vorher prüft LeoSync jede Datei auf dem PC. Was dort fehlt oder anders ist, bleibt. | Moves photos and videos that are verifiably backed up on the PC to the gallery trash. Before that LeoSync checks every file on the PC. Whatever is missing there or different stays. |
| 598 | `free_verify_off_hint` | Bei %1$d Fotos dieses Profils ist die Prüfung nach dem Hochladen nicht bestätigt (zum Beispiel, weil sie früher mit der Prüfung „Aus“ hochgeladen wurden). Sie werden hier nicht angeboten. Neu gesicherte Fotos werden immer geprüft. | For %1$d photos of this profile the check after upload was not confirmed (for example because they were uploaded earlier with the check set to “Off”). They are not offered here. Photos backed up from now on are always checked. |
| 599 | `free_intro_folder` | Löscht Dateien auf dem Handy, die nachweislich unverändert auf dem PC liegen. Auf dem PC bleiben sie erhalten. Ordner-Dateien kommen nicht in einen Papierkorb, sie werden nach der Prüfung direkt gelöscht. | Deletes files on the phone that are verifiably unchanged on the PC. They are kept on the PC. Folder files do not go to a trash, they are deleted directly after the check. |
| 600 | `free_selection` | Auswahl | Selection |
| 601 | `free_profile` | Profil | Profile |
| 602 | `free_older_taken` | Älter als (Aufnahmedatum) | Older than (date taken) |
| 603 | `free_older_modified` | Älter als (Änderungsdatum) | Older than (date modified) |
| 604 | `free_any` | egal | any age |
| 605 | `free_folders` | Ordner | Folders |
| 606 | `free_all` | Alle | All |
| 607 | `free_n_folders (one)` | %1$s Ordner | %1$s folder |
| 608 | `free_n_folders (other)` | %1$s Ordner | %1$s folders |
| 609 | `free_less` | Weitere Kriterien ausblenden | Hide more criteria |
| 610 | `free_more` | Weitere Kriterien… | More criteria… |
| 611 | `free_types` | Dateitypen | File types |
| 612 | `free_min_size` | Grösse ab | Minimum size |
| 613 | `free_no_minimum` | Kein Minimum | No minimum |
| 614 | `free_exclude` | Ausnehmen | Exclude |
| 615 | `free_nothing` | Nichts | Nothing |
| 616 | `free_n_patterns (one)` | %1$s Muster | %1$s pattern |
| 617 | `free_n_patterns (other)` | %1$s Muster | %1$s patterns |
| 618 | `free_keep_favorites` | Favoriten behalten | Keep favorites |
| 619 | `free_keep_favorites_sub` | In der Galerie als Favorit markierte Fotos bleiben auf dem Handy. | Photos marked as favorite in the gallery stay on the phone. |
| 620 | `free_favorites_android11` | Favoriten kann Android erst ab Version 11 melden. | Android can only report favorites from version 11. |
| 621 | `free_matching (one)` | Passend: %1$s Datei · %2$s | Matching: %1$s file · %2$s |
| 622 | `free_matching (other)` | Passend: %1$s Dateien · %2$s | Matching: %1$s files · %2$s |
| 623 | `free_deselected` | %1$s in der Vorschau abgewählt. | %1$s deselected in the preview. |
| 624 | `free_not_backed_up (one)` | %1$s passende Datei ist (noch) nicht gesichert und bleibt. | %1$s matching file is not backed up (yet) and stays. |
| 625 | `free_not_backed_up (other)` | %1$s passende Dateien sind (noch) nicht gesichert und bleiben. | %1$s matching files are not backed up (yet) and stay. |
| 626 | `free_favorites_kept (one)` | %1$s Favorit bleibt. | %1$s favorite stays. |
| 627 | `free_favorites_kept (other)` | %1$s Favoriten bleiben. | %1$s favorites stay. |
| 628 | `free_preview_hide` | Vorschau ausblenden | Hide preview |
| 629 | `free_preview` | Vorschau | Preview |
| 630 | `free_run_trash` | Auf dem PC prüfen und in den Papierkorb | Check on the PC and move to trash |
| 631 | `free_run_delete` | Auf dem PC prüfen und löschen | Check on the PC and delete |
| 632 | `free_gallery_trash_hint` | Im Papierkorb der Galerie bleiben die Dateien 30 Tage wiederherstellbar. | Files in the gallery trash can be restored for 30 days. |
| 633 | `free_result` | Ergebnis | Result |
| 634 | `free_main_folder` | (Hauptordner) | (main folder) |
| 635 | `free_live_photos` | Live-Fotos (Bild + Video) werden nur gemeinsam entfernt. | Live photos (image + video) are only removed together. |
| 636 | `free_confirm_title (one)` | %1$s Datei löschen? | Delete %1$s file? |
| 637 | `free_confirm_title (other)` | %1$s Dateien löschen? | Delete %1$s files? |
| 638 | `free_confirm_text` | LeoSync prüft jede Datei auf dem PC (vorhanden, gleiche Grösse, gleicher Inhalt) und löscht sie danach endgültig vom Handy (%1$s). Auf dem PC bleiben sie erhalten. Was dort fehlt oder anders ist, bleibt auf dem Handy. | LeoSync checks every file on the PC (present, same size, same content) and then deletes it permanently from the phone (%1$s). They are kept on the PC. Whatever is missing there or different stays on the phone. |
| 639 | `free_confirm_button` | Prüfen und löschen | Check and delete |
| 640 | `free_direct_title` | Endgültig löschen? | Delete permanently? |
| 641 | `free_direct_text (one)` | Android 10 hat keinen Papierkorb. %1$s Datei wird endgültig vom Handy gelöscht. Sie ist auf dem PC vorhanden. | Android 10 has no trash. %1$s file will be permanently deleted from the phone. It is present on the PC. |
| 642 | `free_direct_text (other)` | Android 10 hat keinen Papierkorb. %1$s Dateien werden endgültig vom Handy gelöscht. Sie sind auf dem PC vorhanden. | Android 10 has no trash. %1$s files will be permanently deleted from the phone. They are present on the PC. |
| 643 | `free_direct_done (one)` | %1$s Datei gelöscht | %1$s file deleted |
| 644 | `free_direct_done (other)` | %1$s Dateien gelöscht | %1$s files deleted |
| 645 | `free_age_title` | Älter als | Older than |
| 646 | `free_apply` | Übernehmen | Apply |
| 647 | `free_age_any` | Alter egal | Any age |
| 648 | `free_age_older` | Älter als … | Older than … |
| 649 | `free_amount` | Anzahl | Amount |
| 650 | `free_all_folders` | Alle Ordner | All folders |
| 651 | `free_no_subfolders` | Keine Unterordner. | No subfolders. |
| 652 | `free_folder_includes_sub` | Ein Ordner schliesst seine Unterordner ein. | A folder includes its subfolders. |
| 653 | `free_all_types` | Alle Typen | All types |
| 654 | `free_own_extensions` | Eigene Endungen | Own extensions |
| 655 | `free_own_extensions_example` | z. B. iso, bak | e.g. iso, bak |
| 656 | `free_other_hint` | „%1$s“ = alles, was in keine der Gruppen passt. | “%1$s” = everything that fits none of the groups. |
| 657 | `free_custom_value` | Eigener Wert | Custom value |
| 658 | `free_exclude_hint` | Ein Muster pro Zeile. Passende Dateien bleiben immer auf dem Handy. | One pattern per line. Matching files always stay on the phone. |
| 659 | `free_exclude_examples` | Beispiele: *.kdbx (alle Dateien mit dieser Endung), Wichtig/** (alles im Ordner „Wichtig“), Thumbs.db | Examples: *.kdbx (all files with this extension), Important/** (everything in the folder “Important”), Thumbs.db |
| 660 | `free_patterns` | Muster | Patterns |
| 661 | `kind_images` | Bilder | Images |
| 662 | `kind_videos` | Videos | Videos |
| 663 | `kind_audio` | Audio | Audio |
| 664 | `kind_documents` | Dokumente | Documents |
| 665 | `kind_archives` | Archive | Archives |
| 666 | `kind_other` | Andere | Other |
| 667 | `unit_days` | Tage | Days |
| 668 | `unit_weeks` | Wochen | Weeks |
| 669 | `unit_months` | Monate | Months |
| 670 | `unit_years` | Jahre | Years |
| 671 | `age_days (one)` | %1$s Tag | %1$s day |
| 672 | `age_days (other)` | %1$s Tage | %1$s days |
| 673 | `age_weeks (one)` | %1$s Woche | %1$s week |
| 674 | `age_weeks (other)` | %1$s Wochen | %1$s weeks |
| 675 | `age_months (one)` | %1$s Monat | %1$s month |
| 676 | `age_months (other)` | %1$s Monate | %1$s months |
| 677 | `age_years (one)` | %1$s Jahr | %1$s year |
| 678 | `age_years (other)` | %1$s Jahre | %1$s years |
| 679 | `free_enter_one_or_more` | Bitte 1 oder mehr eingeben. | Enter 1 or more. |
| 680 | `free_none_match` | Keine Datei erfüllt die Auswahl oder ist bereits auf dem PC gesichert. Auswahl lockern oder zuerst synchronisieren. | No file matches, or none is backed up on the PC yet. Relax the selection or sync first. |
| 681 | `free_no_trash_android10` | Android 10 hat keinen Papierkorb: Dateien werden endgültig vom Handy gelöscht. | Android 10 has no trash: files are permanently deleted from the phone. |
| 682 | `free_deleted_from_mobile (one)` | %1$s Datei auf dem PC bestätigt und vom Handy gelöscht (%2$s frei). | %1$s file confirmed on the PC and deleted from the phone (%2$s freed). |
| 683 | `free_deleted_from_mobile (other)` | %1$s Dateien auf dem PC bestätigt und vom Handy gelöscht (%2$s frei). | %1$s files confirmed on the PC and deleted from the phone (%2$s freed). |
| 684 | `free_partial_result` | %1$d gelöscht, %2$d übersprungen. | %1$d deleted, %2$d skipped. |
| 685 | `free_skipped_note (one)` | %1$s Datei übersprungen (nicht auf dem PC bestätigt) und bleibt auf dem Handy. | %1$s file skipped (not confirmed on the PC) and stays on the phone. |
| 686 | `free_skipped_note (other)` | %1$s Dateien übersprungen (nicht auf dem PC bestätigt) und bleiben auf dem Handy. | %1$s files skipped (not confirmed on the PC) and stay on the phone. |

## Papierkorb

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 687 | `side_phone` | Handy | Phone |
| 688 | `side_pc` | PC | PC |
| 689 | `trash_switch_profile` | Profil wechseln | Switch profile |
| 690 | `trash_choose_profile` | Welchen Papierkorb möchtest du öffnen? | Which trash do you want to open? |
| 691 | `trash_photos_hint` | Fotos-Profile haben keinen eigenen Papierkorb: Entfernte Fotos liegen im Papierkorb der Galerie und werden in der Galerie-App geleert. | Photo profiles have no trash of their own: removed photos are in the gallery trash and are emptied in the gallery app. |
| 692 | `intervention_waiting` | Wird nach der laufenden Synchronisierung ausgeführt. | Will run after the current sync. |
| 693 | `intervention_waiting_hint` | Sie können diese Ansicht verlassen. Beendet das System LeoSync, bevor die Aktion an der Reihe ist, wird nichts gelöscht. | You can leave this view. If the system ends LeoSync before it is the turn of this action, nothing is deleted. |
| 694 | `intervention_running` | Wird ausgeführt… | Running… |
| 695 | `intervention_running_hint` | Sie können diese Ansicht verlassen. Das Ergebnis erscheint hier oder als Hinweis. | You can leave this view. The result is shown here or as a notice. |
| 696 | `intervention_already_pending` | Für dieses Profil wartet oder läuft bereits eine Aktion. | Another action for this profile is already waiting or running. |
| 697 | `intervention_failed` | Fehlgeschlagen: %1$s | Failed: %1$s |
| 698 | `trash_nothing_deleted` | Nichts gelöscht: Die Einträge sind nicht mehr vorhanden, haben sich geändert oder sind zum Wiederherstellen vorgemerkt. | Nothing deleted: the entries are gone, have changed or are reserved for restoring. |
| 699 | `trash_reading` | Lese den Papierkorb auf Handy und PC… | Reading the trash on phone and PC… |
| 700 | `trash_phone_summary (one)` | Handy: %1$s Datei, %2$s | Phone: %1$s file, %2$s |
| 701 | `trash_phone_summary (other)` | Handy: %1$s Dateien, %2$s | Phone: %1$s files, %2$s |
| 702 | `trash_pc_summary (one)` | PC: %1$s Datei, %2$s | PC: %1$s file, %2$s |
| 703 | `trash_pc_summary (other)` | PC: %1$s Dateien, %2$s | PC: %1$s files, %2$s |
| 704 | `trash_pc_unreachable` | PC: nicht erreichbar | PC: not reachable |
| 705 | `trash_pc_unreachable_hint` | Einträge aus dem PC-Papierkorb fehlen in der Liste. Wiederherstellen und Löschen auf dem PC werden vorgemerkt und bei der nächsten Synchronisierung mit erreichbarem PC ausgeführt. | Entries from the PC trash are missing from the list. Restoring and deleting on the PC are scheduled and carried out at the next sync with a reachable PC. |
| 706 | `trash_cleanup_button` | Papierkorb aufräumen… | Clean up trash… |
| 707 | `trash_reload` | Neu einlesen | Reload |
| 708 | `trash_empty` | Der Papierkorb ist leer. | The trash is empty. |
| 709 | `trash_empty_phone_only` | Auf dem Handy ist der Papierkorb leer. | The trash on the phone is empty. |
| 710 | `trash_intro` | Hier liegen gelöschte Dateien und ältere Versionen. Markiere Einträge, um sie wiederherzustellen oder endgültig zu löschen. | Deleted files and older versions are kept here. Mark entries to restore them or delete them permanently. |
| 711 | `trash_day` | Tag | Day |
| 712 | `trash_all_days` | Alle Tage | All days |
| 713 | `trash_select_day` | Alles vom %1$s auswählen | Select everything from %1$s |
| 714 | `trash_whole_folder` | Neueste Version je Datei wählen | Select newest version of each file |
| 715 | `trash_older_version` | ältere Version | older version |
| 716 | `trash_deleted` | gelöscht | deleted |
| 717 | `trash_modified_at` | geändert %1$s | modified %1$s |
| 718 | `trash_deleted_on` | gelöscht am %1$s | deleted on %1$s |
| 719 | `trash_reserved` | zum Wiederherstellen vorgemerkt | scheduled for restore |
| 720 | `trash_clear_selection` | Auswahl aufheben | Clear selection |
| 721 | `trash_restore` | Wiederherstellen | Restore |
| 722 | `trash_purged_pc_pending` | Handy geleert – PC wird bei der nächsten Synchronisierung mit PC geleert | Phone emptied – the PC will be emptied at the next sync with the PC |
| 723 | `trash_purged` | Papierkorb aufgeräumt | Trash cleaned up |
| 724 | `trash_delete_title (one)` | %1$s Datei endgültig löschen? | Delete %1$s file permanently? |
| 725 | `trash_delete_title (other)` | %1$s Dateien endgültig löschen? | Delete %1$s files permanently? |
| 726 | `trash_delete_text` | Die markierten Einträge werden aus dem Papierkorb gelöscht und lassen sich danach nicht mehr wiederherstellen. | The marked entries are deleted from the trash and can no longer be restored afterwards. |
| 727 | `trash_delete_pc_later` | Der PC ist nicht erreichbar: Dort wird bei der nächsten Synchronisierung mit PC gelöscht. | The PC is not reachable: it will be deleted there at the next sync with the PC. |
| 728 | `trash_deleted_pc_pending` | Gelöscht – PC folgt bei der nächsten Synchronisierung mit PC | Deleted – the PC follows at the next sync with the PC |
| 729 | `trash_deleted_done` | Endgültig gelöscht | Permanently deleted |
| 730 | `trash_restore_title (one)` | %1$s Datei wiederherstellen? | Restore %1$s file? |
| 731 | `trash_restore_title (other)` | %1$s Dateien wiederherstellen? | Restore %1$s files? |
| 732 | `trash_restore_text` | Die aktuellen Versionen kommen zuerst in den Papierkorb. Die gewählten Versionen werden auf Handy und PC zurückgeschrieben. | The current versions go to the trash first. The chosen versions are written back on phone and PC. |
| 733 | `trash_restore_now` | Das passiert gleich mit einer Synchronisierung. | This happens right away with a sync. |
| 734 | `trash_restore_later` | Der PC ist nicht erreichbar: Das passiert bei der nächsten Synchronisierung mit PC. | The PC is not reachable: this happens at the next sync with the PC. |
| 735 | `trash_cleanup` | Papierkorb aufräumen | Clean up trash |
| 736 | `trash_cleanup_hint` | Endgültig gelöschte Dateien lassen sich nicht mehr wiederherstellen. | Permanently deleted files can no longer be restored. |
| 737 | `trash_what` | Was? | What? |
| 738 | `trash_mode_older` | Älter als … Tage | Older than … days |
| 739 | `trash_mode_dates` | Einzelne Tage | Single days |
| 740 | `trash_no_days` | Keine Tage im Papierkorb. | No days in the trash. |
| 741 | `trash_none_chosen` | Keine gewählt | None chosen |
| 742 | `trash_days_chosen (one)` | %1$s Tag gewählt | %1$s day chosen |
| 743 | `trash_days_chosen (other)` | %1$s Tage gewählt | %1$s days chosen |
| 744 | `trash_mode_all` | Alles | Everything |
| 745 | `trash_where` | Wo? | Where? |
| 746 | `trash_phone_only_hint` | „%1$s“ schafft Platz auf dem Handy; die Kopien im PC-Papierkorb bleiben erhalten. | “%1$s” frees up space on the phone; the copies in the PC trash are kept. |
| 747 | `trash_choose_what` | Bitte auswählen, was geleert werden soll. | Please choose what should be emptied. |
| 748 | `trash_affects (one)` | Betrifft %1$s Datei (%2$s) | Affects %1$s file (%2$s) |
| 749 | `trash_affects (other)` | Betrifft %1$s Dateien (%2$s) | Affects %1$s files (%2$s) |
| 750 | `trash_affects_pc_later` | – dazu der PC-Papierkorb, sobald der PC erreichbar ist | – plus the PC trash as soon as the PC is reachable |
| 751 | `trash_pc_later_hint` | Der PC ist nicht erreichbar. Das Handy wird sofort geleert, der PC bei der nächsten Synchronisierung mit PC. | The PC is not reachable. The phone is emptied right away, the PC at the next sync with the PC. |
| 752 | `trash_kept_reserved (one)` | %1$s Datei ist zum Wiederherstellen vorgemerkt und bleibt. | %1$s file is scheduled for restore and stays. |
| 753 | `trash_kept_reserved (other)` | %1$s Dateien sind zum Wiederherstellen vorgemerkt und bleiben. | %1$s files are scheduled for restore and stay. |
| 754 | `trash_purge_confirm (one)` | %1$s Datei (%2$s) wird endgültig gelöscht (%3$s) | %1$s file (%2$s) will be permanently deleted (%3$s) |
| 755 | `trash_purge_confirm (other)` | %1$s Dateien (%2$s) werden endgültig gelöscht (%3$s) | %1$s files (%2$s) will be permanently deleted (%3$s) |
| 756 | `trash_purge_confirm_pc` | – auf dem PC bei der nächsten Synchronisierung mit PC | – on the PC at the next sync with the PC |
| 757 | `trash_purge_irreversible` | Das lässt sich nicht rückgängig machen. | This cannot be undone. |
| 758 | `trash_pick_days` | Tage wählen | Choose days |
| 759 | `trash_pick_day` | Tag wählen | Choose day |
| 760 | `trash_none` | Keine | None |
| 761 | `trash_day_files (one)` | %1$s Datei · %2$s | %1$s file · %2$s |
| 762 | `trash_day_files (other)` | %1$s Dateien · %2$s | %1$s files · %2$s |
| 763 | `trash_days_invalid` | Bitte Anzahl Tage eingeben (1 oder mehr). | Enter a number of days (1 or more). |
| 764 | `trash_delete_title_one` | «%1$s» endgültig löschen? | Delete “%1$s” permanently? |
| 765 | `trash_view_label` | Anzeigen | Show |
| 766 | `trash_filter_empty_phone` | Keine Einträge auf dem Handy. | No entries on the phone. |
| 767 | `trash_filter_empty_pc` | Keine Einträge auf dem PC. | No entries on the PC. |
| 768 | `trash_filter_empty_phone_day` | Keine Einträge auf dem Handy an diesem Tag. | No entries on the phone on this day. |
| 769 | `trash_filter_empty_pc_day` | Keine Einträge auf dem PC an diesem Tag. | No entries on the PC on this day. |
| 770 | `trash_filter_pc_unreachable` | PC nicht erreichbar: Einträge aus dem PC-Papierkorb können nicht angezeigt werden. | PC not reachable: PC trash entries cannot be shown. |
| 771 | `trash_filter_reset` | Filter zurücksetzen | Reset filter |
| 772 | `trash_selection_cleared` | Auswahl aufgehoben (Filter geändert). | Selection cleared (filter changed). |
| 773 | `trash_selection_gone` | Auswahl aufgehoben (Einträge nicht mehr vorhanden oder nicht erreichbar). | Selection cleared (entries no longer there or not reachable). |
| 774 | `trash_restore_filter_hint` | Wiederherstellen schreibt immer auf Handy und PC, auch bei Filter «%1$s». | Restoring always writes to phone and PC, even with the filter “%1$s”. |
| 775 | `trash_selected_sides` | %1$s ausgewählt (%2$s) · %3$s | %1$s selected (%2$s) · %3$s |
| 776 | `trash_affects_sides` | Betrifft: %1$s | Affects: %1$s |
| 777 | `trash_restore_writes` | Wird zurückgeschrieben auf: Handy (%1$s) und PC (%1$s). | Will be written back to: phone (%1$s) and PC (%1$s). |
| 778 | `trash_restore_replaces (one)` | Laut Synchronisierungsstand vorhanden: %1$s Datei. Sie wird ersetzt und kommt vorher in den Papierkorb. | Present according to the sync state: %1$s file. It will be replaced and goes to the trash first. |
| 779 | `trash_restore_replaces (other)` | Laut Synchronisierungsstand vorhanden: %1$s Dateien. Sie werden ersetzt und kommen vorher in den Papierkorb. | Present according to the sync state: %1$s files. They will be replaced and go to the trash first. |
| 780 | `trash_restore_missing (one)` | Laut Synchronisierungsstand nicht vorhanden: %1$s Datei. Sie wird neu angelegt. | Not present according to the sync state: %1$s file. It will be created. |
| 781 | `trash_restore_missing (other)` | Laut Synchronisierungsstand nicht vorhanden: %1$s Dateien. Sie werden neu angelegt. | Not present according to the sync state: %1$s files. They will be created. |
| 782 | `trash_restore_names` | Dateien: %1$s | Files: %1$s |
| 783 | `trash_open` | Öffnen | Open |
| 784 | `trash_open_gone` | Die Datei lässt sich nicht mehr öffnen: Sie liegt nicht mehr im Papierkorb oder LeoSync hat den Zugriff auf den Ordner verloren. | The file can no longer be opened: it is no longer in the trash or LeoSync has lost access to the folder. |
| 785 | `trash_open_no_app` | Auf diesem Handy gibt es keine App, die diesen Dateityp öffnen kann. | No app on this phone can open this file type. |

## Ordner-Sync: Seiten

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 786 | `sides_both` | Handy und PC | Phone and PC |
| 787 | `sides_phone_only` | Nur Handy | Phone only |
| 788 | `sides_pc_only` | Nur PC | PC only |
| 789 | `err_local_access_lost` | Kein Zugriff mehr auf den Handy-Ordner – bitte im Profil neu auswählen | No access to the phone folder anymore – please choose it again in the profile |

## Verlauf und Sicherung

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 790 | `log_export_file` | LeoSync-Verlauf_%1$s.txt | LeoSync-History_%1$s.txt |
| 791 | `log_export_failed` | Export fehlgeschlagen: %1$s | Export failed: %1$s |
| 792 | `log_share` | Verlauf teilen | Share history |
| 793 | `log_clear` | Verlauf löschen | Delete history |
| 794 | `log_filter_errors` | Fehler | Errors |
| 795 | `log_filter_transfers` | Übertragungen | Transfers |
| 796 | `log_empty` | Noch keine Einträge. | No entries yet. |
| 797 | `log_empty_both` | Keine Läufe mit Fehlern oder Übertragungen. | No runs with errors or transfers. |
| 798 | `log_empty_errors` | Keine Läufe mit Fehlern. | No runs with errors. |
| 799 | `log_empty_transfers` | Keine Läufe mit Übertragungen. | No runs with transfers. |
| 800 | `log_idle_group` | %1$s× geprüft – nichts zu tun | %1$s× checked – nothing to do |
| 801 | `log_status_partial` | Teilweise | Partial |
| 802 | `log_status_failed` | Fehler | Error |
| 803 | `log_status_paused` | Pausiert | Paused |
| 804 | `log_status_interrupted` | Unterbrochen | Interrupted |
| 805 | `log_status_waiting` | Wartet auf dich | Waiting for you |
| 806 | `log_status_running` | Läuft | Running |
| 807 | `log_trigger` | Auslöser: %1$s | Trigger: %1$s |
| 808 | `backup_exporting` | Exportiere… | Exporting… |
| 809 | `backup_exported (one)` | Gesichert: %1$s Profil | Backed up: %1$s profile |
| 810 | `backup_exported (other)` | Gesichert: %1$s Profile | Backed up: %1$s profiles |
| 811 | `backup_exported_sync (one)` | %1$s Datei Abgleichstand | sync status of %1$s file |
| 812 | `backup_exported_sync (other)` | %1$s Dateien Abgleichstand | sync status of %1$s files |
| 813 | `backup_passwords_encrypted` | Passwörter verschlüsselt | passwords encrypted |
| 814 | `backup_without_passwords` | ohne Passwörter | without passwords |
| 815 | `backup_passwords_unreadable` | Passwort nicht lesbar, nicht enthalten: %1$s | password not readable, not included: %1$s |
| 816 | `backup_reading` | Lese Sicherung… | Reading backup… |
| 817 | `backup_unreadable` | Sicherung nicht lesbar | Backup not readable |
| 818 | `backup_file_unreadable` | Datei nicht lesbar: %1$s | File not readable: %1$s |
| 819 | `backup_importing` | Importiere… | Importing… |
| 820 | `backup_imported (one)` | %1$s Profil importiert | %1$s profile imported |
| 821 | `backup_imported (other)` | %1$s Profile importiert | %1$s profiles imported |
| 822 | `backup_imported_sync (one)` | Abgleichstand für %1$s Datei | sync status for %1$s file |
| 823 | `backup_imported_sync (other)` | Abgleichstand für %1$s Dateien | sync status for %1$s files |
| 824 | `backup_skipped_identical` | Übersprungen, weil schon vorhanden (gleiches Ziel und gleiche Quellen): %1$s | Skipped because already present (same target and same sources): %1$s |
| 825 | `backup_overlapping` | Hinweis: Überschneidet sich mit einem bestehenden Profil (gleiches Ziel, gemeinsame Quellordner): %1$s | Note: overlaps with an existing profile (same target, shared source folders): %1$s |
| 826 | `backup_skipped_layout_blocked` | Übersprungen, weil das Ziel schon von einem anderen Fotoprofil mit anderer Ordnerstruktur verwendet wird: %1$s | Skipped because the target is already used by another photo profile with a different folder structure: %1$s |
| 827 | `backup_skipped_layout_unknown` | Nicht importiert, weil die Ordnerstruktur unbekannt ist (Sicherung aus einer neueren Version?): %1$s | Not imported because the folder structure is unknown (backup from a newer version?): %1$s |
| 828 | `backup_without_password` | Passwort neu eingeben bei: %1$s | Enter the password again for: %1$s |
| 829 | `backup_need_folder` | Handy-Ordner neu wählen bei: %1$s (Android überträgt die Ordner-Freigabe nicht). | Choose the phone folder again for: %1$s (Android does not transfer the folder permission). |
| 830 | `backup_confirm_pc` | PC bestätigen bei: %1$s. Dazu das Profil öffnen, das Passwort eingeben und „Verbindung testen“ tippen. | Confirm the PC at: %1$s. To do so, open the profile, enter the password and tap “Test connection”. |
| 831 | `backup_target` | %1$s: %2$s | %1$s: %2$s |
| 832 | `backup_target_user` | %1$s: %2$s (Benutzer %3$s) | %1$s: %2$s (user %3$s) |
| 833 | `backup_unverified_warn` | Diese Sicherung ist nicht gegen Veränderung geschützt. Prüfe die Ziele. Nach dem Import sendet LeoSync nichts, bis du den PC im Profil mit „Verbindung testen“ bestätigst. | This backup is not protected against changes. Check the targets. After the import LeoSync sends nothing until you confirm the PC in the profile with “Test connection”. |
| 834 | `backup_old_format_hint` | Sicherung im alten Format: Erstelle nach dem Import eine neue Sicherung mit Export-Passwort. | Backup in the old format: create a new backup with an export password after the import. |
| 835 | `backup_import_failed` | Import fehlgeschlagen: %1$s | Import failed: %1$s |
| 836 | `backup_import_unavailable` | Import nicht möglich: %1$s | Import not possible: %1$s |
| 837 | `backup_title` | Sicherung | Backup |
| 838 | `backup_hint` | Sichert Profile, Einstellungen, Ordner-Zuordnungen und auf Wunsch den Abgleichstand in eine Datei – z. B. vor einem Handywechsel oder einer Neuinstallation. | Saves profiles, settings, folder assignments and optionally the sync status to a file – e.g. before changing phones or reinstalling. |
| 839 | `backup_move_hint` | Mit Export-Passwort sind auch die SMB-Passwörter enthalten. Auf dem neuen Handy «Importieren…» wählen und danach die Handy-Ordner neu wählen. | With an export password the SMB passwords are included. On the new phone choose “Import…”, then choose the phone folders again. |
| 840 | `backup_export` | Exportieren… | Export… |
| 841 | `backup_import` | Importieren… | Import… |
| 842 | `backup_export_title` | Sicherung exportieren | Export backup |
| 843 | `backup_include_sync` | Abgleichstand mitsichern | Include sync status |
| 844 | `backup_include_sync_sub` | Nach dem Import ist sofort bekannt, welche Dateien schon auf dem PC sind. | After the import it is known right away which files are already on the PC. |
| 845 | `backup_password_optional` | Export-Passwort (optional) | Export password (optional) |
| 846 | `backup_password_repeat` | Export-Passwort wiederholen | Repeat export password |
| 847 | `backup_no_password_hint` | Ohne Export-Passwort enthält die Datei keine SMB-Passwörter; du gibst sie nach dem Import neu ein. | Without an export password the file contains no SMB passwords; you enter them again after the import. |
| 848 | `backup_password_hint` | Die SMB-Passwörter werden mit diesem Passwort verschlüsselt. Ohne es lassen sie sich nicht wiederherstellen. | The SMB passwords are encrypted with this password. Without it they cannot be restored. |
| 849 | `backup_choose_file` | Datei wählen… | Choose file… |
| 850 | `backup_password` | Export-Passwort | Export password |
| 851 | `backup_ask_password_hint` | Die Sicherung enthält verschlüsselte SMB-Passwörter. Ohne Export-Passwort werden die Profile trotzdem importiert, die Passwörter gibst du dann neu ein. | The backup contains encrypted SMB passwords. Without the export password the profiles are imported anyway, you then enter the passwords again. |
| 852 | `backup_without_password_button` | Ohne Passwort | Without password |
| 853 | `backup_import_title` | Sicherung importieren | Import backup |
| 854 | `backup_created` | Erstellt: %1$s (LeoSync %2$s) | Created: %1$s (LeoSync %2$s) |
| 855 | `backup_profiles` | Profile: %1$s | Profiles: %1$s |
| 856 | `backup_sync_status (one)` | Abgleichstand: %1$s Datei | Sync status: %1$s file |
| 857 | `backup_sync_status (other)` | Abgleichstand: %1$s Dateien | Sync status: %1$s files |
| 858 | `backup_pw_taken` | SMB-Passwörter: werden übernommen | SMB passwords: will be taken over |
| 859 | `backup_pw_wrong` | SMB-Passwörter: Export-Passwort fehlt oder ist falsch – Passwörter werden nicht übernommen | SMB passwords: export password missing or wrong – passwords are not taken over |
| 860 | `backup_pw_none` | SMB-Passwörter: nicht enthalten | SMB passwords: not included |
| 861 | `backup_replace_hint` | „Ersetzen“ löscht alle bisherigen Profile samt Abgleichstand und übernimmt auch die Einstellungen (nicht die Sprache der App, sie bleibt unverändert). „Hinzufügen“ legt die Profile zusätzlich an. | “Replace” deletes all existing profiles including sync status and also takes over the settings (not the app language, which stays as it is). “Add” creates the profiles in addition. |
| 862 | `backup_replace` | Ersetzen | Replace |
| 863 | `backup_import_done` | Import abgeschlossen | Import finished |
| 864 | `backup_err_replace_rejected` | Ersetzen abgebrochen, nichts wurde gelöscht: Die Sicherung enthält Profile, die nicht importiert werden können (unbekannte Ordnerstruktur, Sicherung aus einer neueren Version?): %1$s | Replace cancelled, nothing was deleted: the backup contains profiles that cannot be imported (unknown folder structure, backup from a newer version?): %1$s |
| 865 | `log_clear_title` | Gesamten Verlauf löschen? | Delete the whole history? |
| 866 | `log_clear_text` | %1$d Einträge werden gelöscht. Direkt danach kannst du das mit «Rückgängig» zurücknehmen. Mit «Verlauf teilen» kannst du sie vorher sichern. | %1$d entries will be deleted. You can undo this right afterwards with “Undo”. Use “Share history” first to keep a copy. |
| 867 | `log_cleared` | Verlauf gelöscht | History deleted |
| 868 | `log_undo` | Rückgängig | Undo |
| 869 | `log_advice_missing` | Die Datei existiert auf dem Handy nicht mehr. Synchronisiere erneut; bleibt der Fehler, die Dateiliste im Profil prüfen. | The file no longer exists on the phone. Sync again; if the error stays, check the file list in the profile. |
| 870 | `log_advice_connection` | Verbindung zum PC prüfen (WLAN, Freigabe), dann erneut synchronisieren. | Check the connection to the PC (Wi-Fi, share), then sync again. |
| 871 | `log_advice_pc_full` | Am PC Speicherplatz freigeben, dann erneut synchronisieren. Es wurde nichts gelöscht. | Free up storage on the PC, then sync again. Nothing was deleted. |
| 872 | `log_advice_write_denied` | Schreibrechte auf der Freigabe am PC prüfen, dann erneut synchronisieren. Es wurde nichts gelöscht. | Check the write permissions on the PC share, then sync again. Nothing was deleted. |
| 873 | `log_advice_signing` | Signierungs-Einstellung am PC oder NAS prüfen. Es wurde nichts übertragen. Wurde sie absichtlich geändert, für dieses Profil unsignierte Verbindungen erlauben. | Check the signing setting on the PC or NAS. Nothing was transferred. If you changed it on purpose, allow unsigned connections for this profile. |
| 874 | `log_advice_unknown` | Synchronisiere erneut. Bleibt der Fehler, teile den Verlauf mit dem Entwickler. | Sync again. If the error stays, share the history with the developer. |

## Ordnerauswahl, Konflikte, Simulation, Statistik, Updates

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 875 | `trigger_folder_choice` | Ordnerauswahl | Folder selection |
| 876 | `decision_title` | Ordnerauswahl | Folder selection |
| 877 | `decision_apply_all` | Alle übernehmen | Apply all |
| 878 | `decision_none` | Keine offenen Entscheidungen. | No open decisions. |
| 879 | `decision_hint` | Für diese Monate oder Jahre gibt es auf dem PC bereits umbenannte Ordner. Wähle, wohin die Dateien sollen. Die Wahl gilt für alle Dateien der Gruppe und wird gemerkt. | For these months or years, renamed folders already exist on the PC. Choose where the files should go. The choice applies to all files of the group and is remembered. |
| 880 | `decision_whole_year` | %1$s, ganzes Jahr | %1$s, whole year |
| 881 | `decision_files (one)` | %1$s Datei (%2$s) | %1$s file (%2$s) |
| 882 | `decision_files (other)` | %1$s Dateien (%2$s) | %1$s files (%2$s) |
| 883 | `decision_profile` | Profil: %1$s | Profile: %1$s |
| 884 | `decision_new_folder` | Neuer Ordner: %1$s | New folder: %1$s |
| 885 | `decision_custom_name` | Eigener Name… | Custom name… |
| 886 | `decision_folder_name` | Ordnername (muss %1$s enthalten) | Folder name (must contain %1$s) |
| 887 | `decision_none_hint` | Hier fragt LeoSync, wenn es für einen Monat oder ein Jahr umbenannte Ordner auf dem PC gibt. | LeoSync asks here when there are renamed folders on the PC for a month or a year. |
| 888 | `decision_choose_first` | Wähle einen Ordner, um zu übernehmen. | Choose a folder to apply. |
| 889 | `decision_snack_one (one)` | %1$s Datei wird nach %2$s übertragen | %1$s file will be transferred to %2$s |
| 890 | `decision_snack_one (other)` | %1$s Dateien werden nach %2$s übertragen | %1$s files will be transferred to %2$s |
| 891 | `decision_snack_all (one)` | %1$s Datei wird übertragen (%2$s) | %1$s file will be transferred (%2$s) |
| 892 | `decision_snack_all (other)` | %1$s Dateien werden übertragen (%2$s) | %1$s files will be transferred (%2$s) |
| 893 | `decision_n_groups (one)` | %1$s Gruppe | %1$s group |
| 894 | `decision_n_groups (other)` | %1$s Gruppen | %1$s groups |
| 895 | `decision_n_files (one)` | %1$s Datei | %1$s file |
| 896 | `decision_n_files (other)` | %1$s Dateien | %1$s files |
| 897 | `decision_all_confirm (one)` | %1$s Gruppe mit %2$s wird übernommen. Gruppen ohne Wahl bleiben offen. | %1$s group with %2$s will be applied. Groups without a choice stay open. |
| 898 | `decision_all_confirm (other)` | %1$s Gruppen mit %2$s werden übernommen. Gruppen ohne Wahl bleiben offen. | %1$s groups with %2$s will be applied. Groups without a choice stay open. |
| 899 | `trigger_conflicts` | Konfliktlösung | Conflict resolution |
| 900 | `conflict_title` | Konflikte | Conflicts |
| 901 | `conflict_all_newer` | Alle: neuere | All: newer |
| 902 | `conflict_none` | Keine offenen Konflikte. | No open conflicts. |
| 903 | `conflict_hint` | Diese Dateien wurden auf dem Handy und auf dem PC geändert. Wähle, welche Version gilt. Die andere Version wird in den Ordner „%1$s“ verschoben, nicht gelöscht. Die Auswahl wird bei der nächsten Synchronisierung angewendet. | These files were changed on the phone and on the PC. Choose which version wins. The other version is moved to the folder “%1$s”, not deleted. The choice is applied at the next sync. |
| 904 | `conflict_newer` | (neuer) | (newer) |
| 905 | `conflict_same_age` | (gleich alt) | (same age) |
| 906 | `conflict_keep_phone` | Handy behalten | Keep phone |
| 907 | `conflict_keep_pc` | PC behalten | Keep PC |
| 908 | `conflict_keep_both` | Beide behalten | Keep both |
| 909 | `conflict_keep_phone_hint` | Handy behalten: Die PC-Version kommt in %1$s. | Keep phone: the PC version goes to %1$s. |
| 910 | `conflict_keep_pc_hint` | PC behalten: Die Handy-Version kommt in %1$s. | Keep PC: the phone version goes to %1$s. |
| 911 | `conflict_keep_both_hint` | Beide behalten: Beide Dateien bleiben; die Handy-Version erhält den Namenszusatz %1$s. | Keep both: both files stay; the phone version gets the name suffix %1$s. |
| 912 | `conflict_snack_phone` | %1$s: Handy-Version behalten (gilt bei der nächsten Synchronisierung) | %1$s: phone version kept (applies at the next sync) |
| 913 | `conflict_snack_pc` | %1$s: PC-Version behalten (gilt bei der nächsten Synchronisierung) | %1$s: PC version kept (applies at the next sync) |
| 914 | `conflict_snack_both` | %1$s: beide Versionen behalten (gilt bei der nächsten Synchronisierung) | %1$s: both versions kept (applies at the next sync) |
| 915 | `conflict_snack_all (one)` | %1$s Konflikt entschieden: neuere Version behalten (gilt bei der nächsten Synchronisierung) | %1$s conflict decided: newer version kept (applies at the next sync) |
| 916 | `conflict_snack_all (other)` | %1$s Konflikte entschieden: jeweils neuere Version behalten (gilt bei der nächsten Synchronisierung) | %1$s conflicts decided: newer version kept (applies at the next sync) |
| 917 | `conflict_all_confirm (one)` | %1$s Konflikt: Die neuere Version bleibt, die andere kommt nach %2$s. Fortfahren? | %1$s conflict: the newer version is kept, the other goes to %2$s. Continue? |
| 918 | `conflict_all_confirm (other)` | %1$s Konflikte: Jeweils die neuere Version bleibt, die andere kommt nach %2$s. Fortfahren? | %1$s conflicts: in each case the newer version is kept, the other goes to %2$s. Continue? |
| 919 | `conflict_undo_late` | Nicht mehr rückgängig zu machen: Die Auswahl wurde bereits angewendet. | Can no longer be undone: the choice has already been applied. |
| 920 | `preview_starting` | Starte… | Starting… |
| 921 | `preview_hint` | Zeigt, was beim Synchronisieren passieren würde (Bildordner: Zielordner; Ordner-Synchronisierung: Aktion je Datei). Es wird nichts kopiert, angelegt oder gelöscht. | Shows what would happen when syncing (photo folders: target folder; folder sync: action per file). Nothing is copied, created or deleted. |
| 922 | `preview_only_first` | Nur die ersten | Only the first |
| 923 | `preview_files` | Dateien | files |
| 924 | `preview_all_files` | Alle Dateien | All files |
| 925 | `preview_all_hint` | Bei vielen Fotos dauert „Alle“ länger, weil jedes Foto auf Datum und Ort ausgewertet wird. | With many photos “All” takes longer because every photo is analysed for date and location. |
| 926 | `preview_start` | Simulation starten | Start simulation |
| 927 | `preview_limit_error` | Bitte eine Zahl von 1 bis 100000 eingeben. | Please enter a number from 1 to 100000. |
| 928 | `preview_offline_assumption` | Annahme: Der PC ist nicht bekannt, die Liste geht von einem leeren PC aus. Echte Aktionen können abweichen. | Assumption: the PC is not known, the list assumes an empty PC. Real actions can differ. |
| 929 | `preview_nothing_to_do` | Nichts zu tun – alles aktuell. | Nothing to do – everything is up to date. |
| 930 | `preview_nothing_new` | Nichts zu übertragen – keine neuen Dateien. | Nothing to transfer – no new files. |
| 931 | `preview_group_open` | %1$s (Ordner noch offen) | %1$s (folder still open) |
| 932 | `preview_summary (one)` | %1$s Datei in %2$s | %1$s file in %2$s |
| 933 | `preview_summary (other)` | %1$s Dateien in %2$s | %1$s files in %2$s |
| 934 | `preview_needs_decision` | Entscheidung nötig (Ordnerauswahl bzw. Konflikt) | Decision needed (folder selection or conflict) |
| 935 | `preview_more` | … und %1$s weitere | … and %1$s more |
| 936 | `stats_unknown` | Unbekannt | Unknown |
| 937 | `stats_no_location` | Ohne Standortdaten | Without location data |
| 938 | `stats_no_profile` | Noch kein Profil vorhanden. | No profile yet. |
| 939 | `stats_no_files` | Noch keine Dateien gesichert. | No files backed up yet. |
| 940 | `stats_total` | Gesamt | Total |
| 941 | `stats_photos_videos` | %1$s Fotos · %2$s Videos | %1$s photos · %2$s videos |
| 942 | `stats_per_year` | Pro Jahr | Per year |
| 943 | `stats_bar_hint` | Balkenlänge = Anzahl Dateien | Bar length = number of files |
| 944 | `stats_bucket_value (one)` | %1$s Datei · %2$s | %1$s file · %2$s |
| 945 | `stats_bucket_value (other)` | %1$s Dateien · %2$s | %1$s files · %2$s |
| 946 | `stats_per_country` | Pro Land (aus GPS) | Per country (from GPS) |
| 947 | `first_sync_title` | Erste Synchronisierung | First sync |
| 948 | `first_sync_text` | Die erste Synchronisierung überträgt alle vorhandenen Dateien. Je nach Menge dauert sie lange und braucht viel Akku. Schliesse das Handy am besten ans Ladegerät an. | The first sync transfers all existing files. Depending on the amount it takes a long time and uses a lot of battery. Best connect the phone to the charger. |
| 949 | `first_sync_start` | Trotzdem starten | Start anyway |
| 950 | `dog_waiting` | Wartet | Waiting |
| 951 | `dog_idle` | Alles gesichert | Everything backed up |
| 952 | `dog_syncing` | Synchronisiert | Syncing |
| 953 | `run_dangling_log` | Unterbrochen – die App wurde beendet (z. B. durch ein Update). Der Rest folgt bei der nächsten Synchronisierung. | Interrupted – the app was closed (e.g. by an update). The rest follows at the next sync. |
| 954 | `run_dangling` | Unterbrochen – App wurde beendet (z. B. Update), Rest folgt bei der nächsten Synchronisierung | Interrupted – app was closed (e.g. update), rest follows at the next sync |

## Benachrichtigungen

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 955 | `notif_channel_progress` | Synchronisierung | Sync |
| 956 | `notif_channel_progress_desc` | Fortschritt der Übertragung | Transfer progress |
| 957 | `notif_channel_alerts_desc` | Ordnerauswahl, Löschbestätigung, Fehler | Folder selection, delete confirmation, errors |
| 958 | `notif_progress_title` | %1$s: %2$s / %3$s Dateien | %1$s: %2$s / %3$s files |
| 959 | `notif_progress_text` | %1$s von %2$s (%3$s %%) | %1$s of %2$s (%3$s %%) |
| 960 | `notif_summary_problem` | LeoSync – Problem | LeoSync – problem |
| 961 | `notif_summary_done` | LeoSync – fertig | LeoSync – done |
| 962 | `notif_decision_text (one)` | %1$s Datei in %2$s wartet: Es gibt umbenannte Ordner. Tippen zum Zuordnen. | %1$s file in %2$s is waiting: there are renamed folders. Tap to assign. |
| 963 | `notif_decision_text (other)` | %1$s Dateien in %2$s warten: Es gibt umbenannte Ordner. Tippen zum Zuordnen. | %1$s files in %2$s are waiting: there are renamed folders. Tap to assign. |
| 964 | `notif_delete_text (one)` | %1$s Datei ist verifiziert gesichert. Tippen, um sie vom Handy zu entfernen. | %1$s file is verified as backed up. Tap to remove it from the phone. |
| 965 | `notif_delete_text (other)` | %1$s Dateien sind verifiziert gesichert. Tippen, um sie vom Handy zu entfernen. | %1$s files are verified as backed up. Tap to remove them from the phone. |
| 966 | `notif_wait_wifi` | Wartet auf WLAN | Waiting for Wi-Fi |
| 967 | `notif_resuming` | Wird fortgesetzt … | Resuming … |
| 968 | `notif_paused_files` | %1$s / %2$s Dateien | %1$s / %2$s files |
| 969 | `notif_conflict_text (one)` | %1$s Datei wurde auf Handy und PC geändert. Tippen, um zu entscheiden, welche Version gilt. | %1$s file was changed on phone and PC. Tap to decide which version wins. |
| 970 | `notif_conflict_text (other)` | %1$s Dateien wurden auf Handy und PC geändert. Tippen, um zu entscheiden, welche Version gilt. | %1$s files were changed on phone and PC. Tap to decide which version wins. |
| 971 | `notif_guard_title` | LeoSync wartet auf dich | LeoSync is waiting for you |
| 972 | `notif_guard_text` | Die Ordner-Synchronisierung „%1$s“ wurde zur Sicherheit angehalten. Tippen, um zu entscheiden. | The folder sync “%1$s” was stopped for safety. Tap to decide. |
| 973 | `notif_stale_title (one)` | Seit %1$s Tag nicht gesichert | Not backed up for %1$s day |
| 974 | `notif_stale_title (other)` | Seit %1$s Tagen nicht gesichert | Not backed up for %1$s days |
| 975 | `notif_stale_text` | Ist das Handy im WLAN und der PC eingeschaltet? Tippen zum Öffnen. | Is the phone on Wi-Fi and the PC switched on? Tap to open. |

## Sync-Ablauf, Verlauf-Texte, Fehlermeldungen

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 976 | `trigger_auto` | Automatisch | Automatic |
| 977 | `trigger_manual` | Manuell | Manual |
| 978 | `trigger_wifi` | WLAN verbunden | Wi-Fi connected |
| 979 | `trigger_resume` | Fortsetzen nach WLAN-Unterbruch | Resume after Wi-Fi interruption |
| 980 | `trigger_retry` | Erneute Prüfung (PC war nicht erreichbar) | Check again (PC was not reachable) |
| 981 | `trigger_poll` | Ordner-Prüfung (Intervall) | Folder check (interval) |
| 982 | `trigger_safety` | Sicherheitsnetz (%1$s h ohne Synchronisierung) | Safety net (%1$s h without sync) |
| 983 | `trigger_followup` | Nachholen (Mindestalter) | Catch up (minimum age) |
| 984 | `trigger_new_media` | Neue Fotos/Videos | New photos/videos |
| 985 | `trigger_pause_end` | Pause beendet | Pause ended |
| 986 | `trigger_resumed` | Fortgesetzt | Resumed |
| 987 | `trigger_deferred` | Nachgeholt (Start während einer laufenden Synchronisierung) | Caught up (start requested during a running sync) |
| 988 | `trigger_skip_followup` | Nachholen geänderter Dateien | Catching up changed files |
| 989 | `trigger_generic` | Auslöser | Trigger |
| 990 | `stop_wifi` | WLAN getrennt | Wi-Fi disconnected |
| 991 | `stop_charger` | nicht mehr am Ladegerät | no longer on the charger |
| 992 | `stop_timeout` | Zeitlimit von Android | Android time limit |
| 993 | `run_no_foreground` | Lief ohne Vordergrund: Android kann die Synchronisierung unterbrechen; sie wird danach fortgesetzt. Zuverlässiger mit Akku-Ausnahme (Einstellungen). | Ran without foreground: Android can interrupt the sync; it is resumed afterwards. More reliable with the battery exception (Settings). |
| 994 | `stop_system` | vom System gestoppt (%1$s) | stopped by the system (%1$s) |
| 995 | `stop_android` | von Android gestoppt (%1$s) | stopped by Android (%1$s) |
| 996 | `skip_manual_only` | Automatische Synchronisierungen ausgeschaltet (nur manuell) | Automatic syncs turned off (manual only) |
| 997 | `skip_paused_until` | Pausiert bis %1$s | Paused until %1$s |
| 998 | `skip_roaming` | Roaming: automatische Synchronisierung über mobile Daten übersprungen | Roaming: automatic sync over mobile data skipped |
| 999 | `skip_pc_unreachable` | PC nicht erreichbar: %1$s | PC not reachable: %1$s |
| 1000 | `skip_pc_not_recognised` | PC nicht erkannt: %1$s | PC not recognised: %1$s |
| 1001 | `skip_pc_failed` | Verbindung zum PC nicht möglich: %1$s | Connection to the PC not possible: %1$s |
| 1002 | `skip_login_paused` | Anmeldung pausiert nach einem Fehlversuch: %1$s. LeoSync versucht es höchstens einmal täglich von selbst. | Sign-in paused after a failed attempt: %1$s. LeoSync retries on its own at most once a day. |
| 1003 | `wait_for_pc` | Warte auf PC (%1$s) – Versuch %2$s/%3$s… | Waiting for PC (%1$s) – attempt %2$s/%3$s… |
| 1004 | `summary_failed` | Synchronisierung fehlgeschlagen – %1$s | Sync failed – %1$s |
| 1005 | `summary_transferred (one)` | %1$s Datei übertragen (%2$s) | %1$s file transferred (%2$s) |
| 1006 | `summary_transferred (other)` | %1$s Dateien übertragen (%2$s) | %1$s files transferred (%2$s) |
| 1007 | `summary_errors (one)` | %1$s Fehler – Details im Verlauf | %1$s error – details in the history |
| 1008 | `summary_errors (other)` | %1$s Fehler – Details im Verlauf | %1$s errors – details in the history |
| 1009 | `summary_no_space` | Zu wenig Speicher auf dem Handy – einige Dateien wurden nicht heruntergeladen. | Not enough storage on the phone – some files were not downloaded. |
| 1010 | `summary_pc_unreachable` | PC nicht erreichbar (%1$s). Ist er eingeschaltet und die Freigabe aktiv? | PC not reachable (%1$s). Is it switched on and the Share active? |
| 1011 | `paused_connection_retry` | Verbindung unterbrochen – neuer Versuch in %1$s Minuten | Connection interrupted – next attempt in %1$s minutes |
| 1012 | `run_nothing` | Nichts zu tun | Nothing to do |
| 1013 | `run_uploaded` | %1$s übertragen | %1$s transferred |
| 1014 | `run_found` | %1$s bereits vorhanden | %1$s already present |
| 1015 | `run_failed (one)` | %1$s Fehler | %1$s error |
| 1016 | `run_failed (other)` | %1$s Fehler | %1$s errors |
| 1017 | `run_waiting (one)` | %1$s wartet auf Ordnerauswahl | %1$s waiting for folder selection |
| 1018 | `run_waiting (other)` | %1$s warten auf Ordnerauswahl | %1$s waiting for folder selection |
| 1019 | `run_up` | ↑ %1$s hochgeladen | ↑ %1$s uploaded |
| 1020 | `run_down` | ↓ %1$s heruntergeladen | ↓ %1$s downloaded |
| 1021 | `run_trashed` | %1$s in Papierkorb | %1$s in trash |
| 1022 | `run_conflicts (one)` | %1$s Konflikt | %1$s conflict |
| 1023 | `run_conflicts (other)` | %1$s Konflikte | %1$s conflicts |
| 1024 | `run_space_full` | Speicher voll | storage full |
| 1025 | `run_deferred` | %1$s folgen später | %1$s follow later |
| 1026 | `guard_title_remote` | PC-Ordner nicht gefunden | PC folder not found |
| 1027 | `guard_title_local` | Handy-Ordner nicht gefunden | Phone folder not found |
| 1028 | `guard_title_mass` | Viele Dateien würden gelöscht | Many files would be deleted |
| 1029 | `guard_text_remote` | Der PC-Ordner von „%1$s“ fehlt oder ist leer, obwohl schon synchronisiert wurde. Wurde er umbenannt oder verschoben? Bis du entscheidest, ruht dieses Profil. | The PC folder of “%1$s” is missing or empty although it was already synced. Was it renamed or moved? Until you decide, this profile rests. |
| 1030 | `guard_text_local` | Der Handy-Ordner von „%1$s“ fehlt oder ist leer, obwohl schon synchronisiert wurde. Wurde er umbenannt oder verschoben? Bis du entscheidest, ruht dieses Profil. | The phone folder of “%1$s” is missing or empty although it was already synced. Was it renamed or moved? Until you decide, this profile rests. |
| 1031 | `guard_text_folder (one)` | In „%1$s“ würde der ganze Ordner „%2$s“ in den Papierkorb verschoben (insgesamt %3$s Datei). Wurde er wirklich gelöscht? Bis du entscheidest, ruht dieses Profil. | In “%1$s” the whole folder “%2$s” would be moved to the trash (%3$s file in total). Was it really deleted? Until you decide, this profile rests. |
| 1032 | `guard_text_folder (other)` | In „%1$s“ würde der ganze Ordner „%2$s“ in den Papierkorb verschoben (insgesamt %3$s Dateien). Wurde er wirklich gelöscht? Bis du entscheidest, ruht dieses Profil. | In “%1$s” the whole folder “%2$s” would be moved to the trash (%3$s files in total). Was it really deleted? Until you decide, this profile rests. |
| 1033 | `guard_text_mass` | In „%1$s“ würden %2$s von %3$s Dateien in den Papierkorb verschoben. Wurde wirklich so viel gelöscht? Bis du entscheidest, ruht dieses Profil. | In “%1$s”, %2$s of %3$s files would be moved to the trash. Was that much really deleted? Until you decide, this profile rests. |
| 1034 | `guard_title_change` | Viele Dateien würden ersetzt | Many files would be replaced |
| 1035 | `guard_text_change` | In „%1$s“ würden %2$s von %3$s Dateien durch geänderte Versionen ersetzt (geändert auf: %4$s). %5$s Wurde wirklich so viel geändert? Bis du entscheidest, ruht dieses Profil. | In “%1$s”, %2$s of %3$s files would be replaced by changed versions (changed on: %4$s). %5$s Was that much really changed? Until you decide, this profile rests. |
| 1036 | `guard_versions_trash` | Die ersetzten Versionen kommen in den Papierkorb. | The replaced versions go to the trash. |
| 1037 | `guard_versions_gone` | Die ersetzten Versionen sind danach endgültig weg, es gibt keinen Papierkorb. | The replaced versions are gone for good afterwards, there is no trash. |
| 1038 | `guard_side_phone` | Handy | Phone |
| 1039 | `guard_side_pc` | PC | PC |
| 1040 | `guard_side_both` | Handy und PC | Phone and PC |
| 1041 | `guard_text_check` | Der gewählte Ordner von „%1$s“ passt nicht zum bisherigen Abgleichstand. Bis du entscheidest, ruht dieses Profil. | The chosen folder of “%1$s” does not match the previous sync status. Until you decide, this profile rests. |
| 1042 | `delete_log_done` | Gelöscht: %1$s | Deleted: %1$s |
| 1043 | `delete_log_failed` | Löschen fehlgeschlagen: %1$s – %2$s | Deleting failed: %1$s – %2$s |
| 1044 | `delete_log_pc_missing` | Nicht vom Handy entfernt: Die Kopie auf dem PC fehlt oder weicht ab, die Datei wird erneut gesichert: %1$s | Not removed from the phone: the copy on the PC is missing or differs, the file will be backed up again: %1$s |
| 1045 | `delete_log_phone_unreadable` | Nicht vom Handy entfernt: Die Datei ist für die Prüfung nicht lesbar: %1$s | Not removed from the phone: the file cannot be read for the check: %1$s |
| 1046 | `delete_pc_unreachable` | PC nicht erreichbar – nichts gelöscht. Die Dateien bleiben vorgemerkt. | PC not reachable – nothing deleted. The files stay queued. |
| 1047 | `delete_pc_rejected` | PC nicht erkannt – nichts gelöscht. %1$s | PC not recognised – nothing deleted. %1$s |
| 1048 | `delete_pc_reset` | %1$d Dateien nicht entfernt: Die Kopie auf dem PC fehlt oder weicht ab. Sie werden erneut gesichert. | %1$d files not removed: the copy on the PC is missing or differs. They will be backed up again. |
| 1049 | `err_friendly_login` | Benutzer oder Passwort stimmt nicht. Bitte im Profil prüfen (bei einem Microsoft-Konto die E-Mail-Adresse als Benutzer). | User name or password is wrong. Please check the profile (for a Microsoft account use the e-mail address as user). |
| 1050 | `err_friendly_credential_unreadable` | Das gespeicherte Passwort ist nicht mehr lesbar (z. B. nach einem Systemupdate oder einer Wiederherstellung). Bitte im Profil neu eingeben. | The saved password can no longer be read (for example after a system update or a restore). Please enter it again in the profile. |
| 1051 | `err_friendly_credential_unavailable` | Der sichere Speicher für das Passwort ist gerade nicht verfügbar. Es wird später erneut versucht. | The secure storage for the password is not available right now. It will be tried again later. |
| 1052 | `err_friendly_guest_session` | Der PC hat die Anmeldung nur als Gast angenommen (falsches Passwort oder fremdes Gerät). Es wurden keine Dateien übertragen. | The PC accepted the login only as a guest (wrong password or a different device). No files were transferred. |
| 1053 | `err_friendly_login_paused` | Anmeldung pausiert nach einem Fehlversuch: %1$s. LeoSync versucht es höchstens einmal täglich von selbst. | Sign-in paused after a failed attempt: %1$s. LeoSync retries on its own at most once a day. |
| 1054 | `err_friendly_share_missing` | Diese Freigabe gibt es auf dem PC nicht. Prüfe die Schreibweise oder wähle sie mit „Ordner auf dem PC wählen…“. | This Share does not exist on the PC. Check the spelling or pick it with “Choose folder on the PC…”. |
| 1055 | `err_friendly_folder_missing` | Der Ordner wurde auf dem PC nicht gefunden. Wurde er umbenannt oder verschoben? | The folder was not found on the PC. Was it renamed or moved? |
| 1056 | `err_friendly_access` | Kein Zugriff auf diesen Ordner. Erlaube dem Benutzer auf dem PC Lesen und Schreiben (Eigenschaften → Freigabe). | No access to this folder. Allow the user to read and write on the PC (Properties → Sharing). |
| 1057 | `err_friendly_access_unencrypted` | Kein Zugriff auf diesen Ordner. Erlaube dem Benutzer auf dem PC Lesen und Schreiben (Eigenschaften → Freigabe). Verlangt die Freigabe Verschlüsselung, stelle die Verschlüsselung dieses Profils auf «Wenn möglich» oder «Erforderlich». | No access to this folder. Allow the user to read and write on the PC (Properties → Sharing). If the share requires encryption, set the encryption level of this profile to “If possible” or “Required”. |
| 1058 | `eng_file_failed` | ✗ %1$s: %2$s | ✗ %1$s: %2$s |
| 1059 | `err_friendly_write_denied` | Keine Schreibrechte auf der Freigabe am PC. Erlaube dem Benutzer dort das Schreiben (Eigenschaften → Freigabe); oder die Freigabe ist schreibgeschützt. | No write permission on the PC share. Allow the user to write there (Properties → Sharing), or the share is read-only. |
| 1060 | `err_friendly_pc_full` | Auf dem PC ist kein Speicherplatz mehr frei. | The PC has no free storage left. |
| 1061 | `err_friendly_phone_full` | Auf dem Handy ist kein Speicherplatz mehr frei. | The phone has no free storage left. |
| 1062 | `err_friendly_unknown_host` | Der PC-Name wurde nicht gefunden. Trage am besten die IP-Adresse ein, z. B. \\192.168.1.20. | The PC name was not found. Best enter the IP address, e.g. \\192.168.1.20. |
| 1063 | `err_friendly_unreachable` | Der PC ist nicht erreichbar. Ist er eingeschaltet und im selben WLAN? | The PC is not reachable. Is it switched on and on the same Wi-Fi? |
| 1064 | `smb_err_path` | Ungültiger Freigabe-Pfad: „%1$s“ (erwartet \\server\freigabe) | Invalid Share path: “%1$s” (expected \\server\share) |
| 1065 | `smb_err_not_disk` | „%1$s“ ist keine Datei-Freigabe | “%1$s” is not a file Share |
| 1066 | `smb_err_incomplete` | Upload unvollständig: %1$s von %2$s Bytes | Upload incomplete: %1$s of %2$s bytes |
| 1067 | `smb_err_resume` | Fortgesetzter Upload passt nicht zur Datei – wird neu übertragen | Resumed upload does not match the file – will be transferred again |
| 1068 | `smb_err_pc_changed` | Unter %1$s antwortet ein anderer PC als bisher. Es wurden keine Anmeldedaten gesendet. Mit „Verbindung testen“ prüfen und den neuen PC übernehmen. | A different PC answers at %1$s than before. No sign-in data was sent. Use “Test connection” to check it and trust the new PC. |
| 1069 | `smb_err_pc_unknown` | Der PC unter %1$s ist noch nicht erkannt. Es wurden keine Anmeldedaten gesendet. Profil öffnen und „Verbindung testen“ tippen (oder das Profil speichern), damit die App den PC kennenlernt. | The PC at %1$s is not recognised yet. No sign-in data was sent. Open the profile and tap “Test connection” (or save the profile) so the app learns the PC. |
| 1070 | `smb_err_pc_no_id` | Der PC unter %1$s liefert keine Kennung und kann nicht erkannt werden. Es wurden keine Anmeldedaten gesendet. Ein PC ohne Kennung kann mit LeoSync nicht verwendet werden. | The PC at %1$s provides no ID, so it cannot be recognised. No sign-in data was sent. A PC without an ID cannot be used with LeoSync. |
| 1071 | `smb_err_encryption_required` | Für dieses Profil ist die Verschlüsselung erforderlich, aber der PC unter %1$s bietet keine SMB-3-Verschlüsselung an. Es wurden keine Anmeldedaten gesendet. Die Verschlüsselung im Profil ändern oder am PC die SMB-Verschlüsselung aktivieren. | Encryption is required for this profile, but the PC at %1$s does not offer SMB 3 encryption. No sign-in data was sent. Change the encryption setting of the profile or enable SMB encryption on the PC. |
| 1072 | `smb_err_encryption_not_established` | Für dieses Profil ist die Verschlüsselung erforderlich, aber die Verbindung zu %1$s konnte nicht verschlüsselt werden. Die Verbindung wurde getrennt, es wurden keine Daten übertragen. Die Verschlüsselung im Profil ändern oder am PC die SMB-Verschlüsselung prüfen. | Encryption is required for this profile, but the connection to %1$s could not be encrypted. The connection was closed and no data was transferred. Change the encryption setting of the profile or check SMB encryption on the PC. |
| 1073 | `smb_test_missing_folder` | Verbunden, aber Ordner „%1$s“ existiert nicht (wird bei der ersten Synchronisierung angelegt). | Connected, but folder “%1$s” does not exist (will be created at the first sync). |
| 1074 | `smb_test_ok (one)` | Verbindung OK – %1$s (%2$s Eintrag) | Connection OK – %1$s (%2$s entry) |
| 1075 | `smb_test_ok (other)` | Verbindung OK – %1$s (%2$s Einträge) | Connection OK – %1$s (%2$s entries) |
| 1076 | `backup_err_write` | Datei kann nicht geschrieben werden | File cannot be written |
| 1077 | `backup_err_read` | Datei kann nicht gelesen werden | File cannot be read |
| 1078 | `backup_err_version` | Sicherung hat Format-Version %1$s – diese App kennt bis Version %2$s. Bitte LeoSync aktualisieren. | Backup has format version %1$s – this app knows up to version %2$s. Please update LeoSync. |
| 1079 | `backup_err_json` | Die Datei ist keine LeoSync-Sicherung (Inhalt nicht lesbar). | The file is not a LeoSync backup (content not readable). |
| 1080 | `backup_file_prefix` | LeoSync-Sicherung | LeoSync-Backup |
| 1081 | `backup_err_format` | Die Datei ist keine LeoSync-Sicherung. | The file is not a LeoSync backup. |
| 1082 | `backup_err_tampered` | Die Sicherung wurde verändert oder ist beschädigt. Es wurde nichts importiert. | The backup was modified or is damaged. Nothing was imported. |
| 1083 | `backup_err_iterations` | Die Sicherung ist ungültig (Verschlüsselungsparameter ausserhalb des zulässigen Bereichs). Es wurde nichts importiert. | The backup is invalid (encryption parameters out of range). Nothing was imported. |
| 1084 | `stale_pending (one)` | %1$s: %2$s neue Datei wartet, letzte Sicherung %3$s | %1$s: %2$s new file waiting, last backup %3$s |
| 1085 | `stale_pending (other)` | %1$s: %2$s neue Dateien warten, letzte Sicherung %3$s | %1$s: %2$s new files waiting, last backup %3$s |
| 1086 | `stale_last` | %1$s: letzte Sicherung %2$s | %1$s: last backup %2$s |
| 1087 | `stale_no_access` | %1$s: kein Zugriff auf Fotos und Videos, letzte Sicherung %2$s | %1$s: no access to photos and videos, last backup %2$s |
| 1088 | `err_media_access_none` | Kein Zugriff auf Fotos und Videos. Es wurde nichts gesichert. Zugriff in den Handy-Einstellungen erlauben (LeoSync, Berechtigungen). | No access to photos and videos. Nothing was backed up. Allow access in the phone settings (LeoSync, Permissions). |
| 1089 | `err_media_access_partial` | Nur ausgewählte Fotos und Videos sind für LeoSync freigegeben. Es wurde nichts gesichert. Zugriff auf alle Fotos und Videos in den Handy-Einstellungen erlauben. | Only selected photos and videos are shared with LeoSync. Nothing was backed up. Allow access to all photos and videos in the phone settings. |
| 1090 | `space_profile_id` | Profil %1$s | Profile %1$s |
| 1091 | `tree_err_unreadable` | Handy-Ordner nicht lesbar | Phone folder not readable |
| 1092 | `tree_err_mkdir` | Ordner „%1$s“ konnte nicht angelegt werden | Folder “%1$s” could not be created |
| 1093 | `tree_err_read` | Datei nicht lesbar | File not readable |
| 1094 | `tree_err_write` | Datei nicht beschreibbar | File not writable |
| 1095 | `tree_err_rename` | Umbenennen von „%1$s“ fehlgeschlagen | Renaming “%1$s” failed |
| 1096 | `tree_err_name_taken` | „%1$s“ gibt es auf dem Handy unter diesem Namen schon, sie wird aber nicht aufgelistet (nicht indiziert); die Kopie wurde nicht behalten, um Duplikate zu vermeiden | “%1$s” already exists on the phone under this name but is not listed (not indexed); the copy was not kept to avoid duplicates |
| 1097 | `tree_err_size` | Grösse nach Download stimmt nicht (%1$s statt %2$s Bytes) | Size after download does not match (%1$s instead of %2$s bytes) |
| 1098 | `smb_err_download_cut` | Download unterbrochen (%1$s von %2$s Bytes) | Download interrupted (%1$s of %2$s bytes) |
| 1099 | `tree_err_move` | Verschieben nicht unterstützt | Moving not supported |
| 1100 | `tree_err_changed` | Datei wurde während des Laufs geändert | File was changed during the run |
| 1101 | `tree_err_create` | Datei „%1$s“ konnte nicht angelegt werden | File “%1$s” could not be created |
| 1102 | `eng_start_mirror` | Start (%1$s) – Ordner-Synchronisierung „%2$s“ (%3$s) | Start (%1$s) – folder sync “%2$s” (%3$s) |
| 1103 | `eng_reading_folders` | Lese Ordner… | Reading folders… |
| 1104 | `eng_local_missing` | Handy-Ordner nicht gefunden – bitte im Profil neu auswählen | Phone folder not found – please choose it again in the profile |
| 1105 | `eng_offline_preview` | Offline-Vorschau (Freigabe nicht erreichbar): %1$s | Offline preview (Share not reachable): %1$s |
| 1106 | `eng_counts` | Handy: %1$s Dateien, PC: %2$s Dateien | Phone: %1$s files, PC: %2$s files |
| 1107 | `eng_keep_files` | Löschungen werden in diesem Lauf nicht übernommen (deine Entscheidung) | Deletions are not applied in this run (your decision) |
| 1108 | `eng_comparing` | Vergleiche… | Comparing… |
| 1109 | `eng_would_stop` | ⚠ Der Lauf würde anhalten und nachfragen: %1$s | ⚠ The run would stop and ask: %1$s |
| 1110 | `eng_would_trash_folder` | Der Ordner „%1$s“ käme ganz in den Papierkorb | The folder “%1$s” would go to the trash completely |
| 1111 | `eng_would_trash_files` | %1$s von %2$s Dateien kämen in den Papierkorb | %1$s of %2$s files would go to the trash |
| 1112 | `eng_would_change` | %1$s von %2$s Dateien würden durch geänderte Versionen ersetzt (geändert auf: %3$s) | %1$s of %2$s files would be replaced by changed versions (changed on: %3$s) |
| 1113 | `eng_actions_first` | %1$s Aktionen – die ersten %2$s simuliert | %1$s actions – the first %2$s simulated |
| 1114 | `eng_actions_all` | %1$s Aktionen simuliert | %1$s actions simulated |
| 1115 | `eng_wifi_lost` | Abgebrochen: WLAN nicht mehr verbunden | Cancelled: Wi-Fi no longer connected |
| 1116 | `eng_interrupted_log` | Unterbrochen (%1$s) – wird automatisch fortgesetzt | Interrupted (%1$s) – resumes automatically |
| 1117 | `eng_interrupted_mirror` | Unterbrochen (%1$s) – ↑ %2$s / ↓ %3$s übertragen, Rest folgt automatisch | Interrupted (%1$s) – ↑ %2$s / ↓ %3$s transferred, the rest follows automatically |
| 1118 | `eng_paused_log` | Pausiert (von dir) – läuft beim nächsten automatischen Start weiter | Paused (by you) – continues at the next automatic start |
| 1119 | `eng_connection_log_mirror` | Verbindung unterbrochen (%1$s) – wird bei der nächsten Synchronisierung fortgesetzt | Connection interrupted (%1$s) – continues at the next sync |
| 1120 | `eng_connection_mirror` | Verbindung unterbrochen – ↑ %1$s / ↓ %2$s übertragen, Rest folgt bei der nächsten Synchronisierung | Connection interrupted – ↑ %1$s / ↓ %2$s transferred, the rest follows at the next sync |
| 1121 | `eng_run_failed` | Lauf fehlgeschlagen: %1$s | Run failed: %1$s |
| 1122 | `eng_waiting_decision` | Wartet auf deine Entscheidung: %1$s | Waiting for your decision: %1$s |
| 1123 | `eng_trash_local` | 🗑 Handy: %1$s (auf dem PC gelöscht) | 🗑 Phone: %1$s (deleted on the PC) |
| 1124 | `eng_trash_remote` | 🗑 PC: %1$s (auf dem Handy gelöscht) | 🗑 PC: %1$s (deleted on the phone) |
| 1125 | `eng_conflict` | ⚠ Konflikt: %1$s wurde auf Handy und PC geändert | ⚠ Conflict: %1$s was changed on phone and PC |
| 1126 | `eng_transfer_mirror (one)` | Übertrage %1$s Datei mit %2$s parallelen Verbindungen | Transferring %1$s file with %2$s parallel connections |
| 1127 | `eng_transfer_mirror (other)` | Übertrage %1$s Dateien mit %2$s parallelen Verbindungen | Transferring %1$s files with %2$s parallel connections |
| 1128 | `eng_no_space` | Zu wenig Speicher auf dem Handy – übersprungen: %1$s | Not enough storage on the phone – skipped: %1$s |
| 1129 | `eng_on_pc` | auf dem PC | on the PC |
| 1130 | `eng_on_phone` | auf dem Handy | on the phone |
| 1131 | `eng_err_renamed_missing` | Umbenannte Datei nicht gefunden | Renamed file not found |
| 1132 | `eng_conflict_undone` | Auswahl für %1$s wurde rückgängig gemacht – der Konflikt bleibt offen | Choice for %1$s was undone – the conflict stays open |
| 1133 | `eng_err_conflict_name_exhausted` | Kein freier Name für die Konfliktkopie von %1$s | No free name for the conflict copy of %1$s |
| 1134 | `eng_err_conflict_name_differs` | Der Speicher-Anbieter hat die Konfliktkopie "%2$s" statt "%1$s" genannt – nicht hochgeladen, die nächste Synchronisierung überträgt sie als neue Datei | The storage app named the conflict copy "%2$s" instead of "%1$s" – not uploaded, the next sync transfers it as a new file |
| 1135 | `eng_err_after_upload_missing` | Datei nach Upload nicht gefunden | File not found after upload |
| 1136 | `eng_err_after_upload_size` | Grösse nach Upload stimmt nicht | Size after upload does not match |
| 1137 | `eng_err_after_download_missing` | Datei nach Download nicht gefunden | File not found after download |
| 1138 | `eng_err_after_download_size` | Grösse nach Download stimmt nicht | Size after download does not match |
| 1139 | `eng_err_identity_store` | Der Stand des Downloads konnte nicht gespeichert werden. Später erneut versuchen. | Could not save the download state. Try again later. |
| 1140 | `eng_err_identity_store_up` | Der Stand des Uploads konnte nicht gespeichert werden. Später erneut versuchen. | Could not save the upload state. Try again later. |
| 1141 | `eng_conflict_reopened` | Konflikt wieder offen: %1$s wurde seit deiner Entscheidung geändert | Conflict reopened: %1$s changed since your decision |
| 1142 | `run_renamed` | %1$s umbenannt/verschoben | %1$s renamed/moved |
| 1143 | `eng_pv_rename` | ⇄ Umbenannt/verschoben | ⇄ Renamed/moved |
| 1144 | `eng_renamed_pc` | Auf dem PC umbenannt/verschoben: %1$s → %2$s | Renamed/moved on the PC: %1$s → %2$s |
| 1145 | `eng_renamed_phone` | Auf dem Handy umbenannt/verschoben: %1$s → %2$s | Renamed/moved on the phone: %1$s → %2$s |
| 1146 | `eng_rename_skipped` | Umbenennen/Verschieben nicht ausgeführt (inzwischen geändert), wird beim nächsten Lauf normal behandelt: %1$s → %2$s | Rename/move not carried out (changed in the meantime), handled normally next run: %1$s → %2$s |
| 1147 | `eng_rename_failed` | Umbenennen/Verschieben fehlgeschlagen, wird beim nächsten Lauf normal behandelt: %1$s → %2$s (%3$s) | Rename/move failed, handled normally next run: %1$s → %2$s (%3$s) |
| 1148 | `eng_rename_unsupported` | Dieser Speicherort kann Dateien nicht verschieben: Umbenennungen und Verschiebungen werden für dieses Profil nicht mehr erkannt | This storage location cannot move files: renames and moves are no longer detected for this profile |
| 1149 | `eng_net_relearned` | Netz geändert, neu gelernt | Network changed, learned again |
| 1150 | `eng_enc_auto_required` | Verschlüsselung auf ‹Erforderlich› umgestellt, weil der PC verschlüsselt | Encryption set to ‹Required› because the PC encrypts |
| 1151 | `eng_deletion_overruled_phone` | Löschung nicht übernommen: %1$s wurde auf dem Handy geändert | Deletion not applied: %1$s was changed on the phone |
| 1152 | `eng_deletion_overruled_pc` | Löschung nicht übernommen: %1$s wurde auf dem PC geändert | Deletion not applied: %1$s was changed on the PC |
| 1153 | `eng_name_collision_case` | Namen unterscheiden sich nur in Gross-/Kleinschreibung (%3$s): %1$s / %2$s | Names differ only in upper/lower case (%3$s): %1$s / %2$s |
| 1154 | `eng_name_collision_unicode` | Namen unterscheiden sich nur in der Zeichenkodierung (%3$s): %1$s / %2$s | Names differ only in character encoding (%3$s): %1$s / %2$s |
| 1155 | `eng_name_invalid_pc` | Name auf dem PC nicht erlaubt: %1$s | Name not allowed on the PC: %1$s |
| 1156 | `eng_zero_time` | Dieser Speicherort meldet keine Änderungszeiten. Geänderte Dateien gleicher Grösse werden nicht erkannt. Wähle den Ordner wenn möglich über ‹Interner Speicher› bzw. den Datei-Anbieter des Geräts. | This storage location reports no modification times. Changed files of the same size are not detected. If possible, choose the folder via ‹Internal storage› or the device’s file provider. |
| 1157 | `eng_resumed_at` | (fortgesetzt ab %1$s) | (resumed from %1$s) |
| 1158 | `eng_restoring (one)` | Stelle %1$s Datei aus dem Papierkorb wieder her | Restoring %1$s file from the trash |
| 1159 | `eng_restoring (other)` | Stelle %1$s Dateien aus dem Papierkorb wieder her | Restoring %1$s files from the trash |
| 1160 | `eng_restore_gone` | ↺ %1$s: Version im Papierkorb nicht mehr vorhanden – übersprungen | ↺ %1$s: version in the trash no longer present – skipped |
| 1161 | `eng_err_restored_missing` | Wiederhergestellte Datei nicht gefunden | Restored file not found |
| 1162 | `eng_restored` | ↺ %1$s wiederhergestellt (Version vom %2$s) | ↺ %1$s restored (version from %2$s) |
| 1163 | `eng_restore_failed_rolled_back` | ✗ Wiederherstellen %1$s: %2$s – zurückgerollt, wird bei der nächsten Synchronisierung erneut versucht | ✗ Restore %1$s: %2$s – rolled back, will be tried again at the next sync |
| 1164 | `eng_restore_failed_partial` | ✗ Wiederherstellen %1$s: %2$s – nicht vollständig zurückgerollt, siehe Papierkorb | ✗ Restore %1$s: %2$s – not completely rolled back, see trash |
| 1165 | `eng_restore_gave_up` | ✗ Wiederherstellen %1$s: %2$s – zurückgerollt; nach %3$d Versuchen nicht mehr automatisch wiederholt. Vormerkung und Papierkorb-Version bleiben erhalten; auf der Startseite „Erneut versuchen“ oder „Verwerfen“ wählen | ✗ Restore %1$s: %2$s – rolled back; not tried again automatically after %3$d attempts. The request and the trash version are kept; choose “Try again” or “Discard” on the home screen |
| 1166 | `eng_purged_pc` | 🗑 PC-Papierkorb geleert (vorgemerkt): %1$s Tagesordner, %2$s einzelne Dateien endgültig gelöscht | 🗑 PC trash emptied (scheduled): %1$s day folders, %2$s single files permanently deleted |
| 1167 | `eng_purge_pc_failed` | ✗ PC-Papierkorb leeren: %1$s | ✗ Emptying PC trash: %1$s |
| 1168 | `eng_changed_during_run` | ⏭ %1$s: wurde während des Laufs %2$s geändert – folgt bei der nächsten Synchronisierung | ⏭ %1$s: was changed %2$s during the run – follows at the next sync |
| 1169 | `eng_syncing` | Synchronisiere… | Syncing… |
| 1170 | `eng_purge_local_failed` | Papierkorb auf dem Handy nicht geleert: %1$s | Trash on the phone not emptied: %1$s |
| 1171 | `eng_purge_remote_failed` | Papierkorb auf dem PC nicht geleert: %1$s | Trash on the PC not emptied: %1$s |
| 1172 | `eng_purged_expired` | 🗑 Papierkorb: %1$s Ordner älter als %2$s Tage endgültig gelöscht | 🗑 Trash: %1$s folders older than %2$s days permanently deleted |
| 1173 | `eng_tmp_removed` | Verwaiste Teildatei entfernt (%1$s): %2$s | Orphaned partial file removed (%1$s): %2$s |
| 1174 | `eng_tmp_removed_many (one)` | %1$s verwaiste Teildatei entfernt (%2$s) | %1$s orphaned partial file removed (%2$s) |
| 1175 | `eng_tmp_removed_many (other)` | %1$s verwaiste Teildateien entfernt (%2$s) | %1$s orphaned partial files removed (%2$s) |
| 1176 | `eng_tmp_remove_failed` | Verwaiste Teildatei nicht entfernt: %1$s – %2$s | Orphaned partial file not removed: %1$s – %2$s |
| 1177 | `eng_sign_fallback` | Der PC unterstützt keine signierten Verbindungen. Die Übertragung ist nicht gegen Veränderung im Netz geschützt. | The PC does not support signed connections. The transfer is not protected against tampering on the network. |
| 1178 | `eng_old_trashed` | Eine überholte alte Version, die nach einem abgebrochenen Ersetzen liegengeblieben war, wurde in den Papierkorb verschoben: %1$s | An outdated old version left over from an interrupted replace was moved to the trash: %1$s |
| 1179 | `eng_old_kept` | Eine überholte alte Version, die nach einem abgebrochenen Ersetzen liegengeblieben war, konnte nicht in den Papierkorb verschoben werden und bleibt liegen (wird nie gelöscht): %1$s | An outdated old version left over from an interrupted replace could not be moved to the trash and was left in place (never deleted): %1$s |
| 1180 | `eng_pv_upload_trash` | ↑ Handy → PC (PC-Version in Papierkorb) | ↑ Phone → PC (PC version to trash) |
| 1181 | `eng_pv_upload` | ↑ Handy → PC | ↑ Phone → PC |
| 1182 | `eng_pv_download_trash` | ↓ PC → Handy (Handy-Version in Papierkorb) | ↓ PC → Phone (phone version to trash) |
| 1183 | `eng_pv_download` | ↓ PC → Handy | ↓ PC → Phone |
| 1184 | `eng_pv_trash_local` | 🗑 Auf dem Handy in den Papierkorb | 🗑 To the trash on the phone |
| 1185 | `eng_pv_trash_remote` | 🗑 Auf dem PC in den Papierkorb | 🗑 To the trash on the PC |
| 1186 | `eng_pv_conflict` | ⚠ Konflikt – Entscheidung nötig | ⚠ Conflict – decision needed |
| 1187 | `eng_pv_keep_both` | ⇄ Beide Versionen behalten | ⇄ Keep both versions |
| 1188 | `eng_end` | Ende: %1$s | End: %1$s |
| 1189 | `eng_already_in (one)` | = %1$s Datei bereits in %2$s vorhanden | = %1$s file already present in %2$s |
| 1190 | `eng_already_in (other)` | = %1$s Dateien bereits in %2$s vorhanden | = %1$s files already present in %2$s |
| 1191 | `eng_start_photos` | Start (%1$s) – Profil „%2$s“ → %3$s | Start (%1$s) – profile “%2$s” → %3$s |
| 1192 | `eng_searching` | Suche Dateien… | Searching files… |
| 1193 | `eng_filtered (one)` | %1$s Datei durch Filter ausgeschlossen | %1$s file excluded by filter |
| 1194 | `eng_filtered (other)` | %1$s Dateien durch Filter ausgeschlossen | %1$s files excluded by filter |
| 1195 | `eng_found (one)` | %1$s Datei gefunden, %2$s neu, %3$s bereits gesichert | %1$s file found, %2$s new, %3$s already backed up |
| 1196 | `eng_found (other)` | %1$s Dateien gefunden, %2$s neu, %3$s bereits gesichert | %1$s files found, %2$s new, %3$s already backed up |
| 1197 | `eng_too_young` | %1$s noch zu jung (< %2$s min) | %1$s still too young (< %2$s min) |
| 1198 | `eng_connecting` | Verbinde… | Connecting… |
| 1199 | `eng_no_geo` | Länderdaten fehlen – Ordner ohne Länderzusatz | Country data missing – folders without country suffix |
| 1200 | `eng_home_unset` | Heimatland nicht festgelegt: Für Fotoprofile mit Länderordnern ist kein Heimatland festgelegt. Lege es in «Sprache & Farben» fest, damit Fotos von zu Hause ohne Länderordner abgelegt werden. | Home country not set: No home country is set for photo profiles that sort by country. Set it in “Language & colours” so photos from home are stored without a country folder. |
| 1201 | `eng_no_media_location` | Berechtigung „Medien-Standort“ fehlt – GPS wird nicht ausgewertet | Permission “media location” missing – GPS is not evaluated |
| 1202 | `eng_analysing` | Analysiere… | Analysing… |
| 1203 | `eng_new_files_first (one)` | %1$s neue Datei – die ersten %2$s simuliert | %1$s new file – the first %2$s simulated |
| 1204 | `eng_new_files_first (other)` | %1$s neue Dateien – die ersten %2$s simuliert | %1$s new files – the first %2$s simulated |
| 1205 | `eng_new_files_all (one)` | %1$s neue Datei simuliert | %1$s new file simulated |
| 1206 | `eng_new_files_all (other)` | %1$s neue Dateien simuliert | %1$s new files simulated |
| 1207 | `eng_transfer_photos` | Übertrage mit %1$s parallelen Verbindungen | Transferring with %1$s parallel connections |
| 1208 | `eng_analysis_failed` | ✗ %1$s: Analyse fehlgeschlagen: %2$s | ✗ %1$s: analysis failed: %2$s |
| 1209 | `eng_waiting_groups (one)` | %1$s Datei wartet auf Ordnerauswahl (%2$s) | %1$s file waiting for folder selection (%2$s) |
| 1210 | `eng_waiting_groups (other)` | %1$s Dateien warten auf Ordnerauswahl (%2$s) | %1$s files waiting for folder selection (%2$s) |
| 1211 | `eng_interrupted_photos` | Unterbrochen (%1$s) – %2$s übertragen, Rest folgt automatisch | Interrupted (%1$s) – %2$s transferred, the rest follows automatically |
| 1212 | `eng_paused_photos` | Pausiert (von dir) – %1$s übertragen, Rest beim nächsten automatischen Start | Paused (by you) – %1$s transferred, the rest at the next automatic start |
| 1213 | `eng_connection_log_photos` | Verbindung unterbrochen (%1$s) – offene Dateien werden bei der nächsten Synchronisierung übertragen | Connection interrupted (%1$s) – open files are transferred at the next sync |
| 1214 | `eng_connection_photos` | Verbindung unterbrochen – %1$s übertragen, Rest folgt bei der nächsten Synchronisierung | Connection interrupted – %1$s transferred, the rest follows at the next sync |
| 1215 | `eng_transferring` | Übertrage… | Transferring… |
| 1216 | `eng_err_unreadable` | Datei nicht lesbar: %1$s | File not readable: %1$s |
| 1217 | `eng_err_verify` | Prüfung nach Upload fehlgeschlagen – Datei wird beim nächsten Lauf erneut übertragen | Check after upload failed – the file will be transferred again at the next run |
| 1218 | `eng_err_verify_cleanup` | Die fehlerhafte Kopie auf dem PC konnte nicht entfernt werden (%1$s): %2$s | The faulty copy on the PC could not be removed (%1$s): %2$s |
| 1219 | `eng_present_unverified` | Bereits auf dem PC, aber Gleichheit nicht bestätigt – bleibt auf dem Handy: %1$s | Already on the PC, but not confirmed identical – stays on the phone: %1$s |
| 1220 | `tree_sd_card` | SD-Karte | SD card |
| 1221 | `tree_unknown_folder` | Handy-Ordner | Mobile folder |
| 1222 | `eng_trash_migrated_phone` | 🗑 Papierkorb auf dem Handy nach «%1$s» übernommen | 🗑 Trash on the phone moved to “%1$s” |
| 1223 | `eng_trash_migrated_pc` | 🗑 Papierkorb auf dem PC nach «%1$s» übernommen | 🗑 Trash on the PC moved to “%1$s” |
| 1224 | `eng_trash_migrate_failed_phone` | Papierkorb auf dem Handy nicht nach «%1$s» übernommen (%2$s) – nächster Versuch bei der nächsten Synchronisierung, nichts geht verloren | Trash on the phone not moved to “%1$s” (%2$s) – will be tried again at the next sync, nothing is lost |
| 1225 | `eng_trash_migrate_failed_pc` | Papierkorb auf dem PC nicht nach «%1$s» übernommen (%2$s) – nächster Versuch bei der nächsten Synchronisierung, nichts geht verloren | Trash on the PC not moved to “%1$s” (%2$s) – will be tried again at the next sync, nothing is lost |
| 1226 | `eng_trash_pc_fallback` | Der PC nimmt den Papierkorb-Ordner «%1$s» nicht an (%3$s); ersatzweise wird «%2$s» verwendet, nichts geht verloren | The PC does not accept the trash folder “%1$s” (%3$s); “%2$s” is used instead, nothing is lost |
| 1227 | `tree_err_rename_short` | Umbenennen fehlgeschlagen | Renaming failed |
| 1228 | `decision_folder_path` | Ordnerpfad unter dem Jahr, z. B. %1$s (der letzte Ordner muss %2$s enthalten) | Folder path below the year, e.g. %1$s (the last folder must contain %2$s) |
| 1229 | `decision_err_one` | Bitte genau einen Ordnernamen angeben, der %1$s enthält, z. B. „%1$s Urlaub“. | Please enter a single folder name that contains %1$s, e.g. “%1$s Holiday”. |
| 1230 | `decision_err_two` | Bitte <Land>\<MM> angeben, z. B. „%1$s“. Der letzte Ordner muss die Monatszahl enthalten. | Please enter <country>\<MM>, e.g. “%1$s”. The last folder must contain the month number. |
| 1231 | `decision_err_empty` | Ordnernamen dürfen nicht leer sein, „.“ oder „..“ lauten. | Folder names must not be empty, “.” or “..”. |
| 1232 | `decision_err_month` | Der letzte Ordner muss die Monatszahl %1$s enthalten. | The last folder must contain the month number %1$s. |
| 1233 | `decision_folder_name_year` | Ordnername (muss mit %1$s beginnen) | Folder name (must start with %1$s) |
| 1234 | `decision_folder_path_year` | Ordnerpfad, z. B. %1$s (der erste Ordner muss mit %2$s beginnen) | Folder path, e.g. %1$s (the first folder must start with %2$s) |
| 1235 | `decision_err_one_year` | Bitte genau einen Ordnernamen angeben, der mit %1$s beginnt, z. B. „%1$s Urlaub“. | Please enter a single folder name that starts with %1$s, e.g. “%1$s Holiday”. |
| 1236 | `decision_err_two_year` | Bitte <Jahr>\<Land> angeben, z. B. „%1$s“. Der erste Ordner muss mit der Jahreszahl beginnen. | Please enter <year>\<country>, e.g. “%1$s”. The first folder must start with the year. |
| 1237 | `decision_err_year` | Der erste Ordner muss mit der Jahreszahl %1$s beginnen. | The first folder must start with the year %1$s. |

## Hersteller-Hinweise

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 1238 | `vendor_oplus_1` | App-Info → Akkuverwaltung der App (bzw. Akkunutzung): „Hintergrundaktivität erlauben“ (wichtigste Einstellung), „Vordergrundaktivität zulassen“ und „Automatischer Start“ einschalten | App info → App battery management (or Battery usage): turn on “Allow background activity” (most important), “Allow foreground activity” and “Auto launch” |
| 1239 | `vendor_oplus_2` | In der Übersicht der zuletzt genutzten Apps LeoSync sperren (Karte lange drücken → Sperren) | Lock LeoSync in the recent apps overview (long-press the card → Lock) |
| 1240 | `vendor_samsung_1` | App-Info → Akku: „Nicht eingeschränkt“ wählen | App info → Battery: choose “Unrestricted” |
| 1241 | `vendor_samsung_2` | Einstellungen → Akku → Hintergrundnutzungslimits: LeoSync zu „Nie ruhende Apps“ hinzufügen | Settings → Battery → Background usage limits: add LeoSync to “Never sleeping apps” |
| 1242 | `vendor_xiaomi_1` | App-Info → „Autostart“ einschalten | App info → turn on “Autostart” |
| 1243 | `vendor_xiaomi_2` | App-Info → Energiesparmodus: „Keine Einschränkungen“ wählen | App info → Battery saver: choose “No restrictions” |
| 1244 | `vendor_xiaomi_3` | In der Übersicht der zuletzt genutzten Apps LeoSync sperren | Lock LeoSync in the recent apps overview |
| 1245 | `vendor_huawei_1` | Einstellungen → Akku → App-Start: LeoSync auf „Manuell verwalten“ stellen und alle drei Schalter einschalten | Settings → Battery → App launch: set LeoSync to “Manage manually” and turn on all three switches |

## Schutz, Import-Checkliste, Umzug, Akku-Tipp

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 1246 | `prot_ok` | OK | OK |
| 1247 | `prot_cancel` | Abbrechen | Cancel |
| 1248 | `prot_understood` | Verstanden | Got it |
| 1249 | `prot_enc_title` | Verschlüsselung nicht verfügbar | Encryption not available |
| 1250 | `prot_enc_text` | Für „%1$s“ ist Verschlüsselung vorgeschrieben, aber der PC oder das NAS bietet sie gerade nicht an. Es wird nichts übertragen. Mögliche Ursachen: Die Einstellung am NAS oder PC wurde geändert, oder jemand stört die Verbindung im Netz. | Encryption is required for “%1$s”, but the PC or NAS does not offer it right now. Nothing is transferred. Possible causes: the setting on the NAS or PC was changed, or someone is interfering with the connection on the network. |
| 1251 | `prot_enc_card_line` | Verschlüsselung abgelehnt | Encryption refused |
| 1252 | `prot_enc_profile_banner` | Verschlüsselung nicht verfügbar: Der PC oder das NAS bietet sie gerade nicht an. Dieses Profil ist angehalten, es wird nichts übertragen. | Encryption not available: the PC or NAS does not offer it right now. This profile is paused and nothing is transferred. |
| 1253 | `prot_auto_info` | Verschlüsselung automatisch auf ‹Erforderlich› gestellt, weil dein PC verschlüsselt. Das schützt vor einer unbemerkten Herabstufung. | Encryption automatically set to ‹Required› because your PC encrypts. This protects against a silent downgrade. |
| 1254 | `prot_less_title` | Weniger Schutz? | Less protection? |
| 1255 | `prot_less_text` | Die Übertragung dieses Profils ist danach nicht mehr sicher vor Mitlesen. Für dieses Profil stellt LeoSync nie mehr automatisch auf ‹Erforderlich› um. | Afterwards, transfers of this profile are no longer safe from eavesdropping. LeoSync will never again switch this profile to ‹Required› automatically. |
| 1256 | `prot_less_ok` | Schutz verringern | Reduce protection |
| 1257 | `prot_enc_auto_note` | Bei ‹Wenn möglich› und ‹Aus› stellt LeoSync nie automatisch um. | With ‹If possible› and ‹Off›, LeoSync never switches automatically. |
| 1258 | `prot_vol_no` | Nicht synchronisieren | Do not sync |
| 1259 | `prot_vol_stay` | Das Profil bleibt angehalten, bis du weiter wählst. | The profile stays paused until you choose to continue. |
| 1260 | `prot_vol_confirm_title` | Mit diesem Laufwerk weiter? | Continue with this drive? |
| 1261 | `prot_vol_confirm_text` | LeoSync merkt sich das neue Laufwerk und prüft danach den PC-Ordner per Stichprobe. Fahre nur fort, wenn du den Wechsel selbst veranlasst hast. | LeoSync remembers the new drive and then checks the PC folder with a spot check. Only continue if you caused the change yourself. |
| 1262 | `prot_vol_confirm_ok` | Mit diesem Laufwerk fortfahren | Continue with this drive |
| 1263 | `prot_gphotos_tip` | Tipp: Gib Speicherplatz auf dem Handy erst nach einer Synchronisierung frei, am sichersten mit „Speicher freigeben“ in LeoSync. Es löscht nur Fotos, die nachweislich auf dem PC liegen. Google Fotos kann Originale löschen, bevor sie gesichert sind. | Tip: Free up phone storage only after a sync, most safely with “Free up space” in LeoSync. It only deletes photos that are verified to be on the PC. Google Photos can delete originals before they are backed up. |
| 1264 | `chk_title_one` | Nach dem Import: noch ein Schritt | After the import: one step left |
| 1265 | `chk_title_many` | Nach dem Import: noch %1$d Schritte | After the import: %1$d steps left |
| 1266 | `chk_text` | Deine Profile warten auf den ersten Start. Erledige die Schritte, dann läuft alles wie gewohnt. | Your profiles are waiting for their first run. Finish the steps and everything works as before. |
| 1267 | `chk_row` | %1$s · %2$s | %1$s · %2$s |
| 1268 | `chk_step_folder` | Ordner neu verknüpfen | Reconnect folder |
| 1269 | `chk_step_test` | Verbindung testen | Test connection |
| 1270 | `chk_btn_folder` | Ordner wählen | Choose folder |
| 1271 | `chk_btn_test` | Verbindung testen | Test connection |
| 1272 | `chk_btn_sync` | Jetzt starten | Start now |
| 1273 | `trash_note_migration` | Dein Papierkorb zieht auf den neuen Ordner „@LeoSync-Bin“ um, sobald offene Wiederherstellungen erledigt sind. Bis dahin liegen Dateien noch im alten Ordner „.LeoSync-Bin“. Es geht nichts verloren. | Your trash is moving to the new folder “@LeoSync-Bin” as soon as pending restores are done. Until then, files stay in the old folder “.LeoSync-Bin”. Nothing is lost. |
| 1274 | `trash_note_exhausted` | Eine Wiederherstellung ist mehrfach fehlgeschlagen und hält den Umzug auf. Versuche sie erneut oder verwirf sie. | A restore failed several times and is holding up the move. Try it again or discard it. |
| 1275 | `trash_note_pc_fallback` | Dein PC oder NAS lehnt den Ordnernamen „@LeoSync-Bin“ ab. LeoSync verwendet deshalb dort weiterhin „.LeoSync-Bin“. Das ist normal, deine Dateien sind geschützt. | Your PC or NAS rejects the folder name “@LeoSync-Bin”. LeoSync therefore keeps using “.LeoSync-Bin” there. This is normal; your files are protected. |
| 1276 | `enc_more` | Mehr dazu | More |
| 1277 | `enc_more_steps` | Windows: PowerShell als Administrator öffnen. Eine Freigabe: Set-SmbShare -Name <Freigabename> -EncryptData $true. Alle Freigaben: Set-SmbServerConfiguration -EncryptData $true. Synology und QNAP: in den SMB-Einstellungen SMB 3 und die Verschlüsselung (Transportverschlüsselung) aktivieren. Ältere Geräte oder Linux-Samba ohne SMB 3 können das nicht; dann „Wenn möglich“ wählen. | Windows: open PowerShell as administrator. One share: Set-SmbShare -Name <ShareName> -EncryptData $true. All shares: Set-SmbServerConfiguration -EncryptData $true. Synology and QNAP: turn on SMB 3 and encryption (transport encryption) in the SMB settings. Older devices or Linux Samba without SMB 3 cannot do this; then choose “If possible”. |
| 1278 | `setup_notif_help` | Sonst erfährst du nicht, wenn eine Synchronisierung fertig ist oder deine Entscheidung braucht. | Otherwise you will not know when a sync is done or needs your decision. |
| 1279 | `setup_media_help` | Nötig, damit LeoSync deine Fotos sichern kann. Solange der Zugriff fehlt, wird nichts gesichert. | Needed so LeoSync can back up your photos. Nothing is backed up while access is missing. |
| 1280 | `setup_media_partial_help` | Es sind nur ausgewählte Fotos freigegeben. LeoSync braucht den Zugriff auf alle Fotos und Videos, um sie zu sichern. Solange er fehlt, wird nichts gesichert. Wähle in den App-Berechtigungen «Alle erlauben». | Only selected photos are shared. LeoSync needs access to all photos and videos to back them up. Nothing is backed up while it is missing. Choose “Allow all” in the app permissions. |
| 1281 | `unused_tip_title` | Berechtigungen behalten | Keep permissions |
| 1282 | `unused_tip_text` | Android entzieht Apps, die mehrere Monate nicht geöffnet werden, die Berechtigungen. Dann kann LeoSync deine Fotos nicht mehr lesen. Schalte für LeoSync die Einstellung «App-Aktivität pausieren, wenn nicht genutzt» (bei älteren Versionen «Berechtigungen entfernen, wenn App nicht verwendet wird») aus. | Android removes the permissions of apps that are not opened for several months. Then LeoSync can no longer read your photos. Switch off the setting “Pause app activity if unused” (on older versions “Remove permissions if app isn’t used”) for LeoSync. |
| 1283 | `unused_tip_btn` | Einstellung öffnen | Open setting |
| 1284 | `setup_battery_help` | Damit LeoSync im Hintergrund zuverlässig läuft. | So LeoSync runs reliably in the background. |
| 1285 | `battery_tip_title` | Zuverlässige Hintergrund-Synchronisierung | Reliable background sync |
| 1286 | `battery_tip_text` | Ohne die Akku-Ausnahme kann Android automatische Synchronisierungen verzögern oder auslassen. | Without the battery exception, Android can delay or skip automatic syncs. |
| 1287 | `battery_tip_reason` | Eine Synchronisierung musste ohne Vordergrund laufen. | A sync had to run without a foreground notification. |
| 1288 | `battery_tip_later` | Nicht jetzt | Not now |
| 1289 | `battery_tip_done` | Habe ich eingestellt | I have set this |
| 1290 | `perm_battery_skipped` | (Zurückgestellt) | (Skipped) |
| 1291 | `setup_battery_btn` | App-Einstellungen öffnen | Open app settings |
| 1292 | `setup_battery_how` | So geht es | How to |
| 1293 | `setup_battery_steps` | 1. „App-Einstellungen öffnen“ tippen (App-Info von LeoSync). 2. „Akku“, „Akkunutzung“ oder „Akkuverwaltung der App“ wählen. 3. „Uneingeschränkt“ wählen. Heisst die Auswahl bei deinem Handy anders, meint sie dasselbe: „Hintergrundaktivität erlauben“ einschalten oder „Nicht optimieren“ wählen. 4. Zurück zu LeoSync. Wichtig: „App-Aktivität bei Nichtnutzung stoppen“ muss AUS bleiben, ersetzt aber die Akku-Einstellung nicht; beides ist nötig. Manche Handys brauchen zusätzlich „Automatischer Start“. | 1. Tap “Open app settings” (App info of LeoSync). 2. Choose “Battery”, “Battery usage” or “App battery management”. 3. Choose “Unrestricted”. If your phone words it differently it means the same: turn on “Allow background activity” or choose “Not optimised”. 4. Return to LeoSync. Important: “Pause app activity if unused” must stay OFF, but it does not replace the battery setting; you need both. Some phones also need “Auto launch”. |
| 1294 | `loc_title` | Aufnahmeort der Fotos lesen? | Read where your photos were taken? |
| 1295 | `loc_text` | Für Länderordner liest LeoSync den Aufnahmeort aus deinen Fotos (GPS-Daten im Foto), um den Ordner zu bestimmen. Der Ort wird nur auf deinem Handy ausgewertet; LeoSync speichert und sendet ihn nicht gesondert. Die Fotos selbst werden unverändert übertragen. | For country folders, LeoSync reads the capture location from your photos (GPS data in the photo) to choose the folder. The location is evaluated only on your phone; LeoSync does not store or send it separately. The photos themselves are transferred unchanged. |
| 1296 | `loc_continue` | Weiter | Continue |
| 1297 | `loc_not_now` | Nicht jetzt | Not now |
| 1298 | `loc_missing` | Aufnahmeort: Berechtigung fehlt | Capture location: permission missing |
| 1299 | `loc_grant` | Erteilen | Grant |
| 1300 | `move_title` | Von der alten LeoSync-Version umziehen? | Move from the old LeoSync version? |
| 1301 | `move_text` | Deine Profile ziehst du mit einer Sicherung um. Das geht in wenigen Schritten. | You move your profiles with a backup. It takes a few steps. |
| 1302 | `move_start` | Umzug starten | Start moving |
| 1303 | `move_fresh` | Neu einrichten | Set up fresh |
| 1304 | `move_steps_title` | Von der alten LeoSync-Version umziehen | Move from the old LeoSync version |
| 1305 | `move_step1` | 1. Pausiere in der alten App alle Profile. | 1. Pause all profiles in the old app. |
| 1306 | `move_step2` | 2. In der alten App: Einstellungen → Sicherung exportieren und die Datei speichern. Wähle dabei ein Export-Passwort: Dann werden die SMB-Passwörter verschlüsselt in der Datei gespeichert. Ohne Export-Passwort enthält die Datei keine Passwörter, du gibst sie nach dem Import neu ein. | 2. In the old app: Settings → export a backup and save the file. Choose an export password: then the SMB passwords are saved encrypted in the file. Without one, the file contains no passwords and you enter them again after the import. |
| 1307 | `move_step3` | 3. Hier: „Sicherung importieren“. | 3. Here: “Import backup”. |
| 1308 | `move_step4` | 4. Starte danach die erste Synchronisierung mit „Jetzt starten“ auf der Startseite. | 4. Then start the first sync with “Start now” on the home screen. |
| 1309 | `move_step5` | 5. Deinstalliere die alte App erst, wenn alles läuft. | 5. Uninstall the old app only when everything works. |
| 1310 | `move_warn` | Wichtig: Lass nicht beide Apps gleichzeitig dieselben Ordner synchronisieren. Pausiere in der alten App alle Profile, bevor du hier startest, und deinstalliere sie erst, wenn alles läuft. | Important: do not let both apps sync the same folders at the same time. Pause all profiles in the old app before you start here, and uninstall it only when everything works. |
| 1311 | `move_security` | Sicherheit: Die Sicherungsdatei enthält deine Profileinstellungen und Serveradressen. SMB-Passwörter sind nur enthalten, wenn du ein Export-Passwort wählst, und dann verschlüsselt. Bewahre die Datei sicher auf und lösche sie nach dem Import. | Security: the backup file contains your profile settings and server addresses. SMB passwords are only included if you choose an export password, and then they are encrypted. Keep the file safe and delete it after the import. |
| 1312 | `move_to_import` | Zur Sicherung (Einstellungen) | To backup (Settings) |
| 1313 | `settings_updates_play` | Updates kommen über Google Play. | Updates are delivered through Google Play. |
| 1314 | `err_friendly_plaintext` | Der PC hat unverschlüsselt geantwortet, obwohl die Verbindung verschlüsselt sein sollte. Die Verbindung wurde zur Sicherheit getrennt und es wurde nichts übertragen. Mögliche Ursachen: Jemand stört die Verbindung im Netz, oder der PC ist falsch eingestellt. | The PC replied unencrypted although the connection should be encrypted. The connection was closed for safety and nothing was transferred. Possible causes: someone is interfering with the connection on the network, or the PC is misconfigured. |
| 1315 | `err_friendly_signing` | Der PC signiert seine Antworten nicht mehr, früher tat er es. Die Verbindung wurde zur Sicherheit getrennt und es wurde nichts übertragen. Mögliche Ursachen: Die Einstellung am NAS oder PC wurde geändert, oder jemand stört die Verbindung im Netz. | The PC no longer signs its replies, although it used to. The connection was closed for safety and nothing was transferred. Possible causes: the setting on the NAS or PC was changed, or someone is interfering with the connection on the network. |
| 1316 | `sign_text` | Der Server hat die Verbindung von „%1$s“ früher signiert, jetzt nicht mehr. Ohne Signierung kann die Verbindung unbemerkt verändert werden. Mögliche Ursachen: Die Einstellung am NAS oder PC wurde geändert, oder jemand stört die Verbindung im Netz. Bis du entscheidest, bleibt dieses Profil angehalten. | The server used to sign the connection of “%1$s”, now it does not. Without signing, the connection can be altered unnoticed. Possible causes: the setting on the NAS or PC was changed, or someone is interfering with the connection on the network. Until you decide, this profile stays paused. |
| 1317 | `sign_allow_title` | Ohne Signierung erlauben? | Allow without signing? |
| 1318 | `sign_allow_text` | Die Verbindung dieses Profils kann danach unbemerkt verändert werden. Wähle das nur, wenn du die Einstellung am NAS oder PC selbst geändert hast. Beim nächsten Lauf merkt sich LeoSync den neuen Stand. | Afterwards, the connection of this profile can be altered unnoticed. Only choose this if you changed the setting on the NAS or PC yourself. On the next run LeoSync remembers the new state. |
| 1319 | `sign_allow_ok` | Erlauben | Allow |
| 1320 | `conflict_res` | %1$d × %2$d px | %1$d × %2$d px |
| 1321 | `conflict_res_video` | %1$d × %2$d px · %3$s | %1$d × %2$d px · %3$s |
| 1322 | `conflict_bigger` | (grösser) | (larger) |
| 1323 | `conflict_res_hint` | Messenger verkleinern Fotos oft. Die Datei mit der höheren Auflösung hat meist die bessere Qualität. | Messengers often shrink photos. The file with the higher resolution usually has the better quality. |

## Meldungen je Ursache, Sammelkachel

| Nr. | Schlüssel | Deutsch | Englisch |
|---:|---|---|---|
| 1324 | `prob_title_guard` | Synchronisierung angehalten – Entscheidung | Sync stopped – decide |
| 1325 | `prob_title_plaintext` | Unverschlüsselte Antwort abgewiesen | Unencrypted reply rejected |
| 1326 | `prob_title_unsigned` | Unsignierte Antwort abgewiesen | Unsigned reply rejected |
| 1327 | `prob_title_pc_unrecognised` | PC nicht erkannt | PC not recognised |
| 1328 | `prob_title_enc_refused` | Verschlüsselung nicht verfügbar | Encryption not available |
| 1329 | `prob_title_sign_refused` | Signierung nicht mehr verfügbar | Signing no longer available |
| 1330 | `prob_title_login` | Anmeldung fehlgeschlagen | Sign-in failed |
| 1331 | `prob_title_access_denied` | Zugriff verweigert | Access denied |
| 1332 | `prob_title_credentials_unreadable` | Gespeicherte Passwörter nicht lesbar | Saved passwords cannot be read |
| 1333 | `prob_title_share_missing` | Freigabe nicht gefunden | Share not found |
| 1334 | `prob_title_access_unencrypted` | Freigabe verlangt Verschlüsselung | Share requires encryption |
| 1335 | `prob_title_pc_full` | PC-Speicher voll | PC storage full |
| 1336 | `prob_title_phone_full` | Handy-Speicher voll | Phone storage full |
| 1337 | `prob_title_media_access` | Zugriff auf Fotos und Videos fehlt | Access to photos and videos missing |
| 1338 | `msg_grant_access` | Zugriff erlauben | Allow access |
| 1339 | `prob_title_guest` | Nur als Gast angemeldet | Signed in only as guest |
| 1340 | `prob_title_negotiation` | Verbindungsaufbau fehlgeschlagen | Connection setup failed |
| 1341 | `prob_title_pc_folder_missing` | Ordner auf dem PC fehlt | Folder on the PC missing |
| 1342 | `prob_title_phone_folder_lost` | Zugriff auf den Handy-Ordner verloren | Access to the phone folder lost |
| 1343 | `prob_title_restore_failed` | Wiederherstellung fehlgeschlagen | Restore failed |
| 1344 | `prob_title_unknown` | Synchronisierung fehlgeschlagen | Sync failed |
| 1345 | `prob_title_conflicts` | Konflikte warten | Conflicts are waiting |
| 1346 | `prob_title_month_folders` | Ordner entscheiden | Folders to decide |
| 1347 | `prob_title_delete_confirm` | Löschungen bestätigen | Confirm deletions |
| 1348 | `prob_title_pc_unreachable` | PC nicht erreichbar | PC not reachable |
| 1349 | `prob_title_partial` | Einzelne Dateien fehlgeschlagen | Some files failed |
| 1350 | `prob_level_1` | Daten gefährdet – Entscheidung | Data at risk – decide |
| 1351 | `prob_level_2` | Sicherheit | Security |
| 1352 | `prob_level_3` | Braucht dein Eingreifen | Needs your action |
| 1353 | `prob_level_4` | Entscheidung zu Dateien | Decision about files |
| 1354 | `prob_level_5` | Vorübergehend | Temporary |
| 1355 | `prob_level_tip` | Tipp | Tip |
| 1356 | `msg_title_messages` | Meldungen | Messages |
| 1357 | `msg_counter` | %1$d von %2$d | %1$d of %2$d |
| 1358 | `msg_prev` | Vorherige Meldung | Previous message |
| 1359 | `msg_next` | Nächste Meldung | Next message |
| 1360 | `msg_region` | Meldungen, %1$d von %2$d | Messages, %1$d of %2$d |
| 1361 | `msg_new_important` | Eine wichtigere Meldung ist eingetroffen | A more important message arrived |
| 1362 | `msg_show` | Anzeigen | Show |
| 1363 | `msg_retry` | Erneut versuchen | Try again |
| 1364 | `msg_retrying` | Wird erneut versucht … | Trying again … |
| 1365 | `msg_enter_password` | Passwort neu eingeben | Enter password again |
| 1366 | `msg_open_profile` | Profil öffnen | Open profile |
| 1367 | `msg_open_profile_named` | Profil „%1$s“ öffnen | Open profile “%1$s” |
| 1368 | `msg_more_profiles` | + %1$d weitere | + %1$d more |
| 1369 | `msg_affects` | Betrifft: %1$s | Affects: %1$s |
| 1370 | `msg_decide` | Entscheiden | Decide |
| 1371 | `msg_lower_named` | Schutz verringern: %1$s | Reduce protection: %1$s |
| 1372 | `msg_pw_title` | Passwort neu eingeben | Enter password again |
| 1373 | `msg_pw_text` | Ein Passwort für alle Profile mit diesem Konto. LeoSync probiert zuerst ein Profil, damit das Konto nicht durch wiederholte Fehlversuche gesperrt wird. | One password for all profiles that use this account. LeoSync tries one profile first so the account is not locked by repeated failures. |
| 1374 | `msg_pw_ok` | Speichern und testen | Save and test |
| 1375 | `msg_pw_failed` | Anmeldung fehlgeschlagen. Das Passwort wurde für die anderen Profile nicht gespeichert. | Sign-in failed. The password was not saved for the other profiles. |
| 1376 | `msg_pw_pc_unknown` | Der PC unter %1$s ist noch nicht erkannt, deshalb wurde nichts gesendet. Das Profil öffnen, dort das Passwort eingeben und „Verbindung testen“ tippen. | The PC at %1$s is not recognised yet, so nothing was sent. Open the profile, enter the password there and tap “Test connection”. |
| 1377 | `msg_pw_done` | Passwort gespeichert. Wird erneut versucht … | Password saved. Trying again … |
| 1378 | `msg_unreachable_text` | Der PC war seit einem Tag oder länger nicht erreichbar. | The PC could not be reached for a day or more. |
| 1379 | `msg_status_count (one)` | %1$d Meldung | %1$d message |
| 1380 | `msg_status_count (other)` | %1$d Meldungen | %1$d messages |
| 1381 | `home_headline_waiting` | Wartet auf dich | Waiting for you |
| 1382 | `msg_label_guard` | Entscheidung nötig · Synchronisierung angehalten | Decision needed · sync stopped |
| 1383 | `msg_setup_count (one)` | %1$d Einrichtungsproblem | %1$d setup issue |
| 1384 | `msg_setup_count (other)` | %1$d Einrichtungsprobleme | %1$d setup issues |
| 1385 | `msg_tip_count (one)` | %1$d Tipp | %1$d tip |
| 1386 | `msg_tip_count (other)` | %1$d Tipps | %1$d tips |
| 1387 | `chk_waiting_group (one)` | %1$d Profil wartet auf die erste Synchronisierung. | %1$d profile is waiting for its first sync. |
| 1388 | `chk_waiting_group (other)` | %1$d Profile warten auf die erste Synchronisierung. | %1$d profiles are waiting for their first sync. |
| 1389 | `home_headline_errors` | Fehler | Errors |
| 1390 | `home_headline_messages` | Meldungen | Messages |

