package com.devscafe.citymustgrow.common.forge;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.core.weapon.Forging;
import com.devscafe.citymustgrow.core.weapon.Refusal;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.devscafe.citymustgrow.protocol.ArmourersBenchMenu;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/**
 * The forge as shipped (decision forja-e-armas, phase 2): its rules load, every metal part can be
 * forged and every family had whole, and every new block and item has its model, blockstate, loot
 * table, recipe and name in both languages.
 */
class ShippedForgeTest {

    private static final Path ASSETS = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow");
    private static final Path DATA = Path.of("src", "main", "resources", "data");
    private static final List<String> STATIONS = List.of("bloomery", "forge", "smiths_anvil", "quench_tub", "grinding_wheel", "armourers_bench");
    private static final List<String> ITEMS = List.of("weapon_part", "workpiece", "iron_bloom", "smiths_hammer", "smiths_tongs");

    private static List<String> craftedParts() throws IOException {
        var crafted = new ArrayList<String>();
        try (var files = Files.list(DATA.resolve(Path.of("citymustgrow", "recipe", "part")))) {
            for (var file : files.sorted().toList()) {
                var recipe = GsonHelper.parse(Files.readString(file));
                var result = recipe.getAsJsonObject("result");
                assertThat(result.get("id").getAsString()).isEqualTo("citymustgrow:weapon_part");
                var components = result.getAsJsonObject("components");
                String part = components.getAsJsonObject("citymustgrow:piece").get("part").getAsString();
                assertThat(file.getFileName().toString()).isEqualTo(part + ".json");
                String layer = components.getAsJsonObject("minecraft:custom_model_data").getAsJsonArray("strings").get(0).getAsString();
                assertThat(ASSETS.resolve(Path.of("models", "item", "weapon", layer + ".json"))).as("icon of " + part).exists();
                crafted.add(part);
            }
        }
        return crafted;
    }

    @Test
    void theShippedRulesLoadAndSayWhichItemsAreMetal() {
        var rules = ForgeRules.shipped();
        assertThat(rules).isNotEqualTo(Forging.DEFAULTS);
        assertThat(rules.material("minecraft:iron_ingot")).contains("wrought_iron");
        var armoury = Armouries.shipped();
        assertThat(rules.metals().values()).allMatch(material -> armoury.material(material).isPresent());
        assertThat(rules.overrides().keySet()).allMatch(part -> armoury.part(part).isPresent());
        assertThat(List.of("poor_iron", "wrought_iron", "steel")).allMatch(material -> armoury.material(material).isPresent());
    }

    @Test
    void everyMetalPartIsForgedAndEveryFamilyCanBeHadWhole() throws IOException {
        var rules = ForgeRules.shipped();
        var armoury = Armouries.shipped();
        int forged = 0;
        for (var part : armoury.parts()) {
            var need = rules.need(part);
            assertThat(need.isPresent()).as(part.id()).isEqualTo(part.slot() != Slot.GRIP);
            if (need.isPresent()) {
                assertThat(need.get().blows()).isPositive();
                assertThat(need.get().metal()).isBetween(1, 6);
                forged++;
            }
        }
        var crafted = craftedParts();
        assertThat(forged).isEqualTo(69);
        assertThat(crafted).hasSize(20);
        assertThat(crafted).allMatch(part -> armoury.part(part).filter(known -> known.slot() == Slot.GRIP).isPresent());
        assertThat(rules.unobtainable(armoury, crafted)).isEmpty();
        assertThat(rules.unobtainable(armoury, List.of())).isNotEmpty();
        assertThat(rules.templates(armoury, 1)).isNotEmpty();
    }

    @Test
    void theMenusReasonsAreTheCoresInOrder() {
        var reasons = new ArrayList<String>();
        for (var reason : Refusal.Reason.values()) {
            reasons.add(reason.name().toLowerCase(Locale.ROOT));
            assertThat(BenchMenus.bit(reason)).isEqualTo(reason.ordinal());
        }
        assertThat(ArmourersBenchMenu.REASONS).isEqualTo(reasons);
    }

