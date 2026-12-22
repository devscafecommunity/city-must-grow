"""Man at Forge: the forge's manual (decision livros-guia). Run from the repo root:

    python -B tools/guides/man_at_forge.py

Writes the book file and its words in both languages. Every number is a fact read from the data
pack here, or named after the Java constant it mirrors (`GuideBookTruthTest` holds them all).
"""
from guidesmith import DATA, Book, data

B = Book("man_at_forge", ("Man at Forge", "O Homem à Forja"),
         ("From ore to a weapon in the hand: the smith's whole craft", "Do minério à arma na mão: todo o ofício do ferreiro"),
         "#7A2E1E")
F = B.fact

# ---- the facts -----------------------------------------------------------------------------------
rules = data("citymustgrow/forging/rules.json")
F("forging.grams_per_unit", rules["grams_per_unit"])
F("forging.grams_per_blow", rules["grams_per_blow"])
F("forging.min_blows", rules["min_blows"])
F("forging.max_blows", rules["max_blows"])
F("grind.from", rules["grind_sweet_from"])
F("grind.to", rules["grind_sweet_to"])
F("grind.over", rules["grind_sweet_to"] + 1)
F("montante.blows", rules["parts"]["blade_montante"]["blows"])
F("montante.metal", rules["parts"]["blade_montante"]["metal"])
F("pike.blows", rules["parts"]["pike_square"]["blows"])
F("pike.metal", rules["parts"]["pike_square"]["metal"])
# core.weapon.Heat
F("heat.max", 1200)
F("heat.warm", 300)
F("heat.red", 650)
F("heat.white", 1000)
F("heat.gain_per_second", 100)
F("heat.loss_per_second", 20)
F("heat.seconds_to_red", 7)
F("heat.seconds_to_white", 10)
F("heat.seconds_to_max", 12)
F("heat.red_window", 17)
F("heat.work_window", 27)
# common.forge.Stations, ForgeContent, MetalItem
F("bloomery.charge", 4)
F("bloomery.seconds", 60)
F("bloomery.bellows_work", 3)
F("bloomery.fastest_seconds", 20)
F("bloomery.pump_seconds", 2)
F("bloomery.draft_seconds", 6)
F("bloomery.steel_share", 60)
F("bloomery.wrought_share", 20)
F("bloomery.blooms_from_full", 6)
F("bloomery.bloom_heat", 900)
F("bloomery.bloom_window", 12)
F("forge.fuel_seconds", 80)
F("forge.max_fuel", 4)
F("anvil.shatter", 6)
F("anvil.crack", 4)
F("tools.uses", 384)
F("burn.every_seconds", 2)
F("burn.points", 1)
F("hand.points", 2)
# core.weapon.Forging
F("quality.head_weight", 3)
F("quality.cracked_below", 38)
F("quality.balanced_from", 66)
F("quality.tempered_from", 78)
F("quality.masterwork_from", 90)
F("share.edged.hammer", 50)
F("share.edged.quench", 30)
F("share.edged.edge", 20)
F("share.plain.hammer", 60)
F("share.plain.quench", 40)
F("quench.right", 100)
F("quench.none", 50)
F("quench.too_cold", 35)
F("quench.too_hot", 10)
F("edge.keen", 100)
F("edge.unground", 40)
F("edge.thin", 30)
# core.weapon.HitRules
F("hit.pierce", 35)
F("hit.blunt", 50)
F("hit.blunt_damage", 85)
F("hit.blunt_knockback", "0.6")
F("hit.axe_shield", 2)
F("hit.axe_disable", 5)
# common.smith.SmithWares
for level, price in enumerate((4, 7, 12, 20, 32), start=1):
    F(f"smith.{level}.price", price)
for level, price in enumerate((2, 3, 2, 3, 12), start=1):
    F(f"smith.{level}.part_price", price)
F("smith.guide_price", 1)
# data/citymustgrow/citymustgrow/apprenticeship/smith.json, core.apprentice
F("apprentice.chapters", 10)
F("apprentice.apprentice_chapters", 7)
F("apprentice.pumps", 8)
F("apprentice.cold_blows", 2)
F("apprentice.order_spears", 2)
F("apprentice.order_days", 6)
F("apprentice.abandon_days", 3)
# core.apprentice.SmithsCraft
F("apprentice.journeyman_price", 90)
F("apprentice.master_price", 75)
F("apprentice.pole_worth", 2)
F("apprentice.whole_worth", 3)

FAMILIES = ["arming_sword", "bastard_sword", "two_handed_sword", "messer", "dagger", "one_handed_axe", "two_handed_axe",
            "mace", "war_hammer", "spear", "pike", "halberd"]
family = {name: data(f"citymustgrow/weapon_family/{name}.json") for name in FAMILIES}
for name, read in family.items():
    F(f"family.{name}.damage", read["damage"])
    F(f"family.{name}.speed", read["speed"])
    F(f"family.{name}.min", read["min_mass"] / 1000)
    F(f"family.{name}.max", read["max_mass"] / 1000)
    F(f"family.{name}.uses", read["durability"])
MATERIALS = ["poor_iron", "bronze", "wrought_iron", "steel", "pattern_welded_steel", "tempered_steel"]
for name in MATERIALS:
    read = data(f"citymustgrow/weapon_material/{name}.json")
    score = max(0.0, min(1.0, (read["hardness"] - 0.85) / 0.25))
    F(f"material.{name}.hardness", read["hardness"])
    F(f"material.{name}.uses", read["durability"])
    F(f"material.{name}.score", round(score * 100))
    F(f"material.{name}.best", round((2 / 3 + score / 3) * 100))
QUALITIES = ["cracked", "rusty", "common", "balanced", "tempered", "masterwork"]
for name in QUALITIES:
    read = data(f"citymustgrow/weapon_quality/{name}.json")
    for what in ("damage", "speed", "durability"):
        F(f"quality.{name}.{what}", read[what])
for slot in ("head", "guard", "grip", "pommel"):
    F(f"count.{slot}", len(list((DATA / "citymustgrow/weapon_part" / slot).glob("*.json"))))
F("count.families", len(FAMILIES))


def fam(name):
    return f"citymustgrow.weapon.family.{name}"


def mat(name):
    return f"citymustgrow.weapon.material.{name}"


def qual(name):
    return f"citymustgrow.weapon.quality.{name}"


def part(name, frame="sword", tint="#C2C3C7"):
    return {"id": "citymustgrow:weapon_part", "model": [f"{frame}/{name}"], "tint": tint}


HAMMER = "citymustgrow:smiths_hammer"
TONGS = "citymustgrow:smiths_tongs"
BLOOM = {"id": "citymustgrow:iron_bloom", "tint": "#C2C3C7"}
BAR = {"id": "citymustgrow:workpiece", "tint": "#C2C3C7"}
BLADE = part("blade_type_xii")
STATIONS = ["citymustgrow:bloomery", "citymustgrow:forge", "citymustgrow:smiths_anvil", "citymustgrow:quench_tub",
            "citymustgrow:grinding_wheel", "citymustgrow:armourers_bench"]

# ---- 1. the road ---------------------------------------------------------------------------------
B.chapter("road", ("The Road of the Iron", "O Caminho do Ferro"))
B.page("welcome")
B.p(("Sit by the fire, friend. A weapon here is not bought whole from a table of planks: it is *made*, piece by piece, by fire, "
     "hammer and water, and how well you work is how good it comes out. This book walks the whole road with you and hides nothing.",
     "Senta-te ao lume, amigo. Aqui uma arma não sai inteira de uma mesa de tábuas: *faz-se*, peça a peça, com fogo, martelo e "
     "água, e sai tão boa quanto o teu trabalho. Este livro faz o caminho todo contigo e não esconde nada."))
