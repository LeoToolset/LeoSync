#!/usr/bin/env python3
"""decisions.py - Entscheidungen eines Leo-Projekts lesen und pflegen (docs/DECISIONS.md, intern: docs/intern/DECISIONS-intern.md).

Herkunft: SFLIX_Tools/Doku/decisions.py (2026-11-22), fuer Leo verallgemeinert (Produktblock unten, Feldformat
"Name: Wert" und "- **Name:** Wert", Pflege von Statistik, Index nach DEC-ID und Themenliste, falls vorhanden).
Warum: DECISIONS.md wird gross (LeoSync ganz gelesen rund 150k Tokens). Rollen lesen nur einzelne Eintraege ueber
dieses Skript und schreiben neue Eintraege nur hierueber (gleiches Format, fortlaufende Nummer, Pruefung).

Aufruf (Projektwurzel):  python tools\\decisions.py <Befehl> [Optionen]     Hilfe: ... <Befehl> -h

Lesen
  zeigen DEC-123 [DEC-124 ...]          einzelne Einträge vollständig
  suchen <Wort> [<Wort> ...]            Einträge, die alle Wörter enthalten (Titel, Felder); --status, --kategorie, --voll
  baum DEC-123 [--rueckwaerts]          Abhängigkeitsbaum (DEC-123 -> DEC-100 -> DEC-033 ...); rückwärts: wer baut darauf auf
  bloecke                               Blöcke (Sitzungen/Versionen) mit Nummernbereich
Schreiben
  neu --titel ... --entscheidung ... --begruendung ... [--kategorie] [--status] [--ticket] [--alternativen]
      [--konsequenzen] [--risiken] [--komponenten] [--abhaengigkeiten] [--block "Version 1.2 / Sitzung"]
      [--thema "Überschrift oder Anfang, z. B. 10"] [--datum 2026-11-26] [--intern]
  ergaenzen DEC-123 --feld Konsequenzen --text "..." [--ersetzen]
  status DEC-123 Implemented
  ersetzen DEC-alt --durch DEC-neu       alter Eintrag Superseded + "Ersetzt durch", neuer nennt den alten unter Abhängigkeiten
  offen | aenderung | doku | risiko --text "..." [--intern]   Punkt in Abschnitt A-D des aktuellen Blocks
  erledigt <Wort> [...] [--abschnitt D] [--vermerk "siehe DEC-026"] [--datum] [--intern]
                                        offenen Punkt A-D durchstreichen (~~…~~ Erledigt <Datum>, Vermerk.); genau ein Treffer
  intern DEC-123 [...]                  Einträge in die interne Datei verschieben (nie öffentlich)
  offene [--abschnitt A] [--voll]       offene Punkte der Abschnitte A-D, eine Zeile je Punkt (ohne ~~erledigte~~)
  index                                 Statistik oben in DECISIONS.md neu berechnen
Prüfen
  check                                 Pflichtfelder, Status, Verweise, doppelte Nummern, verbotene Begriffe (Exit 1 bei Fehlern)

Gemeinsame Nummerierung über beide Dateien. Ausgabe UTF-8. Schreibt atomar (Temp-Datei, dann ersetzen).
"""
import argparse
import datetime
import os
import re
import sys

# ================================================================ PRODUKTBLOCK (produktspezifisch anpassen)
PROJEKT = "LeoSync"
KATEGORIEN = ["Architektur", "UI", "Synchronisation", "Sync", "Android", "Sicherheit", "Performance", "Datenbank",
              "Datenintegrität", "SMB", "Foto-Sortierung", "Hintergrund", "Verteilung", "Koordination", "Tests",
              "Arbeitsweise", "Werkzeuge", "Sonstiges"]
# In der öffentlichen Datei verbotene Begriffe: [(regex, name)]; dazu persönliche Muster aus tools/private_patterns.txt
VERBOTEN_PRODUKT = []
# ================================================================ Ende Produktblock

ROOT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
# Test: LEO_DOCS_DIR=<Kopie von docs> arbeitet auf einer Kopie
DOCS = os.environ.get("LEO_DOCS_DIR") or os.path.join(ROOT, "docs")
PUBLIC = os.path.join(DOCS, "DECISIONS.md")
INTERN = os.path.join(DOCS, "intern", "DECISIONS-intern.md")

STATUS = ["Proposed", "Accepted", "Implemented", "Rejected", "Superseded"]
FELDER = ["Status", "Datum", "Kategorie", "Ticket", "Entscheidung", "Begründung", "Alternativen", "Konsequenzen",
          "Risiken", "Betroffene Komponenten", "Abhängigkeiten"]
PFLICHT = ["Status", "Datum", "Kategorie", "Entscheidung"]
ABSCHNITTE = {
    "offen": "## A. Offene Entscheidungen",
    "aenderung": "## B. Änderungsbedarf an bestehenden Entscheidungen",
    "doku": "## C. Dokumentationsbedarf",
    "risiko": "## D. Technische Risiken",
}
VERBOTEN = list(VERBOTEN_PRODUKT)


