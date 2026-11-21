<#
Veroeffentlichen.ps1 - kopiert den Arbeitsordner in einen Zielordner (Klon des Veroeffentlichungs-Repos) und schwaerzt dabei NUR IN DER KOPIE
(SYNC-20261117-461, Benutzerfreigabe 2026-11-17). Reines ASCII (PowerShell 5.1), Textdateien werden als UTF-8 ohne BOM gelesen und geschrieben.

Aufruf (immer zuerst ein Trockenlauf):
  powershell -NoProfile -ExecutionPolicy Bypass -File tools\Veroeffentlichen.ps1 -Ziel <Zielordner> -Konto <SMB-Kontoname> -Trockenlauf
  powershell -NoProfile -ExecutionPolicy Bypass -File tools\Veroeffentlichen.ps1 -Ziel <Zielordner> -Konto <SMB-Kontoname>

Parameter:
  -Ziel         Zielordner (Pflicht). Darin wird .git nie angefasst. Der Zielordner darf nicht im Arbeitsordner liegen.
  -Quelle       Arbeitsordner (Standard: Elternordner von tools).
  -Konto        SMB-Kontoname des Inhabers; wird zuerst durch <Konto> ersetzt. Wert nie fest im Skript (das Skript wird selbst veroeffentlicht).
  -Benutzer     Lokaler Windows-Benutzername (Standard: $env:USERNAME); wird in Pfaden und als ganzes Wort durch <Benutzer> ersetzt.
  -Ohne         Zusaetzliche Pfade (relativ, mit /), die nicht kopiert werden, z. B. -Ohne tools/Auftrag-guard.ps1 (wirkt wie ein .gitignore-Eintrag, nur fuer diesen Lauf).
  -Trockenlauf  Zeigt Kopier-, Schwaerzungs- und Loeschliste, schreibt nichts.
  -Bereinigen   Entfernt Dateien im Ziel, die in der kopierten Menge fehlen (nie unter .git). Ohne diesen Schalter werden sie nur aufgelistet.

