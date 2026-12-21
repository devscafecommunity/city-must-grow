"""Arms the shipped troops with the mod's own weapons (decision forja-e-armas, section 7).

Rewrites `equipment.mainhand` of every melee troop from a vanilla item id to
`{"weapon": {"family", "material", "quality"}}`, by the troop's tier and by what it held (sword, axe,
spear) and whether its other hand holds a shield. Bows, crossbows and shields stay vanilla. Running it
again changes nothing: a troop already armed is left alone.

    python -B tools/troops/arm.py [data/citymustgrow/citymustgrow/troop]
"""

import json
import pathlib
import sys

DEFAULT = pathlib.Path(__file__).resolve().parents[2] / "common/src/main/resources/data/citymustgrow/citymustgrow/troop"

# tier -> (material, quality): recruits and militia carry poor iron gone to rust, the top of a line steel.
METAL = {
    1: ("poor_iron", "rusty"),
    2: ("poor_iron", "common"),
    3: ("wrought_iron", "common"),
    4: ("wrought_iron", "balanced"),
    5: ("steel", "balanced"),
    6: ("steel", "tempered"),
}


def kind(item):
    name = item.split(":")[-1]
    for suffix in ("sword", "axe", "spear"):
        if name.endswith("_" + suffix):
            return suffix
    return None


def family(held, tier, shield):
    """The family by what the troop held, its tier and whether a shield takes the other hand."""
    if held == "sword":
        # Peasants and light troops carry the big knife; a sword is a soldier's weapon.
        return "messer" if tier <= 3 else "arming_sword"
    if held == "axe":
        return "one_handed_axe"
    if shield or tier <= 3:
        return "spear"
    # Both hands free: the pike in the middle tiers, the halberd (and pollaxe) for the elite.
    return "pike" if tier == 4 else "halberd"


def arm(troop):
    equipment = troop.get("equipment", {})
    hand = equipment.get("mainhand")
    if not isinstance(hand, str) or kind(hand) is None:
        return None
    tier = troop["tier"]
    material, quality = METAL[tier]
    weapon = {"family": family(kind(hand), tier, "offhand" in equipment), "material": material, "quality": quality}
    equipment["mainhand"] = {"weapon": weapon}
    return weapon


def main(argv):
    root = pathlib.Path(argv[1]) if len(argv) > 1 else DEFAULT
    armed = 0
    for path in sorted(root.glob("*/*.json")):
        troop = json.loads(path.read_text(encoding="utf-8"))
        if arm(troop) is not None:
            path.write_text(json.dumps(troop, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
            armed += 1
    print(f"{armed} troops armed")


if __name__ == "__main__":
    main(sys.argv)
