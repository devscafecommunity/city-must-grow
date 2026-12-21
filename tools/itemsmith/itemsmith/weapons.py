"""Weapons by parts (decision forja-e-armas, section 8): one transparent 16x16 layer per part.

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
SHADES = {'+': LIGHT, '#': MID, '-': DARK, '=': EDGE, 'w': WOOD, 'd': WOOD_DARK, 'l': WOOD_LIGHT}

# frame: (butt, guard, tip) — the butt pixel, the pixel the guard (or the shaft's top) sits on, the tip.
FRAMES = {
    'sword': ((2, 13), (5, 10), (13, 2)),
    'longsword': ((1, 14), (5, 10), (14, 1)),
    'dagger': ((4, 11), (7, 8), (11, 4)),
    'haft': ((2, 13), (11, 4), (11, 4)),
    'pole': ((1, 14), (12, 3), (12, 3)),
}


def _new():
    return Image.new('RGBA', (SIZE, SIZE), (0, 0, 0, 0))


def _put(img, x, y, colour):
    if 0 <= x < SIZE and 0 <= y < SIZE:
        img.putpixel((x, y), colour)


def _blade(frame, width=2, tip='point', fuller=False, belly=0, short=0, clip=False, lugs=False):
    """A blade from just beyond the guard to the tip: ``width`` pixels across, lit along its upper
    edge, dark along its lower; ``belly`` widens it toward the tip (falchions), ``clip`` cuts the back
    of the point (messers), ``lugs`` adds the parrying hooks of a montante."""
    img = _new()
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
    img = _new()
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
    img = _new()
    ((bx, by), (gx, gy), _) = FRAMES[frame]
    for i in range(1, gx - bx):
        x, y = bx + i, by - i
        _put(img, x, y, colours[0] if not wrap or i % 2 else wrap)
        _put(img, x, y + 1, colours[1])
    return img


def _pommel(frame, shape='disc'):
    img = _new()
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
    """A wooden shaft from the butt to its top, iron straps (langets) under the head if ``bands``."""
    img = _new()
    ((bx, by), (gx, gy), _) = FRAMES[frame]
    n = gx - bx
    for i in range(n + 1):
        x, y = bx + i, by - i
        _put(img, x, y, WOOD_LIGHT if light else WOOD)
        if i < n:
            _put(img, x, y + 1, WOOD_DARK)
        if bands and n - 4 <= i < n - 1:
            _put(img, x, y, (170, 170, 176, 255) if i % 2 else (120, 120, 126, 255))
    return img


def _sprite(frame, rows):
    """A head drawn as a 7x7 sprite whose middle cell is the shaft's top."""
    img = _new()
    (_, (gx, gy), _) = FRAMES[frame]
    for r, row in enumerate(rows):
        for c, ch in enumerate(row):
            if ch in SHADES:
                _put(img, gx - 3 + c, gy - 3 + r, SHADES[ch])
    return img


