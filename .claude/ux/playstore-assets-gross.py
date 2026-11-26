# Play-Store-Bilder fuer 7-Zoll-Tablet, 10-Zoll-Tablet und Desktop (UX, SYNC-20261114-328)
# Echte Emulator-Aufnahmen (SRC\<format>\<NN>_<de|en>.png) im Stil der Phone-Bilder (playstore-assets-v2.py):
# Hintergrund background2.png, weisse Schlagzeile (Segoe UI Bold), gelber Schwung, Geraeterahmen.
# Aufruf: python -I playstore-assets-gross.py [format ...]   (tablet7 tablet10 desktop)
import os, sys, time
from PIL import Image, ImageDraw, ImageFont, ImageFilter
ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "AppScreenshots")  # .claude/AppScreenshots
OUT = ROOT + r"\playstore"
SRC = os.environ.get("LS_SRC", r"C:\Users\<Benutzer>\AppData\Local\Temp\claude\e4fd59702c07ccb9\<GUID>\scratchpad\play")
BG0 = Image.open(OUT + r"\background2.png").convert("RGB")
ICON = Image.open(OUT + r"\playstore_icon_512.png").convert("RGBA")
BOLD = r"C:\Windows\Fonts\segoeuib.ttf"
HEAD = {  # Nr: (DE, EN), gleiche Reihenfolge wie bei den Phone-Bildern
 1: ("Fotos und Dateien sicher auf deinen PC", "Photos and files safely on your PC"),
 2: ("Alles gesichert. Leo wacht darüber.", "All backed up. Leo keeps watch."),
 3: ("In wenigen Schritten eingerichtet", "Set up in just a few steps"),
 4: ("Jeder Ordner mit eigenem Profil", "One profile for every folder"),
 5: ("Schutz vor versehentlichem Löschen", "Safeguard against accidental deletion"),
 6: ("Gelöschtes jederzeit zurückholen", "Restore deleted files anytime"),
 7: ("Verschlüsselt in deinem Heimnetz", "Encrypted on your home network"),
 8: ("Klare Hilfe, wenn etwas hakt", "Clear help when something goes wrong"),
}
# Format: Leinwand, Aufnahmebreite im Bild, Schlagzeilengroesse, Rahmenstaerke/Radius, y-Start der Schlagzeile, Symbolgroesse (Hero)
FORMATS = {
 "tablet7":  dict(canvas=(1200, 2133), dev_w=1000, size=80, bez=16, rad=44, y0=70, icon=170, textw=1080),
 "tablet10": dict(canvas=(1600, 2844), dev_w=1330, size=107, bez=21, rad=59, y0=93, icon=227, textw=1440),
 "desktop":  dict(canvas=(1920, 1080), dev_w=1600, size=72, bez=12, rad=28, y0=26, icon=100, textw=1700),
}
def cover(img, size):
    w, h = size; sc = max(w / img.width, h / img.height)
    im = img.resize((int(img.width * sc) + 1, int(img.height * sc) + 1), Image.LANCZOS)
    x, y = (im.width - w) // 2, (im.height - h) // 2
    return im.crop((x, y, x + w, y + h))
def wrap(d, text, font, maxw):
    lines, cur = [], ""
    for wd in text.split():
        t = (cur + " " + wd).strip()
        if d.textlength(t, font=font) <= maxw: cur = t
        else: lines.append(cur); cur = wd
    lines.append(cur); return lines
def shadow_paste(canvas, img, xy, blur=28, off=(0, 26), alpha=150):
    sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0))
    sh.paste((0, 20, 70, alpha), box=(xy[0] + off[0], xy[1] + off[1]), mask=img.split()[3])
    canvas.alpha_composite(sh.filter(ImageFilter.GaussianBlur(blur)))
    canvas.alpha_composite(img, xy)
