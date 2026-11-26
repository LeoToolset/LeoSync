# navigiere.ps1 - blinde App-Navigation ueber das Wegnetz in .claude/ux/navigation.md
#
# Zweck (Tokens sparen): Das Modell liest weder Abschnitte, Koordinaten noch uiautomator-Dumps, sondern erhaelt eine
# Ergebniszeile. Das Skript erkennt das aktuelle Fenster, waehlt den kuerzesten bekannten Weg, prueft jeden Uebergang
# und plant bei einer Abweichung bis zu zweimal neu.
#
# Aufruf:  powershell -NoProfile -ExecutionPolicy Bypass -File tools\navigiere.ps1 -Ziel "<Teil der Abschnittsueberschrift>"
#          ... -Liste                      Fenster mit/ohne Weg und Fehler im Wegnetz (kompakt)
#          ... -Ziel "..." -Trockenlauf    zeigt den Plan und die adb-Schritte, fuehrt nichts aus
#          Optional: -Geraet <Seriennummer>, -Schrift 1.0|1.5|2.0 (sonst vom Geraet), -Datei <navigation.md>,
#          -DumpDatei <a.xml,b.xml,...> (Simulation fuer Tests: Dumps der Reihe nach, adb wird nur angezeigt)
# Exit-Codes: 0 angekommen | 1 Eingabe (Ziel unbekannt/mehrdeutig, kein Weg, Syntax) | 3 nicht angekommen | 6 adb-Fehler
#
# Abschnitt in navigation.md = Fenster. Maschinenlesbare Zeilen (je eine, beliebige Stelle im Abschnitt):
#   Erkennung: <Auswahl> [<Auswahl> ...]   woran das Fenster im Dump erkannt wird (eine genuegt)
#   Von: <Fenster> | Start                 Ausgangsfenster des Wegs (Start = App frisch gestartet)
#   Weg: <Schritt> | <Schritt> | ...       Schritte vom Ausgangsfenster in dieses Fenster
# Rueckweg: implizit "zurueck" zum Von-Fenster. Aeltere Zeilen "Weg: start | ... | pruefe <<X>>" ohne Von gelten als
# Von: Start, Erkennung aus dem letzten pruefe.
# Auswahl (bevorzugt in dieser Reihenfolge): #resource-id (Compose: testTag mit testTagsAsResourceId) | <<Text|Alternative>>
# (Text oder Beschreibung, z. B. DE|EN; auch mit Guillemets oder "...") | Koordinaten nur im Schritt tippe.
# Schritte: tippe <Auswahl> | tippe x,y | tippe 1.0=x,y 1.5=x,y 2.0=x,y | wische | wische lang | wische bis <Auswahl> |
#           zurueck | warte [s] | shell <adb-shell-Befehl> | start | pruefe <Auswahl>
# Reines ASCII (PowerShell 5.1). Schreibt lokal nichts (Dump nur auf dem Geraet unter /sdcard/leo-nav.xml).

param(
    [string]$Ziel,
    [switch]$Liste,
    [switch]$Trockenlauf,
    [string]$Geraet,
    [string]$Schrift,
    [string]$Datei,
    [string]$DumpDatei
)
$ErrorActionPreference = 'Stop'
$Utf8 = New-Object System.Text.UTF8Encoding($false)
try { [Console]::OutputEncoding = $Utf8 } catch { }
$LQ = [char]0xAB; $RQ = [char]0xBB
if (-not $Datei) { $Datei = Join-Path (Split-Path -Parent $PSScriptRoot) '.claude\ux\navigation.md' }
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$script:Dumps = @(); if ($DumpDatei) { $script:Dumps = @($DumpDatei -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ }) }
$script:Sim = ($script:Dumps.Count -gt 0)
$script:DumpNr = 0
$script:Uhr = [Diagnostics.Stopwatch]::StartNew()
$START = '(App-Start)'

function Get-NavNorm([string]$s) {
    if ($null -eq $s) { return '' }
    $r = ($s -replace '\s+', ' ').Trim().ToLowerInvariant()
    $r = $r.Replace([string][char]0xE4, 'ae').Replace([string][char]0xF6, 'oe').Replace([string][char]0xFC, 'ue').Replace([string][char]0xDF, 'ss')
    return $r
}
function Stop-Nav([int]$code, [string]$msg) { $e = New-Object System.Exception $msg; $e.Data['code'] = $code; throw $e }

