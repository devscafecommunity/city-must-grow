package com.devscafe.citymustgrow.common.apprentice;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.common.forge.ForgeRules;
import com.devscafe.citymustgrow.common.guide.Guides;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.core.apprentice.Chapter;
import com.devscafe.citymustgrow.core.apprentice.Craft;
import com.devscafe.citymustgrow.core.apprentice.CraftEvent;
import com.devscafe.citymustgrow.core.apprentice.Goal;
import com.devscafe.citymustgrow.core.apprentice.Rank;
import com.devscafe.citymustgrow.core.apprentice.Scales;
import com.devscafe.citymustgrow.core.apprentice.SmithsCraft;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/**
 * The paths as shipped (decision aprendizes): they load, every line they say is worded in both
 * languages, every goal names things the game has, every threshold can be reached with the real
 * rules at the rank the chapter is done at, and the readable copy of the path in the docs is what
 * the data says ({@code APPRENTICE_DOC=1} writes it again).
 */
class ShippedApprenticeshipsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Path GUIDES = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "citymustgrow", "guide");
    private static final Path DOC = Path.of("..", "docs", "decisions", "aprendizes-caminho-do-ferreiro.md");
    private static final List<String> STATIONS = List.of("bloomery", "forge", "smiths_anvil", "quench_tub", "grinding_wheel", "armourers_bench");
    private static final List<String> TRAITS = List.of("generosity", "honesty", "mercy", "valor");
    private static final List<String> WORDS = List.of("station", "step", "done", "band", "slot", "material", "quench", "edge",
            "family", "to", "who", "part");
    private static final List<String> NUMBERS = List.of("quality", "metal", "cold_blows", "hot_blows", "grinding", "tongs", "own");

    private static JsonObject lang(String name) throws IOException {
        return GsonHelper.parse(Files.readString(LANG.resolve(name + ".json")));
    }

    private static Craft smith() {
        return Crafts.shipped().get(SmithsCraft.ID);
    }

    /** Every line a craft says, by the convention of its keys. */
    static List<String> lines(Craft craft) {
        var keys = new ArrayList<String>();
        for (var general : List.of("name", "path", "armoury", "sell.offer", "sell.sold", "sell.no_demand", "sell.no_coin", "sell.not_wanted", "offer", "taken", "not_this", "abandon_ask", "stay", "taken_on", "taken_back", "new_master", "colleague", "refuse.bound",
                "refuse.anothers", "refuse.too_soon", "refuse.unwelcome", "abandon", "not_yet", "late", "book_again", "book_poor",
                "greet.journeyman", "greet.master")) {
            keys.add(craft.key(general));
        }
        for (var chapter : craft.chapters()) {
            String at = chapter.id() + ".";
            keys.add(craft.key(at + "title"));
            keys.add(craft.key(at + "brief"));
            keys.add(craft.key(at + "done"));
            var goals = new ArrayList<>(chapter.goals());
            goals.addAll(chapter.otherwise());
            goals.forEach(goal -> keys.add(craft.key(at + "goal." + goal.id())));
            chapter.remarks().forEach(remark -> keys.add(craft.key(at + "remark." + remark.id())));
            if (!chapter.otherwise().isEmpty()) {
                keys.add(craft.key(at + "otherwise"));
                keys.add(craft.key(at + chapter.needs()));
            }
            chapter.choice().ifPresent(choice -> {
                keys.add(craft.key(at + "choose"));
                choice.options().forEach(option -> {
                    keys.add(craft.key(at + "choice." + option.id()));
                    keys.add(craft.key(at + "chose." + option.id()));
                });
            });
        }
        return keys.stream().distinct().toList();
    }

    @Test
    void theSmithsPathLoadsWithItsRanksInOrder() {
        assertThat(Crafts.shipped().keySet()).containsExactlyElementsOf(Crafts.SHIPPED);
        var smith = smith();
        assertThat(smith.profession()).isEqualTo("minecraft:weaponsmith");
        assertThat(smith.book()).isEqualTo(Guides.MAN_AT_FORGE);
        assertThat(Guides.SHIPPED).containsKey(smith.book());
        assertThat(smith.chapters()).extracting(Chapter::id).containsExactly("fire", "bloom", "heat", "blows", "quench", "wheel",
                "spear", "travel", "order", "masterpiece");
        assertThat(smith.rankAt(6)).isEqualTo(Rank.APPRENTICE);
        assertThat(smith.rankAt(7)).isEqualTo(Rank.JOURNEYMAN);
        assertThat(smith.chapters().get(9).grants()).isEqualTo(Rank.MASTER);
        assertThat(smith.abandonDays()).isPositive();
        assertThat(Crafts.taughtBy("minecraft:weaponsmith")).contains(smith);
    }

    @Test
    void aPathIsWrittenAsItIsRead() {
        var smith = smith();
        var written = Crafts.CRAFT.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, id -> smith).result().orElseThrow();
        assertThat(written.toString()).contains("\"quality\":\"balanced\"").contains("\"metal\":\"steel\"");
        var again = Crafts.parse(new StringReader(written.toString())).orElseThrow().apply(SmithsCraft.ID);
        assertThat(again).isEqualTo(smith);
        assertThat(Crafts.parse(new StringReader("{\"profession\":\"x\",\"chapters\":[{\"id\":\"a\",\"grants\":\"master\",\"goals\":"
                + "[{\"id\":\"g\",\"event\":\"forge\",\"min\":{\"quality\":\"shiny\"}}]}]}"))).as("a quality nobody knows").isEmpty();
    }

    @Test
    void everyLineOfEveryPathIsWordedInBothLanguagesAndNoLineIsLeftOver() throws IOException {
        var english = lang("en_us");
        var portuguese = lang("pt_pt");
        var said = new TreeSet<String>();
        for (var craft : Crafts.shipped().values()) {
            for (var key : lines(craft)) {
                said.add(key);
                assertThat(english.has(key)).as("en_us " + key).isTrue();
                assertThat(portuguese.has(key)).as("pt_pt " + key).isTrue();
                assertThat(english.get(key).getAsString()).as(key).isNotBlank();
                assertThat(portuguese.get(key).getAsString()).as(key).isNotBlank().isNotEqualTo(english.get(key).getAsString());
            }
        }
        for (var key : english.keySet()) {
            if (key.startsWith("citymustgrow.apprentice." + SmithsCraft.ID + ".") && !key.endsWith(".spear.carried")) {
                assertThat(said).as("a line nobody says").contains(key);
            }
        }
    }

    @Test
    void everyGoalNamesThingsTheGameHas() throws IOException {
        var armoury = Armouries.shipped();
        var guide = GsonHelper.parse(Files.readString(GUIDES.resolve(smith().book() + ".json")));
        var chapters = new TreeSet<String>();
        guide.getAsJsonArray("chapters").forEach(each -> chapters.add(each.getAsJsonObject().get("id").getAsString()));
        for (var chapter : smith().chapters()) {
            assertThat(chapters).as("the book's chapter for " + chapter.id()).contains(chapter.guide());
            var all = new ArrayList<Goal>(chapter.goals());
            all.addAll(chapter.otherwise());
            all.addAll(chapter.remarks());
            assertThat(all.stream().map(Goal::id).filter(id -> chapter.goals().stream().anyMatch(goal -> goal.id().equals(id))
                    && chapter.remarks().stream().anyMatch(remark -> remark.id().equals(id)))).as("a goal and a remark of one name").isEmpty();
            for (var goal : all) {
                String what = chapter.id() + "/" + goal.id();
                assertThat(goal.event()).as(what).isIn(CraftEvent.FORGE, CraftEvent.TALK, CraftEvent.DELIVER);
                assertThat(WORDS).as(what).containsAll(goal.is().keySet());
                assertThat(NUMBERS).as(what).containsAll(goal.min().keySet()).containsAll(goal.max().keySet());
                goal.is().forEach((word, value) -> {
                    switch (word) {
                        case "station" -> assertThat(STATIONS).as(what).contains(value);
                        case "family" -> assertThat(armoury.family(value)).as(what).isPresent();
                        case "material" -> assertThat(armoury.material(value)).as(what).isPresent();
                        case "slot" -> assertThat(value).as(what).isIn("head", "guard", "grip", "pommel");
                        case "band" -> assertThat(value).as(what).isIn("cold", "warm", "red", "white");
                        case "quench" -> assertThat(value).as(what).isIn("right", "too_hot", "too_cold");
                        case "edge" -> assertThat(value).as(what).isIn("dull", "keen", "thin");
                        case "step" -> assertThat(ForgeSteps.KNOWN).as(what).contains(value);
                        case "to" -> assertThat(value).as(what).isIn("master", "armoury");
                        case "who" -> assertThat(value).as(what).isIn("master", Chapter.OTHER_MASTER);
                        default -> { }
                    }
                });
                for (var bounds : List.of(goal.min(), goal.max())) {
                    bounds.forEach((number, place) -> {
                        if (!Scales.ladder(number).isEmpty()) {
                            assertThat(place).as(what + " " + number).isBetween(0, Scales.ladder(number).size() - 1);
                        }
                    });
                }
            }
            chapter.choice().ifPresent(choice -> choice.options().forEach(option ->
                    assertThat(TRAITS).as(chapter.id()).containsAll(option.conduct().keySet())));
        }
        assertThat(Scales.METALS).allMatch(metal -> armoury.material(metal).isPresent());
        assertThat(armoury.materials()).as("every metal has its place on the ladder").hasSameSizeAs(Scales.METALS);
        for (int place = 1; place < Scales.METALS.size(); place++) {
            assertThat(armoury.material(Scales.METALS.get(place)).orElseThrow().hardness()).as("the ladder rises by hardness")
                    .isGreaterThan(armoury.material(Scales.METALS.get(place - 1)).orElseThrow().hardness());
        }
    }

    @Test
    void everyThresholdCanBeReachedAtTheRankItsChapterIsDoneAt() {
        var armoury = Armouries.shipped();
        var rules = ForgeRules.shipped();
        var smith = smith();
        int steel = Scales.place(Scales.METAL, "steel").orElseThrow();
        for (int index = 0; index < smith.chapters().size(); index++) {
            var chapter = smith.chapters().get(index);
            var rank = smith.rankAt(index);
            var asked = new ArrayList<Goal>(chapter.goals());
            asked.addAll(chapter.otherwise());
            for (var goal : asked) {
                String what = chapter.id() + "/" + goal.id();
                int metal = goal.min().getOrDefault(Scales.METAL, 0);
                assertThat(metal).as(what + ": a bloomery gives steel at best").isLessThanOrEqualTo(steel);
                String family = goal.is().get("family");
                if (family != null && goal.min().containsKey(Scales.QUALITY)) {
                    for (int place = Math.max(metal, Scales.place(Scales.METAL, "wrought_iron").orElseThrow()); place <= steel; place++) {
                        String name = Scales.METALS.get(place);
                        if (name.equals("bronze")) {
                            continue;
                        }
                        String best = SmithsCraft.best(rules, armoury.family(family).orElseThrow(), armoury.material(name).orElseThrow(), rank);
                        assertThat(Forging.LADDER.indexOf(best)).as(what + " in " + name + " at " + rank + " comes to " + best)
                                .isGreaterThanOrEqualTo(goal.min().get(Scales.QUALITY));
                    }
                }
                if (goal.max().containsKey("cold_blows")) {
                    assertThat(goal.max().get("cold_blows")).as(what).isBetween(0, Forging.CRACKING_FLAWS - 1);
                }
            }
        }
        var sword = armoury.family("arming_sword").orElseThrow();
        var metal = armoury.material("steel").orElseThrow();
        assertThat(SmithsCraft.best(rules, sword, metal, Rank.NONE)).as("the cap of someone who is no smith").isEqualTo("balanced");
        assertThat(SmithsCraft.best(rules, sword, metal, Rank.MASTER)).as("a master's faultless steel sword").isEqualTo("tempered");
        var spear = armoury.family("spear").orElseThrow();
        var iron = armoury.material("wrought_iron").orElseThrow();
        assertThat(SmithsCraft.best(rules, spear, iron, Rank.APPRENTICE)).isEqualTo("common");
        assertThat(SmithsCraft.best(rules, spear, iron, Rank.JOURNEYMAN)).isEqualTo("balanced");
    }

    @Test
    void theArmouryPaysASmithByFamilyMetalAndMake() {
        var armoury = Armouries.shipped();
        var spear = armoury.family("spear").orElseThrow();
        var sword = armoury.family("arming_sword").orElseThrow();
        assertThat(SmithsCraft.worth(spear, "wrought_iron", "common")).isEqualTo(2);
        assertThat(SmithsCraft.worth(spear, "wrought_iron", "balanced")).isEqualTo(4);
        assertThat(SmithsCraft.worth(spear, "steel", "balanced")).isEqualTo(8);
        assertThat(SmithsCraft.worth(sword, "wrought_iron", "common")).isEqualTo(3);
        assertThat(SmithsCraft.worth(sword, "steel", "tempered")).isEqualTo(18);
        assertThat(SmithsCraft.worth(sword, "steel", "rusty")).as("work below common is not bought").isZero();
        assertThat(SmithsCraft.worth(sword, "steel", "cracked")).isZero();
        // Whatever is sold, the price is paid in one stack of emeralds.
        for (var family : armoury.families()) {
            assertThat(SmithsCraft.worth(family, "tempered_steel", "masterwork")).as(family.id()).isBetween(1, 64);
        }
    }

    @Test
    void theReadableCopyOfThePathIsWhatTheDataSays() throws IOException {
        String now = PathDocument.of(smith(), lang("pt_pt"), lang("en_us"));
        if (System.getenv("APPRENTICE_DOC") != null) {
            Files.writeString(DOC, now);
        }
        assertThat(DOC).as("run with APPRENTICE_DOC=1 to write it").exists();
        assertThat(Files.readString(DOC)).as("docs/decisions/aprendizes-caminho-do-ferreiro.md is stale: run with APPRENTICE_DOC=1")
                .isEqualTo(now);
    }

    @Test
    void theForgesStepsAreNamedFromTheWordsOfTheStations() {
        assertThat(ForgeSteps.step("bloomery.lit")).isEqualTo("light");
        assertThat(ForgeSteps.step("forge.stoked_unlit")).isEqualTo("stoke");
        assertThat(ForgeSteps.step("taken.red")).isEqualTo("take");
        assertThat(ForgeSteps.step("anvil.forged")).isEqualTo("forged");
        assertThat(ForgeSteps.step("tub.cracked")).isEqualTo("quench");
        assertThat(ForgeSteps.step("grind.keen")).isEqualTo("grind");
        assertThat(ForgeSteps.step("anvil.no_hammer")).isEqualTo("no_hammer");
        assertThat(Map.of("a", 1)).isNotEmpty();
    }
}
