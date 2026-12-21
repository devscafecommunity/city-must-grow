"""Shows a set worn, or a held item carried, on a plain mannequin — the third render the item system
needed: not just the flat icon or the raw 64x32 equipped texture, but the item seen ON the body,
without opening the game. Own small humanoid box model (head/body/arm x2/leg x2, mirrored down the
middle), built from the same part sizes `itemsmith.layout` already uses for the equipped texture, so
a worn set's pixels land on the right box without any extra bookkeeping. A held item (not part of a
worn set, e.g. a shield) is attached beside the right hand, extruded the same way `render3d` extrudes
any flat icon, and sorted into the very same draw order as the body so it occludes/is occluded
correctly as the mannequin turns.
"""
import math

from PIL import Image, ImageDraw

from . import armor, icon as icon_mod, layout, render3d, sets

LIGHT_DIR = (-0.4, 0.7, 0.6)
SKIN = (224, 178, 140, 255)
# Where a held item sits: in front of the chest, overlapping it a little, as a shield is actually
# carried (the first version put it tiny and loose beside the hip — this is the fix).
HAND = (3.0, 17.0, 4.6)
HELD_SCALE = 1.35
# Rendered this many times oversize, then shrunk down: the painter's algorithm draws hundreds of
# tiny adjacent unit quads with floating-point corners, and Pillow's own polygon rasteriser leaves
# thin background-coloured hairlines between them at 1x — invisible once supersampled away.
SUPERSAMPLE = 3


def _mirror(center):
    x, y, z = center
    return -x, y, z


# The six boxes of the mannequin: the two base parts of `layout.PARTS` (one side each), mirrored for
# the other side. A worn set paints a box from the matching base part's region of the shared sheet;
# both sides of a pair share the same crop, as vanilla's own armor model mirrors them.
BOXES = {
    "head": ("head", layout.PARTS["head"].center, layout.PARTS["head"].size),
    "body": ("body", layout.PARTS["body"].center, layout.PARTS["body"].size),
    "arm_right": ("arm", layout.PARTS["arm"].center, layout.PARTS["arm"].size),
    "arm_left": ("arm", _mirror(layout.PARTS["arm"].center), layout.PARTS["arm"].size),
    "leg_right": ("leg", layout.PARTS["leg"].center, layout.PARTS["leg"].size),
    "leg_left": ("leg", _mirror(layout.PARTS["leg"].center), layout.PARTS["leg"].size),
}


def _turn(point, yaw, pitch):
    x, y, z = point
    cy, sy = math.cos(yaw), math.sin(yaw)
    x, z = x * cy + z * sy, -x * sy + z * cy
    cp, sp = math.cos(pitch), math.sin(pitch)
    y, z = y * cp - z * sp, y * sp + z * cp
    return x, y, z


