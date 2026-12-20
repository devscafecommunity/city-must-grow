"""The people of our villages (docs/decisions/vida-social-e-gente-propria.md §4): medieval townsfolk on
the player's model (64x64, classic arms), from a few palettes and a seeded grain, so the same every
run. One outfit per office or trade, eight people in each (four men, four women). Nothing here is
copied: the look is after the "Medieval History Skins" collection, drawn anew.

The base layer carries the body and the clothes; the outer layer what stands out from them (hats,
hair, beards, belts, cuffs, boots' rims, surcoats, cloaks, plates), with shadows cast on the base
beneath (see relief).
"""
import random

from . import relief
from .sheet import Sheet, shade

VARIANTS = 8
WOMEN_FROM = 4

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
# belt; apron; head: none/hood/straw/coif/helm/cap/hat/veil (cap_color: the cap's own colour; feather: one in the
# hat); surcoat: a coloured tabard over mail; gloves: the hands' colour; lute: one slung on the back.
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
    # The mod's own trades (docs/decisions/oficios-proprios.md).
    "baker": dict(tunic=[LINEN, WHITE], sleeve=6, legs=[WOOL_BROWN], boots=LEATHER_DARK, belt=(170, 150, 110), head=["cap"],
                  cap_color=WHITE, apron=WHITE),
    "innkeeper": dict(tunic=[WOOL_RED, WOOL_BROWN], sleeve=8, legs=[WOOL_DARK], boots=LEATHER_DARK, belt=LEATHER_DARK,
                      head=["none", "cap"], apron=LINEN, purse=GOLD),
    "bard": dict(tunic=[WOOL_BLUE, (120, 60, 140)], sleeve=12, legs=[WOOL_RED, WOOL_GREEN], boots=LEATHER, belt=LEATHER,
                 head=["hat"], feather=(200, 40, 40), cloak=WOOL_RED, lute=(160, 104, 52)),
    "hunter": dict(tunic=[(96, 70, 44), WOOL_GREEN], sleeve=12, legs=[WOOL_DARK, (70, 90, 50)], boots=LEATHER_DARK, belt=LEATHER_DARK,
                   head=["hat", "hood"], vest=LEATHER, quiver=True),
    "beekeeper": dict(tunic=[LINEN, TAN], sleeve=10, legs=[WOOL_BROWN], boots=LEATHER_DARK, belt=LEATHER, head=["veil"],
                      gloves=LEATHER),
    "charcoal_burner": dict(tunic=[WOOL_DARK, WOOL_GREY], sleeve=6, legs=[WOOL_DARK], boots=BLACK, belt=LEATHER_DARK,
                            head=["cap", "none"], apron=LEATHER_DARK, dirt=True),
    # The horse dealer (docs/decisions/comercios.md): a riding coat, breeches, tall boots, gloves and a purse.
    "horse_dealer": dict(tunic=[WOOL_GREEN, (110, 80, 50)], sleeve=12, legs=[TAN, WOOL_BROWN], boots=LEATHER_DARK,
                         belt=LEATHER_DARK, head=["hat"], vest=LEATHER, gloves=LEATHER, purse=GOLD),
    # The bandits (docs/decisions/bandidos-e-desvantagem.md): worn, dark, hooded, cloaked.
    "bandit": dict(tunic=[WOOL_DARK, (78, 60, 44), (60, 64, 52)], sleeve=12, legs=[WOOL_DARK, (64, 48, 36)], boots=BLACK,
                   belt=LEATHER_DARK, head=["hood", "hood", "none"], vest=LEATHER_DARK, cloak=(48, 40, 36), dirt=True),
}


def person(outfit_name, variant):
    return person_in(OUTFITS[outfit_name], f"{outfit_name}/{variant}", variant >= WOMEN_FROM)


def person_in(outfit, seed, woman):
    """Someone wearing `outfit` (a dict like those of OUTFITS), drawn from `seed`."""
    rng = random.Random(seed)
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


def draw(outfit_name, variant, relief_too=True):
    return draw_person(person(outfit_name, variant), relief_too)


