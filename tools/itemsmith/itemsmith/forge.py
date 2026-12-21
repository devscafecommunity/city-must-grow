"""The forge's assets (decision forja-e-armas, phase 2): the icons of the tools and of metal on its
way, the stations' block models (built from vanilla textures only), blockstates, item models, loot
tables, recipes and the tag that lets a pickaxe or an axe take them. Run:

    python -B -m itemsmith.forge <assets_dir> <data_dir> [--sheet out.png]

where ``assets_dir`` is ``client-common/src/main/resources/assets/citymustgrow`` and ``data_dir``
``common/src/main/resources/data``.
"""
import json
import sys
from pathlib import Path

from PIL import Image

NS = 'citymustgrow'
STATIONS = ('bloomery', 'forge', 'smiths_anvil', 'quench_tub', 'grinding_wheel', 'armourers_bench')
AXE = ('quench_tub', 'armourers_bench')

OUT = (30, 26, 24, 255)
WOOD = (134, 96, 58, 255)
WOOD_D = (98, 68, 40, 255)
STEEL = (196, 200, 206, 255)
STEEL_L = (232, 235, 240, 255)
STEEL_D = (120, 124, 132, 255)
IRON = (84, 86, 94, 255)
IRON_L = (128, 131, 140, 255)


def _draw(rows, palette):
    img = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
    for y, row in enumerate(rows):
        for x, key in enumerate(row):
            if key != '.':
                img.putpixel((x, y), palette[key])
    return img


def hammer():
    """A smith's hammer: a heavy square head across a wooden handle, drawn on the diagonal."""
    return _draw([
        '................',
        '.........oo.....',
        '........oLSo....',
        '.......oLSSSo...',
        '......oLSSSSDo..',
        '.....oLSSSSDDo..',
        '......oSSSDDo...',
        '.....oWoSDDo....',
        '....oWwo.oo.....',
        '...oWwo.........',
        '..oWwo..........',
        '.oWwo...........',
        'oWwo............',
        'owo.............',
        '.o..............',
        '................',
    ], {'o': OUT, 'L': STEEL_L, 'S': STEEL, 'D': STEEL_D, 'W': WOOD, 'w': WOOD_D})


def tongs():
    """Smith's tongs seen flat: two reins crossing at a rivet, the jaws closing above it."""
    return _draw([
        '................',
        '......oo..oo....',
        '.....oIo..oIo...',
        '.....oIo..oIo...',
        '.....oIIooIIo...',
        '......oIIIIo....',
        '.......oLLo.....',
        '......oIIIIo....',
        '.....oIIooIIo...',
        '....oIIo..oIIo..',
        '...oIIo....oIIo.',
        '...oIo......oIo.',
        '..oIIo......oIIo',
        '..oIo........oIo',
        '..oo..........oo',
        '................',
    ], {'o': OUT, 'I': IRON, 'L': IRON_L})


def bloom():
    """A bloom: a rough spongy lump of iron and slag. Light greys, so the metal's tint and its heat show."""
    return _draw([
        '................',
        '................',
        '.....oooo.......',
        '....oLSSSoo.....',
        '...oLSDSSSSo....',
        '..oLSSSSDSSSo...',
        '..oSSDSSSSSDo...',
        '.oSSSSSSDSSSDo..',
        '.oSDSSSSSSSDDo..',
        '.oSSSSDSSSDSDo..',
        '..oSSSSSSDDDo...',
        '..oDSSDSDDDo....',
        '...oDDDDDDo.....',
        '....oooooo......',
        '................',
        '................',
    ], {'o': OUT, 'L': STEEL_L, 'S': STEEL, 'D': STEEL_D})


def workpiece():
    """A workpiece: a drawn-out bar of metal on the diagonal. Light greys, tinted like the bloom."""
    return _draw([
        '................',
        '............oo..',
        '...........oLSo.',
        '..........oLSSDo',
        '.........oLSSDo.',
        '........oLSSDo..',
        '.......oLSSDo...',
        '......oLSSDo....',
        '.....oLSSDo.....',
        '....oLSSDo......',
        '...oLSSDo.......',
        '..oLSSDo........',
        '.oLSSDo.........',
        '.oSDDo..........',
        '..ooo...........',
        '................',
    ], {'o': OUT, 'L': STEEL_L, 'S': STEEL, 'D': STEEL_D})


ICONS = {'smiths_hammer': hammer, 'smiths_tongs': tongs, 'iron_bloom': bloom, 'workpiece': workpiece}
TINTED = ('iron_bloom', 'workpiece')


def box(start, end, texture, top=None, only=None):
    faces = {}
    for face in ('north', 'south', 'east', 'west', 'up', 'down'):
        if only and face not in only:
            continue
        faces[face] = {'texture': '#' + (top if top and face == 'up' else texture)}
    return {'from': list(start), 'to': list(end), 'faces': faces}


