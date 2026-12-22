"""Weapons by parts: every part of the data pack has its layer, model and names; layers line up."""
import json
from pathlib import Path

import pytest
from PIL import Image

from itemsmith import vanilla, weapons

ROOT = Path(__file__).resolve().parents[3]
DATA = ROOT / 'common/src/main/resources/data/citymustgrow/citymustgrow'
ASSETS = ROOT / 'client-common/src/main/resources/assets/citymustgrow'
PACK = weapons.Pack(DATA)


def test_every_part_of_the_data_pack_has_a_drawing():
    assert sorted(PACK.parts) == sorted(weapons.PARTS)


def test_every_layer_has_its_texture_and_model_and_is_in_the_item_model():
    item = json.loads((ASSETS / 'items/weapon.json').read_text())['model']
    shown = [item['cases'][0]['model'], item['fallback']]
    layers = PACK.layers()
    assert len(layers) >= len(PACK.parts)
    for composite in shown:
        cases = {case['when']: case['model']['model'] for select in composite['models'] for case in select['cases']}
        assert len(cases) == len(layers)
        for frame, _, part in layers:
            model = cases[f'{frame}/{part}'].split(':')[1]
            assert (ASSETS / f'models/{model}.json').is_file(), model
            assert (ASSETS / f'textures/{model}.png').is_file(), model


def test_every_name_is_worded_in_both_languages():
    pt = json.loads((ASSETS / 'lang/pt_pt.json').read_text())
    en = json.loads((ASSETS / 'lang/en_us.json').read_text())
    assert set(pt) == set(en)
    wanted = [f'citymustgrow.weapon.part.{p}' for p in PACK.parts]
    wanted += [f'citymustgrow.weapon.family.{f}' for f in PACK.families]
    wanted += [f'citymustgrow.weapon.material.{m}' for m in PACK.materials]
    wanted += [f'citymustgrow.weapon.quality.{q.stem}' for q in (DATA / 'weapon_quality').glob('*.json')]
    assert [key for key in wanted if key not in pt or key not in en] == []


LAYERS = PACK.layers()
SWORD = {'head': 'blade_type_xviii', 'guard': 'guard_straight_cross', 'grip': 'grip_leather', 'pommel': 'pommel_wheel'}
# What the paint may be made of: the vanilla textures its colours are taken from.
SOURCES = ('item/iron_sword', 'item/stick', 'item/leather', 'item/lead', 'item/charcoal', 'block/birch_planks', 'block/dark_oak_planks')


def _colours(img):
    return {colour[:3] for _, colour in img.getcolors(img.width * img.height) if colour[3] > 0}


def test_every_icon_is_sixteen_pixels_and_what_is_long_is_longer_in_the_hand():
    for name, _, part in LAYERS:
        assert weapons.layer(name, part).size == (16, 16), (name, part)
        assert weapons.layer(name, part, held=True).size == (weapons.HELD[name],) * 2
        assert weapons.layer(name, part).getbbox() is not None, (name, part)
    assert {name: weapons.HELD[name] for name in ('sword', 'dagger', 'haft')} == {'sword': 16, 'dagger': 16, 'haft': 16}
    assert weapons.HELD['spear'] == weapons.HELD['pole'] == vanilla.texture('item/iron_spear_in_hand').width
    assert 16 < weapons.HELD['longsword'] < weapons.HELD['spear']


def test_a_part_is_painted_with_vanillas_own_colours_only():
    allowed = set().union(*(_colours(vanilla.texture(source)) for source in SOURCES))
    for name, _, part in LAYERS:
        for held in (False, True):
            strange = _colours(weapons.layer(name, part, held)) - allowed
            assert not strange, (name, part, held, sorted(strange))


def test_a_blade_is_vanillas_blade_across():
    # Across vanilla's iron sword: the lighter outline, the bright edge, the middle, the lower edge, the darker outline.
    theirs = [vanilla.texture('item/iron_sword').getpixel((x, 4))[:3] for x in range(9, 14)]
    ours = weapons.layer('sword', 'blade_type_xviii')
    assert [ours.getpixel((x, 5))[:3] for x in range(8, 13)] == theirs
    assert ours.getpixel((13, 5))[3] == 0 and ours.getpixel((7, 5))[3] == 0


def test_a_shaft_is_vanillas_stick_across():
    stick = vanilla.texture('item/stick')
    theirs = [stick.getpixel((x, 7))[:3] for x in range(8, 11)]
    ours = weapons.layer('haft', 'haft_short')
    row = [ours.getpixel((x, 9))[:3] for x in range(16) if ours.getpixel((x, 9))[3]]
    assert len(row) == 3 and row[0] == theirs[0] and row[2] == theirs[2] and row[1] in _colours(stick)


