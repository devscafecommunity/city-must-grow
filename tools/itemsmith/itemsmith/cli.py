"""itemsmith's commands.

    python -m itemsmith icon NAME OUT_DIR [--preview sheet.png]
        draws one flat 16x16 item icon from the catalogue (itemsmith.icon.ICONS) into OUT_DIR/NAME.png
    python -m itemsmith armor SET OUT_DIR [--preview sheet.png]
        draws a 4-piece set's 64x32 equipped-armor texture (itemsmith.sets.SETS) into
        OUT_DIR/<set>.png, the same PNG meant for both the "humanoid" and "humanoid_leggings" layers
    python -m itemsmith set SET OUT_DIR [--preview sheet.png]
        both of the above for every piece of a set, in one call (what the demo wearable set uses)
    python -m itemsmith render IN.png OUT.png [--yaw 30 150 -60] [--scale 10]
        shows any flat icon/crop in 3D (vanilla's automatic item/generated extrusion), without the game
    python -m itemsmith character NAME OUT.png [--yaw 30 150 -60] [--scale 7]
        a plain mannequin wearing a set (NAME in itemsmith.sets.SETS, head to toe, one shared
        texture) or holding an item (any other icon in itemsmith.icon.ICONS, beside the right hand)
        — the item ON the character, not just its own icon or texture sheet
    python -m itemsmith model NAME OUT.png [--off NAME] [--alone] [--assets DIR]
        one of the game's own item models (NAME as the game names it, e.g. citymustgrow:item/kite_shield
        or minecraft:item/iron_sword) in the mannequin's right hand, --off another in its left, each by
        the model's own display transform; --alone, the model by itself
    python -m itemsmith shields [ASSETS_DIR] [--sheet sheet.png]
        writes each shield's texture, models and item model, reshaped from vanilla's own shield
"""
import argparse
from pathlib import Path

from PIL import Image, ImageDraw

from . import armor, character, icon, model3d, render3d, sets, shields, weapons


def _icon(args):
    img = icon.draw(args.name)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    target = out / f"{args.name}.png"
    img.save(target)
    if args.preview:
        _icon_preview({args.name: img}, args.preview)
    print(target)


def _armor(args):
    cloth, trim = sets.colors(args.set)
    img = armor.garment(cloth, trim)
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    target = out / f"{args.set}.png"
    img.save(target)
    if args.preview:
        _armor_preview(img, args.preview)
    print(target)


def _set(args):
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    icons = {}
    for name in sets.pieces(args.set):
        img = icon.draw(name)
        img.save(out / f"{name}.png")
        icons[name] = img
    cloth, trim = sets.colors(args.set)
    armor_img = armor.garment(cloth, trim)
    armor_img.save(out / f"{args.set}.png")
    print(f"{len(icons)} icons + 1 armor texture in {out}")
    if args.preview:
        _set_preview(icons, armor_img, args.preview)


def _paste(sheet, img, pos):
    """Alpha-composites img onto sheet at pos, instead of Image.paste's default of overwriting the
    destination with img's raw (and possibly transparent) pixels — a plain paste of an RGBA icon
    onto a dark background otherwise leaves its clear pixels looking like solid white squares."""
    sheet.alpha_composite(img, pos)


def _icon_preview(icons, target, scale=10):
    """Each icon flat (scaled up) beside its 3D render."""
    cell_w, cell_h = 16 * scale, 16 * scale
    render_w = render3d.render(next(iter(icons.values())), scale=scale).size
    sheet = Image.new("RGBA", (cell_w + render_w[0], cell_h * len(icons)), (70, 66, 60, 255))
    for row, (name, img) in enumerate(icons.items()):
        _paste(sheet, img.resize((cell_w, cell_h), Image.NEAREST), (0, row * cell_h))
        _paste(sheet, render3d.render(img, scale=scale), (cell_w, row * cell_h))
    sheet.save(target)


def _armor_preview(img, target, scale=6):
    """The full 64x32 texture, scaled up, with its 3D render beside it."""
    flat = img.resize((img.width * scale, img.height * scale), Image.NEAREST)
    rendered = render3d.render(img, scale=4)
    sheet = Image.new("RGBA", (flat.width + rendered.width, max(flat.height, rendered.height)), (70, 66, 60, 255))
    _paste(sheet, flat, (0, 0))
    _paste(sheet, rendered, (flat.width, 0))
    sheet.save(target)


def _set_preview(icons, armor_img, target, scale=8):
    """What itemsmith exists to show, side by side: every piece's inventory icon, its 3D extrusion
    (held-item look) and, once, the equipped-on-model texture — the three renders the user asked
    for, so the whole set can be judged without opening the game."""
    cell = 16 * scale
    render_size = render3d.render(next(iter(icons.values())), scale=scale).size
    armor_flat = armor_img.resize((armor_img.width * scale, armor_img.height * scale), Image.NEAREST)
    row_h = max(cell, render_size[1])
    sheet = Image.new("RGBA", (cell + render_size[0], row_h * len(icons) + armor_flat.height + 24), (70, 66, 60, 255))
    draw = ImageDraw.Draw(sheet)
    for row, (name, img) in enumerate(icons.items()):
        _paste(sheet, img.resize((cell, cell), Image.NEAREST), (0, row * row_h))
        _paste(sheet, render3d.render(img, scale=scale), (cell, row * row_h))
        draw.text((2, row * row_h + 2), name, fill=(230, 230, 220, 255))
    y = row_h * len(icons) + 4
    draw.text((2, y), "equipped-on-model texture (64x32, humanoid layer)", fill=(230, 230, 220, 255))
    _paste(sheet, armor_flat, (0, y + 14))
    sheet.save(target)


