"""Vanilla's own assets, read straight out of the client jar a Fabric build has already downloaded:
nothing of vanilla's is copied into the repository, only what is derived from it. The mod's art is
made of these pixels and these models (decision armas-e-maos, the art rule: never draw from scratch),
so every generator of itemsmith that needs a sword, a shield or a stick asks for it here.
"""
import glob
import json
import os
import zipfile
from functools import lru_cache
from io import BytesIO

from PIL import Image

JARS = '~/.gradle/caches/fabric-loom/*/minecraft-client.jar'


def jar_path():
    found = sorted(glob.glob(os.path.expanduser(JARS)))
    if not found:
        raise SystemExit('no vanilla client jar found; run a Fabric build once first (./gradlew :fabric:compileJava)')
    return found[-1]


@lru_cache(maxsize=1)
def _jar():
    return zipfile.ZipFile(jar_path())


def has(path):
    """Whether the jar holds assets/minecraft/<path>."""
    return f'assets/minecraft/{path}' in _jar().namelist()


@lru_cache(maxsize=None)
def texture(path):
    """The texture assets/minecraft/textures/<path>.png, as RGBA (e.g. 'item/iron_sword', 'entity/shield_base_nopattern')."""
    with _jar().open(f'assets/minecraft/textures/{path}.png') as file:
        return Image.open(BytesIO(file.read())).convert('RGBA')


@lru_cache(maxsize=None)
def model(path):
    """The model assets/minecraft/models/<path>.json (e.g. 'item/shield')."""
    with _jar().open(f'assets/minecraft/models/{path}.json') as file:
        return json.loads(file.read())