Ausgeschlossen wird alles, was die .gitignore der Quelle ausschliesst, dazu .git. Schlusspruefung im Ziel: Benutzername, Kontoname,
Schluesseldateien (keystore/, *.jks, *.keystore, keystore.properties, local.properties) und *.apk/*.aab. Bei einem Treffer: Abbruch
mit Liste (Datei, Art, kein Wert) und Exit-Code 1. Exit 2 = falscher Aufruf.
#>
param(
    [Parameter(Mandatory = $true)][string]$Ziel,
    [string]$Quelle = '',
    [string]$Konto = '',
    [string]$Benutzer = $env:USERNAME,
    [string[]]$Ohne = @(),
    [switch]$Trockenlauf,
    [switch]$Bereinigen
)

$ErrorActionPreference = 'Stop'
$utf8 = New-Object System.Text.UTF8Encoding($false)

if ([string]::IsNullOrWhiteSpace($Quelle)) { $Quelle = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path) }
$Ohne = @($Ohne | ForEach-Object { $_ -split ',' } | Where-Object { $_.Trim() -ne '' } | ForEach-Object { $_.Trim() })   # -File reicht "a,b" als einen Text durch
$Quelle = [IO.Path]::GetFullPath($Quelle).TrimEnd('\')
$Ziel = [IO.Path]::GetFullPath($Ziel).TrimEnd('\')
if (-not (Test-Path -LiteralPath $Quelle -PathType Container)) { Write-Host "FEHLER: Quelle fehlt: $Quelle"; exit 2 }
if ($Ziel -ieq $Quelle) { Write-Host 'FEHLER: Der Zielordner darf nicht der Arbeitsordner sein.'; exit 2 }
if ($Quelle.StartsWith($Ziel + '\', [StringComparison]::OrdinalIgnoreCase)) { Write-Host 'FEHLER: Die Quelle liegt im Zielordner.'; exit 2 }
if ([string]::IsNullOrWhiteSpace($Benutzer)) { Write-Host 'FEHLER: Benutzername leer (-Benutzer angeben).'; exit 2 }
if ([string]::IsNullOrWhiteSpace($Konto)) { Write-Host 'WARNUNG: Kein -Konto angegeben: der SMB-Kontoname wird nicht geschwaerzt (und nicht geprueft).' }

# Kurze Wiederholung bei gesperrten Dateien (Virenscanner prueft frisch geschriebene Dateien kurz)
function Invoke-WithRetry {
    param([scriptblock]$Block)
    for ($v = 1; $v -le 6; $v++) {
        # ",": ein leeres Byte-Array (leere Datei) darf nicht zu $null werden
        try { return ,(& $Block) } catch [System.IO.IOException] { if ($v -eq 6) { throw }; Start-Sleep -Milliseconds 1000 }
    }
}

# Liest eine Datei (mit Wiederholung bei Sperre); eine leere Datei liefert ein leeres Byte-Array, nie $null
function Read-FileBytes {
    param([string]$Pfad)
    for ($v = 1; $v -le 6; $v++) {
        try { $r = [IO.File]::ReadAllBytes($Pfad); return ,$r } catch [System.IO.IOException] { if ($v -eq 6) { throw }; Start-Sleep -Milliseconds 1000 }
    }
}

# --- .gitignore der Quelle -> Regeln --------------------------------------------------------------------------------
function ConvertTo-IgnoreRule {
    param([string]$Zeile)
    $p = $Zeile.Trim()
    if ($p.Length -eq 0 -or $p.StartsWith('#')) { return $null }
    if ($p.StartsWith('!')) { Write-Host "WARNUNG: Negationsregel wird nicht unterstuetzt und ignoriert: $p"; return $null }
    $dirOnly = $p.EndsWith('/')
    $p = $p.TrimEnd('/')
    $anchored = $p.StartsWith('/') -or $p.Contains('/')
    $p = $p.TrimStart('/')
    $sb = New-Object System.Text.StringBuilder
    for ($i = 0; $i -lt $p.Length; $i++) {
        $c = $p[$i]
        if ($c -eq '*' -and ($i + 1) -lt $p.Length -and $p[$i + 1] -eq '*') { [void]$sb.Append('.*'); $i++ }
        elseif ($c -eq '*') { [void]$sb.Append('[^/]*') }
        elseif ($c -eq '?') { [void]$sb.Append('[^/]') }
        else { [void]$sb.Append([Text.RegularExpressions.Regex]::Escape([string]$c)) }
    }
    $rx = if ($anchored) { '^' + $sb.ToString() + '$' } else { '(^|/)' + $sb.ToString() + '$' }
    return [pscustomobject]@{ Regex = New-Object Text.RegularExpressions.Regex($rx, 'IgnoreCase'); DirOnly = $dirOnly; Text = $Zeile.Trim() }
}

$regeln = New-Object System.Collections.Generic.List[object]
$ignorePfad = Join-Path $Quelle '.gitignore'
if (Test-Path -LiteralPath $ignorePfad) {
    foreach ($z in [IO.File]::ReadAllLines($ignorePfad, $utf8)) {
        $r = ConvertTo-IgnoreRule -Zeile $z
        if ($null -ne $r) { $regeln.Add($r) }
    }
} else { Write-Host 'WARNUNG: Keine .gitignore in der Quelle: es wird nichts ausser .git ausgeschlossen.' }

function Test-IgnoredPath {
    param([string]$Rel, [bool]$IsDir)
    if ($Rel -ieq '.git') { return $true }
    foreach ($o in $Ohne) { if ($Rel -ieq ($o.Replace('\', '/').Trim('/'))) { return $true } }
    foreach ($r in $regeln) {
        if ($r.DirOnly -and -not $IsDir) { continue }
        if ($r.Regex.IsMatch($Rel)) { return $true }
    }
    return $false
}

# Ein Zielordner im Arbeitsordner (Test in einem vom Virenscanner ausgenommenen Ordner) ist nur erlaubt, wenn er in einem von der
# .gitignore ausgeschlossenen Ordner liegt: dann wird er weder kopiert noch geprueft noch aufgelistet (keine Selbstkopie).
if ($Ziel.StartsWith($Quelle + '\', [StringComparison]::OrdinalIgnoreCase)) {
    $teile = $Ziel.Substring($Quelle.Length + 1).Split('\')
    $ok = $false; $pfad = ''
    foreach ($tl in $teile) { $pfad = if ($pfad) { "$pfad/$tl" } else { $tl }; if (Test-IgnoredPath -Rel $pfad -IsDir $true) { $ok = $true; break } }
    if (-not $ok) { Write-Host 'FEHLER: Ein Zielordner im Arbeitsordner muss in einem von der .gitignore ausgeschlossenen Ordner liegen (z. B. app\build\...).'; exit 2 }
}

# --- Dateimenge der Quelle --------------------------------------------------------------------------------------------
$dateien = New-Object System.Collections.Generic.List[string]   # relative Pfade mit /
$ausgeschlossen = New-Object System.Collections.Generic.List[string]
$stapel = New-Object System.Collections.Generic.Stack[string]
$stapel.Push('')
while ($stapel.Count -gt 0) {
    $relDir = $stapel.Pop()
    $absDir = if ($relDir) { Join-Path $Quelle ($relDir -replace '/', '\') } else { $Quelle }
    foreach ($e in (Get-ChildItem -LiteralPath $absDir -Force)) {
        $rel = if ($relDir) { "$relDir/$($e.Name)" } else { $e.Name }
        $isDir = $e.PSIsContainer
        if (Test-IgnoredPath -Rel $rel -IsDir $isDir) { $ausgeschlossen.Add($rel + $(if ($isDir) { '/' } else { '' })); continue }
        if ($isDir) {
            if (($e.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { $ausgeschlossen.Add($rel + '/ (Verknuepfung)'); continue }
            $stapel.Push($rel)
        } else { $dateien.Add($rel) }
    }
}

# --- Schwaerzen -----------------------------------------------------------------------------------------------------------
$textEndungen = @('.md', '.txt', '.json', '.xml', '.kt', '.kts', '.java', '.ps1', '.psm1', '.py', '.properties', '.gradle', '.html', '.htm', '.css',
    '.js', '.yml', '.yaml', '.bat', '.cmd', '.cs', '.pro', '.cfg', '.toml', '.csv', '.gitignore', '.gitattributes', '.sh', '.ini', '.log', '.tsv', '.svg')
function Test-TextFile {
    param([string]$Name)
    $ext = [IO.Path]::GetExtension($Name).ToLowerInvariant()
    if ($ext -eq '' -and $Name.StartsWith('.')) { return $true }   # .gitignore u. a.
    return ($textEndungen -contains $ext) -or ($Name -ieq 'gradlew') -or ($Name -ieq 'LICENSE')
}

$escBenutzer = [Text.RegularExpressions.Regex]::Escape($Benutzer)
$rxPfad = New-Object Text.RegularExpressions.Regex('(?i)(Users(?:\\\\|\\|/))' + $escBenutzer + '(?![\p{L}\p{N}_])')
$rxWort = New-Object Text.RegularExpressions.Regex('(?i)(?<![\p{L}\p{N}_])' + $escBenutzer + '(?![\p{L}\p{N}_])')
$rxKonto = $null
if (-not [string]::IsNullOrWhiteSpace($Konto)) { $rxKonto = New-Object Text.RegularExpressions.Regex('(?i)' + [Text.RegularExpressions.Regex]::Escape($Konto)) }

function Get-RedactedText {
    param([string]$Text)
    $t = $Text
    if ($null -ne $rxKonto) { $t = $rxKonto.Replace($t, '<Konto>') }
    $t = $rxPfad.Replace($t, '$1<Benutzer>')
    $t = $rxWort.Replace($t, '<Benutzer>')
    return $t
}

$kopiert = 0; $geschwaerzt = 0
$schwaerzListe = New-Object System.Collections.Generic.List[string]
foreach ($rel in $dateien) {
    $src = Join-Path $Quelle ($rel -replace '/', '\')
    $dst = Join-Path $Ziel ($rel -replace '/', '\')
    $neu = $null
    if (Test-TextFile -Name ([IO.Path]::GetFileName($rel))) {
        $bytes = [IO.File]::ReadAllBytes($src)
        $hatBom = ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF)
        $text = $utf8.GetString($bytes, $(if ($hatBom) { 3 } else { 0 }), $bytes.Length - $(if ($hatBom) { 3 } else { 0 }))
        $red = Get-RedactedText -Text $text
        if ($red -cne $text) { $neu = $red; $schwaerzListe.Add($rel) }
    }
    if (-not $Trockenlauf) {
        $dir = Split-Path -Parent $dst
        if (-not (Test-Path -LiteralPath $dir)) { [void](New-Item -ItemType Directory -Path $dir -Force) }
        Invoke-WithRetry { if ($null -ne $neu) { [IO.File]::WriteAllText($dst, $neu, $utf8) } else { Copy-Item -LiteralPath $src -Destination $dst -Force } }
    }
    $kopiert++
    if ($null -ne $neu) { $geschwaerzt++ }
}

# --- Dateien im Ziel, die in der Menge fehlen (nur auflisten, nur mit -Bereinigen entfernen; nie unter .git) ------------------
$fehlend = New-Object System.Collections.Generic.List[string]
if (Test-Path -LiteralPath $Ziel) {
    $menge = New-Object 'System.Collections.Generic.HashSet[string]' ([StringComparer]::OrdinalIgnoreCase)
    foreach ($rel in $dateien) { [void]$menge.Add($rel) }
    $stapel2 = New-Object System.Collections.Generic.Stack[string]
    $stapel2.Push('')
    while ($stapel2.Count -gt 0) {
        $relDir = $stapel2.Pop()
        $absDir = if ($relDir) { Join-Path $Ziel ($relDir -replace '/', '\') } else { $Ziel }
        foreach ($e in (Get-ChildItem -LiteralPath $absDir -Force)) {
            $rel = if ($relDir) { "$relDir/$($e.Name)" } else { $e.Name }
            if ($rel -ieq '.git') { continue }   # nie anfassen
            if ($e.PSIsContainer) { $stapel2.Push($rel) } elseif (-not $menge.Contains($rel)) { $fehlend.Add($rel) }
        }
    }
}
$entfernt = 0
if ($Bereinigen -and -not $Trockenlauf) {
    foreach ($rel in $fehlend) {
        if ($rel -ieq '.git' -or $rel.StartsWith('.git/', [StringComparison]::OrdinalIgnoreCase)) { continue }
        Remove-Item -LiteralPath (Join-Path $Ziel ($rel -replace '/', '\')) -Force
        $entfernt++
    }
}

# --- Schlusspruefung im Ziel (nicht im Trockenlauf: dort gibt es noch keine Kopie; stattdessen Pruefung der Schwaerzung im Speicher) ---
$funde = New-Object System.Collections.Generic.List[string]
$pruefe = if ($Trockenlauf) { $Quelle } else { $Ziel }
$schluesselNamen = @('keystore.properties', 'local.properties')
$stapel3 = New-Object System.Collections.Generic.Stack[string]
$stapel3.Push('')
while ($stapel3.Count -gt 0) {
    $relDir = $stapel3.Pop()
    $absDir = if ($relDir) { Join-Path $pruefe ($relDir -replace '/', '\') } else { $pruefe }
    foreach ($e in (Get-ChildItem -LiteralPath $absDir -Force)) {
        $rel = if ($relDir) { "$relDir/$($e.Name)" } else { $e.Name }
        if ($rel -ieq '.git') { continue }
        if ($Trockenlauf -and (Test-IgnoredPath -Rel $rel -IsDir $e.PSIsContainer)) { continue }   # Quelle: nur die Menge, die kopiert wuerde
        if ($e.PSIsContainer) {
            if ($e.Name -ieq 'keystore') { $funde.Add("$rel/ : Schluesselordner") }
            $stapel3.Push($rel); continue
        }
        $n = $e.Name
        if ($n -like '*.jks' -or $n -like '*.keystore' -or ($schluesselNamen -contains $n.ToLowerInvariant())) { $funde.Add("$rel : Schluesseldatei") }
        if ($n -like '*.apk' -or $n -like '*.aab') { $funde.Add("$rel : Paketdatei") }
        if ($rxWort.IsMatch($n) -or ($null -ne $rxKonto -and $rxKonto.IsMatch($n))) { $funde.Add("$rel : Name enthaelt Benutzer-/Kontoname") }
        $lesbar = $true
        try { [void](Read-FileBytes $e.FullName) } catch { $lesbar = $false; $funde.Add("$rel : nicht lesbar (gesperrt, z. B. durch den Virenscanner)") }
        if (-not $lesbar) { continue }
        if (-not (Test-TextFile -Name $n) -and $e.Length -lt 20MB -and -not $Trockenlauf) {
            # Binaerdateien (z. B. .pyc mit eingebettetem Pfad): Suche nach Benutzer- und Kontoname in den Rohbytes
            $roh = [Text.Encoding]::GetEncoding(28591).GetString((Read-FileBytes $e.FullName))
            if ($roh.IndexOf($Benutzer, [StringComparison]::OrdinalIgnoreCase) -ge 0) { $funde.Add("$rel : Binaerdatei enthaelt Benutzername") }
            elseif ($null -ne $rxKonto -and $roh.IndexOf($Konto, [StringComparison]::OrdinalIgnoreCase) -ge 0) { $funde.Add("$rel : Binaerdatei enthaelt Kontoname") }
        }
        if (Test-TextFile -Name $n) {
            $text = $utf8.GetString((Read-FileBytes $e.FullName))
            if ($Trockenlauf) { $text = Get-RedactedText -Text $text }   # so wuerde die Kopie aussehen
            if ($rxWort.IsMatch($text) -or $rxPfad.IsMatch($text)) { $funde.Add("$rel : Benutzername") }
            if ($null -ne $rxKonto -and $rxKonto.IsMatch($text)) { $funde.Add("$rel : Kontoname") }
        }
    }
}

# --- Bericht -------------------------------------------------------------------------------------------------------------------
Write-Host ''
Write-Host ('Quelle : ' + $Quelle)
Write-Host ('Ziel   : ' + $Ziel + $(if ($Trockenlauf) { '   (TROCKENLAUF, es wird nichts geschrieben)' } else { '' }))
Write-Host ('Dateien zu kopieren : ' + $kopiert)
Write-Host ('davon geschwaerzt   : ' + $geschwaerzt)
Write-Host ('ausgeschlossen (.gitignore, .git) : ' + $ausgeschlossen.Count + ' Eintraege')
Write-Host ('im Ziel ohne Gegenstueck : ' + $fehlend.Count + $(if ($Bereinigen -and -not $Trockenlauf) { " (entfernt: $entfernt)" } elseif ($fehlend.Count -gt 0) { ' (nur Liste; -Bereinigen entfernt sie)' } else { '' }))
if ($Trockenlauf) {
    Write-Host ''; Write-Host 'Geschwaerzt wuerden:'; foreach ($s in $schwaerzListe) { Write-Host ('  ' + $s) }
    Write-Host ''; Write-Host 'Im Ziel ohne Gegenstueck (wuerden mit -Bereinigen entfernt):'; foreach ($s in $fehlend) { Write-Host ('  ' + $s) }
}
if ($funde.Count -gt 0) {
    Write-Host ''
    Write-Host ('ABBRUCH: Schlusspruefung mit ' + $funde.Count + ' Treffer(n) (Datei : Art, ohne Wert):')
    foreach ($f in $funde) { Write-Host ('  ' + $f) }
    exit 1
}
Write-Host ''
Write-Host 'Schlusspruefung: keine Fundstelle.'
exit 0
