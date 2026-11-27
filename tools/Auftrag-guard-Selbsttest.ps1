# Auftrag-guard-Selbsttest.ps1 - prueft tools\Auftrag-guard.ps1 mit simulierten Hook-Eingaben (SYNC-20261112-273)
# Aufruf: powershell -NoProfile -ExecutionPolicy Bypass -File tools\Auftrag-guard-Selbsttest.ps1
# Schreibt nur Kettenmarkierungen in einen eigenen Ordner unter tmp\ ($env:LEO_KETTE_DIR; eine echte Kette bleibt
# unberuehrt und verfaelscht die Faelle nicht); jeder Fall startet den Waechter mit einer JSON-Eingabe und vergleicht:
#   frei = Exit 0 ohne Ausgabe, frage = Rueckfrage (ask), sperre = Exit 2. Reines ASCII (PowerShell 5.1).

$guard = Join-Path $PSScriptRoot 'Auftrag-guard.ps1'
$root = Split-Path -Parent $PSScriptRoot
$kd = Join-Path $root ('tmp\guard-selbsttest-kette-' + (Get-Date -Format 'yyyyMMdd-HHmmss'))
[void](New-Item -ItemType Directory -Force -Path $kd)
$env:LEO_KETTE_DIR = $kd
$km = Join-Path $kd 'aktiv.json'
$tmp = [IO.Path]::GetTempPath().TrimEnd('\')
$prof = $env:USERPROFILE
$mem = Join-Path $prof ('.claude\projects\' + ($root -replace '[:\\/]', '-') + '\memory')
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
$fn = 'func' + 'tion'          # Schluesselwort zerlegt, damit der Waechter diese Datei nicht selbst sperrt
$ok = 0; $fehler = 0

$pruefe = {
    param([string]$name, [string]$tool, [string]$wert, [string]$erwartet, [string]$cwd, [hashtable]$extra)
    if (-not $cwd) { $cwd = $root }
    $ti = @{}
    if ($tool -eq 'PowerShell' -or $tool -eq 'Bash') { $ti.command = $wert } elseif ($wert) { $ti.file_path = $wert; $ti.content = 'x' }
    if ($extra) { foreach ($k in $extra.Keys) { $ti[$k] = $extra[$k] } }
    $json = ConvertTo-Json @{ tool_name = $tool; tool_input = $ti; cwd = $cwd } -Depth 4 -Compress
    # Nicht-ASCII als \uXXXX (gueltiges JSON): die Pipe an powershell.exe kodiert in PS 5.1 sonst zu '?'
    $json = [regex]::Replace($json, '[^\x00-\x7F]', { param($m) '\u{0:x4}' -f [int][char]$m.Value })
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
& $pruefe 'Write D:\anderes'                 'Write' 'D:\anderes\a.txt' 'frage'
& $pruefe 'Write /c/-Pfad ausserhalb'        'Write' '/c/Users/<Benutzer>/Neu/a.txt' 'frage'
& $pruefe 'Write coordination/tasks'         'Write' (Join-Path $root 'coordination\tasks\OPEN\x.md') 'sperre'
$altTmp = $env:TMP; $altTemp = $env:TEMP
$env:TMP = Join-Path $altTmp 'claude\sitzung'; $env:TEMP = $env:TMP      # wie im Hook: TMP zeigt auf einen Unterordner
& $pruefe 'Temp fest, TMP=Unterordner'       'Write' 'C:\Users\<Benutzer>\AppData\Local\Temp\a\b.txt' 'frei'
& $pruefe 'Temp per Shell, TMP=Unterordner'  'PowerShell' 'New-Item -ItemType Directory C:\Users\<Benutzer>\AppData\Local\Temp\neu' 'frei'
& $pruefe 'LOCALAPPDATA\Temp-alt'            'Write' 'C:\Users\<Benutzer>\AppData\Local\Temp-alt\a.txt' 'frage'
$env:TMP = $altTmp; $env:TEMP = $altTemp
& $pruefe 'Write .ps1 in %TMP% (Virenschutz)' 'Write' (Join-Path $tmp 'a.ps1') 'sperre'

# GitHub-Klon (Rolle Release): nur ueber tools\sync_github.py, der echte Lauf fragt immer
& $pruefe 'Write im GitHub-Klon'             'Write' (Join-Path $prof 'Documents\GitHub\LeoSync\README.md') 'frage'
& $pruefe 'Copy-Item in den GitHub-Klon'     'PowerShell' ('Copy-Item README.md "' + (Join-Path $prof 'Documents\GitHub\LeoSync\README.md') + '"') 'frage'
& $pruefe 'sync_github Probelauf'            'PowerShell' 'python tools\sync_github.py' 'frei'
& $pruefe 'sync_github --ausfuehren'         'PowerShell' 'python tools\sync_github.py --ausfuehren --ja' 'frage'
& $pruefe 'sync_github --ausfuehren (Bash)'  'Bash' 'python tools/sync_github.py --ausfuehren --ja' 'frage'
& $pruefe 'sync_github --ausf(Umlaut)hren'   'PowerShell' ('python tools\sync_github.py --ausf' + [char]0xFC + 'hren --ja') 'frage'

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
& $pruefe 'input tap ohne Vermerk (Navigation)' 'PowerShell' ('& "' + $adb + '" shell input tap 540 300') 'sperre'
& $pruefe 'input tap mit # manuell'          'PowerShell' ('& "' + $adb + '" shell input tap 540 300  # manuell: Weg fehlt') 'frei'
& $pruefe 'input tap in Bash ohne Vermerk'   'Bash' 'adb shell input tap 1 2' 'sperre'
& $pruefe 'navigiere.ps1 aufrufen'           'PowerShell' 'powershell -NoProfile -ExecutionPolicy Bypass -File tools\navigiere.ps1 -Ziel Verlauf' 'frei'
& $pruefe 'uiautomator dump frei'            'PowerShell' ('& "' + $adb + '" shell uiautomator dump /sdcard/x.xml') 'frei'
& $pruefe 'Temp: Write Skript (.ps1)'        'Write' ($tmp + '\x.ps1') 'sperre'
& $pruefe 'Temp: Write Python (.py)'         'Write' ($tmp + '\a\b.py') 'sperre'
& $pruefe 'Temp: Write Datendatei frei'      'Write' ($tmp + '\eingabe.md') 'frei'
& $pruefe 'Projekt-tmp: Write Skript frei'   'Write' ($root + '\tmp\x.ps1') 'frei'
& $pruefe 'Temp: python Skript ausfuehren'   'PowerShell' ('python "' + $tmp + '\x.py"') 'sperre'
& $pruefe 'Temp: -File $env:TMP\x.ps1'       'PowerShell' 'powershell -NoProfile -File $env:TMP\x.ps1' 'sperre'
& $pruefe 'Temp: Bash /c/.../Temp/x.py'      'Bash' ('python /' + $tmp.Substring(0, 1).ToLower() + $tmp.Substring(2).Replace('\', '/') + '/x.py') 'sperre'
& $pruefe 'Temp: Eingabedatei fuer Auftrag'  'PowerShell' ('powershell -NoProfile -File tools\Auftrag.ps1 liste -Eingabe "' + $tmp + '\a.md"') 'frei'
# Fehlalarm 2026-11-13: zusammengesetzte Pfade (Join-Path, Verkettung) als Ganzes pruefen
& $pruefe 'Join-Path adb + pull Scratchpad'  'PowerShell' ('$adb = Join-Path $env:LOCALAPPDATA ''Android\Sdk\platform-tools\adb.exe''; $sp=''C:\Users\<Benutzer>\AppData\Local\Temp\claude\x\scratchpad''' + "`n" + '& $adb -s emulator-5556 shell screencap -p /sdcard/s.png; & $adb -s emulator-5556 pull /sdcard/s.png "$sp\s1.png" | Out-Null') 'frei'
& $pruefe 'Verkettung adb.exe + pull'        'PowerShell' ('$a = $env:LOCALAPPDATA + ''\Android\Sdk\platform-tools\adb.exe''; & $a pull /sdcard/a.png .claude\AppScreenshots\a.png') 'frei'
& $pruefe 'Join-Path Ziel LeoTestShare'      'PowerShell' 'New-Item -ItemType Directory (Join-Path $env:LOCALAPPDATA ''LeoTestShare\venv'')' 'frei'
& $pruefe 'Join-Path Ziel ausserhalb'        'PowerShell' 'Copy-Item a.txt (Join-Path $env:LOCALAPPDATA ''Anderes\a.txt'')' 'frage'
& $pruefe 'Join-Path -Path -ChildPath'       'PowerShell' 'Copy-Item a.txt (Join-Path -Path $env:USERPROFILE -ChildPath ''Desktop\a.txt'')' 'frage'
& $pruefe 'Verkettung Ziel ausserhalb'       'PowerShell' 'New-Item -ItemType Directory ($env:LOCALAPPDATA + ''\Anderes'')' 'frage'
& $pruefe 'JAVA_HOME + gradlew'              'PowerShell' '$env:JAVA_HOME = ''C:\Program Files\Android\Android Studio\jbr''; .\gradlew.bat assembleDebug *> $null' 'frei'
& $pruefe 'WriteAllText $env:TEMP'           'PowerShell' '[IO.File]::WriteAllText("$env:TEMP\x.txt", ''a'', [Text.UTF8Encoding]::new($false))' 'frei'
& $pruefe 'WriteAllText %USERPROFILE%'       'PowerShell' '[IO.File]::WriteAllText("$env:USERPROFILE\x.txt", ''a'')' 'frage'
& $pruefe 'New-Item ~\Desktop'               'PowerShell' 'New-Item ~\Desktop\x.txt' 'frage'
& $pruefe 'venv LeoTestShare (gemeinsam)'    'PowerShell' 'New-Item -ItemType Directory "$env:LOCALAPPDATA\LeoTestShare\venv"' 'frei'
& $pruefe 'Write venv LeoTestShare'          'Write' (Join-Path $env:LOCALAPPDATA 'LeoTestShare\venv\pyvenv.cfg') 'frei'
# Produkteigene venvs (Uebergang, z. B. <Produkt>TestShare) nur, wenn der Waechter dieses Produkts sie in $Orte fuehrt
foreach ($m in [regex]::Matches([IO.File]::ReadAllText($guard), "Join-Path \`$env:LOCALAPPDATA '(\w+TestShare)'")) {
    $v = $m.Groups[1].Value
    if ($v -ne 'LeoTestShare') { & $pruefe ('venv ' + $v + ' (produkteigen, Uebergang)') 'PowerShell' ('New-Item -ItemType Directory "$env:LOCALAPPDATA\' + $v + '\venv"') 'frei' }
}
& $pruefe 'venv fremdes TestShare'           'PowerShell' 'New-Item -ItemType Directory "$env:LOCALAPPDATA\GibtsNichtTestShare\venv"' 'frage'
& $pruefe 'LOCALAPPDATA sonst'               'PowerShell' 'New-Item -ItemType Directory "$env:LOCALAPPDATA\Anderes"' 'frage'
# Testordner UX/QA, gemeinsam fuer alle Produkte: je Produkt nur der eigene Unterordner <Ordner>\<Projektordner>.
# Gibt ein Waechter den ganzen Ordner frei (Uebergang bis zum Umzug), sind fremde Unterordner dort ebenfalls frei.
$gtext = [IO.File]::ReadAllText($guard)
$produkt = Split-Path -Leaf $root
foreach ($basis in @('D:\testsync', 'X:\testsync', 'X:\testfotos')) {
    $fremd = 'frage'; if ($gtext -match ("'" + [regex]::Escape($basis) + "'\s*[,)]")) { $fremd = 'frei' }
    & $pruefe ('Write ' + $basis + '\<Produkt>')              'Write' ($basis + '\' + $produkt + '\a.txt') 'frei'
    & $pruefe ('New-Item ' + $basis + '\<Produkt>')           'PowerShell' ('New-Item -ItemType Directory ' + $basis + '\' + $produkt) 'frei'
    & $pruefe ('Copy-Item nach ' + $basis + '\<Produkt>\..')  'PowerShell' ('Copy-Item a.txt ' + $basis + '\' + $produkt + '\2026\a.txt') 'frei'
    & $pruefe ('Remove-Item ' + $basis + '\<Produkt>\*.jpg')  'PowerShell' ('Remove-Item ' + $basis + '\' + $produkt + '\2026\11\QA307_*.jpg') 'frei'
    & $pruefe ('Write ' + $basis + '\<fremdes Produkt>')      'Write' ($basis + '\FremdesProdukt\a.txt') $fremd
    & $pruefe ('Remove-Item ' + $basis + '\* (ganzer Ordner)') 'PowerShell' ('Remove-Item ' + $basis + '\*') $fremd
}
& $pruefe 'Copy-Item nach X:\anderes'        'PowerShell' 'Copy-Item a.txt X:\anderes\a.txt' 'frage'
& $pruefe 'Remove-Item mit Platzhalter'      'PowerShell' ('Remove-Item D:\testsync\' + $produkt + '\*.tmp') 'frei'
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

# 7. DECISIONS nur ueber decisions.py (Benutzerentscheid 2026-11-27)
& $pruefe 'DEC: Edit docs\DECISIONS.md'      'Edit' (Join-Path $root 'docs\DECISIONS.md') 'sperre'
& $pruefe 'DEC: Write DECISIONS-intern.md'   'Write' (Join-Path $root 'docs\intern\DECISIONS-intern.md') 'sperre'
& $pruefe 'DEC: Write Kopie in tmp'          'Write' (Join-Path $root 'tmp\a\DECISIONS.md') 'sperre'
& $pruefe 'DEC: Write aehnlicher Name frei'  'Write' (Join-Path $root 'docs\DECISIONS-Notiz.txt') 'frei'
& $pruefe 'DEC: PS Set-Content'              'PowerShell' 'Set-Content docs\DECISIONS.md x' 'sperre'
& $pruefe 'DEC: PS WriteAllText'             'PowerShell' ('[IO.File]::WriteAllText("' + $root + '\docs\DECISIONS.md", $t)') 'sperre'
& $pruefe 'DEC: PS Umleitung'                'PowerShell' 'Get-Content a.md > docs/DECISIONS.md' 'sperre'
& $pruefe 'DEC: PS Copy-Item'                'PowerShell' 'Copy-Item x.md docs\DECISIONS.md -Force' 'sperre'
& $pruefe 'DEC: Bash sed -i'                 'Bash' 'sed -i s/a/b/ docs/DECISIONS.md' 'sperre'
& $pruefe 'DEC: python -c open w'            'PowerShell' 'python -c "open(''docs/DECISIONS.md'',''w'').write(''x'')"' 'sperre'
& $pruefe 'DEC: decisions.py mit Umleitung'  'PowerShell' 'python tools\decisions.py zeigen DEC-001 > docs\DECISIONS.md' 'sperre'
& $pruefe 'DEC: decisions.py; Set-Content'   'PowerShell' 'python tools\decisions.py check; Set-Content "docs\DECISIONS.md" x' 'sperre'
& $pruefe 'DEC: Lesen frei'                  'PowerShell' 'Get-Content docs\DECISIONS.md -Encoding UTF8 | Select-String Wegnetz' 'frei'
& $pruefe 'DEC: decisions.py Text frei'      'PowerShell' 'python tools\decisions.py risiko --text "Copy-Item auf DECISIONS.md > x verboten" 2>&1' 'frei'
& $pruefe 'DEC: Auftrag.ps1 Text frei'       'PowerShell' 'powershell -NoProfile -File tools\Auftrag.ps1 aendern -Rolle PM -Id 1 -Wert "DECISIONS.md: Punkt -> erledigt, Set-Content gesperrt"' 'frei'
& $pruefe 'DEC: Selbsttest decisions frei'   'PowerShell' 'python tools\decisions-Selbsttest.py | Select-String -NotMatch OK' 'frei'

# 8. Kettenmodus (Leo DEC-034): Markierung von tools\Kette.ps1 im eigenen Ordner ($env:LEO_KETTE_DIR)
$setzeMarke = { param([double]$h) [IO.File]::WriteAllText($km, ('{"Id":"K-20261127-99","Start":"Leo:PK","Glieder":"","Beginn":"x","Ablauf":"' + [DateTime]::UtcNow.AddHours($h).ToString('o') + '"}')) }
$fremdOrt = Join-Path (Split-Path -Parent (Split-Path -Parent $root)) 'kette-selbsttest-fremd\a.md'
& $pruefe 'Kette aus: AskUserQuestion frei'          'AskUserQuestion' '' 'frei' '' @{ questions = @() }
& $pruefe 'Kette aus: wrap_up mit ask frei'          'mcp__ccd_turn__wrap_up' '' 'frei' '' @{ recap = 'x'; ask = 'Weiter?' }
& $pruefe 'Kette aus: Shell ohne timeout frei'       'PowerShell' 'Get-ChildItem' 'frei'
& $setzeMarke 2
& $pruefe 'Kette: PowerShell ohne timeout sperre'    'PowerShell' 'Get-ChildItem' 'sperre'
& $pruefe 'Kette: Bash ohne timeout sperre'          'Bash' 'ls' 'sperre'
& $pruefe 'Kette: PowerShell mit timeout frei'       'PowerShell' 'Get-ChildItem' 'frei' '' @{ timeout = 60000 }
& $pruefe 'Kette: run_in_background frei'            'PowerShell' 'Get-ChildItem' 'frei' '' @{ run_in_background = $true }
& $pruefe 'Kette: AskUserQuestion sperre'            'AskUserQuestion' '' 'sperre' '' @{ questions = @() }
& $pruefe 'Kette: wrap_up mit ask sperre'            'mcp__ccd_turn__wrap_up' '' 'sperre' '' @{ recap = 'x'; ask = 'Weiter?' }
& $pruefe 'Kette: wrap_up mit actions sperre'        'mcp__ccd_turn__wrap_up' '' 'sperre' '' @{ recap = 'x'; actions = @(@{ label = 'Ja' }) }
& $pruefe 'Kette: wrap_up nur recap frei'            'mcp__ccd_turn__wrap_up' '' 'frei' '' @{ recap = 'x' }
& $pruefe 'Kette: Write im Projekt frei'             'Write' (Join-Path $root 'docs\x.md') 'frei'
& $pruefe 'Kette: Write fremder Ort sperre statt frage' 'Write' $fremdOrt 'sperre'
& $pruefe 'Kette: sync_github --ausfuehren sperre'   'PowerShell' 'python tools\sync_github.py --ausfuehren --ja' 'sperre' '' @{ timeout = 60000 }
& $pruefe 'Kette: Alias-Falle weiter sperre'         'PowerShell' ($fn + ' rd { 1 }; rd x') 'sperre' '' @{ timeout = 60000 }
& $setzeMarke -1
& $pruefe 'Kette abgelaufen: Shell ohne timeout frei' 'PowerShell' 'Get-ChildItem' 'frei'
& $pruefe 'Kette abgelaufen: AskUserQuestion frei'    'AskUserQuestion' '' 'frei' '' @{ questions = @() }
& $pruefe 'Kette abgelaufen: fremder Ort frage'       'Write' $fremdOrt 'frage'
& $setzeMarke 48
& $pruefe 'Kette mit Ablauf ueber 12 h ungueltig: frei' 'PowerShell' 'Get-ChildItem' 'frei'
[IO.File]::WriteAllText($km, 'kein json')
& $pruefe 'Kette: kaputte Markierung blockiert nie'  'PowerShell' 'Get-ChildItem' 'frei'
Remove-Item -LiteralPath $km -Force

Write-Output ''
Write-Output ("Ergebnis: " + $ok + " OK, " + $fehler + " Fehler")
if ($fehler -gt 0) { exit 1 }
exit 0
