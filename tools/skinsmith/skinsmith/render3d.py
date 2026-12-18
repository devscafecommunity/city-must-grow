"""Sees a skin in 3D, without the game: every painted pixel of every face is a little square on the
player's model (classic arms), the outer layer inflated off the base as in the game, turned and
tilted, drawn back to front. Enough to judge whether the relief reads; not the game's lighting.
"""
import math

from PIL import Image, ImageDraw

from . import layout

LIGHT_DIR = (-0.4, 0.7, 0.6)


def _corners(part, face, u, v, inflate):
    p = layout.PARTS[part]
    w, h, d = p.size
    cx, cy, cz = p.center
    x0, x1 = cx - w / 2 - inflate, cx + w / 2 + inflate
    y0, y1 = cy - h / 2 - inflate, cy + h / 2 + inflate
    z0, z1 = cz - d / 2 - inflate, cz + d / 2 + inflate
    # Texel size on an inflated face: the face grows, its texels with it.
    sx, sy, sz = (x1 - x0) / w, (y1 - y0) / h, (z1 - z0) / d
    if face == "front":
        return [(x0 + (u + a) * sx, y1 - (v + b) * sy, z1) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, 0, 1)
    if face == "back":
        return [(x1 - (u + a) * sx, y1 - (v + b) * sy, z0) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, 0, -1)
    if face == "right":
        return [(x0, y1 - (v + b) * sy, z0 + (u + a) * sz) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (-1, 0, 0)
    if face == "left":
        return [(x1, y1 - (v + b) * sy, z1 - (u + a) * sz) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (1, 0, 0)
    if face == "top":
        return [(x0 + (u + a) * sx, y1, z0 + (v + b) * sz) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, 1, 0)
    return [(x0 + (u + a) * sx, y0, z1 - (v + b) * sz) for a, b in ((0, 0), (1, 0), (1, 1), (0, 1))], (0, -1, 0)


def _turn(point, yaw, pitch):
    x, y, z = point
    cy, sy = math.cos(yaw), math.sin(yaw)
    x, z = x * cy + z * sy, -x * sy + z * cy
    cp, sp = math.cos(pitch), math.sin(pitch)
    y, z = y * cp - z * sp, y * sp + z * cp
    return x, y, z


def render(img, yaw=30, pitch=14, scale=10, layers=("base", "overlay"), background=(70, 66, 60, 255)):
    """The skin on the model seen from yaw degrees round (0: face on) and pitch degrees up or down."""
    img = img.convert("RGBA")
    yaw, pitch = math.radians(yaw), math.radians(pitch)
    quads = []
    light = _turn(LIGHT_DIR, 0, 0)
    for part, p in layout.PARTS.items():
        is_overlay = p.overlay is None
        if ("overlay" if is_overlay else "base") not in layers:
            continue
        inflate = p.inflate if is_overlay else 0.0
        for face, (fx, fy, w, h) in layout.faces(part).items():
            for v in range(h):
                for u in range(w):
                    color = img.getpixel((fx + u, fy + v))
                    if color[3] == 0:
                        continue
                    corners, normal = _corners(part, face, u, v, inflate)
                    n = _turn(normal, yaw, pitch)
                    if n[2] <= 0:
                        continue
                    turned = [_turn(c, yaw, pitch) for c in corners]
                    depth = sum(c[2] for c in turned) / 4 + (0.01 if is_overlay else 0)
                    lit = 0.62 + 0.38 * max(0.0, sum(a * b for a, b in zip(normal, light)) / math.sqrt(sum(a * a for a in light)))
                    shaded = tuple(min(255, int(c * lit)) for c in color[:3])
                    quads.append((depth, turned, shaded))
    quads.sort(key=lambda q: q[0])
    size = (int(40 * scale), int(40 * scale))
    out = Image.new("RGBA", size, background)
    draw = ImageDraw.Draw(out)
    ox, oy = size[0] / 2, size[1] / 2 + 16 * scale * math.cos(pitch)
    for _, turned, color in quads:
        points = [(ox + x * scale, oy - y * scale) for x, y, _ in turned]
        draw.polygon(points, fill=color, outline=color)
    return out


def views(img, scale=6, yaws=(30, 150, -60), flat_too=False):
    """A strip of views of one skin; with flat_too, the same without the outer layer below it."""
    rows = [render(img, yaw, scale=scale) for yaw in yaws]
    if flat_too:
        rows += [render(img, yaw, scale=scale, layers=("base",)) for yaw in yaws]
    w, h = rows[0].size
    cols = len(yaws)
    strip = Image.new("RGBA", (w * cols, h * (len(rows) // cols)))
    for i, view in enumerate(rows):
        strip.paste(view, ((i % cols) * w, (i // cols) * h))
    return strip
