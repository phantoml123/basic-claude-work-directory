"""Contact sheet of GIF frames for checking diagrams: python3 tools/render_sheet.py out.png name1 name2 ..."""
import os
import sys

from PIL import Image, ImageSequence

from diagramkit import OUT

fw, fh = 360, 225
out, names = sys.argv[1], sys.argv[2:]
sheet = Image.new("RGB", (fw * 3 + 20, (fh + 10) * len(names)), (45, 45, 45))
for r, n in enumerate(names):
    frames = [f.convert("RGB") for f in ImageSequence.Iterator(Image.open(os.path.join(OUT, n + ".gif")))]
    for c, p in enumerate([0.0, 0.4, 0.75]):
        sheet.paste(frames[int(p * len(frames))].resize((fw, fh), Image.LANCZOS), (c * (fw + 10), r * (fh + 10)))
sheet.save(out)
