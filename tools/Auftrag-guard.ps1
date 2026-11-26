# Auftrag-guard.ps1 - PreToolUse-Hook fuer .claude/settings.json (SYNC-20261112-259, -263, -273; Konzept SYNC-20261112-253 Abschnitt 11)
#
# 1. PowerShell-Alias-Falle (CLAUDE.md 1, oberste Regel): Definiert ein PowerShell-Befehl oder eine geschriebene
#    .ps1/.psm1-Datei eine Funktion (function/filter), deren Name ein Alias oder Cmdlet ist, -> Exit 2 (blockiert).
#    Grund: Aliase haben Vorrang vor Funktionen; eine Funktion namens rd und danach "rd $p" ruft Remove-Item auf (Datenverlust).
# 2. coordination/ (tasks/**, inbox/**, TASK-INDEX.md, .history/**, .audit.log, .lock):
#    - Edit, Write, MultiEdit, NotebookEdit auf diese Pfade: Exit 2 (zusaetzlich zu permissions.deny, Stufe 1).
#    - PowerShell, Bash mit Schreibverb auf diese Pfade (ausser Aufrufen von tools\Auftrag.ps1 / Auftrag-Selbsttest.ps1):
#      Rueckfrage an den Benutzer (permissionDecision ask), weil die Erkennung heuristisch ist (Stufe 2).
# 3. Schreiborte (CLAUDE.md 1): Schreiben nur in den freigegebenen Orten ($Orte unten). Ausserhalb -> Rueckfrage (ask).
#    - Edit, Write, MultiEdit, NotebookEdit: Zielpfad.
#    - PowerShell, Bash mit Schreibverb: alle absoluten Pfade im Befehl (Umgebungsvariablen aufgeloest) und das
#      Arbeitsverzeichnis. Nicht als Ziel zaehlen nur Programme (.exe/.bat/.cmd/.com, z. B. adb.exe) und Werte von
#      Zuweisungen an Umgebungsvariablen ($env:JAVA_HOME = '...'). Schreiben im Android-SDK, unter Programme oder
#      Windows fragt also nach. Heuristisch: ein gelesener Pfad ausserhalb kann ebenfalls fragen.
#    Rollengrenzen innerhalb der Orte prueft der Waechter nicht (sie gelten trotzdem, CLAUDE.md 1).
# 4. GitHub-Klon (Veroeffentlichungsordner): kein freigegebener Schreibort, direkte Schreibzugriffe fragen nach (3). Geschrieben
#    wird dort nur ueber tools\sync_github.py; dessen echter Lauf (--ausfuehren) fragt immer beim Benutzer nach.
# Lesen bleibt frei. Ein Fehler im Waechter blockiert nie (Exit 0).
# Grenze: haelt Versehen auf, keine absichtliche Umgehung. Reines ASCII (PowerShell 5.1).
# Selbsttest: tools\Auftrag-guard-Selbsttest.ps1

$ErrorActionPreference = 'Stop'
try {
    $raw = [Console]::In.ReadToEnd()
    if (-not $raw -or -not $raw.Trim()) { exit 0 }
    $j = $raw | ConvertFrom-Json
}
catch { exit 0 }

$Meldung = 'Gesperrt: coordination/ (Auftraege, Index, Posteingaenge, .history, .audit.log, .lock) nur ueber tools\Auftrag.ps1 aendern (CLAUDE.md Abschnitt 10, coordination/README.md Abschnitt 13). Lesen: Auftrag.ps1 liste.'

