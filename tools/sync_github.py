#!/usr/bin/env python3
"""sync_github.py - spiegelt den Arbeitsordner (Leo\\LeoSync) in den lokalen GitHub-Klon von LeoSync und bereinigt dabei
nur die Kopie (DEC-293, DEC-298; Nachfolger des entfernten tools\\Veroeffentlichen.ps1, Vorlage: STEFFLIX sync_github.py).

Nur die Rolle Release und nur nach ausdrücklicher Freigabe des Benutzers. Kein Git nötig; committet und gepusht
wird ausschliesslich vom Inhaber.

Aufruf (Projektwurzel):
  python tools\\sync_github.py                 Probelauf: zeigt, was kopiert, ersetzt, gelöscht würde (ändert nichts)
  python tools\\sync_github.py --ausfuehren    ausführen, fragt vorher nach ("ja")
       [--ja]                    Bestätigung schon gegeben (der Benutzer hat genau diesem Probelauf im Chat zugestimmt)
       [--viele-loeschen-ok]     nötig bei mehr als 20 Löschungen bzw. mehr als 10 % der Zieldateien
       [--ziel PFAD]             Zielordner (Standard: %USERPROFILE%\\Documents\\GitHub\\LeoSync oder
                                 Umgebungsvariable LEOSYNC_GITHUB_DIR)
       [--quelle PFAD]           Arbeitsordner (Standard: eine Ebene über diesem Skript)
       [--zeige-bereinigt]       bereinigte Stellen vorher/nachher zeigen (nur im Probelauf, nur lokal)
       [--erzwingen [PFAD ...]]  vorhandene Dateien im Ziel auch bei gleichem Inhalt ersetzen (ohne PFAD alle,
                                 sonst nur darunter, z. B. --erzwingen docs/ .claude/)
       [--protokoll DATEI]       Protokolldatei (Standard: %TEMP%\\LeoSync-sync_github_<Zeit>.log; nie im Klon)

Regeln:
  - Übertragen wird jede Datei, die die .gitignore des Projekts nicht ausschliesst (eigene Auswertung: Kommentare,
    !-Ausnahmen, Ordnerregeln mit /, verankerte Pfade, *, ?, [..], **). Die .gitignore selbst wird übertragen.
  - Kopiert wird nur bei anderem Inhalt (Grösse, dann SHA-256), damit GitHub Desktop nur echte Änderungen zeigt.
  - Im Ziel werden Dateien und leere Ordner gelöscht, die es im Projekt nicht (mehr) gibt.
  - Nie angefasst: .git (auch nicht oberhalb), im Ziel laut .gitignore ignorierte Dateien (z. B. keystore/,
    local.properties, build/), eine .gitattributes, die nur im Klon liegt, alles ausserhalb des Zielordners. Verknüpfungen (Junction, symbolischer Link)
    werden weder verfolgt noch übertragen.
  - Sperrliste unabhängig von der .gitignore (Schlüssel, Pakete, persönliche Exporte): würde eine solche Datei
    übertragen, bricht das Skript ab, bevor etwas geändert wird.
  - Bereinigung nur in der Kopie, die Originale bleiben unverändert: der Windows-Benutzername (%USERNAME% und Name
    des Profilordners) wird zu <Benutzer>; dazu die Regeln aus tools/sync_github_regeln.txt (Zeile entfernen,
    Begriff ersetzen, verbotener Begriff; dort steht u. a. der SMB-Kontoname -> <Konto>). Diese Datei wird nie
    übertragen; fehlt sie oder enthält sie keine Regel, wird nicht gespiegelt. Es bleiben (DEC-293): das öffentliche
    Testpasswort der lokalen Testumgebung, private Heimnetz-Adressen und der Klarname.
  - Zusätzlich im Doku-Bereich (docs/, .claude/, coordination/ und Textdateien in der Wurzel wie *.md): IP-Adressen
    -> <IP> (ausser Beispiel- und Dokumentationsadressen, siehe IP_BEISPIEL), GUIDs -> <GUID>, MAC-Adressen -> <MAC>,
    E-Mail-Adressen -> <E-Mail> (ausser der öffentlichen Kontaktadresse und Beispiel-Domains). Programmcode (app/,
    tools/, Gradle) wird davon nicht verändert, damit das veröffentlichte Projekt baubar bleibt.
  - Ist eine Datei gerade gesperrt (z. B. weil der Virenscanner sie prüft), wird der Zugriff wiederholt: insgesamt
    6 Versuche im Abstand von 1 Sekunde. Bleibt die Sperre, bricht das Skript ab.
  - Zwischendateien (*.sync-tmp), die ein abgebrochener Lauf im Ziel hinterlassen hat, stehen als Löschung im Plan
    und werden vor dem Kopieren entfernt; der nächste Lauf setzt so fort.
  - Danach wird der bereinigte Inhalt erneut geprüft (auch Binärdateien und Dateinamen); bleibt etwas übrig, bricht
    das Skript vor jeder Änderung ab. Regeln, die in keiner Datei greifen, ergeben eine Warnung.
  - Dateien, die im Klon von Git verfolgt werden, obwohl die .gitignore sie ausschliesst (früher einmal committet),
    werden im Klon gelöscht, damit der Inhaber die Löschung committen kann. Ausnahme: Treffer der Sperrliste
    (Schlüssel usw.) werden nie gelöscht, sondern als Warnung gemeldet.
Exit: 0 = in Ordnung (bzw. nichts zu tun), 1 = Abbruch/Fehler, 2 = Bestätigung fehlt.
"""
import argparse
import datetime
import hashlib
import os
import re
import shutil
import stat
import sys
import tempfile
import time

