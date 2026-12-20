#!/usr/bin/env python3
"""Pixel art for the mod's weapons (decision armas-e-maos §2): 16x16 PNGs, standard library only.

Melee weapons and polearms are laid along the diagonal like the vanilla swords (hilt bottom left, tip
top right); shields face the viewer; the longbow has its three drawn frames. Every shape gets a dark
outline of its own colour. Run from the repository root:

    python3 tools/weapon-art/weapons.py

It writes client-common/src/main/resources/assets/citymustgrow/textures/item/<weapon>.png.
"""
import math
import os
import struct
import zlib

SIZE = 16
OUT = 'client-common/src/main/resources/assets/citymustgrow/textures/item'

PALETTE = {
    'W': (242, 242, 244), 'S': (196, 198, 204), 'D': (133, 135, 143),   # iron: edge, flat, shadow
    'B': (212, 168, 74), 'b': (138, 106, 40),                           # brass
    'L': (107, 68, 38), 'l': (67, 40, 23),                              # leather grip
    'T': (156, 112, 64), 't': (101, 69, 34),                            # wooden shaft
    'P': (168, 122, 72), 'p': (110, 78, 44),                            # planks
    'R': (158, 42, 42), 'r': (94, 22, 22),                              # red paint
    'U': (52, 80, 140), 'u': (30, 46, 84),                              # blue paint
    'Y': (216, 176, 64),                                                # yellow paint
    'G': (232, 228, 216),                                               # string
    'F': (240, 240, 240), 'f': (176, 176, 176),                         # feather
}


class Canvas:
    def __init__(self):
        self.px = {}

    def put(self, x, y, colour):
        if 0 <= x < SIZE and 0 <= y < SIZE:
            self.px[(x, y)] = colour

    def diag(self, t, colour, side=0):
        """The cell t steps up the diagonal from the bottom-left corner, moved `side` across it."""
        self.put(t + max(side, 0), SIZE - 1 - t + max(-side, 0), colour)

    def across(self, t, width, colour):
        """A bar across the diagonal at step t (a guard, a head), `width` cells either side."""
        for i in range(-width, width + 1):
            self.put(t + i, SIZE - 1 - t + i, colour)

    def block(self, a0, a1, b0, b1, colour):
        """Fills the cells whose step up the diagonal lies in [a0, a1] and whose distance across it in [b0, b1]."""
        for y in range(SIZE):
            for x in range(SIZE):
                a = (x - y + SIZE - 1) / 2
                b = (x + y - SIZE + 1) / 2
                if a0 <= a <= a1 and b0 <= b <= b1:
                    self.put(x, y, colour)

    def outlined(self):
        """Every empty cell beside a filled one takes the darkest shade near it."""
        out = dict(self.px)
        for y in range(SIZE):
            for x in range(SIZE):
                if (x, y) in self.px:
                    continue
                near = [self.px[n] for n in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)) if n in self.px]
                if near:
                    r, g, b = min(near, key=sum)
                    out[(x, y)] = (int(r * 0.35), int(g * 0.35), int(b * 0.38))
        self.px = out
        return self

    def png(self, path):
        rows = b''
        for y in range(SIZE):
            rows += b'\x00'
            for x in range(SIZE):
                c = self.px.get((x, y))
                rows += bytes((*c, 255)) if c else b'\x00\x00\x00\x00'

        def chunk(kind, data):
            return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xFFFFFFFF)

        data = (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', SIZE, SIZE, 8, 6, 0, 0, 0))
                + chunk(b'IDAT', zlib.compress(rows, 9)) + chunk(b'IEND', b''))
        with open(path, 'wb') as f:
            f.write(data)


def c(key):
    return PALETTE[key]


def blade(canvas, start, end, wide):
    for t in range(start, end + 1):
        tip = t == end
        canvas.diag(t, c('S'))
        if not tip:
            canvas.diag(t, c('W'), side=1)
            if wide:
                canvas.diag(t, c('D'), side=-1)


