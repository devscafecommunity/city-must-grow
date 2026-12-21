"""The shields: vanilla's own plate cut to another outline, and the files the game reads for them."""
import json
from pathlib import Path

import pytest

from itemsmith import shields, vanilla

ROOT = Path(__file__).resolve().parents[3]
ASSETS = ROOT / 'client-common/src/main/resources/assets/citymustgrow'
SHAPES = list(shields.SHAPES.values())


def _vanilla_colours():
    source = vanilla.texture(shields.SOURCE)
    return {source.getpixel((x, y)) for x in range(source.width) for y in range(source.height) if source.getpixel((x, y))[3]}


@pytest.mark.parametrize('shape', SHAPES, ids=lambda shape: shape.name)
def test_a_shield_is_made_of_vanillas_own_pixels(shape):
    img = shields.texture(shape)
    ours = {img.getpixel((x, y)) for x in range(img.width) for y in range(img.height) if img.getpixel((x, y))[3]}
    assert ours <= _vanilla_colours()


@pytest.mark.parametrize('shape', SHAPES, ids=lambda shape: shape.name)
def test_the_outline_is_whole_and_rimmed_in_iron(shape):
    assert all(0 < half <= shape.width // 2 for half in shape.halves)
    assert max(shape.halves) == shape.width // 2
    front = shields.plate(shape, shields.FRONT)
    for r in range(shape.height):
        first, last = shape.row(r)
        for c in range(shape.width):
            covered = first <= c < last
            assert (front.getpixel((c, r))[3] > 0) == covered
            if shape.edge(c, r):
                red, green, blue, _ = front.getpixel((c, r))
                assert max(red, green, blue) - min(red, green, blue) < 16, f'the rim at {(c, r)} should be iron'


@pytest.mark.parametrize('shape', SHAPES, ids=lambda shape: shape.name)
def test_the_boxes_cover_the_plate_exactly_and_stand_where_vanillas_does(shape):
    model = shields.model(shape)
    assert model['parent'] == 'minecraft:item/shield'
    plate = [box for box in model['elements'] if box['from'][2] == shields.INNER and box['to'][2] == shields.OUTER]
    area = sum((box['to'][0] - box['from'][0]) * (box['to'][1] - box['from'][1]) for box in plate)
    assert area == sum(2 * half for half in shape.halves)
    assert min(box['from'][0] for box in plate) == -shape.width / 2 and max(box['to'][0] for box in plate) == shape.width / 2
    assert max(box['to'][1] for box in plate) == shape.height / 2 and min(box['from'][1] for box in plate) == -shape.height / 2
    grip = model['elements'][-1]
    assert (tuple(grip['from']), tuple(grip['to'])) == shields.GRIP
    for box in model['elements']:
        for face in box['faces'].values():
            assert all(0 <= value <= 16 for value in face['uv'])


@pytest.mark.parametrize('shape', SHAPES, ids=lambda shape: shape.name)
def test_the_top_edge_is_where_vanillas_is_in_the_first_person(shape):
    ours = shields.model(shape)['display']
    theirs = vanilla.model('item/shield')['display']
    for hand in ('firstperson_righthand', 'firstperson_lefthand'):
        scale = theirs[hand]['scale'][1]
        assert ours[hand]['translation'][1] + shape.height / 2 * scale == theirs[hand]['translation'][1] + shields.PLATE[1] / 2 * scale
        assert ours[hand]['rotation'] == theirs[hand]['rotation'] and ours[hand]['scale'] == theirs[hand]['scale']


@pytest.mark.parametrize('shape', SHAPES, ids=lambda shape: shape.name)
def test_the_assets_in_the_mod_are_the_ones_the_tool_writes(shape):
    assert json.loads((ASSETS / f'models/item/{shape.name}.json').read_text()) == shields.model(shape)
    assert json.loads((ASSETS / f'models/item/{shape.name}_blocking.json').read_text()) == shields.blocking(shape)
    assert json.loads((ASSETS / f'items/{shape.name}.json').read_text()) == shields.item(shape)
    from PIL import Image
    shipped = Image.open(ASSETS / f'textures/item/shield/{shape.name}.png').convert('RGBA')
    assert list(shipped.getdata()) == list(shields.texture(shape).getdata())


def test_a_raised_shield_is_held_as_vanillas_raised_shield():
    for shape in SHAPES:
        raised = shields.blocking(shape)
        assert raised['parent'] == f'citymustgrow:item/{shape.name}'
        assert raised['display'] == vanilla.model('item/shield_blocking')['display']
        item = shields.item(shape)['model']
        assert item['property'] == 'minecraft:using_item'
        assert item['on_true']['model'].endswith('_blocking') and not item['on_false']['model'].endswith('_blocking')
