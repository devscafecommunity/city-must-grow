"""Shows one of the game's own item models without the game: the very JSON the mod ships (its
elements, its textures, its parents up into vanilla's, its display transforms), alone and in the
mannequin's hand. Unlike `render3d`, which extrudes a loose PNG, this reads what the game reads, so
what is judged here is what the client will draw: a shield's plate and handle on the arm, a spear
at the size its in-hand model gives it.

The hand is the game's own chain (ItemInHandLayer, 1.21.11): the arm's pivot, a quarter turn down
and a half turn round, a step to the palm, then the model's display transform for that hand.
Coordinates here are the mannequin's: x to the viewer's right, y up, z toward the viewer, in
sixteenths of a block; the mannequin faces the viewer, so its right arm is on the viewer's left.
"""
import json
import math
from pathlib import Path

from PIL import Image, ImageDraw

from . import character, vanilla

MOD = 'citymustgrow'
LIGHT_DIR = (-0.4, 0.7, 0.6)
SUPERSAMPLE = 3
# A flat sprite (item/generated) is a sheet one sixteenth thick in the middle of the model's cube.
SHEET = (7.5, 8.5)
# The arm's pivot in the game's model (x, y down from the neck, z), per hand, and the palm's step.
SHOULDER = {'right': (-5.0, 2.0, 0.0), 'left': (5.0, 2.0, 0.0)}
PALM = {'right': (1 / 16, 0.125, -0.625), 'left': (-1 / 16, 0.125, -0.625)}
NECK = 24.0


class Assets:
    """Finds models and textures by id: the mod's in its assets directory, vanilla's in the client jar."""

    def __init__(self, root):
        self.root = Path(root)

    def model(self, name):
        namespace, path = _split(name)
        if namespace == 'minecraft':
            return vanilla.model(path)
        return json.loads((self.root / 'models' / f'{path}.json').read_text())

    def texture(self, name):
        namespace, path = _split(name)
        if namespace == 'minecraft':
            return vanilla.texture(path)
        return Image.open(self.root / 'textures' / f'{path}.png').convert('RGBA')

    def resolved(self, name):
        """A model with all its parents folded in: elements and textures of the nearest that has them,
        each display context of the nearest that sets it, and whether it ends in a flat sprite."""
        chain = []
        while name and not name.startswith('builtin/') and not name.startswith('minecraft:builtin/'):
            chain.append(self.model(name))
            name = chain[-1].get('parent')
        flat = name is not None and name.endswith('builtin/generated')
        textures, display, elements = {}, {}, None
        for model in reversed(chain):
            textures.update(model.get('textures', {}))
            display.update(model.get('display', {}))
            elements = model.get('elements', elements)
        return {'textures': textures, 'display': display, 'elements': elements, 'flat': flat}


def _split(name):
    namespace, _, path = name.rpartition(':')
    return namespace or 'minecraft', path


def _sprite_quads(img):
    """A flat sprite as the game extrudes it: each opaque pixel a cell of the sheet, sides only at the silhouette."""
    w, h = img.size
    step = 16 / w
    quads = []

    def opaque(x, y):
        return 0 <= x < w and 0 <= y < h and img.getpixel((x, y))[3] > 0

    for y in range(h):
        for x in range(w):
            if not opaque(x, y):
                continue
            box = ((x * step, 16 - (y + 1) * step, SHEET[0]), ((x + 1) * step, 16 - y * step, SHEET[1]))
            shown = {'south': True, 'north': True, 'up': not opaque(x, y - 1), 'down': not opaque(x, y + 1),
                     'west': not opaque(x - 1, y), 'east': not opaque(x + 1, y)}
            colour = img.getpixel((x, y))
            quads += [(_face(box, face, 0, 0, 1, 1), colour) for face, there in shown.items() if there]
    return quads


