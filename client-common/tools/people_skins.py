"""Draws the people's skins (docs/decisions/vida-social-e-gente-propria.md §4): medieval townsfolk on
the player's model (64x64, classic arms), from a few palettes and a seeded grain, so the same every
run. One outfit per office or trade, eight people in each (four men, four women). Nothing here is
copied: the look is after the "Medieval History Skins" collection, drawn anew.

Run from the repo root:

    minetest/.venv/bin/python client-common/tools/people_skins.py [--preview out.png]
"""
import argparse
import random
from pathlib import Path

from PIL import Image

OUT = Path("client-common/src/main/resources/assets/citymustgrow/textures/entity/people")
VARIANTS = 8
WOMEN_FROM = 4

# Faces of each part on the 64x64 sheet: (x, y) of the part's net; w, h, d its size.
PARTS = {
    "head": (0, 0, 8, 8, 8),
    "hat": (32, 0, 8, 8, 8),
    "body": (16, 16, 8, 12, 4),
    "jacket": (16, 32, 8, 12, 4),
    "rarm": (40, 16, 4, 12, 4),
    "rsleeve": (40, 32, 4, 12, 4),
    "larm": (32, 48, 4, 12, 4),
    "lsleeve": (48, 48, 4, 12, 4),
    "rleg": (0, 16, 4, 12, 4),
    "rpants": (0, 32, 4, 12, 4),
    "lleg": (16, 48, 4, 12, 4),
    "lpants": (0, 48, 4, 12, 4),
}

SKIN_TONES = [(236, 196, 160), (224, 178, 140), (204, 152, 112), (176, 124, 88), (140, 96, 66), (108, 72, 50)]
HAIR = [(40, 28, 20), (72, 46, 26), (112, 72, 38), (150, 104, 56), (196, 156, 92), (120, 46, 24), (150, 150, 150), (60, 60, 64)]
EYES = [(60, 40, 24), (50, 90, 140), (70, 110, 60), (40, 40, 40)]

LINEN = (214, 200, 168)
WOOL_BROWN = (120, 86, 56)
WOOL_GREEN = (82, 104, 58)
WOOL_RED = (150, 52, 44)
WOOL_BLUE = (58, 84, 132)
WOOL_GREY = (118, 118, 112)
WOOL_DARK = (66, 58, 52)
LEATHER = (110, 72, 40)
LEATHER_DARK = (74, 48, 28)
STRAW = (214, 184, 102)
IRON = (150, 154, 160)
IRON_DARK = (98, 102, 110)
WHITE = (226, 222, 210)
BLACK = (40, 36, 34)
GOLD = (210, 168, 64)
TAN = (176, 146, 102)

# What each office or trade wears. tunic: body; sleeve: arm cover (rows from shoulder); legs, boots;
# belt; apron; head: none/hood/straw/coif/helm/cap/hat/veil; surcoat: a coloured tabard over mail.
OUTFITS = {
    "townsfolk": dict(tunic=[WOOL_BROWN, WOOL_GREEN, LINEN, WOOL_BLUE], sleeve=10, legs=[WOOL_DARK, WOOL_BROWN], boots=LEATHER_DARK,
                      belt=LEATHER, head=["none", "none", "cap", "hood"]),
    "farmer": dict(tunic=[LINEN, TAN], sleeve=5, legs=[WOOL_BROWN], boots=LEATHER_DARK, belt=(150, 120, 70), head=["straw"],
                   apron=None),
    "woodcutter": dict(tunic=[WOOL_GREEN, (96, 70, 44)], sleeve=10, legs=[WOOL_DARK], boots=LEATHER_DARK, belt=LEATHER,
                       head=["hood", "none"], vest=LEATHER),
    "miner": dict(tunic=[WOOL_GREY, WOOL_DARK], sleeve=8, legs=[WOOL_DARK], boots=BLACK, belt=LEATHER_DARK, head=["cap"],
                  dirt=True),
    "builder": dict(tunic=[LINEN, TAN], sleeve=6, legs=[WOOL_BROWN], boots=LEATHER_DARK, belt=LEATHER, head=["cap", "none"],
                    apron=LEATHER),
    "guard": dict(tunic=[IRON], sleeve=12, legs=[WOOL_DARK], boots=LEATHER_DARK, belt=LEATHER_DARK, head=["coif"], mail=True,
                  surcoat=[WOOL_BLUE, WOOL_RED]),
    "heavy_guard": dict(tunic=[IRON], sleeve=12, legs=[IRON_DARK], boots=IRON_DARK, belt=LEATHER_DARK, head=["helm"], mail=True,
                        surcoat=[WOOL_RED, WOOL_BLUE], plate=True),
    "archer": dict(tunic=[WOOL_GREEN, (70, 90, 50)], sleeve=12, legs=[WOOL_BROWN], boots=LEATHER_DARK, belt=LEATHER,
                   head=["hood"], vest=LEATHER, quiver=True),
    "spotter": dict(tunic=[WOOL_GREY, WOOL_GREEN], sleeve=12, legs=[WOOL_DARK], boots=LEATHER_DARK, belt=LEATHER,
                    head=["hood"], cloak=WOOL_DARK),
    "cleric": dict(tunic=[WHITE, (110, 60, 120)], sleeve=12, legs=None, boots=LEATHER_DARK, belt=(200, 180, 120),
                   head=["none", "hood"], robe=True, stole=GOLD),
    "caravaneer": dict(tunic=[WOOL_RED, (150, 110, 60)], sleeve=12, legs=[WOOL_BROWN], boots=LEATHER, belt=LEATHER_DARK,
                       head=["hat"], cloak=(128, 96, 60), purse=GOLD),
    "settler": dict(tunic=[WOOL_BROWN, LINEN], sleeve=10, legs=[WOOL_DARK], boots=LEATHER_DARK, belt=LEATHER, head=["hood", "hat"],
                    cloak=(100, 84, 60)),
}


