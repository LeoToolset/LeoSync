# Auftrag-guard-Selbsttest.ps1 - prueft tools\Auftrag-guard.ps1 mit simulierten Hook-Eingaben (SYNC-20261112-273)
# Aufruf: powershell -NoProfile -ExecutionPolicy Bypass -File tools\Auftrag-guard-Selbsttest.ps1
# Schreibt nichts; jeder Fall startet den Waechter mit einer JSON-Eingabe und vergleicht das Ergebnis:
#   frei = Exit 0 ohne Ausgabe, frage = Rueckfrage (ask), sperre = Exit 2. Reines ASCII (PowerShell 5.1).

$guard = Join-Path $PSScriptRoot 'Auftrag-guard.ps1'
$root = Split-Path -Parent $PSScriptRoot
$tmp = [IO.Path]::GetTempPath().TrimEnd('\')
$prof = $env:USERPROFILE
$mem = Join-Path $prof ('.claude\projects\' + ($root -replace '[:\\/]', '-') + '\memory')
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$fn = 'func' + 'tion'          # Schluesselwort zerlegt, damit der Waechter diese Datei nicht selbst sperrt
$ok = 0; $fehler = 0

$pruefe = {
    param([string]$name, [string]$tool, [string]$wert, [string]$erwartet, [string]$cwd)
    if (-not $cwd) { $cwd = $root }
    $ti = @{}
    if ($tool -eq 'PowerShell' -or $tool -eq 'Bash') { $ti.command = $wert } else { $ti.file_path = $wert; $ti.content = 'x' }
    $json = ConvertTo-Json @{ tool_name = $tool; tool_input = $ti; cwd = $cwd } -Depth 4 -Compress
    $aus = ($json | powershell -NoProfile -ExecutionPolicy Bypass -File $guard 2>&1 | Out-String)
    $code = $LASTEXITCODE
    $ist = 'frei'
    if ($code -eq 2) { $ist = 'sperre' }
    elseif ($aus -match '"permissionDecision":"ask"') { $ist = 'frage' }
    elseif ($code -ne 0 -or $aus.Trim()) { $ist = "unerwartet (Exit $code)" }
    if ($ist -eq $erwartet) { $script:ok++ ; Write-Output ("OK      " + $name) }
    else { $script:fehler++; Write-Output ("FEHLER  " + $name + ": erwartet " + $erwartet + ", ist " + $ist + " | " + $aus.Trim()) }
}

# Datei-Werkzeuge
& $pruefe 'Write im Projekt'                 'Write' (Join-Path $root 'docs\x.md') 'frei'
& $pruefe 'Write tief im Projekt'            'Write' (Join-Path $root 'app\src\main\java\com\sync2pc\app\ui\X.kt') 'frei'
& $pruefe 'Write Punkt-Ordner im Projekt'    'Write' (Join-Path $root '.claude\roles\ux\neu\a.md') 'frei'
& $pruefe 'Write coordination/archive'       'Write' (Join-Path $root 'coordination\archive\a\b.md') 'frei'
& $pruefe 'Write Nachbarordner LeoSync-alt'  'Write' ($root + '-alt\a.md') 'frage'
& $pruefe 'Write in %TMP%'                 'Write' (Join-Path $tmp 'claude\scratch\a.md') 'frei'
& $pruefe 'Write Memory'                     'Write' (Join-Path $mem 'x.md') 'frei'
& $pruefe 'Write Website-tasks.md'           'Write' 'C:\Users\<Benutzer>\Documents\GitHub\leotoolset.github.io\.claude\tasks.md' 'frei'
& $pruefe 'Write Website sonst'              'Write' 'C:\Users\<Benutzer>\Documents\GitHub\leotoolset.github.io\index.html' 'frage'
& $pruefe 'Write alter Website-Pfad'         'Write' 'C:\Users\<Benutzer>\Documents\GitHub\apop85.github.io\.claude\tasks.md' 'frage'
& $pruefe 'Write Desktop'                    'Write' (Join-Path $prof 'Desktop\x.txt') 'frage'
& $pruefe 'Write D:\testsync'                'Write' 'D:\testsync\a.txt' 'frei'
& $pruefe 'Write D:\anderes'                 'Write' 'D:\anderes\a.txt' 'frage'
& $pruefe 'Write /c/-Pfad ausserhalb'        'Write' '/c/Users/<Benutzer>/Neu/a.txt' 'frage'
& $pruefe 'Write coordination/tasks'         'Write' (Join-Path $root 'coordination\tasks\OPEN\x.md') 'sperre'
$altTmp = $env:TMP; $altTemp = $env:TEMP
$env:TMP = Join-Path $altTmp 'claude\sitzung'; $env:TEMP = $env:TMP      # wie im Hook: TMP zeigt auf einen Unterordner
& $pruefe 'Temp fest, TMP=Unterordner'       'Write' 'C:\Users\<Benutzer>\AppData\Local\Temp\a\b.txt' 'frei'
& $pruefe 'Temp per Shell, TMP=Unterordner'  'PowerShell' 'New-Item -ItemType Directory C:\Users\<Benutzer>\AppData\Local\Temp\neu' 'frei'
& $pruefe 'LOCALAPPDATA\Temp-alt'            'Write' 'C:\Users\<Benutzer>\AppData\Local\Temp-alt\a.txt' 'frage'
$env:TMP = $altTmp; $env:TEMP = $altTemp
& $pruefe 'Write .ps1 in %TMP%' 'Write' (Join-Path $tmp 'a.ps1') 'frei'

# GitHub-Klon (Rolle Release): nur ueber tools\sync_github.py, der echte Lauf fragt immer
& $pruefe 'Write im GitHub-Klon'             'Write' (Join-Path $prof 'Documents\GitHub\LeoSync\README.md') 'frage'
& $pruefe 'Copy-Item in den GitHub-Klon'     'PowerShell' ('Copy-Item README.md "' + (Join-Path $prof 'Documents\GitHub\LeoSync\README.md') + '"') 'frage'
& $pruefe 'sync_github Probelauf'            'PowerShell' 'python tools\sync_github.py' 'frei'
& $pruefe 'sync_github --ausfuehren'         'PowerShell' 'python tools\sync_github.py --ausfuehren --ja' 'frage'
& $pruefe 'sync_github --ausfuehren (Bash)'  'Bash' 'python tools/sync_github.py --ausfuehren --ja' 'frage'

# PowerShell
& $pruefe 'Lesen ausserhalb'                 'PowerShell' 'Get-Content -Encoding UTF8 C:\Windows\win.ini' 'frei'
& $pruefe 'New-Item im Projekt (relativ)'    'PowerShell' 'New-Item -ItemType Directory .claude\ux\neu' 'frei'
& $pruefe 'New-Item ausserhalb'              'PowerShell' 'New-Item -ItemType Directory C:\Users\<Benutzer>\Neu' 'frage'
& $pruefe 'Copy-Item tief im Projekt (abs.)' 'PowerShell' ('Copy-Item a.txt "' + $root + '\app\src\test\java\x\a.txt"') 'frei'
& $pruefe 'Remove-Item .gradle (relativ)'    'PowerShell' 'Remove-Item .gradle\x -Recurse' 'frei'
& $pruefe 'mkdir ausserhalb'               'PowerShell' 'mkdir C:\Neu' 'frage'
& $pruefe 'relativ, cwd ausserhalb'          'PowerShell' 'New-Item x.txt' 'frage' (Join-Path $prof 'Desktop')
& $pruefe 'adb-Screenshot ins Projekt'       'PowerShell' ('& "' + $adb + '" exec-out screencap -p > .claude\AppScreenshots\a.png') 'frei'
& $pruefe 'adb pull ins Projekt'             'PowerShell' ('& "' + $adb + '" pull /sdcard/Download/a.txt .claude\AppScreenshots\a.txt') 'frei'
& $pruefe 'adb pull auf Desktop'             'PowerShell' ('& "' + $adb + '" pull /sdcard/Download/a.txt C:\Users\<Benutzer>\Desktop\a.txt') 'frage'
& $pruefe 'Remove-Item im Android-SDK'       'PowerShell' 'Remove-Item "$env:LOCALAPPDATA\Android\Sdk\platform-tools\x" -Recurse' 'frage'
& $pruefe 'New-Item unter Programme'         'PowerShell' 'New-Item -ItemType Directory "C:\Program Files\Neu"' 'frage'
& $pruefe 'Copy-Item nach C:\Windows'        'PowerShell' 'Copy-Item a.txt C:\Windows\Temp\a.txt' 'frage'
& $pruefe 'Write im Android-SDK'             'Write' (Join-Path $env:LOCALAPPDATA 'Android\Sdk\a.txt') 'frage'
& $pruefe '$env:Path erweitern + Umleitung'  'PowerShell' ('$env:Path = "' + (Split-Path $adb) + ';" + $env:Path; adb exec-out screencap -p > .claude\AppScreenshots\a.png') 'frei'
& $pruefe 'adb shell input text UNC'         'PowerShell' ('$a = "' + $adb + '"; Remove-Item ''' + $root + '\.claude\AppScreenshots\_d.png'' -ErrorAction SilentlyContinue; & $a shell "i=0; while [ `$i -lt 3 ]; do input keyevent 67; done"; & $a shell ''input text "\\\\server\\Fotos"''') 'frei'
& $pruefe 'adb shell mit Geraete-Umleitung'  'PowerShell' ('& "' + $adb + '" shell "rm /sdcard/x; echo 1 > /sdcard/y"') 'frei'
& $pruefe 'adb shell, lokal auf Desktop'     'PowerShell' ('& "' + $adb + '" shell screencap -p > C:\Users\<Benutzer>\Desktop\a.png') 'frage'
# Fehlalarm 2026-11-13: zusammengesetzte Pfade (Join-Path, Verkettung) als Ganzes pruefen
& $pruefe 'Join-Path adb + pull Scratchpad'  'PowerShell' ('$adb = Join-Path $env:LOCALAPPDATA ''Android\Sdk\platform-tools\adb.exe''; $sp=''C:\Users\<Benutzer>\AppData\Local\Temp\claude\x\scratchpad''' + "`n" + '& $adb -s emulator-5556 shell screencap -p /sdcard/s.png; & $adb -s emulator-5556 pull /sdcard/s.png "$sp\s1.png" | Out-Null') 'frei'
& $pruefe 'Verkettung adb.exe + pull'        'PowerShell' ('$a = $env:LOCALAPPDATA + ''\Android\Sdk\platform-tools\adb.exe''; & $a pull /sdcard/a.png .claude\AppScreenshots\a.png') 'frei'
& $pruefe 'Join-Path Ziel LeoSyncTestShare'  'PowerShell' 'New-Item -ItemType Directory (Join-Path $env:LOCALAPPDATA ''LeoSyncTestShare\venv'')' 'frei'
& $pruefe 'Join-Path Ziel ausserhalb'        'PowerShell' 'Copy-Item a.txt (Join-Path $env:LOCALAPPDATA ''Anderes\a.txt'')' 'frage'
& $pruefe 'Join-Path -Path -ChildPath'       'PowerShell' 'Copy-Item a.txt (Join-Path -Path $env:USERPROFILE -ChildPath ''Desktop\a.txt'')' 'frage'
& $pruefe 'Verkettung Ziel ausserhalb'       'PowerShell' 'New-Item -ItemType Directory ($env:LOCALAPPDATA + ''\Anderes'')' 'frage'
& $pruefe 'JAVA_HOME + gradlew'              'PowerShell' '$env:JAVA_HOME = ''C:\Program Files\Android\Android Studio\jbr''; .\gradlew.bat assembleDebug *> $null' 'frei'
& $pruefe 'WriteAllText $env:TEMP'           'PowerShell' '[IO.File]::WriteAllText("$env:TEMP\x.txt", ''a'', [Text.UTF8Encoding]::new($false))' 'frei'
& $pruefe 'WriteAllText %USERPROFILE%'       'PowerShell' '[IO.File]::WriteAllText("$env:USERPROFILE\x.txt", ''a'')' 'frage'
& $pruefe 'New-Item ~\Desktop'               'PowerShell' 'New-Item ~\Desktop\x.txt' 'frage'
& $pruefe 'venv LeoSyncTestShare'            'PowerShell' 'New-Item -ItemType Directory "$env:LOCALAPPDATA\LeoSyncTestShare\venv"' 'frei'
& $pruefe 'LOCALAPPDATA sonst'               'PowerShell' 'New-Item -ItemType Directory "$env:LOCALAPPDATA\Anderes"' 'frage'
& $pruefe 'Copy-Item nach X:\testsync'       'PowerShell' 'Copy-Item a.txt X:\testsync\a.txt' 'frei'
& $pruefe 'Remove-Item in X:\testfotos'      'PowerShell' 'Remove-Item X:\testfotos\2026\11\QA307_*.jpg' 'frei'
& $pruefe 'Write X:\testfotos'               'Write' 'X:\testfotos\a.txt' 'frei'
& $pruefe 'Copy-Item nach X:\anderes'        'PowerShell' 'Copy-Item a.txt X:\anderes\a.txt' 'frage'
& $pruefe 'Remove-Item mit Platzhalter'      'PowerShell' 'Remove-Item D:\testsync\*.tmp' 'frei'
& $pruefe 'UNC-Ziel'                         'PowerShell' 'Copy-Item a.txt \\server\share\a.txt' 'frage'
& $pruefe 'Download ins Projekt'             'PowerShell' 'Invoke-WebRequest https://example.org/a -OutFile .build\a' 'frei'
& $pruefe 'Auftrag.ps1 mit -Eingabe'         'PowerShell' ('powershell -NoProfile -File tools\Auftrag.ps1 erstellen -Rolle QA -Eingabe ' + $tmp + '\a.md') 'frei'
# Fehlalarm 2026-11-13: Pfade im Text von Auftrag.ps1-Argumenten sind kein Schreibziel
& $pruefe 'Auftrag.ps1, Pfad in -Risiken'    'PowerShell' 'powershell -NoProfile -File tools\Auftrag.ps1 abschliessen -Rolle QA -Id 307 -Arbeiten "Update 0.16.45 -> 0.17.0 geprueft" -Tests "ok" -Risiken "Testfotos liegen noch unter C:\Users\<Benutzer>\Desktop\fotos\ (Entfernung durch Inhaber)"' 'frei'
& $pruefe 'Auftrag.ps1, Pfad in -Wert'       'PowerShell' 'powershell -NoProfile -File tools\Auftrag.ps1 aendern -Rolle QA -Id 1 -Feld Aufgabe -Anhaengen -Wert ''Kopie nach D:\anderes\a.txt pruefen''' 'frei'
# Echte Schreibziele neben Auftrag.ps1 bleiben geprueft
& $pruefe 'Auftrag.ps1 + Folgeanweisung'     'PowerShell' 'powershell -File tools\Auftrag.ps1 liste -Rolle QA -Text "x"; Remove-Item "C:\Neu\x.txt"' 'frage'
& $pruefe 'Auftrag.ps1 + Umleitung'          'PowerShell' 'powershell -File tools\Auftrag.ps1 liste -Rolle QA > "C:\Users\<Benutzer>\Desktop\liste.txt"' 'frage'
& $pruefe 'coordination direkt'              'PowerShell' 'Remove-Item coordination\tasks\OPEN\x.md' 'frage'
& $pruefe 'Alias-Funktion'                   'PowerShell' ($fn + ' gc { 1 }') 'sperre'
& $pruefe 'Verb-Nomen-Funktion'              'PowerShell' ($fn + ' Read-FileText { 1 }') 'frei'
# Fehlalarme (SYNC-20261112-269): Alias-Name nur als Text, nicht als Definition
& $pruefe 'Auftrag.ps1, Text einfach quotiert' 'PowerShell' ('powershell -NoProfile -File tools\Auftrag.ps1 erstellen -Rolle QA -Aufgabe ''Beispiel: ' + $fn + ' rd { }'' -An Development') 'frei'
& $pruefe 'Auftrag.ps1, Text doppelt quotiert' 'PowerShell' ('powershell -NoProfile -File tools\Auftrag.ps1 aendern -Rolle QA -Id 1 -Feld Aufgabe -Wert "Bericht: ' + $fn + ' rd { }"') 'frei'
& $pruefe 'Auftrag.ps1, Here-String'         'PowerShell' ('powershell -NoProfile -File tools\Auftrag.ps1 erstellen -Rolle QA -Aufgabe @''' + "`n" + $fn + ' rd { }' + "`n" + '''@') 'frei'
& $pruefe 'Suchmuster in Lesebefehl'         'PowerShell' ('Select-String -Path a.txt -Pattern ''' + $fn + ' rd''') 'frei'
# Echte Faelle bleiben gesperrt
& $pruefe 'Alias-Funktion mit Aufruf'        'PowerShell' ($fn + ' rd { Remove-Item $args }; rd x') 'sperre'
& $pruefe 'Auftrag.ps1 plus echte Funktion'  'PowerShell' ('powershell -File tools\Auftrag.ps1 liste -Rolle QA; ' + $fn + ' rd { 1 }') 'sperre'
& $pruefe 'Funktion in -Command-Text'        'PowerShell' ('powershell -Command "' + $fn + ' rd { 1 }"') 'sperre'
& $pruefe 'Funktion in iex-Text'             'PowerShell' ('iex ''' + $fn + ' rd { 1 }''') 'sperre'
& $pruefe 'Schreiben von Alias-Funktion'     'PowerShell' ('Set-Content a.txt ''' + $fn + ' rd { 1 }''') 'sperre'
# Array-Abflachung (2026-11-20): Paarliste mit genau einem Paar beim Schreiben
$paar1 = '$p = @(@(''a'',''b'')); $t = [IO.File]::ReadAllText("$env:TEMP\x.txt"); foreach ($q in $p) { $t = $t.Replace($q[0], $q[1]) }; [IO.File]::WriteAllText("$env:TEMP\x.txt", $t)'
& $pruefe 'Abflachung: ein Paar @(@(..))'    'PowerShell' $paar1 'sperre'
& $pruefe 'Abflachung: ein Paar @((..))'     'PowerShell' ($paar1.Replace('@(@(''a'',''b''))', '@((''a'',''b''))')) 'sperre'
& $pruefe 'Abflachung: Komma-Schreibweise'   'PowerShell' ($paar1.Replace('@(@(''a'',''b''))', '@(,@(''a'',''b''))')) 'frei'
& $pruefe 'Abflachung: zwei Paare'           'PowerShell' ($paar1.Replace('@(@(''a'',''b''))', '@(@(''a'',''b''),@(''c'',''d''))')) 'frei'
& $pruefe 'Abflachung: nur Lesen'            'PowerShell' '$p = @(@(''a'',''b'')); $p.Count' 'frei'

Write-Output ''
Write-Output ("Ergebnis: " + $ok + " OK, " + $fehler + " Fehler")
if ($fehler -gt 0) { exit 1 }
exit 0
