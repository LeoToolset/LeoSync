#!/usr/bin/env python3
"""decisions-Selbsttest.py - prüft tools/decisions.py auf Kopien in einem Temp-Ordner (beide Feldformate,
Blöcke, Themen, Index/Themenliste, Statistik, A-D-Listen, check). Aufruf: python tools/decisions-Selbsttest.py
Exit 0 alle bestanden, 1 sonst. Schreibt nur in den Temp-Ordner."""
import os
import subprocess
import sys
import tempfile

try:
    sys.stdout.reconfigure(encoding="utf-8")
except Exception:
    pass
SKRIPT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "decisions.py")
ok = fehler = 0


def run(docs, *args):
    env = dict(os.environ, LEO_DOCS_DIR=docs, PYTHONIOENCODING="utf-8")
    p = subprocess.run([sys.executable, SKRIPT] + list(args), capture_output=True, text=True, encoding="utf-8", env=env)
    return p.returncode, p.stdout + p.stderr


def pruefe(name, bed, detail=""):
    global ok, fehler
    if bed:
        ok += 1
        print("OK      " + name)
    else:
        fehler += 1
        print("FEHLER  " + name + " | " + detail[:400])


def lies(docs):
    with open(os.path.join(docs, "DECISIONS.md"), encoding="utf-8") as f:
        return f.read()


# Arbeitsordner im Projekt unter tmp/ (nicht %TMP%: Virenschutz; tmp/ ist in .gitignore)
TMP_PROJEKT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "tmp")
os.makedirs(TMP_PROJEKT, exist_ok=True)
tmp = tempfile.mkdtemp(prefix="decisions-selbsttest-", dir=TMP_PROJEKT)

# 1. Neue Datei im Format "Name: Wert" mit Blöcken und Themen
a = os.path.join(tmp, "a")
os.makedirs(a)
with open(os.path.join(a, "DECISIONS.md"), "w", encoding="utf-8") as f:
    f.write("# Entscheidungen – Test\n\n## Statistik\n\n| Status | Anzahl |\n|---|---|\n| **Total** | **0** |\n")
c, o = run(a, "neu", "--titel", "Erste", "--entscheidung", "E1", "--begruendung", "B1", "--kategorie", "arbeitsweise",
           "--block", "Sitzung 1", "--thema", "Rollen", "--datum", "2020-01-02")
t = lies(a)
pruefe("neu legt Block, Thema und DEC-001 an", c == 0 and "# Sitzung 1 (Arbeit vom" in t and "## Rollen" in t and "### DEC-001: Erste" in t, o + t)
pruefe("Format 'Name: Wert', Kategorie normalisiert, Entscheidungsdatum", "Kategorie: Arbeitsweise" in t and "(Entscheidung 2020-01-02)" in t, t)
c, o = run(a, "neu", "--titel", "Zweite", "--entscheidung", "E2", "--begruendung", "B2", "--kategorie", "UI / Startseite",
           "--block", "Sitzung 1", "--thema", "Rollen", "--abhaengigkeiten", "DEC-001")
t = lies(a)
pruefe("gleicher Block wiederverwendet, Unterkategorie erlaubt", c == 0 and t.count("# Sitzung 1") == 1 and "Kategorie: UI / Startseite" in t, o + t)
c, o = run(a, "status", "2", "Implemented")
c2, o2 = run(a, "ergaenzen", "DEC-001", "--feld", "Konsequenzen", "--text", "K1")
c3, o3 = run(a, "offen", "--text", "Punkt offen", "--block", "Sitzung 1")
t = lies(a)
pruefe("status, ergaenzen, offen", c == c2 == c3 == 0 and "Status: Implemented" in t and "Konsequenzen: K1" in t and "- Punkt offen" in t, o + o2 + o3 + t)
pruefe("Statistik nachgeführt", "| Accepted | 1 |" in t and "| Implemented | 1 |" in t and "| **Total** | **2** |" in t, t)
c, o = run(a, "ersetzen", "1", "--durch", "2")
t = lies(a)
pruefe("ersetzen: Superseded mit Verweis", c == 0 and "Status: Superseded" in t and "Ersetzt durch DEC-002" in t, o + t)
c, o = run(a, "suchen", "zweite")
pruefe("suchen findet Titel", c == 0 and "DEC-002" in o, o)
c, o = run(a, "baum", "2")
pruefe("baum zeigt Abhängigkeit", c == 0 and "DEC-001" in o, o)
c, o = run(a, "check")
pruefe("check ohne Fehler", c == 0 and "0 Fehler" in o, o)
c, o = run(a, "neu", "--titel", "X", "--entscheidung", "E", "--begruendung", "B", "--kategorie", "Gibtsnicht")
pruefe("ungültige Kategorie: Exit 1", c == 1, o)