    @Test
    void everyStationAndItemHasItsAssetsAndNames() throws IOException {
        var words = List.of(GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("lang", "pt_pt.json")))),
                GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("lang", "en_us.json")))));
        for (var station : STATIONS) {
            var states = GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("blockstates", station + ".json"))));
            for (var variant : states.getAsJsonObject("variants").entrySet()) {
                String model = variant.getValue().getAsJsonObject().get("model").getAsString().replace("citymustgrow:block/", "");
                assertThat(ASSETS.resolve(Path.of("models", "block", model + ".json"))).exists();
            }
            assertThat(ASSETS.resolve(Path.of("items", station + ".json"))).exists();
            assertThat(DATA.resolve(Path.of("citymustgrow", "loot_table", "blocks", station + ".json"))).exists();
            assertThat(DATA.resolve(Path.of("citymustgrow", "recipe", station + ".json"))).exists();
            String tools = Files.readString(DATA.resolve(Path.of("minecraft", "tags", "block", "mineable", "pickaxe.json")))
                    + Files.readString(DATA.resolve(Path.of("minecraft", "tags", "block", "mineable", "axe.json")));
            assertThat(tools).contains("citymustgrow:" + station);
            for (var language : words) {
                assertThat(language.has("block.citymustgrow." + station)).as(station).isTrue();
            }
        }
        for (var item : ITEMS) {
            assertThat(ASSETS.resolve(Path.of("items", item + ".json"))).exists();
            for (var language : words) {
                assertThat(language.has("item.citymustgrow." + item)).as(item).isTrue();
            }
            if (!item.equals("weapon_part")) {
                assertThat(ASSETS.resolve(Path.of("models", "item", item + ".json"))).exists();
                assertThat(ASSETS.resolve(Path.of("textures", "item", item + ".png"))).exists();
            }
        }
        assertThat(DATA.resolve(Path.of("citymustgrow", "recipe", "smiths_hammer.json"))).exists();
        assertThat(DATA.resolve(Path.of("citymustgrow", "recipe", "smiths_tongs.json"))).exists();
        var cases = new TreeSet<String>();
        GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("items", "weapon_part.json")))).getAsJsonObject("model")
                .getAsJsonArray("cases").forEach(each -> cases.add(each.getAsJsonObject().get("when").getAsString()));
        for (var part : Armouries.shipped().parts()) {
            assertThat(cases.stream().anyMatch(each -> each.endsWith("/" + part.id()))).as("icon case of " + part.id()).isTrue();
        }
    }

    @Test
    void everyStepsWordsAreInBothLanguagesAndTheSame() throws IOException {
        var pt = GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("lang", "pt_pt.json"))));
        var en = GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("lang", "en_us.json"))));
        String source = Files.readString(Path.of("src", "main", "java", "com", "devscafe", "citymustgrow", "common", "forge", "Stations.java"));
        var said = new TreeSet<String>();
        var step = Pattern.compile("Step\\.(?:no|yes)\\(([^;]*?)[,)]").matcher(source);
        while (step.find()) {
            var key = Pattern.compile("\"([a-z_.]+)\"").matcher(step.group(1));
            while (key.find()) {
                if (!key.group(1).endsWith(".")) {
                    said.add("citymustgrow.forge." + key.group(1));
                }
            }
        }
        for (var band : List.of("cold", "warm", "red", "white")) {
            said.add("citymustgrow.forge.taken." + band);
            said.add("citymustgrow.forge.heat." + band);
        }
        for (var quench : Forging.Quench.values()) {
            said.add("citymustgrow.forge.quench." + quench.key());
            if (quench != Forging.Quench.NONE) {
                said.add("citymustgrow.forge.tub." + quench.key());
            }
        }
        for (var edge : Forging.Edge.values()) {
            said.add("citymustgrow.forge.edge." + edge.key());
            said.add("citymustgrow.forge.grind." + edge.key());
        }
        for (var reason : ArmourersBenchMenu.REASONS) {
            said.add("citymustgrow.forge.refusal." + reason);
        }
        assertThat(said).hasSizeGreaterThan(60);
        assertThat(said.stream().filter(key -> !pt.has(key)).toList()).as("unworded in pt_pt").isEmpty();
        assertThat(said.stream().filter(key -> !en.has(key)).toList()).as("unworded in en_us").isEmpty();
        var forgePt = new TreeSet<String>();
        var forgeEn = new TreeSet<String>();
        pt.keySet().stream().filter(key -> key.startsWith("citymustgrow.forge.")).forEach(forgePt::add);
        en.keySet().stream().filter(key -> key.startsWith("citymustgrow.forge.")).forEach(forgeEn::add);
        assertThat(forgePt).isEqualTo(forgeEn);
    }
}
