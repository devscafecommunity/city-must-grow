#!/usr/bin/env python3
"""Pixel art for the Cartographer's Hand (decision mao-do-cartografo): a 16x16 PNG, standard library only.

A parchment plan on a gilded board, three zones washed on it, with a brass compass over its corner. Run
from the repository root:

    python3 tools/hand-art/hand.py

It writes client-common/src/main/resources/assets/citymustgrow/textures/item/cartographers_hand.png.
"""
import os
import struct
import zlib

SIZE = 16
OUT = 'client-common/src/main/resources/assets/citymustgrow/textures/item/cartographers_hand.png'

PALETTE = {
    '.': None,
    'G': (232, 186, 64), 'g': (150, 108, 30),       # gilded board: light, shadow
    'P': (236, 220, 178), 'p': (204, 182, 134),     # parchment, its grain
    'B': (79, 163, 224), 'Y': (224, 192, 64), 'R': (224, 80, 80),  # zones: houses, fields, kept clear
    'L': (120, 84, 48),                             # ink: a road
    'C': (212, 168, 74), 'c': (110, 78, 30),        # brass compass, its rim
    'W': (245, 245, 240), 'N': (200, 30, 30),       # compass face, its needle
}

ART = [
    '..gggggggggggg..',
    '.gGGGGGGGGGGGGg.',
    'gGPPPPPpPPPPPPGg',
    'gGPBBBPPPYYYYPGg',
    'gGPBBBPLPYYYYPGg',
    'gGPBBBPLPYYYYPGg',
    'gGPPPPPLPPPPPPGg',
    'gGPLLLLLLLLLPPGg',
    'gGPPPPPLPPPcccGg',
    'gGPRRRPLPPcCWCcg',
    'gGPRRRPLPcCWNWCc',
    'gGPRRRPLPcWNNNWc',
    'gGPPPPPPPcCWNWCc',
    '.gGGGGGGGGcCWCc.',
    '..gggggggggcccg.',
    '................',
]


def png(pixels):
    raw = b''.join(b'\x00' + b''.join(struct.pack('BBBB', *p) for p in row) for row in pixels)

    def chunk(kind, data):
        return struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data) & 0xFFFFFFFF)

    return (b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', SIZE, SIZE, 8, 6, 0, 0, 0))
            + chunk(b'IDAT', zlib.compress(raw, 9)) + chunk(b'IEND', b''))


def main():
    assert len(ART) == SIZE and all(len(row) == SIZE for row in ART)
    pixels = [[(0, 0, 0, 0) if PALETTE[c] is None else PALETTE[c] + (255,) for c in row] for row in ART]
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    with open(OUT, 'wb') as out:
        out.write(png(pixels))
    print('wrote', OUT)


if __name__ == '__main__':
    main()