def _render(args):
    render3d.views(Image.open(args.source), scale=args.scale, yaws=tuple(args.yaw)).save(args.target)
    print(args.target)


def _character(args):
    character.views(args.name, scale=args.scale, yaws=tuple(args.yaw)).save(args.target)
    print(args.target)


DATA = Path(__file__).resolve().parents[3] / 'common/src/main/resources/data/citymustgrow/citymustgrow'
ASSETS = Path(__file__).resolve().parents[3] / 'client-common/src/main/resources/assets/citymustgrow'


def _weapon(args):
    """One weapon from its parts: the icon, and beside it the 3D views (and --character on the mannequin)."""
    pack = weapons.Pack(args.data)
    parts = {'head': args.head, 'guard': args.guard, 'grip': args.grip, 'pommel': args.pommel}
    img = weapons.compose(pack.families[args.family]['frame'], parts, pack.tint(args.material))
    out = Path(args.out)
    out.parent.mkdir(parents=True, exist_ok=True)
    img.save(out)
    render3d.views(img).save(out.with_name(out.stem + '_3d.png'))
    if args.character:
        # The mannequin holds 16-pixel icons: a 32x32 layer is the same weapon at twice the grain.
        icon.ICONS['__weapon__'] = lambda: img
        held = character.HELD_SCALE
        character.HELD_SCALE = held * 16 / img.width
        try:
            character.views('__weapon__').save(out.with_name(out.stem + '_character.png'))
        finally:
            character.HELD_SCALE = held
            del icon.ICONS['__weapon__']
    print(f"wrote {out}")


def _weapons(args):
    """Every part's layer, model and the composed item model into the mod's assets; a review sheet of
    the icons and one of the sprites as they are held, the hand's place framed."""
    pack = weapons.Pack(args.data)
    count = weapons.write_assets(pack, args.out)
    print(f"wrote {count} layers into {args.out}")
    if args.sheet:
        held = Path(args.sheet).with_name(Path(args.sheet).stem + '-held.png')
        weapons.sheet(pack).save(args.sheet)
        weapons.sheet(pack, scale=5, held=True).save(held)
        print(f"wrote {args.sheet} and {held}")


def _model(args):
    """One of the game's item models: by itself, or in the mannequin's hands."""
    assets = model3d.Assets(args.assets)
    yaws = tuple(args.yaw)
    view = model3d.alone(assets, args.name, yaws) if args.alone else model3d.on_character(assets, args.name, args.off, yaws)
    view.save(args.target)
    print(args.target)


def _shields(args):
    """Every shield's texture and models into the mod's assets; the review sheet shows each on the arm."""
    count = shields.write_assets(args.out)
    print(f"wrote {count} shields into {args.out}")
    if args.sheet:
        assets = model3d.Assets(args.out)
        rows = [model3d.on_character(assets, 'minecraft:item/iron_sword', f'{shields.MOD}:item/{name}', scale=6)
                for name in shields.SHAPES]
        sheet = Image.new('RGBA', (rows[0].width, sum(row.height for row in rows)))
        for i, row in enumerate(rows):
            sheet.paste(row, (0, i * row.height))
        sheet.save(args.sheet)
        print(f"wrote {args.sheet}")


def main(argv=None):
    parser = argparse.ArgumentParser(prog="itemsmith", description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    i = commands.add_parser("icon")
    i.add_argument("name")
    i.add_argument("out")
    i.add_argument("--preview")
    i.set_defaults(run=_icon)
    a = commands.add_parser("armor")
    a.add_argument("set")
    a.add_argument("out")
    a.add_argument("--preview")
    a.set_defaults(run=_armor)
    s = commands.add_parser("set")
    s.add_argument("set")
    s.add_argument("out")
    s.add_argument("--preview")
    s.set_defaults(run=_set)
    r = commands.add_parser("render")
    r.add_argument("source")
    r.add_argument("target")
    r.add_argument("--yaw", type=float, nargs="+", default=[30, 150, -60])
    r.add_argument("--scale", type=float, default=10)
    r.set_defaults(run=_render)
    c = commands.add_parser("character")
    c.add_argument("name")
    c.add_argument("target")
    c.add_argument("--yaw", type=float, nargs="+", default=[30, 150, -60])
    c.add_argument("--scale", type=float, default=7)
    c.set_defaults(run=_character)
    w = commands.add_parser("weapon")
    w.add_argument("family")
    w.add_argument("--head", required=True)
    w.add_argument("--guard")
    w.add_argument("--grip", required=True)
    w.add_argument("--pommel")
    w.add_argument("--material", default="steel")
    w.add_argument("--data", default=str(DATA))
    w.add_argument("--character", action="store_true")
    w.add_argument("out")
    w.set_defaults(run=_weapon)
    ws = commands.add_parser("weapons")
    ws.add_argument("out", nargs="?", default=str(ASSETS))
    ws.add_argument("--sheet")
    ws.add_argument("--data", default=str(DATA))
    ws.set_defaults(run=_weapons)
    m = commands.add_parser("model")
    m.add_argument("name")
    m.add_argument("target")
    m.add_argument("--off")
    m.add_argument("--alone", action="store_true")
    m.add_argument("--assets", default=str(ASSETS))
    m.add_argument("--yaw", type=float, nargs="+", default=[30, 150, -60])
    m.set_defaults(run=_model)
    sh = commands.add_parser("shields")
    sh.add_argument("out", nargs="?", default=str(ASSETS))
    sh.add_argument("--sheet")
    sh.set_defaults(run=_shields)
    args = parser.parse_args(argv)
    args.run(args)