B.items(STATIONS, ("The six stations, in the order the iron meets them", "As seis estações, pela ordem em que o ferro as encontra"))
B.steps([
    ("minecraft:raw_iron", ("[Smelt](smelting) ore in the bloomery into blooms.", "[Funde](smelting) o minério no forno de fundição e tira lupas.")),
    (BLOOM, ("[Heat](heating) the metal in the forge until it glows red.", "[Aquece](heating) o metal na forja até ficar ao rubro.")),
    (HAMMER, ("[Hammer](anvil) it on the anvil into a part.", "[Martela-o](anvil) na bigorna até ser uma peça.")),
    ("minecraft:water_bucket", ("[Quench](quenching) the part while it is red.", "[Tempera](quenching) a peça enquanto está ao rubro.")),
    (BLADE, ("[Grind](grinding) an edge on it, cold.", "[Afia-lhe](grinding) o gume, já fria.")),
    ("citymustgrow:armourers_bench", ("[Assemble](bench) the parts at the bench.", "[Monta](bench) as peças na bancada.")),
])
B.page("use")
B.h(("How to read this book", "Como ler este livro"))
B.p(("Underlined words lead to another page; the curved arrow at the foot brings you back. The wheel, the arrow keys and the page "
     "keys turn the pages. The book opens where you last closed it.",
     "As palavras sublinhadas levam a outra página; a seta curva ao fundo traz-te de volta. A roda do rato, as setas e as teclas "
     "de página viram as folhas. O livro abre onde o fechaste da última vez."))
B.p(("Every station is worked with the *right mouse button* and whatever is in your *main hand*. What the station answers is "
     "written above your hotbar: read it, it tells you what went wrong.",
     "Todas as estações se trabalham com o *botão direito do rato* e com o que tiveres na *mão principal*. O que a estação "
     "responde aparece escrito por cima da tua barra de itens: lê, que diz o que correu mal."))
B.tip(("In a hurry? The [quick reference](help/quick) has the whole craft on one page, and [troubles](help/troubles) the usual mishaps.",
       "Com pressa? A [consulta rápida](help/quick) tem o ofício todo numa página, e os [percalços](help/troubles) os azares do costume."))

# ---- 2. what a weapon is ---------------------------------------------------------------------------
B.chapter("weapon", ("What a Weapon Is", "O Que É uma Arma"))
B.page("parts")
B.p(("A weapon is its *parts*, the *metal* of its head and the *make* (how well it was wrought). Change one and it is another "
     "weapon: there are {count.families} families and many hundreds of ways to put them together.",
     "Uma arma são as suas *peças*, o *metal* da cabeça e a *feitura* (quão bem foi trabalhada). Muda uma e é outra arma: há "
     "{count.families} famílias e muitas centenas de maneiras de as montar."))
B.table([2, 5, 2], [("Part", "Peça"), ("What it is", "O que é"), ("Kinds", "Tipos")], [
    [("Head", "Cabeça"), ("The blade, axe head, mace head or spearhead. Always forged. Gives the metal and the kind of hurt.",
                          "A lâmina, a cabeça de machado ou de maça, a ponta de lança. Sempre forjada. Dá o metal e o tipo de ferida."), "{count.head}"],
    [("Guard", "Guarda"), ("The cross between blade and hand. Forged. Swords, messers and daggers only.",
                           "A cruz entre a lâmina e a mão. Forjada. Só espadas, facalhões e adagas."), "{count.guard}"],
    [("Grip", "Punho"), ("The grip, haft or shaft: wood, cord and leather, made by a plain recipe.",
                         "O punho, o cabo ou a haste: madeira, cordel e couro, feito por receita simples."), "{count.grip}"],
    [("Pommel", "Pomo"), ("The weight at the end that brings the balance back to the hand. Forged.",
                          "O peso na ponta que traz o equilíbrio de volta à mão. Forjado."), "{count.pommel}"],
])
B.items([BLADE, part("guard_straight_cross"), part("grip_leather", tint="#FFFFFF"), part("pommel_wheel")],
        ("Blade, guard, grip and pommel of an arming sword", "Lâmina, guarda, punho e pomo de uma espada de uma mão"))
B.page("mass")
B.h(("Mass and balance", "Massa e equilíbrio"))
B.p(("Each part has a mass and a length. The weapon's mass is the sum of its parts, the metal ones weighed by the weapon's metal. Every family "
     "has a lightest and a heaviest it may be (see [the families](families)): outside them the bench refuses the weapon.",
     "Cada peça tem massa e comprimento. A massa da arma é a soma das peças, as de metal pesadas pelo metal da arma. Cada família tem "
     "um mínimo e um máximo (vê [as famílias](families)): fora deles a bancada recusa a arma."))
B.p(("The *point of balance* comes from where the masses sit. The further it lies from your hand, the slower the weapon; a cut or "
     "a blow gets part of that back as harder hits, a thrust gets nothing. A heavier pommel pulls the balance home: that is all a "
     "pommel is for.",
     "O *ponto de equilíbrio* vem de onde estão as massas. Quanto mais longe da mão, mais lenta a arma; um corte ou uma pancada "
     "recebe parte disso de volta em força, uma estocada não recebe nada. Um pomo mais pesado puxa o equilíbrio para casa: é só "
     "para isso que serve."))
B.note(("No two are alike: the head of each weapon made comes out a little longer or shorter, heavier or lighter than its pattern.",
        "Não há duas iguais: a cabeça de cada arma sai um pouco mais comprida ou curta, mais pesada ou leve do que o molde."))
B.page("refused")
B.h(("Why a combination is refused", "Porque se recusa uma combinação"))
B.p(("The bench only makes weapons that could have been. When it refuses, it says why:",
     "A bancada só faz armas que podiam ter existido. Quando recusa, diz porquê:"))
B.table([2, 3], [("It says", "Diz"), ("It means", "Quer dizer")], [
    ["citymustgrow.forge.refusal.missing_part", ("A slot the family needs is empty.", "Falta encher um lugar que a família pede.")],
    ["citymustgrow.forge.refusal.slot_not_in_family", ("That family has no such slot: an axe takes no guard or pommel.",
                                                       "A família não tem esse lugar: um machado não leva guarda nem pomo.")],
    ["citymustgrow.forge.refusal.part_not_for_family", ("The part belongs to another family: a dagger's grip on a long sword.",
                                                        "A peça é de outra família: punho de adaga numa espada comprida.")],
    ["citymustgrow.forge.refusal.missing_tag", ("The head asks for a kind of shaft it did not get: a heavy head wants a two-hand shaft.",
                                                "A cabeça pede uma haste que não recebeu: cabeça pesada quer haste de duas mãos.")],
    ["citymustgrow.forge.refusal.too_light", ("Under the family's least mass. Heavier pommel, guard or grip.",
                                              "Abaixo do mínimo da família. Pomo, guarda ou punho mais pesados.")],
    ["citymustgrow.forge.refusal.too_heavy", ("Over the family's most. Lighter fittings, or another family.",
                                              "Acima do máximo da família. Peças mais leves, ou outra família.")],
])

# ---- 3. the three hurts --------------------------------------------------------------------------
B.chapter("hurt", ("The Three Kinds of Hurt", "Os Três Tipos de Ferida"))
B.page("kinds")
B.p(("The head decides how a weapon hurts. Against bare skin all three do their full damage; armour is where they part ways.",
     "A cabeça decide como a arma fere. Em pele nua os três fazem o dano inteiro; é na armadura que se separam."))
B.table([2, 3, 4], [("Kind", "Tipo"), ("Armour ignored", "Armadura ignorada"), ("And besides", "E além disso")], [
    ["citymustgrow.weapon.damage.cut", ("none", "nenhuma"), ("Swords, messers, axes. The most damage on the unarmoured.",
                                                              "Espadas, facalhões, machados. O maior dano em quem não tem armadura.")],
    ["citymustgrow.weapon.damage.pierce", "{hit.pierce}%", ("Spears, pikes, thrusting blades, beaks. Reach.",
                                                            "Lanças, piques, lâminas de estoque, bicos. Alcance.")],
    ["citymustgrow.weapon.damage.blunt", "{hit.blunt}%", ("Maces and hammers. Only {hit.blunt_damage}% of the family's damage, but "
                                                          "{hit.blunt_knockback} more knockback.",
                                                          "Maças e martelos. Só {hit.blunt_damage}% do dano da família, mas mais "
                                                          "{hit.blunt_knockback} de recuo.")],
])
B.p(("So: cut down the peasant, thrust at the mail, and break the plate with a mace. Against a foe in full iron a mace forgets "
     "half of what he wears.",
     "Portanto: corta o camponês, estoca a malha, e parte a placa com uma maça. Contra um inimigo todo de ferro, a maça esquece "
     "metade do que ele veste."))
B.tip(("An *axe* wears a raised shield {hit.axe_shield} times as fast and knocks it down for {hit.axe_disable} seconds.",
       "Um *machado* gasta um escudo levantado {hit.axe_shield} vezes mais depressa e derruba-o durante {hit.axe_disable} segundos."))