def private_patterns():
    """Persönliche Suchmuster aus der lokalen, nie veröffentlichten Datei tools/private_patterns.txt (neben diesem
    Skript; ein regulärer Ausdruck je Zeile, # = Kommentar). Fehlt sie, gibt es keine."""
    path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "private_patterns.txt")
    res = []
    try:
        with open(path, encoding="utf-8") as reader:
            for line in reader:
                line = line.strip()
                if line and not line.startswith("#"):
                    res.append((re.compile("(?i)" + line), "persönliche Daten"))
    except OSError:
        pass
    return res

VERBOTEN += private_patterns()

ENTRY_RX = re.compile(r"^### (DEC-\d{3,}):\s*(.*?)\s*$")
FIELD_RX = re.compile(r"^(?:-\s+\*\*)?([A-ZÄÖÜ][A-Za-zÄÖÜäöüß ()0-9-]{1,40}?):(?:\*\*)?\s?(.*)$")
DEC_RX = re.compile(r"\bDEC-\d{3,}\b")


def out(s=""):
    sys.stdout.write(s + "\n")


def fehler(msg, code=1):
    sys.stderr.write("FEHLER: " + msg + "\n")
    sys.exit(code)


def heute():
    return datetime.date.today().isoformat()


class Doc:
    def __init__(self, path, intern=False):
        self.path = path
        self.intern = intern
        self.nl = "\n"
        self.lines = []
        if os.path.exists(path):
            with open(path, "rb") as f:
                raw = f.read()
            if raw.startswith(b"\xef\xbb\xbf"):
                raw = raw[3:]
            text = raw.decode("utf-8")
            if "\r\n" in text:
                self.nl = "\r\n"
            self.lines = text.replace("\r\n", "\n").split("\n")
            if self.lines and self.lines[-1] == "":
                self.lines.pop()
        elif intern:
            self.lines = ["# %s – interne Entscheidungen (nie veröffentlichen)" % PROJEKT, "",
                          "Nur Einträge, die nicht öffentlich sein dürfen (z. B. Eastereggs). Gleiches Format wie "
                          "`docs/DECISIONS.md`, gemeinsame Nummerierung. Pflege nur über `tools\\decisions.py --intern`.", ""]

    def fett(self):
        """Feldformat der Datei: '- **Name:** Wert' (True) oder 'Name: Wert' (False)."""
        return any(re.match(r"^- \*\*Status:\*\*", l) for l in self.lines)

    def feld(self, name, wert):
        return ("- **%s:** %s" if self.fett() else "%s: %s") % (name, wert)

    def save(self):
        os.makedirs(os.path.dirname(self.path), exist_ok=True)
        if not self.intern:
            update_stats(self)   # Kopf-Statistik immer aktuell halten
        text = self.nl.join(self.lines) + self.nl
        tmp = self.path + ".tmp-%d" % os.getpid()
        with open(tmp, "wb") as f:
            f.write(text.encode("utf-8"))
        os.replace(tmp, self.path)

    # ---------- Struktur
    def entries(self):
        res = []
        n = len(self.lines)
        i = 0
        while i < n:
            m = ENTRY_RX.match(self.lines[i])
            if not m:
                i += 1
                continue
            j = i + 1
            while j < n and not self.lines[j].startswith("#") and self.lines[j].strip() != "---":
                j += 1
            end = j
            while end > i + 1 and self.lines[end - 1].strip() == "":
                end -= 1
            res.append(Entry(self, m.group(1), m.group(2), i, end))
            i = j
        return res

    def blocks(self):
        """Level-1-Überschriften (# ...) = Blöcke; [(titel, start, ende)]."""
        idx = [i for i, l in enumerate(self.lines) if l.startswith("# ")]
        res = []
        for k, s in enumerate(idx):
            e = idx[k + 1] if k + 1 < len(idx) else len(self.lines)
            res.append((self.lines[s][2:].strip(), s, e))
        return res


class Entry:
    def __init__(self, doc, id_, titel, start, end):
        self.doc, self.id, self.titel, self.start, self.end = doc, id_, titel, start, end

    @property
    def num(self):
        return int(self.id.split("-")[1])

    def body(self):
        return self.doc.lines[self.start:self.end]

    def fields(self):
        """{Name: (zeile_start, zeile_ende, wert)} - Folgezeilen gehören zum vorigen Feld."""
        res = {}
        cur = None
        for i in range(self.start + 1, self.end):
            line = self.doc.lines[i]
            m = FIELD_RX.match(line)
            if m:
                cur = m.group(1).strip()
                res[cur] = [i, i, m.group(2).strip()]
            elif cur and line.strip():
                res[cur][1] = i
                res[cur][2] += " " + line.strip()
        return {k: tuple(v) for k, v in res.items()}

    def get(self, name):
        f = self.fields().get(name)
        return f[2] if f else ""

    def status(self):
        """Statuswort am Anfang des Felds (Zusätze wie '*(0.29.5, SYNC-…)*' bleiben erlaubt)."""
        m = re.match(r"\s*([A-Za-z]+)", self.get("Status"))
        return m.group(1) if m else ""

    def deps(self):
        return sorted(set(DEC_RX.findall(self.get("Abhängigkeiten"))), key=lambda x: int(x.split("-")[1]))

    def text(self):
        return "\n".join(self.body())


