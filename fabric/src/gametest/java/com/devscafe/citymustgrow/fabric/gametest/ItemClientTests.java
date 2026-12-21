package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.common.item.CreativeTabs;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;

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
    private static final List<Map.Entry<String, Integer>> SIDES = List.of(Map.entry("shield_side", -90), Map.entry("sword_side", 90));

    private ItemClientTests() {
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