def _corners(center, size, face, u, v):
    """One unit cell (u, v) of a face of a box at `center`, `size` — same net-of-a-box math as
    skinsmith's and itemsmith's own renderers, generalised to an explicit box instead of a named
    part."""
    cx, cy, cz = center
    w, h, d = size
    x0, x1 = cx - w / 2, cx + w / 2
    y0, y1 = cy - h / 2, cy + h / 2
    z0, z1 = cz - d / 2, cz + d / 2
    if face == "front":
        return [(x0 + u + a, y1 - v - b, z1) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, 0, 1)
    if face == "back":
        return [(x1 - u - a, y1 - v - b, z0) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, 0, -1)
    if face == "right":
        return [(x0, y1 - v - b, z0 + u + a) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (-1, 0, 0)
    if face == "left":
        return [(x1, y1 - v - b, z1 - u - a) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (1, 0, 0)
    if face == "top":
        return [(x0 + u + a, y1, z0 + v + b) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, 1, 0)
    return [(x0 + u + a, y0, z1 - v - b) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, -1, 0)


def _body_quads(sheet, light):
    """The mannequin's six boxes: a flat skin tone where bare, or the sheet's pixels where `sheet`
    paints that part (an unpainted, fully transparent pixel of the sheet is bare skin there too, so
    a set that covers only some parts — a lone hood — still shows the rest of the body bare)."""
    quads = []
    for box_name, (part, center, size) in BOXES.items():
        w, h, d = size
        rects = layout.faces(part)
        for face, (fx, fy, fw, fh) in rects.items():
            for v in range(fh):
                for u in range(fw):
                    color = sheet.getpixel((fx + u, fy + v)) if sheet is not None else (0, 0, 0, 0)
                    if color[3] == 0:
                        color = (*SKIN[:3], 255)
                    corners, normal = _corners(center, size, face, u, v)
                    quads.append((corners, normal, color))
    return quads


def _held_quads(icon):
    """A flat icon, extruded and moved beside the right hand — the same per-pixel slab `render3d`
    builds for the icon alone, just translated and shrunk a little so it sits at a believable size."""
    icon = icon.convert("RGBA")
    w, h = icon.size
    ox, oy, oz = HAND
    quads = []

    def opaque(x, y):
        return 0 <= x < w and 0 <= y < h and icon.getpixel((x, y))[3] > 0

    for y in range(h):
        for x in range(w):
            color = icon.getpixel((x, y))
            if color[3] == 0:
                continue
            cx, cy = (x - w / 2 + 0.5) * HELD_SCALE + ox, ((h - 1 - y) - h / 2 + 0.5) * HELD_SCALE + oy
            faces = ["front", "back"]
            if not opaque(x, y - 1):
                faces.append("top")
            if not opaque(x, y + 1):
                faces.append("bottom")
            if not opaque(x - 1, y):
                faces.append("left")
            if not opaque(x + 1, y):
                faces.append("right")
            for face in faces:
                corners, normal = render3d._face(0, 0, render3d.DEPTH * HELD_SCALE, face)
                corners = [(px * HELD_SCALE + cx, py * HELD_SCALE + cy, pz + oz) for px, py, pz in corners]
                quads.append((corners, normal, color[:3] + (255,)))
    return quads


def render(name, yaw=35, pitch=14, scale=9, background=(70, 66, 60, 255)):
    """A worn set (`name` in `itemsmith.sets.SETS`) head to toe, or a held item (any other icon in
    `itemsmith.icon.ICONS`) carried in front of an otherwise bare mannequin."""
    held = name not in sets.SETS
    sheet = None if held else armor.garment(*sets.colors(name))
    quads = _body_quads(sheet, LIGHT_DIR)
    if held:
        quads += _held_quads(icon_mod.draw(name))

    yaw_r, pitch_r = math.radians(yaw), math.radians(pitch)
    light = _turn(LIGHT_DIR, 0, 0)
    light_len = math.sqrt(sum(a * a for a in light))
    drawn = []
    for corners, normal, color in quads:
        n = _turn(normal, yaw_r, pitch_r)
        if n[2] <= 0:
            continue
        turned = [_turn(c, yaw_r, pitch_r) for c in corners]
        depth = sum(c[2] for c in turned) / 4
        lit = 0.6 + 0.4 * max(0.0, sum(a * b for a, b in zip(normal, light)) / light_len)
        shaded = tuple(min(255, int(c * lit)) for c in color[:3])
        drawn.append((depth, turned, shaded))
    drawn.sort(key=lambda q: q[0])

    ss = scale * SUPERSAMPLE
    size = (int(34 * ss), int(44 * ss))
    out = Image.new("RGBA", size, background)
    draw = ImageDraw.Draw(out)
    ox, oy = size[0] / 2, size[1] - 4 * ss
    for _, turned, color in drawn:
        points = [(ox + x * ss, oy - y * ss) for x, y, _ in turned]
        draw.polygon(points, fill=color, outline=color)
    return out.resize((int(34 * scale), int(44 * scale)), Image.LANCZOS)


def views(name, scale=7, yaws=(30, 150, -60)):
    """A strip of views of the mannequin wearing or holding `name`."""
    rows = [render(name, yaw, scale=scale) for yaw in yaws]
    w, h = rows[0].size
    strip = Image.new("RGBA", (w * len(rows), h))
    for i, view in enumerate(rows):
        strip.paste(view, (i * w, 0))
    return strip
