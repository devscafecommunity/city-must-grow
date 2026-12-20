package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.map.KingdomMapScreen;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * A village's places on the kingdom's map and the minimap (playtest 2026-12-20: «more icons on the
 * minimap for what matters in a village»): the server sends the village's center as a place of its
 * own; with its seat, guard posts, church, tavern, market, well, storehouse and forge added round it,
 * the map in hand close in, its legend and the minimap are photographed.
 */
final class VillagePlacesClientTests {

    private static final int FEED_TIMEOUT_TICKS = 600;

    private VillagePlacesClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("give @a citymustgrow:kingdom_map");
        var state = CityMustGrowFabricClient.client().maps().state();
        // The server's own map says where the village's center is, a place of its own.
        context.waitFor(client -> state.map().parties().stream().anyMatch(party -> party.kind().equals("place/center")),
                FEED_TIMEOUT_TICKS);

        withPlaces(context);
        context.setScreen(() -> new KingdomMapScreen(CityMustGrowFabricClient.client().maps()));
        context.waitTicks(3);
        String home = context.computeOnClient(client -> state.map().places().getFirst().name());
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).find("village:" + home));
        context.waitTicks(2);
        context.getInput().setCursorPos(0, 0);
        context.takeScreenshot("map_village_places");
        long drawn = context.computeOnClient(client -> CityMustGrowFabricClient.client().maps().painter()
                .markers("minecraft:overworld", java.util.Optional.empty(), 2).stream()
                .filter(marker -> marker.key().startsWith("place:")).count());
        if (drawn < 9) {
            throw new AssertionError("the village's nine places should be drawn close in, " + drawn + " are");
        }

        withPlaces(context);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.LEGEND));
        context.waitTicks(2);
        scrollLegend(context);
        context.waitTicks(2);
        context.takeScreenshot("map_legend_village_places");

        context.setScreen(() -> null);
        withPlaces(context);
        context.waitTicks(3);
        context.takeScreenshot("minimap_village_places");
    }

    /** Scrolls the legend down, as a player does with the wheel over it, to its last lines. */
    private static void scrollLegend(ClientGameTestContext context) {
        double[] at = context.computeOnClient(client -> {
            var list = ((KitScreen) client.screen).root().all().stream()
                    .filter(com.devscafe.citymustgrow.ui.widget.ScrollList.class::isInstance)
                    .map(node -> (com.devscafe.citymustgrow.ui.widget.ScrollList<?>) node).findFirst();
            if (list.isEmpty()) {
                return new double[] {-1, -1};
            }
            var box = list.get().bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        if (at[0] < 0) {
            return;
        }
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().scroll(-20);
    }

    /**
     * Waits for the server's next map, then gives the client that map with the village's places
     * round its home village: what the server sent of it (its center), and its seat apart, two guard
     * posts, a church, a tavern, a market, a well, a storehouse and a forge.
     */
    private static void withPlaces(ClientGameTestContext context) {
        var state = CityMustGrowFabricClient.client().maps().state();
        var before = context.computeOnClient(client -> state.map());
        context.waitFor(client -> state.map() != before, FEED_TIMEOUT_TICKS);
        context.runOnClient(client -> {
            var real = state.map();
            var home = real.places().getFirst();
            int x = home.x();
            int z = home.z();
            var parties = new ArrayList<>(real.parties());
            String name = home.name();
            parties.addAll(List.of(
                    new KingdomMap.Party("place/seat", name, x - 22, z - 14, "manor"),
                    new KingdomMap.Party("place/guard", name, x + 34, z - 30, "watchtower"),
                    new KingdomMap.Party("place/guard", name, x - 36, z + 28, "archer_tower"),
                    new KingdomMap.Party("place/church", name, x + 24, z + 16, "chapel"),
                    new KingdomMap.Party("place/tavern", name, x - 10, z + 24, "tavern"),
                    new KingdomMap.Party("place/market", name, x + 14, z - 18, "market"),
                    new KingdomMap.Party("place/well", name, x - 4, z - 12, "well"),
                    new KingdomMap.Party("place/storehouse", name, x + 30, z + 2, "storehouse"),
                    new KingdomMap.Party("place/forge", name, x - 26, z + 6, "forge")));
            state.received(new KingdomMap(real.places(), real.realms(), real.roads(), real.trade(), real.players(), real.bed(),
                    real.home(), real.quests(), parties));
        });
    }
}
