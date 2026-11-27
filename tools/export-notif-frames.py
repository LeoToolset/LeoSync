# -*- coding: utf-8 -*-
"""
Erzeugt die verkleinerten Laufbilder fuer die Fortschritts-Benachrichtigung (SYNC-20261126-612).

Quelle:  app/src/main/res/drawable-nodpi/anim_dog_*.png  (feste Quell-Assets, bleiben unveraendert)
Ziel:    app/src/main/res/drawable-nodpi/notif_dog_*.png (nur fuer layout/notif_dog_flipper.xml)

Grund: Android prueft den Bildspeicher eigener Benachrichtigungs-Layouts (alle Bilder, entpackt,
4 Byte je Pixel). Verwerfschwelle laut SDK (config_notificationStripRemoteViewSizeBytes):
5 000 000 Byte, ab targetSdk 37. 16 Bilder mit 272 px = 4 734 976 Byte (plus ca. 86 KB Rest).
Angezeigt werden hoechstens 64 dp = 256 px bei 4x. Das Budget prueft NotifDogBudgetTest.

Nach jeder Aenderung an anim_dog_*.png erneut ausfuehren:  python tools/export-notif-frames.py
"""
import argparse
import glob
import os
import re

from PIL import Image

SIZE = 272


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    ap = argparse.ArgumentParser(description='Verkleinerte Laufbilder fuer die Benachrichtigung erzeugen')
    ap.add_argument('--dir', default=os.path.join(root, 'app', 'src', 'main', 'res', 'drawable-nodpi'))
    ap.add_argument('--size', type=int, default=SIZE)
    args = ap.parse_args()

    sources = sorted(glob.glob(os.path.join(args.dir, 'anim_dog_*.png')))
    if not sources:
        raise SystemExit('Keine anim_dog_*.png gefunden in ' + args.dir)
    for path in sources:
        number = re.search(r'anim_dog_(\d+)\.png$', path).group(1)
        with Image.open(path) as img:
            # Mit vormultipliziertem Alpha skalieren, sonst entstehen Farbsaeume an der Aussenlinie
            small = img.convert('RGBA').convert('RGBa').resize((args.size, args.size), Image.LANCZOS)
        small.convert('RGBA').save(os.path.join(args.dir, 'notif_dog_%s.png' % number), optimize=True)
    total = len(sources) * args.size * args.size * 4
    print('%d Bilder mit %d px, entpackt %d Byte' % (len(sources), args.size, total))


if __name__ == '__main__':
    main()
