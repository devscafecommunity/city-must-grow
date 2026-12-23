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


def shield(metal=(190, 190, 196, 255), wood=(150, 104, 60, 255), charge=(226, 222, 210, 255)):
    """A shield in the vanilla kit's own proportions (reworked per review: ours used to be a narrow,
    elongated kite — vanilla's is almost square, fills nearly the whole 16x16, a plain metal rim
    the same width all the way round, plank boards and a row of rivets). The silhouette keeps its
    own slight taper at the foot (that part of the brief was proportions, not shape); everything
    else now follows the real plate: see docs/decisions/itens-do-mod.md §4.1."""
    img = _blank()
    dark_metal = (metal[0] - 70, metal[1] - 68, metal[2] - 66, 255)
    wood_dark = (wood[0] - 30, wood[1] - 22, wood[2] - 14, 255)
    # Each row's silhouette, full width at (left, right) inclusive: a gently rounded top, most of
    # the height a plain rectangle (as vanilla's plate is), and a short taper at the foot.
    rows = {
        0: (4, 11), 1: (2, 13),
        **{y: (1, 14) for y in range(2, 12)},
        12: (2, 13), 13: (4, 11), 14: (6, 9), 15: (7, 8),
    }
    for y, (left, right) in rows.items():
        _fill(img, [(left, y), (right, y)], dark_metal if right > left else metal)
        for x in range(left + 1, right):
            board = wood if (x // 2) % 2 == 0 else wood_dark
            img.putpixel((x, y), board)
    img.putpixel((1, 2), metal)
    img.putpixel((14, 2), metal)  # the rim catches a little light at its top corners
    rivets = [(4, 3), (11, 3), (4, 8), (11, 8), (4, 12), (11, 12)]
    _fill(img, [cell for cell in rivets if img.getpixel(cell)[3] > 0], metal)
    boss = [(7, 6), (8, 6), (6, 7), (9, 7), (6, 8), (9, 8), (7, 9), (8, 9)]
    cross = [(7, y) for y in range(5, 11)] + [(8, y) for y in range(5, 11)] + \
            [(x, 7) for x in range(5, 11)] + [(x, 8) for x in range(5, 11)]
    _fill(img, cross, charge)
    _fill(img, boss, metal)
    return img


# The guide book's cover as rows of (left, right): a closed book seen from the front, a little
# taller than wide, its spine on the left.
_GUIDE_ROWS = {y: (2, 13) for y in range(1, 15)}


def guide_book_cover():
    """The tinted layer of a guide book (decision livros-guia): the leather of the cover in greys
    (the book's own colour multiplies them), darker on the spine and along the foot, a lighter
    band where the light falls. Told from the skill book by its upright front view and its brass."""
    img = _blank()
    for y, (left, right) in _GUIDE_ROWS.items():
        for x in range(left, right + 1):
            shade = 200
            if x <= 3:
                shade = 120 if x == 2 else 160  # the spine
            elif y == 1 or x == 4:
                shade = 235
            elif y == 14 or x == 13:
                shade = 150
            img.putpixel((x, y), (shade, shade, shade, 255))
    return img


def guide_book_trim():
    """The untinted layer over the cover: brass corners and a clasp, the pages' edge at the foot,
    and the craft's mark in the middle (an anvil), so the book reads as a manual at a glance."""
    img = _blank()
    brass = (222, 180, 70, 255)
    brass_dark = (150, 110, 40, 255)
    page = (236, 224, 190, 255)
    iron = (60, 58, 62, 255)
    iron_light = (150, 150, 158, 255)
    outline = (40, 26, 16, 255)
    _fill(img, [(x, 0) for x in range(2, 14)] + [(x, 15) for x in range(2, 14)] + [(1, y) for y in range(1, 15)]
          + [(14, y) for y in range(1, 15)], outline)
    _fill(img, [(x, 14) for x in range(4, 14)], page)
    _fill(img, [(12, 1), (13, 1), (13, 2), (12, 13), (13, 13), (13, 12), (4, 1), (4, 13)], brass)
    _fill(img, [(13, 7), (13, 8), (12, 7), (12, 8)], brass)
    _fill(img, [(14, 7), (14, 8)], brass_dark)
    # The anvil: horn to the left, a flat face, a waist and a foot.
    _fill(img, [(5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5), (6, 6), (7, 6), (8, 6), (9, 6), (10, 6),
                (7, 7), (8, 7), (9, 7), (7, 8), (8, 8), (9, 8), (6, 9), (7, 9), (8, 9), (9, 9), (10, 9)], iron)
    _fill(img, [(5, 5), (6, 5), (7, 5), (8, 5), (9, 5), (10, 5)], iron_light)
    return img


ICONS = {
    "guide_book_cover": guide_book_cover,
    "guide_book_trim": guide_book_trim,
    "pilgrim_hood": pilgrim_hood,
    "pilgrim_cloak": pilgrim_cloak,
    "pilgrim_leggings": pilgrim_leggings,
    "pilgrim_boots": pilgrim_boots,
    "shield": shield,
}


def draw(name):
    return ICONS[name]()