HERE = os.path.dirname(os.path.abspath(__file__))
DEFAULT_SOURCE = os.path.normpath(os.path.join(HERE, ".."))
RULES_FILE = "tools/sync_github_regeln.txt"

# Geheime und persönliche Dateien (gitignore-Muster): nie übertragen, auch wenn die .gitignore sie nicht ausschliesst
SPERRLISTE = [
    "keystore/", "keystore.properties", "local.properties", "*.jks", "*.keystore", "*.pfx", "*.p12", "*.pem",
    "*.apk", "*.aab",
    ".claude/AppScreenshots/", ".claude/backup/", "coordination/archive/", "coordination/.history/", "coordination/.lock",
    "LeoSync-Verlauf_*.txt", "LeoSync-Sicherung_*", "LeoSync-Backup_*",
    "sync_github_regeln*.txt",
]
# Dateien, die nur im Klon liegen und dort bleiben (Git-Einstellungen des Klons, z. B. Zeilenenden); klein geschrieben
ZIEL_BEHALTEN = (".gitattributes",)
MAX_TEXT = 5 * 1024 * 1024     # grössere Dateien werden nicht bereinigt, nur durchsucht
# Doku-Bereich: hier werden zusätzlich IP-Adressen, GUIDs, MAC- und E-Mail-Adressen ersetzt
DOKU_PREFIXES = (".claude/", "docs/", "coordination/")
DOKU_ROOT_EXT = (".md", ".txt")
# Beispiel- und Dokumentationsadressen bleiben lesbar (wie tools/check-public-data.ps1): Loopback, RFC 5737,
# die Beispielbereiche der App und der Hilfe, der Host-Alias des Android-Emulators
IP_BEISPIEL = ("127.", "192.0.2.", "198.51.100.", "203.0.113.", "192.168.1.", "192.168.0.", "10.0.0.")
IP_BEISPIEL_GENAU = ("0.0.0.0", "10.0.2.2", "255.255.255.255")
MAIL_ERLAUBT = ("leotools@protonmail.com",)
MAIL_DOMAINS = ("example.com", "example.org", "example.net", "anthropic.com")
_OCTET = r"(?:25[0-5]|2[0-4]\d|1?\d?\d)"
IPV4 = re.compile(r"(?<![\w.])" + _OCTET + r"(?:\." + _OCTET + r"){3}(?![\w]|\.\d)")
VERSION_BEFORE = re.compile(r"(?i)(?:version|smbj|gradle|agp|\bv)\W{0,3}$")
GUID = re.compile(r"(?i)(?<![0-9a-f\-])[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}(?![0-9a-f\-])")
MAC = re.compile(r"(?<![0-9A-Fa-f:\-])(?:[0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}(?![0-9A-Fa-f:\-])")
MAIL = re.compile(r"(?<![\w.+\-@])[A-Za-z0-9][A-Za-z0-9._%+\-]*@(?:[A-Za-z0-9\-]+\.)+[A-Za-z]{2,}(?![\w\-])")


def is_doku(rel):
    low = rel.replace("\\", "/").lower()
    if any(low.startswith(p) for p in DOKU_PREFIXES):
        return True
    return "/" not in low and low.endswith(DOKU_ROOT_EXT)
FILE_ATTRIBUTE_REPARSE_POINT = 0x400
TMP_SUFFIX = ".sync-tmp"   # Zwischendatei neben der Zieldatei
MANY_DELETES = 20
MANY_DELETES_SHARE = 0.10
LOCK_TRIES = 6             # Versuche bei gesperrter Datei (Virenscanner prüft frisch geschriebene Dateien kurz)
LOCK_WAIT_SECONDS = 1.0

LOG = []


def out(s=""):
    sys.stdout.write(s + "\n")
    LOG.append(s)


# ---------------------------------------------------------------- .gitignore
class Rule:
    def __init__(self, pattern, negate, dir_only, anchored, regex):
        self.pattern, self.negate, self.dir_only, self.anchored, self.regex = pattern, negate, dir_only, anchored, regex


def glob_to_regex(pat):
    """gitignore-Muster (ohne führenden / und ohne abschliessenden /) als regulärer Ausdruck über den Pfad."""
    i, n, res = 0, len(pat), ""
    while i < n:
        c = pat[i]
        if pat.startswith("**/", i):
            res += "(?:.*/)?"
            i += 3
        elif pat.startswith("/**", i) and i + 3 == n:
            res += "/.*"
            i += 3
        elif pat.startswith("**", i):
            res += ".*"
            i += 2
        elif c == "*":
            res += "[^/]*"
            i += 1
        elif c == "?":
            res += "[^/]"
            i += 1
        elif c == "[":
            j = pat.find("]", i + 1)
            if j < 0:
                res += re.escape(c)
                i += 1
            else:
                inner = pat[i + 1:j]
                if inner.startswith("!"):
                    inner = "^" + inner[1:]
                res += "[" + inner.replace("\\", "\\\\") + "]"
                i = j + 1
        elif c == "\\" and i + 1 < n:
            res += re.escape(pat[i + 1])
            i += 2
        else:
            res += re.escape(c)
            i += 1
    return res


