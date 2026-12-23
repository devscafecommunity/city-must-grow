package com.devscafe.citymustgrow.common.guide;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.common.forge.ForgeContent;
import com.devscafe.citymustgrow.common.forge.ForgeRules;
import com.devscafe.citymustgrow.common.forge.MetalItem;
import com.devscafe.citymustgrow.common.forge.Stations;
import com.devscafe.citymustgrow.common.smith.SmithWares;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.Heat;
import com.devscafe.citymustgrow.core.weapon.HitRules;
import com.devscafe.citymustgrow.core.weapon.Material;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/**
 * Keeps the forge's manual true (decision livros-guia): the book writes no number in a sentence,
 * only {@code {facts}}, and every fact it carries is reckoned here from the game's own rules
 * ({@link Heat}, {@link Stations}, {@link Forging}, {@link HitRules}, {@link SmithWares}, the weapon
 * data pack). A balance change that the book does not follow fails here with the fact's name; a
 * fact the book adds must be added here. Also: every word in both languages, every link to a real
 * page, every recipe drawn as the data pack has it, every item and texture there.
 */
class GuideBookTruthTest {

    private static final Path ASSETS = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow");
    private static final Path DATA = Path.of("src", "main", "resources", "data", "citymustgrow");
    private static final String BOOK = Guides.MAN_AT_FORGE;
    private static final Pattern FACT = Pattern.compile("\\{([a-z0-9_.]+)\\}");
    private static final Pattern LINK = Pattern.compile("\\[[^\\]]+\\]\\(([^)]+)\\)");
    private static final Map<String, String> TAGS = Map.of("#minecraft:logs", "minecraft:oak_log", "#minecraft:planks", "minecraft:oak_planks");

    private static JsonObject json(Path file) throws IOException {
        return GsonHelper.parse(Files.readString(file));
    }

    private static JsonObject book() throws IOException {
        return json(ASSETS.resolve(Path.of("citymustgrow", "guide", BOOK + ".json")));
    }

    private static String number(double value) {
        var rounded = BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros();
        return rounded.scale() < 0 ? rounded.setScale(0).toPlainString() : rounded.toPlainString();
    }

    private static int seconds(int ticks) {
        return ticks / 20;
    }