# Funktionsnamen, die PowerShell schon als Alias oder Cmdlet kennt (Get-Command statt eigener Liste, damit nichts fehlt)
function Get-AliasKonflikt([string]$code) {
    $res = New-Object System.Collections.Generic.List[string]
    if (-not $code -or $code -notmatch '(?i)\b(function|filter)\s') { return , $res }
    foreach ($m in [regex]::Matches($code, '(?i)(?<![\w$.-])(?:function|filter)\s+(?:global:|script:|local:|private:)?([A-Za-z][\w-]*)')) {
        $n = $m.Groups[1].Value
        $a = Get-Alias -Name $n -ErrorAction SilentlyContinue
        if ($a) { [void]$res.Add("$n (Alias fuer $($a.Definition))"); continue }
        if (Get-Command -Name $n -CommandType Cmdlet -ErrorAction SilentlyContinue) { [void]$res.Add("$n (Cmdlet)") }
    }
    return , $res
}
# Text in Anfuehrungszeichen (auch Here-Strings) entfernen: Ein Alias-Name als Suchmuster oder als Text eines Auftrags ist keine Definition.
# Nur sinnvoll, wenn der Text nicht ausgefuehrt wird (siehe Test-AusfuehrtText).
function Remove-AnfuehrungsText([string]$code) {
    return [regex]::Replace($code, '(?s)@''.*?''@|@".*?"@|''[^'']*''|"(?:[^"`]|`.)*"', "''")
}
# Wird Text als Code ausgefuehrt (-Command, iex, Skriptblock aus Text, -EncodedCommand)? Dann bleibt der Text Teil der Pruefung.
function Test-AusfuehrtText([string]$cmd) {
    return [bool]($cmd -match '(?i)(\s-c(ommand)?\s|\s-enc(odedcommand)?\s|\biex\b|Invoke-Expression|\[scriptblock\]|::Create\(|Add-Type\b)')
}
function Stop-AliasKonflikt($treffer) {
    [Console]::Error.WriteLine('Abgelehnt (PowerShell-Alias-Falle, CLAUDE.md 1): Funktionsname belegt: ' + (($treffer | Select-Object -Unique) -join ', ') +
        '. Aliase haben Vorrang vor Funktionen, ein Aufruf fuehrt das Cmdlet aus (z. B. rd = Remove-Item, Datenverlust). ' +
        'Eindeutigen Verb-Nomen-Namen waehlen (z. B. Read-FileText, Set-LsText) oder einen Skriptblock in einer Variablen nutzen ($teil = { ... }; & $teil).')
    exit 2
}
function Send-GuardFrage([string]$grund) {
    $o = [ordered]@{ hookSpecificOutput = [ordered]@{
            hookEventName            = 'PreToolUse'
            permissionDecision       = 'ask'
            permissionDecisionReason = $grund
        }
    }
    Write-Output (ConvertTo-Json $o -Depth 4 -Compress)
    exit 0
}
# Pfad vereinheitlichen: Anfuehrungszeichen weg, / -> \, /c/... -> c:\..., relativ -> absolut, Platzhalter abschneiden
function Resolve-GuardPfad([string]$p, [string]$cwd) {
    $p = $p.Trim().Trim('"', "'").Replace('/', '\')
    if ($p -match '^\\[A-Za-z]\\') { $p = $p.Substring(1, 1) + ':' + $p.Substring(2) }
    $p = ($p -split '[*?]')[0]
    if (-not $p) { return $null }
    try {
        if (-not [IO.Path]::IsPathRooted($p)) { $p = Join-Path $cwd $p }
        return [IO.Path]::GetFullPath($p).TrimEnd('\')
    }
    catch { return $null }
}
function Test-GuardOrt([string]$voll, $liste) {
    foreach ($o in $liste) {
        if ($voll.Equals($o, [StringComparison]::OrdinalIgnoreCase) -or $voll.StartsWith($o + '\', [StringComparison]::OrdinalIgnoreCase)) { return $true }
    }
    return $false
}

try {
    $tool = [string]$j.tool_name
    $ti = $j.tool_input
    $root = Split-Path -Parent $PSScriptRoot
    $base = [IO.Path]::GetFullPath((Join-Path $root 'coordination')).TrimEnd('\')
    $cwd = [string]$j.cwd; if (-not $cwd) { $cwd = $root }

    # Freigegebene Schreiborte (CLAUDE.md 1, Tabelle Schreibrechte; Aenderung nur mit dem Regelwerk)
    $memName = $root -replace '[:\\/]', '-'      # C:\Users\x\Leo\LeoSync -> C--Users-x-Leo-LeoSync (Ordnername von Claude Code)
    $Orte = New-Object System.Collections.Generic.List[string]
    foreach ($o in @(
            $root,                                                                  # Projektordner (Rollengrenzen: CLAUDE.md 1)
            'D:\testsync', 'X:\testsync', 'X:\testfotos',                           # Testordner UX/QA (testfotos: Ziel Foto-Profil)
            (Join-Path $env:LOCALAPPDATA 'LeoSyncTestShare'),                       # venv SMB-Testserver (QA)
            'C:\Users\<Benutzer>\AppData\Local\Temp', (Join-Path $env:LOCALAPPDATA 'Temp'), # Temp fest (TMP kann im Hook auf einen Unterordner zeigen)
            [IO.Path]::GetTempPath(), $env:TMP, $env:TEMP,                          # %TMP% inkl. Scratchpad
            'C:\Users\<Benutzer>\Documents\GitHub\leotoolset.github.io\.claude\tasks.md', # Website-Auftraege (Documentation)
            (Join-Path $env:USERPROFILE ('.claude\projects\' + $memName + '\memory')), # Memory von Claude Code
            (Join-Path $env:USERPROFILE '.claude\plans'))) {                        # Plaene von Claude Code
        if ($o) { try { [void]$Orte.Add([IO.Path]::GetFullPath($o).TrimEnd('\')) } catch {} }
    }
    $OrtHinweis = 'Freigegeben sind: Projektordner, D:\testsync, X:\testsync, X:\testfotos, %LOCALAPPDATA%\LeoSyncTestShare, %TMP%, Website-tasks.md, Memory/Plaene von Claude Code (CLAUDE.md 1). Nur zulassen, wenn der Auftrag diesen Ort wirklich braucht.'

    if (@('Edit', 'Write', 'MultiEdit', 'NotebookEdit') -contains $tool) {
        $p = [string]$ti.file_path
        if (-not $p) { $p = [string]$ti.notebook_path }
        if (-not $p) { exit 0 }
        # 1. Alias-Falle in PowerShell-Dateien (ueberall, auch Scratchpad)
        if ($p -match '(?i)\.psm?1$') {
            $code = [string]$ti.content
            if ($tool -eq 'Edit') { $code = [string]$ti.new_string }
            if ($tool -eq 'MultiEdit' -and $ti.edits) { $code = (@($ti.edits | ForEach-Object { [string]$_.new_string }) -join "`n") }
            $k = Get-AliasKonflikt $code
            if ($k.Count -gt 0) { Stop-AliasKonflikt $k }
        }
        $full = Resolve-GuardPfad $p $cwd
        if (-not $full) { exit 0 }
        # 2. coordination/
        if ($full.StartsWith($base + '\', [StringComparison]::OrdinalIgnoreCase)) {
            $rel = $full.Substring($base.Length + 1)
            if ($rel -match '^(?i)(tasks|inbox|\.history)(\\|$)' -or $rel -match '^(?i)(TASK-INDEX\.md|\.audit\.log|\.lock)$') {
                [Console]::Error.WriteLine($Meldung)
                exit 2
            }
        }
        # 3. Schreiborte
        if (-not (Test-GuardOrt $full $Orte)) {
            Send-GuardFrage ('Schreibzugriff ausserhalb der freigegebenen Orte: ' + $full + '. ' + $OrtHinweis)
        }
        exit 0
    }

    if (@('PowerShell', 'Bash') -contains $tool) {
        $cmd = [string]$ti.command
        if (-not $cmd) { exit 0 }
        # 1. Alias-Falle (nur PowerShell)
        $verben = @(
            '(?i)\b(Set-Content|Add-Content|Out-File|Clear-Content|New-Item|Remove-Item|Move-Item|Copy-Item|Rename-Item|Set-Item|Set-ItemProperty|Clear-Item|Tee-Object|Expand-Archive|Compress-Archive|Export-Csv|Export-Clixml)\b',
            '(?i)(^|[\s;|&(])(sc|ac|ni|ri|rm|rmdir|del|erase|rd|mi|mv|move|cpi|cp|copy|ren|rni|md|mkdir|attrib|icacls|tee|touch|truncate|xcopy|robocopy)(\s|$)',
            '(?i)\[(System\.)?IO\.(File|Directory)\]::(Write\w*|Append\w*|Delete|Move|Copy|Replace|Create\w*|SetAttributes|OpenWrite)',
            '(?i)\.(WriteAllText|WriteAllBytes|WriteAllLines|AppendAllText|MoveTo|CopyTo|Delete)\(',
            '(?i)(\s-OutFile\b|\bsed\s+-i|\bpull\s)',
            '(?<![-0-9=<])>{1,2}(?![&=])'
        )
        $schreibt = $false
        foreach ($v in $verben) { if ($cmd -match $v) { $schreibt = $true; break } }

        # 1. Alias-Falle (nur PowerShell). Fehlalarme (SYNC-20261112-269): Aufrufe von tools\Auftrag.ps1 (Text in -Aufgabe/-Kontext/-Wert)
        #    und reine Lesebefehle (Suchmuster) pruefen nur den Code ausserhalb von Anfuehrungszeichen. Wird der Text ausgefuehrt
        #    (-Command, iex ...) oder schreibt der Befehl, gilt weiter der ganze Befehlstext.
        if ($tool -eq 'PowerShell') {
            $pruef = $cmd
            if (($cmd -match '(?i)Auftrag(-Selbsttest|-guard-Selbsttest)?\.ps1' -or -not $schreibt) -and -not (Test-AusfuehrtText $cmd)) {
                $pruef = Remove-AnfuehrungsText $cmd
            }
            $k = Get-AliasKonflikt $pruef
            if ($k.Count -gt 0) { Stop-AliasKonflikt $k }
        }
        # 4. GitHub-Klon (CLAUDE.md 1, Rolle Release): Der echte Lauf von tools\sync_github.py (--ausfuehren) schreibt in den
        #    Veroeffentlichungsordner. Er fragt immer beim Benutzer nach; der Probelauf (ohne --ausfuehren) aendert nichts und ist frei.
        if ($cmd -match '(?i)sync_github\.py' -and $cmd -match '(?i)--ausf(ue|ü)hren') {
            Send-GuardFrage ('tools\sync_github.py --ausfuehren schreibt in den GitHub-Klon (Veroeffentlichungsordner). Nur zulassen, wenn du genau ' +
                'diesem Probelauf zugestimmt hast (Rolle Release, CLAUDE.md 1).')
        }
        if (-not $schreibt) { exit 0 }

        # 1b. Array-Abflachung (PowerShell, nur schreibende Befehle): @(@('a','b')) mit genau EINEM Paar ergibt zwei Strings
        #     statt eines Paares; ein Ersetzen ueber die Paarliste ersetzt dann einzelne Zeichen (2026-11-20: PreviewScreen.kt und
        #     SyncWorker.kt beschaedigt). Mehrere Paare (@(@('a','b'),@('c','d'))) und die Schreibweise mit fuehrendem Komma sind sicher.
        if ($tool -eq 'PowerShell' -and $cmd -notmatch '(?i)Auftrag(-Selbsttest|-guard-Selbsttest)?\.ps1' -and
            $cmd -match '@\(\s*@?\(\s*(?:''[^'']*''|"[^"]*")\s*,\s*(?:''[^'']*''|"[^"]*")\s*\)\s*\)') {
            [Console]::Error.WriteLine('Abgelehnt (PowerShell-Array-Abflachung, CLAUDE.md 1): @(@(''a'',''b'')) mit nur einem Paar ergibt zwei Zeichenketten ' +
                'statt eines Paares; ein Ersetzen ueber diese Liste ersetzt einzelne Zeichen und beschaedigt die Datei. ' +
                'Das Paar mit fuehrendem Komma uebergeben (@(,@(''a'',''b''))) oder ein Tuple/Hashtable nehmen, oder besser das Edit-Werkzeug nutzen. ' +
                'Vor dem Schreiben den Inhalt lesen und danach das Ergebnis pruefen.')
            exit 2
        }

        # 2. coordination/
        $schutz = '(?i)(coordination[\\/]+(tasks|inbox|\.history)([\\/"''\s]|$)|TASK-INDEX\.md|\.audit\.log|coordination[\\/]+\.lock)'
        if ($cmd -notmatch '(?i)Auftrag(-Selbsttest)?\.ps1' -and $cmd -match $schutz) {
            Send-GuardFrage ('Befehl schreibt moeglicherweise direkt in coordination/. ' + $Meldung)
        }

        # 3. Schreiborte: Zuweisungen an Umgebungsvariablen ($env:JAVA_HOME = '...', $env:Path += ';...') sind kein
        #    Schreibziel und fallen weg; danach Umgebungsvariablen aufloesen und absolute Pfade sammeln
        $t = [regex]::Replace($cmd, '(?i)\$\{?env:[\w()]+\}?\s*[+]?=(?:"[^"]*"|''[^'']*''|[^;\r\n"''])*', ' ')
        #    Argumente von "adb ... shell" laufen auf dem Geraet (z. B. input text "\\server\share" tippt nur Text);
        #    sie fallen bis zum Anweisungsende weg, eine lokale Umleitung (> datei) oder Pipe bleibt erhalten
        $t = [regex]::Replace($t, '(?i)(?<![\w-])shell\s+(?:"[^"]*"|''[^'']*''|[^;\r\n"''>|])*', ' ')
        $t = [regex]::Replace($t,'(?i)\$\{?env:([A-Za-z_][\w()]*)\}?', [Text.RegularExpressions.MatchEvaluator] {
                param($m) $w = [Environment]::GetEnvironmentVariable($m.Groups[1].Value); if ($w) { $w } else { $m.Value } })
        $t = [regex]::Replace($t, '%([A-Za-z_][\w()]*)%', [Text.RegularExpressions.MatchEvaluator] {
                param($m) $w = [Environment]::GetEnvironmentVariable($m.Groups[1].Value); if ($w) { $w } else { $m.Value } })
        $t = [regex]::Replace($t, '(?i)(?<![\w$])(\$HOME\b|~(?=[\\/]))', $env:USERPROFILE.Replace('$', '$$'))
        #    Zusammengesetzte Pfade als Ganzes pruefen (Fehlalarm 2026-11-13: "Join-Path $env:LOCALAPPDATA 'Android\...\adb.exe'"
        #    meldete C:\Users\<Benutzer>\AppData\Local): Join-Path <Basis> <Teil> und "<Basis>" + '<Teil>' werden zu "<Basis>\<Teil>"
        $teilPat = '("[^"]*"|''[^'']*''|[^\s;|(){}"'']+)'
        $t = [regex]::Replace($t, '(?i)\bJoin-Path\s+(?:-Path\s+)?' + $teilPat + '\s+(?:-ChildPath\s+)?' + $teilPat, [Text.RegularExpressions.MatchEvaluator] {
                param($m) '"' + $m.Groups[1].Value.Trim('"', "'").TrimEnd('\', '/') + '\' + $m.Groups[2].Value.Trim('"', "'").TrimStart('\', '/') + '"' })
        $t = [regex]::Replace($t, '(?i)("[A-Za-z]:[\\/][^"]*"|''[A-Za-z]:[\\/][^'']*''|(?<![\w"''$:])[A-Za-z]:[\\/][^\s"'';|<>(){},`+]*)\s*\+\s*("[^"]*"|''[^'']*'')', [Text.RegularExpressions.MatchEvaluator] {
                param($m) '"' + $m.Groups[1].Value.Trim('"', "'").TrimEnd('\', '/') + '\' + $m.Groups[2].Value.Trim('"', "'").TrimStart('\', '/') + '"' })
        #    Text-Argumente von tools\Auftrag.ps1 (-Aufgabe, -Risiken, -Wert ...) sind kein Schreibziel (Fehlalarm 2026-11-13:
        #    Pfad im -Risiken-Text). Nach dem Skriptnamen wird Text in Anfuehrungszeichen bis zum Anweisungsende (; | > Zeilenende)
        #    geleert; Umleitungen und Folgeanweisungen bleiben geprueft. Nicht, wenn Text als Code ausgefuehrt wird.
        if (-not (Test-AusfuehrtText $cmd)) {
            $agRx = [regex]::new('(?i)Auftrag(-Selbsttest)?\.ps1')
            $agTreffer = $agRx.Match($t)
            while ($agTreffer.Success) {
                $agSb = New-Object System.Text.StringBuilder
                $agEnde = $agTreffer.Index + $agTreffer.Length
                $agPos = $agEnde
                $agQuote = [char]0
                while ($agPos -lt $t.Length) {
                    $agZ = $t[$agPos]
                    if ($agQuote -ne [char]0) {
                        if ($agQuote -eq [char]'"' -and $agZ -eq [char]'`') { $agPos += 2; continue }
                        if ($agZ -eq $agQuote) { $agQuote = [char]0; [void]$agSb.Append($agZ) }
                        $agPos++; continue
                    }
                    if ($agZ -eq [char]'"' -or $agZ -eq [char]"'") { $agQuote = $agZ; [void]$agSb.Append($agZ); $agPos++; continue }
                    if ($agZ -eq [char]';' -or $agZ -eq [char]'|' -or $agZ -eq [char]'>' -or $agZ -eq [char]"`n" -or $agZ -eq [char]"`r") { break }
                    [void]$agSb.Append($agZ); $agPos++
                }
                $t = $t.Substring(0, $agEnde) + $agSb.ToString() + $t.Substring([Math]::Min($agPos, $t.Length))
                $agTreffer = $agRx.Match($t, $agEnde + $agSb.Length)
            }
        }
        $start = '(?:[A-Za-z]:[\\/]|\\\\[\w.$-]+\\)'
        $kand = New-Object System.Collections.Generic.List[string]
        $qPat = '(["''])(' + $start + '[^"''\r\n]*)\1'
        foreach ($m in [regex]::Matches($t, $qPat)) { [void]$kand.Add($m.Groups[2].Value) }
        $rest = [regex]::Replace($t, $qPat, ' ')
        foreach ($m in [regex]::Matches($rest, '(?<![\w"''$:])(' + $start + '[^\s"'';|<>(){},`]*)')) { [void]$kand.Add($m.Groups[1].Value) }

        $draussen = New-Object System.Collections.Generic.List[string]
        foreach ($c in $kand) {
            if ($c -match '(?i)\.(exe|bat|cmd|com)$') { continue }
            $full = Resolve-GuardPfad $c $cwd
            if (-not $full) { continue }
            if (-not (Test-GuardOrt $full $Orte) -and -not $draussen.Contains($full)) { [void]$draussen.Add($full) }
        }
        $cwdVoll = Resolve-GuardPfad $cwd $root
        if ($cwdVoll -and -not (Test-GuardOrt $cwdVoll $Orte)) { [void]$draussen.Add('Arbeitsverzeichnis ' + $cwdVoll) }
        if ($draussen.Count -gt 0) {
            Send-GuardFrage ('Befehl schreibt moeglicherweise ausserhalb der freigegebenen Orte: ' + ($draussen -join ', ') + '. ' + $OrtHinweis)
        }
        exit 0
    }
}
catch { exit 0 }
exit 0