# ---- 4. tools and stations -----------------------------------------------------------------------
B.chapter("stations", ("Tools and Stations", "Ferramentas e Estações"))
B.page("tools")
B.p(("Two tools first, then the six stations, each with what it takes to make. Both tools last {tools.uses} uses.",
     "Primeiro duas ferramentas, depois as seis estações, cada uma com o que leva a fazer. As duas ferramentas duram {tools.uses} usos."))
B.h(("Smith's hammer", "Martelo de ferreiro"))
B.p(("Strikes the metal on the anvil: one use a blow.", "Bate o metal na bigorna: um uso por golpe."))
B.recipe("smiths_hammer")
B.page("tongs")
B.h(("Smith's tongs", "Tenaz de ferreiro"))
B.p(("Carried *anywhere on you*, they keep hot metal from burning you (one use for each hot piece taken). In the hand, they turn "
     "the anvil's pattern.",
     "Trazida *em qualquer sítio contigo*, não deixa o metal quente queimar-te (um uso por peça quente tirada). Na mão, roda o "
     "molde da bigorna."))
B.recipe("smiths_tongs")
for station, en, pt, what_en, what_pt in (
        ("bloomery", "Bloomery", "Forno de fundição", "Turns iron ore and charcoal into blooms. See [smelting](smelting).",
         "Faz lupas de minério de ferro e carvão. Vê [a fundição](smelting)."),
        ("forge", "Forge", "Forja", "Heats metal until it can be worked. See [heating](heating).",
         "Aquece o metal até se poder trabalhar. Vê [o calor](heating)."),
        ("smiths_anvil", "Smith's anvil", "Bigorna do armeiro", "Where hot metal is hammered into a part. See [the anvil](anvil).",
         "Onde o metal quente é martelado até ser peça. Vê [a bigorna](anvil)."),
        ("quench_tub", "Quench tub", "Tina de têmpera", "Hardens a forged part in water. See [quenching](quenching).",
         "Endurece na água a peça forjada. Vê [a têmpera](quenching)."),
        ("grinding_wheel", "Grinding wheel", "Mó de afiar", "Puts the edge on blades and points. See [grinding](grinding).",
         "Dá gume a lâminas e pontas. Vê [a mó](grinding)."),
        ("armourers_bench", "Armourer's bench", "Bancada do armeiro", "Joins the parts into a weapon. See [the bench](bench).",
         "Junta as peças numa arma. Vê [a bancada](bench).")):
    if station in ("bloomery", "smiths_anvil", "grinding_wheel"):
        B.page(station)
    B.h((en, pt))
    B.p((what_en, what_pt))
    B.recipe(station)
B.note(("Where a recipe shows oak, any log or any planks will do.", "Onde a receita mostra carvalho, serve qualquer tronco ou quaisquer tábuas."))

# ---- 5. smelting -----------------------------------------------------------------------------------
B.chapter("smelting", ("Smelting: the Bloomery", "A Fundição: o Forno"))
B.page("steps")
B.p(("The bloomery makes the iron you will work, and *how you blow on it* decides what iron that is.",
     "O forno de fundição dá o ferro que vais trabalhar, e *a maneira como lhe sopras* decide que ferro é."))
B.steps([
    ("minecraft:raw_iron", ("Load ore: raw iron or iron ore, up to {bloomery.charge}.",
                            "Carrega minério: ferro bruto ou minério de ferro, até {bloomery.charge}.")),
    ("minecraft:charcoal", ("Load charcoal or coal: at least one for each ore, up to {bloomery.charge}.",
                            "Carrega carvão vegetal ou mineral: pelo menos um por minério, até {bloomery.charge}.")),
    ("minecraft:flint_and_steel", ("Light it. Left alone it burns for {bloomery.seconds} seconds.",
                                   "Acende. Sozinho, arde {bloomery.seconds} segundos.")),
    (None, ("*Empty hand*: work the bellows. Each push gives {bloomery.pump_seconds} seconds of draught (it stores up to "
            "{bloomery.draft_seconds}).",
            "*Mão vazia*: dá ao fole. Cada empurrão dá {bloomery.pump_seconds} segundos de tiragem (acumula até "
            "{bloomery.draft_seconds}).")),
    (TONGS, ("When the fire dies, take the blooms with an empty hand or the tongs in hand.",
             "Quando o fogo morre, tira as lupas de mão vazia ou de tenaz na mão.")),
])
B.page("bellows")
B.h(("The bellows decide the metal", "O fole decide o metal"))
B.p(("Under the draught the charge works {bloomery.bellows_work} times as fast (blown without rest it is done in "
     "{bloomery.fastest_seconds} seconds) and burns hotter. What counts is the *share of the burn* spent under the bellows:",
     "Com tiragem a carga trabalha {bloomery.bellows_work} vezes mais depressa (soprada sem descanso fica pronta em "
     "{bloomery.fastest_seconds} segundos) e arde mais quente. O que conta é a *parte da queima* passada debaixo do fole:"))
B.table([3, 2], [("Share of the burn under the bellows", "Parte da queima com fole"), ("You get", "Sai")], [
    [("under {bloomery.wrought_share}%", "menos de {bloomery.wrought_share}%"), mat("poor_iron")],
    [("{bloomery.wrought_share}% or more", "{bloomery.wrought_share}% ou mais"), mat("wrought_iron")],
    [("{bloomery.steel_share}% or more", "{bloomery.steel_share}% ou mais"), mat("steel")],
])
B.tip(("For steel: light, then push the bellows about once every {bloomery.pump_seconds} seconds and never let the flames turn "
       "to smoke. Flames mean draught; smoke means none.",
       "Para aço: acende e dá ao fole mais ou menos de {bloomery.pump_seconds} em {bloomery.pump_seconds} segundos, sem deixar as "
       "chamas virarem fumo. Chamas é tiragem; fumo é falta dela."))
B.page("blooms")
B.h(("Blooms", "Lupas"))
B.items([BLOOM, BAR], ("A bloom, and the metal in work it becomes", "Uma lupa, e o metal em obra em que se torna"))
B.p(("Ore pays best in pairs: every pair gives three blooms, an odd one gives one, so a full charge of {bloomery.charge} gives "
     "{bloomery.blooms_from_full}. They come out at "
     "{bloomery.bloom_heat} degrees, red-hot: straight to the anvil you have about {bloomery.bloom_window} seconds of work in "
     "them before they must see the forge.",
     "O minério rende mais aos pares: cada par dá três lupas, um sozinho dá uma, e assim a carga cheia de {bloomery.charge} dá "
     "{bloomery.blooms_from_full}. Saem a "
     "{bloomery.bloom_heat} graus, ao rubro: direitas à bigorna, tens nelas uns {bloomery.bloom_window} segundos de trabalho "
     "antes de precisarem da forja."))
B.p(("A bloom is one *unit of metal*, {forging.grams_per_unit} grams of it. So is an ingot laid on the forge or the anvil: an "
     "iron ingot counts as wrought iron, a copper ingot as bronze.",
     "Uma lupa é uma *unidade de metal*, {forging.grams_per_unit} gramas. Um lingote pousado na forja ou na bigorna também: o de "
     "ferro conta como ferro forjado, o de cobre como bronze."))
B.warn(("While it burns or holds blooms, the bloomery takes no new charge. And hot blooms burn: have your tongs on you.",
        "Enquanto arde ou guarda lupas, o forno não aceita carga nova. E as lupas quentes queimam: traz a tenaz contigo."))

# ---- 6. heating ------------------------------------------------------------------------------------
B.chapter("heating", ("Heating: the Forge", "O Calor: a Forja"))
B.page("steps")
B.steps([
    ("minecraft:charcoal", ("Stoke it: each charcoal or coal burns {forge.fuel_seconds} seconds; it holds {forge.max_fuel}.",
                            "Alimenta: cada carvão arde {forge.fuel_seconds} segundos; cabem {forge.max_fuel}.")),
    ("minecraft:flint_and_steel", ("Light it.", "Acende.")),
    (BAR, ("Lay the metal on the coals: a bloom, an iron or copper ingot, metal in work, or a forged part to heat again.",
           "Pousa o metal nas brasas: lupa, lingote de ferro ou cobre, metal em obra, ou uma peça forjada para reaquecer.")),
    (TONGS, ("Take it out with an empty hand or the tongs in hand, when the colour is right.",
             "Tira de mão vazia ou de tenaz na mão, quando a cor estiver certa.")),
])
B.p(("On a burning forge metal gains {heat.gain_per_second} degrees a second, up to {heat.max}. Anywhere else it loses "
     "{heat.loss_per_second} a second, in your pack as on the anvil.",
     "Numa forja acesa o metal ganha {heat.gain_per_second} graus por segundo, até {heat.max}. Fora dela perde "
     "{heat.loss_per_second} por segundo, na mochila como na bigorna."))
