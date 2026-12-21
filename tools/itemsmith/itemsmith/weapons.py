"""Weapons by parts (decision forja-e-armas, section 8): one transparent layer per part.

The game composes a weapon's icon from its parts' layers (``minecraft:composite`` of ``select`` on
the stack's ``custom_model_data`` strings) and tints the metal by the material. So every layer here
is drawn in a neutral steel grey, and the layers of one FRAME line up: a frame fixes where the butt,
the guard (or the shaft's top) and the tip sit on the canvas, running bottom-left to top-right like
vanilla's sword. A part that serves families of two frames is drawn once per frame.

Adding a part: its JSON in the data pack + an entry in ``PARTS`` here; ``python -m itemsmith
weapons`` then writes the textures, the models and ``items/weapon.json``.
"""
import json
from pathlib import Path

from PIL import Image

SIZE = 16
# Neutral steel, meant to be multiplied by the material's tint.
LIGHT, MID, DARK, EDGE = (246, 246, 246, 255), (205, 205, 205, 255), (150, 150, 150, 255), (88, 88, 88, 255)
WOOD, WOOD_DARK, WOOD_LIGHT = (133, 88, 45, 255), (90, 58, 28, 255), (164, 114, 62, 255)
LEATHER, LEATHER_DARK, CORD = (96, 60, 36, 255), (64, 40, 24, 255), (150, 126, 86, 255)

# frame: (butt, guard, tip) — the butt pixel, the pixel the guard (or the shaft's top) sits on, the tip.
FRAMES = {
    'sword': ((2, 13), (5, 10), (13, 2)),
    'longsword': ((1, 14), (5, 10), (14, 1)),
    'dagger': ((4, 11), (7, 8), (11, 4)),
    'haft': ((3, 28), (20, 11), (20, 11)),
    'pole': ((1, 30), (16, 15), (16, 15)),
    'spear': ((1, 30), (21, 10), (21, 10)),
}
# The canvas of each frame: hafted and pole weapons are drawn at 32x32, where a head has room to
# read as what it is (the item model takes any square texture).
SIZES = {'sword': 16, 'longsword': 16, 'dagger': 16, 'haft': 32, 'pole': 32, 'spear': 32}


def _new(frame='sword'):
    size = SIZES[frame]
    return Image.new('RGBA', (size, size), (0, 0, 0, 0))


def _put(img, x, y, colour):
    if 0 <= x < img.width and 0 <= y < img.height:
        img.putpixel((x, y), colour)


def _blade(frame, width=2, tip='point', fuller=False, belly=0, short=0, clip=False, lugs=False):
    """A blade from just beyond the guard to the tip: ``width`` pixels across, lit along its upper
    edge, dark along its lower; ``belly`` widens it toward the tip (falchions), ``clip`` cuts the back
    of the point (messers), ``lugs`` adds the parrying hooks of a montante."""
    img = _new(frame)
    (_, (gx, gy), (tx, ty)) = FRAMES[frame]
    length = tx - gx - short
    for i in range(1, length + 1):
        x, y = gx + i, gy - i
        last = i == length
        wide = width + (belly if i > length * 0.55 and not last else 0)
        if tip == 'taper' and i > length * 0.6:
            wide = max(1, wide - 1)
        if last and tip in ('point', 'taper'):
            wide = 1
        _put(img, x, y, MID if not fuller else DARK)
        if wide >= 2:
            _put(img, x - 1, y, LIGHT)
            _put(img, x, y + 1, DARK if not clip or not last else (0, 0, 0, 0))
        else:
            _put(img, x, y, LIGHT if not last else MID)
        if wide >= 3:
            _put(img, x - 1, y - 1, LIGHT if not last else MID)
            _put(img, x + 1, y + 1, EDGE)
    if tip == 'round':
        _put(img, tx - short, ty - short, DARK)
    if lugs:
        _put(img, gx + 2, gy - 4, DARK)
        _put(img, gx + 4, gy - 2, DARK)
    return img