def parse_rules(lines):
    rules = []
    for raw in lines:
        line = raw.rstrip("\n").rstrip("\r")
        # Abschliessende Leerzeichen entfernen, ausser mit \ geschützt
        while line.endswith(" ") and not line.endswith("\\ "):
            line = line[:-1]
        if not line or line.startswith("#"):
            continue
        negate = False
        if line.startswith("!"):
            negate, line = True, line[1:]
        elif line.startswith("\\!") or line.startswith("\\#"):
            line = line[1:]
        dir_only = line.endswith("/")
        line = line.rstrip("/")
        if not line:
            continue
        anchored = "/" in line
        line = line.lstrip("/")
        regex = re.compile("^" + glob_to_regex(line) + "$", re.IGNORECASE)   # Windows: ohne Gross/Klein
        rules.append(Rule(line, negate, dir_only, anchored, regex))
    return rules


def rule_matches(rule, rel, is_dir):
    if rule.dir_only and not is_dir:
        return False
    target = rel if rule.anchored else rel.rsplit("/", 1)[-1]
    return bool(rule.regex.match(target))


def ignored(rules, rel, is_dir):
    """Letzte passende Regel entscheidet (wie Git). rel: relativer Pfad mit /."""
    result = False
    for r in rules:
        if rule_matches(r, rel, is_dir):
            result = not r.negate
    return result


def ignored_with_parents(rules, rel, is_dir):
    """Ist ein Elternordner ignoriert, ist alles darunter ignoriert (Git schliesst es nie wieder ein)."""
    parts = rel.split("/")
    for k in range(1, len(parts)):
        if ignored(rules, "/".join(parts[:k]), True):
            return True
    return ignored(rules, rel, is_dir)


# ---------------------------------------------------------------- Dateisystem
def is_link(path):
    try:
        st = os.lstat(path)
    except OSError:
        return False
    if stat.S_ISLNK(st.st_mode):
        return True
    return bool(getattr(st, "st_file_attributes", 0) & FILE_ATTRIBUTE_REPARSE_POINT)


def walk(base, rules, skip_git):
    """{relativer Pfad (klein) -> relativer Pfad} aller nicht ignorierten Dateien; Ordner (klein) mit Namen;
    ignorierte und verknüpfte Einträge werden nicht betreten."""
    files, dirs, links = {}, {}, []
    stack = [""]
    while stack:
        rel_dir = stack.pop()
        full_dir = os.path.join(base, rel_dir) if rel_dir else base
        try:
            names = sorted(os.listdir(full_dir))
        except OSError as e:
            raise SystemExit("FEHLER: Ordner nicht lesbar: %s (%s)" % (full_dir, e))
        for name in names:
            rel = rel_dir + "/" + name if rel_dir else name
            full = os.path.join(full_dir, name)
            if skip_git and name.lower() == ".git":
                continue
            if is_link(full):
                links.append(rel)
                continue
            if os.path.isdir(full):
                if ignored_with_parents(rules, rel, True):
                    continue
                dirs[rel.lower()] = rel
                stack.append(rel)
            elif not ignored_with_parents(rules, rel, False):
                files[rel.lower()] = rel
    return files, dirs, links


def retry_locked(action):
    """Führt action() aus und wiederholt nur bei PermissionError (Datei kurz gesperrt, z. B. Virenscanner). Der letzte
    Versuch reicht den Fehler weiter. action muss von vorn wiederholbar sein."""
    for _ in range(LOCK_TRIES - 1):
        try:
            return action()
        except PermissionError:
            time.sleep(LOCK_WAIT_SECONDS)
    return action()


def read_bytes(path):
    def read_once():
        with open(path, "rb") as f:
            return f.read()
    return retry_locked(read_once)


def write_bytes(path, data):
    def write_once():
        with open(path, "wb") as f:
            f.write(data)
    retry_locked(write_once)


def read_lines(path):
    def read_once():
        with open(path, encoding="utf-8-sig") as r:
            return r.readlines()
    return retry_locked(read_once)


def remove_file(path):
    """Löscht eine Datei, auch wenn sie schreibgeschützt ist."""
    retry_locked(lambda: os.chmod(path, stat.S_IWRITE))
    retry_locked(lambda: os.remove(path))


def sha256_file(path):
    def hash_once():
        h = hashlib.sha256()
        with open(path, "rb") as f:
            for chunk in iter(lambda: f.read(1024 * 1024), b""):
                h.update(chunk)
        return h.hexdigest()
    return retry_locked(hash_once)


def find_git(path):
    p = os.path.abspath(path)
    while True:
        if os.path.isdir(os.path.join(p, ".git")) or os.path.isfile(os.path.join(p, ".git")):
            return p
        parent = os.path.dirname(p)
        if parent == p:
            return None
        p = parent


def inside(child, parent):
    c = os.path.normcase(os.path.abspath(child)).rstrip("\\/")
    p = os.path.normcase(os.path.abspath(parent)).rstrip("\\/")
    return c == p or c.startswith(p + os.sep)


# Private Schlüssel im Inhalt (immer geprüft). So geschrieben, dass diese Datei selbst nicht passt.
KEY_PATTERN = re.compile(r"-{5}BEGIN (?:RSA |EC |DSA |OPENSSH |ENCRYPTED )?PRIVATE KEY-{5}")