class Store:
    def __init__(self):
        self.pub = Doc(PUBLIC)
        self.int = Doc(INTERN, intern=True)

    def all(self):
        return [(e, False) for e in self.pub.entries()] + [(e, True) for e in self.int.entries()]

    def find(self, id_):
        id_ = norm_id(id_)
        hits = [(e, i) for e, i in self.all() if e.id == id_]
        if not hits:
            fehler("Eintrag nicht gefunden: " + id_)
        if len(hits) > 1:
            fehler("Eintrag doppelt vorhanden: " + id_ + " (check ausführen)")
        return hits[0]

    def next_id(self):
        nums = [e.num for e, _ in self.all()]
        return "DEC-%03d" % ((max(nums) if nums else 0) + 1)


def norm_id(s):
    s = s.strip().upper()
    if re.fullmatch(r"\d{1,5}", s):
        s = "DEC-%03d" % int(s)
    if not re.fullmatch(r"DEC-\d{3,}", s):
        fehler("Ungültige ID: " + s + " (z. B. DEC-123 oder 123)")
    return s


# ---------------------------------------------------------------- Blöcke und Abschnitte
def ensure_block(doc, block):
    """Liefert (start, ende) des aktuellen Blocks; legt mit --block einen neuen an, wenn der letzte anders heisst."""
    bl = doc.blocks()
    if block:
        # Gleichnamigen Block wiederverwenden (wechseln sich Rollen ab, entstanden sonst doppelte Überschriften)
        same = [b for b in bl if b[0].split(" (Arbeit vom")[0].strip() == block.strip()]
        if same:
            return same[-1][1], same[-1][2]
    if block and (not bl or not bl[-1][0].startswith(block)):
        datum = datetime.date.today().strftime("%d.%m.%Y")
        while doc.lines and doc.lines[-1].strip() == "":
            doc.lines.pop()
        neu = ["", "---", "", "# %s (Arbeit vom %s)" % (block, datum), "", "## Entscheidungen", ""]
        for k in ("offen", "aenderung", "doku", "risiko"):
            neu += [ABSCHNITTE[k], ""]
        if not doc.lines:
            neu = neu[3:]
        doc.lines += neu
        while doc.lines and doc.lines[-1] == "":
            doc.lines.pop()
        bl = doc.blocks()
    if not bl:
        fehler("Datei hat keinen Block (# Überschrift); --block angeben")
    return bl[-1][1], bl[-1][2]


def section_range(doc, bstart, bend, heading):
    """(start, ende) des Abschnitts mit Überschrift heading im Block; None wenn fehlt."""
    for i in range(bstart, bend):
        if doc.lines[i].strip() == heading:
            j = i + 1
            # Einträge (### DEC-...) gehören zum Abschnitt; er endet erst an der nächsten Überschrift der Ebene 1 oder 2
            while j < bend and not re.match(r"^#{1,2} ", doc.lines[j]) and doc.lines[j].strip() != "---":
                j += 1
            return i, j
    return None


def first_ad_heading(doc, bstart, bend):
    for i in range(bstart, bend):
        if re.match(r"^## [ABCD]\. ", doc.lines[i]):
            return i
    return None


def insert_lines(doc, pos, new):
    doc.lines[pos:pos] = new


def append_to_section(doc, bstart, bend, heading, new_lines, before_ad=False):
    rng = section_range(doc, bstart, bend, heading)
    if rng is None:
        pos = first_ad_heading(doc, bstart, bend) if before_ad else None
        if pos is None:
            pos = bend
            while pos > bstart and doc.lines[pos - 1].strip() in ("", "---"):
                pos -= 1
            insert_lines(doc, pos, ["", heading, ""] + new_lines)
        else:
            insert_lines(doc, pos, [heading, ""] + new_lines + [""])
        return
    s, e = rng
    end = e
    while end > s + 1 and doc.lines[end - 1].strip() == "":
        end -= 1
    block = [""] + new_lines   # Leerzeile nach der Überschrift bzw. zwischen zwei Einträgen
    if end > s + 1 and new_lines and new_lines[0].startswith("- ") and doc.lines[end - 1].startswith("- "):
        block = new_lines      # Aufzählung fortsetzen
    elif end > s + 1 and new_lines and new_lines[0].startswith("- "):
        nums = [int(m.group(1)) for m in (re.match(r"^(\d+)\. ", doc.lines[k]) for k in range(s + 1, end)) if m]
        if nums:               # nummerierte Liste fortsetzen
            block = ["%d. %s" % (max(nums) + 1, new_lines[0][2:])] + new_lines[1:]
    insert_lines(doc, end, block)
    # Leerzeile vor der nächsten Überschrift sicherstellen
    after = end + len(block)
    if after < len(doc.lines) and doc.lines[after].strip() != "":
        insert_lines(doc, after, [""])


# ---------------------------------------------------------------- Befehle: lesen
def cmd_zeigen(a):
    st = Store()
    for i, id_ in enumerate(a.ids):
        e, intern = st.find(id_)
        if i:
            out("")
        out(e.text() + ("\n[intern: docs/intern/DECISIONS-intern.md]" if intern else ""))


