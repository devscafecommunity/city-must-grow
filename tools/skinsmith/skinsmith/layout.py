"""The 64x64 skin sheet: where each face of each part of the player's model lies, for the base layer
and the outer (overlay) layer, and where each part sits in the model, in model pixels.

Coordinates of the model: x to the viewer's right when the person faces them, y up, z toward the
viewer. The person's right arm is on the viewer's left (x < 0).
"""
from dataclasses import dataclass

SIZE = 64


@dataclass(frozen=True)
class Part:
    """A box of the model: its net's corner on the sheet, its size (w, h, d), where its centre
    sits in the model, and how much its overlay stands out (pixels each side)."""
    name: str
    sheet: tuple          # (x, y) of the net on the sheet
    size: tuple           # (w, h, d) in pixels
    center: tuple         # (x, y, z) of the box's centre in the model
    overlay: str | None = None   # the part's outer layer, if any
    inflate: float = 0.0  # how far the overlay stands out


PARTS = {
    "head": Part("head", (0, 0), (8, 8, 8), (0, 28, 0), overlay="hat"),
    "hat": Part("hat", (32, 0), (8, 8, 8), (0, 28, 0), inflate=0.5),
    "body": Part("body", (16, 16), (8, 12, 4), (0, 18, 0), overlay="jacket"),
    "jacket": Part("jacket", (16, 32), (8, 12, 4), (0, 18, 0), inflate=0.25),
    "rarm": Part("rarm", (40, 16), (4, 12, 4), (-6, 18, 0), overlay="rsleeve"),
    "rsleeve": Part("rsleeve", (40, 32), (4, 12, 4), (-6, 18, 0), inflate=0.25),
    "larm": Part("larm", (32, 48), (4, 12, 4), (6, 18, 0), overlay="lsleeve"),
    "lsleeve": Part("lsleeve", (48, 48), (4, 12, 4), (6, 18, 0), inflate=0.25),
    "rleg": Part("rleg", (0, 16), (4, 12, 4), (-2, 6, 0), overlay="rpants"),
    "rpants": Part("rpants", (0, 32), (4, 12, 4), (-2, 6, 0), inflate=0.25),
    "lleg": Part("lleg", (16, 48), (4, 12, 4), (2, 6, 0), overlay="lpants"),
    "lpants": Part("lpants", (0, 48), (4, 12, 4), (2, 6, 0), inflate=0.25),
}

BASE = ("head", "body", "rarm", "larm", "rleg", "lleg")
FACES = ("top", "bottom", "right", "front", "left", "back")


def faces(part):
    """The faces of a part on the sheet: name -> (x0, y0, w, h). 'right' is the person's right side
    (the viewer's left), 'left' theirs."""
    p = PARTS[part]
    x, y = p.sheet
    w, h, d = p.size
    return {
        "top": (x + d, y, w, d),
        "bottom": (x + d + w, y, w, d),
        "right": (x, y + d, d, h),
        "front": (x + d, y + d, w, h),
        "left": (x + d + w, y + d, d, h),
        "back": (x + d + w + d, y + d, w, h),
    }


def overlay_of(part):
    return PARTS[part].overlay


def base_of(overlay):
    for name, p in PARTS.items():
        if p.overlay == overlay:
            return name
    return None
