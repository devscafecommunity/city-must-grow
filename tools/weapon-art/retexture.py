#!/usr/bin/env python3
"""Weapon textures made by EDITING vanilla Minecraft textures, never drawn from scratch
(docs/decisions/armas-e-maos.md, wave 3 player feedback: the javelin and the polearms read as a
bare stick, worse than a plain vanilla sword). Every weapon here is a crop, recolour, mirror,
stretch or composite of real vanilla item pixels (iron_sword, iron_axe, iron_hoe, iron_pickaxe,
stone_sword, bow, trident, the shield's own 3D texture): nothing is painted free-hand.

Needs Pillow (only for THIS offline dev tool, never shipped, never run by the build -
tools/weapon-art/weapons.py is deliberately stdlib-only because it draws original pixel art;
this script's whole point is to decode/recombine real vanilla PNGs, which needs a PNG decoder
Pillow already gives us for free).

Run from the repository root (needs the Fabric Loom vanilla client jar already downloaded, i.e.
after any prior `./gradlew` build has touched the fabric module):

    python3 tools/weapon-art/retexture.py
"""
import glob
import json
import os
import zipfile
from io import BytesIO

from PIL import Image

OUT = 'client-common/src/main/resources/assets/citymustgrow/textures/item'
MODELS = 'client-common/src/main/resources/assets/citymustgrow/models/item'


def find_client_jar():
    candidates = glob.glob(os.path.expanduser('~/.gradle/caches/fabric-loom/*/minecraft-client.jar'))
    if not candidates:
        raise SystemExit('no Fabric Loom vanilla client jar found; run a Fabric build once first')
    return sorted(candidates)[-1]


class Vanilla:
    """Lazily reads vanilla assets straight out of the client jar: no copy is committed."""

    def __init__(self, jar_path):
        self.zip = zipfile.ZipFile(jar_path)

    def texture(self, path):
        with self.zip.open(f'assets/minecraft/textures/item/{path}.png') as f:
            return Image.open(BytesIO(f.read())).convert('RGBA')

    def entity_texture(self, path):
        with self.zip.open(f'assets/minecraft/textures/entity/{path}.png') as f:
            return Image.open(BytesIO(f.read())).convert('RGBA')


def blank(size=(16, 16)):
    return Image.new('RGBA', size, (0, 0, 0, 0))


def recolour(img, mapping, tolerance=0):
    """Replaces exact RGB matches (alpha kept) - a literal retexture, not a redraw."""
    out = img.copy()
    px = out.load()
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            if (r, g, b) in mapping:
                nr, ng, nb = mapping[(r, g, b)]
                px[x, y] = (nr, ng, nb, a)
    return out


def hue_shift(img, target_rgb, source_family):
    """Keeps each pixel's brightness but recolours it towards `target_rgb` if its colour is
    inside `source_family` (a set of exact vanilla RGB triples to treat as 'the paintable area').
    Used to repaint a vanilla wood/metal area a different tone without inventing new shapes."""
    out = img.copy()
    px = out.load()
    tr, tg, tb = target_rgb
    tmax = max(tr, tg, tb, 1)
    for y in range(out.height):
        for x in range(out.width):
            r, g, b, a = px[x, y]
            if a == 0 or (r, g, b) not in source_family:
                continue
            brightness = max(r, g, b) / 255
            px[x, y] = (min(255, int(tr * brightness / (tmax / 255) / 255 * 255)),
                        min(255, int(tg * brightness / (tmax / 255) / 255 * 255)),
                        min(255, int(tb * brightness / (tmax / 255) / 255 * 255)), a)
    return out


def crop_diagonal(img, keep_min, keep_max):
    """Keeps only the pixels whose diagonal coordinate a=x-y lies in [keep_min, keep_max],
    erasing the rest - shortens or trims a blade/shaft without redrawing it."""
    out = blank(img.size)
    src = img.load()
    dst = out.load()
    for y in range(img.height):
        for x in range(img.width):
            a = x - y
            if keep_min <= a <= keep_max and src[x, y][3] > 0:
                dst[x, y] = src[x, y]
    return out