def test_every_part_has_its_whole_outline_on_its_canvas():
    for name, _, part in LAYERS:
        for held in (False, True):
            f = weapons.frame(name, held)
            outside = [cell for cell in weapons.PARTS[part](f) if not (1 <= cell[0] <= f.size - 2 and 1 <= cell[1] <= f.size - 2)]
            assert not outside, (name, part, f.size, outside)


def test_the_hand_closes_where_the_games_own_models_put_it():
    # Vanilla's spear model puts this cell of its 32-pixel sprite in the palm (the shipped-assets test in
    # the mod's build holds the same cell); its handheld closes on the sword's grip whatever is drawn.
    assert weapons.hand_cell('pole') == weapons.hand_cell('spear') == (17, 18)
    assert weapons.hand_cell('haft') == weapons.hand_cell('sword') == (4, 12)


def test_what_is_held_as_a_spear_is_held_by_its_bare_shaft_and_its_head_is_the_shorter_part():
    def along(img):
        cells = [(x + y) // 2 for x in range(img.width) for y in range(img.height) if img.getpixel((x, y))[3]]
        return min(cells), max(cells)

    for name, slot, part in LAYERS:
        if name not in weapons.SPEAR_HELD:
            continue
        img = weapons.layer(name, part, held=True)
        hx, hy = weapons.hand_cell(name)
        in_hand = sum(1 for x in range(hx - 2, hx + 3) for y in range(hy - 2, hy + 3) if img.getpixel((x, y))[3])
        assert (in_hand > 0) == (slot == 'grip'), (name, part, in_hand)
        if slot == 'head':
            tip, foot = along(img)
            butt = weapons.frame(name, held=True).size - 2
            assert foot - tip + 1 < butt - foot, (name, part, 'the head is as long as the shaft left bare under it')


def test_the_outline_is_lighter_up_and_left_and_darker_down_and_right():
    img = weapons.paint({(x, y): 'blade' for x in range(4, 9) for y in range(4, 9)}, 16)
    iron = weapons._paints()['blade']
    assert img.getpixel((3, 6))[:3] == iron.light and img.getpixel((6, 3))[:3] == iron.light
    assert img.getpixel((9, 6))[:3] == iron.dark and img.getpixel((6, 9))[:3] == iron.dark
    assert img.getpixel((4, 4))[:3] == iron.by_light and img.getpixel((8, 8))[:3] == iron.by_dark
    assert img.getpixel((6, 6))[:3] == iron.within


def test_the_tint_colours_metal_and_leaves_the_grip():
    plain = weapons.compose('sword', SWORD, 0xFFFFFF)
    bronze = weapons.compose('sword', SWORD, PACK.tint('bronze'))
    assert plain.getpixel((13, 2)) != bronze.getpixel((13, 2))
    assert plain.getpixel((3, 12)) == bronze.getpixel((3, 12))
    # Steel is vanilla's iron: its bright edge stays bright.
    assert min(weapons.compose('sword', SWORD, PACK.tint('steel')).getpixel((9, 5))[:3]) >= 240


def test_a_head_on_a_shaft_sticks_out_to_the_cutting_side_and_layers_of_a_frame_line_up():
    # An axe is not a ball on a stick: its blade lies up-left of the haft, far more than its poll down-right.
    for part in ('axe_bearded', 'axe_broad', 'axe_dane', 'axe_bardiche'):
        name = 'haft' if part in ('axe_bearded', 'axe_broad') else 'pole'
        for held in (False, True):
            f = weapons.frame(name, held)
            img = weapons.paint(weapons.PARTS[part](f), f.size)
            gx, gy = f.guard
            blade = sum(1 for x in range(img.width) for y in range(img.height) if img.getpixel((x, y))[3] and (x - gx) + (y - gy) < -3)
            poll = sum(1 for x in range(img.width) for y in range(img.height) if img.getpixel((x, y))[3] and (x - gx) + (y - gy) > 3)
            assert blade > 3 * max(1, poll), (part, f.size, blade, poll)
    # The shaft's top is where the head's socket sits, on every frame with a shaft.
    for name, shaft in (('haft', 'haft_short'), ('pole', 'shaft_pole'), ('spear', 'shaft_spear')):
        for held in (False, True):
            f = weapons.frame(name, held)
            assert f.guard in weapons.PARTS[shaft](f)


def test_what_vanillas_spear_model_holds_is_turned_as_vanillas_spear_is():
    # Vanilla's held spear has its head up and to the left; its icon, up and to the right.
    theirs = vanilla.texture('item/iron_spear_in_hand')
    assert theirs.getpixel((1, 1))[3] and not theirs.getpixel((30, 1))[3]
    for name, head in (('spear', 'spear_leaf'), ('pole', 'halberd_head')):
        held = weapons.layer(name, head, held=True)
        icon = weapons.layer(name, head)
        assert held.getbbox()[0] < held.width // 2 and icon.getbbox()[2] > icon.width // 2, (name, head)
        unturned = weapons.paint(weapons.PARTS[head](weapons.frame(name, True)), weapons.HELD[name])
        assert held.tobytes() == unturned.transpose(Image.Transpose.FLIP_LEFT_RIGHT).tobytes()
    assert weapons.layer('longsword', 'blade_type_xv', held=True).getbbox()[2] > 12


def test_the_item_shows_the_icon_where_an_icon_is_shown_and_the_held_sprite_in_the_hand():
    item = weapons.item(PACK)['model']
    assert item['property'] == 'minecraft:display_context'
    assert item['cases'][0]['when'] == ['gui', 'ground', 'fixed', 'on_shelf'] == _vanilla_spear_item()['cases'][0]['when']
    icon, held = item['cases'][0]['model'], item['fallback']
    for composite in (icon, held):
        assert composite['type'] == 'minecraft:composite' and len(composite['models']) == len(weapons.SLOTS)
    models = {case['when']: case['model']['model'] for select in held['models'] for case in select['cases']}
    icons = {case['when']: case['model']['model'] for select in icon['models'] for case in select['cases']}
    assert set(models) == set(icons) == {f'{name}/{part}' for name, _, part in LAYERS}
    for name, _, part in LAYERS:
        long = weapons.HELD[name] != 16
        assert icons[f'{name}/{part}'] == f'citymustgrow:item/weapon/{name}/{part}'
        assert models[f'{name}/{part}'] == icons[f'{name}/{part}'] + ('_in_hand' if long else '')


def _vanilla_spear_item():
    import json as _json
    import zipfile
    with zipfile.ZipFile(vanilla.jar_path()).open('assets/minecraft/items/iron_spear.json') as file:
        return _json.loads(file.read())['model']


def test_the_long_sword_is_held_as_the_sword_is_at_the_same_grain():
    ours = weapons.stretched('longsword')['display']
    theirs = vanilla.model('item/handheld')['display']
    factor = weapons.HELD['longsword'] / 16
    for hand, place in theirs.items():
        assert ours[hand]['rotation'] == place['rotation']
        assert ours[hand]['scale'] == [round(place['scale'][0] * factor, 4), round(place['scale'][1] * factor, 4), place['scale'][2]]
        # The grip is where the sword's grip is: the move makes up for the bigger sprite.
        from itemsmith import model3d
        left = 'left' in hand
        assert all(abs(a - b) < 0.01 for a, b in zip(model3d.displayed(weapons._hand('sword', 16), place, left),
                                                      model3d.displayed(weapons._hand('longsword', weapons.HELD['longsword']), ours[hand], left)))


@pytest.mark.parametrize('name,part', [(name, part) for name, _, part in LAYERS], ids=lambda value: value)
def test_the_assets_in_the_mod_are_the_ones_the_tool_writes(name, part):
    for held in {False, weapons.HELD[name] != 16}:
        suffix = '_in_hand' if held else ''
        shipped = Image.open(ASSETS / f'textures/item/weapon/{name}/{part}{suffix}.png').convert('RGBA')
        assert shipped.tobytes() == weapons.layer(name, part, held).tobytes(), (name, part, held)
    for model, content in weapons._layer_models(name, part).items():
        assert json.loads((ASSETS / 'models' / f"{model.split(':')[1]}.json").read_text()) == content


def test_the_item_model_in_the_mod_is_the_one_the_tool_writes():
    assert json.loads((ASSETS / 'items/weapon.json').read_text()) == weapons.item(PACK)
    assert json.loads((ASSETS / 'models/item/weapon/longsword_in_hand.json').read_text()) == weapons.stretched('longsword')


def test_the_assets_can_be_written_anywhere(tmp_path):
    assert weapons.write_assets(PACK, tmp_path) == len(LAYERS)
    assert (tmp_path / 'items/weapon.json').is_file()
    assert (tmp_path / 'textures/item/weapon/spear/spear_leaf_in_hand.png').is_file()
    assert not (tmp_path / 'textures/item/weapon/sword/blade_type_xii_in_hand.png').exists()
