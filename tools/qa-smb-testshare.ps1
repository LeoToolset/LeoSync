# QA: lokale SMB-Testfreigabe fuer den Emulator (nur Testdaten). Gemeinsames Werkzeug der Leo-Produkte
# (Hauptfassung _vorlage\module\smb-testshare\tools, gepflegt von Leo:WZ); Produktname, Port, Freigaben im Produktblock.
#   tools\qa-smb-testshare.ps1            -> Start (Einrichtung beim ersten Mal)
#   tools\qa-smb-testshare.ps1 -Stop      -> Server beenden, adb reverse entfernen
#   tools\qa-smb-testshare.ps1 -Status    -> laeuft der Server, ist adb reverse aktiv
#   tools\qa-smb-testshare.ps1 -Help      -> diese Hilfe (startet nichts); unbekannte Parameter brechen ab
#   -OhneAdb                              -> nur Server (kein adb: Start, Status und Stop ohne Geraet; fuer Selbsttests)
#   -Serial <geraet>                      -> adb-Geraet; -Status/-Stop ohne -Serial gelten fuer alle bereiten Geraete
#                                            (-Stop entfernt nur die Weiterleitung auf den Port dieses Servers)
#   -Port <n>                             -> Port auf dem PC (Standard aus dem Produktblock, je Produkt eigener Port)
#   -ThrottleKBps <n>                     -> Datenrate auf n KB/s bremsen (Datei waehrend des Laufs aendern, Abbruch von Hand)
#   -DropAfterBytes <n> [-DropCount <k>]  -> Verbindung nach n Datenbytes hart trennen (die ersten k Verbindungen, Standard 1)
#   -VolumeSerial <n|0xHEX>               -> Datentraeger-Seriennummer (Standard 0xABCDEFAA); zwei Starts mit verschiedenem Wert loesen
#                                            "Anderes Laufwerk erkannt" aus (nicht zu verwechseln mit -Serial = adb-Geraet)
#   -Signing auto|required|off            -> Signierung: Standard auto (moeglich), required (Server verlangt), off (nie)
#   -User2 <name> -Password2 <pw>         -> zweiter Benutzer;  -LockoutAfter <n> -> Konto nach n Fehlanmeldungen sperren
#   -DenyPath <muster>[,<muster>]         -> Oeffnen passender Pfade = Zugriff verweigert (z. B. 'Gesperrt,Gesperrt/*');
#                                            Komma trennt Muster, auch bei Aufruf ueber -File (ein Wert 'a,b')
#   -DiskFullAfterBytes <n>               -> nach n geschriebenen Bytes "Datentraeger voll"
#   -LatencyMs <n>                        -> jede Anfrage verzoegern;  -DropAfterSeconds <s> -> Verbindung s Sekunden nach der ersten Anfrage trennen
#   -ReadOnlyShare                        -> zusaetzliche Freigabe nur lesen (Name und Ordner im Produktblock, z. B. QARO)
#   -SecondShare                          -> zusaetzliche zweite Freigabe (z. B. QA2)
#   -Dir <ordner>                         -> anderer Freigabeordner;  -Address <ip> -> Bindeadresse (Standard nur localhost)
#   -Reset                                -> Freigabeordner leeren (nur unter dem Build-Ordner, nur bei gestopptem Server), dann neu starten
#   -SetTime <relpfad> -Time "<datum>"    -> Aenderungszeit einer Datei im Freigabeordner setzen (Server muss nicht stehen)
#   -Status zeigt die beim Start gesetzte Konfiguration (ohne Passwoerter) und das verwendete venv
#   (Throttle/Drop/VolumeSerial und alle Server-Optionen gelten nur beim Start; laufenden Server vorher mit -Stop beenden)
# Ablauf: Python-venv mit impacket (einmalig, PyPI; gemeinsam fuer alle Produkte unter %LOCALAPPDATA%\LeoTestShare,
# ein bestehendes produkteigenes venv %LOCALAPPDATA%\<Produkt>TestShare wird weiterverwendet) -> Freigabeordner
# <Build-Ordner>\qa-smb-share -> Python-SMB-Server auf 127.0.0.1:<Port> -> "adb reverse tcp:445 tcp:<Port>". Im Emulator
# erreicht die App den Server dann als \\127.0.0.1\<Freigabe> (oder \\localhost\<Freigabe>: anderer Hostname, gleicher
# Server, geeignet zum Testen des Hostwechsels). Windows belegt Port 445 selbst, deshalb eigener Port + reverse.
# Zugang im Profil: Benutzer qa, Passwort qa-test-1 (bewusst oeffentliches Testpasswort, nur Testdaten).
# Hinweis: Datei ist ASCII (PowerShell 5.1 liest UTF-8 ohne BOM sonst falsch).
[CmdletBinding(PositionalBinding = $false)]
param(
    [switch]$Help,
    [switch]$Stop,
    [switch]$Status,
    [switch]$OhneAdb,
    [string]$Share = '',
    [string]$User = 'qa',
    [string]$Password = 'qa-test-1',
    [int]$Port = 0,
    [string]$Guid = '',
    [string]$Serial = '',
    [string]$VolumeSerial = '',
    [int]$ThrottleKBps = 0,
    [int]$DropAfterBytes = 0,
    [int]$DropCount = 1,
    [string]$Dir = '',
    [string]$Address = '',
    [switch]$Reset,
    [ValidateSet('', 'auto', 'required', 'off')][string]$Signing = '',
    [string]$User2 = '',
    [string]$Password2 = '',
    [int]$LockoutAfter = 0,
    [string[]]$DenyPath = @(),
    [int]$DiskFullAfterBytes = 0,
    [int]$LatencyMs = 0,
    [double]$DropAfterSeconds = 0,
    [switch]$ReadOnlyShare,
    [switch]$SecondShare,
    [string]$SetTime = '',
    [string]$Time = ''
)
# ================================================================ PRODUKTBLOCK (produktspezifisch anpassen)
$Produkt = 'LeoSync'            # Texte, Freigabe-Kommentar "<Produkt>-Test", Hallo-Dateien, altes venv <Produkt>TestShare
$StandardPort = 4445            # Port auf dem PC, je Produkt eigener (LeoSync 4445); 0 = nicht gesetzt (Start nur mit -Port)
$FreigabeName = 'QA'            # Hauptfreigabe
$FreigabeNurLesen = 'QARO'      # -ReadOnlyShare
$FreigabeZwei = 'QA2'           # -SecondShare
$BuildOrdner = '.build'         # unter dem Projekt: Freigabeordner, PID, Konfiguration, Protokoll
# ================================================================ Ende Produktblock
$ErrorActionPreference = 'Stop'
if ($Help) {
    foreach ($z in [IO.File]::ReadAllLines($PSCommandPath)) { if ($z -notmatch '^#') { break }; $z -replace '^# ?', '' }
    return
}
if (-not $Share) { $Share = $FreigabeName }
# -DenyPath: Ueber -File kommt 'a,b' als EIN Wert an (der Server sperrte dann nichts, LEO-20261127-016): an Kommas teilen
$DenyPath = @($DenyPath | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ })
if ($Port -le 0) { $Port = $StandardPort }
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root $BuildOrdner
# Gemeinsames venv; Uebergang: ein bestehendes produkteigenes venv weiterverwenden (venvs lassen sich nicht
# verschieben; nichts wird geloescht)
$work = Join-Path $env:LOCALAPPDATA 'LeoTestShare'
$venv = Join-Path $work 'venv'
$py = Join-Path $venv 'Scripts\python.exe'
$altPy = Join-Path $env:LOCALAPPDATA ($Produkt + 'TestShare\venv\Scripts\python.exe')
if (-not (Test-Path $py) -and (Test-Path $altPy)) { $py = $altPy }
$shareDir = Join-Path $build 'qa-smb-share'
if ($Dir) { $shareDir = $Dir }
$roDir = Join-Path $build 'qa-smb-share-ro'
$share2Dir = Join-Path $build 'qa-smb-share2'
$cfgFile = Join-Path $build 'qa-smb-testshare.config'
$pidFile = Join-Path $build 'qa-smb-testshare.pid'
$log = Join-Path $build 'qa-smb-testshare.log'
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if (-not (Test-Path $adb)) { $adb = 'adb' }
$adbArgs = @(); if ($Serial) { $adbArgs = @('-s', $Serial) }