def cmd_suchen(a):
    st = Store()
    words = [w.lower() for w in a.woerter]
    n = 0
    for e, intern in st.all():
        t = e.text().lower()
        if not all(w in t for w in words):
            continue
        if a.status and e.status().lower() != a.status.lower():
            continue
        if a.kategorie and not e.get("Kategorie").lower().startswith(a.kategorie.lower()):
            continue
        n += 1
        if a.voll:
            out(e.text() + ("\n[intern]" if intern else ""))
            out("")
        else:
            out("%s  %-11s  %-14s  %s%s" % (e.id, e.status(), e.get("Kategorie")[:14], e.titel, "  [intern]" if intern else ""))
        if n >= a.max:
            out("... (mehr als %d Treffer, Suche eingrenzen oder --max)" % a.max)
            break
    if n == 0:
        out("Keine Treffer.")


def cmd_baum(a):
    st = Store()
    idx = {e.id: (e, i) for e, i in st.all()}
    start, _ = st.find(a.id)
    if a.rueckwaerts:
        rev = {}
        for e, _ in st.all():
            for d in e.deps():
                rev.setdefault(d, []).append(e.id)
        kinder = lambda x: sorted(set(rev.get(x, [])), key=lambda y: int(y.split("-")[1]))
        out("Rückwärts (wer baut auf %s auf):" % start.id)
    else:
        kinder = lambda x: idx[x][0].deps() if x in idx else []
        out("Abhängigkeiten von %s:" % start.id)
    gesehen = set()

    def zeile(x, tiefe, prefix):
        if x not in idx:
            out(prefix + x + "  (fehlt)")
            return
        e, intern = idx[x]
        mark = ""
        if x in gesehen:
            mark = "  (siehe oben)"
        out("%s%s  %-11s  %s%s%s" % (prefix, x, e.status(), e.titel, "  [intern]" if intern else "", mark))
        if x in gesehen or tiefe >= a.tiefe:
            if tiefe >= a.tiefe and kinder(x) and x not in gesehen:
                out(prefix + "    ... (Tiefe %d erreicht)" % a.tiefe)
            return
        gesehen.add(x)
        for k in kinder(x):
            zeile(k, tiefe + 1, prefix + "    ")

    zeile(start.id, 0, "")


def cmd_bloecke(a):
    st = Store()
    for doc, name in ((st.pub, "DECISIONS.md"), (st.int, "intern")):
        ents = doc.entries()
        for titel, s, e in doc.blocks():
            ids = [x.num for x in ents if s <= x.start < e]
            rng = ("DEC-%03d bis DEC-%03d (%d)" % (min(ids), max(ids), len(ids))) if ids else "keine Einträge"
            out("%-12s Zeile %5d  %s  -  %s" % (name, s + 1, titel[:90], rng))


# ---------------------------------------------------------------- Befehle: schreiben
def kategorie_ok(k):
    """Hauptkategorie (vor ' / ') aus der Liste; Rest frei (z. B. 'UI / Startseite')."""
    haupt = (k or "").split("/")[0].strip().lower()
    return any(c.lower() == haupt for c in KATEGORIEN)


def check_kategorie(k):
    teile = [x.strip() for x in k.split("/")]
    for c in KATEGORIEN:
        if c.lower() == teile[0].lower():
            return " / ".join([c] + [x for x in teile[1:] if x])
    fehler("Kategorie ungültig: %s (erlaubt: %s)" % (k, ", ".join(KATEGORIEN)))


def check_status(s):
    for c in STATUS:
        if c.lower() == s.lower():
            return c
    fehler("Status ungültig: %s (erlaubt: %s)" % (s, ", ".join(STATUS)))


def einzeilig(s):
    return re.sub(r"\s*[\r\n]+\s*", " ", s or "").strip()


def verbotene_begriffe(text):
    return [name for rx, name in VERBOTEN if rx.search(text)]


def cmd_neu(a):
    st = Store()
    kat = check_kategorie(a.kategorie)
    status = check_status(a.status)
    deps = einzeilig(a.abhaengigkeiten) or "–"
    for d in DEC_RX.findall(deps):
        st.find(d)
    new_id = st.next_id()
    felder = [
        ("Status", status), ("Datum", heute() + (" (Entscheidung %s)" % a.datum if a.datum and a.datum != heute() else "")), ("Kategorie", kat), ("Ticket", einzeilig(a.ticket)),
        ("Entscheidung", einzeilig(a.entscheidung)), ("Begründung", einzeilig(a.begruendung) or "–"),
        ("Alternativen", einzeilig(a.alternativen) or "–"), ("Konsequenzen", einzeilig(a.konsequenzen) or "–"),
        ("Risiken", einzeilig(a.risiken)), ("Betroffene Komponenten", einzeilig(a.komponenten) or "–"),
        ("Abhängigkeiten", deps),
    ]
    doc = st.int if a.intern else st.pub
    lines = ["### %s: %s" % (new_id, einzeilig(a.titel))] + [doc.feld(k, v) for k, v in felder if v]
    if not a.intern:
        bad = verbotene_begriffe("\n".join(lines))
        if bad:
            fehler("Verbotene Begriffe für die öffentliche Datei: %s. Nicht erwähnen oder mit --intern erfassen." % ", ".join(bad))
    bstart, bend = ensure_block(doc, a.block)
    thema = finde_thema(doc, bstart, bend, a.thema or "Entscheidungen")
    append_to_section(doc, bstart, bend, "## " + thema, lines, before_ad=True)
    verzeichnis_neu(doc, new_id, einzeilig(a.titel), status, thema)
    doc.save()
    out("Erfasst: %s (%s, %s, %s)%s" % (new_id, status, kat, thema, " [intern]" if a.intern else ""))


