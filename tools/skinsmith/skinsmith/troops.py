"""The troops of the cultures (docs/decisions/arvores-de-tropas.md §6): one outfit per troop of the
mod's data pack, from its culture's colours, its line and its tier, each drawn for four people (two
men, two women). The data pack is the list: every troop file there gets its skins, nothing else.

What tells the troops apart, as they rise: the militia's padded coat in the culture's colour; from
tier 3 mail under a tabard in the culture's colours (its edges and middle stripe in the second
colour) or, for the light lines, a leather vest; plate from the iron chests on; stripes of rank on the
left sleeve, one per tier above the militia; helmets after the helmet the troop wears (cap, head wrap
or fur hood by culture, coif, kettle hat, helm, great helm with a crest); a quiver for the shooters
and a cloak for the skirmishers.
"""
import json
from pathlib import Path

from . import townsfolk as tf

LOOKS = 4
MEN = 2
DATA = Path(__file__).resolve().parents[3] / "common/src/main/resources/data/citymustgrow/citymustgrow"

COPPER = (184, 115, 66)
DIAMOND = (120, 200, 196)
FUR_WHITE = (226, 224, 214)
FUR_BROWN = (122, 92, 60)
PEASANT = [tf.WOOL_BROWN, tf.LINEN, tf.WOOL_GREY]
WRAP_CULTURES = ("desert", "savanna", "jungle", "badlands")
FUR_CULTURES = ("snowy", "taiga")


def rgb(hex_color):
    hex_color = hex_color.lstrip("#")
    return tuple(int(hex_color[i:i + 2], 16) for i in (0, 2, 4))


def load(data=DATA):
    """(cultures by name, troops as (culture, name, data)) from the data pack."""
    cultures = {f.stem: json.loads(f.read_text()) for f in sorted((data / "culture").glob("*.json"))}
    troops = [(f.parent.name, f.stem, json.loads(f.read_text())) for f in sorted((data / "troop").glob("*/*.json"))]
    return cultures, troops


def _item(troop, slot):
    held = troop.get("equipment", {}).get(slot, "")
    if isinstance(held, dict):
        # A weapon of ours ({"weapon": {"family": ...}}): the outfit only asks what kind it is.
        return held.get("weapon", {}).get("family", "")
    return held.removeprefix("minecraft:")


def outfit(culture_name, culture, troop):
    """The outfit (a townsfolk-style dict) of a troop."""
    primary, secondary = rgb(culture["primary"]), rgb(culture["secondary"])
    tier, line = troop["tier"], troop["line"]
    head, chest, legs, feet = (_item(troop, slot) for slot in ("head", "chest", "legs", "feet"))
    mail = chest.startswith(("chainmail", "iron", "diamond", "golden", "copper"))
    plate = chest.startswith(("iron", "diamond", "golden"))
    o: dict = dict(sleeve=12, soldier=True, belt=tf.LEATHER_DARK, boots=tf.IRON_DARK if feet.startswith("iron") else tf.LEATHER_DARK,
             legs=[shade(primary, -60), tf.WOOL_DARK])
    if tier == 1:
        o["tunic"] = PEASANT
    elif not mail:
        # The padded coat of the militia, the light lines' coat under a leather vest.
        o["tunic"] = [shade(primary, -18), primary]
        if tier >= 3:
            o["vest"] = tf.LEATHER
    else:
        o["tunic"] = [tf.IRON]
        o["mail"] = True
        o["surcoat"] = [primary]
        o["trim"] = secondary
        o["emblem"] = secondary
    if plate:
        o["plate"] = True
        o["plate_legs"] = legs.startswith(("iron", "diamond"))
    if legs.startswith("chainmail"):
        o["mail_legs"] = True
    if head == "leather_helmet":
        if culture_name in WRAP_CULTURES:
            o["head"], o["head_color"] = ["wrap"], secondary
        elif culture_name in FUR_CULTURES:
            o["head"], o["head_color"] = ["fur"], FUR_WHITE if culture_name == "snowy" else FUR_BROWN
        else:
            o["head"], o["head_color"] = ["leather_cap"], secondary
    elif head == "chainmail_helmet":
        o["head"] = ["coif"]
    elif head == "copper_helmet":
        o["head"], o["head_color"] = ["kettle"], COPPER
    elif head == "diamond_helmet":
        o["head"], o["helm_color"], o["crest"] = ["great_helm"], DIAMOND, secondary
    elif head in ("iron_helmet", "golden_helmet"):
        o["head"] = ["great_helm"] if tier >= 6 else ["helm"]
        o["helm_color"], o["crest"] = (tf.GOLD if head.startswith("golden") else tf.IRON), secondary
    else:
        o["head"] = ["none"]
    if line in ("archer", "crossbow"):
        o["quiver"] = True
    if line == "skirmisher":
        o["cloak"] = shade(primary, -40)
    if tier >= 5 and culture_name in FUR_CULTURES and line not in ("archer", "crossbow"):
        # A fur cloak for the elites of the cold; the shooters keep their quiver in sight.
        o["cloak"] = FUR_WHITE if culture_name == "snowy" else FUR_BROWN
    if tier >= 3:
        o["chevrons"] = (tier - 2, secondary)
    return o


def shade(color, amount):
    return tf.shade(color, amount)


def draw(culture_name, culture, name, troop, look, relief_too=True):
    o = outfit(culture_name, culture, troop)
    seed = f"troop/{culture_name}/{name}/{look}"
    return tf.draw_person(tf.person_in(o, seed, look >= MEN), relief_too)


def everyone(data=DATA, relief_too=True):
    """Every troop skin: (outfit path 'troop/<culture>/<name>', look, image)."""
    cultures, troops = load(data)
    for culture_name, name, troop in troops:
        for look in range(LOOKS):
            yield f"troop/{culture_name}/{name}", look, draw(culture_name, cultures[culture_name], name, troop, look, relief_too)