# adb-Dienst vor dem ersten adb-Aufruf starten: Startet ihn erst ein Aufruf mit Ausgabe, erbt der Dienst die
# Ausgabekanaele des Aufrufers und dieser kehrt nicht zurueck (SYNC-20261126-602). Ohne Umleitung startet PowerShell
# ueber die Shell, dabei wird nichts vererbt. Nie Start-Process -Wait (wartet auch auf den Dienst).
function Start-AdbDaemon {
    try {
        $starter = Start-Process -FilePath $adb -ArgumentList 'start-server' -WindowStyle Hidden -PassThru
        if (-not $starter.WaitForExit(30000)) { Write-Warning 'adb start-server war nach 30 s nicht beendet' }
    } catch {
        Write-Warning "adb start-server nicht ausfuehrbar: $($_.Exception.Message)"
    }
}
# adb mit unterdrueckter Fehlerausgabe. PowerShell 5.1 macht bei 'Stop' aus umgeleitetem stderr eines Programms einen
# Abbruch (z. B. "no devices"), deshalb hier lokal 'Continue'; der Erfolg steht in $LASTEXITCODE.
function Invoke-AdbQuiet {
    param([string[]]$AdbParams)
    $ErrorActionPreference = 'Continue'
    & $adb @adbArgs @AdbParams 2>$null
}
# Ist das Geraet bereit? Fragt hoechstens $Seconds Sekunden nach (nie 'adb wait-for-device': das hat kein Zeitlimit).
function Wait-AdbDevice {
    param([int]$Seconds)
    for ($i = 0; $i -le $Seconds; $i++) {
        if ((Invoke-AdbQuiet 'get-state') -eq 'device') { return $true }
        if ($i -lt $Seconds) { Start-Sleep -Seconds 1 }
    }
    return $false
}