# ------------------------------------------------------------ Auswahl und Schritte zerlegen
# Schritte an | trennen, aber nicht innerhalb von <<...>>, Guillemets oder "..."
function Split-NavSchritte([string]$weg) {
    $teile = New-Object System.Collections.Generic.List[string]
    $sb = New-Object System.Text.StringBuilder
    $zu = $null
    for ($i = 0; $i -lt $weg.Length; $i++) {
        $c = $weg[$i]
        if ($null -eq $zu) {
            if ($c -eq $LQ) { $zu = [string]$RQ }
            elseif ($c -eq '"') { $zu = '"' }
            elseif ($c -eq '<' -and $i + 1 -lt $weg.Length -and $weg[$i + 1] -eq '<') { $zu = '>>' }
            elseif ($c -eq '|') { [void]$teile.Add($sb.ToString().Trim()); [void]$sb.Clear(); continue }
        }
        elseif ($zu -eq '>>') { if ($c -eq '>' -and $i + 1 -lt $weg.Length -and $weg[$i + 1] -eq '>') { [void]$sb.Append('>>'); $i++; $zu = $null; continue } }
        elseif ([string]$c -eq $zu -and $sb.Length -gt 0) { $zu = $null }
        [void]$sb.Append($c)
    }
    [void]$teile.Add($sb.ToString().Trim())
    return @($teile | Where-Object { $_ })
}
# Alle Auswahlen in einem Text: #id oder Text (Alternativen mit |)
function Get-NavAuswahlen([string]$s) {
    $rx = '#([A-Za-z0-9_.:/-]+)|' + [regex]::Escape([string]$LQ) + '(.+?)' + [regex]::Escape([string]$RQ) + '|<<(.+?)>>|"(.+?)"'
    $liste = @()
    foreach ($m in [regex]::Matches($s, $rx)) {
        if ($m.Groups[1].Success) { $liste += [pscustomobject]@{ Art = 'id'; Werte = @($m.Groups[1].Value); Anzeige = '#' + $m.Groups[1].Value } }
        else {
            $t = $null; foreach ($g in 2..4) { if ($m.Groups[$g].Success) { $t = $m.Groups[$g].Value } }
            $liste += [pscustomobject]@{ Art = 'text'; Werte = @($t -split '\|' | ForEach-Object { $_.Trim() } | Where-Object { $_ }); Anzeige = $t }
        }
    }
    return $liste
}

