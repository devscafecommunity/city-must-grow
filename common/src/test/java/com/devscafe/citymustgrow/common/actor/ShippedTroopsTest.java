package com.devscafe.citymustgrow.common.actor;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.defense.troop.Troop;
import com.devscafe.citymustgrow.core.defense.troop.TroopLine;
import com.devscafe.citymustgrow.core.defense.troop.TroopTree;
import com.devscafe.citymustgrow.core.village.Landscape;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** The troop trees the mod ships (decision arvores-de-tropas): whole, named, skinned, and personas for the rest of the mod. */
class ShippedTroopsTest {

    private static final Path LANG = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow", "lang");
    private static final Path SKINS = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow",
            "textures", "entity", "people");

    private static PersonaFiles.Loaded loaded;
    private static Path data;

    @BeforeAll
    static void load() throws URISyntaxException {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var anyFile = ShippedTroopsTest.class.getResource("/data/citymustgrow/citymustgrow/persona/guard.json");
        var root = Path.of(anyFile.toURI()).getParent().getParent().getParent().getParent().getParent();
        data = root.resolve("data/citymustgrow/citymustgrow");
        var pack = new PathPackResources(new PackLocationInfo("citymustgrow", Component.literal("test"),
                PackSource.BUILT_IN, Optional.empty()), root);
        try (var resources = new MultiPackResourceManager(PackType.SERVER_DATA, List.of(pack))) {
            loaded = PersonaFiles.loadAll(resources);
        }
    }

    private static TroopTree tree() {
        return loaded.tree();
    }

    @Test
    void every_troop_file_loads_and_the_trees_are_whole() throws IOException {
        long files;
        try (Stream<Path> walk = Files.walk(data.resolve("troop"))) {
            files = walk.filter(file -> file.toString().endsWith(".json")).count();
        }
        assertThat(tree().troops()).hasSize((int) files);
        assertThat(tree().problems()).isEmpty();
    }

    @Test
    void eight_cultures_of_fifteen_troops_or_more_over_a_hundred_in_all() {
        var counts = new TreeMap<String, Integer>();
        tree().troops().forEach(troop -> counts.merge(troop.culture().path(), 1, Integer::sum));
        assertThat(counts).containsOnlyKeys("badlands", "desert", "jungle", "plains", "savanna", "snowy", "swamp", "taiga");
        assertThat(counts.values()).allMatch(count -> count >= 15 && count <= 20);
        assertThat(tree().troops().size()).isGreaterThan(100);
        // Every culture's tree climbs to the sixth tier somewhere, and crossbows only where the culture has them.
        tree().cultures().forEach(culture -> assertThat(tree().of(culture.id()).stream().mapToInt(Troop::tier).max().orElse(0))
                .as(culture.id().toString()).isEqualTo(Troop.MAX_TIER));
        assertThat(tree().cultures().stream().filter(culture -> tree().of(culture.id()).stream()
                .anyMatch(troop -> troop.line() == TroopLine.CROSSBOW)).map(culture -> culture.id().path()).toList())
                .containsExactlyInAnyOrder("badlands", "desert", "plains");
    }

    @Test
    void every_landscape_has_a_culture_of_its_own() {
        for (var landscape : Landscape.values()) {
            assertThat(tree().cultures().stream().filter(culture -> culture.landscapes().contains(landscape)).count())
                    .as(landscape.name()).isEqualTo(1);
        }
        assertThat(tree().cultureOf(Landscape.DESERT).orElseThrow().id().path()).isEqualTo("desert");
        assertThat(tree().cultureOf(Landscape.MOUNTAIN).orElseThrow().id().path()).isEqualTo("taiga");
    }

    @Test
    void every_troop_is_a_fighting_persona_that_holds_what_its_role_says() {
        tree().troops().forEach(troop -> {
            var persona = loaded.personas().get(troop.id());
            assertThat(persona).as(troop.id().toString()).isNotNull();
            assertThat(persona.combatant()).as(troop.id().toString()).isTrue();
            var hand = persona.equipment().get(EquipmentSlot.MAINHAND);
            var bow = persona.bows().get(EquipmentSlot.MAINHAND);
            var ranged = hand == Items.CROSSBOW || bow != null;
            assertThat(ranged).as(troop.id() + " holds " + hand).isEqualTo(troop.ranged());
            assertThat(troop.line() == TroopLine.ARCHER ? bow != null : bow == null)
                    .as(troop.id() + " is an archer line bow holder").isTrue();
            assertThat(troop.ranged()).isEqualTo(troop.line() == TroopLine.ARCHER || troop.line() == TroopLine.CROSSBOW);
        });
    }

    /** Decision forja-e-armas §7: every hand-to-hand troop holds a weapon of ours that the shipped armoury can make. */
    @Test
    void every_melee_troop_holds_a_weapon_of_ours_by_its_tier_and_the_armoury_can_make_it() {
        var armoury = com.devscafe.citymustgrow.common.weapon.Armouries.shipped();
        var kinds = new TreeSet<String>();
        tree().troops().forEach(troop -> {
            var persona = loaded.personas().get(troop.id());
            var arm = persona.arms().get(EquipmentSlot.MAINHAND);
            assertThat(arm != null).as(troop.id() + " holds a weapon of ours").isEqualTo(!troop.ranged());
            assertThat(persona.arms().keySet()).as(troop.id().toString()).isSubsetOf(EquipmentSlot.MAINHAND);
            persona.arms().values().forEach(asked -> assertThat(asked.problems(armoury)).as(troop.id() + " " + asked).isEmpty());
            if (arm == null) {
                return;
            }
            kinds.add(arm.family());
            assertThat(persona.equipment()).as(troop.id().toString()).doesNotContainKey(EquipmentSlot.MAINHAND);
            // Recruits and militia carry poor iron, the top of a line steel; nothing better than its tier.
            assertThat(arm.material()).as(troop.id().toString())
                    .isEqualTo(troop.tier() <= 2 ? "poor_iron" : troop.tier() <= 4 ? "wrought_iron" : "steel");
            assertThat(arm.quality()).as(troop.id().toString())
                    .isEqualTo(List.of("rusty", "common", "common", "balanced", "balanced", "tempered").get(troop.tier() - 1));
            if (troop.tier() <= 2) {
                assertThat(arm.family()).as(troop.id().toString()).isIn("messer", "spear", "one_handed_axe");
            }
            // A shield hand leaves one hand for the weapon.
            if (persona.equipment().get(EquipmentSlot.OFFHAND) == Items.SHIELD) {
                assertThat(armoury.family(arm.family()).orElseThrow().hold())
                        .as(troop.id().toString()).isIn(com.devscafe.citymustgrow.core.weapon.Hold.ONE_HAND,
                                com.devscafe.citymustgrow.core.weapon.Hold.POLE);
                assertThat(arm.family()).as(troop.id().toString()).isNotIn("pike", "halberd");
            }
            // Each soldier's own weapon is a valid one of that kind.
            for (long seed = 0; seed < 8; seed++) {
                var recipe = arm.recipe(armoury, seed).orElseThrow();
                assertThat(armoury.valid(recipe)).as(troop.id() + " " + recipe).isTrue();
            }
        });
        assertThat(kinds).containsExactlyInAnyOrder("arming_sword", "halberd", "messer", "one_handed_axe", "pike", "spear");
        assertThat(tree().troops().stream().filter(troop -> !troop.ranged()).count()).isEqualTo(93);
    }

    @Test
    void the_old_guard_personas_load_and_are_troops_of_the_plains() {
        assertThat(loaded.personas()).containsKeys(ResourceId.parse("citymustgrow:guard"), ResourceId.parse("citymustgrow:archer"),
                ResourceId.parse("citymustgrow:heavy_guard"), ResourceId.parse("citymustgrow:spotter"),
                ResourceId.parse("citymustgrow:cleric"));
        assertThat(tree().troop(ResourceId.parse("citymustgrow:guard")).orElseThrow().id().path()).isEqualTo("troop/plains/footman");
        assertThat(tree().troop(ResourceId.parse("citymustgrow:archer")).orElseThrow().line()).isEqualTo(TroopLine.ARCHER);
        assertThat(tree().troop(ResourceId.parse("citymustgrow:heavy_guard")).orElseThrow().tier()).isEqualTo(4);
        // The founding garrison of a plains village is what the guards of old were: two soldiers and an archer first.
        var plains = tree().cultureOf(Landscape.PLAINS).orElseThrow();
        assertThat(List.of(plains.founding(0), plains.founding(1), plains.founding(2)).stream()
                .map(id -> tree().troop(id).orElseThrow().line()).toList())
                .containsExactly(TroopLine.INFANTRY, TroopLine.ARCHER, TroopLine.INFANTRY);
    }

    @Test
    void every_troop_and_culture_is_named_in_both_languages() throws IOException {
        for (var language : List.of("pt_pt", "en_us")) {
            var words = net.minecraft.util.GsonHelper.parse(Files.readString(LANG.resolve(language + ".json")));
            var named = new TreeSet<String>();
            tree().troops().forEach(troop -> named.add(loaded.personas().get(troop.id()).nameKey()));
            tree().cultures().forEach(culture -> named.add("citymustgrow.culture." + culture.id().path()));
            named.forEach(key -> assertThat(words.has(key)).as(language + " " + key).isTrue());
            // The troops' names follow their ids, so the panel finds them from the office alone.
            tree().troops().forEach(troop -> assertThat(loaded.personas().get(troop.id()).nameKey())
                    .isEqualTo("citymustgrow." + troop.id().path().replace('/', '.')));
        }
    }

    @Test
    void every_troop_has_its_people_drawn_and_no_skin_is_left_over() throws IOException {
        var expected = new TreeSet<String>();
        tree().troops().forEach(troop -> {
            for (int look = 0; look < com.devscafe.citymustgrow.protocol.ActorView.TROOP_LOOKS; look++) {
                expected.add(troop.id().path() + "_" + look + ".png");
            }
            assertThat(com.devscafe.citymustgrow.protocol.ActorView.outfitOf(troop.id().path())).isEqualTo(troop.id().path());
        });
        var drawn = new TreeSet<String>();
        try (Stream<Path> walk = Files.walk(SKINS.resolve("troop"))) {
            walk.filter(file -> file.toString().endsWith(".png"))
                    .forEach(file -> drawn.add(SKINS.relativize(file).toString().replace('\\', '/')));
        }
        assertThat(drawn).isEqualTo(expected);
    }
}