def crop_rows(img, y_min, y_max):
    """Keeps only the rows [y_min, y_max] - splits a vanilla tool's head from its haft (they sit
    at opposite ends of the icon, not along the sword-style diagonal)."""
    out = blank(img.size)
    src = img.load()
    dst = out.load()
    for y in range(max(0, y_min), min(img.height, y_max + 1)):
        for x in range(img.width):
            if src[x, y][3] > 0:
                dst[x, y] = src[x, y]
    return out


def shift(img, dx, dy, size=None):
    size = size or img.size
    out = blank(size)
    out.paste(img, (dx, dy), img)
    return out


def paste(base, overlay, pos):
    out = base.copy()
    out.paste(overlay, pos, overlay)
    return out


def mirror_onto(img, axis_x):
    """Mirrors the image across a vertical line at `axis_x` and draws the mirror UNDER the
    original - used to turn an axe's one-sided head into a two-sided mace/hammer head."""
    out = img.copy()
    mirrored = img.transpose(Image.FLIP_LEFT_RIGHT)
    mirrored = shift(mirrored, 2 * axis_x - img.width, 0)
    base = blank(img.size)
    base.paste(mirrored, (0, 0), mirrored)
    base.paste(img, (0, 0), img)
    return base


def main():
    v = Vanilla(find_client_jar())
    os.makedirs(OUT, exist_ok=True)
    weapons = {}

    iron_sword = v.texture('iron_sword')
    stone_sword = v.texture('stone_sword')
    iron_axe = v.texture('iron_axe')
    iron_hoe = v.texture('iron_hoe')
    iron_pickaxe = v.texture('iron_pickaxe')
    trident = v.texture('trident').resize((16, 16), Image.NEAREST)
    bow = v.texture('bow')
    bow_pulls = [v.texture(f'bow_pulling_{i}') for i in range(3)]

    # -- swords: the vanilla iron sword, re-cropped/re-composed, never a new silhouette --------
    weapons['arming_sword'] = iron_sword  # the decision's own "ruler": the vanilla sword as is
    weapons['short_sword'] = crop_diagonal(iron_sword, -99, 10)  # 3 fewer blade steps at the tip
    weapons['dagger'] = crop_diagonal(iron_sword, -99, 7)  # a short, single-hand blade
    # longsword: the same blade, but a longer two-handed grip (duplicate the grip band once more
    # towards the pommel corner, the way a real long grip simply has more of the same wrapping).
    grip_band = crop_diagonal(iron_sword, 11, 12)
    longsword = iron_sword.copy()
    longsword.paste(shift(grip_band, -2, 2), (0, 0), shift(grip_band, -2, 2))
    weapons['longsword'] = longsword

    # -- polearms and blunt weapons: a real tool head mounted on a real tool haft ---------------
    # (iron_axe/iron_hoe put the head in the top rows and the haft in the bottom rows - not split
    # along the sword-style diagonal, so these use a plain row split instead of crop_diagonal)
    axe_head = crop_rows(iron_axe, 0, 8)
    axe_haft = crop_rows(iron_axe, 9, 15)
    pick_spike = crop_rows(iron_pickaxe, 2, 8)  # the pickaxe's long thin spike half
    hoe_haft = crop_rows(iron_hoe, 9, 15)
    trident_tip = crop_rows(trident, 0, 3)  # just the pointed tip of the fork

    weapons['flanged_mace'] = paste(axe_haft, mirror_onto(axe_head, 9), (0, 0))
    hammer_head = paste(axe_head, shift(pick_spike, -2, -2), (0, 0))
    weapons['war_hammer'] = paste(axe_haft, hammer_head, (0, 0))
    halberd_head = paste(axe_head, shift(trident_tip, -1, -1), (0, 0))
    weapons['halberd'] = paste(axe_haft, halberd_head, (0, 0))
    weapons['pike'] = paste(hoe_haft, shift(trident_tip, -3, 5), (0, 0))

    # -- javelin: the vanilla trident, retextured to an all-iron head on a wooden haft -----------
    # (the decision doc's own example: "tridente vanilla retexturado para javelin"); the icon's
    # fork head is already white/grey (reads as metal already), only its haft is the teal-green
    # that needs retexturing to wood.
    teal_family = {(46, 94, 80), (22, 71, 57), (88, 157, 142), (64, 121, 105)}
    teal_family = {c + (255,) for c in teal_family}
    weapons['javelin'] = hue_shift(trident, (158, 112, 64), teal_family)

    # -- longbow: the vanilla bow, resized and retextured darker, richer wood -------------------
    wood_family = {(130, 86, 11, 255), (108, 70, 12, 255), (77, 50, 13, 255), (158, 105, 13, 255)}
    for name, img in (('longbow', bow), ('longbow_pulling_0', bow_pulls[0]),
                       ('longbow_pulling_1', bow_pulls[1]), ('longbow_pulling_2', bow_pulls[2])):
        bigger = img.resize((20, 20), Image.NEAREST)
        canvas = blank((16, 16))
        canvas.paste(bigger.crop((2, 2, 18, 18)), (0, 0), bigger.crop((2, 2, 18, 18)))
        weapons[name] = hue_shift(canvas, (92, 58, 22), wood_family)

    for name, img in weapons.items():
        img.save(os.path.join(OUT, name + '.png'))
        print('wrote', name)

    make_shield_textures(v)


