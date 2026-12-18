"""Relief for a skin someone else drew flat: guesses what would stand out and raises it onto the outer
layer, leaving what is already there alone.

- the hair: the colour of the head's top, wherever it reaches down from the top edge of a side;
- narrow bands on the body and limbs (belts, cuffs, collars, the rims of boots): one or two rows
  whose colour differs from the rows above and below.

Then the shadows, as for the skins we draw.
"""
import random

from . import layout, relief
from .sheet import Sheet, shade

HAIR_NEAR = 40
BAND_APART = 38


def _distance(a, b):
    return sum(abs(x - y) for x, y in zip(a[:3], b[:3]))


def _dominant(colors):
    colors = [c for c in colors if c[3] > 0]
    if not colors:
        return None
    best = max(colors, key=lambda c: sum(_distance(c, o) < 30 for o in colors))
    return best


def lift(img, seed=0, hair=True, bands=True, shadows=True):
    sheet = Sheet(img)
    rng = random.Random(seed)
    if hair:
        _hair(sheet, rng)
    if bands:
        for base in ("body", "rarm", "larm", "rleg", "lleg"):
            _bands(sheet, base)
    if shadows:
        relief.shadows(sheet)
    return sheet.img


def _hair(sheet, rng):
    _, _, w, d = layout.faces("head")["top"]
    top = [sheet.get("head", "top", u, v) for u in range(w) for v in range(d)]
    color = _dominant(top)
    if color is None:
        return
    for u in range(w):
        for v in range(d):
            if _distance(sheet.get("head", "top", u, v), color) < HAIR_NEAR and rng.random() < 0.85:
                relief._raise(sheet, "hat", "top", u, v, sheet.get("head", "top", u, v), 4)
    for face in relief.SIDES:
        _, _, w, h = layout.faces("head")[face]
        for u in range(w):
            reach = 0
            while reach < h and _distance(sheet.get("head", face, u, reach), color) < HAIR_NEAR:
                reach += 1
            if face == "front":
                reach = min(reach, 2)  # a fringe, not the eyes
            # A ragged end: the last strand now and then a pixel short.
            if reach > 1 and rng.random() < 0.35:
                reach -= 1
            for v in range(reach):
                relief._raise(sheet, "hat", face, u, v, sheet.get("head", face, u, v), 4)


def _bands(sheet, base):
    over = layout.overlay_of(base)
    for face in relief.SIDES:
        _, _, w, h = layout.faces(base)[face]
        rows = [_dominant([sheet.get(base, face, u, v) for u in range(w)]) for v in range(h)]
        v = 0
        while v < h:
            if rows[v] is None:
                v += 1
                continue
            end = v
            while end + 1 < h and rows[end + 1] is not None and _distance(rows[end + 1], rows[v]) < BAND_APART:
                end += 1
            size = end - v + 1
            before = rows[v - 1] if v > 0 else None
            after = rows[end + 1] if end + 1 < h else None
            apart = all(n is None or _distance(n, rows[v]) >= BAND_APART for n in (before, after))
            if size <= 2 and apart and (before is not None or after is not None):
                for row in range(v, end + 1):
                    for u in range(w):
                        relief._raise(sheet, over, face, u, row, sheet.get(base, face, u, row), 6)
            v = end + 1


def lift_file(source, target, seed=0):
    from PIL import Image

    lift(Image.open(source), seed).save(target)
    return target


__all__ = ["lift", "lift_file", "shade"]
