package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.common.item.CreativeTabs;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.fabricmc.fabric.api.client.itemgroup.v1.FabricCreativeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * The mod's items in the real client (decision forja-e-armas, section 9): each of the mod's own
 * pages of the creative inventory, top and bottom. Screenshots in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand: this is where every icon
 * of the mod is seen side by side.
 */
final class ItemClientTests {

    private static final int TIMEOUT = 200;
    /** A page shows this many stacks without scrolling (nine by five). */
    private static final int PAGE = 45;
    private static final int TO_THE_END = -40;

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
