"""Shows a flat RGBA image (a 16x16 item icon, or any crop) in 3D without the game: every opaque
pixel is extruded into a thin slab along its column, exactly like vanilla's `item/generated` model
does automatically at render time — this is the CRITICAL bit the demo exists to show: nothing here
feeds the game a 3D model, it just lets the look be judged before opening the game. Own tiny
per-pixel extrusion/painter's-algorithm renderer (itemsmith keeps its own copy rather than depending
on skinsmith's render3d, see the module docstring).
"""
import math

from PIL import Image, ImageDraw

LIGHT_DIR = (-0.4, 0.7, 0.6)
DEPTH = 0.125  # one sixteenth of a block, as vanilla extrudes a flat icon


def _turn(point, yaw, pitch):
    x, y, z = point
    cy, sy = math.cos(yaw), math.sin(yaw)
    x, z = x * cy + z * sy, -x * sy + z * cy
    cp, sp = math.cos(pitch), math.sin(pitch)
    y, z = y * cp - z * sp, y * sp + z * cp
    return x, y, z


def _face(cx, cy, d, face):
    """Corners (x, y, z) of one face of a unit cell centred at (cx, cy, 0), extruded by d toward
    the viewer, and its outward normal."""
    x0, x1 = cx - 0.5, cx + 0.5
    y0, y1 = cy - 0.5, cy + 0.5
    z0, z1 = -d, d
    if face == "front":
        return [(x0, y0, z1), (x1, y0, z1), (x1, y1, z1), (x0, y1, z1)], (0, 0, 1)
    if face == "back":
        return [(x1, y0, z0), (x0, y0, z0), (x0, y1, z0), (x1, y1, z0)], (0, 0, -1)
    if face == "top":
        return [(x0, y1, z0), (x1, y1, z0), (x1, y1, z1), (x0, y1, z1)], (0, 1, 0)
    if face == "bottom":
        return [(x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0)], (0, -1, 0)
    if face == "right":
        return [(x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0)], (1, 0, 0)
    return [(x0, y0, z1), (x0, y0, z0), (x0, y1, z0), (x0, y1, z1)], (-1, 0, 0)


def render(img, yaw=30, pitch=20, scale=12, background=(70, 66, 60, 255)):
    """The icon/crop in 3D, seen from yaw degrees round and pitch degrees up. Every opaque pixel is
    a thin extruded slab; the four side faces are only drawn at the edge of the opaque silhouette
    (an interior pixel with opaque neighbours shows no side), as the game's own extrusion does."""
    img = img.convert("RGBA")
    w, h = img.size
    yaw_r, pitch_r = math.radians(yaw), math.radians(pitch)
    light = _turn(LIGHT_DIR, 0, 0)
    light_len = math.sqrt(sum(a * a for a in light))
    quads = []

    def opaque(x, y):
        return 0 <= x < w and 0 <= y < h and img.getpixel((x, y))[3] > 0

    for y in range(h):
        for x in range(w):
            color = img.getpixel((x, y))
            if color[3] == 0:
                continue
            cx, cy = x - w / 2 + 0.5, (h - 1 - y) - h / 2 + 0.5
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
                corners, normal = _face(cx, cy, DEPTH, face)
                n = _turn(normal, yaw_r, pitch_r)
                if n[2] <= 0:
                    continue
                turned = [_turn(c, yaw_r, pitch_r) for c in corners]
                depth = sum(c[2] for c in turned) / 4
                lit = 0.55 + 0.45 * max(0.0, sum(a * b for a, b in zip(normal, light)) / light_len)
                shaded = tuple(min(255, int(c * lit)) for c in color[:3])
                quads.append((depth, turned, shaded))
    quads.sort(key=lambda q: q[0])
    size = (int((w + 4) * scale), int((h + 4) * scale))
    out = Image.new("RGBA", size, background)
    draw = ImageDraw.Draw(out)
    ox, oy = size[0] / 2, size[1] / 2
    for _, turned, color in quads:
        points = [(ox + px * scale, oy - py * scale) for px, py, _ in turned]
        draw.polygon(points, fill=color, outline=color)
    return out


def views(img, scale=10, yaws=(30, 150, -60)):
    """A strip of views of one icon, held at a few angles, as a player would turn it in hand."""
    rows = [render(img, yaw, scale=scale) for yaw in yaws]
    w, h = rows[0].size
    strip = Image.new("RGBA", (w * len(rows), h))
    for i, view in enumerate(rows):
        strip.paste(view, (i * w, 0))
    return strip
