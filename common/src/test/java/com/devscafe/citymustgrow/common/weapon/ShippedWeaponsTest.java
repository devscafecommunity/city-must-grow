package com.devscafe.citymustgrow.common.weapon;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.weapon.Armoury;
import com.devscafe.citymustgrow.core.weapon.DamageKind;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The shipped weapons are whole (decision forja-e-armas): the data pack loads without a problem,
 * every family can be assembled in many ways within its historical limits, and every part has what
 * the game needs to show it: its layer on each frame it is drawn on, the layer's model, its case in
 * the composed item model and its name in both languages.
 */
class ShippedWeaponsTest {

    private static final Path ASSETS = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow");
    /** The fewest ways a shipped family can be assembled in any one material. */
    private static final int FEWEST_COMBINATIONS = 5;

    private static Armoury shipped;
    private static final List<String> PROBLEMS = new ArrayList<>();

    @BeforeAll
    static void load() throws URISyntaxException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var anyFile = ShippedWeaponsTest.class.getResource("/data/citymustgrow/citymustgrow/weapon_family/arming_sword.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            shipped = Armouries.load(resources, PROBLEMS::add);
        }
    }

    @Test
    void the_data_pack_loads_whole() {
        assertThat(PROBLEMS).isEmpty();
        assertThat(shipped.families()).hasSize(12);
        assertThat(shipped.materials()).hasSize(6);
        assertThat(shipped.qualities()).hasSize(6);
        var bySlot = new TreeMap<Slot, Integer>();
        shipped.parts().forEach(part -> bySlot.merge(part.slot(), 1, Integer::sum));
        assertThat(bySlot).containsEntry(Slot.HEAD, 48).containsEntry(Slot.GUARD, 11).containsEntry(Slot.GRIP, 20)
                .containsEntry(Slot.POMMEL, 10);
        // Every head hits somehow, and all three kinds of hit are there.
        var kinds = new TreeSet<DamageKind>();
        shipped.parts().stream().filter(part -> part.slot() == Slot.HEAD).forEach(part -> {
            assertThat(part.damage()).as(part.id()).isPresent();
            kinds.add(part.damage().get());
        });
        assertThat(kinds).containsExactly(DamageKind.values());
    }

    @Test
    void the_mods_own_files_read_the_same_without_a_data_pack() {
        var own = Armouries.shipped();

        assertThat(own.families()).containsExactlyElementsOf(shipped.families());
        assertThat(own.parts()).containsExactlyElementsOf(shipped.parts());
        assertThat(own.materials()).containsExactlyElementsOf(shipped.materials());
        assertThat(own.qualities()).containsExactlyElementsOf(shipped.qualities());
    }

    @Test
    void every_family_is_assembled_in_many_ways_and_every_part_is_used() {
        long recipes = 0;
        var used = new TreeSet<String>();
        var perFamily = new TreeMap<String, Integer>();
        for (var family : shipped.families()) {
            for (var material : shipped.materials()) {
                var combinations = shipped.combinations(family.id(), material.id(), "common");
                assertThat(combinations.size()).as(family.id() + " in " + material.id()).isGreaterThanOrEqualTo(FEWEST_COMBINATIONS);
                perFamily.merge(family.id(), combinations.size(), Integer::sum);
                recipes += (long) combinations.size() * shipped.qualities().size();
                for (var recipe : combinations) {
                    used.addAll(recipe.parts().values());
                    var stats = shipped.stats(recipe).orElseThrow();
                    assertThat(stats.massGrams()).as(recipe.toString()).isBetween(family.minMassGrams(), family.maxMassGrams());
                    assertThat(stats.attackDamage()).as(recipe.toString()).isBetween(2.0, 16.0);
                    assertThat(stats.attackSpeed()).as(recipe.toString()).isBetween(0.4, 3.2);
                    assertThat(stats.hold()).isEqualTo(family.hold());
                }
            }
        }
        assertThat(used).as("parts no valid weapon uses").containsExactlyInAnyOrderElementsOf(
                shipped.parts().stream().map(part -> part.id()).toList());
        // The count, by the rules themselves: families x parts that fit x materials x qualities.
        assertThat(recipes).as("valid recipes, per family in all materials: " + perFamily).isEqualTo(23_640L);
        // The limits do refuse: a bastard sword cannot take every blade with every furniture.
        var bastard = shipped.family("bastard_sword").orElseThrow();
        long every = 1;
        for (var slot : bastard.slots()) {
            every *= shipped.partsFor(bastard.id(), slot).size();
        }
        assertThat((long) shipped.combinations("bastard_sword", "wrought_iron", "common").size()).isLessThan(every);
    }

    @Test
    void every_part_has_its_layer_its_model_its_case_and_its_names() throws IOException {
        var item = GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("items", "weapon.json")))).getAsJsonObject("model");
        assertThat(item.get("type").getAsString()).isEqualTo("minecraft:composite");
        var cases = new TreeSet<String>();
        for (var select : item.getAsJsonArray("models")) {
            var chosen = select.getAsJsonObject();
            assertThat(chosen.get("type").getAsString()).isEqualTo("minecraft:select");
            assertThat(chosen.get("property").getAsString()).isEqualTo("minecraft:custom_model_data");
            for (var each : chosen.getAsJsonArray("cases")) {
                cases.add(each.getAsJsonObject().get("when").getAsString());
            }
        }
        var wanted = new TreeSet<String>();
        for (var family : shipped.families()) {
            for (var slot : family.slots()) {
                for (var part : shipped.partsFor(family.id(), slot)) {
                    wanted.add(family.frame() + "/" + part.id());
                }
            }
        }
        assertThat(cases).as("the cases of items/weapon.json").containsExactlyElementsOf(wanted);
        for (var layer : wanted) {
            assertThat(ASSETS.resolve(Path.of("textures", "item", "weapon", layer + ".png"))).exists();
            var model = ASSETS.resolve(Path.of("models", "item", "weapon", layer + ".json"));
            assertThat(model).exists();
            JsonObject parsed = GsonHelper.parse(Files.readString(model));
            assertThat(parsed.get("parent").getAsString()).isEqualTo("minecraft:item/handheld");
            assertThat(parsed.getAsJsonObject("textures").get("layer0").getAsString()).isEqualTo("citymustgrow:item/weapon/" + layer);
        }
        for (var language : List.of("pt_pt", "en_us")) {
            var words = GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("lang", language + ".json"))));
            var keys = new ArrayList<String>();
            shipped.parts().forEach(part -> keys.add("citymustgrow.weapon.part." + part.id()));
            shipped.families().forEach(family -> keys.add("citymustgrow.weapon.family." + family.id()));
            shipped.materials().forEach(material -> keys.add("citymustgrow.weapon.material." + material.id()));
            shipped.qualities().forEach(quality -> keys.add("citymustgrow.weapon.quality." + quality.id()));
            for (var kind : DamageKind.values()) {
                keys.add("citymustgrow.weapon.damage." + kind.key());
                keys.add("death.attack.citymustgrow." + kind.key());
            }
            for (var tab : com.devscafe.citymustgrow.common.item.CreativeTabs.values()) {
                keys.add("citymustgrow.item_group." + tab.id().getPath());
            }
            keys.add("citymustgrow.weapon.name");
            keys.add("citymustgrow.weapon.name.plain");
            assertThat(keys.stream().filter(key -> !words.has(key)).toList()).as("unworded in " + language).isEmpty();
        }
    }
}
