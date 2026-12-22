package com.devscafe.citymustgrow.client.guide;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A guide book (decision livros-guia): a reference manual read at once, written as data in
 * {@code assets/<ns>/citymustgrow/guide/<id>.json}. Chapters hold sections (each starts a page),
 * sections hold elements; every text is a language key (or plain words) that may hold
 * {@code *emphasis*}, {@code [links](chapter/section)} and {@code {facts}}, the book's numbers, kept
 * out of the sentences so one test can hold them to the game's rules. Pure: no game class.
 *
 * @param cover    the colour of its cover, 0xRRGGBB
 * @param facts    the numbers its texts name, by name
 * @param warnings what the reader skipped (unknown element types), never a failure
 */
public record GuideBook(String id, String title, String subtitle, int cover, Map<String, String> facts,
                        List<Chapter> chapters, List<String> warnings) {

    /** A book that cannot be read: what is wrong and where. */
    public static final class FormatException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public FormatException(String message) {
            super(message);
        }
    }

    public record Chapter(String id, String title, List<Section> sections) {
    }

    /** A named part of a chapter, what links lead to: it starts a new page when little of the page in hand is left. */
    public record Section(String id, List<Element> elements) {
    }

    /**
     * An item as the book shows it: its id, and for the items whose look is in their components the
     * strings of {@code custom_model_data} (a weapon's layers) and its tint.
     *
     * @param tint 0xRRGGBB, or -1 for none
     */
    public record Icon(String item, List<String> model, int tint) {
        public static final Icon NONE = new Icon("", List.of(), -1);

        public boolean none() {
            return item.isEmpty();
        }
    }

    public sealed interface Element {
    }

    public record Heading(String text) implements Element {
    }

    public record Paragraph(String text) implements Element {
    }

    public record Items(List<Icon> items, String caption) implements Element {
    }

    /**
     * A crafting recipe as its grid: nine cells row by row ({@link Icon#NONE} where empty). A
     * shapeless one is shown as a row of what goes in; {@code label} names what comes out (or empty).
     */
    public record Recipe(String recipe, List<Icon> grid, Icon result, boolean shapeless, String label) implements Element {
    }

    public record Step(Icon hold, String text) {
    }

    public record Steps(List<Step> steps) implements Element {
    }

    /** @param widths the share of the page each column takes */
    public record Table(List<Integer> widths, List<String> header, List<List<String>> rows) implements Element {
    }

    public record Callout(String kind, String text) implements Element {
        public static final List<String> KINDS = List.of("tip", "warning", "note");
    }

    public record Image(String texture, int width, int height, String caption) implements Element {
    }

    public GuideBook {
        facts = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(facts));
        chapters = List.copyOf(chapters);
        warnings = List.copyOf(warnings);
    }

    /** Reads a book; a broken structure throws {@link FormatException}, an unknown element is skipped with a warning. */
    public static GuideBook parse(String id, JsonObject json) {
        var warnings = new ArrayList<String>();
        String title = text(json, "title", id);
        String subtitle = json.has("subtitle") ? text(json, "subtitle", id) : "";
        int cover = json.has("cover") ? colour(text(json, "cover", id), id + ": cover") : 0x6B4A2B;
        var facts = new LinkedHashMap<String, String>();
        if (json.has("facts")) {
            for (var fact : object(json.get("facts"), id + ": facts").entrySet()) {
                facts.put(fact.getKey(), fact.getValue().getAsString());
            }
        }
        var chapters = new ArrayList<Chapter>();
        var seen = new java.util.TreeSet<String>();
        for (var each : array(json, "chapters", id)) {
            var chapter = object(each, id + ": a chapter");
            String chapterId = text(chapter, "id", id + ": a chapter");
            String where = id + ": chapter " + chapterId;
            if (!seen.add(chapterId)) {
                throw new FormatException(where + " is there twice");
            }
            var sections = new ArrayList<Section>();
            for (var page : array(chapter, "pages", where)) {
                var section = object(page, where + ": a page");
                String sectionId = text(section, "id", where + ": a page");
                String at = where + "/" + sectionId;
                if (!seen.add(chapterId + "/" + sectionId)) {
                    throw new FormatException(at + " is there twice");
                }
                var elements = new ArrayList<Element>();
                for (var element : array(section, "elements", at)) {
                    var read = element(object(element, at + ": an element"), at, warnings);
                    if (read != null) {
                        elements.add(read);
                    }
                }
                sections.add(new Section(sectionId, List.copyOf(elements)));
            }
            if (sections.isEmpty()) {
                throw new FormatException(where + " has no pages");
            }
            chapters.add(new Chapter(chapterId, text(chapter, "title", where), List.copyOf(sections)));
        }
        if (chapters.isEmpty()) {
            throw new FormatException(id + " has no chapters");
        }
        return new GuideBook(id, title, subtitle, cover, facts, chapters, warnings);
    }

    private static Element element(JsonObject json, String at, List<String> warnings) {
        String type = text(json, "type", at + ": an element");
        String where = at + ": " + type;
        switch (type) {
            case "heading":
                return new Heading(text(json, "text", where));
            case "paragraph":
                return new Paragraph(text(json, "text", where));
            case "items": {
                var icons = new ArrayList<Icon>();
                for (var each : array(json, "items", where)) {
                    icons.add(icon(each, where));
                }
                return new Items(List.copyOf(icons), json.has("caption") ? text(json, "caption", where) : "");
            }
            case "recipe": {
                var grid = new ArrayList<Icon>();
                for (var each : array(json, "grid", where)) {
                    grid.add(icon(each, where));
                }
                if (grid.size() != 9) {
                    throw new FormatException(where + " needs a grid of nine cells, has " + grid.size());
                }
                return new Recipe(text(json, "recipe", where), List.copyOf(grid), icon(json.get("result"), where),
                        json.has("shapeless") && json.get("shapeless").getAsBoolean(), json.has("label") ? text(json, "label", where) : "");
            }
            case "steps": {
                var steps = new ArrayList<Step>();
                for (var each : array(json, "steps", where)) {
                    var step = object(each, where + ": a step");
                    steps.add(new Step(step.has("hold") ? icon(step.get("hold"), where) : Icon.NONE, text(step, "text", where + ": a step")));
                }
                return new Steps(List.copyOf(steps));
            }
            case "table": {
                var header = strings(array(json, "header", where), where);
                var rows = new ArrayList<List<String>>();
                for (var each : array(json, "rows", where)) {
                    if (!each.isJsonArray()) {
                        throw new FormatException(where + ": a row must be a list");
                    }
                    var row = strings(each.getAsJsonArray(), where);
                    if (row.size() != header.size()) {
                        throw new FormatException(where + ": a row has " + row.size() + " cells under " + header.size() + " headers");
                    }
                    rows.add(row);
                }
                var widths = new ArrayList<Integer>();
                if (json.has("widths")) {
                    for (var each : array(json, "widths", where)) {
                        widths.add(Math.max(1, each.getAsInt()));
                    }
                }
                if (widths.size() != header.size()) {
                    widths.clear();
                    header.forEach(cell -> widths.add(1));
                }
                return new Table(List.copyOf(widths), header, List.copyOf(rows));
            }
            case "callout": {
                String kind = json.has("kind") ? text(json, "kind", where) : "note";
                if (!Callout.KINDS.contains(kind)) {
                    warnings.add(where + ": unknown kind " + kind + ", shown as a note");
                    kind = "note";
                }
                return new Callout(kind, text(json, "text", where));
            }
            case "image":
                return new Image(text(json, "texture", where), number(json, "width", where), number(json, "height", where),
                        json.has("caption") ? text(json, "caption", where) : "");
            default:
                warnings.add(where + ": unknown element type, skipped");
                return null;
        }
    }

    private static Icon icon(JsonElement json, String where) {
        if (json == null || json.isJsonNull()) {
            return Icon.NONE;
        }
        if (json.isJsonPrimitive()) {
            return new Icon(json.getAsString(), List.of(), -1);
        }
        var object = object(json, where + ": an item");
        var model = object.has("model") ? strings(array(object, "model", where), where) : List.<String>of();
        return new Icon(text(object, "id", where + ": an item"), model,
                object.has("tint") ? colour(text(object, "tint", where), where + ": tint") : -1);
    }

    private static List<String> strings(JsonArray array, String where) {
        var strings = new ArrayList<String>();
        for (var each : array) {
            if (!each.isJsonPrimitive()) {
                throw new FormatException(where + ": expected words, found " + each);
            }
            strings.add(each.getAsString());
        }
        return List.copyOf(strings);
    }

    private static String text(JsonObject json, String name, String where) {
        if (!json.has(name) || !json.get(name).isJsonPrimitive()) {
            throw new FormatException(where + " has no \"" + name + "\"");
        }
        return json.get(name).getAsString();
    }

    private static int number(JsonObject json, String name, String where) {
        try {
            return Integer.parseInt(text(json, name, where));
        } catch (NumberFormatException notANumber) {
            throw new FormatException(where + ": \"" + name + "\" is not a number");
        }
    }

    private static JsonArray array(JsonObject json, String name, String where) {
        if (!json.has(name) || !json.get(name).isJsonArray()) {
            throw new FormatException(where + " has no list \"" + name + "\"");
        }
        return json.getAsJsonArray(name);
    }

    private static JsonObject object(JsonElement json, String where) {
        if (json == null || !json.isJsonObject()) {
            throw new FormatException(where + " must be an object");
        }
        return json.getAsJsonObject();
    }

    private static int colour(String written, String where) {
        try {
            return Integer.parseInt(written.startsWith("#") ? written.substring(1) : written, 16) & 0xFFFFFF;
        } catch (NumberFormatException notAColour) {
            throw new FormatException(where + " is not a colour: " + written);
        }
    }

    /** Every text of the book (titles, paragraphs, cells, captions): what must have words. */
    public List<String> texts() {
        var texts = new ArrayList<String>();
        texts.add(title);
        if (!subtitle.isEmpty()) {
            texts.add(subtitle);
        }
        for (var chapter : chapters) {
            texts.add(chapter.title());
            for (var section : chapter.sections()) {
                for (var element : section.elements()) {
                    switch (element) {
                        case Heading heading -> texts.add(heading.text());
                        case Paragraph paragraph -> texts.add(paragraph.text());
                        case Items items -> {
                            if (!items.caption().isEmpty()) {
                                texts.add(items.caption());
                            }
                        }
                        case Recipe recipe -> {
                            if (!recipe.label().isEmpty()) {
                                texts.add(recipe.label());
                            }
                        }
                        case Steps steps -> steps.steps().forEach(step -> texts.add(step.text()));
                        case Table table -> {
                            texts.addAll(table.header());
                            table.rows().forEach(texts::addAll);
                        }
                        case Callout callout -> texts.add(callout.text());
                        case Image image -> {
                            if (!image.caption().isEmpty()) {
                                texts.add(image.caption());
                            }
                        }
                    }
                }
            }
        }
        return texts;
    }

    /** Every item the book shows. */
    public List<Icon> icons() {
        var icons = new ArrayList<Icon>();
        for (var chapter : chapters) {
            for (var section : chapter.sections()) {
                for (var element : section.elements()) {
                    switch (element) {
                        case Items items -> icons.addAll(items.items());
                        case Recipe recipe -> {
                            icons.addAll(recipe.grid());
                            icons.add(recipe.result());
                        }
                        case Steps steps -> steps.steps().forEach(step -> icons.add(step.hold()));
                        default -> {
                        }
                    }
                }
            }
        }
        icons.removeIf(Icon::none);
        return icons;
    }
}
