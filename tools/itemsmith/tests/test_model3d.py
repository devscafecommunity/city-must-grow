"""The previewer reads the game's own models and holds them as the game's hand does."""
from pathlib import Path

from itemsmith import model3d, vanilla

ROOT = Path(__file__).resolve().parents[3]
ASSETS = model3d.Assets(ROOT / 'client-common/src/main/resources/assets/citymustgrow')


def _box(cells):
    points = [corner for corners, _ in cells for corner in corners]
    return [(min(p[i] for p in points), max(p[i] for p in points)) for i in range(3)]


def test_a_model_folds_its_parents_in_up_into_vanillas():
    raised = ASSETS.resolved('citymustgrow:item/tower_shield_blocking')
    assert raised['elements'] and raised['textures']['shield'] == 'citymustgrow:item/shield/tower_shield'
    assert raised['display']['thirdperson_righthand'] == vanilla.model('item/shield_blocking')['display']['thirdperson_righthand']
    assert raised['display']['ground'] == vanilla.model('item/shield')['display']['ground']
    assert ASSETS.resolved('minecraft:item/iron_sword')['flat']


def test_a_flat_sprite_is_a_sheet_one_sixteenth_thick():
    (x0, x1), (y0, y1), (z0, z1) = _box(model3d.quads(ASSETS, 'minecraft:item/iron_sword'))
    assert (z0, z1) == model3d.SHEET
    assert 0 <= x0 < x1 <= 16 and 0 <= y0 < y1 <= 16


def test_the_shield_lies_against_the_outside_of_the_arm_that_holds_it():
    # The arm is the box x 4..8 (left) or -8..-4 (right), y 12..24, z -2..2 of the mannequin.
    left = _box(model3d.held(ASSETS, 'citymustgrow:item/tower_shield', 'left'))
    right = _box(model3d.held(ASSETS, 'citymustgrow:item/tower_shield', 'right'))
    # The plate stands outside the arm; the handle reaches back into the hand that holds it.
    assert left[0][0] < 8 < left[0][1] and right[0][0] < -8 < right[0][1], f'each shield should straddle its arm\'s outer side: {left[0]}, {right[0]}'
    assert left[0][1] == 10 and right[0][0] == -10, f'the plate should be two pixels off the arm, at x {left[0]} and {right[0]}'
    for (x0, x1), (y0, y1), (z0, z1) in (left, right):
        assert 12 <= (y0 + y1) / 2 <= 24, 'the shield should hang at the arm, between hand and shoulder'
        assert z1 - z0 > y1 - y0, 'at rest the plate lies along the body, its long side front to back (as vanilla holds it)'


def test_a_left_hand_mirrors_the_right():
    left = _box(model3d.held(ASSETS, 'minecraft:item/iron_sword', 'left'))
    right = _box(model3d.held(ASSETS, 'minecraft:item/iron_sword', 'right'))
    assert abs(left[0][0] + right[0][1]) < 1e-6 and abs(left[0][1] + right[0][0]) < 1e-6
    assert all(abs(a - b) < 1e-6 for a, b in zip(left[1] + left[2], right[1] + right[2]))


def test_the_views_are_drawn():
    strip = model3d.on_character(ASSETS, 'minecraft:item/iron_sword', 'citymustgrow:item/kite_shield', yaws=(30,), scale=3)
    assert strip.size == (56 * 3, 56 * 3)
    colours = strip.getcolors(maxcolors=100000)
    assert len(colours) > 20, 'the mannequin, the sword and the shield should all be painted'
