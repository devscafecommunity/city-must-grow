"""Draws the mod's item icons: flat 16x16 RGBA pixel art, deterministic, Pillow-based — the same
style client-common/tools/item_icons.py already uses for the kingdom map, extended here with a small
catalogue that includes the demo wearable set's four pieces.
"""
from PIL import Image

TRANSPARENT = (0, 0, 0, 0)


def _blank():
    return Image.new("RGBA", (16, 16), TRANSPARENT)


def _fill(img, cells, color):
    px = img.load()
    for x, y in cells:
        px[x, y] = color


def pilgrim_hood(cloth=(176, 164, 128, 255), trim=(120, 72, 48, 255)):
    """A pointed hood seen from the side: a rounded crown and a hanging tail."""
    img = _blank()
    dark = (cloth[0] - 30, cloth[1] - 28, cloth[2] - 22, 255)
    crown = [(x, y) for y in range(3, 9) for x in range(5, 12) if not (y == 3 and x in (5, 11))]
    _fill(img, crown, cloth)
    _fill(img, [(5, 4), (11, 4), (5, 8), (11, 8)], dark)
    tail = [(10, 9), (11, 9), (11, 10), (12, 10), (12, 11), (11, 11)]
    _fill(img, tail, dark)
    _fill(img, [(7, 6), (8, 6)], trim)  # a brow band
    return img


def pilgrim_cloak(cloth=(176, 164, 128, 255), trim=(120, 72, 48, 255)):
    """A travelling cloak, clasped at the throat, flared at the hem."""
    img = _blank()
    dark = (cloth[0] - 30, cloth[1] - 28, cloth[2] - 22, 255)
    body = [(x, y) for y in range(2, 14) for x in range(4, 12)]
    _fill(img, body, cloth)
    hem = [(3, 13), (12, 13), (3, 12), (12, 12)]
    _fill(img, hem, dark)
    for y in range(2, 14):
        img.putpixel((4, y), dark)
        img.putpixel((11, y), dark)
    _fill(img, [(7, 2), (8, 2), (7, 3), (8, 3)], trim)  # the clasp
    return img


def pilgrim_leggings(cloth=(176, 164, 128, 255), trim=(120, 72, 48, 255)):
    """Two legs, parted at the knee."""
    img = _blank()
    dark = (cloth[0] - 30, cloth[1] - 28, cloth[2] - 22, 255)
    waist = [(x, y) for y in range(2, 6) for x in range(4, 12)]
    _fill(img, waist, cloth)
    left = [(x, y) for y in range(6, 14) for x in range(4, 7)]
    right = [(x, y) for y in range(6, 14) for x in range(9, 12)]
    _fill(img, left, cloth)
    _fill(img, right, cloth)
    _fill(img, [(4, 5), (11, 5)], trim)  # belt ends
    _fill(img, [(x, 13) for x in range(4, 7)] + [(x, 13) for x in range(9, 12)], dark)
    return img


def pilgrim_boots(cloth=(120, 72, 48, 255), trim=(80, 48, 32, 255)):
    """A pair of sturdy travelling boots."""
    img = _blank()
    light = (cloth[0] + 24, cloth[1] + 20, cloth[2] + 16, 255)
    left_cuff = [(x, y) for y in range(3, 7) for x in range(3, 7)]
    right_cuff = [(x, y) for y in range(3, 7) for x in range(9, 13)]
    left_foot = [(x, y) for y in range(7, 12) for x in range(3, 8)]
    right_foot = [(x, y) for y in range(7, 12) for x in range(8, 13)]
    _fill(img, left_cuff + right_cuff, cloth)
    _fill(img, left_foot + right_foot, trim)
    _fill(img, [(3, 3), (9, 3)], light)  # a lace loop, catching the light
    return img


ICONS = {
    "pilgrim_hood": pilgrim_hood,
    "pilgrim_cloak": pilgrim_cloak,
    "pilgrim_leggings": pilgrim_leggings,
    "pilgrim_boots": pilgrim_boots,
}


def draw(name):
    return ICONS[name]()