# 2. Format '- **Name:** Wert' mit Themen-Abschnitten, Index und Themenliste (wie LeoSync)
b = os.path.join(tmp, "b")
os.makedirs(b)
with open(os.path.join(b, "DECISIONS.md"), "w", encoding="utf-8") as f:
    f.write("\n".join([
        "# Entscheidungen – Test B", "", "### Statistik", "", "| Status | Anzahl |", "|---|---|", "| Implemented | 9 |", "| **Total** | **9** |", "",
        "## Inhaltsübersicht", "", "### Themen", "", "1. [Eins](#1-eins) (1) – a.", "2. [Zwei](#2-zwei) (1) – b.", "",
        "### Entscheidungen je Thema", "", "**1. Eins**", "", "- DEC-001: Alt eins", "", "**2. Zwei**", "", "- DEC-002: Alt zwei", "",
        "### Index nach DEC-ID", "", "| ID | Status | Abschnitt |", "|---|---|---|", "| DEC-001 | Implemented | 1. Eins |", "| DEC-002 | Implemented | 2. Zwei |", "",
        "---", "", "## 1. Eins", "", "### DEC-001: Alt eins", "- **Status:** Implemented *(1.0)*", "- **Datum:** 2020-01-01", "- **Kategorie:** UI",
        "- **Entscheidung:** a", "", "## 2. Zwei", "", "### DEC-002: Alt zwei", "- **Status:** Implemented", "- **Datum:** 2020-01-01", "- **Kategorie:** UI",
        "- **Entscheidung:** b", "", "## A. Offene Entscheidungen", "", "1. **Alt**: x", "", "## B. Änderungsbedarf an bestehenden Entscheidungen", ""]) + "\n")
c, o = run(b, "neu", "--titel", "Neu zwei", "--entscheidung", "c", "--begruendung", "d", "--kategorie", "UI", "--thema", "2")
t = lies(b)
pruefe("Thema über Anfang '2' gefunden, Format fett", c == 0 and "### DEC-003: Neu zwei\n- **Status:** Accepted" in t and t.index("### DEC-003") > t.index("## 2. Zwei"), o + t)
pruefe("Index, Themenliste und Zähler nachgeführt", "| DEC-003 | Accepted | 2. Zwei |" in t and "- DEC-003: Neu zwei" in t and "(#2-zwei) (2)" in t, t)
pruefe("Statuswort mit Zusatz gezählt (Statistik neu)", "| Implemented | 2 |" in t and "| **Total** | **3** |" in t, t)
c, o = run(b, "status", "3", "Rejected")
c2, o2 = run(b, "offen", "--text", "Neu offen")
t = lies(b)
pruefe("Status in Index und Themenliste, nummerierte Liste fortgesetzt", c == c2 == 0 and "| DEC-003 | Rejected | 2. Zwei |" in t and "- DEC-003: Neu zwei *(Rejected)*" in t and "2. Neu offen" in t, o + o2 + t)
c, o = run(b, "check")
pruefe("check ohne Fehler (fett)", c == 0, o)
with open(os.path.join(b, "DECISIONS.md"), "a", encoding="utf-8") as f:
    f.write("3. ~~Erledigt~~ – fertig\n")
