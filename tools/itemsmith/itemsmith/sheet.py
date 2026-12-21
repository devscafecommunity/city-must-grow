"""A 64x32 armor texture being painted, part by part, face by face (own small copy of skinsmith's
Sheet, sized for the armor template instead of the 64x64 skin)."""
from PIL import Image

from . import layout


def shade(color, amount):
    return tuple(max(0, min(255, int(c + amount))) for c in color[:3])


class Sheet:
    def __init__(self, img=None):
        self.img = img.convert("RGBA").copy() if img is not None else Image.new("RGBA", layout.SIZE, (0, 0, 0, 0))
        if self.img.size != layout.SIZE:
            raise ValueError(f"an armor texture is {layout.SIZE}, this one is {self.img.size}")

    def get(self, part, face, u, v):
        x0, y0, _, _ = layout.faces(part)[face]
        return self.img.getpixel((x0 + u, y0 + v))

    def set(self, part, face, u, v, color, alpha=255):
        x0, y0, _, _ = layout.faces(part)[face]
        self.img.putpixel((x0 + u, y0 + v), (*color[:3], alpha))

    def opaque(self, part, face, u, v):
        return self.get(part, face, u, v)[3] > 0

    def paint(self, part, fn, sides=layout.FACES, shade_by=None):
        """Paints a part: fn(face, u, v, w, h) -> colour or None (left clear). shade_by(face) ->
        extra brightness, if given (a cheap directional light, as skinsmith's sheet does)."""
        for face, (_, _, w, h) in layout.faces(part).items():
            if face not in sides:
                continue
            for v in range(h):
                for u in range(w):
                    color = fn(face, u, v, w, h)
                    if color is None:
                        continue
                    amount = shade_by(face) if shade_by else 0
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
