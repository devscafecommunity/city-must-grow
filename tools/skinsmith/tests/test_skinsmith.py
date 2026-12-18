import random

from PIL import Image

from skinsmith import layout, lift, relief, render3d, townsfolk
from skinsmith.sheet import Sheet


def test_the_faces_of_every_part_lie_on_the_sheet_and_never_overlap():
    taken = {}
    for part in layout.PARTS:
        for face, (x, y, w, h) in layout.faces(part).items():
            for u in range(w):
                for v in range(h):
                    assert 0 <= x + u < 64 and 0 <= y + v < 64
                    assert (x + u, y + v) not in taken, (part, face, taken.get((x + u, y + v)))
                    taken[(x + u, y + v)] = (part, face)


def test_the_same_person_is_drawn_the_same_every_time():
    assert townsfolk.draw("farmer", 3).tobytes() == townsfolk.draw("farmer", 3).tobytes()
    assert townsfolk.draw("farmer", 3).tobytes() != townsfolk.draw("farmer", 4).tobytes()


def test_the_relief_is_on_the_outer_layer_and_the_base_is_whole():
    for name in townsfolk.OUTFITS:
        for look in (0, townsfolk.WOMEN_FROM):
            sheet = Sheet(townsfolk.draw(name, look))
            flat = Sheet(townsfolk.draw(name, look, relief_too=False))
            for base in layout.BASE:
                assert sheet.coverage(base) == 1.0, (name, look, base)
            raised = sum(sheet.coverage(layout.overlay_of(b)) for b in layout.BASE)
            before = sum(flat.coverage(layout.overlay_of(b)) for b in layout.BASE)
            assert raised > before, (name, look)
            # Never a skin of nothing but outer layer: the base must show through somewhere.
            assert sheet.coverage("hat") < 1.0


def test_hair_leaves_gaps_for_the_scalp_and_keeps_off_the_eyes():
    sheet = Sheet()
    relief.hair(sheet, (80, 50, 30), random.Random(1))
    assert 0.3 < sheet.coverage("hat") < 0.9
    for u in range(1, 7):
        assert not sheet.opaque("hat", "front", u, 4), u  # the eyes' row


def test_a_shadow_is_cast_below_what_stands_out():
    sheet = Sheet()
    for base in layout.BASE:
        sheet.paint(base, lambda *a: (200, 200, 200), random.Random(0), light=False, grain=0)
    relief.band(sheet, "jacket", 7, (90, 60, 30))
    relief.shadows(sheet)
    assert sheet.get("body", "front", 3, 8)[:3] < (200, 200, 200)
    assert sheet.get("body", "front", 3, 6)[:3] == (200, 200, 200)


def test_lift_raises_hair_and_a_belt_of_a_flat_skin_and_touches_nothing_painted():
    flat = townsfolk.draw("townsfolk", 0, relief_too=False)
    for part in ("hat", "jacket", "rsleeve", "lsleeve", "rpants", "lpants"):
        for face, (x, y, w, h) in layout.faces(part).items():
            for u in range(w):
                for v in range(h):
                    flat.putpixel((x + u, y + v), (0, 0, 0, 0))
    lifted = Sheet(lift.lift(flat))
    assert lifted.coverage("hat") > 0.12
    assert sum(lifted.opaque("hat", "top", u, v) for u in range(8) for v in range(8)) > 40
    assert all(lifted.opaque("jacket", "front", u, 7) for u in range(8))
    before = Sheet(flat)
    for base in layout.BASE:
        for face, (x, y, w, h) in layout.faces(base).items():
            for u in range(w):
                for v in range(h):
                    assert lifted.get(base, face, u, v)[3] == before.get(base, face, u, v)[3]


def test_the_3d_view_shows_the_outer_layer():
    skin = townsfolk.draw("guard", 1)
    full = render3d.render(skin, scale=4)
    base = render3d.render(skin, scale=4, layers=("base",))
    assert full.size == base.size
    assert full.tobytes() != base.tobytes()
    data = full.tobytes()
    background = data[:4]
    painted = sum(1 for i in range(0, len(data), 4) if data[i:i + 4] != background)
    assert painted > full.size[0] * full.size[1] * 0.1
