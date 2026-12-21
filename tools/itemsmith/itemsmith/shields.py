"""The mod's shields, made by reshaping vanilla's own (decision armas-e-maos, the art rule: nothing
drawn from scratch; "for the shields the shape can change"). Vanilla's shield is a plate twelve by
twenty-two, one thick, and a handle; its texture has an iron rim one pixel wide that darkens down
the plate, planks inside and rivets by the rim. A shield of ours is that plate cut to another
outline: the planks are vanilla's own pixels, the rim is vanilla's own rim colours run along the new
outline, the handle is vanilla's handle. The model is plain boxes, one per run of rows of the same
width, under vanilla's `item/shield` (and `item/shield_blocking`) parents, so it sits on the arm,
in the hand and in the inventory exactly where vanilla's does.

The boxes are in the space vanilla's own shield is drawn in: the plate centred on the model's
origin, its outer face at z 2, the handle behind it (ShieldModel, turned by the special renderer's
scale(1, -1, -1)).
"""
import json
from dataclasses import dataclass
from pathlib import Path

from PIL import Image

from . import vanilla

MOD = 'citymustgrow'
SOURCE = 'entity/shield_base_nopattern'
# Vanilla's plate on its texture: the outer face, the inner face (both 12x22) and the handle's net.
PLATE = (12, 22)
FRONT, BACK, HANDLE = (1, 1), (14, 1), (26, 0, 16, 12)
# Where a shield of ours keeps them on its own 64x32 texture.
SIZE = (64, 32)
OUR_FRONT, OUR_BACK, OUR_HANDLE = (0, 0), (16, 0), (32, 0)
# The plate's faces in the model (sixteenths): outer at z 2, inner at z 1; the handle as vanilla's.
OUTER, INNER = 2, 1
GRIP = ((-1, -3, -5), (1, 3, 1))
# Vanilla's rivets sit in these columns of the plate, every fifth row from the fourth.
RIVET_COLUMNS, RIVET_EVERY, RIVET_FIRST = (2, 9), 5, 3
# A rivet goes this far inside the outline, where the row is at least this wide.
RIVET_INSET, RIVET_WIDTH = 2, 8


@dataclass(frozen=True)
class Shape:
    """A shield's outline: for each row from the top, half the row's width, on a plate `width` wide."""
    name: str
    width: int
    halves: tuple
    boss: bool = False

    @property
    def height(self):
        return len(self.halves)

    def row(self, r):
        """The columns [first, last) the plate covers in row r."""
        return self.width // 2 - self.halves[r], self.width // 2 + self.halves[r]

    def covers(self, c, r):
        return 0 <= r < self.height and self.row(r)[0] <= c < self.row(r)[1]

    def edge(self, c, r):
        """Whether (c, r) is on the outline: covered, with a side toward what is not."""
        return self.covers(c, r) and not all(self.covers(c + dc, r + dr) for dc, dr in ((1, 0), (-1, 0), (0, 1), (0, -1)))


def _disc(diameter):
    radius = diameter / 2
    return tuple(int((radius ** 2 - (r + 0.5 - radius) ** 2) ** 0.5 + 0.5) for r in range(diameter))


SHAPES = {shape.name: shape for shape in (
    # The round shield: a disc with an iron boss.
    Shape('round_shield', 14, _disc(14), boss=True),
    # The kite: a rounded top, then one long taper to the point.
    Shape('kite_shield', 12, (4, 5) + (6,) * 7 + (6, 5, 5, 5, 4, 4, 4, 3, 3, 3, 2, 2, 2, 1, 1)),
    # The heater: a flat top, straight to the middle, then the curve of a flat-iron to the point.
    Shape('heater_shield', 12, (6,) * 9 + (6, 6, 5, 5, 4, 4, 3, 2, 1)),
    # The tower shield: vanilla's own plate, wider and taller, the corners taken off.
    Shape('tower_shield', 14, (6,) + (7,) * 22 + (6,)),
)}


def _wood(face, c, r):
    """Vanilla's plank at column c, row r of a plate of any size: the inside of vanilla's plate
    (without its rim) repeated, and a rivet's pixel replaced by the plank above it."""
    source = vanilla.texture(SOURCE)
    inner_w, inner_h = PLATE[0] - 2, PLATE[1] - 2
    vc, vr = 1 + (c - 1) % inner_w, 1 + (r - 1) % inner_h
    if vc in RIVET_COLUMNS and (vr - RIVET_FIRST) % RIVET_EVERY == 0:
        vr -= 1
    return source.getpixel((face[0] + vc, face[1] + vr))