def _guard(frame, reach=2, curve=0, thick=False, rings=False, nagel=False, disc=False):
    """A cross through the guard's pixel, across the blade: ``reach`` pixels each way, its ends bent
    toward the tip by ``curve`` (or one each way for an S), a nail or rings beside it."""
    img = _new(frame)
    (_, (gx, gy), _) = FRAMES[frame]
    for k in range(-reach, reach + 1):
        bend = 0
        if abs(k) == reach and curve:
            bend = curve if curve != 9 else (1 if k > 0 else -1)
        x, y = gx + k + bend, gy + k - bend
        _put(img, x, y, MID if abs(k) < reach else DARK)
        if thick or disc:
            _put(img, x + 1, y, DARK)
    _put(img, gx, gy, LIGHT)
    if rings:
        _put(img, gx + 2, gy - 1, DARK)
        _put(img, gx + 1, gy - 2, DARK)
    if nagel:
        _put(img, gx + 1, gy - 1, EDGE)
    return img


def _grip(frame, colours=(LEATHER, LEATHER_DARK), wrap=None):
    """The grip between pommel and guard, one pixel thick with a shaded under-side."""
    img = _new(frame)
    ((bx, by), (gx, gy), _) = FRAMES[frame]
    for i in range(1, gx - bx):
        x, y = bx + i, by - i
        _put(img, x, y, colours[0] if not wrap or i % 2 else wrap)
        _put(img, x, y + 1, colours[1])
    return img


def _pommel(frame, shape='disc'):
    img = _new(frame)
    ((bx, by), _, _) = FRAMES[frame]
    cells = {
        'disc': [(0, 0, MID), (-1, 0, DARK), (0, 1, DARK), (-1, 1, EDGE), (0, -1, LIGHT), (1, 0, LIGHT)],
        'wheel': [(0, 0, LIGHT), (-1, 0, MID), (0, 1, MID), (-1, 1, DARK), (0, -1, MID), (1, 0, MID), (-1, -1, DARK), (1, 1, DARK)],
        'nut': [(0, 0, MID), (-1, -1, DARK), (1, 1, DARK), (0, 1, EDGE)],
        'lobed': [(0, 0, MID), (-1, -1, MID), (1, 1, MID), (-1, 0, LIGHT), (0, 1, DARK), (-1, 1, DARK)],
        'pear': [(0, 0, MID), (-1, 1, MID), (0, 1, DARK), (-1, 0, LIGHT), (-2, 2, DARK)],
        'fishtail': [(0, 0, MID), (-1, 1, MID), (-2, 1, DARK), (-1, 2, DARK), (-1, 0, LIGHT), (0, 1, DARK)],
        'globe': [(0, 0, LIGHT), (-1, 0, MID), (0, 1, MID), (-1, 1, MID), (-2, 1, DARK), (-1, 2, DARK), (0, -1, MID), (1, 0, MID)],
        'cap': [(0, 0, MID), (0, 1, DARK), (1, 1, DARK)],
        'button': [(0, 0, MID)],
        'rondel': [(0, 0, MID), (-1, -1, DARK), (1, 1, DARK)],
    }[shape]
    for dx, dy, colour in cells:
        _put(img, bx + dx, by + dy, colour)
    return img


def _shaft(frame, bands=False, light=False):
    """A wooden shaft from the butt to its top, two pixels thick on the big canvases, with iron
    straps (langets) under the head if ``bands``."""
    img = _new(frame)
    ((bx, by), (gx, gy), _) = FRAMES[frame]
    n = gx - bx
    big = SIZES[frame] > 16
    for i in range(n + 1):
        x, y = bx + i, by - i
        strap = bands and n - (9 if big else 4) <= i < n - 1
        top = (176, 176, 182, 255) if strap else (WOOD_LIGHT if light or big else WOOD)
        under = (118, 118, 124, 255) if strap else (WOOD if big else WOOD_DARK)
        _put(img, x, y, top)
        if big:
            _put(img, x + 1, y, under)
            _put(img, x + 1, y + 1, WOOD_DARK if not strap else (84, 84, 90, 255))
        elif i < n:
            _put(img, x, y + 1, under)
    return img