def _face(box, face, u0, v0, u1, v1):
    """The part of a box's face between the fractions (u0, v0) and (u1, v1) of it, u and v running as
    the game's default face UVs do (v down the face; u so the texture reads upright from outside)."""
    (x0, y0, z0), (x1, y1, z1) = box
    frames = {
        'south': ((x0, y1, z1), (x1 - x0, 0, 0), (0, y0 - y1, 0)),
        'north': ((x1, y1, z0), (x0 - x1, 0, 0), (0, y0 - y1, 0)),
        'east': ((x1, y1, z1), (0, 0, z0 - z1), (0, y0 - y1, 0)),
        'west': ((x0, y1, z0), (0, 0, z1 - z0), (0, y0 - y1, 0)),
        'up': ((x0, y1, z0), (x1 - x0, 0, 0), (0, 0, z1 - z0)),
        'down': ((x0, y0, z1), (x1 - x0, 0, 0), (0, 0, z0 - z1)),
    }
    origin, along, down = frames[face]
    return [tuple(origin[i] + along[i] * u + down[i] * v for i in range(3))
            for u, v in ((u0, v0), (u1, v0), (u1, v1), (u0, v1))]


def _element_quads(element, textures, assets):
    """A box of the model, each face cut into the texels its UV covers and painted with them."""
    box = (tuple(element['from']), tuple(element['to']))
    quads = []
    for face, spec in element.get('faces', {}).items():
        texture = spec['texture'].lstrip('#')
        while texture in textures:
            texture = textures[texture].lstrip('#')
        img = assets.texture(texture)
        u0, v0, u1, v1 = (spec['uv'][0] * img.width / 16, spec['uv'][1] * img.height / 16,
                          spec['uv'][2] * img.width / 16, spec['uv'][3] * img.height / 16)
        nu, nv = max(1, round(abs(u1 - u0))), max(1, round(abs(v1 - v0)))
        for j in range(nv):
            for i in range(nu):
                px = min(img.width - 1, int(min(u0, u1) + (i if u1 >= u0 else nu - 1 - i)))
                py = min(img.height - 1, int(min(v0, v1) + (j if v1 >= v0 else nv - 1 - j)))
                colour = img.getpixel((px, py))
                if colour[3] > 0:
                    quads.append((_face(box, face, i / nu, j / nv, (i + 1) / nu, (j + 1) / nv), colour))
    return quads


def quads(assets, name):
    """Every painted cell of the model `name`, in the model's own sixteenths: (four corners, colour)."""
    model = assets.resolved(name)
    if model['elements'] is not None:
        return [quad for element in model['elements'] for quad in _element_quads(element, model['textures'], assets)]
    if not model['flat']:
        raise ValueError(f'{name} has no elements and is not a flat sprite')
    layers = [assets.texture(model['textures'][key]) for key in sorted(model['textures']) if key.startswith('layer')]
    sprite = Image.new('RGBA', layers[0].size)
    for layer in layers:
        sprite.alpha_composite(layer)
    return _sprite_quads(sprite)


def _rotate(point, degrees):
    """Turned as the game's Quaternionf.rotationXYZ turns it: about z, then y, then x."""
    x, y, z = point
    rx, ry, rz = (math.radians(angle) for angle in degrees)
    x, y = x * math.cos(rz) - y * math.sin(rz), x * math.sin(rz) + y * math.cos(rz)
    x, z = x * math.cos(ry) + z * math.sin(ry), -x * math.sin(ry) + z * math.cos(ry)
    y, z = y * math.cos(rx) - z * math.sin(rx), y * math.sin(rx) + z * math.cos(rx)
    return x, y, z


def displayed(point, transform, left):
    """A point of the model (sixteenths) after the display `transform`, in blocks (ItemTransform.apply)."""
    rotation = transform.get('rotation', (0, 0, 0))
    translation = transform.get('translation', (0, 0, 0))
    scale = transform.get('scale', (1, 1, 1))
    flip = -1 if left else 1
    centred = tuple(point[i] / 16 - 0.5 for i in range(3))
    turned = _rotate(tuple(centred[i] * scale[i] for i in range(3)), (rotation[0], flip * rotation[1], flip * rotation[2]))
    return turned[0] + flip * translation[0] / 16, turned[1] + translation[1] / 16, turned[2] + translation[2] / 16


