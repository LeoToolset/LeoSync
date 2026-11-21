#!/usr/bin/env python3
"""LeoSync documentation consistency checker. Python 3.9+, standard library only.

Read-only; never modifies the repository or its coordination files.
"""
from __future__ import annotations
import argparse
import json
import re
import sys
from dataclasses import asdict, dataclass
from pathlib import Path
from urllib.parse import unquote

DOC_VERSION = re.compile(r"\b(?:stand\s*:\s*[^\n]{0,110}?|app-version\s*[^\n]{0,70}?)\b(\d+\.\d+\.\d+)\b", re.I)
DEC_REF = re.compile(r"\bDEC-\d{3,}\b")
DEC_HEADING = re.compile(r"^\s*#{2,6}\s+(DEC-\d{3,})\b", re.I)
TASK_REF = re.compile(r"\bSYNC-\d{8}-\d{3,}\b")
INLINE_LINK = re.compile(r"(?<!!)\[[^\]]+\]\((<?[^)]+>?)\)")
CODE_FENCE = re.compile(r"^\s*(`{3,}|~{3,})")
VERSION_PART = re.compile(r"^VERSION_(MAJOR|MINOR|PATCH)\s*=\s*(\d+)\s*$", re.M)
CHECK_DIRS = ("docs", ".claude", "coordination")
EXTRA_FILES = ("README.md", "CLAUDE.md", "PATCHNOTES.md", "build.md", "development.md")
IGNORE_DIRS = {".git", "archive", ".history", "build", ".gradle", "node_modules", "__pycache__"}
# Historical Claude snapshots are not active documentation.
IGNORE_PATH_PREFIXES = (".claude/backup/",)
# Only the version check is suppressed here; links/DEC references remain checked.
IGNORE_VERSION_FILES = {".claude/ux/navigation.md"}


def is_ignored_path(relative: Path) -> bool:
    path = relative.as_posix()
    return any(path.startswith(prefix) for prefix in IGNORE_PATH_PREFIXES)

@dataclass(frozen=True)
class Finding:
    severity: str
    code: str
    file: str
    line: int
    message: str


def version(root: Path) -> tuple[int, int, int] | None:
    p = root / 'version.properties'
    if not p.is_file():
        return None
    parts = dict((k, int(v)) for k, v in VERSION_PART.findall(p.read_text(encoding='utf-8-sig')))
    if set(parts) != {'MAJOR', 'MINOR', 'PATCH'}:
        return None
    return parts['MAJOR'], parts['MINOR'], parts['PATCH']


def documents(root: Path) -> list[Path]:
    paths = []
    for d in CHECK_DIRS:
        folder = root / d
        if folder.is_dir():
            paths.extend(p for p in folder.rglob('*.md') if not set(p.relative_to(root).parts) & IGNORE_DIRS and not is_ignored_path(p.relative_to(root)))
    paths.extend(root / p for p in EXTRA_FILES if (root / p).is_file())
    # Generated inboxes and indexes are intentionally excluded from source checks.
    return sorted(set(p for p in paths if 'inbox' not in p.relative_to(root).parts and p.name != 'TASK-INDEX.md'))


def text_without_fences(text: str) -> list[str]:
    output = []
    marker = None
    for line in text.splitlines():
        m = CODE_FENCE.match(line)
        if m:
            token = m.group(1)
            if marker is None:
                marker = token
            elif token[0] == marker[0] and len(token) >= len(marker):
                marker = None
            output.append('')
        else:
            output.append('' if marker else line)
    return output


def link_target(raw: str) -> str:
    target = raw.strip().strip('<>')
    if target.startswith('<') and '>' in target:
        target = target[1:target.index('>')]
    else:
        target = target.split(' "', 1)[0].split(" '", 1)[0]
    return unquote(target.split('#', 1)[0].split('?', 1)[0])