def models():
    """Every station model: name -> (textures, elements)."""
    made = {}
    kiln = {'particle': 'minecraft:block/terracotta', 'wall': 'minecraft:block/terracotta', 'base': 'minecraft:block/bricks',
            'wood': 'minecraft:block/spruce_planks', 'hide': 'minecraft:block/brown_wool', 'dark': 'minecraft:block/coal_block',
            'fire': 'minecraft:block/magma', 'iron': 'minecraft:block/raw_iron_block'}

    def bloomery(top, mouth):
        return [box((1, 0, 1), (15, 9, 15), 'base'), box((3, 9, 3), (13, 16, 13), 'wall', top=top),
                box((6, 1, 0.5), (10, 5, 1), mouth, only=('north', 'east', 'west', 'up', 'down')),
                box((15, 2, 5), (16, 7, 11), 'wood'), box((15.5, 3, 6), (16, 6, 10), 'hide', only=('east',))]
    made['bloomery'] = (kiln, bloomery('dark', 'dark'))
    made['bloomery_lit'] = (kiln, bloomery('fire', 'fire'))
    made['bloomery_full'] = (kiln, bloomery('iron', 'dark'))

    hearth = {'particle': 'minecraft:block/stone_bricks', 'stone': 'minecraft:block/stone_bricks', 'coal': 'minecraft:block/coal_block',
              'fire': 'minecraft:block/magma', 'bar': 'minecraft:block/iron_block', 'glow': 'minecraft:block/shroomlight'}

    def forge(bed, bar):
        parts = [box((0, 0, 0), (16, 10, 16), 'stone'), box((0, 10, 0), (16, 13, 2), 'stone'), box((0, 10, 14), (16, 13, 16), 'stone'),
                 box((0, 10, 2), (2, 13, 14), 'stone'), box((14, 10, 2), (16, 13, 14), 'stone'), box((2, 10, 2), (14, 11, 14), bed)]
        if bar:
            parts.append(box((4, 11, 7), (12, 12, 9), bar))
        return parts
    made['forge'] = (hearth, forge('coal', None))
    made['forge_lit'] = (hearth, forge('fire', None))
    made['forge_holding'] = (hearth, forge('coal', 'bar'))
    made['forge_lit_holding'] = (hearth, forge('fire', 'glow'))

    iron = {'particle': 'minecraft:block/anvil', 'iron': 'minecraft:block/anvil', 'face': 'minecraft:block/anvil_top',
            'log': 'minecraft:block/oak_log', 'ring': 'minecraft:block/oak_log_top', 'bar': 'minecraft:block/iron_block'}

    def anvil(bar):
        parts = [box((3, 0, 3), (13, 6, 13), 'log', top='ring'), box((4, 6, 3), (12, 9, 13), 'iron'),
                 box((3, 9, 0), (13, 13, 16), 'iron', top='face')]
        if bar:
            parts.append(box((6, 13, 4), (10, 14, 12), 'bar'))
        return parts
    made['smiths_anvil'] = (iron, anvil(False))
    made['smiths_anvil_holding'] = (iron, anvil(True))

    tub = {'particle': 'minecraft:block/spruce_planks', 'wood': 'minecraft:block/spruce_planks', 'hoop': 'minecraft:block/iron_block',
           'water': 'minecraft:block/light_blue_concrete'}

    def quench(water):
        parts = [box((1, 0, 1), (15, 2, 15), 'wood'), box((1, 2, 1), (15, 11, 3), 'wood'), box((1, 2, 13), (15, 11, 15), 'wood'),
                 box((1, 2, 3), (3, 11, 13), 'wood'), box((13, 2, 3), (15, 11, 13), 'wood'),
                 box((0.5, 7, 0.5), (15.5, 8, 15.5), 'hoop', only=('north', 'south', 'east', 'west'))]
        if water:
            parts.append(box((3, 2, 3), (13, 9, 13), 'water', only=('up',)))
        return parts
    made['quench_tub'] = (tub, quench(False))
    made['quench_tub_filled'] = (tub, quench(True))

    made['grinding_wheel'] = ({'particle': 'minecraft:block/smooth_stone', 'stone': 'minecraft:block/smooth_stone',
                               'log': 'minecraft:block/spruce_log', 'iron': 'minecraft:block/iron_block'},
                              [box((2, 0, 6), (4, 10, 10), 'log'), box((12, 0, 6), (14, 10, 10), 'log'),
                               box((5, 3, 4), (11, 15, 12), 'stone'), box((5, 5, 2), (11, 13, 14), 'stone'),
                               box((3, 8, 7), (13, 10, 9), 'iron')])
    made['armourers_bench'] = ({'particle': 'minecraft:block/spruce_planks', 'wood': 'minecraft:block/spruce_planks',
                                'log': 'minecraft:block/spruce_log', 'iron': 'minecraft:block/iron_block', 'dark': 'minecraft:block/anvil'},
                               [box((0, 12, 0), (16, 15, 16), 'wood'), box((1, 0, 1), (3, 12, 3), 'log'), box((13, 0, 1), (15, 12, 3), 'log'),
                                box((1, 0, 13), (3, 12, 15), 'log'), box((13, 0, 13), (15, 12, 15), 'log'),
                                box((2, 4, 2), (14, 5, 14), 'wood'), box((3, 15, 3), (5, 16, 13), 'iron'), box((9, 15, 4), (13, 16, 7), 'dark')])
    return made