# Geraete fuer -Status/-Stop: mit -Serial nur dieses, sonst alle bereiten (bei zwei Emulatoren scheitert adb ohne -s)
function Get-AdbSerials {
    if ($Serial) { return $Serial }
    $ErrorActionPreference = 'Continue'
    & $adb devices 2>$null | ForEach-Object { if ($_ -match '^(\S+)\s+device$') { $Matches[1] } }
}

function Get-ServerProc {
    if (Test-Path $pidFile) {
        $id = [int](Get-Content $pidFile -Raw)
        return Get-Process -Id $id -ErrorAction SilentlyContinue
    }
    return $null
}

if ($Status) {
    $p = Get-ServerProc
    if ($p) { "Server laeuft (PID $($p.Id))" } else { 'Server laeuft nicht' }
    # Aktive Konfiguration (beim Start geschrieben): damit sichtbar ist, mit welchen Parametern der Server laeuft
    if ($p -and (Test-Path $cfgFile)) { Get-Content -Encoding UTF8 $cfgFile } elseif ($p) { "Freigabe $shareDir" }
    if (Test-Path $py) { "venv: $py" } else { "venv: fehlt (wird beim ersten Start unter $work angelegt)" }
    if ($OhneAdb) { return }
    Start-AdbDaemon
    $serials = @(Get-AdbSerials)
    if ($serials.Count -eq 0) { 'Kein Geraet bereit' }
    foreach ($id in $serials) {
        $adbArgs = @('-s', $id)
        $lines = @(Invoke-AdbQuiet 'reverse', '--list' | Where-Object { $_ })
        if ($lines.Count -eq 0) { "${id}: kein adb reverse" } else { foreach ($line in $lines) { "${id}: $line" } }
    }
    return
}