def cmd_ergaenzen(a):
    st = Store()
    e, intern = st.find(a.id)
    doc = e.doc
    name = a.feld.strip()
    for f in FELDER:
        if f.lower() == name.lower() or f.lower().replace("ä", "ae").replace("ü", "ue") == name.lower():
            name = f
    text = einzeilig(a.text)
    if name.lower() in ("titel", "title", "ueberschrift", "überschrift"):
        if not intern:
            bad = verbotene_begriffe(text)
            if bad:
                fehler("Verbotene Begriffe für die öffentliche Datei: " + ", ".join(bad))
        doc.lines[e.start] = "### %s: %s" % (e.id, text)
        verzeichnis_titel(doc, e.id, text)
        doc.save()
        out("%s: Titel geändert" % e.id)
        return
    if name not in FELDER:
        fehler("Unbekanntes Feld: %s (erlaubt: %s, Titel)" % (name, ", ".join(FELDER)))
    if name == "Status":
        text = check_status(text)
    if name == "Kategorie":
        text = check_kategorie(text)
    if not intern:
        bad = verbotene_begriffe(text)
        if bad:
            fehler("Verbotene Begriffe für die öffentliche Datei: " + ", ".join(bad))
    fs = e.fields()
    if name in fs:
        s, en, val = fs[name]
        if a.ersetzen or val in ("", "–", "-"):
            neu = text
        else:
            neu = val.rstrip() + (" " if val.rstrip().endswith((".", ";", ":")) else "; ") + text
        doc.lines[s:en + 1] = [doc.feld(name, neu)]
    else:
        order = FELDER.index(name) if name in FELDER else len(FELDER)
        pos = e.end
        for f, (s, en, _) in sorted(fs.items(), key=lambda kv: kv[1][0]):
            if f in FELDER and FELDER.index(f) > order:
                pos = s
                break
        doc.lines[pos:pos] = [doc.feld(name, text)]
    if name == "Status":
        verzeichnis_status(doc, e.id, text)
    doc.save()
    out("%s: %s %s" % (e.id, name, "ersetzt" if a.ersetzen else "ergänzt"))


def cmd_status(a):
    a.feld, a.text, a.ersetzen = "Status", a.status, True
    cmd_ergaenzen(a)


def cmd_ersetzen(a):
    st = Store()
    alt, _ = st.find(a.id)
    neu, _ = st.find(a.durch)
    if alt.id == neu.id:
        fehler("alter und neuer Eintrag sind gleich")
    ns = argparse.Namespace(id=alt.id, feld="Status", text="Superseded", ersetzen=True)
    cmd_ergaenzen(ns)
    st = Store()
    alt, _ = st.find(a.id)
    if ("Ersetzt durch " + neu.id) not in alt.get("Konsequenzen"):
        cmd_ergaenzen(argparse.Namespace(id=alt.id, feld="Konsequenzen", text="Ersetzt durch %s." % neu.id, ersetzen=False))
    st = Store()
    neu, _ = st.find(a.durch)
    if alt.id not in neu.deps():
        cmd_ergaenzen(argparse.Namespace(id=neu.id, feld="Abhängigkeiten", text=alt.id, ersetzen=False))


def cmd_abschnitt(a):
    st = Store()
    doc = st.int if a.intern else st.pub
    text = einzeilig(a.text)
    if not a.intern:
        bad = verbotene_begriffe(text)
        if bad:
            fehler("Verbotene Begriffe für die öffentliche Datei: " + ", ".join(bad))
    bstart, bend = ensure_block(doc, a.block)
    append_to_section(doc, bstart, bend, ABSCHNITTE[a.befehl], ["- " + text])
    doc.save()
    out("Eingetragen in %s" % ABSCHNITTE[a.befehl][3:])