B.page("bands")
B.h(("Reading the colour", "Ler a cor"))
B.table([3, 2, 5], [("Colour", "Cor"), ("From", "Desde"), ("What it means", "O que quer dizer")], [
    ["citymustgrow.forge.heat.cold", ("—", "—"), ("A blow leaves a flaw. The only heat for the grinding wheel.",
                                                  "Um golpe deixa uma falha. O único calor para a mó.")],
    ["citymustgrow.forge.heat.warm", "{heat.warm}°", ("Too cold to hammer, and a quench now leaves it soft.",
                                                      "Frio de mais para martelar, e temperado agora fica mole.")],
    ["citymustgrow.forge.heat.red", "{heat.red}°", ("Works under the hammer. *The moment to quench.*",
                                                    "Trabalha-se ao martelo. *A altura de temperar.*")],
    ["citymustgrow.forge.heat.white", "{heat.white}°", ("Works under the hammer, longest. Quenched now it turns brittle.",
                                                        "Trabalha-se ao martelo, e por mais tempo. Temperado agora fica quebradiço.")],
])
B.p(("From cold, the forge brings metal to red in about {heat.seconds_to_red} seconds, to white in {heat.seconds_to_white} and to "
     "its hottest in {heat.seconds_to_max}. Taken out at its hottest you have {heat.work_window} seconds of hammering; the last "
     "{heat.red_window} of them it is red.",
     "A partir do frio, a forja leva o metal ao rubro em cerca de {heat.seconds_to_red} segundos, ao branco em "
     "{heat.seconds_to_white} e ao máximo em {heat.seconds_to_max}. Tirado no máximo, tens {heat.work_window} segundos de "
     "martelo; nos últimos {heat.red_window} está ao rubro."))
B.warn(("*Bare hands.* Taking red or white metal from a station without tongs on you costs {hand.points} points of health, and "
        "carrying it costs {burn.points} more every {burn.every_seconds} seconds until it cools.",
        "*Mãos nuas.* Tirar metal ao rubro ou ao branco de uma estação sem tenaz contigo custa {hand.points} pontos de vida, e "
        "andar com ele custa mais {burn.points} a cada {burn.every_seconds} segundos até arrefecer."))
B.note(("The item's description names its heat. Hot metal shut in a chest keeps cooling, but its words only catch up once it is "
        "back with you.",
        "A descrição do item diz o seu calor. Metal quente fechado num baú continua a arrefecer, mas as palavras só acertam "
        "quando volta para ti."))

# ---- 7. the anvil ----------------------------------------------------------------------------------
B.chapter("anvil", ("The Anvil", "A Bigorna"))
B.page("steps")
B.steps([
    (BAR, ("Lay the metal on the anvil: metal in work, a bloom or an ingot.", "Pousa o metal na bigorna: metal em obra, lupa ou lingote.")),
    (BAR, ("Need more metal? Lay a second piece *of the same metal* on the first, *both red-hot*: they weld into one.",
           "Precisas de mais metal? Pousa um segundo pedaço *do mesmo metal* sobre o primeiro, *ambos ao rubro*: caldeiam-se num só.")),
    (TONGS, ("Choose the pattern: tongs in hand, or sneak with an empty hand. Each click turns to the next part the metal is enough for.",
             "Escolhe o molde: tenaz na mão, ou agachado de mão vazia. Cada clique roda para a peça seguinte que o metal permite.")),
    (HAMMER, ("Strike with the hammer, *right button*. Each hot blow shapes the piece one blow further.",
              "Bate com o martelo, *botão direito*. Cada golpe a quente avança a peça um golpe.")),
    (None, ("After the last blow the rough part lies there, still hot. Take it with an empty hand, and to the tub.",
            "Depois do último golpe fica lá a peça em bruto, ainda quente. Tira-a de mão vazia, e à tina.")),
])
B.warn(("Once the first hot blow is struck, pattern and metal are fixed: no more welding, no other part.",
        "Dado o primeiro golpe a quente, o molde e o metal ficam fixos: nem mais caldeia, nem outra peça."))
B.page("need")
B.h(("How many blows, how much metal", "Quantos golpes, quanto metal"))
B.p(("It goes by the part's mass: one blow for every {forging.grams_per_blow} grams (never fewer than {forging.min_blows}, never "
     "more than {forging.max_blows}) and one unit of metal for every {forging.grams_per_unit} grams. The anvil tells you both "
     "when you choose the pattern.",
     "Vai pela massa da peça: um golpe por cada {forging.grams_per_blow} gramas (nunca menos de {forging.min_blows}, nunca mais "
     "de {forging.max_blows}) e uma unidade de metal por cada {forging.grams_per_unit} gramas. A bigorna diz-te ambos quando "
     "escolhes o molde."))
B.p(("Small things (a pommel, a guard, a dagger's blade) take one unit and few blows. A sword's blade takes two units and many "
     "blows: strike briskly, or reheat. Two parts are said outright: the great montante, {montante.metal} units and "
     "{montante.blows} blows, and the square pike point, {pike.metal} unit and {pike.blows} blows.",
     "Coisas pequenas (um pomo, uma guarda, uma lâmina de adaga) levam uma unidade e poucos golpes. Uma lâmina de espada leva "
     "duas unidades e muitos golpes: bate depressa, ou reaquece. Duas peças são ditas à parte: o grande montante, "
     "{montante.metal} unidades e {montante.blows} golpes, e a ponta quadrada de pique, {pike.metal} unidade e {pike.blows} golpes."))
B.tip(("A half-struck piece may go back to the forge as often as you like; the blows already given are kept.",
       "Uma peça meio batida pode voltar à forja as vezes que quiseres; os golpes já dados ficam."))
B.page("cold")
B.h(("Cold blows, flaws, shattering", "Golpes a frio, falhas, estilhaços"))
B.p(("A blow on metal that is no longer red shapes nothing and leaves a *flaw*. Flaws stay for good and each one drags the "
     "quality down (see [quality](quality)).",
     "Um golpe em metal que já não está ao rubro não molda nada e deixa uma *falha*. As falhas ficam para sempre e cada uma "
     "puxa a qualidade para baixo (vê [a qualidade](quality))."))
B.table([3, 7], [("Flaws", "Falhas"), ("What happens", "O que acontece")], [
    [("any", "uma"), ("Lower quality; and quenched white-hot, the piece cracks.", "Menos qualidade; e temperada ao branco, a peça racha.")],
    ["{anvil.crack}", ("The part is cracked whatever else you do.", "A peça fica rachada, faças o que fizeres.")],
    ["{anvil.shatter}", ("The piece shatters on the anvil and is lost.", "A peça estilhaça-se na bigorna e perde-se.")],
])
B.tip(("Listen: a hot blow rings high and throws sparks, a cold one thuds low. When it thuds, stop and reheat.",
       "Ouve: o golpe a quente canta agudo e larga faíscas, o frio soa grave e baço. Quando soar baço, pára e reaquece."))

# ---- 8. quenching ----------------------------------------------------------------------------------
B.chapter("quenching", ("Quenching", "A Têmpera"))
B.page("steps")
B.steps([
    ("minecraft:water_bucket", ("Fill the tub with a bucket of water. It stays full.", "Enche a tina com um balde de água. Fica cheia.")),
    (BLADE, ("With the forged part in hand, plunge it in. Its heat *at that moment* decides everything.",
             "Com a peça forjada na mão, mergulha-a. O calor *nesse instante* decide tudo.")),
])
B.table([3, 3, 2], [("Heat at the plunge", "Calor ao mergulhar"), ("Result", "Resultado"), ("Worth", "Vale")], [
    ["citymustgrow.forge.heat.red", ("Hardened right", "Têmpera certa"), "{quench.right}"],
    [("never quenched", "nunca temperada"), ("Soft iron", "Ferro mole"), "{quench.none}"],
    ["citymustgrow.forge.heat.warm", ("Too cold: soft", "Fria de mais: mole"), "{quench.too_cold}"],
    ["citymustgrow.forge.heat.white", ("Too hot: brittle", "Quente de mais: quebradiça"), "{quench.too_hot}"],
    ["citymustgrow.forge.heat.cold", ("Nothing: reheat it", "Nada: reaquece"), ("—", "—")],
])
B.p(("A part is quenched *once*. Without the right quench it can never be better than "
     "\"[balanced](quality/ladder)\", however fine the rest. A part with any flaw quenched white-hot cracks in the water.",
     "Uma peça tempera-se *uma vez*. Sem a têmpera certa nunca passa de \"[de bom equilíbrio](quality/ladder)\", por melhor "
     "que seja o resto. Uma peça com alguma falha temperada ao branco racha na água."))