def headline(canvas, text, cx, y, size, maxw):
    font = ImageFont.truetype(BOLD, size); d0 = ImageDraw.Draw(canvas)
    lines = wrap(d0, text, font, maxw)
    sh = Image.new("RGBA", canvas.size, (0, 0, 0, 0)); sd = ImageDraw.Draw(sh)
    for i, ln in enumerate(lines):
        w = sd.textlength(ln, font=font); sd.text((cx - w / 2, y + i * int(size * 1.2) + 5), ln, font=font, fill=(0, 30, 100, 230))
    canvas.alpha_composite(sh.filter(ImageFilter.GaussianBlur(8)))
    d = ImageDraw.Draw(canvas)
    for i, ln in enumerate(lines):
        w = d.textlength(ln, font=font); d.text((cx - w / 2, y + i * int(size * 1.2)), ln, font=font, fill="white")
    yy = y + len(lines) * int(size * 1.2) + 2
    k = size / 76.0   # gelber Schwung wie im Feature-Bild
    sw = Image.new("RGBA", (int(900 * k) + 10, int(40 * k) + 4), (0, 0, 0, 0)); sd = ImageDraw.Draw(sw)
    sd.polygon([(150 * k, 30 * k), (450 * k, 2 * k), (750 * k, 30 * k), (450 * k, 24 * k)], fill=(255, 205, 20, 255))
    canvas.alpha_composite(sw.filter(ImageFilter.GaussianBlur(0.8)), (int(cx - 450 * k), int(yy)))
    return int(yy + 40 * k)
def make(fmt, nr, lang, path):
    f = FORMATS[fmt]; W, H = f["canvas"]
    c = cover(BG0, (W, H)).convert("RGBA"); y = f["y0"]
    if nr == 1:
        n = f["icon"]; ic = ICON.resize((n, n), Image.LANCZOS); m = Image.new("L", (n, n), 0)
        ImageDraw.Draw(m).rounded_rectangle([0, 0, n - 1, n - 1], radius=int(n * 0.23), fill=255)
        glow = Image.new("RGBA", c.size, (0, 0, 0, 0)); glow.paste((255, 255, 255, 200), box=((W - n) // 2, y), mask=m)
        c.alpha_composite(glow.filter(ImageFilter.GaussianBlur(20))); c.paste(ic, ((W - n) // 2, y), m); y += n + 20
    y = headline(c, HEAD[nr][0 if lang == "de" else 1], W // 2, y, f["size"], f["textw"]) + 24
    shot = Image.open(os.path.join(SRC, fmt, "%02d_%s.png" % (nr, lang))).convert("RGB")
    dw = f["dev_w"]; dh = int(shot.height * dw / shot.width)
    im = shot.resize((dw, dh), Image.LANCZOS).convert("RGBA")
    bez, r = f["bez"], f["rad"]
    dev = Image.new("RGBA", (dw + 2 * bez, dh + 2 * bez), (0, 0, 0, 0))
    ImageDraw.Draw(dev).rounded_rectangle([0, 0, dev.width - 1, dev.height - 1], radius=r + bez, fill=(18, 32, 56, 255))
    mk = Image.new("L", im.size, 0); ImageDraw.Draw(mk).rounded_rectangle([0, 0, dw - 1, dh - 1], radius=r, fill=255)
    dev.paste(im, (bez, bez), mk)
    # Hochformat (Tablets): Geraet unten abschneiden wie bei den Phone-Bildern; Desktop (Querformat): ganzes Geraet verkleinern
    avail = H - y - 20
    if dev.height > avail and fmt in ("tablet7", "tablet10"):
        dev = dev.crop((0, 0, dev.width, avail))
    elif dev.height > avail:
        sc = avail / dev.height; dev = dev.resize((int(dev.width * sc), avail), Image.LANCZOS)
    shadow_paste(c, dev, ((W - dev.width) // 2, y))
    for _try in range(8):
        try: c.convert("RGB").save(path, "PNG", optimize=True); break
        except OSError:
            if _try == 7: raise
            time.sleep(1.5)
if __name__ == "__main__":
    fmts = sys.argv[1:] or list(FORMATS)
    for fmt in fmts:
        for lang in ("de", "en"):
            od = os.path.join(OUT, "%s_%s" % (fmt, lang)); os.makedirs(od, exist_ok=True)
            for nr in range(1, 9):
                if os.path.exists(os.path.join(SRC, fmt, "%02d_%s.png" % (nr, lang))):
                    make(fmt, nr, lang, os.path.join(od, "%02d.png" % nr))
    print("fertig")