# ------------------------------------------------------------ navigation.md lesen (Fenster)
if (-not (Test-Path -LiteralPath $Datei)) { Stop-Nav 1 "navigation.md nicht gefunden: $Datei" }
$zeilen = [IO.File]::ReadAllText($Datei, $Utf8) -split "`r?`n"
$fenster = New-Object System.Collections.Generic.List[object]
$startIntent = ''
$cur = $null
$imCode = $false
foreach ($z in $zeilen) {
    if ($z -match '^```') { $imCode = -not $imCode; continue }
    if ($imCode) { continue }
    if ($z -match '^Start-Intent:\s*(\S+)') { $startIntent = $Matches[1].Trim('`') }
    if ($z -match '^## (.+)$') {
        $t = $Matches[1].Trim()
        $cur = $null
        if ($t -notmatch '^(Regeln|Aufbau eines Abschnitts|<)') {
            $cur = [pscustomobject]@{ Titel = $t; Erkennung = @(); Von = ''; Weg = @(); HatWeg = $false; VonF = $null; Tiefe = 999 }
            [void]$fenster.Add($cur)
        }
        continue
    }
    if ($null -eq $cur) { continue }
    if ($z -match '^\s*(?:\d+\.\s*|-\s*)?Erkennung:\s*(.+)$' -and $cur.Erkennung.Count -eq 0) { $cur.Erkennung = @(Get-NavAuswahlen $Matches[1]) }
    elseif ($z -match '^\s*(?:\d+\.\s*|-\s*)?Von:\s*(.+)$' -and -not $cur.Von) { $cur.Von = $Matches[1].Trim() }
    elseif ($z -match '^\s*(?:\d+\.\s*|-\s*)?Weg:\s*(.+)$' -and -not $cur.HatWeg) { $cur.Weg = @(Split-NavSchritte $Matches[1].Trim()); $cur.HatWeg = $true }
}
function Find-NavFenster([string]$name) {
    $n = Get-NavNorm $name
    $t = @($fenster | Where-Object { (Get-NavNorm $_.Titel) -eq $n })
    if ($t.Count -eq 0) { $t = @($fenster | Where-Object { (Get-NavNorm $_.Titel).Contains($n) }) }
    return , $t
}
# Netz aufbauen: aeltere Zeilen umdeuten, Von aufloesen, Tiefe ab App-Start
$script:NetzFehler = New-Object System.Collections.Generic.List[string]
foreach ($f in $fenster) {
    if (-not $f.HatWeg) { continue }
    if (-not $f.Von -and $f.Weg.Count -gt 0 -and $f.Weg[0] -match '^(?i)start$') { $f.Von = 'Start'; $f.Weg = @($f.Weg | Select-Object -Skip 1) }
    if ($f.Erkennung.Count -eq 0) {
        $p = @($f.Weg | Where-Object { $_ -match '^(?i)pruefe\s' } | Select-Object -Last 1)
        if ($p.Count -gt 0) { $f.Erkennung = @(Get-NavAuswahlen $p[0]) }
    }
    if (-not $f.Von) { [void]$script:NetzFehler.Add($f.Titel + ': Von fehlt'); continue }
    if ((Get-NavNorm $f.Von) -match '^(app-)?start$') { $f.VonF = $START }
    else {
        $v = Find-NavFenster $f.Von
        if ($v.Count -eq 1) { $f.VonF = $v[0].Titel } else { [void]$script:NetzFehler.Add($f.Titel + ": Von '" + $f.Von + "' " + $(if ($v.Count -eq 0) { 'unbekannt' } else { 'mehrdeutig' })) }
    }
    if ($f.Erkennung.Count -eq 0) { [void]$script:NetzFehler.Add($f.Titel + ': Erkennung fehlt (Uebergang wird nicht geprueft)') }
}
$tiefe = @{ $START = 0 }
for ($runde = 0; $runde -lt 30; $runde++) {
    $neu = $false
    foreach ($f in $fenster) { if ($f.VonF -and $tiefe.ContainsKey($f.VonF) -and -not $tiefe.ContainsKey($f.Titel)) { $tiefe[$f.Titel] = $tiefe[$f.VonF] + 1; $neu = $true } }
    if (-not $neu) { break }
}
foreach ($f in $fenster) { if ($tiefe.ContainsKey($f.Titel)) { $f.Tiefe = $tiefe[$f.Titel] } }

