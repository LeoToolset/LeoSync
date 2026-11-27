# navigiere-Selbsttest.ps1 - Offline-Selbsttest fuer tools\navigiere.ps1 (ohne Emulator: -Trockenlauf und simulierte Dumps)
# Aufruf: powershell -NoProfile -ExecutionPolicy Bypass -File tools\navigiere-Selbsttest.ps1
# Schreibt nur in einen eigenen Temp-Ordner. Exit 0 alle bestanden, 1 sonst. Reines ASCII (PowerShell 5.1).
$ErrorActionPreference = 'Stop'
$navOrig = Join-Path $PSScriptRoot 'navigiere.ps1'
# Arbeitsordner im Projekt unter tmp\ (nicht %TMP%: Virenschutz; tmp/ ist in .gitignore)
$w = Join-Path (Join-Path (Split-Path -Parent $PSScriptRoot) 'tmp') ('navigiere-selbsttest-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
[void](New-Item -ItemType Directory -Path $w -Force)
$Utf8 = New-Object System.Text.UTF8Encoding($false)
# Getestet wird eine Kopie mit festem Testwert im Produktblock (unabhaengig vom Wert des Produkts)
$navText = [IO.File]::ReadAllText($navOrig, $Utf8)
$kennung = '(?m)^\$KeinHochwischenId = .*$'
$treffer = [regex]::Match($navText, $kennung)
$hatKennung = $treffer.Success
$nav = Join-Path $w 'navigiere.ps1'
if ($hatKennung) { $navText = $navText.Replace($treffer.Value.TrimEnd("`r"), ('$KeinHochwischenId = ' + "'nav_startseite_(pause|verlauf)$'")) }
$treffer2 = [regex]::Match($navText, '(?m)^\$EingabeFenster = .*$')
$hatEingabe = $treffer2.Success
if ($hatEingabe) { $navText = $navText.Replace($treffer2.Value.TrimEnd("`r"), ('$EingabeFenster = ' + "'^(Assistent|Profil bearbeiten)'")) }
[IO.File]::WriteAllText($nav, $navText, $Utf8)
$L = [string][char]0xAB; $R = [string][char]0xBB; $oe = [string][char]0xF6; $Ue = [string][char]0xDC
$md = Join-Path $w 'navigation.md'
[IO.File]::WriteAllText($md, (@(
            '# Navigation Test', 'Start-Intent: `ch.test.app/.Main`', '',
            '## Regeln (diesen Kopf einmal je Sitzung lesen)', 'Weg: tippe 1,1', '',
            '## Aufbau eines Abschnitts', '```text', '## Muster', 'Weg: start | tippe <<X>>', '```', '',
            '## Startseite', ('Erkennung: #home_titel ' + $L + 'Startseite|Home' + $R), 'Von: Start', 'Weg: warte 1', '',
            '## Verlauf (Protokoll)', ('Erkennung: ' + $L + $Ue + 'bertragungen|Transfers' + $R), 'Von: Startseite', 'Weg: tippe #nav_verlauf', '',
            ('## Verlauf l' + $oe + 'schen (Dialog)'), ('Erkennung: <<Gesamten Verlauf l' + $oe + 'schen?|Delete entire history?>>'), 'Von: Verlauf (Protokoll)', '1. Weg: tippe 1003,171 | tippe 1.0=436,1368 1.5=736,1660', '',
            '## Einstellungen', 'Erkennung: "Benachrichtigungen|Notifications"', 'Von: Startseite', ('Weg: tippe ' + $L + 'Einstellungen|Settings' + $R), '',
            '## Statistik', '1. Start: Startseite', '',
            '## Alt (linear)', 'Weg: start | tippe "Pause" | pruefe <<Wie lange pausieren?>>', '',
            '## Kaputt', 'Von: Gibtsnicht', 'Weg: tippe <<X>>'
        ) -join "`n"), $Utf8)
$mkDump = {
    param([string]$name, [string[]]$knoten)
    $p = Join-Path $w ($name + '.xml')
    # Wurzelknoten wie im echten Dump: ganzer Bildschirm 1080x2400 (ergibt die Hoehe fuer die Randbereiche)
    [IO.File]::WriteAllText($p, ("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation=`"0`"><node text=`"`" content-desc=`"`" resource-id=`"`" bounds=`"[0,0][1080,2400]`" />" + ($knoten -join '') + '</hierarchy>'), $Utf8)
    return $p
}
$n = { param($t, $d, $r, $b) "<node text=`"$t`" content-desc=`"$d`" resource-id=`"$r`" bounds=`"$b`" />" }
$dHome = & $mkDump 'home' @((& $n 'Startseite' '' 'home_titel' '[0,0][1080,100]'), (& $n '' 'Verlauf' 'nav_verlauf' '[800,120][942,222]'), (& $n 'Pause' '' '' '[540,120][674,222]'), (& $n 'Einstellungen' '' '' '[0,500][1080,600]'))
$verl = & $mkDump 'verlauf' @((& $n 'Transfers' '' '' '[0,300][1080,400]'))
$dlg = & $mkDump 'dialog' @((& $n ($Ue + 'bertragungen') '' '' '[0,300][1080,400]'), (& $n ('Gesamten Verlauf l' + $oe + 'schen?') '' '' '[100,1000][980,1100]'))
$einst = & $mkDump 'einst' @((& $n 'Benachrichtigungen' '' '' '[0,300][1080,400]'))
$fremd = & $mkDump 'fremd' @((& $n 'Irgendwas' '' '' '[0,300][1080,400]'))

# Zweites Netz: Rueckweg-Zeile, wische bis, fremdes Paket
$md2 = Join-Path $w 'navigation2.md'
[IO.File]::WriteAllText($md2, (@(
            'Start-Intent: `ch.test.app/.Main`', '',
            '## Startseite', 'Erkennung: <<Startseite>>', 'Von: Start', 'Weg: warte 1', '',
            '## Editor', 'Erkennung: <<Editorkopf>>', 'Von: Startseite', 'Weg: wische bis <<Karte>> | tippe <<Karte>>', '',
            '## Editor: Bereich offen', 'Erkennung: <<Bereichsinhalt>>', 'Von: Editor', 'Weg: tippe <<Bereich>>', 'Rueckweg: keiner', '',
            '## Editor: Liste offen', 'Erkennung: <<Listeninhalt>>', 'Von: Editor', 'Weg: tippe <<Liste>>', ('0. R' + [char]0xFC + 'ckweg: tippe <<Zuklappen>>'), '',
            '## Einstellungen', 'Erkennung: <<Einstellungen>>', 'Von: Startseite', 'Weg: tippe <<Einstellungen>>'
        ) -join "`n"), $Utf8)
$np = { param($t, $d, $r, $b, $p) "<node text=`"$t`" content-desc=`"$d`" resource-id=`"$r`" package=`"$p`" bounds=`"$b`" />" }
$eKopf = & $mkDump 'editorkopf' @((& $n 'Editorkopf' '' '' '[0,0][1080,100]'), (& $n 'oben' '' '' '[0,500][1080,600]'))
$eUnten = & $mkDump 'editorunten' @((& $n 'unten' '' '' '[0,500][1080,600]'))
$eKarte = & $mkDump 'editorkarte' @((& $n 'Karte' '' '' '[0,900][1080,1000]'))
$bereich = & $mkDump 'bereich' @((& $n 'Editorkopf' '' '' '[0,0][1080,100]'), (& $n 'Bereichsinhalt' '' '' '[0,500][1080,600]'))
$listeOffen = & $mkDump 'listeoffen' @((& $n 'Editorkopf' '' '' '[0,0][1080,100]'), (& $n 'Listeninhalt' '' '' '[0,500][1080,600]'), (& $n 'Zuklappen' '' '' '[0,700][1080,800]'))
$hKopf = & $mkDump 'homekopf' @((& $n 'Startseite' '' '' '[0,0][1080,100]'), (& $n '' '' 'nav_startseite_verlauf' '[800,120][942,222]'))
$hKarte = & $mkDump 'homekarte' @((& $n 'Startseite' '' '' '[0,0][1080,100]'), (& $n 'Karte' '' '' '[0,900][1080,1000]'))
$launcher = & $mkDump 'launcher' @((& $np 'Einstellungen' '' '' '[0,500][1080,600]' 'com.android.launcher'))
$appHome = & $mkDump 'apphome' @((& $np 'Startseite' '' '' '[0,0][1080,100]' 'ch.test.app'), (& $np 'Einstellungen' '' '' '[0,500][1080,600]' 'ch.test.app'))
$appEinst = & $mkDump 'appeinst' @((& $np 'Einstellungen' '' '' '[0,300][1080,400]' 'ch.test.app'))
# Systemdialog im Task der App (Ordnerauswahl)
$ordner = & $mkDump 'ordner' @((& $np 'Ordner verwenden' '' '' '[0,2000][1080,2100]' 'com.google.android.documentsui'))
# Karte am unteren Rand angeschnitten (Mitte im Randbereich, ganz darin) bzw. am Seitenende teilweise darueber
$hRand = & $mkDump 'homerand' @((& $n 'Startseite' '' '' '[0,0][1080,100]'), (& $n 'Karte' '' '' '[456,2295][1038,2400]'))
$hEnde = & $mkDump 'homeende' @((& $n 'Startseite' '' '' '[0,0][1080,100]'), (& $n 'Karte' '' '' '[0,2220][1080,2400]'))

$script:ok = 0; $script:fehler = 0
$run = {
    param([string[]]$a)
    $all = @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $nav, '-Datei', $md) + $a
    $out = & powershell @all
    return [pscustomobject]@{ Exit = $LASTEXITCODE; Out = (@($out) -join "`n") }
}
$pruefe = {
    param([string]$name, [bool]$bed, [string]$detail)
    if ($bed) { $script:ok++; Write-Output ('OK      ' + $name) } else { $script:fehler++; Write-Output ('FEHLER  ' + $name + ' | ' + $detail) }
}
$dl = { param([string[]]$f) ($f -join ',') }

& $pruefe 'Produktblock: Zeilen $KeinHochwischenId und $EingabeFenster vorhanden' ($hatKennung -and $hatEingabe) $navOrig
$r = & $run @('-Liste')
& $pruefe 'Liste: Fenster mit/ohne Weg, Codeblock und Regeln ausgenommen' ($r.Exit -eq 0 -and $r.Out -match 'Mit Weg \(6\)' -and $r.Out -match 'Ohne Weg \(1\): Statistik' -and $r.Out -notmatch 'Muster|Regeln') $r.Out
& $pruefe 'Liste: Netzfehler (Von unbekannt, Erkennung fehlt) gemeldet, Altzeile ohne Fehler' ($r.Out -match "Kaputt: Von 'Gibtsnicht' unbekannt" -and $r.Out -notmatch 'Alt \(linear\):') $r.Out

$r = & $run @('-Ziel', ('verlauf l' + $oe + 'schen'), '-Trockenlauf', '-Schrift', '1,5', '-Geraet', 'emulator-5554')
& $pruefe 'Trockenlauf: Plan ab App-Start ueber Startseite und Verlauf' ($r.Exit -eq 0 -and $r.Out -match 'Plan: \? > \(App-Start\), \(App-Start\) > Startseite, Startseite > Verlauf \(Protokoll\), Verlauf \(Protokoll\) > Verlauf l') $r.Out
& $pruefe 'Trockenlauf: start, #id, feste und schriftabhaengige Koordinate, -Geraet' ($r.Out -match 'adb -s emulator-5554 shell am force-stop ch\.test\.app' -and $r.Out -match 'tippe #nav_verlauf' -and $r.Out -match 'input tap 1003 171' -and $r.Out -match 'input tap 736 1660' -and $r.Out -match 'Trockenlauf ok') $r.Out
$r = & $run @('-Ziel', ('verlauf l' + $oe + 'schen'), '-Trockenlauf', '-Schrift', '2.0')
& $pruefe 'Schrift 2,0 ohne Koordinate: Exit 1' ($r.Exit -eq 1 -and $r.Out -match 'keine Koordinate fuer Schrift 2\.0') $r.Out

$r = & $run @('-Ziel', 'Verlauf (Protokoll)', '-DumpDatei', (& $dl @($dHome, $dHome, $verl)))
& $pruefe 'Erkennung Startseite (#id): kein Neustart, tippe #id, EN-Alternative erkannt' ($r.Exit -eq 0 -and $r.Out -notmatch 'force-stop' -and $r.Out -match 'input tap 871 171' -and $r.Out -match 'angekommen: Verlauf \(Protokoll\) \(Weg: Startseite > Verlauf \(Protokoll\); 1 Uebergaenge') $r.Out
$r = & $run @('-Ziel', 'Verlauf (Protokoll)', '-DumpDatei', (& $dl @($verl)))
& $pruefe 'Bereits am Ziel: keine Schritte' ($r.Exit -eq 0 -and $r.Out -match 'war bereits dort' -and $r.Out -notmatch 'adb ') $r.Out
$r = & $run @('-Ziel', 'Einstellungen', '-DumpDatei', (& $dl @($dlg, $verl, $dHome, $dHome, $einst)))
& $pruefe 'Dialog erkannt (tiefstes Fenster), Rueckweg 2x zurueck statt Neustart, Text mit | im Schritt' ($r.Exit -eq 0 -and ([regex]::Matches($r.Out, 'keyevent 4')).Count -eq 2 -and $r.Out -notmatch 'force-stop' -and $r.Out -match 'input tap 540 550' -and $r.Out -match '3 Uebergaenge') $r.Out
$r = & $run @('-Ziel', 'Verlauf (Protokoll)', '-DumpDatei', (& $dl @($dHome, $dHome, $einst, $dHome, $dHome, $verl)))
& $pruefe 'Abweichung erkannt (Einstellungen statt Verlauf): Neuplanung, dann angekommen' ($r.Exit -eq 0 -and $r.Out -match '1 Neuplanung' -and $r.Out -match "\[neu ab 'Einstellungen'\]" -and $r.Out -match 'angekommen') $r.Out
$r = & $run @('-Ziel', 'Verlauf (Protokoll)', '-DumpDatei', (& $dl @($dHome, $dHome, $fremd)))
& $pruefe 'Unbekanntes Fenster: nach 2 Neuplanungen Exit 3 mit kompakter Diagnose' ($r.Exit -eq 3 -and $r.Out -match 'NICHT angekommen: .*steht auf unbekanntem Fenster; sichtbar: Irgendwas') $r.Out
$r = & $run @('-Ziel', 'Einstellungen', '-DumpDatei', (& $dl @($dHome, $fremd)))
& $pruefe 'Element fehlt im Schritt: Neuplanung bzw. Exit 3 statt Absturz' (($r.Exit -eq 3 -and $r.Out -match 'nicht gefunden') -or ($r.Exit -eq 3)) $r.Out

$r = & $run @('-Ziel', 'Alt (linear)', '-Trockenlauf')
& $pruefe 'Alte lineare Weg-Zeile (start ... pruefe) gilt als Von: Start' ($r.Exit -eq 0 -and $r.Out -match '\(App-Start\) > Alt \(linear\)' -and $r.Out -match 'tippe Pause') $r.Out
$r = & $run @('-Ziel', 'Kaputt')
& $pruefe 'Ziel mit Netzfehler: Exit 1' ($r.Exit -eq 1 -and $r.Out -match 'Wegnetz unvollstaendig') $r.Out
$r = & $run @('-Ziel', 'Statistik')
& $pruefe 'Abschnitt ohne Weg: Exit 1 mit Hinweis auf Regel 10' ($r.Exit -eq 1 -and $r.Out -match 'keine Weg-Zeile') $r.Out
$r = & $run @('-Ziel', 'Verlauf')
& $pruefe 'Mehrdeutiges Ziel: Exit 1' ($r.Exit -eq 1 -and $r.Out -match 'Mehrdeutig') $r.Out
$r = & $run @('-Ziel', 'Gibtsnicht')
& $pruefe 'Unbekanntes Ziel: Exit 1' ($r.Exit -eq 1 -and $r.Out -match 'Kein Abschnitt') $r.Out

$md = $md2
$ab = 'swipe 30 1700 30 900 800'; $auf = 'swipe 30 900 30 1700 800'
$r = & $run @('-Ziel', 'Editor: Liste', '-DumpDatei', (& $dl @($bereich, $listeOffen)), '-Trockenlauf')
& $pruefe 'Rueckweg keiner: aus dem Bereich kein zurueck, Weg ueber App-Start' ($r.Out -notmatch 'keyevent 4' -and $r.Out -match 'force-stop') $r.Out
$r = & $run @('-Ziel', 'Einstellungen', '-DumpDatei', (& $dl @($listeOffen, $listeOffen, $eKopf, $hKopf, $appHome, $appEinst)))
& $pruefe 'Rueckweg mit eigenen Schritten (Umlaut-Schreibweise): tippe Zuklappen' ($r.Out -match 'input tap 540 750') $r.Out
$r = & $run @('-Ziel', 'Editor', '-DumpDatei', (& $dl @($hKopf, $hKarte, $hKarte, $eKopf)))
& $pruefe 'Editor ist mehrdeutig (Titel exakt hat Vorrang)' ($r.Out -notmatch 'Mehrdeutig') $r.Out
# Karte liegt oberhalb: abwaerts bis zum Ende, dann aufwaerts
$md3 = Join-Path $w 'navigation3.md'
[IO.File]::WriteAllText($md3, (@('Start-Intent: `ch.test.app/.Main`', '', '## Seite', 'Erkennung: <<unten>>', 'Von: Start', 'Weg: warte 1', '',
            '## Ziel', 'Erkennung: <<Editorkopf>>', 'Von: Seite', 'Weg: wische bis <<Karte>> | tippe <<Karte>>') -join "`n"), $Utf8)
$md = $md3
$r = & $run @('-Ziel', 'Ziel', '-DumpDatei', (& $dl @($eUnten, $eUnten, $eUnten, $eUnten, $eKarte, $eKarte, $eKopf)))
& $pruefe 'wische bis: erst abwaerts (langsam), am Ende aufwaerts, dann gefunden' ($r.Exit -eq 0 -and $r.Out -match ([regex]::Escape($ab) + '[\s\S]*' + [regex]::Escape($auf)) -and $r.Out -match 'input tap 540 950' -and $r.Out -notmatch 'force-stop') $r.Out
$md = $md2
# Startseite: nie aufwaerts, sondern Neustart und erneut abwaerts
$r = & $run @('-Ziel', 'Editor', '-DumpDatei', (& $dl @($hKopf, $hKopf, $hKopf, $hKopf, $hKarte, $hKarte, $eKopf)))
$vorNeustart = ($r.Out -split 'force-stop')[0]
& $pruefe 'wische bis auf der Startseite: nie aufwaerts, Neustart, dann gefunden' ($r.Exit -eq 0 -and $r.Out -notmatch [regex]::Escape($auf) -and $r.Out -match 'force-stop' -and $vorNeustart -match [regex]::Escape($ab)) $r.Out
$r = & $run @('-Ziel', 'Einstellungen', '-DumpDatei', (& $dl @($launcher, $appHome, $appHome, $appEinst)))
& $pruefe 'Fremdes Paket vorn: gleichnamiges Launcher-Symbol zaehlt nicht, direkt start' ($r.Exit -eq 0 -and $r.Out -match 'force-stop' -and $r.Out -notmatch 'keyevent 4' -and $r.Out -notmatch 'war bereits dort') $r.Out
& $pruefe 'Fremdes Paket vorn: Launcher wird nie beendet, Start mit geleertem Task' ($r.Out -notmatch 'force-stop com\.android\.launcher' -and $r.Out -match 'am start --activity-clear-task -n ch\.test\.app/\.Main') $r.Out
$r = & $run @('-Ziel', 'Einstellungen', '-DumpDatei', (& $dl @($ordner, $appHome, $appHome, $appEinst)))
& $pruefe 'Systemdialog vorn (Ordnerauswahl): zuerst beendet, dann App mit geleertem Task, angekommen' ($r.Exit -eq 0 -and $r.Out -match ('force-stop com\.google\.android\.documentsui[\s\S]*force-stop ch\.test\.app[\s\S]*am start --activity-clear-task') -and $r.Out -match 'angekommen: Einstellungen') $r.Out
# Fehler B: angeschnittenes Element am unteren Rand gilt nicht als gefunden
$r = & $run @('-Ziel', 'Editor', '-DumpDatei', (& $dl @($hRand, $hRand, $hKarte, $hKarte, $eKopf)))
& $pruefe 'wische bis: Element im unteren Randbereich nicht gefunden, ein Schritt weiter, dann Tipp in der Mitte' ($r.Exit -eq 0 -and ([regex]::Matches($r.Out, [regex]::Escape($ab))).Count -eq 1 -and $r.Out -match 'input tap 540 950' -and $r.Out -notmatch 'input tap 747 2347') $r.Out
$r = & $run @('-Ziel', 'Editor', '-DumpDatei', (& $dl @($hEnde, $hEnde, $hEnde, $hEnde, $eKopf)))
& $pruefe 'wische bis am Seitenende: Element teilweise ueber dem Randbereich, Tipp ausserhalb davon' ($r.Exit -eq 0 -and $r.Out -match 'input tap 540 2238' -and $r.Out -notmatch 'force-stop') $r.Out
$r = & $run @('-Ziel', 'Editor', '-DumpDatei', (& $dl @($hRand, $hRand, $hRand, $hRand, $hRand, $hRand, $hRand)))
& $pruefe 'wische bis: Element ganz im Randbereich am Seitenende gilt nie als gefunden (kein Tipp in die Navigationsleiste)' ($r.Exit -eq 3 -and $r.Out -notmatch 'input tap 747') $r.Out

# LEO-20261127-018: Auswahl in einer Liste (@Wahl, -Profil), Eingabefenster, Erkennung nach dem Scrollen
$md4 = Join-Path $w 'navigation4.md'
[IO.File]::WriteAllText($md4, (@('Start-Intent: `ch.test.app/.Main`', '',
            '## Startseite', 'Erkennung: <<Startseite>>', 'Von: Start', 'Weg: warte 1', '',
            '## Profil bearbeiten', 'Erkennung: #profil_titel', 'Von: Startseite', 'Weg: wische bis #profil_karte @Wahl | tippe #profil_karte @Wahl', '',
            '## Profil bearbeiten: Simulation', 'Erkennung: #sim_titel', 'Von: Profil bearbeiten', 'Weg: tippe #sim', '',
            '## Assistent: Schritt 1', 'Erkennung: #schritt1', 'Von: Startseite', 'Weg: tippe <<Neu>>', '',
            '## Assistent: Schritt 2', 'Erkennung: #schritt2', 'Von: Assistent: Schritt 1', 'Weg: tippe #weiter', '',
            '## Einstellungen', 'Erkennung: <<Einstellungsseite>>', 'Von: Startseite', 'Weg: tippe <<Einstellungen>>') -join "`n"), $Utf8)
$md = $md4
$pHome = & $mkDump 'profilhome' @((& $n 'Startseite' '' '' '[0,0][1080,100]'), (& $n '' '' 'profil_karte' '[0,500][1080,700]'), (& $n 'Encrypted SMB' '' '' '[50,520][600,580]'),
    (& $n '' '' 'profil_karte' '[0,800][1080,1000]'), (& $n 'EncryptedSMB_2' '' '' '[50,820][600,880]'), (& $n 'Neu' '' '' '[0,1200][1080,1300]'), (& $n 'Einstellungen' '' '' '[0,1400][1080,1500]'))
$pB = & $mkDump 'profilb' @((& $n '' '' 'profil_titel' '[0,0][1080,100]'), (& $n 'EncryptedSMB_2' '' '' '[0,120][1080,200]'), (& $n '' '' 'sim' '[0,1500][1080,1600]'))
$pSim = & $mkDump 'profilsim' @((& $n '' '' 'sim_titel' '[0,0][1080,100]'))
$s1 = & $mkDump 'schritt1' @((& $n '' '' 'schritt1' '[0,200][1080,300]'), (& $n '' '' 'weiter' '[0,1500][1080,1600]'))
$s1unten = & $mkDump 'schritt1unten' @((& $n 'Feld unten' '' '' '[0,600][1080,700]'), (& $n '' '' 'weiter' '[0,1500][1080,1600]'))
$s2 = & $mkDump 'schritt2' @((& $n '' '' 'schritt2' '[0,200][1080,300]'))
$s2unten = & $mkDump 'schritt2unten' @((& $n 'Feld zwei unten' '' '' '[0,600][1080,700]'))
$leer = & $mkDump 'leer' @((& $n 'Irgendwas anderes' '' '' '[0,600][1080,700]'))
$r = & $run @('-Ziel', 'Profil bearbeiten', '-Profil', 'EncryptedSMB_2', '-DumpDatei', (& $dl @($pHome, $pHome, $pHome, $pB)))
& $pruefe '-Profil: Karte mit dem Profilnamen gewaehlt (nicht die erste), Ergebniszeile nennt sie' ($r.Exit -eq 0 -and $r.Out -match 'input tap 540 900' -and $r.Out -notmatch 'input tap 540 600' -and $r.Out -match 'gewaehlt: EncryptedSMB_2') $r.Out
$r = & $run @('-Ziel', 'Profil bearbeiten', '-DumpDatei', (& $dl @($pHome, $pHome, $pHome, $pB)))
& $pruefe 'ohne -Profil: erste Karte, Ergebniszeile nennt den Profilnamen' ($r.Exit -eq 0 -and $r.Out -match 'input tap 540 600' -and $r.Out -match 'gewaehlt: Encrypted SMB') $r.Out
$r = & $run @('-Ziel', 'Profil bearbeiten', '-Profil', 'Gibtsnicht', '-DumpDatei', (& $dl @($pHome)))
& $pruefe '-Profil unbekannt: nie ein falsches Profil oeffnen, Exit 3' ($r.Exit -eq 3 -and $r.Out -notmatch 'input tap' -and $r.Out -match "mit 'Gibtsnicht' nicht gefunden") $r.Out
$r = & $run @('-Ziel', 'Einstellungen', '-Profil', 'EncryptedSMB_2', '-DumpDatei', (& $dl @($pHome)))
& $pruefe '-Profil fuer einen Weg ohne @Wahl: Exit 1' ($r.Exit -eq 1 -and $r.Out -match 'keinen Schritt mit @Wahl') $r.Out
$r = & $run @('-Ziel', 'Simulation', '-Profil', 'EncryptedSMB_2', '-DumpDatei', (& $dl @($pB, $pB, $pSim)))
& $pruefe '-Profil, steht schon im richtigen Profil (Name sichtbar): direkt weiter, kein Neustart' ($r.Exit -eq 0 -and $r.Out -notmatch 'force-stop' -and $r.Out -match 'input tap 540 1550') $r.Out
$r = & $run @('-Ziel', 'Simulation', '-Profil', 'Encrypted SMB', '-DumpDatei', (& $dl @($pB)))
& $pruefe '-Profil, steht in einem anderen Profil (Eingabefenster): Abbruch statt Neustart' ($r.Exit -eq 3 -and $r.Out -notmatch 'force-stop' -and $r.Out -match 'Eingabefenster') $r.Out
$r = & $run @('-Ziel', 'Assistent: Schritt 2', '-DumpDatei', (& $dl @($s1, $s1, $leer)))
& $pruefe 'Eingabefenster: Ziel nicht erkannt -> Abbruch ohne Neuplanung und ohne Neustart' ($r.Exit -eq 3 -and $r.Out -match 'Eingabefenster, keine Neuplanung' -and $r.Out -notmatch 'force-stop' -and $r.Out -notmatch 'Neuplanung\)') $r.Out
$r = & $run @('-Ziel', 'Assistent: Schritt 2', '-DumpDatei', (& $dl @($s1unten, $s1, $s1, $s2)))
& $pruefe 'Start im gescrollten Assistenten: nach oben wischen, erkannt, kein Neustart' ($r.Exit -eq 0 -and $r.Out -match [regex]::Escape($auf) -and $r.Out -notmatch 'force-stop' -and $r.Out -match 'Weg: Assistent: Schritt 1 > Assistent: Schritt 2') $r.Out
$r = & $run @('-Ziel', 'Assistent: Schritt 2', '-DumpDatei', (& $dl @($s1, $s1, $s2unten, $s2)))
& $pruefe 'Ziel nach dem Uebergang gescrollt: nach oben wischen, angekommen ohne Neuplanung' ($r.Exit -eq 0 -and $r.Out -match [regex]::Escape($auf) -and $r.Out -notmatch 'Neuplanung' -and $r.Out -match 'angekommen: Assistent: Schritt 2') $r.Out

Write-Output ''
Write-Output ("Ergebnis: {0} bestanden, {1} fehlgeschlagen. Ordner: {2}" -f $script:ok, $script:fehler, $w)
if ($script:fehler -gt 0) { exit 1 }
exit 0
