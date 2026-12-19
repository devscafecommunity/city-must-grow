"""Draws the parchment theme's sprites (docs/decisions/ui-kit.md): pixel art made from a few
palettes and a seeded grain, so it is the same every run. Each frame is a nine-slice sprite with
its .mcmeta. Run from the repo root:

    minetest/.venv/bin/python ui-kit/tools/kit_sprites.py
"""
import json
import random
from pathlib import Path

from PIL import Image

OUT = Path("ui-kit/src/main/resources/assets/citymustgrow/textures/gui/sprites/kit")

OUTLINE = (43, 26, 12)
WOOD = [(120, 78, 42), (106, 68, 36), (134, 88, 48), (96, 61, 32)]
WOOD_LIGHT = [(150, 102, 58), (138, 92, 52), (162, 112, 64), (128, 84, 46)]
WOOD_DARK = [(86, 54, 28), (76, 47, 24), (96, 61, 32), (70, 43, 22)]
# Bleached wood: a button that cannot be used, its muted label still read on it.
WOOD_PALE = [(196, 180, 152), (188, 172, 144), (204, 188, 160), (182, 166, 138)]
PAPER = [(236, 219, 178), (231, 213, 170), (240, 224, 186), (227, 208, 164)]
PAPER_DARK = [(219, 198, 152), (212, 190, 143), (224, 204, 160), (207, 185, 138)]
INK_EDGE = (166, 132, 84)
GOLD = (214, 168, 64)
BRASS = (190, 146, 60)


def grain(rng, palette, x, y, streak):
    """A wood tone: rows of grain along x, with knots of the darker tone."""
    base = (y * 7 + streak[y % len(streak)]) % len(palette)
    if rng.random() < 0.18:
        base = rng.randrange(len(palette))
    return palette[base]


def wood(img, box, palette, seed, outline=True, highlight=True):
    x0, y0, x1, y1 = box
    rng = random.Random(seed)
    streak = [rng.randrange(4) for _ in range(64)]
    for y in range(y0, y1):
        for x in range(x0, x1):
            img.putpixel((x, y), grain(rng, palette, x, y, streak))
    if highlight:
        for x in range(x0 + 1, x1 - 1):
            img.putpixel((x, y0 + 1), tuple(min(255, c + 22) for c in palette[0]) + (255,))
        for y in range(y0 + 1, y1 - 1):
            img.putpixel((x0 + 1, y), tuple(min(255, c + 14) for c in palette[0]) + (255,))
        for x in range(x0 + 1, x1 - 1):
            img.putpixel((x, y1 - 2), tuple(max(0, c - 22) for c in palette[0]) + (255,))
        for y in range(y0 + 1, y1 - 1):
            img.putpixel((x1 - 2, y), tuple(max(0, c - 16) for c in palette[0]) + (255,))
    if outline:
        rect(img, box, OUTLINE)


def paper(img, box, palette, seed, edge=INK_EDGE, shade_top=False):
    x0, y0, x1, y1 = box
    rng = random.Random(seed)
    for y in range(y0, y1):
        for x in range(x0, x1):
            img.putpixel((x, y), palette[0] if rng.random() < 0.55 else rng.choice(palette))
    if shade_top:
        for x in range(x0, x1):
            img.putpixel((x, y0), PAPER_DARK[3])
        for y in range(y0, y1):
            img.putpixel((x0, y), PAPER_DARK[3])
    if edge:
        rect(img, box, edge)


def rect(img, box, color):
    x0, y0, x1, y1 = box
    for x in range(x0, x1):
        img.putpixel((x, y0), color)
        img.putpixel((x, y1 - 1), color)
    for y in range(y0, y1):
        img.putpixel((x0, y), color)
        img.putpixel((x1 - 1, y), color)


def blank(w, h):
    return Image.new("RGBA", (w, h), (0, 0, 0, 0))


def save(name, img, border=None):
    OUT.mkdir(parents=True, exist_ok=True)
    img.save(OUT / f"{name}.png")
    meta = OUT / f"{name}.png.mcmeta"
    if border is None:
        meta.unlink(missing_ok=True)
        return
    meta.write_text(json.dumps({"gui": {"scaling": {"type": "nine_slice", "width": img.width,
                                                    "height": img.height, "border": border}}}, indent=2) + "\n")


