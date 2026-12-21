"""Catalogue of armour sets the data pack ships: cloth/trim colours and which pieces make up the
set. itemsmith does not read the mod's data pack (unlike skinsmith's troops.py, which reads the
troop tree) because there is only the one demo set so far; this is where a second set would add its
row instead of a reader, per docs/decisions/itens-do-mod.md's "por fazer" list.
"""

SETS = {
    "pilgrim": {
        "cloth": (176, 164, 128, 255),   # undyed travelling wool
        "trim": (120, 72, 48, 255),      # leather trim
        "pieces": ["pilgrim_hood", "pilgrim_cloak", "pilgrim_leggings", "pilgrim_boots"],
    },
}


def colors(set_id):
    s = SETS[set_id]
    return s["cloth"], s["trim"]


def pieces(set_id):
    return SETS[set_id]["pieces"]
