package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.client.formation.FormationKeys;
import com.devscafe.citymustgrow.client.formation.OrderMenu;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.FormationCommand.Group;
import com.devscafe.citymustgrow.protocol.FormationCommand.Order;
import com.devscafe.citymustgrow.protocol.FormationState;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * The formations as the player gives them (decision formacoes): the G key opens the orders' menu over
 * the world, the number keys pick the group, the page and the order (and never change the hotbar's
 * slot), the troops form up and hold, and the HUD's corner tells the standing orders. Screenshots in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class FormationClientTests {

    private static final int TIMEOUT_TICKS = 300;
    private static final ResourceId FOOTMAN = ResourceId.parse("citymustgrow:troop/plains/footman");
    private static final ResourceId ARCHER = ResourceId.parse("citymustgrow:troop/plains/archer");
    /** The hotbar slot the player holds: the number keys must not move it while the menu is open. */
    private static final int HELD_SLOT = 6;

    private FormationClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("time set noon");
        server.runCommand("weather clear");
        server.runCommand("kill @e[type=!player]");
        // An earlier step's resistance would swirl its particles over the screenshots.
        server.runCommand("effect clear @a");
        // Clean ground away from what earlier steps built, facing south.
        server.runCommand("execute as @a at @s run tp @s ~300 ~ ~300 0 10");
        context.waitTicks(80);
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            long today = Taverns.today(player.level());
            Taverns.data(player.level()).put(player.getUUID(), Retinue.NONE.hire(FOOTMAN, 9, 2, today).hire(ARCHER, 3, 2, today));
            CityMustGrow.running().orElseThrow().taverns().follow(player);
        });
        context.waitFor(client -> CityMustGrowFabricClient.client().formations().state().men() == 12, TIMEOUT_TICKS);
        context.runOnClient(client -> {
            client.gui.getChat().clearMessages(false);
            client.player.getInventory().setSelectedSlot(HELD_SLOT);
            // The build zones an earlier step switched on would draw over the troops.
            CityMustGrowFabricClient.client().zones().off();
        });
        context.getInput().setCursorPos(0, 0);

        // G: the groups. 1: everyone. 1: movement. Screenshots of each page.
        press(context, -1);
        expect(context, OrderMenu.Page.GROUPS);
        context.takeScreenshot("formations_menu_groups");
        press(context, 1);
        expect(context, OrderMenu.Page.CATEGORIES);
        context.takeScreenshot("formations_menu_pages");
        press(context, 1);
        expect(context, OrderMenu.Page.ORDERS);
        context.takeScreenshot("formations_menu_movement");
        // 2: hold this position.
        press(context, 2);
        expect(context, OrderMenu.Page.CLOSED);
        standing(context, Group.INFANTRY, Order.HOLD);
        // Infantry, formation, shield wall; archers, fire, hold fire.
        order(context, 2, 2, 2);
        standing(context, Group.INFANTRY, Order.SHIELD_WALL);
        order(context, 3, 3, 2);
        standing(context, Group.RANGED, Order.HOLD_FIRE);
        int slot = context.computeOnClient(client -> client.player.getInventory().getSelectedSlot());
        if (slot != HELD_SLOT) {
            throw new AssertionError("the number keys picked the menu's lines, not the hotbar's slot: slot " + slot);
        }
        // The player climbs onto an unseen stand ahead and turns round to look down at his men holding.
        server.runCommand("execute as @a at @s run fill ~-1 ~9 ~4 ~1 ~9 ~6 minecraft:barrier");
        server.runCommand("execute as @a at @s run tp @s ~ ~10 ~5 180 62");
        context.waitTicks(100);
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.takeScreenshot("formations_shield_wall_held");
        // Everyone in a wedge.
        order(context, 1, 2, 5);
        standing(context, Group.INFANTRY, Order.WEDGE);
        context.waitTicks(100);
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.takeScreenshot("formations_wedge_held");
        // Follow me: they come after him again.
        order(context, 1, 1, 1);
        standing(context, Group.RANGED, Order.FOLLOW);

        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            Taverns.data(player.level()).put(player.getUUID(), Retinue.NONE);
            CityMustGrow.running().orElseThrow().taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
        });
        context.waitFor(client -> CityMustGrowFabricClient.client().formations().state().men() == 0, TIMEOUT_TICKS);
    }

    /** The formations key ({@code -1}) or a number key, as the player presses them. */
    private static void press(ClientGameTestContext context, int number) {
        if (number < 0) {
            context.getInput().pressKey(FormationKeys.MENU);
        } else {
            context.getInput().pressKey(options -> options.keyHotbarSlots[number - 1]);
        }
        context.waitTicks(2);
    }

    private static void order(ClientGameTestContext context, int... numbers) {
        press(context, -1);
        for (int number : numbers) {
            press(context, number);
        }
    }

    private static void expect(ClientGameTestContext context, OrderMenu.Page page) {
        var open = context.computeOnClient(client -> CityMustGrowFabricClient.client().formations().menu().page());
        if (open != page) {
            throw new AssertionError("the menu should be on " + page + ", it is on " + open);
        }
    }

    /** Waits until the server tells the HUD {@code group} stands under {@code order}. */
    private static void standing(ClientGameTestContext context, Group group, Order order) {
        context.waitFor(client -> lines(CityMustGrowFabricClient.client().formations().state()).stream()
                .anyMatch(line -> line.group() == group && line.standing().contains(order)), TIMEOUT_TICKS);
    }

    private static List<FormationState.Line> lines(FormationState state) {
        return state.lines();
    }
}