def cmd_erledigt(a):
    """Genau einen offenen Punkt in A-D (alle Blöcke) durchstreichen: '- ~~Text~~ Erledigt <Datum>[, Vermerk].'"""
    st = Store()
    doc = st.int if a.intern else st.pub
    kuerzel = {v: v[3] for v in ABSCHNITTE.values()}
    woerter = [w.lower() for w in a.suche]
    if a.abschnitt and a.abschnitt.upper() not in ("A", "B", "C", "D"):
        fehler("--abschnitt muss A, B, C oder D sein")
    treffer = []
    cur = None
    for i, line in enumerate(doc.lines):
        s = line.strip()
        if s.startswith("#"):
            cur = kuerzel.get(s)
            continue
        if not cur or (a.abschnitt and cur != a.abschnitt.upper()):
            continue
        m = re.match(r"^(\s*(?:-|\d+\.)\s+)(.*)$", line)
        if not m or m.group(2).strip().startswith("~~"):
            continue
        if all(w in m.group(2).lower() for w in woerter):
            treffer.append((i, cur, m.group(1), m.group(2).rstrip()))
    if not treffer:
        fehler("Kein offener Punkt gefunden mit: " + " ".join(a.suche))
    if len(treffer) > 1:
        for _, c, _, t in treffer:
            out("%s  %s" % (c, t[:150]))
        fehler("%d offene Punkte passen; Suche eingrenzen (weitere Wörter oder --abschnitt)" % len(treffer))
    i, c, prefix, text = treffer[0]
    vermerk = einzeilig(a.vermerk).rstrip(".") if a.vermerk else ""
    if vermerk and not a.intern:
        bad = verbotene_begriffe(vermerk)
        if bad:
            fehler("Verbotene Begriffe für die öffentliche Datei: " + ", ".join(bad))
    datum = a.datum or heute()
    doc.lines[i] = "%s~~%s~~ Erledigt %s%s." % (prefix, text, datum, (", " + vermerk) if vermerk else "")
    doc.save()
    out("Erledigt (%s): %s" % (c, text[:120]))


def cmd_intern(a):
    pub = Doc(PUBLIC)
    intd = Doc(INTERN, intern=True)
    moved = []
    for id_ in [norm_id(x) for x in a.ids]:
        hits = [e for e in pub.entries() if e.id == id_]
        if not hits:
            if any(e.id == id_ for e in intd.entries()):
                out("%s ist schon intern" % id_)
                continue
            fehler("Eintrag nicht gefunden: " + id_)
        e = hits[0]
        body = e.body()
        del pub.lines[e.start:e.end]
        while 0 < e.start < len(pub.lines) and pub.lines[e.start].strip() == "" and pub.lines[e.start - 1].strip() == "":
            del pub.lines[e.start]
        bstart, bend = ensure_block(intd, "Ausgelagert aus DECISIONS.md")
        append_to_section(intd, bstart, bend, "## Entscheidungen", body, before_ad=True)
        moved.append(id_)
    if moved:
        intd.save()
        pub.save()
        out("Verschoben (intern): " + ", ".join(moved))


# ---------------------------------------------------------------- Thema und Verzeichnisse (falls die Datei sie führt)
def finde_thema(doc, bstart, bend, thema):
    """Überschrift (ohne '## ') eines bestehenden Abschnitts im Block: exakt, sonst eindeutiger Anfang
    (z. B. '10' -> '10. Benutzeroberfläche und UX'). Unbekannt: unverändert (Abschnitt wird angelegt)."""
    heads = [doc.lines[i][3:].strip() for i in range(bstart, bend) if doc.lines[i].startswith("## ")]
    if thema in heads:
        return thema
    t = thema.strip().rstrip(".").lower()
    hits = [h for h in heads if h.lower().startswith(t + ".") or h.lower().startswith(t + " ") or h.lower() == t]
    if len(hits) == 1:
        return hits[0]
    if len(hits) > 1:
        fehler("Thema mehrdeutig: %s (%s)" % (thema, "; ".join(hits)))
    return thema


def _zeile(doc, titel):
    for i, l in enumerate(doc.lines):
        if l.strip() == titel:
            return i
    return None


def verzeichnis_neu(doc, id_, titel, status, thema):
    """Index-Tabelle ('### Index nach DEC-ID'), Liste je Thema ('**<Thema>**' unter '### Entscheidungen je Thema')
    und Anzahl in '### Themen' nachführen, sofern vorhanden."""
    i = _zeile(doc, "### Index nach DEC-ID")
    if i is not None:
        j = i + 1
        while j < len(doc.lines) and not doc.lines[j].startswith("|"):
            j += 1
        while j < len(doc.lines) and doc.lines[j].startswith("|"):
            j += 1
        doc.lines[j:j] = ["| %s | %s | %s |" % (id_, status, thema)]
    i = _zeile(doc, "### Entscheidungen je Thema")
    if i is not None:
        k = _zeile(doc, "**%s**" % thema)
        if k is not None and k > i:
            j = k + 1
            while j < len(doc.lines) and (doc.lines[j].strip() == "" or doc.lines[j].startswith("- ")):
                j += 1
            while j > k + 1 and doc.lines[j - 1].strip() == "":
                j -= 1
            zusatz = " *(%s)*" % status if status in ("Rejected", "Superseded") else ""
            doc.lines[j:j] = ["- %s: %s%s" % (id_, titel, zusatz)]
    i = _zeile(doc, "### Themen")
    if i is not None:
        for j in range(i + 1, min(i + 60, len(doc.lines))):
            m = re.match(r"^(\d+\. \[)(.*?)(\]\(#[^)]*\) \()(\d+)(\).*)$", doc.lines[j])
            if m and thema.endswith(m.group(2)):
                doc.lines[j] = m.group(1) + m.group(2) + m.group(3) + str(int(m.group(4)) + 1) + m.group(5)
                break


