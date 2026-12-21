"""Where each body part of the equipped-armor model lies on a 64x32 texture (the template Minecraft
has used for the humanoid armor layers for years, confirmed 64x32 against the vanilla 1.21.11 jar;
own copy of the same net-of-a-box idea as skinsmith's layout.py, sized for the armor model instead of
the full 64x64 skin: the armor model has no separate head cube distinct from a hat layer, and arms and
legs are drawn once and mirrored, so there are only 4 parts, not 12).

Coordinates: x to the viewer's right, y up, z toward the viewer, same convention as skinsmith.
"""
from dataclasses import dataclass

SIZE = (64, 32)


@dataclass(frozen=True)
class Part:
    name: str
    sheet: tuple   # (x, y) of the net's corner on the sheet
    size: tuple    # (w, h, d) in pixels
    center: tuple  # (x, y, z) of the box's centre in the model


# A humanoid wearing every piece: helmet on the head, chestplate on body+arms, leggings+boots on the
# legs. One shared texture draws the whole body (as vanilla's layer_1/layer_2 always did): the game
# only shows the parts the equipped pieces cover, but the pixels for all of them live in one PNG.
PARTS = {
    "head": Part("head", (0, 0), (8, 8, 8), (0, 28, 0)),
    "body": Part("body", (16, 16), (8, 12, 4), (0, 18, 0)),
    "arm": Part("arm", (40, 16), (4, 12, 4), (6, 18, 0)),   # shared by both arms, mirrored
    "leg": Part("leg", (0, 16), (4, 12, 4), (2, 6, 0)),     # shared by both legs, mirrored
}

FACES = ("top", "bottom", "right", "front", "left", "back")


def faces(part):
    """The faces of a part on the sheet: name -> (x0, y0, w, h)."""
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
