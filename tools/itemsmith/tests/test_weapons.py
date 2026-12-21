"""Weapons by parts: every part of the data pack has its layer, model and names; layers line up."""
import json
from pathlib import Path

from itemsmith import weapons

ROOT = Path(__file__).resolve().parents[3]
DATA = ROOT / 'common/src/main/resources/data/citymustgrow/citymustgrow'
ASSETS = ROOT / 'client-common/src/main/resources/assets/citymustgrow'
PACK = weapons.Pack(DATA)


def test_every_part_of_the_data_pack_has_a_drawing():
    assert sorted(PACK.parts) == sorted(weapons.PARTS)


def test_every_layer_has_its_texture_and_model_and_is_in_the_item_model():
    item = json.loads((ASSETS / 'items/weapon.json').read_text())
    assert item['model']['type'] == 'minecraft:composite'
    cases = {case['when'] for select in item['model']['models'] for case in select['cases']}
    layers = PACK.layers()
    assert len(layers) >= len(PACK.parts)
    for frame, slot, part in layers:
        assert (ASSETS / f'textures/item/weapon/{frame}/{part}.png').is_file(), (frame, part)
        assert (ASSETS / f'models/item/weapon/{frame}/{part}.json').is_file(), (frame, part)
        assert f'{frame}/{part}' in cases
    assert len(cases) == len(layers)


def test_every_name_is_worded_in_both_languages():
    pt = json.loads((ASSETS / 'lang/pt_pt.json').read_text())
    en = json.loads((ASSETS / 'lang/en_us.json').read_text())
    assert set(pt) == set(en)
    wanted = [f'citymustgrow.weapon.part.{p}' for p in PACK.parts]
    wanted += [f'citymustgrow.weapon.family.{f}' for f in PACK.families]
    wanted += [f'citymustgrow.weapon.material.{m}' for m in PACK.materials]
    wanted += [f'citymustgrow.weapon.quality.{q.stem}' for q in (DATA / 'weapon_quality').glob('*.json')]
    assert [key for key in wanted if key not in pt or key not in en] == []


def test_layers_are_drawn_on_their_frames_canvas_and_the_blade_runs_up_right_from_the_guard():
    for frame, slot, part in PACK.layers():
        img = weapons.layer(frame, part)
        assert img.size == (weapons.SIZES[frame],) * 2
        assert weapons.SIZES[frame] == (16 if slot != 'head' and frame in ('sword', 'longsword', 'dagger') else img.width)
        assert img.getbbox() is not None, (frame, part)
    blade = weapons.layer('sword', 'blade_type_xii')
    _, (gx, gy), (tx, ty) = weapons.FRAMES['sword']
    assert blade.getpixel((tx, ty))[3] == 255 and blade.getpixel((gx, gy))[3] == 0
    assert weapons.layer('sword', 'guard_straight_cross').getpixel((gx, gy))[3] == 255


def test_the_tint_colours_metal_and_leaves_the_grip():
    plain = weapons.compose('sword', {'head': 'blade_type_xii', 'guard': 'guard_straight_cross', 'grip': 'grip_leather',
                                      'pommel': 'pommel_wheel'}, 0xFFFFFF)
    bronze = weapons.compose('sword', {'head': 'blade_type_xii', 'guard': 'guard_straight_cross', 'grip': 'grip_leather',
                                       'pommel': 'pommel_wheel'}, PACK.tint('bronze'))
    assert plain.getpixel((13, 2)) != bronze.getpixel((13, 2))
    assert plain.getpixel((3, 12)) == bronze.getpixel((3, 12))


def test_a_head_on_a_shaft_sticks_out_to_the_cutting_side_and_layers_of_a_frame_line_up():
    # An axe is not a ball on a stick: its blade lies up-left of the haft, far more than its poll down-right.
    for part in ('axe_bearded', 'axe_broad', 'axe_dane', 'axe_bardiche'):
        frame = 'haft' if part in ('axe_bearded', 'axe_broad') else 'pole'
        img = weapons.layer(frame, part)
        _, (gx, gy), _ = weapons.FRAMES[frame]
        blade = sum(1 for x in range(img.width) for y in range(img.height)
                    if img.getpixel((x, y))[3] and (x - gx) + (y - gy) < -3)
        poll = sum(1 for x in range(img.width) for y in range(img.height)
                   if img.getpixel((x, y))[3] and (x - gx) + (y - gy) > 3)
        assert blade > 4 * max(1, poll), (part, blade, poll)
    # The shaft's top is where the head's socket sits, on every frame with a shaft.
    for frame in ('haft', 'pole', 'spear'):
        _, (gx, gy), _ = weapons.FRAMES[frame]
        shaft = weapons.layer(frame, {'haft': 'haft_short', 'pole': 'shaft_pole', 'spear': 'shaft_spear'}[frame])
        assert shaft.getpixel((gx, gy))[3] == 255


def test_the_assets_can_be_written_anywhere(tmp_path):
    assert weapons.write_assets(PACK, tmp_path) == len(PACK.layers())
    assert (tmp_path / 'items/weapon.json').is_file()
