# Kette.ps1 - Kettenmodus fuer Kettenlaeufe (Benutzerentscheid 2026-11-27, Leo DEC-034; Regeln: Leo\kettenlauf.md)
# Gemeinsames Werkzeug aller Leo-Produkte (Hauptfassung _vorlage\tools, gepflegt von Leo:WZ).
#
# Aufruf (jede Zeile: powershell -NoProfile -ExecutionPolicy Bypass -File tools\Kette.ps1 ...):
#   start  -Id K-<yyyyMMdd>-<n> -Start <Projekt:Rolle> [-Glieder "<Projekt:Rolle>,..."]
#          setzt die zentrale Markierung (Leo\tmp\kette\aktiv.json, gilt 12 h); die Waechter aller Produkte lehnen
#          dann Shell-Befehle ohne Zeitlimit, Rueckfragen und sonstige Nachfragen ab (kettenlauf.md 4)
#   schritt -Id <K-...> -Glied <Projekt:Rolle> -Status erledigt|uebersprungen|vorgemerkt -Text "..."
#          eine Zeile ins Kettenprotokoll (Leo\tmp\kette\<Id>.log)
#   status   aktive Kette (Startrolle, Restzeit, Glieder) und Protokoll kompakt
#   bericht [-Id <K-...>]   Protokoll als Text fuer den Schlussbericht (Kettenbericht)
#   ende   -Id <K-...>      gibt den Bericht aus und loescht Markierung und Protokoll (beendet den Kettenmodus)
#   -Help    diese Hilfe
# Exit-Codes: 0 ok | 1 Eingabe (Syntax, Id, Status) | 3 Zustand (keine bzw. andere Kette aktiv, abgelaufen)
# Ort: Leo-Ordner = erster Ordner ab dem Projekt aufwaerts mit projekte.json; fuer Selbsttests $env:LEO_KETTE_DIR.
# Nach Ablauf (12 h) gilt die Markierung als ungueltig (Waechter wieder normal); ende raeumt sie trotzdem auf.
# Reines ASCII (PowerShell 5.1).
[CmdletBinding(PositionalBinding = $false)]
param(
    [Parameter(Position = 0)][string]$Befehl = '',
    [string]$Id = '',
    [string]$Start = '',
    [string]$Glieder = '',
    [string]$Glied = '',
    [string]$Status = '',
    [string]$Text = '',
    [switch]$Help
)
$ErrorActionPreference = 'Stop'
$Utf8 = New-Object System.Text.UTF8Encoding($false)
$Stunden = 12

if ($Help -or -not $Befehl) {
    foreach ($z in [IO.File]::ReadAllLines($PSCommandPath)) { if ($z -notmatch '^#') { break }; $z -replace '^# ?', '' }
    if (-not $Help -and -not $Befehl) { exit 1 }
    exit 0
}
function Stop-Kette([int]$code, [string]$msg) { [Console]::Error.WriteLine($msg); exit $code }

# Ordner der Markierung bestimmen
$kDir = $env:LEO_KETTE_DIR
if (-not $kDir) {
    $p = Split-Path -Parent $PSScriptRoot; $leo = $null
    for ($i = 0; $i -lt 3 -and $p; $i++) {
        if (Test-Path -LiteralPath (Join-Path $p 'projekte.json')) { $leo = $p; break }
        $p = Split-Path -Parent $p
    }
    if (-not $leo) { Stop-Kette 1 'Leo-Ordner (mit projekte.json) nicht gefunden' }
    $kDir = Join-Path $leo 'tmp\kette'
}
$marke = Join-Path $kDir 'aktiv.json'

