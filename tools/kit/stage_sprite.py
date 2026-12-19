"""The kit's STAGE sprite (decision ui-kit, figures): a dark room behind a 3D figure, in a
pressed-in wooden rim, so the figure stands out of the parchment as on Mount & Blade's party
screen. A 32x32 nine-slice with a 3-pixel border; its middle a dark stone with a little grain,
the same everywhere so it tiles. Pure python (no PIL):

    python3 tools/kit/stage_sprite.py ui-kit/src/main/resources/assets/citymustgrow/textures/gui/sprites/kit/stage.png
"""
import struct
import sys
import zlib

SIZE = 32
RIM = (0x5A, 0x3E, 0x22)
SHADOW = (0x24, 0x1A, 0x12)
BEVEL = (0x30, 0x26, 0x1C)
STONE = (0x38, 0x30, 0x29)


def grain(x, y):
    """A small fixed ripple, -5..5, so the stone is not flat; no randomness, it tiles."""
    n = (x * 73856093 ^ y * 19349663) & 0xFFFF
    return (n % 11) - 5


def pixel(x, y):
    edge = min(x, y, SIZE - 1 - x, SIZE - 1 - y)
    if edge == 0:
        return RIM
    if edge == 1:
        return SHADOW if x < SIZE - 2 and y < SIZE - 2 else BEVEL
    if edge == 2:
        return BEVEL
    g = grain(x, y)
    return tuple(max(0, min(255, c + g)) for c in STONE)


def write(path):
    rows = []
    for y in range(SIZE):
        rows.append(b'\x00' + bytes(v for x in range(SIZE) for v in pixel(x, y) + (255,)))

    def chunk(kind, body):
        return struct.pack('>I', len(body)) + kind + body + struct.pack('>I', zlib.crc32(kind + body) & 0xFFFFFFFF)

    out = b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', SIZE, SIZE, 8, 6, 0, 0, 0))
    out += chunk(b'IDAT', zlib.compress(b''.join(rows), 9)) + chunk(b'IEND', b'')
    with open(path, 'wb') as file:
        file.write(out)


if __name__ == '__main__':
    write(sys.argv[1])