# Heads on a shaft: 7x7 sprites, the shaft's top in the middle (column 3, row 3); the shaft runs
# down-left from there, so "up-right" is the tip's way.
HEADS = {
    'axe_bearded': ['.......', '..++...', '.+##-..', '.+##...', '.+#-...', '..-....', '.......'],
    'axe_broad': ['.++....', '+###...', '+###-..', '+###...', '+##-...', '.+-....', '.......'],
    'axe_horseman': ['.......', '..+....', '.+#-.-.', '..##-..', '..-....', '.......', '.......'],
    'axe_dane': ['.++....', '+##-...', '+###-..', '+###...', '.+#-...', '..+-...', '.......'],
    'axe_sparth': ['.+++...', '+###...', '+###-..', '+###...', '+##-...', '+#-....', '.+.....'],
    'axe_bardiche': ['..+++..', '.+##-..', '+###-..', '+###...', '+##....', '+#-....', '+-.....'],
    'mace_knobbed': ['.......', '...-+-.', '..-###+', '..+###-', '...-#-.', '.......', '.......'],
    'mace_pear': ['.......', '...++..', '..+##-.', '..+##-.', '...--..', '.......', '.......'],
    'mace_flanged': ['....+..', '..-+#+.', '..+###+', '.-###-.', '..+#-..', '...-...', '.......'],
    'mace_morning_star': ['...+.+.', '..-###+', '.+####.', '..###-+', '.+-#-..', '...-...', '.......'],
    'hammer_horseman': ['.......', '.++....', '.+##-..', '..###-.', '....##-', '.....-.', '.......'],
    'hammer_raven_beak': ['.......', '.+.....', '.+#-...', '..###-.', '...-##.', '.....#-', '......-'],
    'hammer_spiked': ['.....+.', '.++.+..', '.+##-..', '..###-.', '....##-', '....-#-', '.......'],
    'spear_leaf': ['.....+.', '...++#.', '...+#-.', '...#-..', '.......', '.......', '.......'],
    'spear_winged': ['.....+.', '...++#.', '.-.+#-.', '..-#-..', '....-..', '.....-.', '.......'],
    'spear_awl': ['......+', '.....+.', '....+..', '...#...', '.......', '.......', '.......'],
    'spear_ox_tongue': ['.....++', '...++#-', '..+##-.', '..+#-..', '...-...', '.......', '.......'],
    'pike_square': ['.......', '.....+.', '....+-.', '...#...', '.......', '.......', '.......'],
    'halberd_head': ['....+.+', '.++.+#.', '+##-#..', '+###-..', '.+#-##-', '..-..-.', '.......'],
    'halberd_bill': ['...++.+', '..+#-+.', '..+#+#.', '..+##..', '...#-#-', '.......', '.......'],
    'halberd_glaive': ['....++.', '...+##-', '..+##-.', '..+#-..', '...#...', '.......', '.......'],
    'halberd_partisan': ['.....++', '....+#-', '.-.+#-.', '..-#-..', '...-#-.', '.....-.', '.......'],
    'halberd_voulge': ['...+...', '.++#...', '+###...', '+###...', '+##-...', '.+-....', '.......'],
    'halberd_lucerne': ['.....+.', '.+-.+..', '.-##-..', '..###-.', '...-##-', '....-.-', '.......'],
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
PARTS.update({name: (lambda f, rows=rows: _sprite(f, rows)) for name, rows in HEADS.items()})

SLOTS = ('head', 'guard', 'grip', 'pommel')
# Drawn bottom to top: the grip under the pommel and guard, the head over the shaft.
ORDER = ('grip', 'pommel', 'head', 'guard')


def layer(frame, part):
    """The 16x16 layer of ``part`` on ``frame``."""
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
    img = _new()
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
    item.write_text(json.dumps({'model': {'type': 'minecraft:composite', 'models': models}}, indent=1) + '\n')
    return len(layers)


def sheet(pack, per_family=10, scale=6, background=(70, 66, 60, 255)):
    """A review sheet: a row per family, ``per_family`` different valid combinations across the materials."""
    materials = list(pack.materials)
    cell = SIZE * scale + 6
    out = Image.new('RGBA', (per_family * cell + 6, len(pack.families) * cell + 6), background)
    for row, (family, spec) in enumerate(pack.families.items()):
        options = {slot: pack.choices(family, slot) for slot in SLOTS}
        col = 0
        n = 0
        while col < per_family and n < 400:
            parts = {slot: options[slot][(n * (i + 1) + n // 3) % len(options[slot])] for i, slot in enumerate(SLOTS)}
            n += 1
            if not pack.fits(family, parts):
                continue
            icon = compose(spec['frame'], parts, pack.tint(materials[col % len(materials)]))
            big = icon.resize((SIZE * scale, SIZE * scale), Image.NEAREST)
            out.alpha_composite(big, (6 + col * cell, 6 + row * cell))
            col += 1
    return out
