"""Weapons by parts (decision forja-e-armas, section 8): one transparent layer per part, painted
the way vanilla paints its own tools.

The game composes a weapon from its parts' layers (``minecraft:composite`` of ``select`` on the
stack's ``custom_model_data`` strings) and tints the metal by the material. A part here is a SHAPE:
the cells of its core on a frame's canvas. The paint is vanilla's (the art rule: nothing coloured by
hand): a part's silhouette is its core and the cells round it, as vanilla's sword is a blade three
wide inside an outline; the outline is vanilla's two tones, the lighter up and to the left, the
darker down and to the right; inside it the iron sword's own greys, the stick's own browns, and for
the other grips the palettes of vanilla's leather, string and charcoal.

The grain is vanilla's too: every icon is sixteen pixels, and what is longer than a sword is longer
IN THE HAND, as vanilla's spear is, on a bigger canvas held at the same size of pixel (``HELD``).
The layers of one FRAME line up: a frame fixes where the butt, the guard (or the shaft's top) and
the tip sit, running bottom-left to top-right like vanilla's sword.

Adding a part: its JSON in the data pack + an entry in ``PARTS`` here; ``python -m itemsmith
weapons`` then writes the textures, the models and ``items/weapon.json``.
"""
import json
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path

from PIL import Image, ImageDraw

from . import model3d, vanilla

MOD = 'citymustgrow'
SIZE = 16
# The canvas a frame's weapon is held on (its icon is always SIZE): vanilla's spear is a 16-pixel
# icon and a 32-pixel sprite in the hand, twice as long at the same grain.
HELD = {'sword': 16, 'dagger': 16, 'haft': 16, 'longsword': 24, 'pole': 32, 'spear': 32}
# (frame, canvas): the butt's cell, the cell the guard (or the shaft's top) sits on, the tip's.
POINTS = {
    ('sword', 16): ((2, 13), (5, 10), (13, 2)),
    ('dagger', 16): ((3, 12), (6, 9), (12, 3)),
    ('longsword', 16): ((2, 13), (6, 9), (14, 1)),
    ('longsword', 24): ((2, 21), (8, 15), (22, 1)),
    ('haft', 16): ((2, 13), (10, 5), (10, 5)),
    ('pole', 16): ((1, 14), (10, 5), (10, 5)),
    ('pole', 32): ((1, 30), (23, 8), (23, 8)),
    ('spear', 16): ((1, 14), (10, 5), (10, 5)),
    ('spear', 32): ((1, 30), (24, 7), (24, 7)),
}
# The frames vanilla's spear model holds: its sprite runs the other way, head up and to the left.
SPEAR_HELD = ('pole', 'spear')
# How big a head is drawn on each canvas, against the polygons it is written in. A weapon on a pole
# is mostly pole: vanilla's spear model closes the hand on the middle of the sprite (cell 17, 18 of
# its 32), so the shaft runs bare through there and well beyond, and the head is the short end, as
# vanilla's spearhead is a quarter of its spear. On the icon the head is drawn a little bigger than
# that, to stay a head and not a blot.
HEAD_SCALE = {
    ('haft', 16): 0.375,
    ('pole', 16): 0.31,
    ('pole', 32): 0.55,
    ('spear', 16): 0.375,
    ('spear', 32): 0.7,
}
# A head that sits across the shaft's end (an axe's) is read by its blade's width, and lengthens
# nothing: where given, it is drawn at this instead (the icon of a great axe is an axe, not a knob).
ACROSS_SCALE = {
    ('pole', 16): 0.44,
}
# The iron straps under a head (langets), in the units the heads are written in.
STRAPS = 9


@dataclass(frozen=True)
class Frame:
    """A frame on one canvas: where a part's cells go."""
    name: str
    size: int

    @property
    def butt(self):
        return POINTS[(self.name, self.size)][0]

    @property
    def guard(self):
        return POINTS[(self.name, self.size)][1]

    @property
    def tip(self):
        return POINTS[(self.name, self.size)][2]

    @property
    def head(self):
        return HEAD_SCALE[(self.name, self.size)]


def frame(name, held=False):
    return Frame(name, HELD[name] if held else SIZE)


# --- vanilla's paint ---------------------------------------------------------------------------

def _at(texture, *cells):
    return tuple(vanilla.texture(texture).getpixel(cell)[:3] for cell in cells)


def _palette(texture, *ranks):
    """Colours of a vanilla texture by rank of brightness, 0 the darkest and 1 the brightest."""
    img = vanilla.texture(texture)
    seen = sorted({colour[:3] for _, colour in img.getcolors(img.width * img.height) if colour[3] > 0},
                  key=lambda c: (c[0] * 3 + c[1] * 6 + c[2], c))
    return tuple(seen[round(rank * (len(seen) - 1))] for rank in ranks)


@dataclass(frozen=True)
class Paint:
    """How a kind of cell is coloured: its two outlines, and inside by what it lies beside."""
    light: tuple
    dark: tuple
    by_light: tuple
    by_dark: tuple
    within: tuple
    # What alternates with the rest inside, along the length (the stick's grain); None, nothing does.
    grain: tuple = None

    def colour(self, role, alternate):
        inside = role not in ('light', 'dark')
        return self.grain if inside and self.grain and alternate else getattr(self, role)