def hilt(canvas, pommel, guard, guard_width):
    canvas.diag(pommel, c('B'))
    for t in range(pommel + 1, guard):
        canvas.diag(t, c('L') if t % 2 else c('l'))
    canvas.across(guard, guard_width, c('B'))
    canvas.diag(guard, c('b'))


def sword(blade_start, blade_end, guard_width, wide=True, pommel=1):
    canvas = Canvas()
    hilt(canvas, pommel, blade_start - 1, guard_width)
    blade(canvas, blade_start, blade_end, wide)
    return canvas.outlined()


def shaft(canvas, start, end, light='T', dark='t'):
    for t in range(start, end + 1):
        canvas.diag(t, c(light) if t % 3 else c(dark))


def mace():
    canvas = Canvas()
    canvas.diag(1, c('B'))
    shaft(canvas, 2, 9, 'L', 'l')
    canvas.block(9.5, 13, -1, 1, c('S'))
    canvas.block(10, 12.5, -2, -1.5, c('D'))
    canvas.block(10, 12.5, 1.5, 2, c('W'))
    canvas.block(9.5, 13, 0, 0, c('D'))
    return canvas.outlined()


def war_hammer():
    canvas = Canvas()
    canvas.diag(0, c('B'))
    shaft(canvas, 1, 11)
    canvas.block(10.5, 12.5, -3, 3, c('S'))
    canvas.block(10.5, 12.5, 2.5, 3, c('W'))
    canvas.block(10.5, 10.5, -3, 3, c('D'))
    canvas.block(10.5, 12.5, -3.5, -3, c('D'))
    canvas.diag(13, c('S'))
    return canvas.outlined()


def halberd():
    canvas = Canvas()
    shaft(canvas, 0, 12)
    # The axe blade on one side of the shaft, the back spike on the other, the point on top.
    canvas.block(9, 12.5, 0.5, 2.5, c('S'))
    canvas.block(9.5, 12, 3, 3, c('W'))
    canvas.block(10.5, 11, -2, -0.5, c('D'))
    for t in range(13, 16):
        canvas.diag(t, c('S') if t < 15 else c('W'))
    return canvas.outlined()


def pike():
    canvas = Canvas()
    shaft(canvas, 0, 12)
    canvas.across(12, 1, c('D'))
    for t in range(13, 16):
        canvas.diag(t, c('S') if t < 15 else c('W'))
    canvas.diag(13, c('W'), side=1)
    return canvas.outlined()


def javelin():
    canvas = Canvas()
    canvas.diag(1, c('F'))
    canvas.diag(1, c('f'), side=1)
    canvas.diag(2, c('F'), side=-1)
    shaft(canvas, 2, 12)
    canvas.diag(13, c('D'))
    canvas.diag(14, c('S'))
    canvas.diag(14, c('W'), side=1)
    canvas.diag(15, c('W'))
    return canvas.outlined()


def shield(inside, rim='D', paint='R', paint_dark='r', charge='Y', boss=True):
    """A shield facing the viewer: `inside(x, y)` says which cells it covers."""
    canvas = Canvas()
    cells = {(x, y) for y in range(SIZE) for x in range(SIZE) if inside(x, y)}
    for (x, y) in cells:
        edge = any(n not in cells for n in ((x + 1, y), (x - 1, y), (x, y + 1), (x, y - 1)))
        if edge:
            canvas.put(x, y, c(rim))
        elif x < 8:
            canvas.put(x, y, c(paint))
        else:
            canvas.put(x, y, c(paint_dark) if (x + y) % 5 == 0 else c(paint))
    xs = [x for x, _ in cells]
    ys = [y for _, y in cells]
    cx = (min(xs) + max(xs)) // 2
    cy = (min(ys) + max(ys)) // 2
    if boss:
        for (x, y) in ((cx, cy), (cx + 1, cy), (cx, cy + 1), (cx + 1, cy + 1)):
            canvas.put(x, y, c('S'))
        canvas.put(cx, cy, c('W'))
    else:
        for y in range(min(ys) + 2, max(ys) - 1):
            canvas.put(cx, y, c(charge))
            canvas.put(cx + 1, y, c(charge))
        for x in range(min(xs) + 2, max(xs) - 1):
            canvas.put(x, cy - 1, c(charge))
    return canvas.outlined()