def window():
    img = blank(48, 48)
    wood(img, (0, 0, 48, 48), WOOD, 1)
    # A darker line inside the frame, then the parchment.
    rect(img, (5, 5, 43, 43), WOOD_DARK[3])
    rect(img, (6, 6, 42, 42), OUTLINE)
    # The parchment starts in the border, so its shaded edge stays there: the middle is tiled, and
    # a shade in it would draw a grid over the window.
    paper(img, (7, 7, 41, 41), PAPER, 2, edge=None, shade_top=True)
    # Brass nails in the corners.
    for cx, cy in [(3, 3), (44, 3), (3, 44), (44, 44)]:
        img.putpixel((cx, cy), BRASS)
        img.putpixel((cx + 1, cy), GOLD)
        img.putpixel((cx, cy + 1), (150, 110, 40))
        img.putpixel((cx + 1, cy + 1), BRASS)
    save("window", img, 8)


def sheet():
    img = blank(24, 24)
    paper(img, (0, 0, 24, 24), PAPER, 3)
    # Its corners rounded off, a shade under its right and bottom edges.
    for c in [(0, 0), (23, 0), (0, 23), (23, 23)]:
        img.putpixel(c, (0, 0, 0, 0))
    for x in range(1, 23):
        img.putpixel((x, 22), PAPER_DARK[0])
    for y in range(1, 23):
        img.putpixel((22, y), PAPER_DARK[0])
    save("paper", img, 4)


def inset():
    img = blank(24, 24)
    paper(img, (0, 0, 24, 24), PAPER_DARK, 4, edge=INK_EDGE, shade_top=False)
    for x in range(1, 23):
        img.putpixel((x, 1), (190, 166, 118))
    for y in range(1, 23):
        img.putpixel((1, y), (198, 175, 128))
    save("inset", img, 3)


def plank():
    img = blank(48, 16)
    wood(img, (0, 0, 48, 16), WOOD_DARK, 5)
    save("plank", img, 4)


def buttons():
    for name, palette, seed, edge in [("button", WOOD, 6, OUTLINE), ("button_hover", WOOD_LIGHT, 6, GOLD),
                                      ("button_disabled", WOOD_PALE, 6, (122, 104, 84))]:
        img = blank(48, 16)
        wood(img, (0, 0, 48, 16), palette, seed)
        rect(img, (0, 0, 48, 16), edge)
        if name == "button_hover":
            rect(img, (1, 1, 47, 15), (120, 84, 30))
        save(name, img, 4)
    img = blank(48, 16)
    wood(img, (0, 0, 48, 16), WOOD_DARK, 6, highlight=False)
    # Pressed in: the shade on top and left now.
    for x in range(1, 47):
        img.putpixel((x, 1), (52, 32, 16))
    for y in range(1, 15):
        img.putpixel((1, y), (58, 36, 18))
    rect(img, (0, 0, 48, 16), OUTLINE)
    save("button_pressed", img, 4)


def gauges():
    img = blank(16, 8)
    for y in range(8):
        for x in range(16):
            img.putpixel((x, y), (92, 70, 46))
    for x in range(1, 15):
        img.putpixel((x, 1), (70, 52, 33))
    rect(img, (0, 0, 16, 8), OUTLINE)
    save("gauge", img, 2)
    for name, base in [("gauge_good", (78, 140, 62)), ("gauge_alarm", (176, 52, 36)), ("gauge_accent", (206, 154, 48))]:
        img = blank(8, 6)
        for y in range(6):
            shade = 26 if y == 0 else 10 if y == 1 else -18 if y == 5 else 0
            for x in range(8):
                img.putpixel((x, y), tuple(max(0, min(255, c + shade)) for c in base))
        save(name, img, 2)


def scrollbar():
    img = blank(6, 12)
    for y in range(12):
        for x in range(6):
            img.putpixel((x, y), (200, 178, 134))
    rect(img, (0, 0, 6, 12), INK_EDGE)
    save("track", img, 2)
    img = blank(6, 12)
    wood(img, (0, 0, 6, 12), WOOD, 7, highlight=False)
    for y in range(1, 11):
        img.putpixel((1, y), WOOD_LIGHT[2])
    rect(img, (0, 0, 6, 12), OUTLINE)
    save("thumb", img, 2)