# ------------------------------------------------------------ adb und Dump
function Invoke-NavAdb([string[]]$a, [switch]$Ausgabe) {
    $voll = @(); if ($Geraet) { $voll += @('-s', $Geraet) }; $voll += $a
    if ($Trockenlauf -or $script:Sim) { Write-Output ('adb ' + ($voll -join ' ')); return }
    if (-not (Test-Path -LiteralPath $adb)) { Stop-Nav 6 "adb nicht gefunden: $adb" }
    $out = & $adb @voll 2>&1
    if ($LASTEXITCODE -ne 0) { Stop-Nav 6 ("adb " + ($a -join ' ') + " fehlgeschlagen: " + ((@($out) -join ' ').Trim())) }
    if ($Ausgabe) { return (@($out) -join "`n") }
}
function Wait-Nav([int]$ms) { if (-not ($Trockenlauf -or $script:Sim)) { Start-Sleep -Milliseconds $ms } }
function Get-NavSchrift {
    if ($Schrift) { return ('{0:0.0}' -f [double]::Parse($Schrift.Replace(',', '.'), [Globalization.CultureInfo]::InvariantCulture)) }
    if ($Trockenlauf -or $script:Sim) { return '1.0' }
    $s = (Invoke-NavAdb @('shell', 'settings', 'get', 'system', 'font_scale') -Ausgabe).Trim()
    if (-not $s -or $s -eq 'null') { $s = '1.0' }
    $script:Schrift = '{0:0.0}' -f [double]::Parse($s, [Globalization.CultureInfo]::InvariantCulture)
    return $script:Schrift
}
# Knoten des aktuellen Bildschirms (Text, Beschreibung, Resource-ID, Mittelpunkt); $null im Trockenlauf ohne Dumps
function Get-NavKnoten {
    $xmlText = ''
    if ($script:Sim) {
        $i = [Math]::Min($script:DumpNr, $script:Dumps.Count - 1); $script:DumpNr++
        $xmlText = [IO.File]::ReadAllText($script:Dumps[$i], $Utf8)
    }
    elseif ($Trockenlauf) { return $null }
    else {
        for ($v = 0; $v -lt 3; $v++) {
            [void](Invoke-NavAdb @('shell', 'uiautomator', 'dump', '/sdcard/leo-nav.xml') -Ausgabe)
            $xmlText = Invoke-NavAdb @('exec-out', 'cat', '/sdcard/leo-nav.xml') -Ausgabe
            if ($xmlText -match '<hierarchy') { break }
            Start-Sleep -Milliseconds 700
        }
        if ($xmlText -notmatch '<hierarchy') { Stop-Nav 6 'uiautomator dump lieferte keine Hierarchie' }
    }
    $i = $xmlText.IndexOf('<?xml'); if ($i -lt 0) { $i = $xmlText.IndexOf('<hierarchy') }
    $x = [xml]$xmlText.Substring($i)
    $liste = @()
    foreach ($n in $x.SelectNodes('//node')) {
        $t = [string]$n.GetAttribute('text'); $d = [string]$n.GetAttribute('content-desc'); $r = [string]$n.GetAttribute('resource-id'); $b = [string]$n.GetAttribute('bounds')
        if ((-not $t -and -not $d -and -not $r) -or $b -notmatch '^\[(\d+),(\d+)\]\[(\d+),(\d+)\]$') { continue }
        $liste += [pscustomobject]@{ Text = $t; Desc = $d; Id = $r; X = [int](([int]$Matches[1] + [int]$Matches[3]) / 2); Y = [int](([int]$Matches[2] + [int]$Matches[4]) / 2) }
    }
    return , $liste
}
function Find-NavAuswahl($knoten, $aw) {
    if ($null -eq $knoten) { return $null }
    if ($aw.Art -eq 'id') {
        $id = $aw.Werte[0]
        foreach ($k in $knoten) { if ($k.Id -and ($k.Id -eq $id -or $k.Id.EndsWith('/' + $id))) { return $k } }
        return $null
    }
    foreach ($w in $aw.Werte) { $tn = Get-NavNorm $w; foreach ($k in $knoten) { if ((Get-NavNorm $k.Text) -eq $tn -or (Get-NavNorm $k.Desc) -eq $tn) { return $k } } }
    foreach ($w in $aw.Werte) { $tn = Get-NavNorm $w; foreach ($k in $knoten) { if ((Get-NavNorm $k.Text).Contains($tn) -or (Get-NavNorm $k.Desc).Contains($tn)) { return $k } } }
    return $null
}
function Get-NavSichtbar($knoten) {
    if ($null -eq $knoten) { return '' }
    $s = @($knoten | ForEach-Object { if ($_.Text) { $_.Text } elseif ($_.Desc) { $_.Desc } else { '#' + $_.Id } } | Where-Object { $_ } | Select-Object -Unique -First 12)
    $r = ($s -join ' | '); if ($r.Length -gt 300) { $r = $r.Substring(0, 300) + ' ...' }
    return $r
}
# Welches bekannte Fenster ist sichtbar? Bei mehreren das tiefste (Dialog vor Seite)
function Get-NavAktuell($knoten) {
    if ($null -eq $knoten) { return $null }
    $best = $null
    foreach ($f in $fenster) {
        if ($f.Erkennung.Count -eq 0) { continue }
        $hit = $false; foreach ($aw in $f.Erkennung) { if ($null -ne (Find-NavAuswahl $knoten $aw)) { $hit = $true; break } }
        if (-not $hit) { continue }
        $ft = $f.Tiefe; if ($ft -ge 999) { $ft = -1 }
        $bt = -2; if ($null -ne $best) { $bt = $best.Tiefe; if ($bt -ge 999) { $bt = -1 } }
        if ($ft -gt $bt) { $best = $f }
    }
    return $best
}

