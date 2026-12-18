"""Depth on a skin without mods: the outer layer sits half a pixel (a quarter on the body and limbs)
off the base, so whatever is painted there stands out, and whatever is left clear shows the base
beneath. Each function here raises one kind of thing onto the outer layer, only where it is still
clear (what the outfit already put there wins), and `shadows` darkens the base just below what
stands out, as if it cast a shadow, so the step reads even in flat light.
"""
from . import layout
from .sheet import shade

SIDES = ("front", "right", "back", "left")


def _raise(sheet, part, face, u, v, color, lift=6):
    if not sheet.opaque(part, face, u, v):
        sheet.set(part, face, u, v, shade(color, lift))


def hair(sheet, color, rng, long=False, covered=False, fringe=True):
    """Hair as strands on the hat layer: a ragged edge over the brow, locks down the sides and the
    back, gaps here and there so the scalp beneath shows. covered: under a hat, only what shows
    below it."""
    top = 0 if covered else -1
    if not covered:
        for v in range(8):
            for u in range(8):
                if rng.random() < 0.85:
                    _raise(sheet, "hat", "top", u, v, shade(color, rng.randint(-10, 10)))
    for face in ("right", "back", "left"):
        for u in range(8):
            reach = (7 if long else 4) + rng.randint(-1, 1) if face == "back" else (6 if long else 3) + rng.randint(-1, 0)
            # Keep the face's side clear by the eyes: the lock runs down the back half of a side.
            near_face = (face == "right" and u >= 5) or (face == "left" and u <= 2)
            if near_face and not long:
                reach = min(reach, 2)
            for v in range(max(0, top + 1), min(8, reach)):
                if rng.random() < 0.9:
                    _raise(sheet, "hat", face, u, v, shade(color, rng.randint(-12, 6) - v * 2))
    if fringe:
        for u in range(8):
            reach = 1 + (rng.random() < 0.45) + (u in (0, 7))
            if long and u in (0, 7):
                reach = 7
            for v in range(max(0, top + 1), reach):
                _raise(sheet, "hat", "front", u, v, shade(color, rng.randint(-8, 8)))


def beard(sheet, color, rng, full=True):
    """A beard standing out from the chin and the jaw, the mouth left clear."""
    for u in range(8):
        for v in range(5 if full else 6, 8):
            if (v == 6 and u in (3, 4)) or (v == 5 and u in (3, 4)):
                continue  # the mouth and the lip above it
            if rng.random() < 0.92:
                _raise(sheet, "hat", "front", u, v, shade(color, rng.randint(-10, 4)))
    for face, us in (("right", (5, 6, 7)), ("left", (0, 1, 2))):
        for u in us:
            for v in range(5, 8):
                _raise(sheet, "hat", face, u, v, shade(color, rng.randint(-12, 0)))
    for u in range(8):
        for v in range(5, 8):
            if rng.random() < 0.7:
                _raise(sheet, "hat", "bottom", u, v, shade(color, -15))


def band(sheet, overlay, row, color, faces=SIDES, lift=8):
    """A band all round a part on its outer layer: a belt, a cuff, a boot's rim, a collar."""
    for face in faces:
        _, _, w, _ = layout.faces(overlay)[face]
        for u in range(w):
            _raise(sheet, overlay, face, u, row, color, lift)


def buckle(sheet, row, color):
    for u in (3, 4):
        sheet.set("jacket", "front", u, row, shade(color, 30))


def strap(sheet, color, rng):
    """A strap across the chest, from the right shoulder to the left hip, front and back."""
    for v in range(12):
        u = min(7, v * 8 // 12)
        _raise(sheet, "jacket", "front", u, v, shade(color, rng.randint(-6, 6)))
        _raise(sheet, "jacket", "back", 7 - u, v, shade(color, rng.randint(-6, 6) - 8))


def shadows(sheet, depth=22, highlight=10):
    """Darkens the base just below what stands out on the outer layer, and lights the top edge of
    what stands out, on the four sides of every part."""
    for base in layout.BASE:
        over = layout.overlay_of(base)
        for face in SIDES:
            _, _, w, h = layout.faces(base)[face]
            for u in range(w):
                for v in range(h):
                    above = v > 0 and sheet.opaque(over, face, u, v - 1)
                    here = sheet.opaque(over, face, u, v)
                    if above and not here and sheet.opaque(base, face, u, v):
                        sheet.set(base, face, u, v, shade(sheet.get(base, face, u, v), -depth))
                    if here and not above and v > 0:
                        sheet.set(over, face, u, v, shade(sheet.get(over, face, u, v), highlight),
                                  sheet.get(over, face, u, v)[3])