    /** Every number the book may name, from the rules themselves. */
    private static Map<String, String> truth() {
        var rules = ForgeRules.shipped();
        var armoury = Armouries.shipped();
        var hits = HitRules.DEFAULTS;
        var facts = new TreeMap<String, String>();
        var put = new Object() {
            void fact(String name, double value) {
                facts.put(name, number(value));
            }
        };
        put.fact("forging.grams_per_unit", rules.gramsPerUnit());
        put.fact("forging.grams_per_blow", rules.gramsPerBlow());
        put.fact("forging.min_blows", rules.minBlows());
        put.fact("forging.max_blows", rules.maxBlows());
        put.fact("grind.from", rules.grindSweetFrom());
        put.fact("grind.to", rules.grindSweetTo());
        put.fact("grind.over", rules.grindSweetTo() + 1);
        var montante = rules.need(armoury.part("blade_montante").orElseThrow()).orElseThrow();
        put.fact("montante.blows", montante.blows());
        put.fact("montante.metal", montante.metal());
        var pike = rules.need(armoury.part("pike_square").orElseThrow()).orElseThrow();
        put.fact("pike.blows", pike.blows());
        put.fact("pike.metal", pike.metal());

        int gain = Heat.HEATING * 20;
        int loss = Heat.COOLING * 20;
        put.fact("heat.max", Heat.MAX);
        put.fact("heat.warm", Heat.WARM_FROM);
        put.fact("heat.red", Heat.RED_FROM);
        put.fact("heat.white", Heat.WHITE_FROM);
        put.fact("heat.gain_per_second", gain);
        put.fact("heat.loss_per_second", loss);
        put.fact("heat.seconds_to_red", Math.ceil(Heat.RED_FROM / (double) gain));
        put.fact("heat.seconds_to_white", Math.ceil(Heat.WHITE_FROM / (double) gain));
        put.fact("heat.seconds_to_max", Math.ceil(Heat.MAX / (double) gain));
        put.fact("heat.red_window", (Heat.WHITE_FROM - Heat.RED_FROM) / loss);
        put.fact("heat.work_window", (Heat.MAX - Heat.RED_FROM) / loss);

        put.fact("bloomery.charge", Stations.BLOOMERY_CHARGE);
        put.fact("bloomery.seconds", seconds(Stations.BLOOMERY_WORK));
        put.fact("bloomery.bellows_work", Stations.BELLOWS_WORK);
        put.fact("bloomery.fastest_seconds", seconds(Stations.BLOOMERY_WORK / Stations.BELLOWS_WORK));
        put.fact("bloomery.pump_seconds", seconds(Stations.PUMP_TICKS));
        put.fact("bloomery.draft_seconds", seconds(Stations.MAX_DRAFT));
        put.fact("bloomery.steel_share", Stations.STEEL_BLAST * 100);
        put.fact("bloomery.wrought_share", Stations.WROUGHT_BLAST * 100);
        put.fact("bloomery.blooms_from_full", Stations.BLOOMERY_CHARGE + Stations.BLOOMERY_CHARGE / 2);
        put.fact("bloomery.bloom_heat", Stations.BLOOM_HEAT);
        put.fact("bloomery.bloom_window", (Stations.BLOOM_HEAT - Heat.RED_FROM) / loss);
        put.fact("forge.fuel_seconds", seconds(Stations.FORGE_FUEL));
        put.fact("forge.max_fuel", Stations.FORGE_MAX_FUEL / Stations.FORGE_FUEL);
        put.fact("anvil.shatter", Stations.SHATTERING_FLAWS);
        put.fact("anvil.crack", Forging.CRACKING_FLAWS);
        put.fact("tools.uses", ForgeContent.TOOL_USES);
        put.fact("burn.every_seconds", seconds(MetalItem.BURN_EVERY));
        // What the hand pays is in two calls of hurtServer (Stations.hand, MetalItem.inventoryTick): read from the source.
        put.fact("burn.points", hurt("MetalItem.java"));
        put.fact("hand.points", hurt("Stations.java"));

        put.fact("quality.head_weight", Forging.HEAD_WEIGHT);
        put.fact("quality.cracked_below", 100 * threshold(rules, "common"));
        put.fact("quality.balanced_from", 100 * threshold(rules, "balanced"));
        put.fact("quality.tempered_from", 100 * threshold(rules, "tempered"));
        put.fact("quality.masterwork_from", 100 * threshold(rules, "masterwork"));
        // The shares of the work: what is lost when one thing alone is at its worst.
        var best = new Forging.Work(1, 0, Forging.Quench.RIGHT, rules.grindSweetFrom());
        var allCold = new Forging.Work(0, 1, Forging.Quench.RIGHT, rules.grindSweetFrom());
        put.fact("share.edged.hammer", 100 * (rules.process(best, true) - rules.process(allCold, true)));
        put.fact("share.plain.hammer", 100 * (rules.process(best, false) - rules.process(allCold, false)));
        put.fact("share.edged.edge", 100 * 0.2);
        put.fact("share.edged.quench", 100 - 100 * (rules.process(best, true) - rules.process(allCold, true)) - 20);
        put.fact("share.plain.quench", 100 - 100 * (rules.process(best, false) - rules.process(allCold, false)));
        for (var quench : Forging.Quench.values()) {
            // On a part with no edge the quench is 40% of the work and the hammer (all hot) the other 60%.
            double worth = (rules.process(new Forging.Work(1, 0, quench, 0), false) - 0.6) / 0.4;
            put.fact("quench." + quench.key(), 100 * worth);
        }
        var noQuench = new Forging.Work(1, 0, Forging.Quench.RIGHT, 0);
        put.fact("edge.keen", 100 * edge(rules, rules.grindSweetFrom()));
        put.fact("edge.unground", 100 * edge(rules, 0));
        put.fact("edge.thin", 100 * edge(rules, rules.grindSweetTo() + 1));
        assertThat(rules.process(noQuench, true)).isLessThan(rules.process(best, true));

        put.fact("hit.pierce", hits.pierceArmourIgnored() * 100);
        put.fact("hit.blunt", hits.bluntArmourIgnored() * 100);
        put.fact("hit.blunt_damage", hits.bluntDamage() * 100);
        put.fact("hit.blunt_knockback", hits.bluntKnockback());
        put.fact("hit.axe_shield", hits.axeShieldDamage());
        put.fact("hit.axe_disable", hits.axeDisableSeconds());

        for (int level = 1; level <= SmithWares.LEVELS.size(); level++) {
            put.fact("smith." + level + ".price", SmithWares.LEVELS.get(level - 1).price());
            put.fact("smith." + level + ".part_price", SmithWares.LEVELS.get(level - 1).partPrice());
        }
        put.fact("smith.guide_price", SmithWares.GUIDE_PRICE);

        // The smith's path (decision aprendizes), from the path's own file.
        var path = com.devscafe.citymustgrow.common.apprentice.Crafts.shipped().get(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.ID);
        var chapters = new TreeMap<String, com.devscafe.citymustgrow.core.apprentice.Chapter>();
        path.chapters().forEach(chapter -> chapters.put(chapter.id(), chapter));
        put.fact("apprentice.chapters", path.chapters().size());
        put.fact("apprentice.apprentice_chapters", path.firstOf(com.devscafe.citymustgrow.core.apprentice.Rank.JOURNEYMAN));
        put.fact("apprentice.pumps", chapters.get("bloom").goals().stream().filter(goal -> goal.id().equals("pump")).findFirst().orElseThrow().count());
        put.fact("apprentice.cold_blows", chapters.get("blows").goals().getFirst().max().get("cold_blows"));
        put.fact("apprentice.order_spears", chapters.get("order").goals().getFirst().count());
        put.fact("apprentice.order_days", chapters.get("order").days());
        put.fact("apprentice.abandon_days", path.abandonDays());
        put.fact("apprentice.journeyman_price", com.devscafe.citymustgrow.core.apprentice.SmithsCraft.JOURNEYMANS_PRICE);
        put.fact("apprentice.master_price", com.devscafe.citymustgrow.core.apprentice.SmithsCraft.MASTERS_PRICE);
        put.fact("apprentice.pole_worth", com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(
                armoury.family("spear").orElseThrow(), "wrought_iron", "common"));
        put.fact("apprentice.whole_worth", com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(
                armoury.family("arming_sword").orElseThrow(), "wrought_iron", "common"));

        for (var family : armoury.families()) {
            put.fact("family." + family.id() + ".damage", family.damage());
            put.fact("family." + family.id() + ".speed", family.speed());
            put.fact("family." + family.id() + ".min", family.minMassGrams() / 1000.0);
            put.fact("family." + family.id() + ".max", family.maxMassGrams() / 1000.0);
            put.fact("family." + family.id() + ".uses", family.durability());
        }
        for (var material : armoury.materials()) {
            double score = Forging.metal(material);
            put.fact("material." + material.id() + ".hardness", material.hardness());
            put.fact("material." + material.id() + ".uses", material.durability());
            put.fact("material." + material.id() + ".score", Math.round(score * 100));
            put.fact("material." + material.id() + ".best", Math.round(100 * rules.score(best, material, true)));
        }
        for (var quality : armoury.qualities()) {
            put.fact("quality." + quality.id() + ".damage", quality.damage());
            put.fact("quality." + quality.id() + ".speed", quality.speed());
            put.fact("quality." + quality.id() + ".durability", quality.durability());
        }
        for (var slot : Slot.values()) {
            put.fact("count." + slot.key(), armoury.parts().stream().filter(part -> part.slot() == slot).count());
        }
        put.fact("count.families", armoury.families().size());
        return facts;
    }

