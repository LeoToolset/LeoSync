# qa-smb-testshare-Selbsttest.ps1 - Selbsttest fuer tools\qa-smb-testshare.ps1 und .py (ohne Emulator, ohne adb)
# Aufruf: powershell -NoProfile -ExecutionPolicy Bypass -File tools\qa-smb-testshare-Selbsttest.ps1
# Arbeitet auf einer Kopie unter tmp\ (eigener Build-Ordner, PID, Freigabe; ein echter Testserver bleibt unberuehrt),
# startet den Server nur mit -OhneAdb auf einem freien Port und beendet ihn am Ende sicher. Laedt nichts herunter:
# ohne vorhandenes venv werden die Serverfaelle uebersprungen. Exit 0 alle bestanden, 1 sonst. Reines ASCII (PS 5.1).
$ErrorActionPreference = 'Stop'
$Utf8 = New-Object System.Text.UTF8Encoding($false)
$quelle = Join-Path $PSScriptRoot 'qa-smb-testshare.ps1'
$quellePy = Join-Path $PSScriptRoot 'qa-smb-testshare.py'
$w = Join-Path (Join-Path (Split-Path -Parent $PSScriptRoot) 'tmp') ('smb-selbsttest-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
$wt = Join-Path $w 'tools'
[void](New-Item -ItemType Directory -Path $wt -Force)
$text = [IO.File]::ReadAllText($quelle, $Utf8)
$skript = Join-Path $wt 'qa-smb-testshare.ps1'
[IO.File]::WriteAllText($skript, $text, $Utf8)
Copy-Item -LiteralPath $quellePy -Destination $wt
# Kopie mit $StandardPort = 0 fuer den Fall "kein Port"
$ohnePortDir = Join-Path $w 'ohneport\tools'
[void](New-Item -ItemType Directory -Path $ohnePortDir -Force)
$ohnePort = Join-Path $ohnePortDir 'qa-smb-testshare.ps1'
[IO.File]::WriteAllText($ohnePort, ([regex]::Replace($text, '(?m)^\$StandardPort = \d+', '$$StandardPort = 0')), $Utf8)
$build = Join-Path $w '.build'
$pidFile = Join-Path $build 'qa-smb-testshare.pid'
$cfgFile = Join-Path $build 'qa-smb-testshare.config'
$shareDir = Join-Path $build 'qa-smb-share'

$script:ok = 0; $script:fehler = 0; $script:ueber = 0
$pruefe = {
    param([string]$name, [bool]$bed, [string]$detail)
    if ($bed) { $script:ok++; Write-Output ('OK      ' + $name) } else { $script:fehler++; Write-Output ('FEHLER  ' + $name + ' | ' + $detail) }
}
$run = {
    param([string]$datei, [string[]]$a)
    $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    try { $out = @(& powershell -NoProfile -ExecutionPolicy Bypass -File $datei @a 2>&1 | ForEach-Object { [string]$_ }); $rc = $LASTEXITCODE }
    finally { $ErrorActionPreference = $alt }
    return [pscustomobject]@{ Exit = $rc; Out = ($out -join "`n") }
}
$freierPort = {
    $l = New-Object System.Net.Sockets.TcpListener([Net.IPAddress]::Loopback, 0); $l.Start()
    $p = $l.LocalEndpoint.Port; $l.Stop(); return $p
}
$serverPid = { if (Test-Path $pidFile) { [int]([IO.File]::ReadAllText($pidFile).Trim()) } else { 0 } }

# Statische Pruefungen
foreach ($f in @($quelle, $PSCommandPath)) {
    $n = @([IO.File]::ReadAllBytes($f) | Where-Object { $_ -gt 127 }).Count
    & $pruefe ('reines ASCII: ' + (Split-Path -Leaf $f)) ($n -eq 0) "$n Bytes > 127"
}
$fehlend = @('Produkt', 'StandardPort', 'FreigabeName', 'FreigabeNurLesen', 'FreigabeZwei', 'BuildOrdner') | Where-Object { $text -notmatch ('(?m)^\$' + $_ + ' = ') }
& $pruefe 'Produktblock mit allen Werten' (($text -match 'PRODUKTBLOCK') -and $fehlend.Count -eq 0) ('fehlt: ' + ($fehlend -join ', '))
$produkt = ''; if ($text -match "(?m)^\`$Produkt = '([^']*)'") { $produkt = $Matches[1] }

# Aufrufe ohne Serverstart
$r = & $run $skript @('-Help')
& $pruefe '-Help: Exit 0, Hilfe mit -OhneAdb und -Stop, startet nichts' ($r.Exit -eq 0 -and $r.Out -match '-OhneAdb' -and $r.Out -match '-Stop' -and -not (Test-Path $build)) $r.Out
$r = & $run $skript @('-Hilfe')
& $pruefe 'Unbekannter Parameter: Abbruch, startet nichts' ($r.Exit -ne 0 -and -not (Test-Path $pidFile) -and -not (Test-Path $shareDir)) $r.Out
$r = & $run $skript @('irgendwas')
& $pruefe 'Positionsargument: Abbruch, startet nichts' ($r.Exit -ne 0 -and -not (Test-Path $pidFile)) $r.Out
$r = & $run $skript @('-Status', '-OhneAdb')
& $pruefe '-Status -OhneAdb: Server laeuft nicht, venv-Zeile, kein adb' ($r.Exit -eq 0 -and $r.Out -match 'Server laeuft nicht' -and $r.Out -match 'venv:' -and $r.Out -notmatch 'Geraet|reverse') $r.Out
$r = & $run $ohnePort @('-OhneAdb')
& $pruefe 'Start ohne Port (StandardPort 0, kein -Port): Abbruch mit Hinweis' ($r.Exit -ne 0 -and $r.Out -match 'Kein Port' -and -not (Test-Path (Join-Path $w 'ohneport\.build\qa-smb-testshare.pid'))) $r.Out

# venv wie im Skript bestimmen (gemeinsam, sonst produkteigenes); ohne venv keine Serverfaelle (kein Download)
$py = Join-Path $env:LOCALAPPDATA 'LeoTestShare\venv\Scripts\python.exe'
$altPy = Join-Path $env:LOCALAPPDATA ($produkt + 'TestShare\venv\Scripts\python.exe')
if (-not (Test-Path $py) -and (Test-Path $altPy)) { $py = $altPy }
if (-not (Test-Path $py)) {
    $script:ueber = 17
    Write-Output ("UEBERSPRUNGEN  17 Serverfaelle: kein venv ($py); einmal tools\qa-smb-testshare.ps1 starten (laedt impacket)")
} else {
    $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
    $pyHilfe = (@(& $py $quellePy --help 2>&1 | ForEach-Object { [string]$_ }) -join "`n"); $pyRc = $LASTEXITCODE
    $ErrorActionPreference = $alt
    & $pruefe 'py --help: Exit 0, Parameter --comment' ($pyRc -eq 0 -and $pyHilfe -match '--comment') $pyHilfe
    $port = & $freierPort
    try {
        $r = & $run $skript @('-OhneAdb', '-Port', [string]$port)
        $id = & $serverPid
        $lauscht = $null -ne (Get-NetTCPConnection -LocalPort $port -State Listen -ErrorAction SilentlyContinue | Select-Object -First 1)
        & $pruefe 'Start -OhneAdb: Bereit, adb uebersprungen, PID laeuft, Port lauscht' ($r.Exit -eq 0 -and $r.Out -match 'Bereit' -and $r.Out -match 'adb uebersprungen' -and $id -gt 0 -and $null -ne (Get-Process -Id $id -ErrorAction SilentlyContinue) -and $lauscht) $r.Out
        $hallo = Join-Path $shareDir 'hallo.txt'
        & $pruefe 'Hallo-Datei mit Produktname' ((Test-Path $hallo) -and ([IO.File]::ReadAllText($hallo) -match [regex]::Escape("$produkt Testfreigabe"))) $hallo
        $cfg = ''; if (Test-Path $cfgFile) { $cfg = [IO.File]::ReadAllText($cfgFile) }
        & $pruefe 'Konfiguration: Port und Kommentar, ohne Passwort' ($cfg -match "Port $port" -and $cfg -match [regex]::Escape("--comment $produkt-Test") -and $cfg -notmatch 'qa-test-1') $cfg
        $c = New-Object System.Net.Sockets.TcpClient
        $verbunden = $false; try { $c.Connect('127.0.0.1', $port); $verbunden = $c.Connected } catch { } finally { $c.Close() }
        & $pruefe 'TCP-Verbindung zu 127.0.0.1:Port' $verbunden "Port $port"
        $r = & $run $skript @('-OhneAdb', '-Port', [string]$port)
        & $pruefe 'Zweiter Start: Server laeuft bereits' ($r.Exit -eq 0 -and $r.Out -match 'Server laeuft bereits' -and (& $serverPid) -eq $id) $r.Out
        $r = & $run $skript @('-Status', '-OhneAdb')
        & $pruefe '-Status: laeuft mit PID und Port' ($r.Exit -eq 0 -and $r.Out -match "Server laeuft \(PID $id\)" -and $r.Out -match "Port $port") $r.Out
        $r = & $run $skript @('-Reset', '-OhneAdb', '-Port', [string]$port)
        & $pruefe '-Reset bei laufendem Server: Abbruch' ($r.Exit -ne 0 -and $r.Out -match 'erst -Stop') $r.Out
        $r = & $run $skript @('-SetTime', 'hallo.txt', '-Time', '2020-01-02 03:04')
        & $pruefe '-SetTime setzt die Aenderungszeit' ($r.Exit -eq 0 -and (Get-Item -LiteralPath $hallo).LastWriteTime -eq [datetime]'2020-01-02 03:04') $r.Out
        $r = & $run $skript @('-Stop', '-OhneAdb')
        Start-Sleep -Milliseconds 500
        & $pruefe '-Stop -OhneAdb: beendet, PID und Konfiguration entfernt, kein adb' ($r.Exit -eq 0 -and $r.Out -match 'Server beendet' -and $null -eq (Get-Process -Id $id -ErrorAction SilentlyContinue) -and -not (Test-Path $pidFile) -and -not (Test-Path $cfgFile) -and $r.Out -notmatch 'reverse') $r.Out
        # Port belegt: nie neben einem fremden Server starten
        $p2 = & $freierPort
        $l = New-Object System.Net.Sockets.TcpListener([Net.IPAddress]::Loopback, $p2); $l.Start()
        try { $r = & $run $skript @('-OhneAdb', '-Port', [string]$p2) } finally { $l.Stop() }
        & $pruefe 'Port belegt: nicht gestartet' ($r.Exit -ne 0 -and $r.Out -match 'schon belegt' -and -not (Test-Path $pidFile)) $r.Out
        # -Reset bei gestopptem Server: leert die Freigabe, legt die Hallo-Datei neu an (Server startet dabei neu)
        [IO.File]::WriteAllText((Join-Path $shareDir 'weg.txt'), 'x', $Utf8)
        $r = & $run $skript @('-Reset', '-OhneAdb', '-Port', [string]$port)
        & $pruefe '-Reset: Freigabe geleert, Hallo-Datei neu, Server gestartet' ($r.Exit -eq 0 -and $r.Out -match 'zurueckgesetzt' -and -not (Test-Path (Join-Path $shareDir 'weg.txt')) -and (Test-Path $hallo) -and (& $serverPid) -gt 0) $r.Out
        $r = & $run $skript @('-Stop', '-OhneAdb')
        # -DenyPath mit Komma ueber -File: zwei Muster (LEO-20261127-016)
        $r = & $run $skript @('-OhneAdb', '-Port', [string]$port, '-DenyPath', 'q/Gesperrt, q/Gesperrt/*')
        $cfg = ''; if (Test-Path $cfgFile) { $cfg = [IO.File]::ReadAllText($cfgFile) }
        & $pruefe '-DenyPath a,b per -File: zwei Muster an den Server' ($r.Exit -eq 0 -and $cfg -match [regex]::Escape('--deny-path q/Gesperrt --deny-path q/Gesperrt/*')) $cfg
        $r = & $run $skript @('-Stop', '-OhneAdb')
        # Freigabenliste (srvsvc ueber IPC$) mit -ReadOnlyShare und -SecondShare; Nur-lesen weist Schreiben weiter ab (LEO-20261127-023)
        $fn = @{}; foreach ($k in @('FreigabeName', 'FreigabeNurLesen', 'FreigabeZwei')) { if ($text -match ("(?m)^\`$" + $k + " = '([^']*)'")) { $fn[$k] = $Matches[1].ToUpper() } }
        $probe = Join-Path $wt 'probe-freigaben.py'
        [IO.File]::WriteAllText($probe, (@(
                    'import sys',
                    'from impacket.smbconnection import SMBConnection',
                    'def neu():',
                    '    x = SMBConnection("127.0.0.1", "127.0.0.1", sess_port=int(sys.argv[1]), timeout=10)',
                    '    x.login("qa", "qa-test-1")',
                    '    return x',
                    '# listShares schliesst die Pipe nicht; jede Abfrage eigene Verbindung, danach schliessen (der Server',
                    '# schliesst die Pipe beim Verbindungsende, sonst blockiert srvsvc, LEO-20261127-024)',
                    'c = neu()',
                    'print("SHARES " + ",".join(s["shi1_netname"][:-1].upper() for s in c.listShares()))',
                    'c.close()',
                    '# wie smbj-rpc (Client der App): Pipe mit MAXIMUM_ALLOWED und FILE_OPEN_IF oeffnen (LEO-20261127-024)',
                    'c = neu()',
                    'orig = c.openFile',
                    'c.openFile = lambda tid, path, *a, **k: orig(tid, path, desiredAccess=0x2000000, shareMode=3, creationDisposition=3)',
                    'try:',
                    '    print("SHARES_OPENIF " + ",".join(s["shi1_netname"][:-1].upper() for s in c.listShares()))',
                    'except Exception as e:',
                    '    print("SHARES_OPENIF Fehler " + str(e)[:120])',
                    'c.openFile = orig',
                    'c.close()',
                    'c = neu()',
                    'try:',
                    '    tid = c.connectTree(sys.argv[2]); c.closeFile(tid, c.createFile(tid, "probe-neu.txt")); print("RO_WRITE erlaubt")',
                    'except Exception as e:',
                    '    print("RO_WRITE abgewiesen " + str(e)[:80])') -join "`n"), $Utf8)
        $r = & $run $skript @('-OhneAdb', '-Port', [string]$port, '-ReadOnlyShare', '-SecondShare')
        $alt = $ErrorActionPreference; $ErrorActionPreference = 'Continue'
        $pr = (@(& $py $probe $port $fn['FreigabeNurLesen'] 2>&1 | ForEach-Object { [string]$_ }) -join "`n")
        $ErrorActionPreference = $alt
        $liste = ''; if ($pr -match '(?m)^SHARES (.*)$') { $liste = ',' + $Matches[1].Trim() + ',' }
        $alle = $r.Exit -eq 0 -and $liste -ne ''; foreach ($k in $fn.Keys) { if ($liste -notlike ('*,' + $fn[$k] + ',*')) { $alle = $false } }
        & $pruefe 'Freigabenliste laedt mit -ReadOnlyShare und -SecondShare (IPC$ nicht nur lesen)' $alle ($r.Out + "`n" + $pr)
        $liste2 = ''; if ($pr -match '(?m)^SHARES_OPENIF (.*)$') { $liste2 = ',' + $Matches[1].Trim() + ',' }
        $alle2 = $liste2 -ne '' -and $liste2 -notmatch 'Fehler'; foreach ($k in $fn.Keys) { if ($liste2 -notlike ('*,' + $fn[$k] + ',*')) { $alle2 = $false } }
        & $pruefe 'Freigabenliste auch mit FILE_OPEN_IF und MAXIMUM_ALLOWED auf srvsvc (wie die App)' $alle2 $pr
        & $pruefe 'Nur-lesen-Freigabe weist das Anlegen weiter ab' ($pr -match 'RO_WRITE abgewiesen') $pr
        $r = & $run $skript @('-Stop', '-OhneAdb')
        $anders = Join-Path $w 'anders'
        $r = & $run $skript @('-Reset', '-OhneAdb', '-Port', [string]$port, '-Dir', $anders)
        & $pruefe '-Reset mit -Dir ausserhalb des Build-Ordners: Abbruch' ($r.Exit -ne 0 -and $r.Out -match 'Reset nur unter') $r.Out
    }
    finally {
        # Nur den eigenen Server dieses Selbsttests beenden (PID aus dem eigenen Build-Ordner)
        $id = & $serverPid
        if ($id -gt 0 -and (Get-Process -Id $id -ErrorAction SilentlyContinue)) { Stop-Process -Id $id -Force; Write-Output "Aufgeraeumt: Testserver PID $id beendet" }
    }
}

Write-Output ''
Write-Output ("Ergebnis: {0} bestanden, {1} fehlgeschlagen, {2} uebersprungen. Ordner: {3}" -f $script:ok, $script:fehler, $script:ueber, $w)
if ($script:fehler -gt 0) { exit 1 }
exit 0