BLOCKSTATES = {
    'bloomery': {'lit=false,holding=false': 'bloomery', 'lit=false,holding=true': 'bloomery_full',
                 'lit=true,holding=false': 'bloomery_lit', 'lit=true,holding=true': 'bloomery_lit'},
    'forge': {'lit=false,holding=false': 'forge', 'lit=false,holding=true': 'forge_holding',
              'lit=true,holding=false': 'forge_lit', 'lit=true,holding=true': 'forge_lit_holding'},
    'smiths_anvil': {'holding=false': 'smiths_anvil', 'holding=true': 'smiths_anvil_holding'},
    'quench_tub': {'holding=false': 'quench_tub', 'holding=true': 'quench_tub_filled'},
    'grinding_wheel': {'': 'grinding_wheel'},
    'armourers_bench': {'': 'armourers_bench'},
}

RECIPES = {
    'bloomery': (['TTT', 'T T', 'TCT'], {'T': 'minecraft:terracotta', 'C': 'minecraft:charcoal'}),
    'forge': (['S S', 'SCS', 'SSS'], {'S': 'minecraft:stone_bricks', 'C': 'minecraft:campfire'}),
    'smiths_anvil': ([' B ', ' I ', ' L '], {'B': 'minecraft:iron_block', 'I': 'minecraft:iron_ingot', 'L': '#minecraft:logs'}),
    'quench_tub': (['P P', 'PIP', 'PPP'], {'P': '#minecraft:planks', 'I': 'minecraft:iron_ingot'}),
    'grinding_wheel': ([' S ', 'SIS', 'L L'], {'S': 'minecraft:stone', 'I': 'minecraft:iron_ingot', 'L': '#minecraft:logs'}),
    'armourers_bench': (['IL', 'PP', 'PP'], {'I': 'minecraft:iron_ingot', 'L': 'minecraft:leather', 'P': '#minecraft:planks'}),
    'smiths_hammer': (['II', 'IS', ' S'], {'I': 'minecraft:iron_ingot', 'S': 'minecraft:stick'}),
    'smiths_tongs': (['I I', ' I ', 'S S'], {'I': 'minecraft:iron_ingot', 'S': 'minecraft:stick'}),
}

STICK, PLANKS = 'minecraft:stick', '#minecraft:planks'
# The parts of wood and leather, made by plain recipes (decision forja-e-armas, section 4).
CRAFTED = {
    'grip_cord': [STICK, 'minecraft:string'],
    'grip_dagger_horn': [STICK, 'minecraft:bone'],
    'grip_dagger': [STICK, 'minecraft:rabbit_hide'],
    'grip_hand_and_half': [STICK, 'minecraft:leather', 'minecraft:string'],
    'grip_leather': [STICK, 'minecraft:leather'],
    'grip_long_scales': [STICK, PLANKS, PLANKS],
    'grip_scales': [STICK, PLANKS],
    'grip_two_hand': [STICK, 'minecraft:leather', 'minecraft:leather'],
    'grip_waisted': [STICK, 'minecraft:leather', 'minecraft:rabbit_hide'],
    'haft_horseman': [STICK, STICK, 'minecraft:leather'],
    'haft_langets': [STICK, STICK, 'minecraft:iron_nugget'],
    'haft_long': [STICK, STICK, PLANKS],
    'haft_long_langets': [STICK, STICK, PLANKS, 'minecraft:iron_nugget'],
    'haft_short': [STICK, STICK],
    'shaft_long_pike': [STICK, STICK, STICK, STICK, PLANKS],
    'shaft_pike': [STICK, STICK, STICK, STICK],
    'shaft_pole': [STICK, STICK, STICK],
    'shaft_pole_langets': [STICK, STICK, STICK, 'minecraft:iron_nugget'],
    'shaft_short_spear': [STICK, STICK, STICK, 'minecraft:string'],
    'shaft_spear': [STICK, STICK, STICK, 'minecraft:leather'],
}


def _write(path, data):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(data, indent=2) + '\n')


