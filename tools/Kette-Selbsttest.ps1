# Kette-Selbsttest.ps1 - Selbsttest fuer tools\Kette.ps1 (Kettenmodus, Protokoll)
# Aufruf: powershell -NoProfile -ExecutionPolicy Bypass -File tools\Kette-Selbsttest.ps1
# Arbeitet nur in einem eigenen Ordner unter tmp\ ($env:LEO_KETTE_DIR); eine echte Kette bleibt unberuehrt.
# Exit 0 alle bestanden, 1 sonst. Reines ASCII (PowerShell 5.1).
$ErrorActionPreference = 'Stop'
$Utf8 = New-Object System.Text.UTF8Encoding($false)
$skript = Join-Path $PSScriptRoot 'Kette.ps1'
$w = Join-Path (Join-Path (Split-Path -Parent $PSScriptRoot) 'tmp') ('kette-selbsttest-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
[void](New-Item -ItemType Directory -Path $w -Force)
$env:LEO_KETTE_DIR = $w
$marke = Join-Path $w 'aktiv.json'
$script:ok = 0; $script:fehler = 0
$pruefe = {
    param([string]$name, [bool]$bed, [string]$detail)
    if ($bed) { $script:ok++; Write-Output ('OK      ' + $name) } else { $script:fehler++; Write-Output ('FEHLER  ' + $name + ' | ' + $detail) }
}
$run = {
    param([string[]]$a)
    $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try { $out = @(& powershell -NoProfile -ExecutionPolicy Bypass -File $skript @a 2>&1 | ForEach-Object { [string]$_ }); $rc = $LASTEXITCODE }
    finally { $ErrorActionPreference = $alt }
    return [pscustomobject]@{ Exit = $rc; Out = ($out -join "`n") }
}

foreach ($f in @($skript, $PSCommandPath)) {
    $n = @([IO.File]::ReadAllBytes($f) | Where-Object { $_ -gt 127 }).Count
    & $pruefe ('reines ASCII: ' + (Split-Path -Leaf $f)) ($n -eq 0) "$n Bytes > 127"
}
$r = & $run @('-Help')
& $pruefe '-Help: Exit 0, Hilfe' ($r.Exit -eq 0 -and $r.Out -match 'schritt' -and $r.Out -match 'ende') $r.Out
$r = & $run @('gibtsnicht')
& $pruefe 'Unbekannter Befehl: Exit 1' ($r.Exit -eq 1) $r.Out
$r = & $run @('status')
& $pruefe 'status ohne Kette' ($r.Exit -eq 0 -and $r.Out -match 'Keine aktive Kette') $r.Out
$r = & $run @('start', '-Id', 'K-2026-1', '-Start', 'LeoSync:PM')
& $pruefe 'start: ungueltige Id Exit 1, keine Markierung' ($r.Exit -eq 1 -and -not (Test-Path $marke)) $r.Out
$r = & $run @('start', '-Id', 'K-20261127-1', '-Start', 'LeoSync')
& $pruefe 'start: ungueltige Startrolle Exit 1' ($r.Exit -eq 1 -and -not (Test-Path $marke)) $r.Out
$r = & $run @('start', '-Id', 'K-20261127-1', '-Start', 'LeoSync:PM', '-Glieder', 'LeoSync:Development, LeoSync:QA,LeoSync:Documentation')
$m = $null; if (Test-Path $marke) { $m = [IO.File]::ReadAllText($marke, $Utf8) | ConvertFrom-Json }
$stunden = -1; if ($m) { $ab = $m.Ablauf; if ($ab -isnot [datetime]) { $ab = [DateTime]::Parse([string]$ab, [Globalization.CultureInfo]::InvariantCulture, [Globalization.DateTimeStyles]::RoundtripKind) }; $stunden = ($ab.ToUniversalTime() - [DateTime]::UtcNow).TotalHours }
& $pruefe 'start: Markierung mit Id, Start, Glieder, Ablauf in 12 h' ($r.Exit -eq 0 -and $m -and $m.Id -eq 'K-20261127-1' -and $m.Start -eq 'LeoSync:PM' -and $m.Glieder -eq 'LeoSync:Development,LeoSync:QA,LeoSync:Documentation' -and $stunden -gt 11.9 -and $stunden -le 12) ($r.Out + " | h=$stunden")
$r = & $run @('start', '-Id', 'K-20261127-2', '-Start', 'Leo:PK')
& $pruefe 'zweiter start bei aktiver Kette: Exit 3, Markierung unveraendert' ($r.Exit -eq 3 -and ([IO.File]::ReadAllText($marke) -match 'K-20261127-1')) $r.Out
$r = & $run @('schritt', '-Id', 'K-20261127-1', '-Glied', 'LeoSync:Development', '-Status', 'fertig', '-Text', 'x')
& $pruefe 'schritt: ungueltiger Status Exit 1' ($r.Exit -eq 1) $r.Out
$r = & $run @('schritt', '-Id', 'K-20261127-1', '-Glied', 'LeoSync:Development', '-Status', 'erledigt', '-Text', '')
& $pruefe 'schritt: Text fehlt Exit 1' ($r.Exit -eq 1) $r.Out
$r = & $run @('schritt', '-Id', 'K-20261127-9', '-Glied', 'LeoSync:Development', '-Status', 'erledigt', '-Text', 'x')
& $pruefe 'schritt: andere Kette Exit 3' ($r.Exit -eq 3 -and $r.Out -match 'aktiv: K-20261127-1') $r.Out
$r1 = & $run @('schritt', '-Id', 'K-20261127-1', '-Glied', 'LeoSync:Development', '-Status', 'erledigt', '-Text', ("SYNC-1 umgesetzt`r`nzweite Zeile"))
$r2 = & $run @('schritt', '-Id', 'K-20261127-1', '-Glied', 'LeoSync:QA', '-Status', 'uebersprungen', '-Text', 'Emulator startet nicht')
$r3 = & $run @('schritt', '-Id', 'K-20261127-1', '-Glied', 'LeoSync:Documentation', '-Status', 'vorgemerkt', '-Text', 'Freigabe noetig')
& $pruefe 'schritt: drei Zeilen protokolliert' ($r1.Exit -eq 0 -and $r2.Exit -eq 0 -and $r3.Exit -eq 0 -and @([IO.File]::ReadAllLines((Join-Path $w 'K-20261127-1.log')) | Where-Object { $_ }).Count -eq 4) ($r1.Out + $r2.Out + $r3.Out)
$r = & $run @('status')
& $pruefe 'status: aktiv mit Restzeit, Glieder und Protokoll' ($r.Exit -eq 0 -and $r.Out -match 'K-20261127-1 aktiv' -and $r.Out -match 'noch 1[12] h' -and $r.Out -match 'Glieder: LeoSync:Development' -and $r.Out -match 'LeoSync:QA  uebersprungen') $r.Out
$r = & $run @('bericht')
& $pruefe 'bericht: Kopf, je Glied eine Zeile (Zeilenumbruch entfernt), Zusammenfassung' ($r.Exit -eq 0 -and $r.Out -match 'Kettenbericht K-20261127-1: Start LeoSync:PM' -and $r.Out -match 'LeoSync:Development: erledigt - SYNC-1 umgesetzt zweite Zeile' -and $r.Out -match '1 erledigt, 1 uebersprungen, 1 vorgemerkt') $r.Out
$r = & $run @('ende', '-Id', 'K-20261127-2')
& $pruefe 'ende: andere Id Exit 3, nichts geloescht' ($r.Exit -eq 3 -and (Test-Path $marke)) $r.Out
$r = & $run @('ende', '-Id', 'K-20261127-1')
& $pruefe 'ende: Bericht ausgegeben, Markierung und Protokoll geloescht' ($r.Exit -eq 0 -and $r.Out -match 'Kettenbericht' -and $r.Out -match 'beendet' -and -not (Test-Path $marke) -and -not (Test-Path (Join-Path $w 'K-20261127-1.log'))) $r.Out
# Abgelaufene Markierung
[IO.File]::WriteAllText($marke, ('{"Id":"K-20261126-3","Start":"Leo:PK","Glieder":"","Beginn":"2026-11-26 08:00","Ablauf":"' + [DateTime]::UtcNow.AddHours(-1).ToString('o') + '"}'), $Utf8)
$r = & $run @('status')
& $pruefe 'status: abgelaufene Kette erkannt' ($r.Exit -eq 0 -and $r.Out -match 'K-20261126-3 abgelaufen') $r.Out
$r = & $run @('start', '-Id', 'K-20261127-4', '-Start', 'Leo:PK')
& $pruefe 'start ersetzt abgelaufene Kette mit Warnung' ($r.Exit -eq 0 -and $r.Out -match 'WARNUNG: abgelaufene Kette K-20261126-3' -and ([IO.File]::ReadAllText($marke) -match 'K-20261127-4')) $r.Out
$r = & $run @('ende', '-Id', 'K-20261127-4')
& $pruefe 'ende der neuen Kette' ($r.Exit -eq 0 -and -not (Test-Path $marke)) $r.Out
# Markierung mit zu fernem Ablauf (> 12 h) gilt als ungueltig
[IO.File]::WriteAllText($marke, ('{"Id":"K-20261127-5","Start":"Leo:PK","Glieder":"","Beginn":"x","Ablauf":"' + [DateTime]::UtcNow.AddHours(48).ToString('o') + '"}'), $Utf8)
$r = & $run @('status')
& $pruefe 'status: Ablauf ueber 12 h gilt als ungueltig' ($r.Exit -eq 0 -and $r.Out -match 'K-20261127-5 abgelaufen') $r.Out
$r = & $run @('ende', '-Id', 'K-20261127-5')
& $pruefe 'ende raeumt ungueltige Markierung auf' ($r.Exit -eq 0 -and -not (Test-Path $marke)) $r.Out

Write-Output ''
Write-Output ("Ergebnis: {0} bestanden, {1} fehlgeschlagen. Ordner: {2}" -f $script:ok, $script:fehler, $w)
if ($script:fehler -gt 0) { exit 1 }
exit 0