B.tip(("The last blow often leaves the part white or barely red. Too white: wait a few breaths. No longer red: back on the forge, "
       "out at red, then the tub.",
       "O último golpe deixa muitas vezes a peça ao branco ou já quase sem rubro. Branca de mais: espera uns instantes. Já sem "
       "rubro: volta à forja, tira ao rubro, e então à tina."))

# ---- 9. grinding -----------------------------------------------------------------------------------
B.chapter("grinding", ("Grinding", "A Mó"))
B.page("steps")
B.p(("Only heads that cut or pierce take an edge; maces, hammers, guards and pommels never see the wheel. The part must be *cold* "
     "(a quenched part is).",
     "Só as cabeças que cortam ou perfuram levam gume; maças, martelos, guardas e pomos nunca veem a mó. A peça tem de estar "
     "*fria* (uma peça temperada está)."))
B.steps([
    (BLADE, ("Hold the part and use the wheel: one pass a click. Holding the button repeats.",
             "Segura a peça e usa a mó: uma passagem por clique. Segurar o botão repete.")),
])
B.table([3, 3, 2], [("Passes", "Passagens"), ("Edge", "Gume"), ("Worth", "Vale")], [
    [("none", "nenhuma"), ("Dull", "Rombo"), "{edge.unground}"],
    [("fewer than {grind.from}", "menos de {grind.from}"), ("Still dull, growing", "Ainda rombo, a melhorar"), ("rising", "a subir")],
    [("{grind.from} to {grind.to}", "{grind.from} a {grind.to}"), ("Keen", "Afiado"), "{edge.keen}"],
    [("{grind.over} or more", "{grind.over} ou mais"), ("Ground thin", "Fino e gasto"), "{edge.thin}"],
])
B.warn(("The wheel counts aloud above your hotbar. Stop at the first \"keen\": passes are never undone, and a thin edge is worse "
        "than one never ground.",
        "A mó conta em voz alta por cima da tua barra. Pára ao primeiro \"afiado\": as passagens não se desfazem, e um gume fino é "
        "pior do que um nunca afiado."))

# ---- 10. the bench ---------------------------------------------------------------------------------
B.chapter("bench", ("The Armourer's Bench", "A Bancada do Armeiro"))
B.page("screen")
B.p(("Use the bench with anything in hand and its table opens: four places down the left (head, guard, grip or shaft, pommel), the "
     "weapon on the right, and between them what it comes to.",
     "Usa a bancada com qualquer coisa na mão e abre-se a mesa: quatro lugares à esquerda (cabeça, guarda, punho ou haste, pomo), "
     "a arma à direita, e entre eles aquilo que ela vale."))
B.table([3, 5], [("Line", "Linha"), ("What it tells", "O que diz")], [
    [("Damage", "Dano"), ("Each hit: family, metal's hardness, make, balance.", "Cada golpe: família, dureza do metal, feitura, equilíbrio.")],
    [("Speed", "Velocidade"), ("Hits a second; a far balance slows it.", "Golpes por segundo; equilíbrio longe atrasa.")],
    [("Reach", "Alcance"), ("Blocks added to your arm's (or taken).", "Blocos somados ao teu braço (ou tirados).")],
    [("Mass, length", "Massa, tamanho"), ("The whole weapon.", "A arma inteira.")],
    [("Balance", "Equilíbrio"), ("How far beyond the hand it sits.", "A que distância da mão fica.")],
    [("Uses", "Usos"), ("How long it lasts: family, metal, make.", "Quanto dura: família, metal, feitura.")],
])
B.p(("If the parts do not make a weapon, the same place lists [why](weapon/refused). When a head serves more than one family, the "
     "small arrow under the weapon turns between them. Take the weapon out and the parts are spent.",
     "Se as peças não fazem uma arma, o mesmo sítio lista [porquê](weapon/refused). Quando uma cabeça serve a mais de uma "
     "família, a setinha por baixo da arma roda entre elas. Tira a arma e as peças gastam-se."))
B.note(("The weapon's metal is its head's. Guard and pommel may be forged of any metal: in the weapon only their make counts.",
        "O metal da arma é o da cabeça. Guarda e pomo podem forjar-se de qualquer metal: na arma só conta a feitura deles."))
B.page("grips")
B.h(("Grips, hafts and shafts", "Punhos, cabos e hastes"))
B.p(("These are not forged. Each is a plain recipe, in any order, at a crafting table; they come out of common make.",
     "Estes não se forjam. Cada um é uma receita simples, por qualquer ordem, numa mesa de trabalho; saem de feitura comum."))
for grip in sorted(path.stem for path in (DATA / "recipe/part").glob("*.json")):
    B.recipe(f"part/{grip}", f"citymustgrow.weapon.part.{grip}")

# ---- 11. quality -----------------------------------------------------------------------------------
B.chapter("quality", ("Quality", "A Qualidade"))
B.page("ladder")
B.p(("The make of a piece is no roll of dice. It is reckoned from what you did, the same way every time.",
     "A feitura de uma peça não é sorte. Faz-se a conta ao que fizeste, sempre da mesma maneira."))
B.table([4, 2, 2, 2], [("Make", "Feitura"), ("Damage", "Dano"), ("Speed", "Veloc."), ("Uses", "Usos")], [
    [qual(name), f"x{{quality.{name}.damage}}", f"x{{quality.{name}.speed}}", f"x{{quality.{name}.durability}}"] for name in QUALITIES])
B.note(("Nothing you forge comes out rusty: that is the make of old arms in poor hands, such as a village's rawest recruits carry.",
        "Nada do que forjas sai com ferrugem: essa é a feitura das armas velhas em mãos pobres, como as dos recrutas mais verdes de uma vila."))
B.page("score")
B.h(("The score of a part", "A nota de uma peça"))
B.p(("Two thirds of the score are *your work*, one third is *the metal*. Your work, for a head that takes an edge:",
     "Dois terços da nota são *o teu trabalho*, um terço é *o metal*. O teu trabalho, numa cabeça que leva gume:"))
B.table([4, 2, 2], [("What", "O quê"), ("Edged", "Com gume"), ("Other", "Outras")], [
    [("Hammer: hot blows out of all blows", "Martelo: golpes a quente no total"), "{share.edged.hammer}%", "{share.plain.hammer}%"],
    [("The [quench](quenching)", "A [têmpera](quenching)"), "{share.edged.quench}%", "{share.plain.quench}%"],
    [("The [edge](grinding)", "O [gume](grinding)"), "{share.edged.edge}%", ("—", "—")],
])
B.table([4, 3], [("Score, out of a hundred", "Nota, em cem"), ("Make", "Feitura")], [
    [("under {quality.cracked_below}", "menos de {quality.cracked_below}"), qual("cracked")],
    [("from {quality.cracked_below}", "desde {quality.cracked_below}"), qual("common")],
    [("from {quality.balanced_from}", "desde {quality.balanced_from}"), qual("balanced")],
    [("from {quality.tempered_from}", "desde {quality.tempered_from}"), qual("tempered")],
    [("from {quality.masterwork_from}", "desde {quality.masterwork_from}"), qual("masterwork")],
])
B.warn(("Three rules overrule the score: {anvil.crack} flaws crack the part; a flawed part quenched white-hot cracks; and without "
        "the right quench nothing is better than balanced.",
        "Três regras passam por cima da nota: {anvil.crack} falhas racham a peça; peça com falhas temperada ao branco racha; e "
        "sem a têmpera certa nada passa de bom equilíbrio."))
B.page("metal")
B.h(("What the metal is worth", "O que vale o metal"))
B.table([4, 2, 2, 2], [("Metal", "Metal"), ("Hard", "Dura"), ("Worth", "Vale"), ("Best", "Teto")], [
    [mat(name), f"{{material.{name}.hardness}}", f"{{material.{name}.score}}", f"{{material.{name}.best}}"] for name in MATERIALS])