def frames(data):
    """part id -> the frame its icon is drawn on: that of the first family (by id) it fits."""
    pack = Path(data) / NS / NS
    families = {path.stem: json.loads(path.read_text()) for path in sorted((pack / 'weapon_family').glob('*.json'))}
    found = {}
    for path in sorted((pack / 'weapon_part').glob('*/*.json')):
        part = json.loads(path.read_text())
        for name, family in families.items():
            if part['slot'] in family['slots'] and (not part.get('families') or name in part['families']):
                found[path.stem] = (family['frame'], part['slot'])
                break
    return found


def write_assets(assets, data):
    assets, data = Path(assets), Path(data)
    for name, draw in ICONS.items():
        texture = assets / 'textures' / 'item' / f'{name}.png'
        texture.parent.mkdir(parents=True, exist_ok=True)
        draw().save(texture)
        _write(assets / 'models' / 'item' / f'{name}.json',
               {'parent': 'minecraft:item/' + ('generated' if name in TINTED else 'handheld'), 'textures': {'layer0': f'{NS}:item/{name}'}})
        leaf = {'type': 'minecraft:model', 'model': f'{NS}:item/{name}'}
        if name in TINTED:
            leaf['tints'] = [{'type': 'minecraft:custom_model_data', 'index': 0, 'default': -1}]
        _write(assets / 'items' / f'{name}.json', {'model': leaf})
    for name, (textures, elements) in models().items():
        _write(assets / 'models' / 'block' / f'{name}.json', {'parent': 'minecraft:block/block', 'textures': textures, 'elements': elements})
    for name in STATIONS:
        variants = {}
        states = BLOCKSTATES[name]
        if len(states) == 2:
            for lit in ('false', 'true'):
                for holding, model in states.items():
                    variants[f'{holding},lit={lit}'] = {'model': f'{NS}:block/{model}'}
        else:
            variants = {state: {'model': f'{NS}:block/{model}'} for state, model in states.items()}
        _write(assets / 'blockstates' / f'{name}.json', {'variants': variants})
        _write(assets / 'items' / f'{name}.json', {'model': {'type': 'minecraft:model', 'model': f'{NS}:block/{name}'}})
        _write(data / NS / 'loot_table' / 'blocks' / f'{name}.json', {'type': 'minecraft:block', 'pools': [{
            'rolls': 1, 'entries': [{'type': 'minecraft:item', 'name': f'{NS}:{name}'}],
            'conditions': [{'condition': 'minecraft:survives_explosion'}]}]})
    for name, (pattern, key) in RECIPES.items():
        _write(data / NS / 'recipe' / f'{name}.json', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern,
                                                        'key': key, 'result': {'id': f'{NS}:{name}', 'count': 1}})
    where = frames(data)
    for part, ingredients in CRAFTED.items():
        frame = where[part][0]
        _write(data / NS / 'recipe' / 'part' / f'{part}.json', {
            'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': ingredients,
            'result': {'id': f'{NS}:weapon_part', 'count': 1, 'components': {
                f'{NS}:piece': {'part': part},
                'minecraft:custom_model_data': {'strings': [f'{frame}/{part}'], 'colors': [-1]}}}})
    cases = []
    for part, (frame, slot) in sorted(where.items()):
        leaf = {'type': 'minecraft:model', 'model': f'{NS}:item/weapon/{frame}/{part}'}
        if slot != 'grip':
            leaf['tints'] = [{'type': 'minecraft:custom_model_data', 'index': 0, 'default': -1}]
        cases.append({'when': f'{frame}/{part}', 'model': leaf})
    _write(assets / 'items' / 'weapon_part.json', {'model': {
        'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0, 'cases': cases,
        'fallback': {'type': 'minecraft:model', 'model': f'{NS}:item/workpiece'}}})
    for tool, names in (('pickaxe', [n for n in STATIONS if n not in AXE]), ('axe', list(AXE))):
        tag = data / 'minecraft' / 'tags' / 'block' / 'mineable' / f'{tool}.json'
        values = json.loads(tag.read_text())['values']
        for name in names:
            if f'{NS}:{name}' not in values:
                values.append(f'{NS}:{name}')
        tag.write_text(json.dumps({'values': values}) + '\n')
    return len(where)


def sheet(scale=12):
    out = Image.new('RGBA', (len(ICONS) * 18 * scale, 18 * scale), (70, 66, 60, 255))
    for index, draw in enumerate(ICONS.values()):
        icon = draw().resize((16 * scale, 16 * scale), Image.NEAREST)
        out.alpha_composite(icon, (index * 18 * scale + scale, scale))
    return out


if __name__ == '__main__':
    count = write_assets(sys.argv[1], sys.argv[2])
    if '--sheet' in sys.argv:
        sheet().save(sys.argv[sys.argv.index('--sheet') + 1])
    print(f'forge assets written; {count} part icons')