def round_shield():
    return shield(lambda x, y: (x - 7.5) ** 2 + (y - 7.5) ** 2 <= 6.6 ** 2, paint='P', paint_dark='p')


def heater_shield():
    def inside(x, y):
        if y < 2 or y > 14 or x < 2 or x > 13:
            return False
        if y < 9:
            return True
        half = 6 * (1 - (y - 8) / 7) ** 0.7
        return abs(x - 7.5) <= half
    return shield(inside, paint='U', paint_dark='u', boss=False)


def kite_shield():
    def inside(x, y):
        if y < 1 or y > 15:
            return False
        if y < 5:
            return (x - 7.5) ** 2 + ((y - 5) * 1.3) ** 2 <= 5.5 ** 2
        half = 5.5 * (1 - (y - 5) / 11)
        return abs(x - 7.5) <= half + 0.5
    return shield(inside, paint='R', paint_dark='r', boss=False)


def tower_shield():
    return shield(lambda x, y: 3 <= x <= 12 and 0 <= y <= 15, paint='P', paint_dark='p', charge='R', boss=False)


def longbow(pull):
    """The longbow's limbs and string, drawn back by `pull` (0 to 3) with an arrow when drawn."""
    canvas = Canvas()
    back = pull
    top, bottom = (14, 1), (1, 14)
    steps = 40
    for i in range(steps + 1):
        # A limb from the top right to the bottom left, bowed away from the string (towards the top left).
        t = i / steps
        bow = (3.6 + 0.4 * back) * math.sin(math.pi * t)
        x = top[0] + (bottom[0] - top[0]) * t - 0.72 * bow
        y = top[1] + (bottom[1] - top[1]) * t - 0.72 * bow
        canvas.put(round(x), round(y), c('L') if 0.42 < t < 0.58 else c('T'))
    mid = ((top[0] + bottom[0]) / 2 + back * 0.9, (top[1] + bottom[1]) / 2 + back * 0.9)
    for (a, b) in ((top, mid), (mid, bottom)):
        steps = 12
        for s in range(steps + 1):
            canvas.put(round(a[0] + (b[0] - a[0]) * s / steps), round(a[1] + (b[1] - a[1]) * s / steps), c('G'))
    if pull > 0:
        nock = (round(mid[0]), round(mid[1]))
        for s in range(1, 9):
            canvas.put(nock[0] - s, nock[1] - s, c('t'))
        canvas.put(nock[0] - 9, nock[1] - 9, c('S'))
    return canvas.outlined()


ART = {
    'dagger': lambda: sword(6, 10, 1, wide=False, pommel=3),
    'short_sword': lambda: sword(5, 11, 1, wide=False, pommel=2),
    'arming_sword': lambda: sword(5, 14, 2),
    'longsword': lambda: sword(6, 15, 2, pommel=0),
    'flanged_mace': mace,
    'war_hammer': war_hammer,
    'halberd': halberd,
    'pike': pike,
    'javelin': javelin,
    'round_shield': round_shield,
    'heater_shield': heater_shield,
    'kite_shield': kite_shield,
    'tower_shield': tower_shield,
    'longbow': lambda: longbow(0),
    'longbow_pulling_0': lambda: longbow(1),
    'longbow_pulling_1': lambda: longbow(2),
    'longbow_pulling_2': lambda: longbow(3),
}


def main():
    os.makedirs(OUT, exist_ok=True)
    for name, draw in ART.items():
        draw().png(os.path.join(OUT, name + '.png'))
        print('wrote', name)


if __name__ == '__main__':
    main()
