# navigiere-Selbsttest.ps1 - Offline-Selbsttest fuer tools\navigiere.ps1 (ohne Emulator: -Trockenlauf und simulierte Dumps)
# Aufruf: powershell -NoProfile -ExecutionPolicy Bypass -File tools\navigiere-Selbsttest.ps1
# Schreibt nur in einen eigenen Temp-Ordner. Exit 0 alle bestanden, 1 sonst. Reines ASCII (PowerShell 5.1).
$ErrorActionPreference = 'Stop'
$nav = Join-Path $PSScriptRoot 'navigiere.ps1'
$w = Join-Path ([IO.Path]::GetTempPath()) ('navigiere-selbsttest-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
[void](New-Item -ItemType Directory -Path $w -Force)
$Utf8 = New-Object System.Text.UTF8Encoding($false)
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
    [IO.File]::WriteAllText($p, ("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><hierarchy rotation=`"0`">" + ($knoten -join '') + '</hierarchy>'), $Utf8)
    return $p
}
$n = { param($t, $d, $r, $b) "<node text=`"$t`" content-desc=`"$d`" resource-id=`"$r`" bounds=`"$b`" />" }
$dHome = & $mkDump 'home' @((& $n 'Startseite' '' 'home_titel' '[0,0][1080,100]'), (& $n '' 'Verlauf' 'nav_verlauf' '[800,120][942,222]'), (& $n 'Pause' '' '' '[540,120][674,222]'), (& $n 'Einstellungen' '' '' '[0,500][1080,600]'))
$verl = & $mkDump 'verlauf' @((& $n 'Transfers' '' '' '[0,300][1080,400]'))
$dlg = & $mkDump 'dialog' @((& $n ($Ue + 'bertragungen') '' '' '[0,300][1080,400]'), (& $n ('Gesamten Verlauf l' + $oe + 'schen?') '' '' '[100,1000][980,1100]'))
$einst = & $mkDump 'einst' @((& $n 'Benachrichtigungen' '' '' '[0,300][1080,400]'))
$fremd = & $mkDump 'fremd' @((& $n 'Irgendwas' '' '' '[0,300][1080,400]'))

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

Write-Output ''
Write-Output ("Ergebnis: {0} bestanden, {1} fehlgeschlagen. Ordner: {2}" -f $script:ok, $script:fehler, $w)
if ($script:fehler -gt 0) { exit 1 }
exit 0
