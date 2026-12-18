"""A skin being drawn: a 64x64 RGBA sheet painted part by part, face by face."""
from PIL import Image

from . import layout

LIGHT = {"top": 10, "front": 0, "right": -14, "left": -14, "back": -20, "bottom": -26}


def shade(color, amount):
    return tuple(max(0, min(255, int(c + amount))) for c in color[:3])


class Sheet:
    def __init__(self, img=None):
        self.img = img.convert("RGBA").copy() if img is not None else Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        if self.img.size != (64, 64):
            raise ValueError(f"a skin is 64x64, this one is {self.img.size}")

    def get(self, part, face, u, v):
        x0, y0, _, _ = layout.faces(part)[face]
        return self.img.getpixel((x0 + u, y0 + v))

    def set(self, part, face, u, v, color, alpha=255):
        x0, y0, _, _ = layout.faces(part)[face]
        self.img.putpixel((x0 + u, y0 + v), (*color[:3], alpha))

    def clear(self, part, face, u, v):
        x0, y0, _, _ = layout.faces(part)[face]
        self.img.putpixel((x0 + u, y0 + v), (0, 0, 0, 0))

    def opaque(self, part, face, u, v):
        return self.get(part, face, u, v)[3] > 0

    def paint(self, part, fn, rng, sides=layout.FACES, light=True, grain=6, keep=False):
        """Paints a part: fn(face, u, v, w, h) -> colour or None (left as it is). With keep, only where
        nothing is painted yet: what is there wins."""
        for face, (_, _, w, h) in layout.faces(part).items():
            if face not in sides:
                continue
            for v in range(h):
                for u in range(w):
                    color = fn(face, u, v, w, h)
                    if color is None or (keep and self.opaque(part, face, u, v)):
                        continue
                    amount = (LIGHT[face] if light else 0) + (rng.randint(-grain, grain) if grain else 0)
                    self.set(part, face, u, v, shade(color, amount))

    def coverage(self, part):
        """The share of a part's faces that are painted."""
        total = painted = 0
        for face, (_, _, w, h) in layout.faces(part).items():
            for v in range(h):
                for u in range(w):
                    total += 1
                    painted += self.opaque(part, face, u, v)
        return painted / total