# ---------------------------------------------------------------- Bereinigung
class Redactions:
    """Regeln aus tools/sync_github_regeln.txt plus Windows-Benutzername (%USERNAME%, Name des Profilordners)."""

    def __init__(self, source):
        self.remove, self.replace, self.forbidden = [], [], []
        self.loaded = False
        path = os.path.join(source, RULES_FILE.replace("/", os.sep))
        try:
            for no, line in enumerate(read_lines(path), 1):
                line = line.rstrip("\r\n")
                if not line.strip() or line.lstrip().startswith("#"):
                    continue
                kind, body = line[:1], line[2:] if line[1:2] == " " else None
                if body is None or kind not in "-=!":
                    raise SystemExit("FEHLER: %s Zeile %d: unbekanntes Format" % (RULES_FILE, no))
                if kind == "=":
                    m = re.match(r"^(.*?)\s->(?:\s(.*))?$", body)
                    if not m or not m.group(1):
                        raise SystemExit("FEHLER: %s Zeile %d: Ersetzen braucht 'Muster -> Ersatz'" % (RULES_FILE, no))
                    self.replace.append([re.compile(m.group(1), re.IGNORECASE), m.group(2) or "", no, 0])
                elif kind == "-":
                    self.remove.append([re.compile(body, re.IGNORECASE), None, no, 0])
                else:
                    self.forbidden.append(re.compile(body, re.IGNORECASE))
            self.loaded = True
        except OSError:
            pass
        except re.error as e:
            raise SystemExit("FEHLER: ungültiges Muster in %s: %s" % (RULES_FILE, e))
        # Benutzername und Name des Profilordners (können abweichen, z. B. Microsoft-Konto)
        names = [(os.environ.get("USERNAME") or "").strip(),
                 os.path.basename((os.environ.get("USERPROFILE") or "").rstrip("\\/")).strip()]
        names = sorted({n for n in names if n}, key=lambda n: -len(n))
        long_names = [n for n in names if len(n) >= 3]
        self.user_short = len(long_names) < len(names)
        self.user_path = self.user_word = self.user_any = None
        if names:
            # ...\Users\<Name> (auch mit / oder \\ wie in JSON), auch bei kurzen Namen
            self.user_path = re.compile(r"(Users(?:\\\\|\\|/))(?:" + "|".join(re.escape(n) for n in names) + r")(?!\w)",
                                        re.IGNORECASE)
        if long_names:
            alt = "|".join(re.escape(n) for n in long_names)
            self.user_word = re.compile(r"(?<!\w)(?:" + alt + r")(?!\w)", re.IGNORECASE)   # ganzes Wort (wie bisher)
            self.user_any = re.compile(alt, re.IGNORECASE)                                 # Schlussprüfung: jedes Vorkommen

    def rule_count(self):
        return len(self.remove) + len(self.replace) + len(self.forbidden)

    @staticmethod
    def _doku_hits(line):
        """Stellen im Doku-Bereich, die ersetzt werden: [(Start, Ende, Ersatz)], ohne Überschneidungen."""
        hits = []
        for m in GUID.finditer(line):
            hits.append((m.start(), m.end(), "<GUID>"))
        for m in MAC.finditer(line):
            hits.append((m.start(), m.end(), "<MAC>"))
        for m in IPV4.finditer(line):
            v = m.group(0)
            if v.startswith(IP_BEISPIEL) or v in IP_BEISPIEL_GENAU or VERSION_BEFORE.search(line[max(0, m.start() - 12):m.start()]):
                continue
            hits.append((m.start(), m.end(), "<IP>"))
        for m in MAIL.finditer(line):
            v = m.group(0).lower()
            if v in MAIL_ERLAUBT or v.rsplit("@", 1)[1] in MAIL_DOMAINS or v.startswith("this@"):
                continue
            hits.append((m.start(), m.end(), "<E-Mail>"))
        hits.sort()
        clean, last = [], -1
        for h in hits:
            if h[0] >= last:
                clean.append(h)
                last = h[1]
        return clean

    def clean(self, text, doku=False):
        """(bereinigter Text, Änderungen [(Zeilennummer, vorher, nachher oder None)])."""
        result, changes = [], []
        for no, full_line in enumerate(text.splitlines(True), 1):
            # Zeilenende abtrennen, damit $ und .* bei CRLF wie bei LF wirken
            line = full_line.rstrip("\r\n")
            ending = full_line[len(line):]
            removed = False
            for rule in self.remove:
                if rule[0].search(line):
                    rule[3] += 1
                    removed = True
            if removed:
                changes.append((no, line, None))
                continue
            new = line
            for rule in self.replace:
                new, n = rule[0].subn(rule[1].replace("\\", "\\\\"), new)
                rule[3] += n
            if self.user_path is not None:
                new = self.user_path.sub(lambda m: m.group(1) + "<Benutzer>", new)
            if self.user_word is not None:
                new = self.user_word.sub("<Benutzer>", new)
            if doku:
                for start, end, ersatz in reversed(self._doku_hits(new)):
                    new = new[:start] + ersatz + new[end:]
            if new != line:
                changes.append((no, line, new))
            result.append(new + ending)
        return "".join(result), changes

    def leftovers(self, text, doku=False):
        """Was nach der Bereinigung nicht mehr vorkommen darf: Liste von Beschreibungen (ohne Werte)."""
        found = []
        if doku and any(self._doku_hits(line) for line in text.splitlines()):
            found.append("IP-Adresse, GUID, MAC- oder E-Mail-Adresse im Doku-Bereich")
        if any(rx.search(text) for rx in self.forbidden):
            found.append("verbotener Begriff (Regeldatei)")
        if any(rule[0].search(text) for rule in self.remove + self.replace):
            found.append("Regel greift nach der Bereinigung noch (Regeldatei)")
        if (self.user_any is not None and self.user_any.search(text)) or \
                (self.user_path is not None and self.user_path.search(text)):
            found.append("Benutzername")
        if KEY_PATTERN.search(text):
            found.append("privater Schlüssel im Inhalt")
        return found

    def unused(self):
        return [rule[2] for rule in self.remove + self.replace if rule[3] == 0]