ROOT2 = 2 ** 0.5
# A head's flat is darker than a blade's, so its bright ground edge and lit rim show.
BODY, RIM = (176, 176, 176, 255), (214, 214, 214, 255)


def _inside(polygon, u, v):
    hit = False
    j = len(polygon) - 1
    for i in range(len(polygon)):
        (u1, v1), (u2, v2) = polygon[i], polygon[j]
        if (v1 > v) != (v2 > v) and u < (u2 - u1) * (v - v1) / (v2 - v1) + u1:
            hit = not hit
        j = i
    return hit


def _head(frame, *polygons, edges=()):
    """A head drawn from polygons in the weapon's own axes, so a historical profile is written as
    it is measured: ``u`` runs along the shaft from its top toward the tip, ``v`` across it, positive
    toward the cutting side (up-left on the icon, where vanilla's axe has its blade). The silhouette
    is lit from the upper left, shaded below, and outlined; ``edges`` (polygons again) mark the
    ground cutting edges, drawn bright."""
    img = _new(frame)
    size = SIZES[frame]
    (_, (gx, gy), _) = FRAMES[frame]
    k = 1.0 if size > 16 else 0.5
    mask = [[False] * size for _ in range(size)]
    sharp = [[False] * size for _ in range(size)]
    for y in range(size):
        for x in range(size):
            hits = 0
            keen = 0
            for sx, sy in ((0.25, 0.25), (0.75, 0.25), (0.25, 0.75), (0.75, 0.75)):
                dx, dy = x + sx - gx - 0.5, y + sy - gy - 0.5
                u, v = (dx - dy) / ROOT2 / k, (-dx - dy) / ROOT2 / k
                if any(_inside(polygon, u, v) for polygon in polygons):
                    hits += 1
                    if any(_inside(edge, u, v) for edge in edges):
                        keen += 1
            mask[y][x] = hits >= 2
            sharp[y][x] = keen >= 2

    def filled(x, y):
        return 0 <= x < size and 0 <= y < size and mask[y][x]

    for y in range(size):
        for x in range(size):
            if not mask[y][x]:
                continue
            lit = not filled(x, y - 1) or not filled(x - 1, y)
            shaded = not filled(x, y + 1) or not filled(x + 1, y)
            colour = BODY
            if shaded and lit:
                colour = DARK
            elif shaded:
                colour = EDGE
            elif sharp[y][x]:
                colour = LIGHT
            elif lit:
                colour = RIM
            img.putpixel((x, y), colour)
    return img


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
                                edges=[[(3.5, 9.8), (3.5, 12.5), (-10, 12.5), (-10, 9.8)]]),
    'axe_sparth': lambda f: _head(f, POLL, [(-2.5, 1), (0, 4), (8, 9), (0, 11), (-10, 9.5), (-6.5, 1)],
                                  edges=[[(8, 8.5), (0, 9.8), (-10, 8.5), (-10, 11.5), (8, 11.5)]]),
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

# part id -> how it is drawn on a frame.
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
    'grip_leather': lambda f: _grip(f),
    'grip_cord': lambda f: _grip(f, wrap=CORD),
    'grip_hand_and_half': lambda f: _grip(f),
    'grip_waisted': lambda f: _grip(f, (LEATHER_DARK, (40, 26, 16, 255)), wrap=LEATHER),
    'grip_two_hand': lambda f: _grip(f, wrap=LEATHER_DARK),
    'grip_scales': lambda f: _grip(f, (WOOD, WOOD_DARK), wrap=(190, 190, 190, 255)),
    'grip_long_scales': lambda f: _grip(f, (WOOD, WOOD_DARK), wrap=(190, 190, 190, 255)),
    'grip_dagger': lambda f: _grip(f, (WOOD, WOOD_DARK)),
    'grip_dagger_horn': lambda f: _grip(f, ((70, 64, 56, 255), (44, 40, 36, 255))),
    'haft_short': lambda f: _shaft(f),
    'haft_langets': lambda f: _shaft(f, bands=True),
    'haft_horseman': lambda f: _shaft(f, light=True),
    'haft_long': lambda f: _shaft(f),
    'haft_long_langets': lambda f: _shaft(f, bands=True),
    'shaft_spear': lambda f: _shaft(f, light=True),
    'shaft_short_spear': lambda f: _shaft(f),
    'shaft_pole': lambda f: _shaft(f),
    'shaft_pole_langets': lambda f: _shaft(f, bands=True),
    'shaft_pike': lambda f: _shaft(f, light=True),
    'shaft_long_pike': lambda f: _shaft(f),
}
PARTS.update(HEADS)

