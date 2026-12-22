package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.common.item.CreativeTabs;
import com.devscafe.citymustgrow.common.weapon.Armouries;
import com.devscafe.citymustgrow.common.weapon.WeaponItem;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.SequencedMap;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

/**
 * The mod's items in the real client (decision forja-e-armas, section 9): each of the mod's own
 * pages of the creative inventory, top and bottom, where every icon of the mod is seen side by
 * side; and the shields on the arm beside vanilla's. Screenshots in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class ItemClientTests {

    private static final int TIMEOUT = 200;
    /** A page shows this many stacks without scrolling (nine by five). */
    private static final int PAGE = 45;
    private static final int TO_THE_END = -40;
    /** Vanilla's shield, then the mod's. */
    private static final List<String> SHIELDS = List.of("minecraft:shield", "citymustgrow:round_shield", "citymustgrow:kite_shield",
            "citymustgrow:heater_shield", "citymustgrow:tower_shield");
    /** The way an armor stand faces for the player before it to see its shield arm, and its other arm. */
    /** The rows of armor stands: each between two of vanilla's own weapons of the kind. */
    private static final SequencedMap<String, List<Supplier<ItemStack>>> ROWS = rows();
    /** What the player holds for the views from the front and in the first person: vanilla's, then ours. */
    private static final SequencedMap<String, Supplier<ItemStack>> IN_HAND = inHand();
    private static final SequencedMap<String, CameraType> VIEWS = views();
    /** What is set in rest for the shots of it: vanilla's spear, then ours. */
    private static final List<String> IN_REST = List.of("vanilla_iron_spear", "spear");
    private static final List<Map.Entry<String, Integer>> SIDES = List.of(Map.entry("shield_side", -90), Map.entry("sword_side", 90));

    private ItemClientTests() {
    }

    private static SequencedMap<String, List<Supplier<ItemStack>>> rows() {
        var rows = new LinkedHashMap<String, List<Supplier<ItemStack>>>();
        rows.put("one_hand", List.of(vanilla("iron_sword"), ours("arming_sword", "steel", 0), ours("messer", "bronze", 1),
                ours("dagger", "steel", 2), ours("one_handed_axe", "wrought_iron", 0), ours("mace", "steel", 0),
                ours("war_hammer", "tempered_steel", 1), vanilla("iron_axe")));
        rows.put("long", List.of(vanilla("iron_spear"), ours("spear", "steel", 0), ours("pike", "wrought_iron", 1),
                ours("halberd", "steel", 0), ours("two_handed_axe", "bronze", 1), ours("bastard_sword", "steel", 0),
                ours("two_handed_sword", "tempered_steel", 2), vanilla("trident")));
        return rows;
    }

    private static SequencedMap<String, Supplier<ItemStack>> inHand() {
        var held = new LinkedHashMap<String, Supplier<ItemStack>>();
        held.put("vanilla_iron_sword", vanilla("iron_sword"));
        held.put("arming_sword", ours("arming_sword", "steel", 0));
        held.put("two_handed_sword", ours("two_handed_sword", "steel", 0));
        held.put("vanilla_iron_spear", vanilla("iron_spear"));
        held.put("spear", ours("spear", "steel", 0));
        held.put("halberd", ours("halberd", "steel", 0));
        held.put("glaive", ours("halberd", "steel", 1));
        held.put("two_handed_axe", ours("two_handed_axe", "bronze", 0));
        return held;
    }

    private static SequencedMap<String, CameraType> views() {
        var views = new LinkedHashMap<String, CameraType>();
        views.put("third_person", CameraType.THIRD_PERSON_FRONT);
        views.put("first_person", CameraType.FIRST_PERSON);
        return views;
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode creative @a");
        context.waitFor(client -> client.player != null && client.player.isCreative(), TIMEOUT);
        context.runOnClient(client -> client.setScreen(
                new CreativeModeInventoryScreen(client.player, client.player.connection.enabledFeatures(), false)));
        context.waitFor(client -> client.screen instanceof CreativeModeInventoryScreen, TIMEOUT);
        for (var tab : CreativeTabs.values()) {
            page(context, tab);
        }
        context.setScreen(() -> null);
        server.runCommand("gamemode survival @a");
    }

    /**
     * The shields beside vanilla's (decision armas-e-maos, the art rule): on armor stands seen from
     * the shield's side and from the other, then on the player's arm at rest and raised, from the
     * front and in the first person. Vanilla's own shield stands first in each row: ours are its
     * plate cut to another outline, and must sit on the arm as it does.
     */
    static void shields(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 10");
        for (var side : SIDES) {
            for (int i = 0; i < SHIELDS.size(); i++) {
                server.runCommand("execute as @a at @s run summon minecraft:armor_stand ~" + (3 - 1.5 * i) + " ~ ~4 {ShowArms:1b,"
                        + "NoGravity:1b,Invulnerable:1b,Rotation:[" + side.getValue() + "f,0f],equipment:{mainhand:{id:\"minecraft:iron_sword\","
                        + "count:1},offhand:{id:\"" + SHIELDS.get(i) + "\",count:1}}}");
            }
            shot(context, "shields_on_armor_stands_" + side.getKey());
            server.runCommand("kill @e[type=armor_stand]");
        }
        context.runOnClient(client -> client.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        for (var shield : SHIELDS) {
            String name = shield.substring(shield.indexOf(':') + 1);
            server.runCommand("item replace entity @a weapon.mainhand with minecraft:iron_sword");
            server.runCommand("item replace entity @a weapon.offhand with " + shield);
            shot(context, "shields_third_person_" + name);
            context.getInput().holdKey(options -> options.keyUse);
            context.waitTicks(15);
            context.takeScreenshot("shields_third_person_" + name + "_raised");
            context.getInput().releaseKey(options -> options.keyUse);
        }
        context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
        for (var shield : SHIELDS) {
            String name = shield.substring(shield.indexOf(':') + 1);
            server.runCommand("item replace entity @a weapon.offhand with " + shield);
            shot(context, "shields_first_person_" + name);
        }
        context.getInput().holdKey(options -> options.keyUse);
        context.waitTicks(15);
        context.takeScreenshot("shields_first_person_raised");
        context.getInput().releaseKey(options -> options.keyUse);
        server.runCommand("item replace entity @a weapon.mainhand with air");
        server.runCommand("item replace entity @a weapon.offhand with air");
    }

    /**
     * The weapons by parts beside vanilla's (decision forja-e-armas, the art rule): on armor stands
     * side on, what is held in one hand in a row and what is long in another, each row between two
     * of vanilla's own; then in the player's hand from the front and in the first person, at rest and
     * set in rest by the use key. They are
     * painted as vanilla paints its tools and held at vanilla's grain: what is longer than a sword
     * is longer in the hand, as vanilla's spear is.
     */
    static void weapons(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 10");
        for (var row : ROWS.entrySet()) {
            var held = row.getValue();
            for (int i = 0; i < held.size(); i++) {
                server.runCommand("execute as @a at @s run summon minecraft:armor_stand ~" + (1.6 * (held.size() - 1) / 2 - 1.6 * i)
                        + " ~ ~5 {ShowArms:1b,NoGravity:1b,Invulnerable:1b,Rotation:[90f,0f],Tags:[\"held" + i + "\"]}");
            }
            server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().forEach(player -> {
                for (int i = 0; i < held.size(); i++) {
                    String tag = "held" + i;
                    var stack = held.get(i).get();
                    player.level().getEntities(EntityType.ARMOR_STAND, stand -> stand.getTags().contains(tag))
                            .forEach(stand -> stand.setItemSlot(EquipmentSlot.MAINHAND, stack.copy()));
                }
            }));
            shot(context, "weapons_on_armor_stands_" + row.getKey());
            server.runCommand("kill @e[type=armor_stand]");
        }
        for (var view : VIEWS.entrySet()) {
            context.runOnClient(client -> client.options.setCameraType(view.getValue()));
            for (var hand : IN_HAND.entrySet()) {
                server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers()
                        .forEach(player -> player.setItemSlot(EquipmentSlot.MAINHAND, hand.getValue().get())));
                shot(context, "weapons_" + view.getKey() + "_" + hand.getKey());
            }
        }
        // Set in rest: the use key holds a spear of ours out as it holds vanilla's.
        for (var view : VIEWS.entrySet()) {
            context.runOnClient(client -> client.options.setCameraType(view.getValue()));
            for (var spear : IN_REST) {
                server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers()
                        .forEach(player -> player.setItemSlot(EquipmentSlot.MAINHAND, IN_HAND.get(spear).get())));
                context.waitTicks(10);
                context.getInput().holdKey(options -> options.keyUse);
                context.waitTicks(20);
                if (!context.computeOnClient(client -> client.player.isUsingItem())) {
                    throw new AssertionError("the use key should hold the " + spear + " out");
                }
                context.takeScreenshot("weapons_in_rest_" + view.getKey() + "_" + spear);
                context.getInput().releaseKey(options -> options.keyUse);
            }
        }
        context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
        server.runCommand("item replace entity @a weapon.mainhand with air");
    }

    private static Supplier<ItemStack> vanilla(String item) {
        return () -> new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(item)));
    }

    /** The {@code pick}-th weapon of a family in a material, of the common quality. */
    private static Supplier<ItemStack> ours(String family, String material, int pick) {
        return () -> {
            var armoury = Armouries.current();
            return armoury.sample(family, material, CreativeTabs.SAMPLE_QUALITY, pick).flatMap(recipe -> WeaponItem.stack(armoury, recipe))
                    .orElseThrow(() -> new AssertionError("no " + family + " of " + material + " in the shipped armoury"));
        };
    }

    private static void shot(ClientGameTestContext context, String name) {
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.waitTicks(20);
        context.takeScreenshot(name);
    }

    private static void page(ClientGameTestContext context, CreativeTabs tab) {
        var group = BuiltInRegistries.CREATIVE_MODE_TAB.getValueOrThrow(tab.key());
        int stacks = context.computeOnClient(client -> {
            var screen = (FabricCreativeInventoryScreen) client.screen;
            screen.setSelectedItemGroup(group);
            if (screen.getSelectedItemGroup() != group) {
                throw new AssertionError("the creative inventory should open the mod's page " + tab.id());
            }
            return group.getDisplayItems().size();
        });
        if (stacks == 0) {
            throw new AssertionError("the mod's page " + tab.id() + " should show its items, it is empty");
        }
        String name = "creative_page_" + tab.id().getPath();
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot(name);
        if (stacks > PAGE) {
            double[] middle = context.computeOnClient(client -> new double[] {client.getWindow().getScreenWidth() / 2.0,
                    client.getWindow().getScreenHeight() / 2.0});
            context.getInput().setCursorPos(middle[0], middle[1]);
            context.getInput().scroll(TO_THE_END);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(3);
            context.takeScreenshot(name + "_end");
        }
    }
}