def verzeichnis_status(doc, id_, status):
    for j, l in enumerate(doc.lines):
        m = re.match(r"^\| %s \| [^|]+ \|(.*)$" % re.escape(id_), l)
        if m:
            doc.lines[j] = "| %s | %s |%s" % (id_, status, m.group(1))
        m = re.match(r"^- %s: (.*?)( \*\((?:Rejected|Superseded)\)\*)?$" % re.escape(id_), l)
        if m:
            zusatz = " *(%s)*" % status if status in ("Rejected", "Superseded") else ""
            doc.lines[j] = "- %s: %s%s" % (id_, m.group(1), zusatz)


def verzeichnis_titel(doc, id_, titel):
    for j, l in enumerate(doc.lines):
        m = re.match(r"^- %s: (.*?)( \*\((?:Rejected|Superseded)\)\*)?$" % re.escape(id_), l)
        if m:
            doc.lines[j] = "- %s: %s%s" % (id_, titel, m.group(2) or "")


def update_stats(doc):
    """Tabelle unter '## Statistik' neu berechnen; Anzahl Einträge oder None, wenn der Abschnitt fehlt."""
    ents = doc.entries()
    count = {s: 0 for s in STATUS}
    for e in ents:
        s = e.status()
        count[s] = count.get(s, 0) + 1
    rows = ["| Status | Anzahl |", "|---|---|"] + ["| %s | %d |" % (s, c) for s, c in count.items() if c] + \
           ["| **Total** | **%d** |" % len(ents)]
    for i, l in enumerate(doc.lines):
        if l.strip() in ("## Statistik", "### Statistik"):
            j = i + 1
            while j < len(doc.lines) and not doc.lines[j].startswith("|"):
                j += 1
            k = j
            while k < len(doc.lines) and doc.lines[k].startswith("|"):
                k += 1
            doc.lines[j:k] = rows
            # Kursive Stand-Vermerke direkt unter der Tabelle ("*Stand ...*") veralten, die Tabelle ist immer
            # aktuell: entfernen (Leerzeilen dazwischen zusammenfassen); ohne Vermerk bleibt alles unverändert
            m = n = j + len(rows)
            vermerk = False
            while n < len(doc.lines):
                s = doc.lines[n].strip()
                if re.match(r"^\*Stand\b.*\*$", s):
                    vermerk = True
                elif s:
                    break
                n += 1
            if vermerk:
                doc.lines[m:n] = [""] if n < len(doc.lines) else []
            return len(ents)
    return None


def cmd_offene(a):
    """Punkte der Abschnitte A-D aller Blöcke, eine Zeile je Punkt; durchgestrichene (~~…~~) gelten als erledigt."""
    import re as _re
    doc = Doc(PUBLIC)
    kuerzel = {v: v[3] for v in ABSCHNITTE.values()}   # '## A. Offene …' -> 'A'
    n = 0
    cur = None
    for line in doc.lines:
        s = line.strip()
        if s.startswith("#"):
            cur = kuerzel.get(s)
            continue
        if not cur or (a.abschnitt and cur != a.abschnitt.upper()):
            continue
        m = _re.match(r"^(?:-|\d+\.)\s+(.*)$", s)
        if not m:
            continue
        text = m.group(1).strip()
        if text.startswith("~~"):
            continue
        text = _re.sub(r"\*\*", "", text)
        if not a.voll and len(text) > a.breite:
            text = text[:a.breite - 3] + "..."
        out("%s  %s" % (cur, text))
        n += 1
    if n == 0:
        out("Keine offenen Punkte.")


def cmd_index(a):
    doc = Doc(PUBLIC)
    n = update_stats(doc)
    if n is None:
        fehler("Abschnitt 'Statistik' (## oder ###) nicht gefunden")
    doc.save()
    out("Statistik aktualisiert: %d Einträge" % n)


def cmd_check(a):
    st = Store()
    errors, hints = [], []
    seen = {}
    allids = set()
    for e, intern in st.all():
        where = "intern" if intern else "DECISIONS.md"
        if e.id in seen:
            errors.append("%s doppelt (%s und %s)" % (e.id, seen[e.id], where))
        seen[e.id] = where
        allids.add(e.id)
    for e, intern in st.all():
        fs = e.fields()
        for p in PFLICHT:
            if p not in fs or not fs[p][2]:
                errors.append("%s: Pflichtfeld fehlt: %s" % (e.id, p))
        s = e.status()
        if s and s not in STATUS:
            errors.append("%s: Status ungültig: %s" % (e.id, s))
        k = e.get("Kategorie")
        if k and not kategorie_ok(k):
            hints.append("%s: Kategorie ausserhalb der Liste (Altbestand): %s" % (e.id, k))
        for d in e.deps():
            if d not in allids:
                errors.append("%s: Abhängigkeit %s existiert nicht" % (e.id, d))
        if s == "Superseded" and not re.search(r"Ersetzt durch DEC-\d{3,}", e.text()):
            hints.append("%s: Superseded ohne 'Ersetzt durch DEC-...'" % e.id)
    for i, line in enumerate(st.pub.lines):
        for name in verbotene_begriffe(line):
            errors.append("DECISIONS.md Zeile %d: verbotener Begriff (%s) - auslagern mit 'intern' oder umformulieren" % (i + 1, name))
    for x in errors:
        out("FEHLER   " + x)
    if a.details:
        for x in hints:
            out("Hinweis  " + x)
    out("check: %d Einträge, %d Fehler, %d Hinweise%s" % (len(seen), len(errors), len(hints), "" if a.details or not hints else " (einzeln mit --details)"))
    sys.exit(1 if errors else 0)