def _iron():
    """The iron sword's own greys, where the sword has them: outline up-left, blade's bright edge,
    outline down-right, the blade's middle, its lower edge, the guard's two."""
    light, bright, dark, middle, lower, low, mid = _at('item/iron_sword', (13, 0), (13, 1), (15, 1), (13, 2), (12, 4), (3, 7), (4, 8))
    return {
        # A blade and a head: bright beside the lighter outline, the blade's lower edge beside the
        # darker, the middle grey within (vanilla's blade is exactly this, three wide).
        'blade': Paint(light, dark, bright, lower, middle),
        # A fuller, and a ground edge: the middle of a wide blade cut darker, an edge ground bright.
        'fuller': Paint(light, dark, bright, lower, mid),
        'edge': Paint(light, dark, bright, bright, bright),
        # Guards, pommels and straps are vanilla's guard: darker steel than the blade.
        'fitting': Paint(light, dark, low, low, mid),
    }


def _stick(texture='item/stick', cells=((13, 2), (14, 2), (13, 3), (11, 5))):
    light, dark, pale, deep = _at(texture, *cells)
    return Paint(light, dark, pale, deep, pale, grain=deep)


def _of(texture, light, dark, pale, deep):
    """A grip's paint from a vanilla texture's own colours, by rank of brightness."""
    light, dark, pale, deep = _palette(texture, light, dark, pale, deep)
    return Paint(light, dark, pale, deep, pale, grain=deep)


def _planks(texture, pale, deep):
    """Another wood: the stick's own outlines round the colours of vanilla's planks of that wood."""
    stick = _stick()
    pale, deep = _palette(texture, pale, deep)
    return Paint(stick.light, stick.dark, pale, deep, pale, grain=deep)


@lru_cache(maxsize=1)
def _paints():
    paints = _iron()
    paints['strap'] = paints['fitting']
    paints['wood'] = _stick()
    paints['pale_wood'] = _planks('block/birch_planks', 0.9, 0.2)
    paints['dark_wood'] = _of('block/dark_oak_planks', 0.3, 0.0, 1.0, 0.6)
    paints['leather'] = _of('item/leather', 0.2, 0.0, 0.6, 0.4)
    paints['dark_leather'] = _of('item/leather', 0.2, 0.0, 0.4, 0.2)
    paints['cord'] = _of('item/lead', 0.3, 0.0, 0.9, 0.6)
    paints['horn'] = _of('item/charcoal', 0.4, 0.0, 0.9, 0.7)
    return paints


SIDES = ((1, 0), (-1, 0), (0, 1), (0, -1))