def check(root: Path, check_tasks: bool = True) -> tuple[list[Finding], dict]:
    found: list[Finding] = []
    paths = documents(root)
    current = version(root)
    if current is None:
        found.append(Finding('error', 'VERSION_MISSING', 'version.properties', 1, 'VERSION_MAJOR/MINOR/PATCH fehlt oder ist ungueltig'))
    definitions = {}
    decision_file = root / 'docs/DECISIONS.md'
    if not decision_file.is_file():
        found.append(Finding('error', 'DECISIONS_MISSING', 'docs/DECISIONS.md', 1, 'Entscheidungsregister fehlt'))
    else:
        for i, line in enumerate(text_without_fences(decision_file.read_text(encoding='utf-8-sig')), 1):
            m = DEC_HEADING.match(line)
            if m:
                key = m.group(1).upper()
                if key in definitions:
                    found.append(Finding('error', 'DEC_DUPLICATE', 'docs/DECISIONS.md', i, f'{key} mehrfach definiert (erste Definition: Zeile {definitions[key]})'))
                else:
                    definitions[key] = i
    task_files = {}
    task_root = root / 'coordination/tasks'
    if check_tasks and task_root.is_dir():
        for p in task_root.rglob('*.md'):
            if set(p.relative_to(root).parts) & IGNORE_DIRS:
                continue
            m = TASK_REF.search(p.stem)
            if m:
                task_files.setdefault(m.group(), []).append(p.relative_to(root).as_posix())
        for task, locs in sorted(task_files.items()):
            if len(locs) > 1:
                found.append(Finding('error', 'TASK_DUPLICATE', locs[1], 1, f'{task} mehrfach vorhanden: {", ".join(locs)}'))
    doc_ver = str('.'.join(map(str, current))) if current else None
    for p in paths:
        relative = p.relative_to(root).as_posix()
        # Task bodies are deliberately not scanned for back-references; they are historic artifacts.
        is_task = relative.startswith('coordination/tasks/')
        if is_task:
            continue
        try:
            lines = text_without_fences(p.read_text(encoding='utf-8-sig'))
        except (OSError, UnicodeError) as exc:
            found.append(Finding('error', 'READ_ERROR', relative, 1, str(exc)))
            continue
        for lineno, line in enumerate(lines, 1):
            # Skip markdown tables of contents in decisions itself for DEC refs; references in other files checked.
            if p != decision_file:
                for ident in set(DEC_REF.findall(line)):
                    if decision_file.is_file() and ident not in definitions:
                        found.append(Finding('error', 'DEC_UNDEFINED', relative, lineno, f'{ident} hat keine ###-Definition in docs/DECISIONS.md'))
            # Only check task references if task files exist. Historical references may point to archives.
            if task_files and check_tasks and not relative.startswith('coordination/'):
                for ident in set(TASK_REF.findall(line)):
                    if ident not in task_files:
                        found.append(Finding('warning', 'TASK_UNRESOLVED', relative, lineno, f'{ident} nicht in coordination/tasks gefunden (moeglicherweise archiviert)'))
            if current and not is_task and relative not in IGNORE_VERSION_FILES and (p != decision_file or lineno <= 30):
                # Version in explicit 'Stand:' or 'App-Version ...' context, not historical release notes.
                match = DOC_VERSION.search(line)
                if match:
                    specified = tuple(map(int, match.group(1).split('.')))
                    if specified < current:
                        found.append(Finding('warning', 'VERSION_OLD', relative, lineno, f'Dokument nennt {match.group(1)} als Stand; aktuelle App-Version {doc_ver}. Historischer Stand kann beabsichtigt sein.'))
                    elif specified > current:
                        found.append(Finding('warning', 'VERSION_FUTURE', relative, lineno, f'Dokument nennt {match.group(1)}; version.properties ist {doc_ver}'))
            # Explicit Markdown links only, not backticked paths or prose references.
            for lm in INLINE_LINK.finditer(line):
                raw = lm.group(1)
                target = link_target(raw)
                if not target or target.startswith(('/', '\\', '#')) or re.match(r'^[a-z][a-z0-9+.-]*:', target, re.I):
                    continue
                # Windows-local absolute paths aren't portable and aren't documentation links.
                if re.match(r'^[a-z]:[\\/]', target, re.I):
                    continue
                destination = p.parent / target
                try:
                    destination.resolve().relative_to(root.resolve())
                except ValueError:
                    found.append(Finding('warning', 'LINK_OUTSIDE_REPO', relative, lineno, f'Link verlaesst Repository: {target}'))
                    continue
                if not destination.exists():
                    found.append(Finding('error', 'LINK_MISSING', relative, lineno, f'Relativer Markdown-Link fehlt: {target}'))
    found.sort(key=lambda f: (f.file, f.line, f.code, f.message))
    stats = dict(version=doc_ver, scanned_documents=len(paths), defined_decisions=len(definitions), indexed_tasks=len(task_files), errors=sum(f.severity == 'error' for f in found), warnings=sum(f.severity == 'warning' for f in found))
    return found, stats


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description='LeoSync Dokumentations-Konsistenzcheck (nur lesend)')
    parser.add_argument('--root', type=Path, default=Path(__file__).resolve().parent.parent, help='Repository-Wurzel')
    parser.add_argument('--format', choices=('text', 'json'), default='text')
    parser.add_argument('--output', type=Path, help='Optionaler Report-Pfad (ausserhalb coordination)')
    parser.add_argument('--strict', action='store_true', help='Warnungen fuehren ebenfalls zu Exit-Code 1')
    parser.add_argument('--no-tasks', action='store_true', help='Keine Ticket-Pruefung')
    args = parser.parse_args(argv)
    root = args.root.resolve()
    if not (root / 'version.properties').exists() and not (root / 'docs').exists():
        parser.error(f'Kein LeoSync-Repository gefunden unter {root}')
    findings, stats = check(root, check_tasks=not args.no_tasks)
    if args.format == 'json':
        result = json.dumps({'summary': stats, 'findings': [asdict(f) for f in findings]}, ensure_ascii=False, indent=2)
    else:
        messages = [f'{f.severity.upper():7s} {f.file}:{f.line} [{f.code}] {f.message}' for f in findings]
        result = '\n'.join([f'LeoSync Docs-Check | Version: {stats["version"]} | Dateien: {stats["scanned_documents"]} | Entscheidungen: {stats["defined_decisions"]} | Tickets: {stats["indexed_tasks"]}', *messages, f'Ergebnis: {stats["errors"]} Fehler, {stats["warnings"]} Warnungen'])
    if args.output:
        output = args.output.resolve()
        protected = [root / 'coordination', root / 'docs', root / '.claude']
        if any(output == p or p in output.parents for p in protected):
            parser.error('Report darf nicht in coordination/, docs/ oder .claude/ geschrieben werden')
        output.parent.mkdir(parents=True, exist_ok=True)
        output.write_text(result + '\n', encoding='utf-8')
    print(result)
    return 1 if stats['errors'] or (args.strict and stats['warnings']) else 0


if __name__ == '__main__':
    sys.exit(main())
