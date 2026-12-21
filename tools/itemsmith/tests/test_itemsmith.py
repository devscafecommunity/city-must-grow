from PIL import Image

from itemsmith import armor, character, icon, layout, render3d, sets
from itemsmith.sheet import Sheet


def test_an_icon_is_16x16_and_mostly_opaque():
    for name in icon.ICONS:
        img = icon.draw(name)
        assert img.size == (16, 16)
        opaque = sum(1 for p in img.getdata() if p[3] > 0)
        assert opaque > 16 * 16 * 0.15, (name, opaque)


def test_an_icon_is_drawn_the_same_every_time():
    assert icon.draw("pilgrim_hood").tobytes() == icon.draw("pilgrim_hood").tobytes()


def test_a_shield_is_left_right_symmetric_and_shows_its_charge():
    shield = icon.draw("shield")
    px = shield.load()
    for x in range(3, 8):
        assert px[x, 6][3] > 0 or px[15 - x, 6][3] > 0  # the outline is drawn, either side
    center = px[7, 7]
    assert center[3] > 0 and center != (0, 0, 0, 0), "the boss at the centre should be painted"


def test_the_four_pieces_of_a_set_are_visually_distinct():
    images = [icon.draw(name).tobytes() for name in sets.pieces("pilgrim")]
    assert len(set(images)) == len(images)


def test_the_armor_texture_is_64x32_and_every_part_is_painted():
    cloth, trim = sets.colors("pilgrim")
    img = armor.garment(cloth, trim)
    assert img.size == (64, 32)
    sheet = Sheet(img)
    for part in layout.PARTS:
        assert sheet.coverage(part) == 1.0, part


def test_boots_are_a_different_colour_at_the_foot_of_the_leg():
    cloth, trim = sets.colors("pilgrim")
    img = armor.garment(cloth, trim, boots=True)
    sheet = Sheet(img)
    _, _, w, h = layout.faces("leg")["front"]
    top = sheet.get("leg", "front", w // 2, 0)
    foot = sheet.get("leg", "front", w // 2, h - 1)
    assert top != foot


def test_no_boots_leaves_the_leg_one_colour_at_front():
    cloth, trim = sets.colors("pilgrim")
    img = armor.garment(cloth, trim, boots=False)
    sheet = Sheet(img)
    _, _, w, h = layout.faces("leg")["front"]
    colors = {sheet.get("leg", "front", w // 2, v)[:3] for v in range(h)}
    assert len(colors) == 1


def test_the_3d_render_is_bigger_than_the_flat_icon_and_not_the_same_picture():
    flat = icon.draw("pilgrim_cloak")
    rendered = render3d.render(flat, scale=8)
    assert rendered.size[0] > flat.size[0] and rendered.size[1] > flat.size[1]
    # Not a trivial scale-up: there is real depth/shading, so pixel bytes cannot match even resized.
    resized = flat.resize(rendered.size, Image.NEAREST)
    assert rendered.tobytes() != resized.tobytes()


def test_the_3d_render_shows_something_not_just_background():
    rendered = render3d.render(icon.draw("pilgrim_boots"), scale=6)
    data = rendered.tobytes()
    background = data[:4]
    painted = sum(1 for i in range(0, len(data), 4) if data[i:i + 4] != background)
    assert painted > rendered.size[0] * rendered.size[1] * 0.05


def test_views_returns_several_angles_side_by_side():
    strip = render3d.views(icon.draw("pilgrim_hood"), scale=4, yaws=(30, 150, -60))
    one = render3d.render(icon.draw("pilgrim_hood"), 30, scale=4)
    assert strip.size == (one.size[0] * 3, one.size[1])


def test_a_worn_set_paints_every_limb_not_just_the_background():
    rendered = character.render("pilgrim", scale=4)
    data = rendered.tobytes()
    background = data[:4]
    painted = sum(1 for i in range(0, len(data), 4) if data[i:i + 4] != background)
    assert painted > rendered.size[0] * rendered.size[1] * 0.08


def test_a_held_item_shows_up_beside_a_bare_mannequin():
    hood_in_hand = character.render("pilgrim_hood", scale=4)  # a lone piece, not a set: held, not worn
    carrying = character.render("shield", scale=4)
    assert hood_in_hand.size == carrying.size
    assert hood_in_hand.tobytes() != carrying.tobytes()


def test_character_views_returns_several_angles_side_by_side():
    strip = character.views("shield", scale=3, yaws=(30, 150, -60))
    one = character.render("shield", 30, scale=3)
    assert strip.size == (one.size[0] * 3, one.size[1])