def as_text(data):
    """UTF-8-Text (ohne NUL, bis MAX_TEXT) -> (Text, BOM?) sonst None: Binärdateien, UTF-16 und grosse Dateien
    werden nicht bereinigt, nur durchsucht."""
    if len(data) > MAX_TEXT or b"\0" in data:
        return None
    bom = data.startswith(b"\xef\xbb\xbf")
    try:
        return (data[3:] if bom else data).decode("utf-8"), bom
    except UnicodeDecodeError:
        return None


def final_bytes(data, red, rel):
    """(Bytes für das Ziel, Änderungen, Text zum Prüfen). Text wird bereinigt, alles andere 1:1 übertragen."""
    t = as_text(data)
    if t is None:
        scan = data.decode("latin-1")
        if data[:2] in (b"\xff\xfe", b"\xfe\xff") or b"\0" in data[:8192]:
            scan += "\n" + data.decode("utf-16-le", errors="replace")   # z. B. Pfade in UTF-16
        return data, [], scan
    text, bom = t
    cleaned, changes = red.clean(text, is_doku(rel))
    if not changes:
        return data, [], text
    out_data = cleaned.encode("utf-8")
    return (b"\xef\xbb\xbf" + out_data if bom else out_data), changes, cleaned


# ---------------------------------------------------------------- Ablauf
def forced(force, rel):
    """--erzwingen: None = aus, [] = alle Dateien, sonst Pfade (Ordner oder Datei, ohne Gross/Klein)."""
    if force is None:
        return False
    low = rel.lower()
    return not force or any(low == f or low.startswith(f + "/") for f in force)


def plan(source, target, red, force=None, tracked=None):
    rules = parse_rules(read_lines(os.path.join(source, ".gitignore")))
    src_files, src_dirs, src_links = walk(source, rules, skip_git=True)
    dst_files, dst_dirs, dst_links = walk(target, rules, skip_git=True)

    sperre = parse_rules(SPERRLISTE)
    blocked = [rel for rel in src_files.values() if ignored_with_parents(sperre, rel, False)]
    nested = [rel for rel in src_files.values() if rel.lower().endswith("/.gitignore")]
    hashes, sizes, changed, leftover = {}, {}, {}, []
    for rel in sorted(src_files.values()):
        if rel in blocked:
            continue
        data = read_bytes(os.path.join(source, rel))
        final, changes, scan = final_bytes(data, red, rel)
        hashes[rel] = hashlib.sha256(final).hexdigest()
        sizes[rel] = len(final)
        if changes:
            changed[rel] = changes
        for what in red.leftovers(scan, is_doku(rel) and as_text(final) is not None):
            leftover.append((rel, what))
        for what in red.leftovers(rel):
            leftover.append((rel, "Dateiname: " + what))

    def unchanged(rel, dst):
        try:
            if os.path.getsize(dst) != sizes[rel]:
                return False
        except OSError:
            return False
        return sha256_file(dst) == hashes[rel]

    copy, replace, delete, case_fix = [], [], [], []
    for key, rel in sorted(src_files.items()):
        if rel in blocked:
            continue
        if key not in dst_files:
            copy.append(rel)
            continue
        drel = dst_files[key]
        if drel != rel:
            case_fix.append((drel, rel))
        elif forced(force, rel) or not unchanged(rel, os.path.join(target, drel)):
            replace.append(rel)
    for key, rel in sorted(dst_files.items()):
        if key not in src_files and key not in ZIEL_BEHALTEN:
            delete.append(rel)
    # Im Klon verfolgt, aber laut .gitignore ausgeschlossen: bleibt sonst für immer veröffentlicht
    untrack, secret_tracked = [], []
    for rel in tracked or []:
        if not ignored_with_parents(rules, rel, False) or not os.path.isfile(os.path.join(target, rel)):
            continue
        (secret_tracked if ignored_with_parents(sperre, rel, False) else untrack).append(rel)
    # Ordner im Ziel, die es im Projekt nicht gibt (nach dem Löschen leer): tiefste zuerst
    empty_dirs = sorted((rel for key, rel in dst_dirs.items() if key not in src_dirs), key=lambda r: -r.count("/"))
    return {
        "copy": copy, "replace": replace, "delete": delete, "case_fix": case_fix, "empty_dirs": empty_dirs,
        "blocked": blocked, "src_links": src_links, "dst_links": dst_links, "src_count": len(src_files),
        "dst_count": len(dst_files), "nested": nested, "hashes": hashes, "changed": changed, "leftover": leftover,
        "untrack": sorted(untrack), "secret_tracked": sorted(secret_tracked),
    }


