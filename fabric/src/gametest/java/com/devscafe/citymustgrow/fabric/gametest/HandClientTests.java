package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.client.cartography.HandScreen;
import com.devscafe.citymustgrow.client.cartography.HandTool;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.cartography.Pin;
import com.devscafe.citymustgrow.core.cartography.Road;
import com.devscafe.citymustgrow.core.cartography.Zone;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.HandView;
import java.util.Optional;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.server.MinecraftServer;

/**
 * The Cartographer's Hand (decision mao-do-cartografo) in a real client on a real server: an
 * operator in creative (the governor until the governance port lands) stands in a village with a
 * hall, houses, zones, a road and a pinned house; using the Hand opens the plan (photographed, each
 * section too); a zone dragged on the map with the mouse reaches the server and is kept; held, the
 * Hand outlines the plan on the ground (photographed).
 */
final class HandClientTests {

    private static final int TIMEOUT_TICKS = 200;
    private static final String NAME = "Vila da Mao";

    private HandClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        context.setScreen(() -> null);
        server.runCommand("gamemode creative @a");
        server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers()
                .forEach(player -> minecraft.getPlayerList().op(player.nameAndId())));
        // Somewhere of its own, away from the villages the earlier steps founded.
        server.runCommand("execute as @a run tp @s 3000 -60 3000 0 -90");
        server.runCommand("forceload add 2940 2940 3060 3060");
        context.waitTicks(40);
        server.runCommand("execute as @a at @s run citymustgrow debug found " + NAME);
        context.waitTicks(10);
        server.runOnServer(HandClientTests::planned);
        server.runCommand("item replace entity @a weapon.mainhand with citymustgrow:cartographers_hand");
        server.runCommand("time set noon");
        server.runCommand("weather clear");
        context.waitTicks(10);

        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof HandScreen, TIMEOUT_TICKS);
        // The toasts of the joining (chat, social interactions) would cover the side panel's tabs.
        context.runOnClient(client -> client.getToastManager().clear());
        context.waitTicks(3);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(2);
        context.takeScreenshot("hand_plan_land");
        var view = context.computeOnClient(client -> ((HandScreen) client.screen).view());
        if (!view.inside() || view.zones().size() != 3 || view.roads().size() != 1 || !view.pin().pinned()
                || view.lots().stream().noneMatch(lot -> lot.kind() == HandView.LotKind.PROPOSED)) {
            throw new AssertionError("the plan shows the village's zones, road, pin and where the pinned house would go: "
                    + view.zones() + ", " + view.roads() + ", " + view.pin() + ", " + view.lots());
        }
        for (var section : new HandScreen.Section[] {HandScreen.Section.BUILD, HandScreen.Section.NEEDS, HandScreen.Section.WHY}) {
            context.runOnClient(client -> ((HandScreen) client.screen).show(section));
            context.waitTicks(2);
            context.takeScreenshot("hand_plan_" + section.name().toLowerCase(java.util.Locale.ROOT));
        }

        dragAZone(context, server, view);
        pickALot(context, view);

        context.setScreen(() -> null);
        // Over the zones, looking down at them: the outlines on the ground.
        server.runCommand("execute as @a run tp @s 3000 -44 2976 0 50");
        context.waitTicks(40);
        context.getInput().setCursorPos(0, 0);
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.takeScreenshot("hand_outlines_on_the_ground");
        if (!context.computeOnClient(client -> CityMustGrowFabricClient.client().hand().view().inside())) {
            throw new AssertionError("held in the village, the Hand keeps the plan for the outlines");
        }

        server.runOnServer(HandClientTests::forget);
        server.runCommand("item replace entity @a weapon.mainhand with minecraft:air");
        server.runCommand("gamemode survival @a");
        server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers()
                .forEach(player -> minecraft.getPlayerList().deop(player.nameAndId())));
        // Let the last packets land before the world closes.
        context.waitTicks(20);
    }

    /** Drags a workshop zone on the map, as a player does with the mouse; the server keeps it. */
    private static void dragAZone(ClientGameTestContext context, TestDedicatedServerContext server, HandView view) {
        context.runOnClient(client -> {
            var screen = (HandScreen) client.screen;
            screen.show(HandScreen.Section.LAND);
            screen.use(HandTool.ZONE, HandView.ZoneKind.WORKSHOP);
        });
        context.waitTicks(2);
        double[] from = window(context, view.x() - 20, view.z() + 14);
        double[] to = window(context, view.x() - 10, view.z() + 22);
        context.getInput().setCursorPos(from[0], from[1]);
        context.waitTicks(1);
        context.getInput().holdMouse(0);
        context.waitTicks(1);
        for (int step = 1; step <= 5; step++) {
            context.getInput().setCursorPos(from[0] + (to[0] - from[0]) * step / 5, from[1] + (to[1] - from[1]) * step / 5);
            context.waitTicks(1);
        }
        context.getInput().releaseMouse(0);
        context.waitFor(client -> client.screen instanceof HandScreen screen && screen.view().zones().size() == 4, TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(2);
        context.takeScreenshot("hand_plan_zone_dragged");
        int kept = server.computeOnServer(minecraft -> orders(minecraft).zones().stream()
                .filter(zone -> zone.kind() == ZoneKind.WORKSHOP).toList()).size();
        if (kept != 1) {
            throw new AssertionError("the workshop zone dragged on the map is kept on the server, " + kept + " are");
        }
    }

    /** Clicks the hall's house on the map: it is picked and the lot section shows what may be done with it. */
    private static void pickALot(ClientGameTestContext context, HandView view) {
        context.runOnClient(client -> ((HandScreen) client.screen).use(HandTool.SELECT, HandView.ZoneKind.RESIDENTIAL));
        context.waitTicks(2);
        double[] at = window(context, view.x() + 13.5, view.z() + 3.5);
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(1);
        context.getInput().pressMouse(0);
        context.waitTicks(2);
        context.runOnClient(client -> ((HandScreen) client.screen).show(HandScreen.Section.LOT));
        context.waitTicks(2);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(2);
        context.takeScreenshot("hand_plan_lot");
        var picked = context.computeOnClient(client -> ((HandScreen) client.screen).selected());
        if (picked.filter(lot -> lot.building().equals("citymustgrow:house")).isEmpty()) {
            throw new AssertionError("a click on the house picks it: " + picked);
        }
    }

    /** Where the map shows the column, in window pixels. */
    private static double[] window(ClientGameTestContext context, double x, double z) {
        return context.computeOnClient(client -> {
            var gui = ((HandScreen) client.screen).onScreen(x, z);
            double scale = client.getWindow().getGuiScale();
            return new double[] {gui[0] * scale, gui[1] * scale};
        });
    }

    private static Village village(MinecraftServer minecraft) {
        var dimension = CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(net.minecraft.world.level.Level.OVERWORLD)
                .orElseThrow();
        return dimension.villages().all().stream().filter(found -> found.name().equals(NAME)).findFirst().orElseThrow();
    }

    private static Orders orders(MinecraftServer minecraft) {
        return CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(net.minecraft.world.level.Level.OVERWORLD)
                .orElseThrow().growth().governed().of(village(minecraft).id());
    }

    /** The village's hall and houses, and its governor's orders: houses here, fields there, a square kept clear, a road, a pinned house. */
    private static void planned(MinecraftServer minecraft) {
        var village = village(minecraft);
        village.raiseLevel(com.devscafe.citymustgrow.core.village.VillageLevel.TOWN);
        var c = village.site().center();
        keep(village, new Lot(ResourceId.parse("citymustgrow:town_hall"), new Position(c.x() - 5, c.y(), c.z() + 8), 11, 11));
        keep(village, new Lot(ResourceId.parse("citymustgrow:house"), new Position(c.x() + 10, c.y(), c.z()), 7, 7));
        keep(village, new Lot(ResourceId.parse("citymustgrow:house"), new Position(c.x() + 10, c.y(), c.z() + 10), 7, 7));
        keep(village, new Lot(ResourceId.parse("citymustgrow:farm"), new Position(c.x() - 20, c.y(), c.z() - 3), 9, 9));
        var orders = Orders.NONE.withZones(list -> {
            list.add(new Zone(ZoneKind.RESIDENTIAL, c.x() + 8, c.z() - 20, c.x() + 30, c.z() + 20));
            list.add(new Zone(ZoneKind.FARMLAND, c.x() - 32, c.z() - 20, c.x() - 12, c.z() + 8));
            list.add(new Zone(ZoneKind.KEEP_CLEAR, c.x() - 4, c.z() - 18, c.x() + 4, c.z() - 9));
            return list;
        }).withRoads(list -> {
            list.add(Road.between(new Position(c.x() + 6, c.y(), c.z() + 2), new Position(c.x() + 30, c.y(), c.z() + 26)));
            return list;
        }).withPin(Optional.of(Pin.of(ResourceId.parse("citymustgrow:house"))));
        CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(net.minecraft.world.level.Level.OVERWORLD).orElseThrow()
                .growth().governed().put(village.id(), orders);
    }

    /** Adds a lot to the plan unless the village already put one of its own there (it may start building as it is founded). */
    private static void keep(Village village, Lot lot) {
        boolean free = village.plan().lots().stream().noneMatch(other -> other.origin().x() <= lot.maxX() && lot.origin().x() <= other.maxX()
                && other.origin().z() <= lot.maxZ() && lot.origin().z() <= other.maxZ());
        if (free) {
            village.plan().add(lot);
        }
    }

    private static void forget(MinecraftServer minecraft) {
        var dimension = CityMustGrow.running().orElseThrow().runtime().orElseThrow().dimension(net.minecraft.world.level.Level.OVERWORLD)
                .orElseThrow();
        var village = village(minecraft);
        dimension.growth().governed().put(village.id(), Orders.NONE);
        dimension.villages().remove(village.id());
    }
}