function Read-KetteMarke {
    if (-not (Test-Path -LiteralPath $marke)) { return $null }
    try { $k = [IO.File]::ReadAllText($marke, $Utf8) | ConvertFrom-Json } catch { return $null }
    $ab = $k.Ablauf
    if ($ab -isnot [datetime]) { $ab = [DateTime]::Parse([string]$ab, [Globalization.CultureInfo]::InvariantCulture, [Globalization.DateTimeStyles]::RoundtripKind) }
    $ab = $ab.ToUniversalTime()
    $gueltig = ($ab -gt [DateTime]::UtcNow -and $ab -le [DateTime]::UtcNow.AddHours($Stunden + 0.1))
    return [pscustomobject]@{ Id = [string]$k.Id; Start = [string]$k.Start; Glieder = [string]$k.Glieder; Beginn = [string]$k.Beginn; Ablauf = $ab; Gueltig = $gueltig }
}
function Get-KetteLog([string]$kid) { return (Join-Path $kDir ($kid + '.log')) }
function Get-KetteZeilen([string]$kid) {
    $f = Get-KetteLog $kid
    if (-not (Test-Path -LiteralPath $f)) { return @() }
    return @([IO.File]::ReadAllLines($f, $Utf8) | Where-Object { $_ } | ForEach-Object {
            $t = $_ -split "`t", 4
            [pscustomobject]@{ Zeit = $t[0]; Glied = $t[1]; Status = $t[2]; Text = $(if ($t.Count -gt 3) { $t[3] } else { '' }) }
        })
}
function Add-KetteZeile([string]$kid, [string]$g, [string]$s, [string]$t) {
    $t = ($t -replace '[\t\r\n]+', ' ').Trim()
    [IO.File]::AppendAllText((Get-KetteLog $kid), ((Get-Date -Format 'yyyy-MM-dd HH:mm') + "`t" + $g + "`t" + $s + "`t" + $t + "`r`n"), $Utf8)
}
function Write-KetteBericht($k) {
    $z = @(Get-KetteZeilen $k.Id)
    $kopf = 'Kettenbericht ' + $k.Id + ': Start ' + $k.Start + ', Beginn ' + $k.Beginn
    if ($k.Glieder) { $kopf += ', Glieder ' + $k.Glieder }
    if (-not $k.Gueltig) { $kopf += ' (Markierung abgelaufen)' }
    $kopf
    foreach ($e in $z) { if ($e.Status -ne 'start') { '- ' + $e.Zeit + ' ' + $e.Glied + ': ' + $e.Status + $(if ($e.Text) { ' - ' + $e.Text } else { '' }) } }
    $n = @{}; foreach ($s in 'erledigt', 'uebersprungen', 'vorgemerkt') { $n[$s] = @($z | Where-Object { $_.Status -eq $s }).Count }
    ('Zusammenfassung: {0} erledigt, {1} uebersprungen, {2} vorgemerkt' -f $n['erledigt'], $n['uebersprungen'], $n['vorgemerkt'])
}
function Test-KetteId([string]$kid) { if ($kid -notmatch '^K-\d{8}-\d+$') { Stop-Kette 1 "-Id '$kid' ungueltig (Muster K-<yyyyMMdd>-<n>, z. B. K-20261127-1)" } }
function Test-KetteRolle([string]$r, [string]$name) { if ($r -notmatch '^[A-Za-z][\w-]*:[A-Za-z][\w&-]*$') { Stop-Kette 1 "$name '$r' ungueltig (Projekt:Rolle, z. B. LeoSync:PM)" } }

