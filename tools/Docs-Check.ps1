# LeoSync Docs-Check, Windows PowerShell 5.1+.
# Default: read-only. -Auftraege: preview. -AuftraegeErstellen: explicitly create via Auftrag.ps1.
param(
    [string]$Root = (Split-Path -Parent $PSScriptRoot),
    [ValidateSet('text', 'json')][string]$Format = 'text',
    [switch]$Strict,
    [switch]$NoTasks,
    [string]$Output,
    [switch]$Auftraege,
    [switch]$AuftraegeErstellen
)
$ErrorActionPreference = 'Stop'
$Root = [IO.Path]::GetFullPath($Root)
if ($Auftraege -and $AuftraegeErstellen) { throw '-Auftraege und -AuftraegeErstellen schliessen sich aus.' }
$command = Get-Command py -ErrorAction SilentlyContinue
if ($command) {
    $executable = 'py'; $prefix = @('-3')
} else {
    $command = Get-Command python -ErrorAction SilentlyContinue
    if (-not $command) { Write-Error 'Python 3 wird benoetigt.'; exit 2 }
    $executable = 'python'; $prefix = @()
}
$checkerScript = Join-Path $PSScriptRoot 'check_docs.py'
$arguments = @($prefix) + @($checkerScript, '--root', $Root, '--format', 'json')
if ($NoTasks) { $arguments += '--no-tasks' }
# Capture JSON as output data, not via disk; retain the check's independent exit code.
$raw = & $executable @arguments
$checkExit = $LASTEXITCODE
if ($checkExit -gt 1) { Write-Error ($raw -join "`n"); exit $checkExit }
try { $report = ($raw -join "`n") | ConvertFrom-Json }
catch { Write-Error "Ungueltiger JSON-Report: $_"; exit 2 }
if ($null -eq $report.summary) { Write-Error 'Report enthaelt keine Zusammenfassung.'; exit 2 }
$findings = @($report.findings)
$checkExit = if ([int]$report.summary.errors -gt 0 -or ($Strict -and [int]$report.summary.warnings -gt 0)) { 1 } else { 0 }

# Preserve the old output semantics, including an optional report file.
if ($Format -eq 'json') {
    $display = $raw -join "`n"
} else {
    $lines = New-Object System.Collections.Generic.List[string]
    [void]$lines.Add(('LeoSync Docs-Check | Version: {0} | Dateien: {1} | Entscheidungen: {2} | Tickets: {3}' -f $report.summary.version, $report.summary.scanned_documents, $report.summary.defined_decisions, $report.summary.indexed_tasks))
    foreach ($f in $findings) { [void]$lines.Add(('{0,-7} {1}:{2} [{3}] {4}' -f ([string]$f.severity).ToUpperInvariant(), $f.file, $f.line, $f.code, $f.message)) }
    [void]$lines.Add(('Ergebnis: {0} Fehler, {1} Warnungen' -f $report.summary.errors, $report.summary.warnings))
    $display = $lines -join "`n"
}
if ($Output) {
    $outFile = [IO.Path]::GetFullPath($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Output))
    foreach ($folder in @('coordination', 'docs', '.claude')) {
        $blocked = [IO.Path]::GetFullPath((Join-Path $Root $folder)).TrimEnd('\', '/')
        if ($outFile.Equals($blocked, [StringComparison]::OrdinalIgnoreCase) -or $outFile.StartsWith($blocked + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) {
            throw 'Report darf nicht in coordination/, docs/ oder .claude/ geschrieben werden.'
        }
    }
    $parent = Split-Path -Parent $outFile
    if (-not (Test-Path -LiteralPath $parent)) { New-Item -ItemType Directory -Path $parent -Force | Out-Null }
    [IO.File]::WriteAllText($outFile, $display + "`n", (New-Object System.Text.UTF8Encoding($false)))
}
Write-Output $display

if (-not ($Auftraege -or $AuftraegeErstellen)) { exit $checkExit }

# Only definite stale-version diagnostics generate suggestions, never LINK/TASK/DEC errors.
# One ticket per target role, with files grouped in the same task.
$groups = @{}
foreach ($f in $findings) {
    if ($f.code -ne 'VERSION_OLD') { continue }
    $path = ([string]$f.file).Replace('\', '/')
    $role = $null
    switch -Regex ($path) {
        '^docs/(ARCHITECTURE|DATA-MODEL|SYNC-ENGINE)\.md$' { $role = 'Architecture'; break }
        '^docs/DECISIONS\.md$' { $role = 'Documentation'; break }
        '^docs/TESTING\.md$' { $role = 'QA & Testing'; break }
        '^docs/hilfe/hilfe-[^/]+\.md$' { $role = 'Documentation'; break }
    }
    if ($role) {
        if (-not $groups.ContainsKey($role)) { $groups[$role] = New-Object System.Collections.Generic.List[string] }
        if (-not $groups[$role].Contains($path)) { [void]$groups[$role].Add($path) }
    }
}
if ($groups.Count -eq 0) { Write-Output 'Auftraege: keine passenden veralteten Dokumente erkannt.'; exit $checkExit }
$auftragScript = Join-Path $Root 'tools/Auftrag.ps1'
if (-not (Test-Path -LiteralPath $auftragScript -PathType Leaf)) { Write-Error "Auftrag.ps1 nicht gefunden: $auftragScript"; exit 2 }
$failed = $false
foreach ($role in @('Architecture', 'Documentation', 'QA & Testing')) {
    if (-not $groups.ContainsKey($role)) { continue }
    $files = @($groups[$role] | Sort-Object)
    $fileText = $files -join ', '
    $versionText = [string]$report.summary.version
    $title = "Dokumentationsstand pruefen $role ($versionText)"
    $taskText = "Dokumentationscheck meldet veraltete explizite Stand-Angaben in: $fileText. Gegen aktuelle Implementierung und Entscheidungen pruefen, historische Versionsangaben erhalten und nur tatsaechlich veraltete Inhalte nachfuehren."
    $expected = "Doku fachlich geprueft und falls noetig aktualisiert; dokumentierte Abweichungen bzw. bewusst historische Staende begruendet."
    # Named splatting is required: an array splat treats '-Rolle' as a
    # positional string instead of binding it as a named PowerShell parameter.
    $auftragParams = @{
        Befehl = 'erstellen'
        Rolle = 'Benutzer'
        An = $role
        Titel = $title
        Prio = @('MEDIUM')
        Aufgabe = $taskText
        Ergebnis = $expected
        Dateien = $fileText
        Uebergabegrund = 'Automatischer Docs-Check: explizite Versionswarnung'
        WhatIf = (-not $AuftraegeErstellen)
    }
    Write-Output ("`nAuftrag fuer {0}: {1}" -f $role, $fileText)
    # Duplicate detection remains in Auftrag.ps1; never pass -Trotzdem.
    # Auftrag.ps1 uses exit codes; do not retry failed creation automatically.
    $global:LASTEXITCODE = 0
    try {
        & $auftragScript @auftragParams
        $createExit = $LASTEXITCODE
        if ($createExit -ne 0) {
            $failed = $true
            Write-Warning "Auftrag.ps1 meldete Exit-Code $createExit fuer $role. Keine automatische Wiederholung oder Umgehung."
        }
    }
    catch {
        $failed = $true
        Write-Warning "Auftrag.ps1 konnte fuer $role nicht ausgefuehrt werden: $_"
    }
}
if ($failed) { exit 3 }
exit $checkExit
