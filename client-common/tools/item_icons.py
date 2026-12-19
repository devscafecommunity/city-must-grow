"""Draws the mod's item icons (16x16), so they are made, not hand-painted. Run from the repo root:

    minetest/.venv/bin/python client-common/tools/item_icons.py
"""
from pathlib import Path

from PIL import Image

OUT = Path("client-common/src/main/resources/assets/citymustgrow/textures/item")

PARCHMENT = (226, 205, 160, 255)
PARCHMENT_DARK = (186, 158, 108, 255)
EDGE = (110, 82, 48, 255)
LAND = (122, 156, 84, 255)
LAND_DARK = (92, 124, 62, 255)
WATER = (88, 132, 176, 255)
ROAD = (150, 104, 60, 255)
ROUTE = (196, 40, 36, 255)
SEAL = (170, 28, 30, 255)
SEAL_LIGHT = (220, 70, 60, 255)
GOLD = (222, 180, 70, 255)


def kingdom_map():
    """A sheet of the kingdom's map: land and a river, a road, the march in red, a wax seal."""
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for x in range(1, 15):
        for y in range(2, 14):
            px[x, y] = PARCHMENT if (x + y) % 5 else PARCHMENT_DARK
    # Rolled ends, left and right.
    for y in range(2, 14):
        px[0, y] = EDGE
        px[15, y] = EDGE
        px[1, y] = PARCHMENT_DARK
        px[14, y] = PARCHMENT_DARK
    for x in range(1, 15):
        px[x, 1] = EDGE
        px[x, 14] = EDGE
    # Land, with a darker wood.
    for x, y in [(3, 4), (4, 4), (5, 4), (3, 5), (4, 5), (5, 5), (6, 5), (4, 6), (5, 6), (9, 9), (10, 9), (11, 9),
                 (10, 10), (11, 10), (12, 10), (11, 11)]:
        px[x, y] = LAND
    for x, y in [(4, 5), (10, 10)]:
        px[x, y] = LAND_DARK
    # A river from the top right down.
    for x, y in [(11, 3), (11, 4), (10, 5), (10, 6), (9, 7), (8, 8), (8, 9), (7, 10), (7, 11), (6, 12)]:
        px[x, y] = WATER
    # A road, and the march along it in red dashes.
    for x, y in [(3, 9), (4, 9), (5, 10), (6, 10)]:
        px[x, y] = ROAD
    for x, y in [(3, 11), (5, 11), (9, 12), (11, 12)]:
        px[x, y] = ROUTE
    # A village (gold) and the seal of the kingdom.
    px[5, 8] = GOLD
    for x, y in [(12, 4), (13, 4), (12, 5), (13, 5)]:
        px[x, y] = SEAL
    px[12, 4] = SEAL_LIGHT
    return img


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    kingdom_map().save(OUT / "kingdom_map.png")
    print(OUT / "kingdom_map.png")


if __name__ == "__main__":
    main()