def shade(color, amount):
    return tuple(max(0, min(255, int(c + amount))) for c in color)


class Sheet:
    def __init__(self):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))

    def put(self, x, y, color, alpha=255):
        self.img.putpixel((x, y), (*color, alpha))

    def faces(self, part):
        """The faces of a part: name -> (x0, y0, w, h)."""
        x, y, w, h, d = PARTS[part]
        return {
            "top": (x + d, y, w, d),
            "bottom": (x + d + w, y, w, d),
            "right": (x, y + d, d, h),
            "front": (x + d, y + d, w, h),
            "left": (x + d + w, y + d, d, h),
            "back": (x + d + w + d, y + d, w, h),
        }

    def paint(self, part, fn, rng, sides=("top", "bottom", "right", "front", "left", "back")):
        """Paints a part: fn(face, u, v, w, h) -> colour or None (transparent), with grain and shading."""
        for face, (x0, y0, w, h) in self.faces(part).items():
            if face not in sides:
                continue
            for v in range(h):
                for u in range(w):
                    color = fn(face, u, v, w, h)
                    if color is None:
                        continue
                    light = {"top": 10, "front": 0, "right": -14, "left": -14, "back": -20, "bottom": -26}[face]
                    grain = rng.randint(-6, 6)
                    self.put(x0 + u, y0 + v, shade(color, light + grain))


def person(outfit_name, variant):
    rng = random.Random(f"{outfit_name}/{variant}")
    outfit = OUTFITS[outfit_name]
    woman = variant >= WOMEN_FROM
    return dict(
        outfit=outfit,
        woman=woman,
        skin=rng.choice(SKIN_TONES),
        hair=rng.choice(HAIR),
        eyes=rng.choice(EYES),
        beard=(not woman) and rng.random() < 0.6,
        long_hair=woman or rng.random() < 0.15,
        tunic=rng.choice(outfit["tunic"]),
        legs=rng.choice(outfit["legs"]) if outfit.get("legs") else None,
        head=rng.choice(outfit["head"]),
        surcoat=rng.choice(outfit["surcoat"]) if outfit.get("surcoat") else None,
        rng=rng,
    )