def make_shield_textures(v):
    """The flat item icon for each shield is a crop of the REAL front plate of vanilla's own 3D
    shield texture (ShieldModel.java: a 12x22 box at UV (0,0) on the 64x64 atlas puts the visible
    front face at x=1..13, y=1..23) - not an invented flat square. Each tier only changes the paint
    on that real plate, recoloured from the texture's own wood/iron pixel families (the engine's
    shield special-model renderer is hardcoded to vanilla's own texture - see TridentSpecialRenderer
    and ShieldSpecialRenderer in the vanilla sources, so a modded shield cannot reuse that 3D
    renderer; it keeps the standard flat item model like every vanilla tool/sword icon, but now
    built from the shield's own real pixels instead of a painted-from-scratch shape)."""
    base = v.entity_texture('shield_base_nopattern')
    front = base.crop((1, 1, 13, 23))  # the real front plate, 12x22
    wood_family, metal_family = set(), set()
    px = front.load()
    for y in range(front.height):
        for x in range(front.width):
            r, g, b, a = px[x, y]
            if a == 0:
                continue
            (wood_family if abs(r - g) > 10 or abs(g - b) > 10 else metal_family).add((r, g, b))

    tiers = {
        'round_shield': ((133, 94, 56), (128, 130, 138)),  # bare planks, plain iron rim
        'heater_shield': ((52, 80, 140), (196, 198, 204)),  # blue field, bright rim
        'kite_shield': ((158, 42, 42), (196, 198, 204)),  # red field, bright rim
        'tower_shield': ((79, 57, 25), (90, 92, 99)),  # dark planks, heavier/duller iron
    }
    for name, (wood_rgb, metal_rgb) in tiers.items():
        tinted = hue_shift(front, wood_rgb, wood_family)
        tinted = hue_shift(tinted, metal_rgb, metal_family)
        # 12x22 -> 16x16 icon canvas, centred, aspect kept (same trick vanilla's own banner icon uses)
        scale = 16 / 22
        resized = tinted.resize((round(12 * scale), 16), Image.NEAREST)
        canvas = blank((16, 16))
        canvas.paste(resized, ((16 - resized.width) // 2, 0), resized)
        canvas.save(os.path.join(OUT, name + '.png'))
        print('wrote', name)


if __name__ == '__main__':
    main()