def read_index(git_root, target):
    """Von Git verfolgte Dateien unter dem Ziel (relativ, mit /), aus .git/index gelesen (ohne Git). None, wenn der
    Index fehlt oder ein Format hat, das hier nicht gelesen wird."""
    import struct
    try:
        with open(os.path.join(git_root, ".git", "index"), "rb") as f:
            d = f.read()
        if d[:4] != b"DIRC":
            return None
        ver, n = struct.unpack(">II", d[4:12])
        if ver not in (2, 3):
            return None
        pos, names = 12, []
        for _ in range(n):
            start = pos
            flags = struct.unpack(">H", d[pos + 60:pos + 62])[0]
            pos += 62
            if ver == 3 and flags & 0x4000:
                pos += 2
            end = d.index(b"\0", pos)
            names.append(d[pos:end].decode("utf-8", "replace"))
            pos = start + ((end - start + 8) // 8) * 8
    except (OSError, ValueError, struct.error):
        return None
    prefix = os.path.relpath(target, git_root).replace("\\", "/")
    if prefix == ".":
        return names
    return [x[len(prefix) + 1:] for x in names if x.lower().startswith(prefix.lower() + "/")]


def safe_target_path(target, rel):
    """Voller Zielpfad; bricht ab, wenn er ausserhalb des Ziels, in .git oder über eine Verknüpfung führt."""
    full = os.path.abspath(os.path.join(target, rel))
    parts = rel.replace("\\", "/").split("/")
    if not inside(full, target) or any(x.strip(" .").lower() == ".git" for x in parts):
        raise RuntimeError("Pfad ausserhalb des Ziels oder in .git: " + rel)
    cur = target
    for part in parts[:-1]:
        cur = os.path.join(cur, part)
        if os.path.lexists(cur) and is_link(cur):
            raise RuntimeError("Pfad führt im Ziel über eine Verknüpfung: " + rel)
    if os.path.lexists(full) and is_link(full):
        raise RuntimeError("Ziel ist eine Verknüpfung: " + rel)
    parent = os.path.dirname(full)
    if os.path.exists(parent) and not inside(os.path.realpath(parent), os.path.realpath(target)):
        raise RuntimeError("Pfad zeigt aufgelöst ausserhalb des Ziels: " + rel)
    return full


def write_checked(src, dst, expected, target, red, rel, remove_first=None):
    """Liest die Quelle einmal, bereinigt sie, prüft den Hash aus dem Probelauf (Datei inzwischen geändert ->
    Abbruch) und schreibt genau diese Bytes über eine Zwischendatei. remove_first: alte Datei (andere
    Schreibweise), erst nach erfolgreicher Zwischendatei entfernt."""
    data = final_bytes(read_bytes(src), red, rel)[0]
    if hashlib.sha256(data).hexdigest() != expected:
        raise RuntimeError("Datei hat sich seit der Prüfung geändert, bitte erneut starten: " + src)
    os.makedirs(os.path.dirname(dst), exist_ok=True)
    if not inside(os.path.realpath(os.path.dirname(dst)), os.path.realpath(target)):
        raise RuntimeError("Zielordner zeigt aufgelöst ausserhalb des Ziels: " + dst)
    tmp = dst + TMP_SUFFIX
    write_bytes(tmp, data)
    retry_locked(lambda: shutil.copystat(src, tmp))
    if remove_first:
        remove_file(remove_first)
    if os.path.exists(dst):
        retry_locked(lambda: os.chmod(dst, stat.S_IWRITE))
    retry_locked(lambda: os.replace(tmp, dst))


def execute(p, source, target, red):
    # Reste eines abgebrochenen Laufs zuerst löschen: sonst verbraucht das Schreiben der zugehörigen Datei die
    # Zwischendatei (die spätere Löschung fände sie nicht mehr), und ein schreibgeschützter Rest liesse sich nicht
    # überschreiben
    stale = [rel for rel in p["delete"] if rel.lower().endswith(TMP_SUFFIX)]
    for rel in stale:
        remove_file(safe_target_path(target, rel))
        out("  GELÖSCHT  " + rel)
    for rel in p["copy"] + p["replace"]:
        write_checked(os.path.join(source, rel), safe_target_path(target, rel), p["hashes"][rel], target, red, rel)
        out("  %s  %s" % ("NEU     " if rel in p["copy"] else "ERSETZT ", rel))
    for old, new in p["case_fix"]:
        old_full, new_full = safe_target_path(target, old), safe_target_path(target, new)
        if os.path.dirname(old).lower() == os.path.dirname(new).lower() and os.path.dirname(old) != os.path.dirname(new):
            out("  Hinweis: Ordner im Ziel in anderer Schreibweise, bitte von Hand angleichen: %s -> %s" % (old, new))
        write_checked(os.path.join(source, new), new_full, p["hashes"][new], target, red, new, remove_first=old_full)
        out("  SCHREIBUNG  %s -> %s" % (old, new))
    for rel in [r for r in p["delete"] if r not in stale] + p["untrack"]:
        remove_file(safe_target_path(target, rel))
        out("  GELÖSCHT  " + rel)
    for rel in p["empty_dirs"]:
        full = safe_target_path(target, rel)
        try:
            if not os.listdir(full):
                os.rmdir(full)
                out("  ORDNER GELÖSCHT  " + rel)
        except OSError:
            pass   # enthält noch ignorierte Dateien: bleibt


def main():
    try:
        sys.stdout.reconfigure(encoding="utf-8")
    except Exception:
        pass
    ap = argparse.ArgumentParser(description="Arbeitsordner in den GitHub-Klon spiegeln (Probelauf ohne --ausfuehren)")
    default_target = os.environ.get("LEOSYNC_GITHUB_DIR") or os.path.join(
        os.environ.get("USERPROFILE", os.path.expanduser("~")), "Documents", "GitHub", "LeoSync")
    ap.add_argument("--ziel", default=default_target)
    ap.add_argument("--quelle", default=DEFAULT_SOURCE)
    ap.add_argument("--ausfuehren", action="store_true")
    ap.add_argument("--ja", action="store_true")
    ap.add_argument("--viele-loeschen-ok", dest="viele", action="store_true")
    ap.add_argument("--protokoll", default=None, help="Protokolldatei (Standard: %%TEMP%%)")
    ap.add_argument("--erzwingen", nargs="*", default=None, metavar="PFAD",
                    help="vorhandene Dateien im Ziel auch bei gleichem Inhalt ersetzen; ohne PFAD alle, "
                         "sonst nur unter diesen Pfaden (z. B. docs/ .claude/)")
    ap.add_argument("--zeige-bereinigt", dest="zeige_bereinigt", action="store_true",
                    help="bereinigte Stellen mit vorher/nachher zeigen (nur im Probelauf, nur lokal)")
    a = ap.parse_args()
    # Aufgelöst (Junctions, Symlinks, Kurznamen), damit die Prüfungen unten nicht umgangen werden
    if is_link(os.path.abspath(a.ziel)):
        out("FEHLER: Zielordner ist eine Verknüpfung: " + a.ziel)
        return 1
    source, target = os.path.realpath(a.quelle), os.path.realpath(a.ziel)

    # Prüfungen vor dem Start
    if not all(os.path.isfile(os.path.join(source, n)) for n in ("version.properties", "settings.gradle.kts", ".gitignore")):
        out("FEHLER: Quelle ist nicht der LeoSync-Arbeitsordner (version.properties, settings.gradle.kts, .gitignore): " + source)
        return 1
    if not os.path.isdir(target):
        out("FEHLER: Zielordner fehlt: " + target)
        return 1
    if inside(target, source) or inside(source, target):
        out("FEHLER: Quelle und Ziel dürfen nicht ineinander liegen")
        return 1
    git_root = find_git(target)
    if not git_root:
        out("FEHLER: Ziel liegt in keinem Git-Klon (.git in keinem Elternordner): " + target)
        return 1
    if os.path.dirname(git_root.rstrip("\\/")) == git_root.rstrip("\\/") or os.path.splitdrive(git_root)[1] in ("", "\\", "/"):
        out("FEHLER: Git-Klon ist eine Laufwerkswurzel: " + git_root)
        return 1
    # Ziel plausibel: leer oder schon ein Stand von LeoSync
    try:
        target_entries = [x for x in os.listdir(target) if x.lower() != ".git"]
    except OSError as e:
        out("FEHLER: Zielordner nicht lesbar: %s" % e)
        return 1
    if target_entries and not (os.path.isfile(os.path.join(target, "version.properties")) or
                               os.path.isfile(os.path.join(target, ".gitignore"))):
        out("FEHLER: Zielordner ist weder leer noch ein LeoSync-Stand (version.properties bzw. .gitignore fehlt): " + target)
        return 1
    # Weitere Ignore-Quellen des Klons werden nicht ausgewertet: dann lieber abbrechen
    exclude = os.path.join(git_root, ".git", "info", "exclude")
    try:
        with open(exclude, encoding="utf-8", errors="replace") as r:
            if any(l.strip() and not l.strip().startswith("#") for l in r):
                out("FEHLER: %s enthält Regeln, die sync_github.py nicht auswertet. Bitte in die .gitignore des Projekts übernehmen." % exclude)
                return 1
    except OSError:
        pass
    out("Quelle: " + source)
    out("Ziel:   " + target + "  (Klon: " + git_root + ")")

    red = Redactions(source)
    if not red.loaded or red.rule_count() == 0:
        out("ABBRUCH: %s fehlt oder enthält keine Regel. Ohne Regeln (mindestens der SMB-Kontoname, "
            "z. B. '= <Kontoname> -> <Konto>') wird nicht gespiegelt (nichts geändert)." % RULES_FILE)
        return 1
    if red.user_short:
        out("WARNUNG: Benutzer- bzw. Profilname kürzer als 3 Zeichen: dafür werden nur Pfade ...\\Users\\<Name> "
            "ersetzt und geprüft, nicht jedes Vorkommen.")
    # Originalzeilen (--zeige-bereinigt) nur im Probelauf und das Protokoll nie im Ziel (sonst käme es in den Klon)
    if a.zeige_bereinigt and a.ausfuehren:
        out("FEHLER: --zeige-bereinigt nur im Probelauf (ohne --ausfuehren).")
        return 1
    if a.protokoll and (inside(a.protokoll, git_root) or
                        inside(os.path.realpath(os.path.dirname(os.path.abspath(a.protokoll))), git_root)):
        out("FEHLER: Protokoll darf nicht im GitHub-Klon liegen: " + a.protokoll)
        return 1
    force = None
    if a.erzwingen is not None:
        force = [x.replace("\\", "/").strip("/").lower() for x in a.erzwingen if x.strip("\\/ ")]
        out("Erzwingen: vorhandene Dateien werden ersetzt (%s)" % (", ".join(force) if force else "alle"))
    tracked = read_index(git_root, target)
    if tracked is None:
        out("WARNUNG: .git/index nicht lesbar (Format): verfolgte, aber ausgeschlossene Dateien werden nicht erkannt.")
    p = plan(source, target, red, force, tracked)
    if p["secret_tracked"]:
        out("WARNUNG: Diese Dateien der Sperrliste werden im Klon von Git verfolgt, sind also vermutlich veröffentlicht. "
            "Sie werden nicht angefasst; der Inhaber muss sie aus dem Repository entfernen:")
        for rel in p["secret_tracked"]:
            out("  " + rel)
    if p["nested"]:
        out("ABBRUCH: weitere .gitignore unterhalb der Wurzel werden nicht ausgewertet: " + ", ".join(p["nested"]))
        write_log(a.protokoll)
        return 1
    if p["blocked"]:
        out("ABBRUCH: geheime bzw. persönliche Dateien würden übertragen (nichts geändert):")
        for rel in p["blocked"]:
            out("  Sperrliste: " + rel)
        out("Diese Dateien in die .gitignore eintragen oder entfernen.")
        write_log(a.protokoll)
        return 1
    if p["leftover"]:
        out("ABBRUCH: nach der Bereinigung ist noch Sensibles vorhanden (nichts geändert):")
        for rel, what in p["leftover"]:
            out("  %s: %s" % (rel, what))
        out("Regeln in %s ergänzen oder die Datei anpassen." % RULES_FILE)
        write_log(a.protokoll)
        return 1
    if p["changed"]:
        out("Bereinigt (nur die Kopie): %d Dateien" % len(p["changed"]))
        for rel, ch in sorted(p["changed"].items()):
            out("  %-70s %d Stellen" % (rel, len(ch)))
            if a.zeige_bereinigt:
                for no, before, after in ch:
                    out("    Zeile %d vorher:  %s" % (no, before))
                    out("    Zeile %d nachher: %s" % (no, "(entfernt)" if after is None else after))
    for no in red.unused():
        out("WARNUNG: Regel in Zeile %d von %s greift in keiner Datei mehr." % (no, RULES_FILE))

    n_changes = len(p["copy"]) + len(p["replace"]) + len(p["delete"]) + len(p["case_fix"]) + len(p["untrack"])
    out("Dateien im Projekt: %d   im Ziel: %d" % (p["src_count"], p["dst_count"]))
    out("Kopieren: %d   Ersetzen: %d   Löschen: %d   Schreibweise: %d   leere Ordner: %d   verfolgt trotz .gitignore: %d"
        % (len(p["copy"]), len(p["replace"]), len(p["delete"]), len(p["case_fix"]), len(p["empty_dirs"]), len(p["untrack"])))
    for rel in p["untrack"]:
        out("  löschen (verfolgt, aber ausgeschlossen)  " + rel)
    for rel in p["copy"]:
        out("  neu       " + rel)
    for rel in p["replace"]:
        out("  ersetzen  " + rel)
    for old, new in p["case_fix"]:
        out("  Schreibweise  %s -> %s" % (old, new))
    for rel in p["delete"]:
        out("  löschen   " + rel)
    for rel in p["empty_dirs"]:
        out("  Ordner löschen (falls leer)  " + rel)
    for rel in p["src_links"]:
        out("  Hinweis: Verknüpfung im Projekt nicht übertragen: " + rel)
    for rel in p["dst_links"]:
        out("  Hinweis: Verknüpfung im Ziel unverändert: " + rel)

    many = len(p["delete"]) > MANY_DELETES or (p["dst_count"] and len(p["delete"]) > p["dst_count"] * MANY_DELETES_SHARE)
    if many:
        out("WARNUNG: %d Löschungen (%d Dateien im Ziel). Ist das wirklich gewollt?" % (len(p["delete"]), p["dst_count"]))

    if n_changes == 0 and not p["empty_dirs"]:
        out("Nichts zu tun: Ziel ist auf dem Stand des Projekts.")
        write_log(a.protokoll)
        return 0
    if not a.ausfuehren:
        out("Probelauf: nichts geändert. Ausführen mit --ausfuehren (nach Freigabe des Benutzers).")
        write_log(a.protokoll)
        return 0
    if many and not a.viele:
        out("Abgebrochen: bei so vielen Löschungen zusätzlich --viele-loeschen-ok angeben.")
        write_log(a.protokoll)
        return 2
    if not a.ja:
        try:
            answer = input("Ausführen? Mit 'ja' bestätigen: ").strip().lower()
        except EOFError:
            answer = ""
        if answer != "ja":
            out("Abgebrochen: keine Bestätigung.")
            write_log(a.protokoll)
            return 2
        if many:
            try:
                answer = input("Wirklich %d Dateien im Ziel löschen? 'ja': " % len(p["delete"])).strip().lower()
            except EOFError:
                answer = ""
            if answer != "ja":
                out("Abgebrochen: Löschungen nicht bestätigt.")
                write_log(a.protokoll)
                return 2
    try:
        execute(p, source, target, red)
    except Exception as e:
        out("ABBRUCH mitten im Lauf: %s (bereits Erledigtes steht oben; ein neuer Lauf setzt fort)" % e)
        write_log(a.protokoll)
        return 1
    out("Fertig: %d Änderungen im Ziel. Danach im Klon prüfen, committen und pushen (nur der Inhaber)." % n_changes)
    write_log(a.protokoll)
    return 0


def write_log(path):
    if not path:
        path = os.path.join(tempfile.gettempdir(),
                            "LeoSync-sync_github_%s.log" % datetime.datetime.now().strftime("%Y%m%d-%H%M%S"))
    try:
        with open(path, "w", encoding="utf-8", newline="\n") as w:
            w.write("\n".join(LOG) + "\n")
        sys.stdout.write("Protokoll: " + path + "\n")
    except OSError:
        pass


if __name__ == "__main__":
    sys.exit(main())