B.p(("\"Best\" is the score of *faultless* work in that metal: every blow hot, quenched at red, ground keen. \"Hard\" is its hardness, which also "
     "multiplies the weapon's damage, and each metal lasts its own while.",
     "O \"teto\" é a nota de um trabalho *sem falha* nesse metal: todos os golpes a quente, temperado ao rubro, gume afiado. \"Dura\" é a "
     "dureza, que também multiplica o dano da arma, e cada metal dura o seu tempo."))
B.p(("So faultless *wrought iron* reaches {material.wrought_iron.best}: balanced, one point short of good temper. It takes "
     "*steel* ({material.steel.best}) for a part of good temper, and even faultless steel is no masterwork: that needs "
     "{quality.masterwork_from}.",
     "Por isso o *ferro forjado* sem falha chega a {material.wrought_iron.best}: bom equilíbrio, a um ponto da boa têmpera. É "
     "preciso *aço* ({material.steel.best}) para uma peça de boa têmpera, e nem o aço sem falha dá obra-prima: essa pede "
     "{quality.masterwork_from}."))
B.note(("Only pattern-welded and tempered steel reach a masterwork, and no bloomery or forge of yours makes them yet. Bronze comes "
        "from copper ingots.",
        "Só o aço caldeado e o aço temperado chegam a obra-prima, e nenhum forno ou forja teus os fazem por enquanto. O bronze vem "
        "dos lingotes de cobre."))
B.page("assembled")
B.h(("The make of the whole weapon", "A feitura da arma inteira"))
B.p(("At the bench each part has its place on the ladder of makes, from cracked at the foot to masterwork at the top. The weapon "
     "takes the average of its parts with *the head counted {quality.head_weight} times*, rounded *down*. A cracked head is a "
     "cracked weapon, whatever the rest.",
     "Na bancada cada peça tem o seu degrau na escada das feituras, de rachada em baixo a obra-prima em cima. A arma fica com a "
     "média das peças, com *a cabeça a contar {quality.head_weight} vezes*, arredondada *para baixo*. Cabeça rachada, arma "
     "rachada, seja o resto o que for."))
B.table([5, 3], [("Parts", "Peças"), ("Weapon", "Arma")], [
    [("Spear: balanced head, common shaft", "Lança: cabeça de bom equilíbrio, haste comum"), qual("common")],
    [("Sword: balanced blade, guard and pommel; common grip", "Espada: lâmina, guarda e pomo de bom equilíbrio; punho comum"), qual("common")],
    [("Sword: good-temper blade, balanced guard and pommel, common grip", "Espada: lâmina de boa têmpera, guarda e pomo de bom equilíbrio, punho comum"),
     qual("balanced")],
    [("Sword: good-temper blade, guard and pommel; common grip", "Espada: lâmina, guarda e pomo de boa têmpera; punho comum"), qual("balanced")],
])
B.warn(("The grip you craft is common, and rounding down is unforgiving: with it a weapon tops out at *balanced*, and only when "
        "the blade is of good temper.",
        "O punho que fazes na mesa é comum, e arredondar para baixo não perdoa: com ele uma arma não passa de *bom equilíbrio*, e "
        "só com lâmina de boa têmpera."))
B.p(("A smith's bench does better: a [journeyman](apprentice/ranks) fits grips and shafts of balanced make, a master of good "
     "temper. A master's faultless steel sword is of *good temper*.",
     "A bancada de um ferreiro faz melhor: um [oficial](apprentice/ranks) põe punhos e hastes de bom equilíbrio, um mestre de "
     "boa têmpera. A espada de aço sem falhas de um mestre é de *boa têmpera*."))

# ---- 12. the families ------------------------------------------------------------------------------
B.chapter("families", ("The Families", "As Famílias"))
B.page("numbers")
B.p(("What each family starts from, before metal, make and balance have their say. Mass in kilograms: outside it the bench refuses.",
     "De onde parte cada família, antes de o metal, a feitura e o equilíbrio dizerem de sua justiça. Massa em quilos: fora dela a "
     "bancada recusa."))
B.table([6, 2, 2, 4], [("Family", "Família"), ("Dmg", "Dano"), ("Spd", "Vel."), ("Mass", "Massa")], [
    [fam(name), f"{{family.{name}.damage}}", f"{{family.{name}.speed}}", f"{{family.{name}.min}}–{{family.{name}.max}}"] for name in FAMILIES])
B.page("swords")
B.h(("Blades with a guard", "Lâminas com guarda"))
B.p(("Head, guard, grip and pommel: four parts, and the pommel sets the balance.",
     "Cabeça, guarda, punho e pomo: quatro peças, e o pomo acerta o equilíbrio."))
B.table([3, 5], [("Family", "Família"), ("Good at", "Boa em")], [
    [fam("arming_sword"), ("One hand, quick, leaves the other for a shield. The soldier's sidearm.",
                           "Uma mão, rápida, deixa a outra para o escudo. A arma de cinto do soldado.")],
    [fam("bastard_sword"), ("One hand or two. More damage, a little slower.", "Uma ou duas mãos. Mais dano, um pouco mais lenta.")],
    [fam("two_handed_sword"), ("Both hands, always. Long, heavy, hard-hitting.", "Sempre duas mãos. Comprida, pesada, de golpe forte.")],
    [fam("messer"), ("A big one-edged knife: cuts harder than the arming sword, cheap to arm a militia.",
                     "Um facão de um gume: corta mais do que a espada de uma mão, barato para armar a milícia.")],
    [fam("dagger"), ("The fastest and the weakest; one unit of metal.", "A mais rápida e a mais fraca; uma unidade de metal.")],
])
B.page("hafted")
B.h(("Heads on a haft", "Cabeças em cabo"))
B.p(("Head and haft only: no guard, no pommel. The weight sits far out, so they are slow and hit hard.",
     "Só cabeça e cabo: nem guarda, nem pomo. O peso fica longe, por isso são lentas e batem forte."))
B.table([3, 5], [("Family", "Família"), ("Good at", "Boa em")], [
    [fam("one_handed_axe"), ("Cuts deep and ruins [shields](hurt).", "Corta fundo e dá cabo dos [escudos](hurt).")],
    [fam("two_handed_axe"), ("Both hands. The hardest single cut there is.", "Duas mãos. O corte mais forte que há.")],
    [fam("mace"), ("Blunt: half the armour ignored. Lasts longest of all.", "Concussão: metade da armadura ignorada. A que mais dura.")],
    [fam("war_hammer"), ("Blunt face or piercing beak, by the head you forge.", "Face romba ou bico que perfura, conforme a cabeça que forjas.")],
])
B.page("poles")
B.h(("Pole arms", "Armas de haste"))
B.p(("Head and shaft, both hands always, and the longest reach.", "Cabeça e haste, sempre duas mãos, e o maior alcance."))
B.table([3, 5], [("Family", "Família"), ("Good at", "Boa em")], [
    [fam("spear"), ("Cheap, quick for its reach, pierces. The first weapon worth making.",
                    "Barata, rápida para o alcance que tem, perfura. A primeira arma que vale a pena fazer.")],
    [fam("pike"), ("The longest of all, and the slowest.", "A mais comprida de todas, e a mais lenta.")],
    [fam("halberd"), ("Great damage at reach; cuts, pierces or crushes by its head.", "Muito dano à distância; corta, perfura ou esmaga conforme a cabeça.")],
])
B.tip(("*Couched.* A pole arm that *pierces* (spears, pikes, the thrusting halberds) can be levelled like a lance: hold the use "
       "button and it points forward, and what you run or ride into is hurt by your speed. A pole arm that cuts cannot.",
       "*Em riste.* Uma arma de haste que *perfura* (lanças, piques, alabardas de ponta) pode pôr-se em riste: segura o botão de "
       "usar e ela aponta para a frente, e aquilo contra que corres ou cavalgas é ferido pela tua velocidade. Uma haste que "
       "corta não pode."))
B.note(("The armour your thrust ignores does not count in a couched charge: there only speed speaks.",
        "A armadura que a tua estocada ignora não conta numa carga em riste: aí só fala a velocidade."))

# ---- 13. the village smith ---------------------------------------------------------------------------
B.chapter("smith", ("The Village Weaponsmith", "O Ferreiro da Vila"))
B.page("work")
B.p(("A village with a forge of the second grade has a weaponsmith, and he walks this same road in plain sight: forge, anvil, tub, "
     "wheel, bench. Watch him; it is the best lesson there is.",
     "Uma vila com forja de segundo grau tem um ferreiro de armas, e ele faz este mesmo caminho à vista de todos: forja, bigorna, "
     "tina, mó, bancada. Observa-o; não há melhor lição."))