if ($SetTime) {
    # Aenderungszeit einer Datei im Freigabeordner setzen (Konflikt-Tests, SYNC-20261122-554); der Server muss dafuer nicht stehen
    if (-not $Time) { throw '-SetTime braucht -Time (z. B. "2026-11-22 10:00")' }
    $full = [IO.Path]::GetFullPath((Join-Path $shareDir $SetTime))
    $base = [IO.Path]::GetFullPath($shareDir).TrimEnd('\') + '\'
    if (-not $full.StartsWith($base, [StringComparison]::OrdinalIgnoreCase)) { throw "Pfad ausserhalb der Freigabe: $full" }
    if (-not (Test-Path -LiteralPath $full)) { throw "Datei nicht gefunden: $full" }
    (Get-Item -LiteralPath $full).LastWriteTime = [datetime]$Time
    "Aenderungszeit von $SetTime auf $([datetime]$Time) gesetzt"
    return
}

if ($Stop) {
    $p = Get-ServerProc
    # Port des laufenden Servers aus der Konfiguration: nur dessen Weiterleitung entfernen, nicht die eines anderen Testservers
    $stopPort = $Port
    if (Test-Path $cfgFile) {
        $first = @(Get-Content -Encoding UTF8 $cfgFile)[0]
        if ($first -match ', Port (\d+)\s*$') { $stopPort = [int]$Matches[1] }
    }
    if ($p) { Stop-Process -Id $p.Id -Force; 'Server beendet' } else { 'Server lief nicht' }
    Remove-Item $pidFile, $cfgFile -ErrorAction SilentlyContinue
    if ($OhneAdb) { return }
    Start-AdbDaemon
    foreach ($id in @(Get-AdbSerials)) {
        $adbArgs = @('-s', $id)
        if (@(Invoke-AdbQuiet 'reverse', '--list') -match "tcp:445 tcp:$stopPort\s*$") {
            Invoke-AdbQuiet 'reverse', '--remove', 'tcp:445' | Out-Null
            if ($LASTEXITCODE -eq 0) { "${id}: adb reverse entfernt" } else { Write-Warning "${id}: adb reverse nicht entfernt" }
        }
    }
    return
}

if ($Port -le 0) { throw 'Kein Port: im Produktblock $StandardPort setzen (je Produkt eigener Port) oder -Port angeben' }

# 1) venv + impacket (einmalig)
if (-not (Test-Path $py)) {
    Write-Host "Erstelle venv und installiere impacket (einmalig, PyPI) unter $work ..."
    New-Item -ItemType Directory -Force $work | Out-Null
    python -m venv $venv
    & $py -m pip install --quiet impacket
}

# 1b) -Reset: Freigabeordner leeren (nur unter dem Build-Ordner, nur bei gestopptem Server); danach neu mit Testdatei starten
if ($Reset) {
    if (Get-ServerProc) { throw 'Server laeuft: erst -Stop, dann -Reset' }
    $buildRoot = [IO.Path]::GetFullPath($build).TrimEnd('\') + '\'
    foreach ($d in @($shareDir, $roDir, $share2Dir)) {
        $full = [IO.Path]::GetFullPath($d)
        if (-not $full.StartsWith($buildRoot, [StringComparison]::OrdinalIgnoreCase)) { throw "Reset nur unter $BuildOrdner erlaubt: $full" }
        if (Test-Path -LiteralPath $full) { Get-ChildItem -LiteralPath $full -Force | Remove-Item -Recurse -Force }
    }
    'Freigabeordner zurueckgesetzt'
}

# 2) Freigabeordner mit Testdateien (nur anlegen, nichts ueberschreiben)
New-Item -ItemType Directory -Force $shareDir | Out-Null
$hello = Join-Path $shareDir 'hallo.txt'
if (-not (Test-Path $hello)) { [IO.File]::WriteAllText($hello, "$Produkt Testfreigabe`r`n", [Text.UTF8Encoding]::new($false)) }

# 3) Server starten (falls nicht schon aktiv)
if (Get-ServerProc) {
    'Server laeuft bereits'
} else {
    # SYNC-20261127-658: nie neben einem fremden Server starten (Tests traefen unbemerkt den falschen)
    $listener = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($listener) { throw "Port $Port ist schon belegt (PID $($listener.OwningProcess), anderer Testserver?): nicht gestartet. Anderen -Port waehlen." }
    $srvArgs = @((Join-Path $PSScriptRoot 'qa-smb-testshare.py'), '--dir', $shareDir, '--share', $Share, '--user', $User,
        '--password', $Password, '--port', $Port, '--comment', "$Produkt-Test")
    if ($Guid) { $srvArgs += @('--guid', $Guid) }
    if ($VolumeSerial) { $srvArgs += @('--volume-serial', $VolumeSerial) }
    if ($Address) { $srvArgs += @('--address', $Address) }
    if ($Signing) { $srvArgs += @('--signing', $Signing) }
    if ($User2) { $srvArgs += @('--user2', $User2, '--password2', $Password2) }
    if ($LockoutAfter -gt 0) { $srvArgs += @('--lockout-after', $LockoutAfter) }
    foreach ($pattern in $DenyPath) { $srvArgs += @('--deny-path', $pattern) }
    if ($DiskFullAfterBytes -gt 0) { $srvArgs += @('--disk-full-after-bytes', $DiskFullAfterBytes) }
    if ($LatencyMs -gt 0) { $srvArgs += @('--latency-ms', $LatencyMs) }
    if ($DropAfterSeconds -gt 0) { $srvArgs += @('--drop-after-seconds', $DropAfterSeconds) }
    if ($ReadOnlyShare) {
        New-Item -ItemType Directory -Force $roDir | Out-Null
        $roHello = Join-Path $roDir 'hallo.txt'
        if (-not (Test-Path $roHello)) { [IO.File]::WriteAllText($roHello, "$Produkt Testfreigabe (nur lesen)`r`n", [Text.UTF8Encoding]::new($false)) }
        $srvArgs += @('--extra-share', "${FreigabeNurLesen}:${roDir}:ro")
    }
    if ($SecondShare) {
        New-Item -ItemType Directory -Force $share2Dir | Out-Null
        $srvArgs += @('--extra-share', "${FreigabeZwei}:${share2Dir}")
    }
    if ($ThrottleKBps -gt 0) { $srvArgs += @('--throttle-kbps', $ThrottleKBps) }
    if ($DropAfterBytes -gt 0) { $srvArgs += @('--drop-after-bytes', $DropAfterBytes, '--drop-count', $DropCount) }
    $srvArgs += @('--log-file', $log)
    # Ohne -RedirectStandard*/-NoNewWindow startet PowerShell ueber die Shell: Der Server erbt dann keine Ausgabekanaele,
    # und ein Aufruf mit umgeleiteter Ausgabe kehrt zurueck. Das Protokoll schreibt der Server selbst (--log-file).
    $proc = Start-Process -FilePath $py -ArgumentList $srvArgs -WindowStyle Hidden -PassThru
    [IO.File]::WriteAllText($pidFile, [string]$proc.Id)
    # Aktive Konfiguration fuer -Status (ohne Passwoerter)
    $cfg = @("Freigabe $($Share.ToUpper()) -> $shareDir, Benutzer $User, Port $Port")
    $cfg += 'Parameter: ' + ((($srvArgs | Select-Object -Skip 1) -join ' ') -replace '--password2? \S+', '--password ***')
    [IO.File]::WriteAllText($cfgFile, ($cfg -join "`r`n") + "`r`n", [Text.UTF8Encoding]::new($false))
    Start-Sleep -Seconds 2
    if ($proc.HasExited) { throw "Server beendet sich sofort, siehe $log.err" }
}

# 4) Emulator: 445 -> Host:<Port>
# Port 445 ist privilegiert: ohne Root verweigert adbd das Binden, deshalb bei Fehler "adb root" (nur Emulator-Images
# mit userdebug) und erneut versuchen.
if ($OhneAdb) {
    'adb uebersprungen (-OhneAdb)'
} else {
    Start-AdbDaemon
    if (-not (Wait-AdbDevice 5)) {
        if (-not $Serial -and @(Get-AdbSerials).Count -gt 1) { Write-Warning 'Mehrere Geraete: adb reverse nicht gesetzt. Server laeuft; Skript erneut mit -Serial <Geraet> aufrufen.' }
        else { Write-Warning 'Kein Geraet bereit: adb reverse nicht gesetzt. Server laeuft; nach dem Emulatorstart das Skript erneut aufrufen.' }
    } else {
        Invoke-AdbQuiet 'reverse', 'tcp:445', "tcp:$Port"
        if ($LASTEXITCODE -ne 0) {
            Invoke-AdbQuiet 'root' | Out-Null
            Start-Sleep -Seconds 3
            if (-not (Wait-AdbDevice 30)) { Write-Warning 'Geraet nach "adb root" innerhalb von 30 s nicht bereit' }
            Invoke-AdbQuiet 'reverse', 'tcp:445', "tcp:$Port"
            if ($LASTEXITCODE -ne 0) { Write-Warning 'adb reverse auf Port 445 fehlgeschlagen (kein Root im Emulator-Image?)' }
        }
    }
}

"Bereit. Profil im Emulator: Freigabe-Pfad \\127.0.0.1\$($Share.ToUpper()), Benutzer $User, Passwort $Password"
"Freigabeordner: $shareDir"