def draw_person(p, relief_too=True):
    """The skin of a person (see person_in). Outfits may also say (troops, see troops.py): soldier (no
    dress, women under arms wear hose), head_color (cap, wrap, fur, kettle, crest), emblem (the tabard's
    middle stripe), trim (the tabard's edges), chevrons (count, colour) on the left sleeve, mail_legs,
    plate_legs."""
    o = p["outfit"]
    rng = p["rng"]
    s = Sheet()
    skin, hair = p["skin"], p["hair"]
    # Women of the town wear a dress; women under arms wear hose like the men.
    dress = (p["woman"] and not o.get("mail") and not o.get("quiver") and not o.get("soldier")) or o.get("robe")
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
            color = o.get("cap_color") or shade(tunic, -30)
            if face == "top":
                return color
            if face in ("front", "back", "left", "right"):
                return color if v < 2 else None
            return None
        if kind == "hat":
            color = (90, 60, 40)
            if o.get("feather") and face == "left" and u in (2, 3) and v <= 2:
                return o["feather"]  # a feather in the hat
            if face == "top":
                return color
            if face in ("front", "back", "left", "right"):
                if v < 2:
                    return color
                if v == 2:
                    return shade(color, -25)
            return None
        if kind == "veil":
            # A straw brim, and a net hanging from it that the face shows through.
            if face == "bottom":
                return None
            if face == "top" or v < 2:
                return STRAW if (u + v) % 3 else shade(STRAW, -20)
            return (58, 56, 50) if (u + v) % 2 == 0 else None
        if kind == "coif":
            if face == "front":
                return (IRON if (u + v) % 2 else IRON_DARK) if (v < 2 or u in (0, 7) or v == 7) else None
            if face == "bottom":
                return None
            return IRON if (u + v) % 2 else IRON_DARK
        hc = o.get("head_color", (110, 72, 40))
        if kind == "leather_cap":
            if face == "top":
                return hc
            if face in ("front", "back", "left", "right"):
                return hc if v < 2 else (shade(hc, -22) if v == 2 else None)
            return None
        if kind == "wrap":
            if face == "top":
                return hc if (u + v) % 4 else shade(hc, -18)
            if face == "front":
                return (hc if v % 2 else shade(hc, -14)) if v < 2 else None
            if face == "back":
                return (hc if v % 2 else shade(hc, -14)) if v < 3 or (u in (3, 4) and v < 7) else None
            if face in ("left", "right"):
                return (hc if v % 2 else shade(hc, -14)) if v < 3 else None
            return None
        if kind == "fur":
            fur = shade(hc, 0)
            if face == "front":
                return (fur if (u + v) % 3 else shade(fur, -16)) if (v < 2 or u in (0, 7)) else None
            if face == "bottom":
                return None
            return fur if (u * 3 + v) % 4 else shade(fur, -16)
        if kind == "kettle":
            if face == "top":
                return hc
            if face in ("front", "back", "left", "right"):
                if v < 2:
                    return hc
                if v == 2:
                    return shade(hc, 18)  # the brim
            return None
        if kind == "great_helm":
            metal = o.get("helm_color", IRON)
            if face == "top":
                return o.get("crest", hc) if u in (3, 4) else metal
            if face == "front":
                if v == 3 and u not in (0, 7):
                    return BLACK  # the eye slit
                if v == 5 and u in (2, 5):
                    return BLACK  # breaths
                return metal if (u + v) % 5 else shade(metal, -16)
            if face == "bottom":
                return None
            return metal if v < 7 else shade(metal, -20)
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
            if o.get("trim") and u in (0, 7):
                return o["trim"]
            return p["surcoat"] if not (u in (3, 4) and face == "front" and 2 <= v <= 6) else o.get("emblem", WHITE)
        if o.get("apron") and face == "front" and v >= 2:
            return o["apron"]
        if o.get("lute") and face == "back" and 2 <= u <= 5 and 4 <= v <= 10:
            # The lute slung on the back: its body below, its neck up to the shoulder.
            if v >= 7:
                return BLACK if (u, v) in ((3, 8), (4, 8)) else o["lute"]
            return shade(o["lute"], -30) if u in (3, 4) else None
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
        if o.get("gloves") and v >= 9:
            return o["gloves"]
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
    chevrons, chevron_color = o.get("chevrons", (0, None))
    if chevrons:
        # The rank on the left sleeve: one stripe for each tier above the militia's.
        rows = [3 + 2 * i for i in range(chevrons) if 3 + 2 * i < 11]
        s.paint("lsleeve", lambda face, u, v, w, h: chevron_color if face in ("left", "front", "back") and v in rows else None,
                rng, grain=0)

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
        if o.get("plate_legs", o.get("plate")) and v < 9:
            return IRON if v % 3 else IRON_DARK
        if o.get("mail_legs") and v < 10:
            return IRON if (u + v) % 2 else IRON_DARK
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
    if relief_too:
        _relief(s, p, o, dress, kind, rng)
    return s.img


def _relief(s, p, o, dress, kind, rng):
    """What stands out from the clothes, on the outer layer, where the outfit left it clear."""
    covered = kind in ("straw", "cap", "hat", "leather_cap", "wrap", "kettle")
    if kind in ("none", "straw", "cap", "hat", "leather_cap", "wrap", "kettle"):
        relief.hair(s, p["hair"], rng, long=p["long_hair"], covered=covered, fringe=kind != "straw")
    if p["beard"] and kind not in ("helm", "great_helm"):
        relief.beard(s, shade(p["hair"], -4), rng)
    if not dress and not o.get("robe"):
        relief.band(s, "jacket", 7, o["belt"])
        relief.buckle(s, 7, GOLD if p["surcoat"] is not None else IRON)
    elif o.get("robe"):
        relief.band(s, "jacket", 7, o["belt"])
    if o["sleeve"] < 12 and not o.get("mail"):
        for sleeve in ("rsleeve", "lsleeve"):
            relief.band(s, sleeve, o["sleeve"] - 1, shade(p["tunic"], -14))
    if not o.get("plate_legs", o.get("plate")):
        for pants in ("rpants", "lpants"):
            relief.band(s, pants, 9, o["boots"], lift=14)
    if o.get("mail"):
        for sleeve in ("rsleeve", "lsleeve"):
            relief.band(s, sleeve, 9, LEATHER_DARK, lift=10)  # the gloves' cuffs
    if o.get("quiver") or o.get("purse") or o.get("lute"):
        relief.strap(s, LEATHER_DARK, rng)
    relief.shadows(s)


def everyone(relief_too=True):
    """Every skin: (outfit, look, image)."""
    for name in OUTFITS:
        for variant in range(VARIANTS):
            yield name, variant, draw(name, variant, relief_too)