    private static double edge(Forging rules, int passes) {
        // On an edged part the edge is 20% of the work; hammer (all hot) and quench (right) the other 80%.
        return (rules.process(new Forging.Work(1, 0, Forging.Quench.RIGHT, passes), true) - 0.8) / 0.2;
    }

    /**
     * The lowest score at which a part comes to {@code quality}, found by asking the rules: for each
     * hundredth, a piece of work and a metal that score exactly that (just over it), none of them
     * touched by the rules that overrule the score.
     */
    private static double threshold(Forging rules, String quality) {
        for (int hundredths = 24; hundredths <= 100; hundredths++) {
            if (Forging.LADDER.indexOf(qualityAt(rules, hundredths / 100.0 + 1e-6)) >= Forging.LADDER.indexOf(quality)) {
                return hundredths / 100.0;
            }
        }
        throw new AssertionError("no score gives " + quality);
    }

    private static String qualityAt(Forging rules, double score) {
        // Three pieces of work on a part with no edge, from poor to faultless; the metal makes up the rest of the score.
        for (var work : List.of(new Forging.Work(1, 3, Forging.Quench.NONE, 0), new Forging.Work(1, 1, Forging.Quench.RIGHT, 0),
                new Forging.Work(1, 0, Forging.Quench.RIGHT, 0))) {
            double metal = (score - Forging.PROCESS_SHARE * rules.process(work, false)) / (1 - Forging.PROCESS_SHARE);
            if (metal >= 0 && metal <= 1) {
                var material = new Material("probe", 0.85 + 0.25 * metal, 1, 1, 0);
                assertThat(rules.score(work, material, false)).isCloseTo(score, org.assertj.core.data.Offset.offset(1e-9));
                return rules.quality(work, material, false);
            }
        }
        throw new AssertionError("no work scores " + score);
    }

