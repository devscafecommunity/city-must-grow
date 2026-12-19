"""skinsmith's commands.

    python -m skinsmith townsfolk OUT_DIR [--preview FILE] [--flat]
        draws our people (one PNG per outfit and look) and, with --preview, a sheet of them in 3D
    python -m skinsmith troops OUT_DIR [--data DIR] [--preview FILE] [--flat]
        draws the troops of the mod's data pack (OUT_DIR/troop/<culture>/<name>_<look>.png)
    python -m skinsmith lift IN.png OUT.png [--seed N]
        adds relief to a skin drawn flat
    python -m skinsmith render IN.png OUT.png [--yaw 30 150 -60] [--flat-too] [--scale 6]
        shows a skin in 3D (with --flat-too, also without its outer layer, to compare)
"""
import argparse
from pathlib import Path

from PIL import Image, ImageDraw

from . import lift as lifting
from . import render3d, townsfolk, troops


def _townsfolk(args):
    out = Path(args.out)
    out.mkdir(parents=True, exist_ok=True)
    tiles = []
    for name, look, img in townsfolk.everyone(relief_too=not args.flat):
        img.save(out / f"{name}_{look}.png")
        if args.preview:
            tiles.append((name, look, img))
    if args.preview:
        _preview(tiles, args.preview)
    print(f"{len(townsfolk.OUTFITS) * townsfolk.VARIANTS} skins in {out}")


def _troops(args):
    out = Path(args.out)
    data = Path(args.data) if args.data else troops.DATA
    tiles = []
    count = 0
    for name, look, img in troops.everyone(data, relief_too=not args.flat):
        target = out / f"{name}_{look}.png"
        target.parent.mkdir(parents=True, exist_ok=True)
        img.save(target, optimize=True)
        count += 1
        if args.preview and (not args.only or args.only in name):
            tiles.append((name.removeprefix("troop/"), look, img))
    if args.preview:
        _preview(tiles, args.preview, scale=3, yaws=(25,))
    print(f"{count} troop skins in {out}")


def _preview(tiles, target, scale=4, yaws=(25, 155)):
    """Each person seen from the front and from behind, an outfit per row."""
    cell = render3d.render(tiles[0][2], scale=scale).size
    names = list(dict.fromkeys(name for name, _, _ in tiles))
    looks = max(look for _, look, _ in tiles) + 1
    sheet = Image.new("RGBA", (cell[0] * looks * len(yaws), cell[1] * len(names) + 0), (70, 66, 60, 255))
    draw = ImageDraw.Draw(sheet)
    for name, look, img in tiles:
        row = names.index(name)
        for i, yaw in enumerate(yaws):
            sheet.paste(render3d.render(img, yaw, scale=scale), ((look * len(yaws) + i) * cell[0], row * cell[1]))
        draw.text((4, row * cell[1] + 2), name, fill=(230, 230, 220, 255))
    sheet.save(target)


def _lift(args):
    lifting.lift_file(args.source, args.target, args.seed)
    print(args.target)


def _render(args):
    render3d.views(Image.open(args.source), scale=args.scale, yaws=tuple(args.yaw), flat_too=args.flat_too).save(args.target)
    print(args.target)


def main(argv=None):
    parser = argparse.ArgumentParser(prog="skinsmith", description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    commands = parser.add_subparsers(dest="command", required=True)
    t = commands.add_parser("townsfolk")
    t.add_argument("out")
    t.add_argument("--preview")
    t.add_argument("--flat", action="store_true", help="no relief: everything on the base layer as before")
    t.set_defaults(run=_townsfolk)
    tr = commands.add_parser("troops")
    tr.add_argument("out")
    tr.add_argument("--data", help="the data pack's citymustgrow/ folder (culture/ and troop/)")
    tr.add_argument("--preview")
    tr.add_argument("--only", help="in the preview, only the troops whose path holds this (e.g. desert/)")
    tr.add_argument("--flat", action="store_true")
    tr.set_defaults(run=_troops)
    li = commands.add_parser("lift")
    li.add_argument("source")
    li.add_argument("target")
    li.add_argument("--seed", type=int, default=0)
    li.set_defaults(run=_lift)
    r = commands.add_parser("render")
    r.add_argument("source")
    r.add_argument("target")
    r.add_argument("--yaw", type=float, nargs="+", default=[30, 150, -60])
    r.add_argument("--scale", type=float, default=6)
    r.add_argument("--flat-too", action="store_true")
    r.set_defaults(run=_render)
    args = parser.parse_args(argv)
    args.run(args)