# ------------------------------------------------------------ Planung (kuerzester Weg)
# Kanten: Von -> Fenster (Weg, Kosten 1), Fenster -> Von (zurueck, 1), jedes -> App-Start (start, 3.5)
function Get-NavPlan([string]$quelle, [string]$ziel) {
    $kanten = @()
    foreach ($f in $fenster) {
        if (-not $f.VonF) { continue }
        $kanten += [pscustomobject]@{ Von = $f.VonF; Nach = $f.Titel; Kosten = 1.0; Schritte = $f.Weg; Art = 'weg' }
        if ($f.VonF -ne $START) { $kanten += [pscustomobject]@{ Von = $f.Titel; Nach = $f.VonF; Kosten = 1.0; Schritte = @('zurueck'); Art = 'zurueck' } }
    }
    $dist = @{ $quelle = 0.0 }; $vor = @{}; $fertig = @{}
    for ($runde = 0; $runde -lt 500; $runde++) {
        $u = $null; $du = [double]::MaxValue
        foreach ($k in $dist.Keys) { if (-not $fertig.ContainsKey($k) -and $dist[$k] -lt $du) { $u = $k; $du = $dist[$k] } }
        if ($null -eq $u -or $u -eq $ziel) { break }
        $fertig[$u] = $true
        $aus = @($kanten | Where-Object { $_.Von -eq $u })
        if ($u -ne $START) { $aus += [pscustomobject]@{ Von = $u; Nach = $START; Kosten = 3.5; Schritte = @('start'); Art = 'start' } }
        foreach ($e in $aus) {
            $nd = $du + $e.Kosten
            if (-not $dist.ContainsKey($e.Nach) -or $nd -lt $dist[$e.Nach]) { $dist[$e.Nach] = $nd; $vor[$e.Nach] = $e }
        }
    }
    if (-not $dist.ContainsKey($ziel)) { return $null }
    $pfad = New-Object System.Collections.Generic.List[object]
    $k = $ziel
    while ($k -ne $quelle) { $e = $vor[$k]; $pfad.Insert(0, $e); $k = $e.Von }
    return , $pfad
}