SLOTS = ('head', 'guard', 'grip', 'pommel')
# Drawn bottom to top: the grip under the pommel and guard, the head over the shaft.
ORDER = ('grip', 'pommel', 'head', 'guard')


def layer(frame, part):
    """The layer of ``part`` on ``frame`` (16x16, or 32x32 on the hafted and pole frames)."""
    return PARTS[part](frame)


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


def compose(frame, parts, colour=0xD3D8DE):
    """A weapon's icon: ``parts`` is slot -> part id (absent slots left out); metal tinted, wood not."""
    img = _new(frame)
    for slot in ORDER:
        part = parts.get(slot)
        if part:
            drawn = layer(frame, part)
            img.alpha_composite(tint(drawn, colour) if slot != 'grip' else drawn)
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


def write_assets(pack, assets_dir):
    """Every layer's texture and model, and ``items/weapon.json`` that composes them. Returns the count."""
    assets = Path(assets_dir)
    layers = pack.layers()
    for frame, slot, part in layers:
        texture = assets / 'textures' / 'item' / 'weapon' / frame / f'{part}.png'
        texture.parent.mkdir(parents=True, exist_ok=True)
        layer(frame, part).save(texture)
        model = assets / 'models' / 'item' / 'weapon' / frame / f'{part}.json'
        model.parent.mkdir(parents=True, exist_ok=True)
        model.write_text(json.dumps({'parent': 'minecraft:item/handheld',
                                     'textures': {'layer0': f'citymustgrow:item/weapon/{frame}/{part}'}}, indent=2) + '\n')
    models = []
    for slot in ORDER:
        cases = []
        for frame, of, part in layers:
            if of != slot:
                continue
            leaf = {'type': 'minecraft:model', 'model': f'citymustgrow:item/weapon/{frame}/{part}'}
            if slot != 'grip':
                leaf['tints'] = [{'type': 'minecraft:custom_model_data', 'index': 0, 'default': -1}]
            cases.append({'when': f'{frame}/{part}', 'model': leaf})
        models.append({'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': SLOTS.index(slot),
                       'cases': cases, 'fallback': {'type': 'minecraft:empty'}})
    item = assets / 'items' / 'weapon.json'
    item.parent.mkdir(parents=True, exist_ok=True)
    item.write_text(json.dumps({'model': {'type': 'minecraft:composite', 'models': models}}, indent=1) + '\n')
    return len(layers)


def sheet(pack, per_family=8, scale=10, background=(70, 66, 60, 255)):
    """A review sheet: a row per family, ``per_family`` different valid combinations across the materials."""
    materials = list(pack.materials)
    cell = SIZE * scale + 6
    out = Image.new('RGBA', (per_family * cell + 6, len(pack.families) * cell + 6), background)
    for row, (family, spec) in enumerate(pack.families.items()):
        options = {slot: pack.choices(family, slot) for slot in SLOTS}
        # Every head of the family once, left to right in the data pack's order, then again with
        # other furniture: the other slots turn as the columns go.
        col = 0
        n = 0
        while col < per_family and n < 400:
            parts = {slot: options[slot][(n if slot == 'head' else n * (i + 1) + n // 3) % len(options[slot])]
                     for i, slot in enumerate(SLOTS)}
            n += 1
            if not pack.fits(family, parts):
                continue
            icon = compose(spec['frame'], parts, pack.tint(materials[col % len(materials)]))
            big = icon.resize((SIZE * scale, SIZE * scale), Image.NEAREST)
            out.alpha_composite(big, (6 + col * cell, 6 + row * cell))
            col += 1
    return out
