"""Pixel art for the goods of no use but their worth and the horse deed (decision comercios).

Each item is drawn as 16 rows of 16 characters; every character names a colour of the item's own
palette ('.' is clear). Run from the repository root with Pillow:

    python tools/goods-art/goods.py client-common/src/main/resources/assets/citymustgrow/textures/item
"""
import sys
from pathlib import Path

from PIL import Image

OUTLINE = (40, 28, 22, 255)

ART = {
    # A bolt of silk: the roll at the left, the cloth unrolled with a sheen.
    "silk": ({"o": OUTLINE, "a": (196, 60, 150, 255), "b": (232, 112, 196, 255), "c": (255, 186, 236, 255),
              "d": (140, 34, 104, 255)}, [
        "................",
        "................",
        "................",
        "...oooo.........",
        "..obbbbooooooo..",
        ".obccbbbaaaaaao.",
        ".obcbbbaabbbbbo.",
        ".obbbbaabccbbao.",
        ".odbbbaabbbbbao.",
        ".oddbbaabbbbaao.",
        "..odddaaaaaaado.",
        "...oooodddddddo.",
        "........ooooooo.",
        "................",
        "................",
        "................"]),
    # A sack of spices, tied at the neck, red and orange spilling at its foot.
    "spices": ({"o": OUTLINE, "s": (194, 160, 110, 255), "t": (150, 116, 74, 255), "r": (204, 64, 32, 255),
                "y": (236, 150, 40, 255), "c": (110, 70, 40, 255)}, [
        "................",
        "......oooo......",
        ".....orryro.....",
        "......occo......",
        ".....osssso.....",
        "....osssssso....",
        "...ossstsssso...",
        "...osstssssto...",
        "..osssssssssso..",
        "..ossssstsssso..",
        "..osstsssssto...",
        "..ossssssssso...",
        "...ottttttto....",
        "..oryryoyrro.o..",
        ".oyryrryyryryo..",
        "..oooooooooooo.."]),
    # A cake of indigo dye: a deep blue block with a pale bloom on its top.
    "indigo": ({"o": (16, 18, 46, 255), "a": (36, 42, 120, 255), "b": (60, 70, 170, 255), "c": (120, 140, 220, 255),
                "d": (24, 28, 84, 255)}, [
        "................",
        "................",
        "................",
        "................",
        ".....oooooooo...",
        "....ocbcbcbbo...",
        "...ocbcbbbcbo...",
        "..oooooooooobo..",
        "..obbbbbbbbobo..",
        "..obaaaaaabodo..",
        "..obaabaaaboo...",
        "..obaaaaaado....",
        "..oddddddddo....",
        "..ooooooooo.....",
        "................",
        "................"]),
    # A bottle of wine, its cork and label.
    "wine": ({"o": OUTLINE, "g": (70, 16, 34, 255), "h": (130, 30, 56, 255), "k": (170, 130, 80, 255),
              "l": (230, 214, 170, 255), "s": (200, 80, 110, 255)}, [
        "................",
        "......okko......",
        "......okko......",
        "......oggo......",
        "......oggo......",
        ".....oghggo.....",
        "....oghgggo.....",
        "....ohsgggo.....",
        "....ohllllo.....",
        "....ohlllgo.....",
        "....ohllllo.....",
        "....ohgggggo....",
        "....ohgggggo....",
        "....oggggggo....",
        ".....oooooo.....",
        "................"]),
    # A heap of salt in a wooden dish.
    "salt": ({"o": OUTLINE, "w": (246, 246, 246, 255), "g": (204, 210, 214, 255), "b": (150, 100, 60, 255),
              "d": (104, 66, 36, 255)}, [
        "................",
        "................",
        "................",
        "................",
        "......oo........",
        ".....owwo.......",
        "....owwgwo......",
        "...owwwwgwo.....",
        "..owgwwwwwwo....",
        ".owwwwgwwwgwo...",
        "obbbbbbbbbbbbo..",
        ".obbbbbbbbbbo...",
        "..oddddddddo....",
        "...oooooooo.....",
        "................",
        "................"]),
    # Furs: three rolled pelts tied with a cord.
    "furs": ({"o": OUTLINE, "a": (120, 84, 54, 255), "b": (168, 128, 86, 255), "g": (150, 150, 150, 255),
              "h": (200, 200, 196, 255), "c": (220, 60, 50, 255)}, [
        "................",
        "................",
        "................",
        "....oooo........",
        "...obbbbooooo...",
        "..obbaabhhhhgo..",
        "..obaabbhgghho..",
        "..oobbbohhhggo..",
        "..occcccccccco..",
        ".obbbbaaobbbbo..",
        ".obaabbbobbaao..",
        ".obbbbaaobaabo..",
        "..oooooooooooo..",
        "................",
        "................",
        "................"]),
    # Jewelry: a gold chain with a red stone.
    "jewelry": ({"o": (90, 60, 10, 255), "y": (236, 196, 60, 255), "w": (255, 240, 160, 255), "r": (200, 20, 40, 255),
                 "p": (255, 110, 120, 255)}, [
        "................",
        "...oo......oo...",
        "..oyyo....oyyo..",
        "..oyo......oyo..",
        "..oyo......oyo..",
        "...oyo....oyo...",
        "...oyyo..oyyo...",
        "....oyyooyyo....",
        ".....oywwyo.....",
        ".....oyrryo.....",
        "....oyrpprro....",
        "....oyrprrro....",
        ".....oyrrro.....",
        "......oyyo......",
        ".......oo.......",
        "................"]),
    # Incense: a brass censer, smoke rising.
    "incense": ({"o": OUTLINE, "y": (200, 150, 50, 255), "w": (250, 214, 110, 255), "d": (130, 90, 30, 255),
                 "s": (210, 210, 220, 200), "t": (170, 170, 186, 160)}, [
        "......s.........",
        ".......s..t.....",
        "......s..t......",
        ".......st.......",
        "......ts........",
        ".......oo.......",
        "......owwo......",
        ".....oywwyo.....",
        "....oyyyyyyo....",
        "...oydddddyo....",
        "...oyywyyyyo....",
        "...oyyyyyyyo....",
        "....oyyyyyo.....",
        ".....oddo.......",
        "....oyyyyo......",
        "....oooooo......"]),
    # Porcelain: a white vase painted blue.
    "porcelain": ({"o": (60, 70, 90, 255), "w": (244, 246, 250, 255), "g": (206, 214, 226, 255), "b": (50, 80, 180, 255),
                   "l": (110, 140, 220, 255)}, [
        "................",
        "......oooo......",
        "......owwo......",
        ".......ow.......",
        "......owwo......",
        ".....owwwgo.....",
        "....owbwbwgo....",
        "....owlbwlgo....",
        "...owwbwbwwgo...",
        "...owlwbwlwgo...",
        "...owbwlwbwgo...",
        "....owwwwwgo....",
        "....owbbbbgo....",
        ".....owwwgo.....",
        ".....oooooo.....",
        "................"]),
    # Amber: a nugget of golden resin, an old leaf caught in it.
    "amber": ({"o": (110, 50, 0, 255), "a": (214, 120, 20, 255), "b": (244, 170, 40, 255), "w": (255, 226, 140, 255),
               "d": (170, 86, 10, 255), "f": (90, 110, 30, 255)}, [
        "................",
        "................",
        "................",
        "......oooo......",
        "....oobwbboo....",
        "...obwbbbbaao...",
        "...obbbfbbaao...",
        "..obbbffbaadao..",
        "..obbbbfaaadao..",
        "..obabbaaadddo..",
        "...oaaaaaddao...",
        "...ooaaadddoo...",
        ".....oooooo.....",
        "................",
        "................",
        "................"]),
    # A horse deed: a parchment, a horseshoe drawn on it, a red seal at its foot.
    "horse_deed": ({"o": (90, 64, 36, 255), "p": (236, 220, 180, 255), "q": (206, 186, 140, 255),
                    "i": (70, 60, 60, 255), "r": (180, 30, 30, 255), "s": (230, 80, 70, 255)}, [
        "................",
        "...oooooooooo...",
        "..opppppppppqo..",
        "..opppppppppqo..",
        "..oppiippiipqo..",
        "..oppippppipqo..",
        "..oppippppipqo..",
        "..opppippipqqo..",
        "..oppppiippqqo..",
        "..opiiiiiipqqo..",
        "..opppppppppqo..",
        "..oppiiiiiippo..",
        "..opppppprrspo..",
        "..oqqqqqrssrqo..",
        "...ooooooorroo..",
        "................"]),
}


def draw(name, palette, rows):
    if len(rows) != 16 or any(len(row) != 16 for row in rows):
        raise ValueError(name + ": 16 rows of 16")
    image = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, char in enumerate(row):
            if char != ".":
                image.putpixel((x, y), palette[char])
    return image


def main(out):
    folder = Path(out)
    folder.mkdir(parents=True, exist_ok=True)
    for name, (palette, rows) in ART.items():
        draw(name, palette, rows).save(folder / (name + ".png"))
    sheet = Image.new("RGBA", (16 * len(ART), 16), (0, 0, 0, 0))
    for i, (name, (palette, rows)) in enumerate(ART.items()):
        sheet.paste(draw(name, palette, rows), (16 * i, 0))
    return sheet


if __name__ == "__main__":
    sheet = main(sys.argv[1])
    if len(sys.argv) > 2:
        sheet.resize((sheet.width * 8, sheet.height * 8), Image.NEAREST).save(sys.argv[2])
