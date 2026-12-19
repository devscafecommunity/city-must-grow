"""Scaffold of the troop trees (docs/decisions/arvores-de-tropas.md): writes the culture and troop JSON
files of the mod's data pack and their names into both lang files.

The JSON files are the source of truth once written: edit them by hand, or edit this table and run it
again (it overwrites the files it writes and the lang keys it owns, nothing else).

    python tools/troops/scaffold.py            # from the repository's root
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
DATA = ROOT / "common/src/main/resources/data/citymustgrow/citymustgrow"
LANG = ROOT / "client-common/src/main/resources/assets/citymustgrow/lang"
NS = "citymustgrow"

# ---------------------------------------------------------------- items
M = "minecraft:"
LEATHER, IRON, EMERALD, BOW_ITEM, STRING = M + "leather", M + "iron_ingot", M + "emerald", M + "bow", M + "string"

# Generic slots: line, tier, en, pt. Culture tables pick and rename them.
SLOTS = {
    "recruit": ("recruit", 1, "Recruit", "Recruta"),
    "militia": ("militia", 2, "Militiaman", "Miliciano"),
    "footman": ("infantry", 3, "Footman", "Infante"),
    "man_at_arms": ("infantry", 4, "Man-at-Arms", "Homem de Armas"),
    "sergeant": ("infantry", 5, "Sergeant", "Sargento"),
    "spearman": ("polearm", 3, "Spearman", "Lanceiro"),
    "pikeman": ("polearm", 4, "Pikeman", "Piqueiro"),
    "veteran_spearman": ("polearm", 5, "Veteran Spearman", "Lanceiro Veterano"),
    "hunter": ("archer", 3, "Hunter", "Caçador"),
    "archer": ("archer", 4, "Archer", "Arqueiro"),
    "longbowman": ("archer", 5, "Longbowman", "Arqueiro de Arco Longo"),
    "crossbowman": ("crossbow", 3, "Crossbowman", "Besteiro"),
    "arbalester": ("crossbow", 4, "Arbalester", "Balesteiro"),
    "heavy_crossbowman": ("crossbow", 5, "Heavy Crossbowman", "Besteiro Pesado"),
    "scout": ("skirmisher", 3, "Scout", "Batedor"),
    "outrider": ("skirmisher", 4, "Outrider", "Explorador"),
}

# Each culture: names, landscapes, colours, flavour (armour weight, infantry weapon), garrison mix,
# founding garrison, extra troops (id -> line, tier, en, pt), signature.
CULTURES = {
    "plains": dict(en="Crown of the Plains", pt="Coroa das Planícies", adj_en="Plains", adj_pt="das Planícies",
                   landscapes=["plains", "forest", "cherry", "coast"], primary="#3C5A8C", secondary="#D8B040",
                   armour="medium", weapon="sword", crossbow=True,
                   mix=dict(infantry=3, polearm=2, archer=2, crossbow=2, skirmisher=1),
                   founding=["footman", "hunter", "footman", "spearman"],
                   extra={"knight": ("infantry", 6, "Knight", "Cavaleiro")}, signature="knight",
                   aliases={"guard": "footman", "archer": "archer", "heavy_guard": "man_at_arms"}),
    "desert": dict(en="Dune Folk", pt="Gente das Dunas", adj_en="Dune", adj_pt="das Dunas",
                   landscapes=["desert"], primary="#C8A050", secondary="#8E2A1E",
                   armour="light", weapon="sword", crossbow=True,
                   mix=dict(infantry=1, polearm=3, archer=1, crossbow=2, skirmisher=2),
                   founding=["spearman", "crossbowman", "spearman", "scout"],
                   extra={"dune_blademaster": ("infantry", 6, "Dune Blademaster", "Mestre de Lâminas das Dunas"),
                          "sun_guard": ("polearm", 6, "Sun Guard", "Guarda do Sol")}, signature="sun_guard"),
    "badlands": dict(en="Canyon Lords", pt="Senhores do Desfiladeiro", adj_en="Canyon", adj_pt="do Desfiladeiro",
                     landscapes=["badlands"], primary="#B5562A", secondary="#3A2A22",
                     armour="medium", weapon="axe", crossbow=True,
                     mix=dict(infantry=2, polearm=1, archer=1, crossbow=3, skirmisher=1),
                     founding=["footman", "crossbowman", "footman", "crossbowman"],
                     extra={"mesa_lord": ("infantry", 6, "Mesa Lord", "Senhor da Mesa"),
                            "mesa_arbalest": ("crossbow", 6, "Mesa Arbalest Master", "Mestre Balesteiro da Mesa")},
                     signature="mesa_arbalest"),
    "savanna": dict(en="Savanna Clans", pt="Clãs da Savana", adj_en="Savanna", adj_pt="da Savana",
                    landscapes=["savanna"], primary="#A8803A", secondary="#4E6B2A",
                    armour="light", weapon="sword", crossbow=False, shield_spears=True,
                    mix=dict(infantry=1, polearm=4, archer=2, skirmisher=1),
                    founding=["spearman", "hunter", "spearman", "spearman"],
                    extra={"lion_guard": ("infantry", 6, "Lion Guard", "Guarda do Leão"),
                           "thorn_wall": ("polearm", 6, "Thorn Wall Spearman", "Lanceiro Muro-de-Espinhos")},
                    signature="thorn_wall"),
    "taiga": dict(en="Taiga Jarldoms", pt="Jarlados da Taiga", adj_en="Taiga", adj_pt="da Taiga",
                  landscapes=["taiga", "mountain"], primary="#2F4A32", secondary="#7A5230",
                  armour="heavy", weapon="axe", crossbow=False,
                  mix=dict(infantry=4, polearm=1, archer=2, skirmisher=1),
                  founding=["footman", "hunter", "footman", "footman"],
                  extra={"huscarl": ("infantry", 6, "Huscarl", "Huscarle"),
                         "master_huntsman": ("archer", 6, "Master Huntsman", "Mestre Monteiro")}, signature="huscarl"),
    "snowy": dict(en="Snowfolk", pt="Gente das Neves", adj_en="Snow", adj_pt="das Neves",
                  landscapes=["snowy"], primary="#DCE4EC", secondary="#3E6A9A",
                  armour="medium", weapon="sword", crossbow=False, hardy_archers=True,
                  mix=dict(infantry=2, polearm=1, archer=4, skirmisher=1),
                  founding=["hunter", "footman", "hunter", "footman"],
                  extra={"frost_warden": ("infantry", 6, "Frost Warden", "Guardião da Geada"),
                         "frostbow": ("archer", 6, "Frostbow Master", "Mestre do Arco Gélido")}, signature="frostbow"),
    "swamp": dict(en="Marsh Folk", pt="Gente do Pântano", adj_en="Marsh", adj_pt="do Pântano",
                  landscapes=["swamp"], primary="#4A5A3A", secondary="#6A3E6E",
                  armour="light", weapon="axe", crossbow=False,
                  mix=dict(infantry=2, polearm=1, archer=2, skirmisher=3),
                  founding=["footman", "hunter", "scout", "footman"],
                  extra={"bog_champion": ("infantry", 6, "Bog Champion", "Campeão do Lodo"),
                         "bog_stalker": ("skirmisher", 5, "Bog Stalker", "Espreitador do Lodo")}, signature="bog_stalker"),
    "jungle": dict(en="Jungle Tribes", pt="Tribos da Selva", adj_en="Jungle", adj_pt="da Selva",
                   landscapes=["jungle"], primary="#2E7A4A", secondary="#D0A030",
                   armour="light", weapon="sword", crossbow=False,
                   mix=dict(infantry=2, polearm=1, archer=2, skirmisher=3),
                   founding=["scout", "hunter", "footman", "hunter"],
                   extra={"jaguar_warrior": ("infantry", 6, "Jaguar Warrior", "Guerreiro Jaguar"),
                          "vine_runner": ("skirmisher", 5, "Vine Runner", "Corredor das Lianas"),
                          "canopy_shadow": ("skirmisher", 6, "Canopy Shadow", "Sombra da Copa")},
                   signature="canopy_shadow"),
}

XP = {1: 40, 2: 80, 3: 150, 4: 250, 5: 400, 6: 0}
HEALTH = {1: 20, 2: 22, 3: 28, 4: 30, 5: 34, 6: 40}
DAMAGE = {1: 1, 2: 1.5, 3: 2, 4: 2.5, 5: 3, 6: 4}
SCALE = {1: 1.0, 2: 1.0, 3: 1.03, 4: 1.05, 5: 1.08, 6: 1.12}


def cost(line, tier):
    if tier == 2:
        return [(LEATHER, 2)]
    if line == "archer":
        return {3: [(BOW_ITEM, 1), (LEATHER, 2)], 4: [(BOW_ITEM, 1), (IRON, 1), (LEATHER, 2)],
                5: [(BOW_ITEM, 1), (IRON, 3), (EMERALD, 2)], 6: [(BOW_ITEM, 1), (IRON, 4), (EMERALD, 5)]}[tier]
    if line == "crossbow":
        return {3: [(IRON, 3), (STRING, 2)], 4: [(IRON, 5), (STRING, 2)], 5: [(IRON, 7), (EMERALD, 2)],
                6: [(IRON, 9), (EMERALD, 5)]}[tier]
    return {3: [(IRON, 2), (LEATHER, 1)], 4: [(IRON, 4), (LEATHER, 2)], 5: [(IRON, 6), (EMERALD, 2)],
            6: [(IRON, 8), (EMERALD, 5)]}[tier]


def armour(weight, line, tier):
    """head, chest, legs, feet by armour weight, line and tier."""
    light = weight == "light" or line in ("archer", "skirmisher")
    heavy = weight == "heavy" and line == "infantry"
    if tier == 1:
        return ["leather_helmet", None, None, None]
    if tier == 2:
        return ["leather_helmet", "leather_chestplate", None, None]
    if light:
        return {3: ["leather_helmet", "leather_chestplate", None, "leather_boots"],
                4: ["chainmail_helmet", "leather_chestplate", "leather_leggings", "leather_boots"],
                5: ["chainmail_helmet", "chainmail_chestplate", "leather_leggings", "leather_boots"],
                6: ["iron_helmet", "chainmail_chestplate", "chainmail_leggings", "leather_boots"]}[tier]
    if heavy:
        return {3: ["iron_helmet", "chainmail_chestplate", "leather_leggings", "leather_boots"],
                4: ["iron_helmet", "iron_chestplate", "chainmail_leggings", "iron_boots"],
                5: ["iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots"],
                6: ["diamond_helmet", "iron_chestplate", "iron_leggings", "iron_boots"]}[tier]
    return {3: ["chainmail_helmet" if line != "crossbow" else "copper_helmet", "chainmail_chestplate", None, "leather_boots"],
            4: ["iron_helmet", "chainmail_chestplate", "chainmail_leggings", "leather_boots"],
            5: ["iron_helmet", "iron_chestplate", "chainmail_leggings", "iron_boots"],
            6: ["iron_helmet", "iron_chestplate", "iron_leggings", "iron_boots"]}[tier]


METAL = {1: "wooden", 2: "stone", 3: "copper", 4: "iron", 5: "iron", 6: "diamond"}


def weapons(culture, line, tier):
    """mainhand, offhand."""
    c = CULTURES[culture]
    metal = METAL[tier]
    if line == "archer":
        return "bow", None
    if line == "crossbow":
        return "crossbow", None  # a shield would be raised instead of the crossbow (Actor.guardWithShield)
    if line in ("recruit", "militia"):
        spear = c["mix"].get("polearm", 1) >= 3
        return (f"{metal}_spear" if spear else f"{metal}_sword"), None
    if line == "polearm":
        return f"{metal}_spear", "shield" if c.get("shield_spears") else None
    if line == "skirmisher":
        return f"{'stone' if tier == 3 else 'iron' if tier < 6 else 'diamond'}_{'axe' if c['weapon'] == 'axe' else 'sword'}", None
    # infantry
    if tier == 3 and culture == "plains":
        metal = "iron"  # the old guard's sword: the footman is who the guard was
    return f"{metal}_{c['weapon']}", "shield"


def troops_of(name):
    c = CULTURES[name]
    slots = {k: v for k, v in SLOTS.items() if c["crossbow"] or v[0] != "crossbow"}
    slots.update(c["extra"])
    # lines: ordered by tier
    by_line = {}
    for tid, (line, tier, _, _) in slots.items():
        by_line.setdefault(line, []).append((tier, tid))
    for line in by_line:
        by_line[line].sort()
    ups = {}
    for line, chain in by_line.items():
        for (t, tid), (t2, nxt) in zip(chain, chain[1:]):
            ups[tid] = [nxt]
    ups["recruit"] = ["militia"]
    ups["militia"] = [chain[0][1] for line, chain in by_line.items()
                      if line not in ("recruit", "militia")]
    order = ["infantry", "polearm", "archer", "crossbow", "skirmisher"]
    ups["militia"].sort(key=lambda tid: order.index(slots[tid][0]))
    return slots, ups


def troop_json(culture, tid, slot, upgrades):
    c = CULTURES[culture]
    line, tier, _, _ = slot
    head, chest, legs, feet = armour(c["armour"], line, tier)
    main, off = weapons(culture, line, tier)
    equipment = {"mainhand": M + main}
    if off:
        equipment["offhand"] = M + off
    if culture == "plains" and tid == "footman":
        head = "iron_helmet"  # the old guard's helmet: the footman is who the guard was
    for slot_name, item in (("head", head), ("chest", chest), ("legs", legs), ("feet", feet)):
        if item:
            equipment[slot_name] = M + item
    health = HEALTH[tier] + (4 if c.get("hardy_archers") and line == "archer" else 0) + (4 if c["armour"] == "heavy" and line == "infantry" else 0)
    data = {
        "name": f"{NS}.troop.{culture}.{tid}",
        "tier": tier,
        "line": line,
        "role": "ranged" if line in ("archer", "crossbow") else "melee",
        "upgrades_to": [f"{NS}:troop/{culture}/{u}" for u in upgrades.get(tid, [])],
        "xp": XP[tier] if upgrades.get(tid) else 0,
        "cost": [{"item": item, "amount": amount} for item, amount in cost(line, tier)] if tier > 1 else [],
        "clothes_color": c["primary"],
        "insignia": c["secondary"],
        "equipment": equipment,
        "scale": SCALE[tier],
        "max_health": health,
        "attack_damage": DAMAGE[tier] if line not in ("archer", "crossbow") else 1,
        "combatant": True,
    }
    if line == "skirmisher":
        data["movement_speed"] = 0.33 if tier < 5 else 0.35
    return data


def main():
    lang = {"en_us": {}, "pt_pt": {}}
    total = 0
    for name, c in CULTURES.items():
        slots, ups = troops_of(name)
        out = DATA / "troop" / name
        out.mkdir(parents=True, exist_ok=True)
        for old in out.glob("*.json"):
            old.unlink()
        for tid, slot in slots.items():
            (out / f"{tid}.json").write_text(json.dumps(troop_json(name, tid, slot, ups), indent=2, ensure_ascii=False) + "\n")
            _, _, en, pt = slot
            generic = tid in SLOTS
            lang["en_us"][f"{NS}.troop.{name}.{tid}"] = f"{c['adj_en']} {en}" if generic else en
            lang["pt_pt"][f"{NS}.troop.{name}.{tid}"] = f"{pt} {c['adj_pt']}" if generic else pt
            total += 1
        culture = {
            "name": f"{NS}.culture.{name}",
            "landscapes": c["landscapes"],
            "recruit": f"{NS}:troop/{name}/recruit",
            "founding": [f"{NS}:troop/{name}/{t}" for t in c["founding"]],
            "signature": f"{NS}:troop/{name}/{c['signature']}",
            "mix": c["mix"],
            "primary": c["primary"],
            "secondary": c["secondary"],
        }
        if c.get("aliases"):
            culture["aliases"] = {f"{NS}:{old}": f"{NS}:troop/{name}/{new}" for old, new in c["aliases"].items()}
        (DATA / "culture").mkdir(exist_ok=True)
        (DATA / "culture" / f"{name}.json").write_text(json.dumps(culture, indent=2, ensure_ascii=False) + "\n")
        lang["en_us"][f"{NS}.culture.{name}"] = c["en"]
        lang["pt_pt"][f"{NS}.culture.{name}"] = c["pt"]
    for code, entries in lang.items():
        path = LANG / f"{code}.json"
        current = json.loads(path.read_text())
        current = {k: v for k, v in current.items() if not k.startswith(f"{NS}.troop.") and not k.startswith(f"{NS}.culture.")}
        current.update(entries)
        text = "{\n" + ",\n".join(f"  {json.dumps(k, ensure_ascii=False)}: {json.dumps(v, ensure_ascii=False)}"
                                   for k, v in current.items()) + "\n}\n"
        json.loads(text)
        path.write_text(text)
    print(f"{total} troops in {len(CULTURES)} cultures")


if __name__ == "__main__":
    main()