B.p(("He pays iron and charcoal from the village's stock, forges the head, and fits guard, grip and pommel of his own. A raw "
     "apprentice draws the metal too soon, strikes it cold and stops the wheel early; a master does none of that, and his fittings "
     "are of better make. That is why a master's arms are better.",
     "Paga ferro e carvão do stock da vila, forja a cabeça, e põe guarda, punho e pomo seus. Um aprendiz verde tira o metal cedo "
     "de mais, bate a frio e pára a mó antes do tempo; um mestre não faz nada disso, e as suas peças são de melhor feitura. É por "
     "isso que as armas de um mestre são melhores."))
B.h(("Arming the garrison", "Armar a guarnição"))
B.p(("He makes first what the garrison waits for: the weapon of each soldier's next promotion, then a spare for each troop, then "
     "a couple to sell. The arms go to the village's armoury. A soldier promoted while the armoury holds his weapon takes it, and "
     "the village is spared the iron; with no smith, promotions still go through, paid in iron.",
     "Faz primeiro o que a guarnição espera: a arma da próxima promoção de cada soldado, depois uma de reserva por tropa, depois "
     "umas poucas para vender. As armas vão para o arsenal da vila. Um soldado promovido com a sua arma no arsenal leva-a, e a "
     "vila poupa o ferro; sem ferreiro, as promoções fazem-se na mesma, pagas em ferro."))
B.page("wares")
B.h(("What he sells", "O que vende"))
B.p(("Beside his usual trade, at each level of his craft he offers a weapon and a part, for emeralds.",
     "Além do comércio do costume, em cada nível do ofício oferece uma arma e uma peça, por esmeraldas."))
B.table([1, 6, 2], [("Lv", "Nv"), ("Weapon; part", "Arma; peça"), ("Price", "Preço")], [
    [("I", "I"), ("Messer, poor iron, common; leaf spearhead", "Facalhão de ferro pobre, comum; ponta de lança em folha"),
     "{smith.1.price}; {smith.1.part_price}"],
    [("II", "II"), ("Spear, wrought iron, common; bearded axe head", "Lança de ferro forjado, comum; cabeça de machado barbado"),
     "{smith.2.price}; {smith.2.part_price}"],
    [("III", "III"), ("Arming sword, wrought iron, balanced; straight cross guard",
                      "Espada de uma mão de ferro forjado, de bom equilíbrio; guarda em cruz"), "{smith.3.price}; {smith.3.part_price}"],
    [("IV", "IV"), ("Halberd, steel, balanced; wheel pommel", "Alabarda de aço, de bom equilíbrio; pomo em roda"),
     "{smith.4.price}; {smith.4.part_price}"],
    [("V", "V"), ("Arming sword, steel, good temper; blade of type XII", "Espada de uma mão de aço, de boa têmpera; lâmina tipo XII"),
     "{smith.5.price}; {smith.5.part_price}"],
])
B.note(("These offers only show where the village trades the old way (the server's vanilla trading switched on).",
        "Estas ofertas só aparecem onde a vila negoceia à moda antiga (o comércio vanilla ligado no servidor)."))

# ---- 14. the apprenticeship ----------------------------------------------------------------------------
B.chapter("apprentice", ("The Smith's Apprentice", "O Aprendiz de Ferreiro"))
B.page("asking")
B.p(("This book is not for sale and no table writes it: a master smith hands it to the apprentice he takes on. If you hold it, "
     "you have a master, or had one.",
     "Este livro não se vende nem se escreve à mesa: um mestre ferreiro entrega-o ao aprendiz que toma. Se o tens na mão, tens "
     "mestre, ou tiveste."))
B.h(("Asking", "Pedir"))
B.p(("Go to a village's weaponsmith, *sneak* and use him: his card opens (a plain use opens his stall). On the missions' page he "
     "offers the craft. Accept, and he takes you on, if he thinks no ill of you.",
     "Vai ter com o ferreiro de armas de uma vila, *agacha-te* e usa-o: abre-se a ficha dele (um uso simples abre a banca). Na "
     "página das missões ele oferece o ofício. Aceita, e ele toma-te, se não pensar mal de ti."))
B.p(("You serve *one* master at a time. A master of another craft will not have you until the smith's trade is yours; another "
     "smith will not have you while your master lives.",
     "Serves *um* mestre de cada vez. Um mestre de outro ofício não te quer enquanto o ofício de ferreiro não for teu; outro "
     "ferreiro não te quer enquanto o teu mestre for vivo."))
B.h(("With your master", "Com o teu mestre"))
B.p(("His card then shows the task in hand, and what you may do: tell him it is done, hand him the weapon you hold, hear the "
     "task again. What he asks is done *at the stations, by your own hand*; he knows when it is. Your journal keeps the task, "
     "its count and the whole path.",
     "A ficha dele mostra então a tarefa em curso e o que podes fazer: dizer-lhe que está feito, entregar-lhe a arma que tens na "
     "mão, ouvir outra vez a tarefa. O que ele pede faz-se *nas estações, pela tua mão*; ele sabe quando está. O teu diário "
     "guarda a tarefa, a contagem e o caminho todo."))
B.note(("Lost the book? Any smith sells another, for {smith.guide_price}, to one who is or was a smith's apprentice. To no one "
        "else.",
        "Perdeste o livro? Qualquer ferreiro vende outro, por {smith.guide_price}, a quem é ou foi aprendiz de ferreiro. A mais "
        "ninguém."))
B.h(("Leaving", "Deixar o mestre"))
B.p(("You may leave your master, saying it twice. You keep your rank and begin its tasks again when you come back.",
     "Podes deixar o teu mestre, dizendo-o duas vezes. Ficas com o grau e recomeças as tarefas dele quando voltares."))
B.warn(("For {apprentice.abandon_days} days no master of any craft takes you, and yours thinks the less of you.",
        "Durante {apprentice.abandon_days} dias nenhum mestre de ofício nenhum te toma, e o teu fica a pensar pior de ti."))
B.page("ranks")
B.h(("The three ranks", "Os três graus"))
B.p(("*Apprentice.* This book, and a master who watches your work. Your grips and shafts are common, as anyone's.",
     "*Aprendiz.* Este livro, e um mestre que olha para o teu trabalho. Os teus punhos e hastes são comuns, como os de qualquer um."))
B.p(("*Journeyman.* At the bench your grips and shafts come out *balanced*: a wrought spear that was common is balanced. "
     "Smiths' stalls ask you {apprentice.journeyman_price} emeralds in the hundred, and the armoury buys your work.",
     "*Oficial.* Na bancada os teus punhos e hastes saem de *bom equilíbrio*: uma lança de ferro forjado que era comum fica de "
     "bom equilíbrio. As bancas dos ferreiros pedem-te {apprentice.journeyman_price} esmeraldas em cada cem, e o arsenal "
     "compra o teu trabalho."))
B.p(("*Master.* The trade is yours for good, and you are free to learn another. Your grips and shafts are of *good temper*, "
     "the stalls ask you {apprentice.master_price} in the hundred, and any smith greets you as a colleague.",
     "*Mestre.* O ofício é teu para sempre, e ficas livre para aprender outro. Os teus punhos e hastes são de *boa têmpera*, as "
     "bancas pedem-te {apprentice.master_price} em cada cem, e qualquer ferreiro te cumprimenta como colega."))
B.p(("Your rank is written on your sheet, with the statistics.", "O teu grau fica escrito na tua ficha, com as estatísticas."))
B.p(("If your master dies or gives up the forge, any other smith takes you on where you were.",
     "Se o teu mestre morrer ou largar a forja, qualquer outro ferreiro fica contigo onde estavas."))
B.h(("Selling to the armoury", "Vender ao arsenal"))
B.p(("A journeyman or a master may sell a weapon of his own making at any smith's card: hold it and choose to sell. The village "
     "pays from its own emeralds, and only while the garrison lacks arms or the racks are short.",
     "Um oficial ou um mestre pode vender uma arma feita por si na ficha de qualquer ferreiro: põe-na na mão e escolhe vender. A "
     "vila paga das suas esmeraldas, e só enquanto faltarem armas à guarnição ou os cabides estiverem curtos."))
