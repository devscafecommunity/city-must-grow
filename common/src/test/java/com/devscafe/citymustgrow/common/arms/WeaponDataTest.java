package com.devscafe.citymustgrow.common.arms;

import static org.assertj.core.api.Assertions.assertThat;

import com.devscafe.citymustgrow.core.arms.Armoury;
import com.devscafe.citymustgrow.core.arms.ArmsEffect;
import com.devscafe.citymustgrow.core.arms.Grip;
import com.devscafe.citymustgrow.core.arms.Proficiency;
import com.devscafe.citymustgrow.core.arms.Weapon;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import net.minecraft.util.GsonHelper;
import org.junit.jupiter.api.Test;

/**
 * The shipped data agrees with the weapons table (decision armas-e-maos): each weapon is in its
 * proficiency's tag (and the two-handed ones in {@code both_hands}), has a recipe, an item model, a
 * texture and a name in both languages, and every word of the «Armas» tab is in both languages.
 */
class WeaponDataTest {

    private static final Path DATA = Path.of("src", "main", "resources", "data");
    private static final Path ASSETS = Path.of("..", "client-common", "src", "main", "resources", "assets", "citymustgrow");
    private static final Pattern ID = Pattern.compile("\"(#?[a-z_]+:[a-z_/]+)\"");
    private static final Pattern KEY = Pattern.compile("^\\s*\"([^\"]+)\"\\s*:", Pattern.MULTILINE);
    private static final Set<String> TAB = Set.of("tab", "raised", "proficiencies", "level", "now", "next", "mastered", "while", "hands",
            "main", "off", "empty", "no_weapon", "stance.off_hand_strike", "stance.encumbered", "stance.shield", "stance.none", "xp",
            "xp.max");

    private static Set<String> ids(Path file) throws IOException {
        var ids = new TreeSet<String>();
        var matcher = ID.matcher(Files.readString(file));
        while (matcher.find()) {
            ids.add(matcher.group(1));
        }
        return ids;
    }

    private static Set<String> tag(String name) throws IOException {
        return ids(DATA.resolve("citymustgrow/tags/item/weapons/" + name + ".json"));
    }

    private static String id(Weapon weapon) {
        return "citymustgrow:" + weapon.id();
    }

    @Test
    void each_weapon_is_in_its_proficiencys_tag_only_and_the_heavy_ones_ask_both_hands() throws IOException {
        for (var weapon : Armoury.DEFAULT.weapons()) {
            for (var proficiency : Proficiency.values()) {
                assertThat(tag(proficiency.key()).contains(id(weapon))).as("%s in %s", weapon.id(), proficiency)
                        .isEqualTo(proficiency == weapon.proficiency());
            }
            assertThat(tag("both_hands").contains(id(weapon))).as("%s both hands", weapon.id()).isEqualTo(weapon.grip() == Grip.TWO_HANDS);
        }
        assertThat(tag("one_handed")).contains("#minecraft:swords", "#minecraft:axes", "minecraft:mace");
        assertThat(tag("polearm")).contains("#minecraft:spears", "minecraft:trident");
        assertThat(tag("shield")).contains("minecraft:shield");
        assertThat(tag("bow")).contains("minecraft:bow");
        assertThat(tag("crossbow")).contains("minecraft:crossbow");
    }

    @Test
    void each_weapon_has_a_recipe_a_model_a_texture_and_a_name() throws IOException {
        var english = Files.readString(ASSETS.resolve("lang/en_us.json"));
        var portuguese = Files.readString(ASSETS.resolve("lang/pt_pt.json"));
        for (var weapon : Armoury.DEFAULT.weapons()) {
            var recipe = DATA.resolve("citymustgrow/recipe/" + weapon.id() + ".json");
            assertThat(recipe).as("recipe").exists();
            assertThat(ids(recipe)).as("the recipe makes it").contains(id(weapon));
            assertThat(ASSETS.resolve("items/" + weapon.id() + ".json")).exists();
            assertThat(ASSETS.resolve("models/item/" + weapon.id() + ".json")).exists();
            assertThat(ASSETS.resolve("textures/item/" + (weapon.grip() == Grip.SHIELD ? "shield/" : "") + weapon.id() + ".png")).exists();
            assertThat(english).contains("\"item.citymustgrow." + weapon.id() + "\"");
            assertThat(portuguese).contains("\"item.citymustgrow." + weapon.id() + "\"");
        }
        for (var frame : List.of("longbow_pulling_0", "longbow_pulling_1", "longbow_pulling_2")) {
            assertThat(ASSETS.resolve("textures/item/" + frame + ".png")).exists();
        }
    }

    /**
     * A shield is vanilla's own plate cut to another outline (the art rule): a model of boxes held
     * where vanilla's shield is held, at rest and raised, never a flat sprite in the hand.
     */
    @Test
    void a_shield_is_a_plate_of_boxes_held_as_vanillas_at_rest_and_raised() throws IOException {
        var shields = Armoury.DEFAULT.weapons().stream().filter(weapon -> weapon.grip() == Grip.SHIELD).toList();
        assertThat(shields).isNotEmpty();
        for (var shield : shields) {
            String model = "citymustgrow:item/" + shield.id();
            var item = json("items/" + shield.id() + ".json").getAsJsonObject("model");
            assertThat(item.get("property").getAsString()).as("%s rises while it is used", shield.id()).isEqualTo("minecraft:using_item");
            assertThat(item.getAsJsonObject("on_false").get("model").getAsString()).isEqualTo(model);
            assertThat(item.getAsJsonObject("on_true").get("model").getAsString()).isEqualTo(model + "_blocking");
            var rest = json("models/item/" + shield.id() + ".json");
            assertThat(rest.get("parent").getAsString()).as("%s is held where vanilla's shield is", shield.id()).isEqualTo("minecraft:item/shield");
            assertThat(rest.getAsJsonArray("elements")).as("%s is boxes, not a flat sprite", shield.id()).hasSizeGreaterThan(1);
            var raised = json("models/item/" + shield.id() + "_blocking.json");
            assertThat(raised.get("parent").getAsString()).isEqualTo(model);
            assertThat(raised.getAsJsonObject("display").keySet()).contains("thirdperson_lefthand", "firstperson_lefthand");
        }
    }

    private static com.google.gson.JsonObject json(String asset) throws IOException {
        return GsonHelper.parse(Files.readString(ASSETS.resolve(asset)));
    }

    @Test
    void every_word_of_the_arms_tab_is_in_both_languages_and_none_is_left_over() throws IOException {
        var shown = new TreeSet<String>();
        TAB.forEach(key -> shown.add("citymustgrow.arms." + key));
        Arrays.stream(Proficiency.values()).forEach(proficiency -> {
            shown.add("citymustgrow.arms.proficiency." + proficiency.key());
            shown.add("citymustgrow.arms.proficiency." + proficiency.key() + ".tip");
        });
        Arrays.stream(ArmsEffect.values()).forEach(effect -> shown.add("citymustgrow.arms.effect." + effect.key()));
        for (var language : List.of("en_us", "pt_pt")) {
            var keys = new TreeSet<String>();
            var matcher = KEY.matcher(Files.readString(ASSETS.resolve("lang/" + language + ".json")));
            while (matcher.find()) {
                if (matcher.group(1).startsWith("citymustgrow.arms.")) {
                    keys.add(matcher.group(1));
                }
            }
            assertThat(keys).as(language).isEqualTo(shown);
        }
    }
}
