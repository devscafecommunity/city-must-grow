"""The small kit the guide books are written with (decision livros-guia).

A book is a Python file beside this one that says its chapters with a `Book`, in English and in
European Portuguese side by side; `write()` turns it into the book file
(`assets/citymustgrow/citymustgrow/guide/<id>.json`) and its words in both language files. The
numbers are never typed in a sentence: they are `{facts}`, read here from the data pack, and the
Java test `GuideBookTruthTest` holds every one of them to the game's own rules.

Run a book from the repo root:  python -B tools/guides/man_at_forge.py
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "client-common/src/main/resources/assets/citymustgrow"
DATA = ROOT / "common/src/main/resources/data/citymustgrow"
TAGS = {"#minecraft:logs": "minecraft:oak_log", "#minecraft:planks": "minecraft:oak_planks"}


def data(path):
    return json.loads((DATA / path).read_text(encoding="utf-8"))


def number(value):
    """A number as the book writes it: no trailing zeros."""
    text = f"{value:.2f}".rstrip("0").rstrip(".")
    return text


class Book:
    def __init__(self, book_id, title, subtitle, cover):
        self.id = book_id
        self.prefix = f"citymustgrow.guide.{book_id}."
        self.en = {}
        self.pt = {}
        self.facts = {}
        self.chapters = []
        self.json = {"title": self._key("title", title), "subtitle": self._key("subtitle", subtitle), "cover": cover}
        self._count = 0

    def _key(self, name, words):
        key = self.prefix + name
        self.en[key], self.pt[key] = words
        return key

    def _text(self, words):
        """A text: (english, portuguese) gets a key of its own; a plain string is a key or words as they are."""
        if isinstance(words, tuple) and len(words) == 1:
            words = words[0]
        if isinstance(words, str):
            return words
        self._count += 1
        chapter = self.chapters[-1]
        page = chapter["pages"][-1]
        return self._key(f"{chapter['id']}.{page['id']}.{self._count}", words)

    def fact(self, name, value):
        self.facts[name] = value if isinstance(value, str) else number(value)

    def chapter(self, chapter_id, title):
        self.chapters.append({"id": chapter_id, "title": self._key(f"{chapter_id}.title", title), "pages": []})

    def page(self, page_id):
        self._count = 0
        self.chapters[-1]["pages"].append({"id": page_id, "elements": []})

    def _add(self, element):
        self.chapters[-1]["pages"][-1]["elements"].append(element)

    def h(self, *words):
        self._add({"type": "heading", "text": self._text(words)})

    def p(self, *words):
        self._add({"type": "paragraph", "text": self._text(words)})

    def callout(self, kind, *words):
        self._add({"type": "callout", "kind": kind, "text": self._text(words)})

    def tip(self, *words):
        self.callout("tip", *words)

    def warn(self, *words):
        self.callout("warning", *words)

    def note(self, *words):
        self.callout("note", *words)

    def items(self, icons, caption=None):
        element = {"type": "items", "items": icons}
        if caption:
            element["caption"] = self._text(caption)
        self._add(element)

    def steps(self, steps):
        self._add({"type": "steps", "steps": [
            ({"hold": hold, "text": self._text(words)} if hold else {"text": self._text(words)}) for hold, words in steps]})

    def table(self, widths, header, rows):
        self._add({"type": "table", "widths": widths, "header": [self._text(cell) for cell in header],
                   "rows": [[self._text(cell) for cell in row] for row in rows]})

    def image(self, texture, width, height, caption=None):
        element = {"type": "image", "texture": texture, "width": width, "height": height}
        if caption:
            element["caption"] = self._text(caption)
        self._add(element)

    def recipe(self, recipe_id, label=None):
        """A recipe of the data pack as the book shows it: read from the recipe's own file."""
        recipe = data(f"recipe/{recipe_id}.json")

        def icon(ingredient):
            return TAGS.get(ingredient, ingredient)

        grid = [None] * 9
        shapeless = recipe["type"].endswith("shapeless")
        if shapeless:
            for index, ingredient in enumerate(recipe["ingredients"]):
                grid[index] = icon(ingredient)
        else:
            for row, line in enumerate(recipe["pattern"]):
                for column, letter in enumerate(line):
                    if letter != " ":
                        grid[row * 3 + column] = icon(recipe["key"][letter])
        result = recipe["result"]
        model = result.get("components", {}).get("minecraft:custom_model_data", {})
        shown = result["id"]
        if model.get("strings") or model.get("colors"):
            shown = {"id": result["id"]}
            if model.get("strings"):
                shown["model"] = model["strings"]
            colours = [colour for colour in model.get("colors", []) if colour != -1]
            if colours:
                shown["tint"] = f"#{colours[0] & 0xFFFFFF:06X}"
        element = {"type": "recipe", "recipe": f"citymustgrow:{recipe_id}", "grid": grid, "result": shown, "shapeless": shapeless}
        if label:
            element["label"] = self._text(label)
        self._add(element)

    def write(self):
        self.json["facts"] = self.facts
        self.json["chapters"] = self.chapters
        target = ASSETS / "citymustgrow/guide" / f"{self.id}.json"
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps(self.json, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        for name, words in (("en_us", self.en), ("pt_pt", self.pt)):
            path = ASSETS / "lang" / f"{name}.json"
            lang = json.loads(path.read_text(encoding="utf-8"))
            lang = {key: value for key, value in lang.items() if not key.startswith(self.prefix)}
            lang.update(words)
            lines = [f"  {json.dumps(key, ensure_ascii=False)}: {json.dumps(value, ensure_ascii=False)}" for key, value in lang.items()]
            text = "{\n" + ",\n".join(lines) + "\n}\n"
            json.loads(text)
            path.write_text(text, encoding="utf-8")
        print(target, len(self.en), "texts,", len(self.facts), "facts")