def _rim(face, shape, c, r):
    """Vanilla's rim colour for the outline's cell (c, r): the top edge's where the plate ends above
    it on the first row, else the side's at the same height down the plate (it darkens to the foot)."""
    source = vanilla.texture(SOURCE)
    vr = round(r * (PLATE[1] - 1) / (shape.height - 1))
    if r == 0:
        return source.getpixel((face[0] + PLATE[0] // 2, face[1]))
    side = 0 if c < shape.width / 2 else PLATE[0] - 1
    return source.getpixel((face[0] + side, face[1] + vr))


def _rivet(face, left, nth):
    source = vanilla.texture(SOURCE)
    row = RIVET_FIRST + RIVET_EVERY * (nth % ((PLATE[1] - RIVET_FIRST) // RIVET_EVERY + 1))
    return source.getpixel((face[0] + RIVET_COLUMNS[0 if left else 1], face[1] + min(row, PLATE[1] - 4)))


def _rivets(shape):
    """Where the rivets go: every fifth row wide enough, two pixels inside the outline on each side."""
    spots = {}
    rows = [r for r in range(RIVET_FIRST, shape.height - 2, RIVET_EVERY) if shape.halves[r] * 2 >= RIVET_WIDTH]
    for nth, r in enumerate(rows):
        first, last = shape.row(r)
        spots[(first + RIVET_INSET, r)] = (True, nth)
        spots[(last - 1 - RIVET_INSET, r)] = (False, nth)
    return spots


def _boss(shape):
    """The round shield's boss: the four cells at the plate's middle."""
    cx, cy = shape.width // 2, shape.height // 2
    return ((cx - 1, cy - 1), (cx, cy - 1), (cx - 1, cy), (cx, cy)) if shape.boss else ()


def plate(shape, face):
    """One face of the plate cut to `shape`, from vanilla's `face` (FRONT or BACK)."""
    img = Image.new('RGBA', (shape.width, shape.height))
    rivets = _rivets(shape) if face == FRONT else {}
    for r in range(shape.height):
        for c in range(*shape.row(r)):
            colour = _rim(face, shape, c, r) if shape.edge(c, r) else _wood(face, c, r)
            if (c, r) in rivets:
                colour = _rivet(face, *rivets[(c, r)])
            img.putpixel((c, r), colour)
    if face == FRONT:
        source = vanilla.texture(SOURCE)
        # The boss: vanilla's rim again, light above and to the left, dark below and to the right.
        shades = (source.getpixel((FRONT[0] + 1, FRONT[1])), source.getpixel((FRONT[0], FRONT[1] + 8)),
                  source.getpixel((FRONT[0], FRONT[1] + 8)), source.getpixel((FRONT[0] + 1, FRONT[1] + PLATE[1] - 1)))
        for cell, shade in zip(_boss(shape), shades):
            img.putpixel(cell, shade)
    return img


def texture(shape):
    """The shield's own texture: outer face, inner face (as seen from behind) and vanilla's handle."""
    img = Image.new('RGBA', SIZE)
    img.paste(plate(shape, FRONT), OUR_FRONT)
    img.paste(plate(shape, BACK).transpose(Image.Transpose.FLIP_LEFT_RIGHT), OUR_BACK)
    x, y, w, h = HANDLE
    img.paste(vanilla.texture(SOURCE).crop((x, y, x + w, y + h)), OUR_HANDLE)
    return img


def _uv(x0, y0, x1, y1):
    return [x0 * 16 / SIZE[0], y0 * 16 / SIZE[1], x1 * 16 / SIZE[0], y1 * 16 / SIZE[1]]


def _runs(shape):
    """Rows of the same width, joined: (first row, row after the last, first column, column after the last)."""
    runs = []
    for r in range(shape.height):
        columns = shape.row(r)
        if runs and runs[-1][2:] == columns:
            runs[-1] = (runs[-1][0], r + 1, *columns)
        else:
            runs.append((r, r + 1, *columns))
    return runs


def _slab(shape, r0, r1, c0, c1):
    """A box of the plate: rows r0..r1, columns c0..c1. Its sides take the outline's own pixels."""
    left, top = -shape.width / 2, shape.height / 2
    fx, fy = OUR_FRONT
    bx, by = OUR_BACK
    face = lambda uv: {'uv': uv, 'texture': '#shield'}
    return {
        'from': [left + c0, top - r1, INNER],
        'to': [left + c1, top - r0, OUTER],
        'faces': {
            'south': face(_uv(fx + c0, fy + r0, fx + c1, fy + r1)),
            'north': face(_uv(bx + shape.width - c1, by + r0, bx + shape.width - c0, by + r1)),
            'west': face(_uv(fx + c0, fy + r0, fx + c0 + 1, fy + r1)),
            'east': face(_uv(fx + c1 - 1, fy + r0, fx + c1, fy + r1)),
            'up': face(_uv(fx + c0, fy + r0, fx + c1, fy + r0 + 1)),
            'down': face(_uv(fx + c0, fy + r1 - 1, fx + c1, fy + r1)),
        },
    }


def _knob(shape):
    """The boss standing one pixel proud of the plate."""
    cells = _boss(shape)
    (c0, r0), (c1, r1) = cells[0], cells[-1]
    left, top = -shape.width / 2, shape.height / 2
    uv = _uv(OUR_FRONT[0] + c0, OUR_FRONT[1] + r0, OUR_FRONT[0] + c1 + 1, OUR_FRONT[1] + r1 + 1)
    return {'from': [left + c0, top - r1 - 1, OUTER], 'to': [left + c1 + 1, top - r0, OUTER + 1],
            'faces': {side: {'uv': uv, 'texture': '#shield'} for side in ('south', 'west', 'east', 'up', 'down')}}


def _grip():
    """Vanilla's handle, each face where vanilla's own net has it."""
    x, y = OUR_HANDLE
    face = lambda uv: {'uv': uv, 'texture': '#shield'}
    return {'from': list(GRIP[0]), 'to': list(GRIP[1]), 'faces': {
        'west': face(_uv(x, y + 6, x + 6, y + 12)),
        'east': face(_uv(x + 8, y + 6, x + 14, y + 12)),
        'up': face(_uv(x + 6, y, x + 8, y + 6)),
        'down': face(_uv(x + 8, y, x + 10, y + 6)),
        'north': face(_uv(x + 14, y + 6, x + 16, y + 12)),
    }}


def _first_person(shape):
    """Vanilla's first-person places, moved up or down so the plate's top edge is where vanilla's own
    is: a shorter shield would otherwise sink out of the view, a taller one cover more of it."""
    display = {}
    for hand in ('firstperson_righthand', 'firstperson_lefthand'):
        place = dict(vanilla.model('item/shield')['display'][hand])
        rise = (PLATE[1] - shape.height) / 2 * place['scale'][1]
        place['translation'] = [place['translation'][0], place['translation'][1] + rise, place['translation'][2]]
        display[hand] = place
    return display


def model(shape):
    """The shield at rest: vanilla's `item/shield` (its place in each hand and in the inventory), our boxes."""
    elements = [_slab(shape, *run) for run in _runs(shape)] + ([_knob(shape)] if shape.boss else []) + [_grip()]
    return {'parent': 'minecraft:item/shield', 'textures': {'shield': f'{MOD}:item/shield/{shape.name}',
                                                            'particle': f'{MOD}:item/shield/{shape.name}'},
            'display': _first_person(shape), 'elements': elements}


def blocking(shape):
    """The shield raised: the same boxes, where vanilla's `item/shield_blocking` holds its own."""
    return {'parent': f'{MOD}:item/{shape.name}', 'display': vanilla.model('item/shield_blocking')['display']}


def item(shape):
    """The item's model: raised while it is used, at rest otherwise (as vanilla's items/shield.json)."""
    at = lambda name: {'type': 'minecraft:model', 'model': f'{MOD}:item/{name}'}
    return {'model': {'type': 'minecraft:condition', 'property': 'minecraft:using_item',
                      'on_false': at(shape.name), 'on_true': at(f'{shape.name}_blocking')}}


def write_assets(assets_dir):
    """Every shield's texture, two models and item model into the mod's assets; how many shields."""
    root = Path(assets_dir)
    for shape in SHAPES.values():
        target = root / 'textures/item/shield' / f'{shape.name}.png'
        target.parent.mkdir(parents=True, exist_ok=True)
        texture(shape).save(target)
        _write(root / 'models/item' / f'{shape.name}.json', model(shape))
        _write(root / 'models/item' / f'{shape.name}_blocking.json', blocking(shape))
        _write(root / 'items' / f'{shape.name}.json', item(shape))
    return len(SHAPES)


def _write(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2) + '\n')