c, o = run(b, "offene")
c2, o2 = run(a, "offene", "--abschnitt", "A")
pruefe("offene: nummerierte und - Punkte, ohne Fett, ohne ~~erledigte~~, Filter Abschnitt",
       c == 0 and "A  Alt: x" in o and "A  Neu offen" in o and "Erledigt" not in o and c2 == 0 and "A  Punkt offen" in o2, o + " | " + o2)

# 3. erledigt: genau einen offenen Punkt durchstreichen
c, o = run(b, "erledigt", "neu", "OFFEN", "--abschnitt", "A", "--vermerk", "siehe DEC-003", "--datum", "2020-02-03")
t = lies(b)
c2, o2 = run(b, "offene")
pruefe("erledigt: nummerierter Punkt durchgestrichen mit Datum und Vermerk, offene ohne ihn",
       c == 0 and "2. ~~Neu offen~~ Erledigt 2020-02-03, siehe DEC-003." in t and "Neu offen" not in o2 and "A  Alt: x" in o2, o + t + o2)
c, o = run(b, "erledigt", "Erledigt")
pruefe("erledigt: schon durchgestrichene Punkte zählen nicht (Exit 1)", c == 1 and "Kein offener Punkt" in o, o)
c, o = run(a, "offen", "--text", "Punkt zwei", "--block", "Sitzung 1")
c2, o2 = run(a, "erledigt", "Punkt")
t = lies(a)
pruefe("erledigt: mehrdeutige Suche Exit 1, Datei unverändert", c == 0 and c2 == 1 and "2 offene Punkte" in o2 and "~~" not in t, o + o2)
c, o = run(a, "erledigt", "Punkt", "zwei")
t = lies(a)
pruefe("erledigt: '-'-Punkt ohne Vermerk, check ohne Fehler", c == 0 and "- ~~Punkt zwei~~ Erledigt " in t and "- Punkt offen" in t and run(a, "check")[0] == 0, o + t)
c, o = run(a, "erledigt", "x", "--abschnitt", "E")
pruefe("erledigt: ungültiger Abschnitt Exit 1", c == 1, o)

# 4. index entfernt veraltete Stand-Vermerke unter der Statistik, sonst bleibt der Abschnitt unverändert
s = os.path.join(tmp, "s")
os.makedirs(s)
kopf = ["# Test S", "", "### Statistik", "", "| Status | Anzahl |", "|---|---|", "| **Total** | **0** |", ""]
rest = ["---", "", "## 1. Eins", "", "*Stand 2020-01-01: Text bleibt (nicht unter der Tabelle).*", "",
        "### DEC-001: Eins", "- **Status:** Implemented", "- **Datum:** 2020-01-01", "- **Kategorie:** UI", "- **Entscheidung:** a", ""]
with open(os.path.join(s, "DECISIONS.md"), "w", encoding="utf-8") as f:
    f.write("\n".join(kopf + ["*Stand 2020-01-02 (0.1): fortgeschrieben.*", "", "*Stand 2020-01-01: nachgezählt (alt).*", ""] + rest) + "\n")
c, o = run(s, "index")
t = lies(s)
pruefe("index: Stand-Vermerke unter der Tabelle entfernt, eine Leerzeile vor ---, übrige Stand-Zeilen bleiben",
       c == 0 and "fortgeschrieben" not in t and "nachgezählt (alt)" not in t and "| **Total** | **1** |\n\n---\n" in t
       and "Text bleibt" in t, o + t)
vorher = t
c, o = run(s, "index")
pruefe("index: ohne Vermerk unverändert", c == 0 and lies(s) == vorher, o)

print("")
print("Ergebnis: %d bestanden, %d fehlgeschlagen. Ordner: %s" % (ok, fehler, tmp))
sys.exit(1 if fehler else 0)