B.p(("It pays {apprentice.pole_worth} for a common iron head on a shaft and {apprentice.whole_worth} for a weapon of four parts; "
     "twice that in steel; twice for balanced make, three times for good temper. Nothing for work below common.",
     "Paga {apprentice.pole_worth} por uma cabeça comum de ferro na sua haste e {apprentice.whole_worth} por uma arma de quatro "
     "peças; o dobro em aço; o dobro por bom equilíbrio, o triplo por boa têmpera. Nada por trabalho abaixo de comum."))
B.note(("A spear you leave at the armoury arms a soldier at his next promotion. You are told when one carries it.",
        "Uma lança que deixas no arsenal arma um soldado na próxima promoção dele. És avisado quando um a leva."))
B.page("path")
B.h(("The path", "O caminho"))
B.p(("{apprentice.chapters} tasks, each teaching one thing. The first {apprentice.apprentice_chapters} make a journeyman. What "
     "each gives in emeralds comes out of the village's chest.",
     "{apprentice.chapters} tarefas, cada uma a ensinar uma coisa. As primeiras {apprentice.apprentice_chapters} fazem um oficial. "
     "O que cada uma dá em esmeraldas sai da arca da vila."))
for task in [
    (("Charcoal and Fire.", "Carvão e Lume."), ("Feed [the forge](heating) and light it.", "Dar carvão à [forja](heating) e acendê-la.")),
    (("The Bellows and the Bloom.", "O Fole e a Lupa."),
     ("Work [the bellows](smelting/bellows) {apprentice.pumps} times and draw iron better than poor.",
      "Dar ao [fole](smelting/bellows) {apprentice.pumps} vezes e tirar ferro melhor do que o pobre.")),
    (("The Colour of the Iron.", "A Cor do Ferro."), ("Take a piece out red, tongs on you.", "Tirar uma peça ao rubro, com a tenaz contigo.")),
    (("First Blows.", "Os Primeiros Golpes."), ("Forge a head with no more than {apprentice.cold_blows} cold blows.",
                                              "Forjar uma cabeça com {apprentice.cold_blows} golpes a frio, no máximo.")),
    (("The Quench.", "A Têmpera."), ("[Quench](quenching) a part at red.", "[Temperar](quenching) uma peça ao rubro.")),
    (("The Wheel.", "A Mó."), ("[Grind](grinding) an edge keen.", "[Afiar](grinding) um gume até ficar afiado.")),
    (("A Spear for the Militia.", "Uma Lança para a Milícia."),
     ("Make a whole spear and leave it, through your master, at the armoury.", "Fazer uma lança inteira e deixá-la, pelo teu mestre, no arsenal.")),
    (("The Journeyman's Road.", "A Estrada do Oficial."),
     ("Speak with a smith of another village, then make steel. Where there is none, your master sets the task at home.",
      "Falar com um ferreiro de outra vila, depois fazer aço. Onde não houver, o teu mestre dá a tarefa em casa.")),
    (("The Garrison's Order.", "A Encomenda da Guarnição."),
     ("{apprentice.order_spears} balanced spears of yours within {apprentice.order_days} days, or it begins again.",
      "{apprentice.order_spears} lanças tuas, de bom equilíbrio, em {apprentice.order_days} dias, ou recomeça.")),
    (("The Masterpiece.", "A Obra-Prima."),
     ("An arming sword of steel, balanced or better, all yours. He hands back what fails, as often as it takes.",
      "Uma espada de uma mão, de aço, de bom equilíbrio ou melhor, toda tua. Ele devolve a que falhar, as vezes que for preciso.")),
]:
    (title_en, title_pt), (text_en, text_pt) = task
    B.p((f"*{title_en}* {text_en}", f"*{title_pt}* {text_pt}"))

# ---- 15. help --------------------------------------------------------------------------------------
B.chapter("help", ("Troubles and Quick Reference", "Percalços e Consulta Rápida"))
B.page("troubles")
B.table([3, 5], [("Trouble", "Percalço"), ("Cause and cure", "Causa e remédio")], [
    [("The hammer does nothing", "O martelo não faz nada"),
     ("No pattern chosen, or the anvil is empty. Tongs in hand, click until the part you want shows.",
      "Sem molde escolhido, ou bigorna vazia. De tenaz na mão, clica até aparecer a peça que queres.")],
    [("The part I want never shows", "A peça que quero não aparece"),
     ("Not enough metal. Weld another red-hot piece of the same metal on, before the first blow.",
      "Metal a menos. Caldeia outro pedaço ao rubro do mesmo metal, antes do primeiro golpe.")],
    [("Blows leave flaws", "Os golpes deixam falhas"), ("The metal went cold. Reheat to red.", "O metal arrefeceu. Reaquece até ao rubro.")],
    [("My piece shattered", "A peça estilhaçou-se"), ("{anvil.shatter} cold blows. It is gone.", "{anvil.shatter} golpes a frio. Perdeu-se.")],
    [("My part cracked", "A peça rachou"),
     ("{anvil.crack} flaws, or a flawed part quenched white-hot. Start again and mind the colour.",
      "{anvil.crack} falhas, ou peça com falhas temperada ao branco. Recomeça e olha para a cor.")],
    [("The tub does nothing", "A tina não faz nada"),
     ("Dry tub; cold part (reheat); unshaped metal; or already quenched.", "Tina seca; peça fria (reaquece); metal ainda sem forma; ou já temperada.")],
    [("The wheel refuses", "A mó recusa"), ("The part is hot, or has no edge to take.", "A peça está quente, ou não leva gume.")],
    [("The bench refuses", "A bancada recusa"), ("Read [why](weapon/refused): most often the mass.", "Lê [porquê](weapon/refused): quase sempre a massa.")],
    [("I get burnt", "Queimo-me"), ("Carry tongs on you.", "Traz a tenaz contigo.")],
    [("Only poor iron comes out", "Só sai ferro pobre"), ("Work the [bellows](smelting/bellows).", "Dá ao [fole](smelting/bellows).")],
])
B.page("quick")
B.h(("Quick reference", "Consulta rápida"))
B.table([2, 5], [("Where", "Onde"), ("Do", "Faz")], [
    ["block.citymustgrow.bloomery", ("Ore and charcoal one for one (up to {bloomery.charge}), light, bellows with an empty hand. "
                                     "{bloomery.steel_share}% of the burn blown: steel.",
                                     "Minério e carvão um por um (até {bloomery.charge}), acende, fole de mão vazia. "
                                     "{bloomery.steel_share}% da queima soprada: aço.")],
    ["block.citymustgrow.forge", ("Charcoal, light, lay metal. Red at {heat.red}°, white at {heat.white}°.",
                                  "Carvão, acende, pousa o metal. Rubro aos {heat.red}°, branco aos {heat.white}°.")],
    ["block.citymustgrow.smiths_anvil", ("Lay, weld if needed, pattern with tongs, hammer while red or white.",
                                         "Pousa, caldeia se preciso, molde com a tenaz, martela ao rubro ou ao branco.")],
    ["block.citymustgrow.quench_tub", ("Water. Plunge at *red*, once.", "Água. Mergulha ao *rubro*, uma vez.")],
    ["block.citymustgrow.grinding_wheel", ("Cold, edged heads: {grind.from} to {grind.to} passes.",
                                           "Cabeças com gume, frias: {grind.from} a {grind.to} passagens.")],
    ["block.citymustgrow.armourers_bench", ("Head, guard, grip, pommel. Head counts {quality.head_weight} times.",
                                            "Cabeça, guarda, punho, pomo. A cabeça conta {quality.head_weight} vezes.")],
])
B.tip(("The best you can make alone today: a steel head, every blow hot, quenched at red, ground {grind.from} passes, on fittings "
       "forged the same way.",
       "O melhor que hoje fazes sozinho: cabeça de aço, todos os golpes a quente, temperada ao rubro, {grind.from} passagens na "
       "mó, com peças forjadas da mesma maneira."))

B.en["item.citymustgrow.guide_book"] = "Guide Book"
B.pt["item.citymustgrow.guide_book"] = "Livro-Guia"
for key, en, pt in (("unreadable", "This book's pages are missing.", "Faltam as páginas deste livro."),
                    ("previous", "Previous pages", "Páginas anteriores"), ("next", "Next pages", "Páginas seguintes"),
                    ("contents", "Contents", "Índice"), ("back", "Back to where you were", "Voltar aonde estavas")):
    B.en[f"citymustgrow.guide_book.{key}"] = en
    B.pt[f"citymustgrow.guide_book.{key}"] = pt

if __name__ == "__main__":
    B.write()