def badge():
    img = blank(12, 12)
    paper(img, (0, 0, 12, 12), PAPER, 8, edge=(122, 88, 48))
    for c in [(0, 0), (11, 0), (0, 11), (11, 11)]:
        img.putpixel(c, (0, 0, 0, 0))
    save("badge", img, 2)


def checks():
    for name, on in [("check", False), ("check_on", True)]:
        img = blank(9, 9)
        paper(img, (0, 0, 9, 9), PAPER_DARK, 9, edge=OUTLINE)
        if on:
            for x, y in [(2, 4), (3, 5), (4, 6), (5, 5), (6, 4), (6, 3), (7, 2), (3, 4), (4, 5)]:
                img.putpixel((x, y), (46, 107, 42))
        save(name, img)


def board():
    """Where a tree of nodes is laid: a map's paper, darker, ruled faintly every eight pixels."""
    img = blank(32, 32)
    paper(img, (0, 0, 32, 32), PAPER_DARK, 10, edge=None)
    for i in range(0, 32, 8):
        for j in range(32):
            if j % 2 == 0:
                img.putpixel((i, j), (200, 176, 130))
                img.putpixel((j, i), (200, 176, 130))
    rect(img, (0, 0, 32, 32), INK_EDGE)
    # The border is one pixel: the ruled middle tiles, so the grid runs on across the board.
    save("board", img, 1)


def nodes():
    """A node of a tree: a wooden tile, gold-rimmed once it is done, bleached while it is locked."""
    for name, palette, edge, inner in [("node", WOOD_LIGHT, OUTLINE, None),
                                       ("node_done", WOOD, GOLD, (150, 110, 40)),
                                       ("node_locked", WOOD_PALE, (122, 104, 84), None)]:
        img = blank(24, 24)
        wood(img, (0, 0, 24, 24), palette, 11)
        rect(img, (0, 0, 24, 24), edge)
        if inner:
            rect(img, (1, 1, 23, 23), inner)
        # A paper face in the middle for the icon to sit on.
        face = PAPER if name != "node_locked" else PAPER_DARK
        paper(img, (3, 3, 21, 21), face, 12, edge=(122, 88, 48) if name != "node_locked" else (150, 134, 110))
        for c in [(0, 0), (23, 0), (0, 23), (23, 23)]:
            img.putpixel(c, (0, 0, 0, 0))
        save(name, img, 4)


def slot():
    """A slot of an inventory, pressed into the parchment."""
    img = blank(18, 18)
    paper(img, (0, 0, 18, 18), PAPER_DARK, 13, edge=None)
    for x in range(18):
        img.putpixel((x, 0), (150, 120, 78))
        img.putpixel((x, 17), (246, 234, 204))
    for y in range(18):
        img.putpixel((0, y), (150, 120, 78))
        img.putpixel((17, y), (246, 234, 204))
    for x in range(1, 17):
        img.putpixel((x, 1), (196, 172, 126))
    for y in range(1, 17):
        img.putpixel((1, y), (196, 172, 126))
    save("slot", img, 2)


STONE = [(58, 50, 43), (52, 45, 39), (63, 55, 47), (48, 41, 36)]


def stage():
    """Where someone stands whole in 3D (a Figure): a dark room of stone in a pressed-in wooden rim,
    so the figure stands out of the parchment as on Mount & Blade's party screen. The light on its
    floor is drawn over it by the widget (a tiled middle cannot fade)."""
    img = blank(32, 32)
    rng = random.Random(14)
    for y in range(32):
        for x in range(32):
            img.putpixel((x, y), STONE[0] if rng.random() < 0.5 else rng.choice(STONE))
    rect(img, (0, 0, 32, 32), WOOD_DARK[1])
    rect(img, (1, 1, 31, 31), OUTLINE)
    # Pressed in: the shade along the top and left inside the rim.
    for x in range(2, 30):
        img.putpixel((x, 2), (30, 24, 19))
    for y in range(2, 30):
        img.putpixel((2, y), (34, 27, 21))
    save("stage", img, 3)


if __name__ == "__main__":
    window()
    sheet()
    inset()
    plank()
    buttons()
    gauges()
    scrollbar()
    badge()
    checks()
    board()
    nodes()
    slot()
    stage()
    print("\n".join(sorted(p.name for p in OUT.iterdir())))