def paint(cells, size):
    """The layer of a part: ``cells`` (cell -> kind) is its core. Its silhouette is the core and the
    cells beside it; a cell of the silhouette open up or to the left is the lighter outline, open
    down or to the right the darker (open both ways it is the lighter, unless it is a corner turned
    down and right); the rest is painted by which outline it lies beside."""
    paints = _paints()
    kinds = dict(cells)
    for (x, y), kind in cells.items():
        for dx, dy in SIDES:
            kinds.setdefault((x + dx, y + dy), kind)

    def open_to(x, y, dx, dy):
        return (x + dx, y + dy) not in kinds

    roles = {}
    for (x, y) in kinds:
        up, left, down, right = open_to(x, y, 0, -1), open_to(x, y, -1, 0), open_to(x, y, 0, 1), open_to(x, y, 1, 0)
        lit, shaded = up or left, down or right
        if shaded and (not lit or (down and right)):
            roles[(x, y)] = 'dark'
        elif lit:
            roles[(x, y)] = 'light'
    img = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    for (x, y), kind in kinds.items():
        if not (0 <= x < size and 0 <= y < size):
            continue
        beside = {roles.get((x + dx, y + dy)) for dx, dy in SIDES}
        role = roles.get((x, y)) or ('by_light' if 'light' in beside else 'by_dark' if 'dark' in beside else 'within')
        img.putpixel((x, y), (*paints[kind].colour(role, ((x - y) // 2) % 2 == 1), 255))
    return img


# --- the shapes ---------------------------------------------------------------------------------

def _blade(f, width=2, tip='point', fuller=False, belly=0, short=0, clip=False, lugs=False):
    """A blade from just beyond the guard to the tip. ``width`` 1 is a needle, 2 vanilla's own blade,
    3 a broad one; ``belly`` widens it toward the tip (falchions), ``clip`` cuts the back of the
    point (messers), ``lugs`` adds the parrying hooks of a montante, ``fuller`` cuts its middle."""
    cells = {}
    (gx, gy), (tx, ty) = f.guard, f.tip
    length = tx - gx - short
    for i in range(1, length + 1):
        x, y = gx + i, gy - i
        last = i == length
        wide = width + (belly if i > length * 0.55 and not last else 0)
        if tip == 'taper' and i > length * 0.6:
            wide = max(1, wide - 1)
        if last and tip in ('point', 'taper'):
            wide = 1
        cells[(x, y)] = 'fuller' if fuller and wide >= 2 and not last else 'blade'
        if wide >= 2:
            cells[(x - 1, y)] = 'blade'
            if not (clip and last):
                cells[(x, y + 1)] = 'blade'
        if wide >= 3 and not last:
            cells[(x + 1, y + 1)] = 'blade'
    if lugs:
        cells[(gx + 1, gy - 4)] = 'blade'
        cells[(gx + 4, gy - 1)] = 'blade'
    return cells


def _guard(f, reach=2, curve=0, thick=False, rings=False, nagel=False, disc=False):
    """A cross through the guard's cell, across the blade: ``reach`` cells each way corner to corner,
    as vanilla's sword has its own (``thick``, a stair of them), its ends bent toward the tip by
    ``curve`` (or one each way for an S), a nail or rings beside it."""
    cells = {}
    gx, gy = f.guard
    for k in range(-reach, reach + 1):
        bend = 0
        if abs(k) == reach and curve:
            bend = curve if curve != 9 else (1 if k > 0 else -1)
        x, y = gx + k + bend, gy + k - bend
        cells[(x, y)] = 'fitting'
        if (thick or disc) and k < reach:
            cells[(x + 1, y)] = 'fitting'
    if rings:
        cells[(gx + 2, gy - 1)] = 'fitting'
        cells[(gx + 1, gy - 2)] = 'fitting'
    if nagel:
        cells[(gx + 2, gy - 2)] = 'fitting'
    return cells


def _grip(f, *kinds):
    """The grip between pommel and guard: one cell thick, as vanilla's; ``kinds`` turn along it (a wrap)."""
    (bx, by), (gx, _) = f.butt, f.guard
    kinds = kinds or ('wood',)
    return {(bx + i, by - i): kinds[i % len(kinds)] for i in range(1, gx - bx)}


# A pommel's cells from the butt: the butt itself, the cells across the grip, and toward the grip.
POMMELS = {
    'disc': ((0, 0),),
    'button': ((0, 0),),
    'cap': ((0, 0), (0, 1)),
    'pear': ((0, 0), (1, -1)),
    'nut': ((-1, 0), (0, 0), (0, 1)),
    'rondel': ((-1, 0), (0, 0), (0, 1)),
    'lobed': ((-1, 0), (0, 0), (0, 1), (1, -1)),
    'fishtail': ((-1, 0), (0, 0), (0, 1), (-1, 1)),
    'wheel': ((0, 0), (-1, 0), (0, 1), (-1, 1)),
    'globe': ((0, 0), (-1, 0), (0, 1), (-1, 1), (1, -1)),
}


def _pommel(f, shape='disc'):
    bx, by = f.butt
    return {(bx + dx, by + dy): 'fitting' for dx, dy in POMMELS[shape]}


def _shaft(f, bands=False, kind='wood'):
    """A shaft from the butt to its top, one cell thick as vanilla's stick, with iron straps
    (langets) under the head if ``bands``."""
    (bx, by), (gx, _) = f.butt, f.guard
    n = gx - bx
    straps = range(n - round(STRAPS * f.head), n - 1) if bands else ()
    return {(bx + i, by - i): 'strap' if i in straps else kind for i in range(n + 1)}


ROOT2 = 2 ** 0.5


def _inside(polygon, u, v):
    hit = False
    j = len(polygon) - 1
    for i in range(len(polygon)):
        (u1, v1), (u2, v2) = polygon[i], polygon[j]
        if (v1 > v) != (v2 > v) and u < (u2 - u1) * (v - v1) / (v2 - v1) + u1:
            hit = not hit
        j = i
    return hit


def _head(f, *polygons, edges=(), across=False):
    """A head from polygons in the weapon's own axes, so a historical profile is written as it is
    measured: ``u`` runs along the shaft from its top toward the tip, ``v`` across it, positive
    toward the cutting side (up-left on the icon, where vanilla's axe has its blade). ``edges``
    (polygons again) mark the ground cutting edges, painted bright. ``across``: the head sits across
    the shaft's end (``ACROSS_SCALE``)."""
    gx, gy = f.guard
    k = ACROSS_SCALE.get((f.name, f.size), f.head) if across else f.head
    cells = {}
    for y in range(f.size):
        for x in range(f.size):
            hits = 0
            keen = 0
            for sx, sy in ((0.25, 0.25), (0.75, 0.25), (0.25, 0.75), (0.75, 0.75)):
                dx, dy = x + sx - gx - 0.5, y + sy - gy - 0.5
                u, v = (dx - dy) / ROOT2 / k, (-dx - dy) / ROOT2 / k
                if any(_inside(polygon, u, v) for polygon in polygons):
                    hits += 1
                    if any(_inside(edge, u, v) for edge in edges):
                        keen += 1
            if hits >= 2:
                cells[(x, y)] = 'edge' if keen >= 2 else 'blade'
    return cells


def _mirror(polygon):
    return [(u, -v) for u, v in polygon]


def _disc(cu, cv, ru, rv, n=12):
    import math
    return [(cu + ru * math.cos(2 * math.pi * i / n), cv + rv * math.sin(2 * math.pi * i / n)) for i in range(n)]


def _spike(cu, cv, du, dv, length, width=1.1):
    """A spike from (cu, cv) pointing along (du, dv)."""
    norm = (du * du + dv * dv) ** 0.5
    du, dv = du / norm, dv / norm
    return [(cu - dv * width, cv + du * width), (cu + du * length, cv + dv * length), (cu + dv * width, cv - du * width)]


# The eye and poll of an axe: the socket round the haft, with the flat back the blade balances.
POLL = [(-6, -2.6), (-6, 1.5), (-2.6, 1.5), (-2.6, -2.6)]
SOCKET = [(-4, -1.8), (-4, 1.8), (0.5, 1.8), (0.5, -1.8)]
# Hammers: the block the faces come out of.
BLOCK = [(-7, -2.2), (-7, 2.2), (-2.5, 2.2), (-2.5, -2.2)]

HEADS = {
    # --- axes: the blade to one side, a flat poll to the other ---
    'axe_bearded': lambda f: _head(f, POLL, [(-2.6, 1), (-2, 4), (-0.5, 10), (-7, 11.2), (-13.5, 9.6), (-11, 7.4), (-7.6, 4.6), (-6, 1)],
                                   edges=[[(-0.5, 9.2), (-0.5, 12), (-13.5, 12), (-13.5, 9)]]),
    'axe_broad': lambda f: _head(f, POLL, [(-2.5, 1), (2, 9.5), (-4, 11), (-10.5, 9.5), (-6, 1)],
                                 edges=[[(2, 8.7), (2, 11.5), (-10.5, 11.5), (-10.5, 8.7)]]),
    'axe_horseman': lambda f: _head(f, POLL, [(-2.6, 1), (0.5, 9.6), (-4.4, 11), (-9.4, 9.6), (-6.2, 1)],
                                    [(-3.4, -2), (-4.3, -10), (-5.2, -2)],
                                    edges=[[(0.5, 8.9), (0.5, 12), (-9.4, 12), (-9.4, 8.9)]]),
    'axe_dane': lambda f: _head(f, POLL, [(-3.3, 1), (-2.8, 4), (3.5, 10.5), (-3.5, 12), (-10, 10.5), (-6, 4), (-5.5, 1)],
                                edges=[[(3.5, 9.8), (3.5, 12.5), (-10, 12.5), (-10, 9.8)]], across=True),
    'axe_sparth': lambda f: _head(f, POLL, [(-2.5, 1), (0, 4), (8, 9), (0, 11), (-10, 9.5), (-6.5, 1)],
                                  edges=[[(8, 8.5), (0, 9.8), (-10, 8.5), (-10, 11.5), (8, 11.5)]], across=True),
    'axe_bardiche': lambda f: _head(f, [(-3, 1), (4, 2.2), (13, 5), (7, 8.6), (-3, 9.6), (-12, 7.5), (-15.5, 1.4),
                                        (-13, 1.4), (-10.5, 4.5), (-6.5, 4.5), (-6, 1)],
                                    edges=[[(13, 5), (7, 7.2), (-3, 8.2), (-12, 6.3), (-12, 10), (13, 10)]]),
    # --- maces ---
    'mace_pear': lambda f: _head(f, _disc(-3.6, 0, 4.6, 4.6, 16), [(-12, -1.7), (-12, 1.7), (-7, 1.7), (-7, -1.7)],
                                 [(-9.6, -2.8), (-9.6, 2.8), (-8.2, 2.8), (-8.2, -2.8)], _disc(2, 0, 1.3, 1.3, 8)),
    'mace_knobbed': lambda f: _head(f, _disc(-4, 0, 4.2, 3.4), *[_disc(-4 + du, dv, 1.5, 1.5, 8) for du, dv in
                                    ((0, 4.6), (0, -4.6), (4.9, 0), (-3.4, 3.4), (3.4, 3.4), (-3.4, -3.4), (3.4, -3.4))]),
    'mace_flanged': lambda f: _head(f, [(-11.5, -1.7), (-11.5, 1.7), (2, 1.7), (2, -1.7)], [(-12.6, -2.8), (-12.6, 2.8), (-11.2, 2.8), (-11.2, -2.8)],
                                    [(-10, 1.2), (-5.6, 7.8), (-4.2, 7.8), (-1, 1.2)], _mirror([(-10, 1.2), (-5.6, 7.8), (-4.2, 7.8), (-1, 1.2)]),
                                    [(-8.6, -0.5), (-5, 0.5), (-1.6, -0.5), (-5, -0.9)],
                                    _spike(2, 0, 1, 0, 3.5, 1.3), edges=[[(-8.6, -0.6), (-5, 0.6), (-1.6, -0.6), (-5, -1)]]),
    'mace_morning_star': lambda f: _head(f, _disc(-4, 0, 3.6, 3.6), [(-10.5, -1.6), (-10.5, 1.6), (-7, 1.6), (-7, -1.6)],
                                         _spike(-4, 3, 0, 1, 5), _spike(-4, -3, 0, -1, 5), _spike(-1, 0, 1, 0, 5.5),
                                         _spike(-1.8, 2.2, 1, 1, 4.6), _spike(-1.8, -2.2, 1, -1, 4.6),
                                         _spike(-6.2, 2.2, -1, 1, 4.6), _spike(-6.2, -2.2, -1, -1, 4.6)),
    # --- war hammers: a T on the haft, face one side, beak the other ---
    'hammer_horseman': lambda f: _head(f, BLOCK, [(-6.6, 2), (-6.6, 6), (-7.6, 6), (-7.6, 8.6), (-1.9, 8.6), (-1.9, 6), (-2.9, 6), (-2.9, 2)],
                                       [(-3, -2), (-4.2, -6), (-7.5, -10.5), (-6.4, -2)], _disc(0.6, 0, 1.4, 1.4, 8)),
    'hammer_raven_beak': lambda f: _head(f, BLOCK, [(-6.4, 2), (-6.4, 5.6), (-3.1, 5.6), (-3.1, 2)],
                                         [(-2.6, -2), (-3.4, -7), (-6, -11), (-10.5, -13), (-7.4, -8), (-6.6, -2)],
                                         _spike(-2.5, 0, 1, 0, 5.5, 1.2)),
    'hammer_spiked': lambda f: _head(f, BLOCK, [(-6.6, 2), (-6.6, 5.5), (-7.8, 5.5), (-7.8, 8), (-1.7, 8), (-1.7, 5.5), (-2.9, 5.5), (-2.9, 2)],
                                     [(-3, -2), (-4.8, -9.5), (-6.5, -2)], _spike(-2.5, 0, 1, 0, 10, 1.4)),
    # --- spears and pikes ---
    'spear_leaf': lambda f: _head(f, SOCKET, [(0, 1.3), (3.5, 3.6), (7, 3), (14, 0), (7, -3), (3.5, -3.6), (0, -1.3)]),
    'spear_winged': lambda f: _head(f, SOCKET, [(0, 1.3), (4, 3), (8, 2.4), (14, 0), (8, -2.4), (4, -3), (0, -1.3)],
                                    [(-3.2, -5.5), (-3.2, 5.5), (-1.4, 5.5), (-0.6, 1.5), (-0.6, -1.5), (-1.4, -5.5)]),
    'spear_awl': lambda f: _head(f, SOCKET, [(0, 1.5), (14, 0.35), (14, -0.35), (0, -1.5)]),
    'spear_ox_tongue': lambda f: _head(f, SOCKET, [(0, 1.5), (1.5, 4.8), (4.5, 4.2), (14.5, 0), (4.5, -4.2), (1.5, -4.8), (0, -1.5)]),
    'pike_square': lambda f: _head(f, [(-9, -1.7), (-9, 1.7), (0.5, 1.7), (0.5, -1.7)],
                                   [(0, 1.3), (2.5, 2.6), (9, 0), (2.5, -2.6), (0, -1.3)]),
    # --- halberds and their kin ---
    'halberd_head': lambda f: _head(f, [(-10.5, -2.4), (-10.5, 2.4), (-8, 2.4), (-8, -2.4)], [(-3.2, -2.4), (-3.2, 2.4), (-0.8, 2.4), (-0.8, -2.4)],
                                    [(-11, 1.5), (-11, 8), (-0.5, 8), (3, 5.2), (15, 2.4), (4, 2.2), (0.5, 1.5)],
                                    [(-4.4, -1.5), (-4.8, -6), (-7, -10.5), (-5.8, -1.5)],
                                    edges=[[(-11, 7), (-0.5, 7), (3.4, 4.4), (15, 2.4), (15, 3.6), (4, 6.4), (0, 9.5), (-11, 9.5)]]),
    'halberd_bill': lambda f: _head(f, [(-10, -1.9), (-10, 1.9), (4, 1.9), (4, -1.9)],
                                    [(-9, 1.5), (-5, 3.5), (-1, 5.5), (2, 7), (3.5, 9.5), (3.2, 12.8), (6, 9.6), (6.6, 5.5), (5, 1.5)],
                                    [(4, 1.7), (16, 0.25), (16, -0.25), (4, -1.7)],
                                    [(-0.5, -1.5), (0.6, -6.5), (2.4, -1.5)],
                                    edges=[[(-9, 1), (-5, 2.8), (-1, 4.8), (2.4, 6.4), (4.2, 9.5), (3.2, 12.8), (2.6, 12), (2.9, 9.8), (1.6, 7.6),
                                            (-1.4, 6.2), (-5.4, 4.2), (-9, 2.4)]]),
    'halberd_glaive': lambda f: _head(f, SOCKET, [(-1, -1.8), (0, 3.6), (4, 5.4), (10, 5), (15, 1.5), (17.5, -2), (9, -1.6)],
                                      [(3, -1.5), (2.2, -5.5), (5.5, -1.5)],
                                      edges=[[(0, 3), (4, 4.6), (10, 4.2), (15, 0.8), (17.5, -2), (19, -1), (15, 4), (10, 7), (4, 7), (0, 5)]]),
    'halberd_partisan': lambda f: _head(f, SOCKET, [(0, 1.6), (2, 4.6), (6, 4), (17, 0), (6, -4), (2, -4.6), (0, -1.6)],
                                        [(-1.5, 1), (-2, 5), (1.5, 9.5), (4.5, 9.5), (1.5, 6.2), (2, 3)],
                                        _mirror([(-1.5, 1), (-2, 5), (1.5, 9.5), (4.5, 9.5), (1.5, 6.2), (2, 3)])),
    'halberd_voulge': lambda f: _head(f, [(-12, -1.8), (-12, 1.8), (0.5, 1.8), (0.5, -1.8)],
                                      [(-12, 1), (-12.5, 7.5), (-4, 8.5), (4, 7), (11, 1.2), (3, 1)],
                                      edges=[[(-12.5, 6.6), (-4, 7.6), (4, 6.1), (11, 1.2), (13, 2), (5, 9.5), (-12.5, 9.5)]]),
    'halberd_lucerne': lambda f: _head(f, [(-10, -1.8), (-10, 1.8), (0.5, 1.8), (0.5, -1.8)], [(-8, -2.6), (-8, 2.6), (-2.5, 2.6), (-2.5, -2.6)],
                                       [(-7.2, 2), (-7.2, 5.6), (-8.4, 5.6), (-8.4, 7.2), (-2.1, 7.2), (-2.1, 5.6), (-3.3, 5.6), (-3.3, 2)],
                                       [(-8.4, 7), (-8.4, 9.6), (-6.9, 7)], [(-6, 7), (-5.2, 9.6), (-4.4, 7)], [(-3.6, 7), (-2.1, 9.6), (-2.1, 7)],
                                       [(-3.4, -2), (-4.6, -8), (-8.6, -12), (-7.2, -2)],
                                       [(0, 1.5), (4, 1.3), (14, 0), (4, -1.3), (0, -1.5)]),
    # After the list of medieval weapons' pollaxe: a small convex blade on a narrow neck, a toothed
    # hammer behind, a leaf spike on top, the shaft strapped with iron.
    'halberd_pollaxe': lambda f: _head(f, [(-14, -1.8), (-14, 1.8), (0.5, 1.8), (0.5, -1.8)],
                                       [(-5.6, 1.5), (-5, 4), (-9.8, 9.6), (-3.5, 11.2), (2.8, 9.6), (-2, 4), (-1.4, 1.5)],
                                       [(-5, -1.5), (-5, -5), (-6.6, -5), (-6.6, -7.4), (-0.4, -7.4), (-0.4, -5), (-2, -5), (-2, -1.5)],
                                       [(0, 1.5), (3, 2.6), (13, 0), (3, -2.6), (0, -1.5)],
                                       edges=[[(-9.8, 8.8), (-3.5, 10.3), (2.8, 8.8), (2.8, 12), (-9.8, 12)]]),
    # A fauchard: a great knife on a staff, its edge bellied and its point swept back.
    'halberd_fauchard': lambda f: _head(f, SOCKET, [(-1, -1.7), (0, 2.6), (3, 4.8), (9, 5.6), (14, 3.4), (17.5, -3), (12, -0.6), (5, -1.7)],
                                        edges=[[(0, 1.8), (3, 4), (9, 4.8), (14, 2.6), (17.5, -3), (19, -2), (15, 5), (9, 7.5), (3, 6.5), (0, 4)]]),
    # The francisca's kin: narrow at the eye, the upper horn rising, the underside deeply hollowed.
    'axe_francisca': lambda f: _head(f, POLL, [(-2.4, 1), (-1.2, 5), (2.6, 10.6), (-2, 12), (-7.4, 10.4), (-5.4, 5.4), (-6, 1)],
                                     edges=[[(2.6, 9.8), (-2, 11.2), (-7.4, 9.6), (-7.4, 13), (2.6, 13)]]),
    'spear_lance': lambda f: _head(f, [(-5, -1.7), (-5, 1.7), (0.5, 1.7), (0.5, -1.7)], [(0, 1.2), (2.6, 2.6), (9, 0), (2.6, -2.6), (0, -1.2)]),
}

# part id -> its core's cells on a frame.
PARTS = {
    'blade_type_x': lambda f: _blade(f, 3, 'round', fuller=True),
    'blade_type_xii': lambda f: _blade(f, 2, 'point', fuller=True),
    'blade_type_xiv': lambda f: _blade(f, 3, 'taper', short=1),
    'blade_type_xv': lambda f: _blade(f, 2, 'taper'),
    'blade_type_xviii': lambda f: _blade(f, 2, 'point'),
    'blade_type_xiia': lambda f: _blade(f, 3, 'point', fuller=True),
    'blade_type_xvia': lambda f: _blade(f, 2, 'taper', fuller=True),
    'blade_type_xvii': lambda f: _blade(f, 2, 'taper', short=1),
    'blade_type_xiiia': lambda f: _blade(f, 3, 'round', fuller=True),
    'blade_type_xx': lambda f: _blade(f, 3, 'point', fuller=True),
    'blade_montante': lambda f: _blade(f, 3, 'point', lugs=True),
    'blade_falchion_cleaver': lambda f: _blade(f, 2, 'round', belly=1, short=1),
    'blade_falchion_cusped': lambda f: _blade(f, 2, 'point', belly=1, clip=True),
    'blade_messer': lambda f: _blade(f, 2, 'point', clip=True),
    'blade_kriegsmesser': lambda f: _blade(f, 2, 'taper', clip=True, short=-1),
    'blade_rondel': lambda f: _blade(f, 1, 'point'),
    'blade_bollock': lambda f: _blade(f, 1, 'point', short=1),
    'blade_baselard': lambda f: _blade(f, 2, 'taper'),
    'blade_quillon_dagger': lambda f: _blade(f, 2, 'taper', short=1),
    'blade_seax': lambda f: _blade(f, 2, 'point', clip=True),
    'guard_short_cross': lambda f: _guard(f, 1, thick=True),
    'guard_straight_cross': lambda f: _guard(f, 2),
    'guard_curved_cross': lambda f: _guard(f, 2, curve=1),
    'guard_bow_tie': lambda f: _guard(f, 2, thick=True),
    'guard_s_curved': lambda f: _guard(f, 2, curve=9),
    'guard_long_cross': lambda f: _guard(f, 3),
    'guard_ringed_cross': lambda f: _guard(f, 3, rings=True),
    'guard_nagel': lambda f: _guard(f, 2, nagel=True),
    'guard_rondel': lambda f: _guard(f, 1, disc=True),
    'guard_bollock': lambda f: _guard(f, 1, curve=-1),
    'guard_dagger_cross': lambda f: _guard(f, 1),
    'pommel_brazil_nut': lambda f: _pommel(f, 'nut'),
    'pommel_lobed': lambda f: _pommel(f, 'lobed'),
    'pommel_disc': lambda f: _pommel(f, 'disc'),
    'pommel_wheel': lambda f: _pommel(f, 'wheel'),
    'pommel_scent_stopper': lambda f: _pommel(f, 'pear'),
    'pommel_fishtail': lambda f: _pommel(f, 'fishtail'),
    'pommel_heavy_globe': lambda f: _pommel(f, 'globe'),
    'pommel_messer_cap': lambda f: _pommel(f, 'cap'),
    'pommel_rondel': lambda f: _pommel(f, 'rondel'),
    'pommel_dagger_button': lambda f: _pommel(f, 'button'),
    'grip_leather': lambda f: _grip(f, 'leather'),
    'grip_cord': lambda f: _grip(f, 'cord', 'leather'),
    'grip_hand_and_half': lambda f: _grip(f, 'leather'),
    'grip_waisted': lambda f: _grip(f, 'dark_leather', 'leather'),
    'grip_two_hand': lambda f: _grip(f, 'leather', 'dark_leather'),
    'grip_scales': lambda f: _grip(f, 'wood', 'strap'),
    'grip_long_scales': lambda f: _grip(f, 'wood', 'wood', 'strap'),
    'grip_dagger': lambda f: _grip(f, 'wood'),
    'grip_dagger_horn': lambda f: _grip(f, 'horn'),
    'haft_short': lambda f: _shaft(f),
    'haft_langets': lambda f: _shaft(f, bands=True),
    'haft_horseman': lambda f: _shaft(f, kind='pale_wood'),
    'haft_long': lambda f: _shaft(f),
    'haft_long_langets': lambda f: _shaft(f, bands=True),
    'shaft_spear': lambda f: _shaft(f, kind='pale_wood'),
    'shaft_short_spear': lambda f: _shaft(f, kind='dark_wood'),
    'shaft_pole': lambda f: _shaft(f),
    'shaft_pole_langets': lambda f: _shaft(f, bands=True),
    'shaft_pike': lambda f: _shaft(f, kind='pale_wood'),
    'shaft_long_pike': lambda f: _shaft(f, kind='dark_wood'),
}
PARTS.update(HEADS)

SLOTS = ('head', 'guard', 'grip', 'pommel')
# Drawn bottom to top: the grip under the pommel and guard, the head over the shaft.
ORDER = ('grip', 'pommel', 'head', 'guard')
# The slot the material does not tint: wood, leather and their straps keep their own colour.
UNTINTED = 'grip'
# Where the icon is used, as vanilla's spear has it; in every other place the held sprite.
ICON_CONTEXTS = ['gui', 'ground', 'fixed', 'on_shelf']


def layer(name, part, held=False):
    """The layer of ``part`` on the frame ``name``: its icon, or the sprite it is held as (the same
    for what is no longer than a sword; turned head up and left where vanilla's spear model holds it)."""
    f = frame(name, held)
    img = paint(PARTS[part](f), f.size)
    return img.transpose(Image.Transpose.FLIP_LEFT_RIGHT) if held and name in SPEAR_HELD else img


def tint(img, colour):
    """What the game's tint does: multiplies every pixel by the material's colour."""
    r, g, b = (colour >> 16) & 255, (colour >> 8) & 255, colour & 255
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            pr, pg, pb, pa = px[x, y]
            px[x, y] = (pr * r // 255, pg * g // 255, pb * b // 255, pa)
    return out


def compose(name, parts, colour=0xFFFFFF, held=False):
    """A weapon's icon (or held sprite): ``parts`` is slot -> part id (absent slots left out); metal tinted, the grip not."""
    size = HELD[name] if held else SIZE
    img = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    for slot in ORDER:
        part = parts.get(slot)
        if part:
            drawn = layer(name, part, held)
            img.alpha_composite(drawn if slot == UNTINTED else tint(drawn, colour))
    return img


class Pack:
    """The weapon data pack, read from the mod's files: what parts fit which family and frame."""

    def __init__(self, data_dir):
        root = Path(data_dir)
        self.families = {p.stem: json.loads(p.read_text()) for p in sorted((root / 'weapon_family').glob('*.json'))}
        self.parts = {p.stem: json.loads(p.read_text()) for p in sorted((root / 'weapon_part').glob('*/*.json'))}
        self.materials = {p.stem: json.loads(p.read_text()) for p in sorted((root / 'weapon_material').glob('*.json'))}

    def tint(self, material):
        return int(self.materials[material]['tint'].lstrip('#'), 16)

    def choices(self, family, slot):
        if slot not in self.families[family]['slots']:
            return [None]
        return [name for name, part in self.parts.items() if part['slot'] == slot and family in part['families']]

    def layers(self):
        """Every (frame, slot, part) the game may be asked to draw."""
        seen = []
        for family, spec in self.families.items():
            for slot in SLOTS:
                for part in self.choices(family, slot):
                    if part and (spec['frame'], slot, part) not in seen:
                        seen.append((spec['frame'], slot, part))
        return sorted(seen)

    def fits(self, family, parts):
        chosen = [self.parts[p] for p in parts.values() if p]
        tags = {t for p in chosen for t in p.get('tags', [])}
        return all(r in tags for p in chosen for r in p.get('requires', []))


def _held_model(name):
    """The id of the model a frame's held layers hang from: vanilla's own spear, or the sword's
    hold stretched to the longer canvas."""
    return 'minecraft:item/spear_in_hand' if name in SPEAR_HELD else f'{MOD}:item/weapon/{name}_in_hand'


def _hand(name, size):
    """The middle of a frame's grip on a canvas, in the model's sixteenths."""
    (bx, by), (gx, gy) = POINTS[(name, size)][:2]
    return (bx + gx + 1) / 2 * SIZE / size, SIZE - (by + gy + 1) / 2 * SIZE / size, SIZE / 2


@lru_cache(maxsize=None)
def _spear_hand(size):
    """The cell of a sprite of ``size`` pixels that vanilla's spear model puts in the palm: where its
    third-person transform lands on the place the sword's grip does under ``item/handheld``."""
    hand = 'thirdperson_righthand'
    palm = model3d.displayed(_hand('sword', SIZE), vanilla.model('item/handheld')['display'][hand], False)
    spear = vanilla.model('item/spear_in_hand')['display'][hand]

    def miss(cell):
        centre = ((cell[0] + 0.5) * SIZE / size, SIZE - (cell[1] + 0.5) * SIZE / size, SIZE / 2)
        return sum((a - b) ** 2 for a, b in zip(model3d.displayed(centre, spear, False), palm))

    return min(((x, y) for x in range(size) for y in range(size)), key=miss)


def hand_cell(name):
    """The cell of a frame's held sprite the hand closes on, as the game draws it. Vanilla's
    ``item/handheld`` closes it on the sword's grip whatever the sprite shows; a stretched hold keeps
    its own grip there; vanilla's spear model has its own place."""
    size = HELD[name]
    if name in SPEAR_HELD:
        return _spear_hand(size)
    x, y, _ = _hand(name if size != SIZE else 'sword', size)
    return int(x * size / SIZE), int((SIZE - y) * size / SIZE)


def stretched(name):
    """Vanilla's `item/handheld`, for a sprite on a bigger canvas at the same grain: every hand's
    scale grown by the canvas, and its place moved so the grip stays in the hand, where the grip of
    the 16-pixel sword is."""
    factor = HELD[name] / SIZE
    display = {}
    for hand, place in vanilla.model('item/handheld')['display'].items():
        left = 'left' in hand
        grown = {**place, 'scale': [place['scale'][0] * factor, place['scale'][1] * factor, place['scale'][2]]}
        there = model3d.displayed(_hand('sword', SIZE), place, left)
        here = model3d.displayed(_hand(name, HELD[name]), grown, left)
        flips = (-1 if left else 1, 1, 1)
        display[hand] = {'rotation': place['rotation'],
                         'translation': [round(place['translation'][i] + flips[i] * (there[i] - here[i]) * 16, 2) + 0.0 for i in range(3)],
                         'scale': [round(value, 4) for value in grown['scale']]}
    return {'parent': 'minecraft:item/handheld', 'display': display}


def _layer_models(name, part):
    """The models of one layer: its icon's, and its held sprite's where the frame is held bigger."""
    icon = f'{MOD}:item/weapon/{name}/{part}'
    long = HELD[name] != SIZE
    models = {icon: {'parent': 'minecraft:item/generated' if long else 'minecraft:item/handheld', 'textures': {'layer0': icon}}}
    if long:
        models[f'{icon}_in_hand'] = {'parent': _held_model(name), 'textures': {'layer0': f'{icon}_in_hand'}}
    return models


def _composite(layers, held):
    """The weapon of its layers: one choice per slot by the stack's ``custom_model_data`` strings."""
    models = []
    for slot in ORDER:
        cases = []
        for name, of, part in layers:
            if of != slot:
                continue
            suffix = '_in_hand' if held and HELD[name] != SIZE else ''
            leaf = {'type': 'minecraft:model', 'model': f'{MOD}:item/weapon/{name}/{part}{suffix}'}
            if slot != UNTINTED:
                leaf['tints'] = [{'type': 'minecraft:custom_model_data', 'index': 0, 'default': -1}]
            cases.append({'when': f'{name}/{part}', 'model': leaf})
        models.append({'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': SLOTS.index(slot),
                       'cases': cases, 'fallback': {'type': 'minecraft:empty'}})
    return {'type': 'minecraft:composite', 'models': models}


def item(pack):
    """``items/weapon.json``: the icon where an icon is shown, the held sprite in every hand (as vanilla's spear)."""
    layers = pack.layers()
    return {'model': {'type': 'minecraft:select', 'property': 'minecraft:display_context',
                      'cases': [{'when': ICON_CONTEXTS, 'model': _composite(layers, held=False)}],
                      'fallback': _composite(layers, held=True)}}


def write_assets(pack, assets_dir):
    """Every layer's textures and models, and ``items/weapon.json`` that composes them. Returns the count."""
    assets = Path(assets_dir)
    layers = pack.layers()
    for name, _, part in layers:
        for held in {False, HELD[name] != SIZE}:
            texture = assets / 'textures/item/weapon' / name / f"{part}{'_in_hand' if held else ''}.png"
            texture.parent.mkdir(parents=True, exist_ok=True)
            layer(name, part, held).save(texture)
        for model, content in _layer_models(name, part).items():
            _write(assets / 'models' / f"{model.split(':')[1]}.json", content)
    for name in HELD:
        if HELD[name] != SIZE and name not in SPEAR_HELD:
            _write(assets / 'models/item/weapon' / f'{name}_in_hand.json', stretched(name))
    item_file = assets / 'items' / 'weapon.json'
    item_file.parent.mkdir(parents=True, exist_ok=True)
    item_file.write_text(json.dumps(item(pack), indent=1) + '\n')
    return len(layers)


def _write(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2) + '\n')


def _samples(pack, family, count):
    """``count`` different valid combinations of a family: every head once, then again with other furniture."""
    options = {slot: pack.choices(family, slot) for slot in SLOTS}
    found = []
    n = 0
    while len(found) < count and n < 400:
        parts = {slot: options[slot][(n if slot == 'head' else n * (i + 1) + n // 3) % len(options[slot])]
                 for i, slot in enumerate(SLOTS)}
        n += 1
        if pack.fits(family, parts):
            found.append(parts)
    return found


HAND_MARK = (255, 0, 0, 255)


def _marked(big, name, scale):
    """A held sprite with the cell the hand closes on framed in red: what is under it is what is held."""
    x, y = hand_cell(name)
    reach = 2
    box = [(x - reach) * scale, (y - reach) * scale, (x + reach + 1) * scale - 1, (y + reach + 1) * scale - 1]
    ImageDraw.Draw(big).rectangle(box, outline=HAND_MARK, width=2)
    return big


def sheet(pack, per_family=8, scale=10, background=(139, 139, 139, 255), held=False):
    """A review sheet on the inventory's own grey: a row per family, ``per_family`` different valid
    combinations across the materials; ``held``, the sprites as they are held, at the same grain,
    each with the hand's place framed in red."""
    materials = list(pack.materials)
    canvas = max(HELD.values()) if held else SIZE
    cell = canvas * scale + 6
    out = Image.new('RGBA', (per_family * cell + 6, len(pack.families) * cell + 6), background)
    for row, (family, spec) in enumerate(pack.families.items()):
        for col, parts in enumerate(_samples(pack, family, per_family)):
            icon = compose(spec['frame'], parts, pack.tint(materials[col % len(materials)]), held)
            big = icon.resize((icon.width * scale, icon.height * scale), Image.NEAREST)
            out.alpha_composite(_marked(big, spec['frame'], scale) if held else big, (6 + col * cell, 6 + row * cell))
    return out