# ------------------------------------------------------------ Schritte ausfuehren
function Invoke-NavSchritt([string]$s) {
    $kw = (($s -split '\s+')[0]).ToLowerInvariant()
    switch -Regex ($kw) {
        '^start$' {
            if (-not $startIntent) { Stop-Nav 1 'Schritt start: im Kopf von navigation.md fehlt "Start-Intent: paket/aktivitaet"' }
            Invoke-NavAdb @('shell', 'am', 'force-stop', ($startIntent -split '/')[0])
            Invoke-NavAdb @('shell', 'am', 'start', '-n', $startIntent)
            Wait-Nav 1500; return
        }
        '^(tippe|pruefe)$' {
            $aw = @(Get-NavAuswahlen $s)
            if ($aw.Count -gt 0) {
                $aw = $aw[0]; $k = $null; $kn = $null
                $versuche = 3; if ($script:Sim) { $versuche = 1 }
                for ($v = 0; $v -lt $versuche -and $null -eq $k; $v++) {
                    if ($v -gt 0) { Wait-Nav 800 }
                    $kn = Get-NavKnoten
                    if ($null -eq $kn) { if ($kw -eq 'tippe') { Write-Output ("(Trockenlauf: tippe " + $aw.Anzeige + ")") }; return }
                    $k = Find-NavAuswahl $kn $aw
                }
                if ($null -eq $k) { $script:LetzteKnoten = $kn; Stop-Nav 30 ("'" + $aw.Anzeige + "' nicht gefunden") }
                if ($kw -eq 'tippe') { Invoke-NavAdb @('shell', 'input', 'tap', [string]$k.X, [string]$k.Y); Wait-Nav 600 }
                return
            }
            if ($kw -eq 'pruefe') { Stop-Nav 1 "Schritt '$s': Syntax pruefe <<Text>> oder pruefe #id" }
            $rest = $s.Substring(5).Trim(); $xy = $null
            if ($rest -match '=') {
                $fs = Get-NavSchrift
                foreach ($teil in ($rest -split '\s+')) { if ($teil -match '^(\d[.,]\d)=(\d+),(\d+)$' -and ($Matches[1].Replace(',', '.')) -eq $fs) { $xy = @($Matches[2], $Matches[3]) } }
                if (-not $xy) { Stop-Nav 1 ("Schritt '" + $s + "': keine Koordinate fuer Schrift $fs (besser #id oder <<Text>>)") }
            }
            elseif ($rest -match '^(\d+),\s*(\d+)$') { $xy = @($Matches[1], $Matches[2]) }
            else { Stop-Nav 1 "Schritt '$s': Syntax tippe #id | tippe <<Text|Alternative>> | tippe x,y | tippe 1.0=x,y 1.5=x,y 2.0=x,y" }
            Invoke-NavAdb @('shell', 'input', 'tap', $xy[0], $xy[1]); Wait-Nav 600; return
        }
        '^wische$' {
            $lang = @('shell', 'input', 'swipe', '30', '2100', '30', '250', '150')
            $aw = @(Get-NavAuswahlen $s)
            if ($aw.Count -gt 0) {
                $vorher = ''
                for ($v = 0; $v -lt 8; $v++) {
                    $kn = Get-NavKnoten
                    if ($null -eq $kn) { Write-Output ("(Trockenlauf: wische bis " + $aw[0].Anzeige + ")"); return }
                    if ($null -ne (Find-NavAuswahl $kn $aw[0])) { return }
                    $jetzt = Get-NavSichtbar $kn
                    if ($jetzt -eq $vorher) { $script:LetzteKnoten = $kn; Stop-Nav 30 ("Seitenende, '" + $aw[0].Anzeige + "' nicht gefunden") }
                    $vorher = $jetzt
                    Invoke-NavAdb $lang; Wait-Nav 1000
                }
                $script:LetzteKnoten = $kn; Stop-Nav 30 ("'" + $aw[0].Anzeige + "' nach 8 Wischern nicht gefunden")
            }
            if ($s -match '(?i)\blang\b') { Invoke-NavAdb $lang } else { Invoke-NavAdb @('shell', 'input', 'swipe', '30', '1900', '30', '600', '300') }
            Wait-Nav 1000; return
        }
        '^zurueck$' { Invoke-NavAdb @('shell', 'input', 'keyevent', '4'); Wait-Nav 600; return }
        '^warte$' {
            $sek = 1.0
            if ($s -match '^\S+\s+(\d+(?:[.,]\d+)?)') { $sek = [double]::Parse($Matches[1].Replace(',', '.'), [Globalization.CultureInfo]::InvariantCulture) }
            if ($sek -gt 10) { $sek = 10 }
            if ($Trockenlauf -or $script:Sim) { Write-Output ("warte $sek s") } else { Start-Sleep -Milliseconds ([int]($sek * 1000)) }
            return
        }
        '^shell$' {
            $rest = $s.Substring(5).Trim()
            if (-not $rest) { Stop-Nav 1 "Schritt 'shell' ohne Befehl" }
            Invoke-NavAdb (@('shell') + @($rest -split '\s+')); Wait-Nav 800; return
        }
        default { Stop-Nav 1 "Schritt unbekannt: '$s' (tippe, wische, zurueck, warte, shell, start, pruefe)" }
    }
}
# Ist das Fenster f sichtbar? Liefert die Knoten des letzten Dumps (oder $null im Trockenlauf)
function Test-NavAnkunft($f) {
    if ($f.Erkennung.Count -eq 0) { return $true }
    $versuche = 3; if ($script:Sim) { $versuche = 1 }
    for ($v = 0; $v -lt $versuche; $v++) {
        if ($v -gt 0) { Wait-Nav 800 }
        $kn = Get-NavKnoten
        $script:LetzteKnoten = $kn
        if ($null -eq $kn) { return $true }
        foreach ($aw in $f.Erkennung) { if ($null -ne (Find-NavAuswahl $kn $aw)) { return $true } }
    }
    return $false
}