def draw(outfit_name, variant):
    p = person(outfit_name, variant)
    o = p["outfit"]
    rng = p["rng"]
    s = Sheet()
    skin, hair = p["skin"], p["hair"]
    # Women of the town wear a dress; women under arms wear hose like the men.
    dress = (p["woman"] and not o.get("mail") and not o.get("quiver")) or o.get("robe")
    tunic = p["tunic"]

    # Head: skin, hair round the top and the back, a face on the front.
    def head(face, u, v, w, h):
        if face == "top":
            return hair
        if face == "bottom":
            return shade(skin, -20)
        if face == "back":
            return hair if (v < 7 or p["long_hair"]) else skin
        if face in ("right", "left"):
            if v < 2 or (p["long_hair"] and v < 8) or (face == "right" and u < 2 and v < 5) or (face == "left" and u > 5 and v < 5):
                return hair
            if p["beard"] and v >= 5 and (face == "right" and u < 3 or face == "left" and u > 4):
                return shade(hair, -8)
            return skin
        # The face.
        if v < 2 or (v == 2 and u in (0, 7)):
            return hair
        if p["long_hair"] and u in (0, 7) and v < 8:
            return hair
        if v == 3 and u in (1, 2, 5, 6):
            return shade(hair, -20)  # brows
        if v == 4 and u in (1, 6):
            return WHITE
        if v == 4 and u in (2, 5):
            return p["eyes"]
        if v == 5 and u in (3, 4):
            return shade(skin, -24)  # nose shadow
        if p["beard"] and v >= 6 and not (v == 6 and u in (3, 4)):
            return shade(hair, -4)
        if p["beard"] and v == 6 and u in (3, 4):
            return (120, 60, 50)
        if v == 6 and u in (3, 4):
            return (150, 80, 70)  # mouth
        if p["woman"] and v == 5 and u in (1, 6):
            return shade(skin, 6)
        return skin

    s.paint("head", head, rng)

    # Headwear on the hat layer.
    kind = p["head"]

    def hat(face, u, v, w, h):
        if kind == "hood":
            color = o.get("cloak") or tunic
            if face == "front":
                return color if (v < 2 or u in (0, 7)) else None
            if face == "bottom":
                return None
            return color
        if kind == "straw":
            if face == "top":
                return STRAW if (u + v) % 3 else shade(STRAW, -20)
            if face in ("front", "back", "left", "right"):
                return (STRAW if (u + v) % 3 else shade(STRAW, -20)) if v < 2 else (shade(STRAW, -30) if v == 2 else None)
            return None
        if kind == "cap":
            color = shade(tunic, -30)
            if face == "top":
                return color
            if face in ("front", "back", "left", "right"):
                return color if v < 2 else None
            return None
        if kind == "hat":
            color = (90, 60, 40)
            if face == "top":
                return color
            if face in ("front", "back", "left", "right"):
                if v < 2:
                    return color
                if v == 2:
                    return shade(color, -25)
            return None
        if kind == "coif":
            if face == "front":
                return (IRON if (u + v) % 2 else IRON_DARK) if (v < 2 or u in (0, 7) or v == 7) else None
            if face == "bottom":
                return None
            return IRON if (u + v) % 2 else IRON_DARK
        if kind == "helm":
            if face == "front":
                if v < 3 or u in (0, 7):
                    return IRON
                if v == 3 and u not in (0, 7):
                    return BLACK  # the visor slit
                if u in (3, 4) and v < 6:
                    return IRON_DARK  # nasal
                return None
            if face == "bottom":
                return None
            return IRON if v < 6 else IRON_DARK
        return None

    if kind != "none":
        s.paint("hat", hat, rng)

    # Body: tunic or mail, belt, apron, surcoat, stole.
    def body(face, u, v, w, h):
        if face in ("top", "bottom"):
            return tunic
        if o.get("mail"):
            base = IRON if (u + v) % 2 else IRON_DARK
        else:
            base = tunic
        if face == "front" and o.get("vest") and u not in (3, 4):
            base = o["vest"]
        if v == 7 and not dress:
            return o["belt"]
        if dress and v == 7:
            return shade(o["belt"], 10)
        if face == "front" and v <= 1 and u in (3, 4) and not o.get("mail"):
            return shade(skin, -6)  # the collar
        if o.get("dirt") and (u * 7 + v * 3) % 11 == 0:
            return shade(base, -35)
        return base

    s.paint("body", body, rng)

    def jacket(face, u, v, w, h):
        if p["surcoat"] is not None and face in ("front", "back") and v >= 1:
            if o.get("plate") and face == "front" and v < 6:
                return IRON
            return p["surcoat"] if not (u in (3, 4) and face == "front" and 2 <= v <= 6) else WHITE
        if o.get("apron") and face == "front" and v >= 2:
            return o["apron"]
        if o.get("cloak") and face == "back":
            return o["cloak"]
        if o.get("cloak") and face in ("left", "right") and v < 10:
            return o["cloak"]
        if o.get("stole") and face == "front" and u in (2, 5):
            return o["stole"]
        if o.get("quiver") and face == "back" and u in (5, 6) and v < 9:
            return LEATHER_DARK if v > 0 else (230, 230, 230)
        if o.get("purse") and face == "front" and u == 6 and v in (8, 9):
            return o["purse"]
        return None

    s.paint("jacket", jacket, rng)

    # Arms: sleeves to their length, hands below.
    def arm(face, u, v, w, h):
        if face == "top":
            return IRON if o.get("mail") else tunic
        if face == "bottom":
            return skin
        if v < o["sleeve"]:
            if o.get("mail"):
                return IRON if (u + v) % 2 else IRON_DARK
            return tunic
        if o.get("plate") or (o.get("mail") and v >= 10):
            return LEATHER_DARK  # gloves
        return skin

    s.paint("rarm", arm, rng)
    s.paint("larm", arm, rng)

    def sleeve(face, u, v, w, h):
        if o.get("cloak") and face in ("right", "left", "back") and v < 3:
            return o["cloak"]
        if o.get("plate") and v < 4 and face != "bottom":
            return IRON
        if p["surcoat"] is not None and v < 2 and face in ("front", "back", "right", "left"):
            return p["surcoat"]
        return None

    s.paint("rsleeve", sleeve, rng)
    s.paint("lsleeve", sleeve, rng)

    # Legs: hose and boots, or a skirt/robe for women and clerics.
    legs = p["legs"] or tunic

    def leg(face, u, v, w, h):
        if face == "top":
            return tunic if dress else legs
        if face == "bottom":
            return o["boots"]
        if v >= 10:
            return o["boots"]
        if dress:
            return shade(tunic, -8) if v % 4 == 3 else tunic
        if o.get("plate") and v < 9:
            return IRON if v % 3 else IRON_DARK
        return legs

    s.paint("rleg", leg, rng)
    s.paint("lleg", leg, rng)

    def pants(face, u, v, w, h):
        if dress and v < 8 and face != "bottom" and face != "top":
            return shade(tunic, -12) if v == 7 else None
        if p["surcoat"] is not None and v < 4 and face in ("front", "back"):
            return p["surcoat"]
        if o.get("apron") and face == "front" and v < 5:
            return o["apron"]
        return None

    s.paint("rpants", pants, rng)
    s.paint("lpants", pants, rng)
    return s.img