def main():
    try:
        sys.stdout.reconfigure(encoding="utf-8")
        sys.stderr.reconfigure(encoding="utf-8")
    except Exception:
        pass
    ap = argparse.ArgumentParser(description="Entscheidungen von %s (docs/DECISIONS.md) lesen und pflegen." % PROJEKT,
                                 formatter_class=argparse.RawDescriptionHelpFormatter, epilog=__doc__.split("\n\n", 2)[2])
    sub = ap.add_subparsers(dest="befehl")

    p = sub.add_parser("zeigen", help="Einträge vollständig zeigen"); p.add_argument("ids", nargs="+"); p.set_defaults(f=cmd_zeigen)
    p = sub.add_parser("suchen", help="Einträge suchen"); p.add_argument("woerter", nargs="+")
    p.add_argument("--status"); p.add_argument("--kategorie"); p.add_argument("--voll", action="store_true")
    p.add_argument("--max", type=int, default=60); p.set_defaults(f=cmd_suchen)
    p = sub.add_parser("baum", help="Abhängigkeitsbaum"); p.add_argument("id"); p.add_argument("--rueckwaerts", action="store_true")
    p.add_argument("--tiefe", type=int, default=12); p.set_defaults(f=cmd_baum)
    p = sub.add_parser("bloecke", help="Blöcke mit Nummernbereich"); p.set_defaults(f=cmd_bloecke)

    p = sub.add_parser("neu", help="neuen Eintrag erfassen")
    p.add_argument("--titel", required=True); p.add_argument("--entscheidung", required=True)
    p.add_argument("--begruendung", required=True); p.add_argument("--kategorie", required=True)
    p.add_argument("--status", default="Accepted"); p.add_argument("--ticket", default="")
    p.add_argument("--alternativen", default=""); p.add_argument("--konsequenzen", default="")
    p.add_argument("--risiken", default=""); p.add_argument("--komponenten", default="")
    p.add_argument("--abhaengigkeiten", default=""); p.add_argument("--block", default="")
    p.add_argument("--thema", default=""); p.add_argument("--datum", default="", help="Entscheidungsdatum, falls nicht heute (yyyy-mm-dd)")
    p.add_argument("--intern", action="store_true"); p.set_defaults(f=cmd_neu)
    p = sub.add_parser("ergaenzen", help="Feld ergänzen oder ersetzen"); p.add_argument("id"); p.add_argument("--feld", required=True)
    p.add_argument("--text", required=True); p.add_argument("--ersetzen", action="store_true"); p.set_defaults(f=cmd_ergaenzen)
    p = sub.add_parser("status", help="Status setzen"); p.add_argument("id"); p.add_argument("status"); p.set_defaults(f=cmd_status)
    p = sub.add_parser("ersetzen", help="Eintrag durch neueren ersetzen"); p.add_argument("id"); p.add_argument("--durch", required=True)
    p.set_defaults(f=cmd_ersetzen)
    for k in ABSCHNITTE:
        p = sub.add_parser(k, help="Punkt in " + ABSCHNITTE[k][3:]); p.add_argument("--text", required=True)
        p.add_argument("--block", default=""); p.add_argument("--intern", action="store_true"); p.set_defaults(f=cmd_abschnitt)
    p = sub.add_parser("erledigt", help="offenen Punkt in A-D durchstreichen")
    p.add_argument("suche", nargs="+", help="Wörter, die im Punkt vorkommen (genau ein Treffer nötig)")
    p.add_argument("--abschnitt", default="", help="A, B, C oder D"); p.add_argument("--vermerk", default="", help="z. B. 'siehe DEC-026'")
    p.add_argument("--datum", default=""); p.add_argument("--intern", action="store_true"); p.set_defaults(f=cmd_erledigt)
    p = sub.add_parser("intern", help="Einträge in die interne Datei verschieben"); p.add_argument("ids", nargs="+")
    p.set_defaults(f=cmd_intern)
    p = sub.add_parser("offene", help="offene Punkte A-D kompakt"); p.add_argument("--abschnitt", default="", help="A, B, C oder D")
    p.add_argument("--voll", action="store_true"); p.add_argument("--breite", type=int, default=160); p.set_defaults(f=cmd_offene)
    p = sub.add_parser("index", help="Statistik neu berechnen"); p.set_defaults(f=cmd_index)
    p = sub.add_parser("check", help="Datei prüfen"); p.add_argument("--details", action="store_true"); p.set_defaults(f=cmd_check)

    a = ap.parse_args()
    if not a.befehl:
        ap.print_help()
        return 1
    a.f(a)
    return 0


if __name__ == "__main__":
    sys.exit(main())
