package com.devscafe.citymustgrow.common.weapon;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.weapon.Armoury;
import com.devscafe.citymustgrow.core.weapon.DamageKind;
import com.devscafe.citymustgrow.core.weapon.Slot;
import com.google.gson.JsonObject;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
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
    /** An icon's side in pixels: vanilla's. */
    private static final int ICON = 16;
    /** The side of the sprite each frame is held as: the icon's for what is held in one hand, vanilla's spear's for poles. */
    private static final Map<String, Integer> HELD = Map.of("sword", 16, "dagger", 16, "haft", 16, "longsword", 24, "pole", 32, "spear", 32);
    /** The model the longer sprites hang from: vanilla's own spear in the hand, or the sword's hold stretched. */
    private static final Map<String, String> HELD_AS = Map.of("longsword", "citymustgrow:item/weapon/longsword_in_hand",
            "pole", "minecraft:item/spear_in_hand", "spear", "minecraft:item/spear_in_hand");

    /** The model of vanilla's spear: what hangs from it is held where the spear is. */
    private static final String SPEAR_MODEL = "minecraft:item/spear_in_hand";
    /**
     * The cell of its 32-pixel sprite that vanilla's spear model puts in the palm (the third
     * person's transform of {@code models/item/spear_in_hand.json}, where the sword's grip lands
     * under {@code item/handheld}), and how many cells round it the hand closes on.
     */
    private static final int HAND_X = 17;
    private static final int HAND_Y = 18;
    private static final int HAND_REACH = 2;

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

    /**
     * The art rule in what ships: a weapon's icon is sixteen pixels, vanilla's grain, and what is
     * longer than a sword is longer in the hand on a bigger sprite at the same grain, as vanilla's
     * spear is ({@code items/iron_spear.json}: the icon where an icon is shown, the held sprite in
     * every hand).
     */
    @Test
    void every_part_has_its_layer_its_model_its_case_and_its_names() throws IOException {
        var item = GsonHelper.parse(Files.readString(ASSETS.resolve(Path.of("items", "weapon.json")))).getAsJsonObject("model");
        assertThat(item.get("type").getAsString()).isEqualTo("minecraft:select");
        assertThat(item.get("property").getAsString()).isEqualTo("minecraft:display_context");
        var icon = item.getAsJsonArray("cases").get(0).getAsJsonObject();
        assertThat(icon.getAsJsonArray("when")).extracting(each -> each.getAsString()).containsExactly("gui", "ground", "fixed", "on_shelf");
        var wanted = new TreeSet<String>();
        for (var family : shipped.families()) {
            assertThat(HELD).as("how the frame %s is held", family.frame()).containsKey(family.frame());
            for (var slot : family.slots()) {
                for (var part : shipped.partsFor(family.id(), slot)) {
                    wanted.add(family.frame() + "/" + part.id());
                }
            }
        }
        assertThat(models(icon.getAsJsonObject("model"))).as("the icons of items/weapon.json").containsOnlyKeys(wanted);
        var held = models(item.getAsJsonObject("fallback"));
        assertThat(held).as("the held sprites of items/weapon.json").containsOnlyKeys(wanted);
        for (var layer : wanted) {
            int canvas = HELD.get(layer.substring(0, layer.indexOf('/')));
            boolean longer = canvas > ICON;
            assertThat(models(icon.getAsJsonObject("model")).get(layer)).isEqualTo("citymustgrow:item/weapon/" + layer);
            assertThat(held.get(layer)).isEqualTo("citymustgrow:item/weapon/" + layer + (longer ? "_in_hand" : ""));
            assertLayer(layer, ICON, longer ? "minecraft:item/generated" : "minecraft:item/handheld");
            if (longer) {
                assertLayer(layer + "_in_hand", canvas, HELD_AS.get(layer.substring(0, layer.indexOf('/'))));
            }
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

    /**
     * What is held as vanilla's spear is held by its bare shaft, and its head is the shorter part.
     * The hand closes on the shaft's layer and on no cell of any head's (halberds were held by the
     * blade: the shaft ended in the middle of the sprite, where the hand is), and along the sprite
     * no head is as long as the shaft left bare under it (blades were longer than their poles).
     */
    @Test
    void what_is_held_as_a_spear_is_held_by_its_bare_shaft_and_its_head_is_the_shorter_part() throws IOException {
        var families = shipped.families().stream().filter(family -> SPEAR_MODEL.equals(HELD_AS.get(family.frame()))).toList();
        assertThat(families).extracting(family -> family.id()).contains("halberd", "two_handed_axe", "spear", "pike");
        for (var family : families) {
            for (var grip : shipped.partsFor(family.id(), Slot.GRIP)) {
                var shaft = held(family.frame(), grip.id());
                assertThat(inTheHand(shaft)).as("the cells of %s the hand closes on", grip.id()).isPositive();
                for (var head : shipped.partsFor(family.id(), Slot.HEAD)) {
                    var blade = held(family.frame(), head.id());
                    assertThat(inTheHand(blade)).as("the cells of %s the hand closes on", head.id()).isZero();
                    assertThat(Span.of(blade).length()).as("%s on %s: the head's length against the shaft left bare under it", head.id(), grip.id())
                            .isLessThan(Span.of(shaft).to() - Span.of(blade).to());
                }
            }
        }
    }

    /** The cells a held layer covers along the weapon, counted from the tip: the sprite runs from the top left to the bottom right, as vanilla's spear. */
    private record Span(int from, int to) {

        static Span of(BufferedImage layer) {
            int side = layer.getWidth();
            var along = IntStream.range(0, side * layer.getHeight()).filter(cell -> painted(layer, cell % side, cell / side))
                    .map(cell -> (cell % side + cell / side) / 2).summaryStatistics();
            return new Span(along.getMin(), along.getMax());
        }

        int length() {
            return to - from + 1;
        }
    }

    private static BufferedImage held(String frame, String part) throws IOException {
        return ImageIO.read(ASSETS.resolve(Path.of("textures", "item", "weapon", frame, part + "_in_hand.png")).toFile());
    }

    private static boolean painted(BufferedImage layer, int x, int y) {
        return layer.getRGB(x, y) >>> 24 != 0;
    }

    /** How many cells of a held layer are painted where the hand closes. */
    private static long inTheHand(BufferedImage layer) {
        return IntStream.rangeClosed(HAND_X - HAND_REACH, HAND_X + HAND_REACH).mapToLong(x ->
                IntStream.rangeClosed(HAND_Y - HAND_REACH, HAND_Y + HAND_REACH).filter(y -> painted(layer, x, y)).count()).sum();
    }

    /** The model each case of a composed weapon chooses, by its {@code frame/part}. */
    private static Map<String, String> models(JsonObject composite) {
        assertThat(composite.get("type").getAsString()).isEqualTo("minecraft:composite");
        var models = new TreeMap<String, String>();
        for (var select : composite.getAsJsonArray("models")) {
            var chosen = select.getAsJsonObject();
            assertThat(chosen.get("type").getAsString()).isEqualTo("minecraft:select");
            assertThat(chosen.get("property").getAsString()).isEqualTo("minecraft:custom_model_data");
            for (var each : chosen.getAsJsonArray("cases")) {
                models.put(each.getAsJsonObject().get("when").getAsString(),
                        each.getAsJsonObject().getAsJsonObject("model").get("model").getAsString());
            }
        }
        return models;
    }

    /** A layer's model hangs from {@code parent} and paints its own texture, a square of {@code side} pixels. */
    private static void assertLayer(String layer, int side, String parent) throws IOException {
        var model = ASSETS.resolve(Path.of("models", "item", "weapon", layer + ".json"));
        assertThat(model).exists();
        JsonObject parsed = GsonHelper.parse(Files.readString(model));
        assertThat(parsed.get("parent").getAsString()).as("the parent of %s", layer).isEqualTo(parent);
        assertThat(parsed.getAsJsonObject("textures").get("layer0").getAsString()).isEqualTo("citymustgrow:item/weapon/" + layer);
        var texture = ASSETS.resolve(Path.of("textures", "item", "weapon", layer + ".png"));
        assertThat(texture).exists();
        var image = ImageIO.read(texture.toFile());
        assertThat(List.of(image.getWidth(), image.getHeight())).as("the canvas of %s", layer).containsExactly(side, side);
    }
}
