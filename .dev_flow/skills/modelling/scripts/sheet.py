#!/usr/bin/env python3
"""One picture of several, to look at them in one read: python3 -I sheet.py out.png <columns> <width of one> a.png b.png@x0,y0,x1,y1 ...
The part after @ is a crop in pixels of that picture; the file name is written on each."""
import sys
from PIL import Image, ImageDraw, ImageFont
if len(sys.argv) < 5: sys.exit(__doc__)
try: font = ImageFont.truetype("DejaVuSans.ttf", 12)      # the built-in font has no Cyrillic
except OSError: font = None
out, cols, w = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]); ims = []
for a in sys.argv[4:]:
    f, _, c = a.partition('@'); im = Image.open(f).convert('RGB')
    if c: im = im.crop(tuple(map(int, c.split(','))))
    im = im.resize((w, round(im.height * w / im.width)), Image.LANCZOS); ImageDraw.Draw(im).text((4, 4), f.rsplit('/', 1)[-1], fill='red', font=font); ims.append(im)
h = max(i.height for i in ims); s = Image.new('RGB', (w * cols, h * -(-len(ims) // cols)))
for n, i in enumerate(ims): s.paste(i, (n % cols * w, n // cols * h))
s.save(out); print(out, s.size)