def in_hand(point, transform, hand):
    """A point of the model where the hanging arm of the mannequin holds it (ItemInHandLayer)."""
    x, y, z = displayed(point, transform, hand == 'left')
    palm, shoulder = PALM[hand], SHOULDER[hand]
    x, y, z = x + palm[0], y + palm[1], z + palm[2]
    return shoulder[0] - 16 * x, NECK - shoulder[1] + 16 * z, 16 * y - shoulder[2]


def held(assets, name, hand='right'):
    """The model `name` in the mannequin's `hand`, by its third-person display transform for that hand."""
    transform = assets.resolved(name)['display'].get(f'thirdperson_{hand}hand', {})
    return [([in_hand(corner, transform, hand) for corner in corners], colour) for corners, colour in quads(assets, name)]


def _normal(corners):
    a = tuple(corners[1][i] - corners[0][i] for i in range(3))
    b = tuple(corners[3][i] - corners[0][i] for i in range(3))
    n = (a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
    length = math.sqrt(sum(c * c for c in n)) or 1.0
    return tuple(c / length for c in n)


def paint(cells, yaw=30, pitch=14, scale=9, size=(34, 44), origin=(17, 4), background=(70, 66, 60, 255)):
    """Cells (four corners, colour) seen from `yaw` degrees round and `pitch` up, nearest last. Both
    sides of a cell are drawn: a model turned or flipped by its display transform shows either."""
    yaw_r, pitch_r = math.radians(yaw), math.radians(pitch)
    light_len = math.sqrt(sum(c * c for c in LIGHT_DIR))
    drawn = []
    for corners, colour in cells:
        turned = [character._turn(corner, yaw_r, pitch_r) for corner in corners]
        normal = _normal(turned)
        facing = normal if normal[2] >= 0 else tuple(-c for c in normal)
        lit = 0.6 + 0.4 * max(0.0, sum(a * b for a, b in zip(facing, LIGHT_DIR)) / light_len)
        drawn.append((sum(c[2] for c in turned) / 4, turned, tuple(min(255, int(c * lit)) for c in colour[:3])))
    drawn.sort(key=lambda cell: cell[0])
    ss = scale * SUPERSAMPLE
    out = Image.new('RGBA', (int(size[0] * ss), int(size[1] * ss)), background)
    draw = ImageDraw.Draw(out)
    ox, oy = origin[0] * ss, out.height - origin[1] * ss
    for _, turned, colour in drawn:
        draw.polygon([(ox + x * ss, oy - y * ss) for x, y, _ in turned], fill=colour, outline=colour)
    return out.resize((int(size[0] * scale), int(size[1] * scale)), Image.Resampling.LANCZOS)


def _body():
    return [(corners, colour) for corners, _, colour in character._body_quads(None, LIGHT_DIR)]


def alone(assets, name, yaws=(30, 150, -60), scale=9):
    """The model by itself, turned round its own middle: a strip of views."""
    cells = [([tuple(c - 8 for c in corner) for corner in corners], colour) for corners, colour in quads(assets, name)]
    return _strip([paint(cells, yaw, scale=scale, size=(40, 40), origin=(20, 20)) for yaw in yaws])


def on_character(assets, main=None, off=None, yaws=(30, 150, -60), scale=9):
    """The mannequin holding `main` in its right hand and `off` in its left: a strip of views."""
    cells = _body()
    cells += held(assets, main, 'right') if main else []
    cells += held(assets, off, 'left') if off else []
    return _strip([paint(cells, yaw, scale=scale, size=(56, 56), origin=(28, 8)) for yaw in yaws])


def _strip(views):
    w, h = views[0].size
    strip = Image.new('RGBA', (w * len(views), h))
    for i, view in enumerate(views):
        strip.paste(view, (i * w, 0))
    return strip