    private static double hurt(String source) {
        try {
            var text = Files.readString(Path.of("src", "main", "java", "com", "devscafe", "citymustgrow", "common", "forge", source));
            var matcher = Pattern.compile("hurtServer\\(level, level\\.damageSources\\(\\)\\.hotFloor\\(\\), (\\d+)f\\)").matcher(text);
            assertThat(matcher.find()).as("the burn in " + source).isTrue();
            return Integer.parseInt(matcher.group(1));
        } catch (IOException unreadable) {
            throw new java.io.UncheckedIOException(unreadable);
        }
    }

    private static void texts(JsonElement json, List<String> texts) {
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(each -> texts(each, texts));
        } else if (json.isJsonObject()) {
            for (var entry : json.getAsJsonObject().entrySet()) {
                boolean words = List.of("title", "subtitle", "text", "caption", "label").contains(entry.getKey());
                boolean cells = List.of("header", "rows").contains(entry.getKey());
                if (words && entry.getValue().isJsonPrimitive()) {
                    texts.add(entry.getValue().getAsString());
                } else if (cells) {
                    cells(entry.getValue(), texts);
                } else if (!entry.getKey().equals("facts")) {
                    texts(entry.getValue(), texts);
                }
            }
        }
    }

    private static void cells(JsonElement json, List<String> texts) {
        if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(each -> cells(each, texts));
        } else {
            texts.add(json.getAsString());
        }
    }

    private static boolean key(String text) {
        return text.startsWith("citymustgrow.") || text.startsWith("block.") || text.startsWith("item.");
    }

    @Test
    void everyFactOfTheBookIsWhatTheRulesSay() throws IOException {
        var truth = truth();
        var written = new TreeMap<String, String>();
        book().getAsJsonObject("facts").entrySet().forEach(fact -> written.put(fact.getKey(), fact.getValue().getAsString()));

        assertThat(written.keySet()).as("facts of the book this test does not know: add them to truth()").isSubsetOf(truth.keySet());
        for (var fact : written.entrySet()) {
            assertThat(fact.getValue()).as("the book's " + fact.getKey()).isEqualTo(truth.get(fact.getKey()));
        }
    }

    @Test
    void theBookWritesNoNumberOfItsOwnAndEveryWordIsInBothLanguages() throws IOException {
        var book = book();
        var facts = book.getAsJsonObject("facts").keySet();
        var texts = new ArrayList<String>();
        texts(book, texts);
        assertThat(texts).hasSizeGreaterThan(250);
        var anchors = new TreeSet<String>();
        for (var chapter : book.getAsJsonArray("chapters")) {
            String id = chapter.getAsJsonObject().get("id").getAsString();
            anchors.add(id);
            chapter.getAsJsonObject().getAsJsonArray("pages").forEach(page -> anchors.add(id + "/" + page.getAsJsonObject().get("id").getAsString()));
        }
        var english = json(ASSETS.resolve(Path.of("lang", "en_us.json")));
        var portuguese = json(ASSETS.resolve(Path.of("lang", "pt_pt.json")));
        var used = new TreeSet<String>();
        for (var text : texts) {
            var said = new ArrayList<String>();
            if (key(text)) {
                assertThat(english.has(text)).as("en_us has " + text).isTrue();
                assertThat(portuguese.has(text)).as("pt_pt has " + text).isTrue();
                if (text.startsWith("citymustgrow.guide.")) {
                    used.add(text);
                    said.add(english.get(text).getAsString());
                    said.add(portuguese.get(text).getAsString());
                }
            } else {
                said.add(text);
            }
            for (var words : said) {
                assertThat(FACT.matcher(words).replaceAll("")).as("a number written out in \"" + words + "\": make it a fact").doesNotContainPattern("[0-9]");
                var named = FACT.matcher(words);
                while (named.find()) {
                    assertThat(facts).as("fact named in \"" + words + "\"").contains(named.group(1));
                }
                var link = LINK.matcher(words);
                while (link.find()) {
                    assertThat(anchors).as("link in \"" + words + "\"").contains(link.group(1));
                }
            }
        }
        // Both languages name the same facts in each text, and no word of the book is left over in a language file.
        for (var key : used) {
            assertThat(named(portuguese.get(key).getAsString())).as(key).isEqualTo(named(english.get(key).getAsString()));
        }
        String prefix = "citymustgrow.guide." + BOOK + ".";
        var worded = new TreeSet<String>();
        english.keySet().stream().filter(key -> key.startsWith(prefix)).forEach(worded::add);
        assertThat(worded).isEqualTo(used);
        assertThat(portuguese.keySet().stream().filter(key -> key.startsWith(prefix)).toList()).containsExactlyInAnyOrderElementsOf(used);
        for (var key : List.of("item.citymustgrow.guide_book", "citymustgrow.guide_book.unreadable", "citymustgrow.guide_book.previous",
                "citymustgrow.guide_book.next", "citymustgrow.guide_book.contents", "citymustgrow.guide_book.back")) {
            assertThat(english.has(key) && portuguese.has(key)).as(key).isTrue();
        }
    }

    private static TreeSet<String> named(String words) {
        var named = new TreeSet<String>();
        var matcher = FACT.matcher(words);
        while (matcher.find()) {
            named.add(matcher.group(1));
        }
        return named;
    }

    private static void elements(JsonObject book, String type, List<JsonObject> found) {
        for (var chapter : book.getAsJsonArray("chapters")) {
            for (var page : chapter.getAsJsonObject().getAsJsonArray("pages")) {
                for (var element : page.getAsJsonObject().getAsJsonArray("elements")) {
                    if (element.getAsJsonObject().get("type").getAsString().equals(type)) {
                        found.add(element.getAsJsonObject());
                    }
                }
            }
        }
    }

    private static String id(JsonElement icon) {
        return icon == null || icon.isJsonNull() ? "" : icon.isJsonPrimitive() ? icon.getAsString() : icon.getAsJsonObject().get("id").getAsString();
    }

    @Test
    void everyRecipeIsDrawnAsTheDataPackHasItAndEveryItemAndTextureIsThere() throws IOException {
        var book = book();
        var recipes = new ArrayList<JsonObject>();
        elements(book, "recipe", recipes);
        var icons = new ArrayList<JsonElement>();
        var drawn = new TreeSet<String>();
        for (var shown : recipes) {
            String name = shown.get("recipe").getAsString();
            drawn.add(name);
            assertThat(name).startsWith("citymustgrow:");
            var recipe = json(DATA.resolve(Path.of("recipe", name.substring("citymustgrow:".length()) + ".json")));
            var grid = new ArrayList<String>();
            for (int cell = 0; cell < 9; cell++) {
                grid.add("");
            }
            boolean shapeless = recipe.get("type").getAsString().endsWith("shapeless");
            if (shapeless) {
                var ingredients = recipe.getAsJsonArray("ingredients");
                for (int index = 0; index < ingredients.size(); index++) {
                    grid.set(index, ingredients.get(index).getAsString());
                }
            } else {
                var pattern = recipe.getAsJsonArray("pattern");
                for (int row = 0; row < pattern.size(); row++) {
                    String line = pattern.get(row).getAsString();
                    for (int column = 0; column < line.length(); column++) {
                        if (line.charAt(column) != ' ') {
                            grid.set(row * 3 + column, recipe.getAsJsonObject("key").get(String.valueOf(line.charAt(column))).getAsString());
                        }
                    }
                }
            }
            grid.replaceAll(ingredient -> TAGS.getOrDefault(ingredient, ingredient));
            var shownGrid = new ArrayList<String>();
            shown.getAsJsonArray("grid").forEach(cell -> shownGrid.add(id(cell)));
            assertThat(shownGrid).as(name).isEqualTo(grid);
            assertThat(shown.get("shapeless").getAsBoolean()).as(name).isEqualTo(shapeless);
            var result = recipe.getAsJsonObject("result");
            assertThat(id(shown.get("result"))).as(name).isEqualTo(result.get("id").getAsString());
            if (result.has("components") && result.getAsJsonObject("components").has("citymustgrow:piece")) {
                String part = result.getAsJsonObject("components").getAsJsonObject("citymustgrow:piece").get("part").getAsString();
                assertThat(shown.get("label").getAsString()).isEqualTo("citymustgrow.weapon.part." + part);
                assertThat(shown.getAsJsonObject("result").getAsJsonArray("model")).isEqualTo(
                        result.getAsJsonObject("components").getAsJsonObject("minecraft:custom_model_data").getAsJsonArray("strings"));
            }
            shown.getAsJsonArray("grid").forEach(icons::add);
            icons.add(shown.get("result"));
        }
        // Every tool and station of the forge and every grip made at a table (the book itself has no recipe: a master hands it over).
        var wanted = new TreeSet<String>(List.of("citymustgrow:bloomery", "citymustgrow:forge", "citymustgrow:smiths_anvil", "citymustgrow:quench_tub",
                "citymustgrow:grinding_wheel", "citymustgrow:armourers_bench", "citymustgrow:smiths_hammer", "citymustgrow:smiths_tongs"));
        try (var parts = Files.list(DATA.resolve(Path.of("recipe", "part")))) {
            parts.forEach(file -> wanted.add("citymustgrow:part/" + file.getFileName().toString().replace(".json", "")));
        }
        assertThat(drawn).isEqualTo(wanted);

        var others = new ArrayList<JsonObject>();
        elements(book, "items", others);
        others.forEach(items -> items.getAsJsonArray("items").forEach(icons::add));
        var steps = new ArrayList<JsonObject>();
        elements(book, "steps", steps);
        steps.forEach(list -> list.getAsJsonArray("steps").forEach(step -> {
            if (step.getAsJsonObject().has("hold")) {
                icons.add(step.getAsJsonObject().get("hold"));
            }
        }));
        boolean vanilla = GuideBookTruthTest.class.getResource("/assets/minecraft/items/stick.json") != null;
        int checked = 0;
        for (var icon : icons) {
            String item = id(icon);
            if (item.isEmpty()) {
                continue;
            }
            checked++;
            if (item.startsWith("citymustgrow:")) {
                assertThat(ASSETS.resolve(Path.of("items", item.substring("citymustgrow:".length()) + ".json"))).as(item).exists();
            } else if (vanilla) {
                assertThat(GuideBookTruthTest.class.getResource("/assets/minecraft/items/" + item.substring("minecraft:".length()) + ".json"))
                        .as(item).isNotNull();
            }
            if (icon.isJsonObject() && icon.getAsJsonObject().has("model")) {
                for (var layer : icon.getAsJsonObject().getAsJsonArray("model")) {
                    assertThat(ASSETS.resolve(Path.of("textures", "item", "weapon", layer.getAsString() + ".png"))).as(item).exists();
                    assertThat(ASSETS.resolve(Path.of("models", "item", "weapon", layer.getAsString() + ".json"))).as(item).exists();
                }
            }
        }
        assertThat(checked).isGreaterThan(100);
        var images = new ArrayList<JsonObject>();
        elements(book, "image", images);
        for (var image : images) {
            String texture = image.get("texture").getAsString();
            assertThat(ASSETS.resolve(texture.substring(texture.indexOf(':') + 1))).as(texture).exists();
        }
    }

    @Test
    void theItemHasItsLooksAndTheCoverOfEachShippedBookIsTheOneItsFileSays() throws IOException {
        for (var asset : List.of("items/guide_book.json", "models/item/guide_book.json", "textures/item/guide_book_cover.png",
                "textures/item/guide_book_trim.png")) {
            assertThat(ASSETS.resolve(asset)).exists();
        }
        var model = json(ASSETS.resolve("models/item/guide_book.json")).getAsJsonObject("textures");
        assertThat(model.get("layer0").getAsString()).isEqualTo("citymustgrow:item/guide_book_cover");
        assertThat(model.get("layer1").getAsString()).isEqualTo("citymustgrow:item/guide_book_trim");
        assertThat(Guides.SHIPPED).containsKey(BOOK);
        for (var shipped : Guides.SHIPPED.entrySet()) {
            var file = json(ASSETS.resolve(Path.of("citymustgrow", "guide", shipped.getKey() + ".json")));
            assertThat(Integer.parseInt(file.get("cover").getAsString().substring(1), 16)).as(shipped.getKey()).isEqualTo(shipped.getValue());
            // No recipe writes a guide book: a master hands it over (decision aprendizes).
            assertThat(DATA.resolve(Path.of("recipe", "guide_book_" + shipped.getKey() + ".json"))).doesNotExist();
        }
    }

    /** What the book says in words, not numbers: each sentence named here with the rule that makes it true. */
    @Test
    void theBooksWorkedExamplesAreWhatTheRulesGive() {
        var rules = ForgeRules.shipped();
        var armoury = Armouries.shipped();
        var faultless = new Forging.Work(12, 0, Forging.Quench.RIGHT, rules.grindSweetFrom());
        // "faultless wrought iron ... balanced, one point short of good temper"; "it takes steel for good temper"; "even faultless steel is no masterwork".
        assertThat(rules.quality(faultless, armoury.material("wrought_iron").orElseThrow(), true)).isEqualTo("balanced");
        assertThat(Math.round(100 * rules.score(faultless, armoury.material("wrought_iron").orElseThrow(), true))).isEqualTo(77);
        assertThat(rules.quality(faultless, armoury.material("steel").orElseThrow(), true)).isEqualTo("tempered");
        // "Only pattern-welded and tempered steel reach a masterwork".
        for (var material : armoury.materials()) {
            boolean masterwork = rules.quality(faultless, material, true).equals("masterwork");
            assertThat(masterwork).as(material.id()).isEqualTo(List.of("pattern_welded_steel", "tempered_steel").contains(material.id()));
        }
        // "no bloomery or forge of yours makes them": the bloomery's three metals and the rules' ingots.
        assertThat(List.of(Stations.bloomMaterial(100, 0), Stations.bloomMaterial(100, 20), Stations.bloomMaterial(100, 60)))
                .containsExactly("poor_iron", "wrought_iron", "steel");
        assertThat(new TreeSet<>(rules.metals().values())).containsExactly("bronze", "wrought_iron");
        assertThat(rules.material("minecraft:copper_ingot")).contains("bronze");
        // "without the right quench nothing is better than balanced"; "4 flaws crack"; "a flawed part quenched white-hot cracks".
        var steel = armoury.material("tempered_steel").orElseThrow();
        assertThat(rules.quality(new Forging.Work(12, 0, Forging.Quench.NONE, rules.grindSweetFrom()), steel, true)).isEqualTo("balanced");
        assertThat(rules.quality(new Forging.Work(12, Forging.CRACKING_FLAWS, Forging.Quench.RIGHT, rules.grindSweetFrom()), steel, true)).isEqualTo("cracked");
        assertThat(rules.quality(new Forging.Work(12, 1, Forging.Quench.TOO_HOT, rules.grindSweetFrom()), steel, true)).isEqualTo("cracked");
        // "a thin edge is worse than one never ground"; "nothing you forge comes out rusty".
        assertThat(rules.process(new Forging.Work(1, 0, Forging.Quench.RIGHT, rules.grindSweetTo() + 1), true))
                .isLessThan(rules.process(new Forging.Work(1, 0, Forging.Quench.RIGHT, 0), true));
        // The table of the whole weapon's make, row by row.
        assertThat(assembled("balanced", null, "common", null)).isEqualTo("common");
        assertThat(assembled("balanced", "balanced", "common", "balanced")).isEqualTo("common");
        assertThat(assembled("tempered", "balanced", "common", "balanced")).isEqualTo("balanced");
        assertThat(assembled("tempered", "tempered", "common", "tempered")).isEqualTo("balanced");
        // "a weapon with a crafted (common) grip tops out at balanced": even with every forged part a masterwork.
        assertThat(assembled("masterwork", "masterwork", "common", "masterwork")).isEqualTo("tempered");
        assertThat(assembled("tempered", null, "common", null)).isEqualTo("balanced");
        assertThat(assembled("cracked", "masterwork", "masterwork", "masterwork")).isEqualTo("cracked");
        // "a journeyman fits grips and shafts of balanced make, a master of good temper"; "a master's faultless steel sword is of
        // good temper"; "a wrought spear that was common is balanced" at a journeyman's bench.
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.fittings(com.devscafe.citymustgrow.core.apprentice.Rank.NONE)).isEqualTo("common");
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.fittings(com.devscafe.citymustgrow.core.apprentice.Rank.APPRENTICE)).isEqualTo("common");
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.fittings(com.devscafe.citymustgrow.core.apprentice.Rank.JOURNEYMAN)).isEqualTo("balanced");
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.fittings(com.devscafe.citymustgrow.core.apprentice.Rank.MASTER)).isEqualTo("tempered");
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.best(rules, armoury.family("arming_sword").orElseThrow(),
                armoury.material("steel").orElseThrow(), com.devscafe.citymustgrow.core.apprentice.Rank.MASTER)).isEqualTo("tempered");
        assertThat(assembled("balanced", null, "balanced", null)).isEqualTo("balanced");
        // "twice that in steel; twice for balanced make, three times for good temper; nothing below common".
        var spearFamily = armoury.family("spear").orElseThrow();
        int plainSpear = com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(spearFamily, "wrought_iron", "common");
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(spearFamily, "steel", "common")).isEqualTo(2 * plainSpear);
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(spearFamily, "wrought_iron", "balanced")).isEqualTo(2 * plainSpear);
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(spearFamily, "wrought_iron", "tempered")).isEqualTo(3 * plainSpear);
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.worth(spearFamily, "wrought_iron", "rusty")).isZero();
        // "smiths' stalls ask a journeyman 90 in the hundred, a master 75".
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.price(100, com.devscafe.citymustgrow.core.apprentice.Rank.JOURNEYMAN)).isEqualTo(90);
        assertThat(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.price(100, com.devscafe.citymustgrow.core.apprentice.Rank.MASTER)).isEqualTo(75);
        // "the first tasks make a journeyman": the spear's chapter is the one that grants it.
        var smithsPath = com.devscafe.citymustgrow.common.apprentice.Crafts.shipped().get(com.devscafe.citymustgrow.core.apprentice.SmithsCraft.ID);
        assertThat(smithsPath.chapters().get(smithsPath.firstOf(com.devscafe.citymustgrow.core.apprentice.Rank.JOURNEYMAN) - 1).id()).isEqualTo("spear");
        // "Ore pays best in pairs": the bloomery's own sum, charge + charge / 2.
        assertThat(Stations.BLOOMERY_CHARGE + Stations.BLOOMERY_CHARGE / 2).isEqualTo(6);
        // The families' words: fastest and weakest, hardest cut, longest lasting, slowest.
        var families = armoury.families();
        assertThat(families.stream().max(java.util.Comparator.comparingDouble(f -> f.speed())).orElseThrow().id()).isEqualTo("dagger");
        assertThat(families.stream().min(java.util.Comparator.comparingDouble(f -> f.damage())).orElseThrow().id()).isEqualTo("dagger");
        assertThat(families.stream().max(java.util.Comparator.comparingDouble(f -> f.damage())).orElseThrow().id()).isEqualTo("two_handed_axe");
        assertThat(families.stream().max(java.util.Comparator.comparingInt(f -> f.durability())).orElseThrow().id()).isEqualTo("mace");
        assertThat(families.stream().min(java.util.Comparator.comparingDouble(f -> f.speed())).orElseThrow().id()).isEqualTo("pike");
        // "Small things take one unit": every guard, pommel and dagger blade.
        for (var part : armoury.parts()) {
            if (part.slot() == Slot.GUARD || part.slot() == Slot.POMMEL || part.fits("dagger") && part.slot() == Slot.HEAD) {
                assertThat(rules.need(part).orElseThrow().metal()).as(part.id()).isEqualTo(1);
            }
        }
        assertThat(rules.need(armoury.part("blade_type_xii").orElseThrow()).orElseThrow().metal()).isEqualTo(2);
    }

    private static String assembled(String head, String guard, String grip, String pommel) {
        var qualities = new EnumMap<Slot, String>(Slot.class);
        qualities.put(Slot.HEAD, head);
        qualities.put(Slot.GRIP, grip);
        if (guard != null) {
            qualities.put(Slot.GUARD, guard);
        }
        if (pommel != null) {
            qualities.put(Slot.POMMEL, pommel);
        }
        return Forging.assembled(qualities);
    }
}