switch ($Befehl.ToLowerInvariant()) {
    'start' {
        Test-KetteId $Id; Test-KetteRolle $Start '-Start'
        foreach ($g in @($Glieder -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ })) { Test-KetteRolle $g '-Glieder' }
        $alt = Read-KetteMarke
        if ($alt -and $alt.Gueltig) { Stop-Kette 3 ("Kette " + $alt.Id + " ist aktiv (Start " + $alt.Start + "): erst 'ende -Id " + $alt.Id + "'") }
        if ($alt) { Write-Output ('WARNUNG: abgelaufene Kette ' + $alt.Id + ' ersetzt; ihr Protokoll bleibt, aufraeumen mit: ende -Id ' + $alt.Id) }
        [void](New-Item -ItemType Directory -Force -Path $kDir)
        $jetzt = Get-Date
        $o = [ordered]@{ Id = $Id; Start = $Start; Glieder = (($Glieder -split ',' | ForEach-Object { $_.Trim() } | Where-Object { $_ }) -join ','); Beginn = $jetzt.ToString('yyyy-MM-dd HH:mm'); Ablauf = $jetzt.ToUniversalTime().AddHours($Stunden).ToString('o') }
        [IO.File]::WriteAllText($marke, (ConvertTo-Json $o -Compress), $Utf8)
        Add-KetteZeile $Id $Start 'start' ('Kettenmodus gestartet, gilt ' + $Stunden + ' h')
        Write-Output ('Kette ' + $Id + ' gestartet (Start ' + $Start + ', gilt bis ' + $jetzt.AddHours($Stunden).ToString('yyyy-MM-dd HH:mm') + '). Waechter im Kettenmodus.')
    }
    'schritt' {
        Test-KetteId $Id; Test-KetteRolle $Glied '-Glied'
        if (@('erledigt', 'uebersprungen', 'vorgemerkt') -notcontains $Status.ToLowerInvariant()) { Stop-Kette 1 "-Status '$Status' ungueltig (erledigt, uebersprungen, vorgemerkt)" }
        if (-not $Text.Trim()) { Stop-Kette 1 '-Text fehlt (kurz: was erledigt, warum uebersprungen bzw. was vorgemerkt)' }
        $k = Read-KetteMarke
        if (-not $k -or $k.Id -ne $Id) { Stop-Kette 3 ("Kette $Id ist nicht aktiv" + $(if ($k) { ' (aktiv: ' + $k.Id + ')' } else { '' })) }
        Add-KetteZeile $Id $Glied $Status.ToLowerInvariant() $Text
        $hinweis = ''; if (-not $k.Gueltig) { $hinweis = ' (WARNUNG: Markierung abgelaufen, Waechter nicht mehr im Kettenmodus)' }
        Write-Output ('Protokoll ' + $Id + ': ' + $Glied + ' ' + $Status.ToLowerInvariant() + $hinweis)
    }
    'status' {
        $k = Read-KetteMarke
        if (-not $k) { Write-Output 'Keine aktive Kette'; exit 0 }
        $rest = $k.Ablauf - [DateTime]::UtcNow
        if ($k.Gueltig) { Write-Output ('Kette ' + $k.Id + ' aktiv: Start ' + $k.Start + ', Beginn ' + $k.Beginn + ', noch ' + [Math]::Floor($rest.TotalHours) + ' h ' + $rest.Minutes + ' min') }
        else { Write-Output ('Kette ' + $k.Id + ' abgelaufen (Waechter normal): aufraeumen mit ende -Id ' + $k.Id) }
        if ($k.Glieder) { Write-Output ('Glieder: ' + $k.Glieder) }
        foreach ($e in @(Get-KetteZeilen $k.Id | Where-Object { $_.Status -ne 'start' })) {
            $t = $e.Text; if ($t.Length -gt 100) { $t = $t.Substring(0, 100) + ' ...' }
            Write-Output ('  ' + $e.Zeit + '  ' + $e.Glied + '  ' + $e.Status + '  ' + $t)
        }
    }
    'bericht' {
        $k = Read-KetteMarke
        if (-not $k) { Stop-Kette 3 'Keine Kette vorhanden' }
        if ($Id -and $k.Id -ne $Id) { Stop-Kette 3 ("Kette $Id ist nicht aktiv (aktiv: " + $k.Id + ')') }
        Write-KetteBericht $k
    }
    'ende' {
        Test-KetteId $Id
        $k = Read-KetteMarke
        if (-not $k -or $k.Id -ne $Id) { Stop-Kette 3 ("Kette $Id ist nicht aktiv" + $(if ($k) { ' (aktiv: ' + $k.Id + ')' } else { '' })) }
        Write-KetteBericht $k
        Remove-Item -LiteralPath $marke -Force
        $log = Get-KetteLog $Id; if (Test-Path -LiteralPath $log) { Remove-Item -LiteralPath $log -Force }
        Write-Output ('Kette ' + $Id + ' beendet: Markierung und Protokoll geloescht, Waechter wieder normal.')
    }
    default { Stop-Kette 1 "Befehl '$Befehl' unbekannt (start, schritt, status, bericht, ende; -Help)" }
}
exit 0
