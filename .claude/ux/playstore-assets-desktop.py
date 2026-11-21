# Play-Store-Bilder "Desktop" (1920x1080), Neufassung (UX, Rueckmeldung des Inhabers 2026-11-21):
# Statt eines Querformat-Tablets mit eingebettetem Hochformat-Fenster wird nur das App-Fenster aus der
# Desktop-Aufnahme (1920x1080, Fenster x 360..1559, y 58..1079) ausgeschnitten und als Fenster rechts gezeigt;
# links Symbol (nur Bild 1), Schlagzeile und gelber Schwung. Kein Hintergrundbild des Emulators, keine Launcher-Symbole.
# Aufruf: python -I playstore-assets-desktop.py
import os, sys, time, importlib.util
from PIL import Image, ImageDraw, ImageFilter
HERE = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location("gross", os.path.join(HERE, "playstore-assets-gross.py"))
g = importlib.util.module_from_spec(spec); spec.loader.exec_module(g)
SRC = os.environ.get("LS_SRC", g.OUT + r"\original\gross_0.24.8\desktop")
W, H = 1920, 1080
WIN = (360, 58, 1560, 1080)          # Fenster im Original
RAD = 22                              # Rundung der oberen Fensterecken
WX, WY = 690, 29                      # Fensterposition im Bild (Fenster 1200x1022, rundum ca. 30 px Rand)
TEXT_X, TEXT_W, SIZE = 60, 590, 76

def window(shot):
    win = shot.crop(WIN).convert("RGBA")
    m = Image.new("L", win.size, 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, win.width - 1, win.height - 1], radius=RAD, fill=255)
    win.putalpha(m)
    edge = Image.new("RGBA", win.size, (0, 0, 0, 0))   # feiner heller Rand wie ein Fensterrahmen
    ImageDraw.Draw(edge).rounded_rectangle([0, 0, win.width - 1, win.height - 1], radius=RAD, outline=(255, 255, 255, 120), width=2)
    win.alpha_composite(edge)
    return win

def make(nr, lang, path):
    c = g.cover(g.BG0, (W, H)).convert("RGBA")
    shot = Image.open(os.path.join(SRC, "%02d_%s.png" % (nr, lang)))
    win = window(shot)
    # Text links, senkrecht mittig im Bereich links vom Fenster
    text = g.HEAD[nr][0 if lang == "de" else 1]
    font = g.ImageFont.truetype(g.BOLD, SIZE)
    lines = g.wrap(ImageDraw.Draw(c), text, font, TEXT_W)
    icon_h = 150 + 30 if nr == 1 else 0
    block = icon_h + len(lines) * int(SIZE * 1.2) + int(40 * SIZE / 76.0) + 10
    y = max(60, (H - block) // 2 - 10)
    cx = TEXT_X + TEXT_W // 2
    if nr == 1:
        n = 150; ic = g.ICON.resize((n, n), Image.LANCZOS); m = Image.new("L", (n, n), 0)
        ImageDraw.Draw(m).rounded_rectangle([0, 0, n - 1, n - 1], radius=int(n * 0.23), fill=255)
        glow = Image.new("RGBA", c.size, (0, 0, 0, 0)); glow.paste((255, 255, 255, 200), box=(cx - n // 2, y), mask=m)
        c.alpha_composite(glow.filter(ImageFilter.GaussianBlur(20))); c.paste(ic, (cx - n // 2, y), m); y += n + 30
    g.headline(c, text, cx, y, SIZE, TEXT_W)
    g.shadow_paste(c, win, (WX, WY), blur=26, off=(0, 18), alpha=170)
    for _try in range(8):
        try: c.convert("RGB").save(path, "PNG", optimize=True); break
        except OSError:
            if _try == 7: raise
            time.sleep(1.5)

if __name__ == "__main__":
    for lang in ("de", "en"):
        od = os.path.join(g.OUT, "desktop_%s" % lang); os.makedirs(od, exist_ok=True)
        for nr in range(1, 9):
            if os.path.exists(os.path.join(SRC, "%02d_%s.png" % (nr, lang))):
                make(nr, lang, os.path.join(od, "%02d.png" % nr))
    print("fertig")