# ------------------------------------------------------------ Hauptablauf
function Invoke-NavHaupt {
    if ($Liste) {
        $mit = @($fenster | Where-Object { $_.HatWeg }); $ohne = @($fenster | Where-Object { -not $_.HatWeg })
        Write-Output ("Mit Weg ({0}): {1}" -f $mit.Count, (($mit | ForEach-Object { $_.Titel }) -join ' | '))
        Write-Output ("Ohne Weg ({0}): {1}" -f $ohne.Count, (($ohne | ForEach-Object { $_.Titel }) -join ' | '))
        if ($script:NetzFehler.Count -gt 0) { Write-Output ("Fehler im Wegnetz ({0}): {1}" -f $script:NetzFehler.Count, ($script:NetzFehler -join ' | ')) }
        return
    }
    if (-not $Ziel) { Stop-Nav 1 '-Ziel fehlt (oder -Liste)' }
    $t = Find-NavFenster $Ziel
    if ($t.Count -eq 0) { Stop-Nav 1 "Kein Abschnitt passt zu '$Ziel' (Uebersicht: -Liste)" }
    if ($t.Count -gt 1) { Stop-Nav 1 ("Mehrdeutig, genauer angeben: " + (($t | ForEach-Object { $_.Titel }) -join ' | ')) }
    $zf = $t[0]
    if (-not $zf.HatWeg) { Stop-Nav 1 ("Abschnitt '" + $zf.Titel + "' hat keine Weg-Zeile: von Hand nach navigation.md navigieren und danach Erkennung/Von/Weg ergaenzen (Regel 10).") }
    if (-not $zf.VonF) { Stop-Nav 1 ("Wegnetz unvollstaendig fuer '" + $zf.Titel + "': " + (($script:NetzFehler | Where-Object { $_.StartsWith($zf.Titel) }) -join '; ')) }

    $kn = Get-NavKnoten
    $akt = Get-NavAktuell $kn
    if ($null -ne $akt -and $akt.Titel -eq $zf.Titel) { Write-Output ("angekommen: " + $zf.Titel + " (war bereits dort, " + [Math]::Round($script:Uhr.Elapsed.TotalSeconds, 1) + " s)"); return }
    $route = New-Object System.Collections.Generic.List[string]
    $neu = 0; $uebergaenge = 0
    while ($true) {
        $quelle = '?'; if ($null -ne $akt) { $quelle = $akt.Titel }
        if ($quelle -eq '?') { $plan = Get-NavPlan $START $zf.Titel; if ($null -ne $plan) { $plan.Insert(0, [pscustomobject]@{ Von = '?'; Nach = $START; Kosten = 3.5; Schritte = @('start'); Art = 'start' }) } }
        else { $plan = Get-NavPlan $quelle $zf.Titel }
        if ($null -eq $plan) { Stop-Nav 3 ("NICHT angekommen: kein bekannter Weg von '" + $quelle + "' nach '" + $zf.Titel + "'") }
        if ($route.Count -eq 0) { [void]$route.Add($quelle) }
        if ($Trockenlauf -and -not $script:Sim) { Write-Output ('Plan: ' + (($plan | ForEach-Object { $_.Von + ' > ' + $_.Nach }) -join ', ')) }
        $abweichung = $null
        foreach ($e in $plan) {
            try { foreach ($s in $e.Schritte) { Invoke-NavSchritt $s } }
            catch {
                if ($null -ne $_.Exception.Data['code'] -and [int]$_.Exception.Data['code'] -eq 30) { $abweichung = "Uebergang '" + $e.Von + " > " + $e.Nach + "': " + $_.Exception.Message; break }
                throw
            }
            $uebergaenge++
            [void]$route.Add($e.Nach)
            if ($e.Nach -eq $START) { continue }
            $nf = $fenster | Where-Object { $_.Titel -eq $e.Nach } | Select-Object -First 1
            if (-not (Test-NavAnkunft $nf)) { $abweichung = "nach '" + $e.Von + " > " + $e.Nach + "' nicht erkannt"; break }
        }
        if ($null -eq $abweichung) { break }
        $akt = Get-NavAktuell $script:LetzteKnoten
        $wo = 'unbekanntem Fenster'; if ($null -ne $akt) { $wo = "'" + $akt.Titel + "'" }
        if ($neu -ge 2) { Stop-Nav 3 ("NICHT angekommen: " + $abweichung + "; steht auf " + $wo + "; sichtbar: " + (Get-NavSichtbar $script:LetzteKnoten)) }
        $neu++
        [void]$route.Add('[neu ab ' + $wo + ']')
    }
    $sek = [Math]::Round($script:Uhr.Elapsed.TotalSeconds, 1)
    $txt = ' (Weg: ' + ($route -join ' > ') + '; ' + $uebergaenge + ' Uebergaenge'
    if ($neu -gt 0) { $txt += ', ' + $neu + ' Neuplanung' }
    if ($Trockenlauf -and -not $script:Sim) { Write-Output ('Trockenlauf ok: ' + $zf.Titel + $txt + ', ungeprueft)'); return }
    if ($zf.Erkennung.Count -eq 0) { Write-Output ('ausgefuehrt ohne Pruefung: ' + $zf.Titel + $txt + '; Erkennung ergaenzen)'); return }
    Write-Output ('angekommen: ' + $zf.Titel + $txt + ', ' + $sek + ' s)')
}

$code = 0
try { Invoke-NavHaupt; $code = 0 }
catch {
    $c = $null; try { $c = $_.Exception.Data['code'] } catch { }
    if ($null -ne $c) { $code = [int]$c } else { $code = 6 }
    if ($code -eq 30) { $code = 3 }
    Write-Output ($_.Exception.Message)
}
exit $code