def front(img, scale=4):
    """The person seen from the front: head, body, arms, legs, overlays on top."""
    view = Image.new("RGBA", (16, 32), (0, 0, 0, 0))

    def crop(x, y, w, h):
        return img.crop((x, y, x + w, y + h))

    view.alpha_composite(crop(8, 8, 8, 8), (4, 0))
    view.alpha_composite(crop(40, 8, 8, 8), (4, 0))
    view.alpha_composite(crop(20, 20, 8, 12), (4, 8))
    view.alpha_composite(crop(20, 36, 8, 12), (4, 8))
    view.alpha_composite(crop(44, 20, 4, 12), (0, 8))
    view.alpha_composite(crop(44, 36, 4, 12), (0, 8))
    view.alpha_composite(crop(36, 52, 4, 12), (12, 8))
    view.alpha_composite(crop(52, 52, 4, 12), (12, 8))
    view.alpha_composite(crop(4, 20, 4, 12), (4, 20))
    view.alpha_composite(crop(4, 36, 4, 12), (4, 20))
    view.alpha_composite(crop(20, 52, 4, 12), (8, 20))
    view.alpha_composite(crop(4, 52, 4, 12), (8, 20))
    return view.resize((16 * scale, 32 * scale), Image.NEAREST)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--preview")
    parser.add_argument("--out", default=str(OUT))
    args = parser.parse_args()
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    sheet = Image.new("RGBA", (VARIANTS * 72, len(OUTFITS) * 136), (60, 56, 50, 255))
    for row, name in enumerate(OUTFITS):
        for variant in range(VARIANTS):
            img = draw(name, variant)
            img.save(out / f"{name}_{variant}.png")
            sheet.alpha_composite(front(img), (variant * 72 + 4, row * 136 + 4))
    if args.preview:
        sheet.save(args.preview)
    print(f"{len(OUTFITS) * VARIANTS} skins in {out}")


if __name__ == "__main__":
    main()
