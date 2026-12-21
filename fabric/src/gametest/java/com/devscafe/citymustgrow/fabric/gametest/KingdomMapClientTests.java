package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.map.KingdomMapScreen;
import com.devscafe.citymustgrow.client.quest.QuestScreen;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.KingdomMap;
import com.devscafe.citymustgrow.protocol.QuestList;
import com.devscafe.citymustgrow.protocol.QuestView;
import com.devscafe.citymustgrow.protocol.Spoken;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * The kingdom's map laid out as a campaign map, with missions on it (decisions mapa-do-reino and
 * missoes, «No mapa»): the layers, a mission picked from the list with a real click (centred,
 * followed), the legend, the minimap with the arrow to the mission followed, and the journal's
 * "On the map" button, clicked, opening the map on the mission. The server's own map is taken as it
 * comes and given more villages, a road, a caravan, a party and missions, so the screenshots show a
 * busy map; it is given again right after each sending of the server's.
 */
final class KingdomMapClientTests {

    private static final int FEED_TIMEOUT_TICKS = 600;

    private KingdomMapClientTests() {
    }

    static void missionsOnTheKingdomsMap(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("execute as @a at @s run citymustgrow debug found Vila do Mapa");
        server.runCommand("gamemode survival @a");
        server.runCommand("give @a citymustgrow:kingdom_map");
        server.runCommand("time set noon");
        // The server tells whoever carries a map what lies on it (a spectator carries nothing).
        context.waitFor(client -> CityMustGrowFabricClient.client().maps().state().map() != KingdomMap.EMPTY, FEED_TIMEOUT_TICKS);
        context.waitFor(client -> CityMustGrowFabricClient.client().maps().state().map() != KingdomMap.EMPTY, FEED_TIMEOUT_TICKS);
        context.waitFor(client -> !CityMustGrowFabricClient.client().maps().state().map().places().isEmpty(), FEED_TIMEOUT_TICKS);

        busyMap(context);
        context.setScreen(() -> new KingdomMapScreen(CityMustGrowFabricClient.client().maps()));
        context.waitTicks(3);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.LAYERS));
        context.waitTicks(2);
        context.takeScreenshot("map_screen_layers");
        // The "show everything" button, clicked: the villages, the party and the missions all in sight.
        busyMap(context);
        double before = context.computeOnClient(client -> ((KingdomMapScreen) client.screen).scale());
        clickNth(context, widget -> widget.getClass().getSimpleName().equals("IconButton"), 1);
        context.waitTicks(2);
        double after = context.computeOnClient(client -> ((KingdomMapScreen) client.screen).scale());
        if (!(after < before)) {
            throw new AssertionError("showing everything should zoom out to the far villages: " + before + " -> " + after);
        }
        context.waitTicks(2);
        context.takeScreenshot("map_screen_everything_in_sight");

        busyMap(context);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.QUESTS));
        context.waitTicks(2);
        // A real click on the first mission of the list: it is picked, centred and followed.
        clickRow(context, 0);
        context.waitTicks(2);
        context.takeScreenshot("map_screen_quest_selected");
        var picked = context.computeOnClient(client -> ((KingdomMapScreen) client.screen).selected());
        var tracked = context.computeOnClient(client -> CityMustGrowFabricClient.client().maps().state().tracked().map(KingdomMap.QuestPin::id));
        if (!picked.equals(Optional.of("quest:5")) || !tracked.equals(Optional.of(5L))) {
            throw new AssertionError("a click on a mission of the list should pick it and follow it: " + picked + ", " + tracked);
        }

        busyMap(context);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.LEGEND));
        context.waitTicks(2);
        context.takeScreenshot("map_screen_legend");

        busyMap(context);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.MINIMAP));
        context.waitTicks(2);
        context.takeScreenshot("map_screen_minimap_settings");

        context.setScreen(() -> null);
        busyMap(context);
        // The server's map (which has none of these missions) let the followed one go: follow it again.
        context.runOnClient(client -> CityMustGrowFabricClient.client().maps().state().track(Optional.of("quest:5")));
        context.waitTicks(3);
        context.takeScreenshot("minimap_with_the_mission_followed");

        journalOpensTheMap(context);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.LAYERS));
        context.setScreen(() -> null);
    }

    /** The journal's "On the map", clicked: the map opens with the mission picked. */
    private static void journalOpensTheMap(ClientGameTestContext context) {
        var maps = CityMustGrowFabricClient.client().maps();
        var title = new Spoken("citymustgrow.quest.rumour.title", "", List.of(new Spoken.Part(Spoken.Kind.TEXT, "Rui Costa", 0)));
        var being = new QuestView(6, "rumour:z", title, new Spoken("citymustgrow.quest.rumour.pitch.0", "", List.of()), "Pedra Alta",
                "Rui Costa", List.of(), List.of(), 2, QuestView.State.ACTIVE, QuestView.NOTHING);
        var journal = new QuestList(QuestList.Kind.JOURNAL, "", List.of(being));
        busyMap(context);
        context.setScreen(() -> new QuestScreen(journal, payload -> { }, key -> maps.openAt(Optional.of(key)),
                () -> Minecraft.getInstance().player != null));
        context.waitTicks(3);
        context.takeScreenshot("journal_with_on_the_map");
        String onMap = Component.translatable("citymustgrow.quest.show_on_map").getString();
        click(context, widget -> widget instanceof com.devscafe.citymustgrow.ui.widget.Button button
                && button.label().getString().equals(onMap));
        context.waitTicks(3);
        var shown = context.computeOnClient(client -> client.screen instanceof KingdomMapScreen screen ? screen.selected() : Optional.<String>empty());
        if (!shown.equals(Optional.of("quest:6"))) {
            throw new AssertionError("the journal's \"On the map\" should open the map on the mission: " + shown);
        }
        busyMap(context);
        context.waitTicks(2);
        context.takeScreenshot("map_opened_from_the_journal");
    }

    /** Clicks, as a player does, the middle of the first widget of the open kit screen that {@code which} accepts. */
    private static void click(ClientGameTestContext context, Predicate<Widget> which) {
        clickNth(context, which, 0);
    }

    /** Clicks the middle of the {@code nth} widget (from 0) of the open kit screen that {@code which} accepts. */
    private static void clickNth(ClientGameTestContext context, Predicate<Widget> which, int nth) {
        double[] at = context.computeOnClient(client -> {
            var widget = ((KitScreen) client.screen).root().all().stream().filter(Widget.class::isInstance).map(Widget.class::cast)
                    .filter(which).skip(nth).findFirst().orElseThrow(() -> new AssertionError("no such widget on " + client.screen));
            var box = widget.bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }


    /** Clicks the row {@code index} of the open screen's list. */
    private static void clickRow(ClientGameTestContext context, int index) {
        double[] at = context.computeOnClient(client -> {
            var list = ((KitScreen) client.screen).root().all().stream()
                    .filter(com.devscafe.citymustgrow.ui.widget.ScrollList.class::isInstance)
                    .map(node -> (com.devscafe.citymustgrow.ui.widget.ScrollList<?>) node).findFirst()
                    .orElseThrow(() -> new AssertionError("the missions should be a list"));
            var box = list.bounds();
            int row = list.rowHeight().getAsInt();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + 4 + row * index + row / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }

    /**
     * Waits for the server's next map, then gives the client that map with more on it round the
     * player: a capital and a village of its kingdom, a road and a caravan on it, a party of a kind
     * the client has no look for, two missions being done (one ripe) and one offered.
     */
    private static void busyMap(ClientGameTestContext context) {
        var state = CityMustGrowFabricClient.client().maps().state();
        var before = context.computeOnClient(client -> state.map());
        context.waitFor(client -> state.map() != before, FEED_TIMEOUT_TICKS);
        context.runOnClient(client -> {
            var real = state.map();
            int px = client.player.getBlockX();
            int pz = client.player.getBlockZ();
            var home = real.places().getFirst();
            var capital = new KingdomMap.Place("Vale Fundo", px + 120, pz - 70, 5, 40, 0, true);
            var hamlet = new KingdomMap.Place("Casal Novo", px - 90, pz + 55, 2, 26, 0, false);
            var places = new ArrayList<>(real.places());
            places.add(capital);
            places.add(hamlet);
            var road = new KingdomMap.Line(List.of(new KingdomMap.Point(home.x(), home.z()), new KingdomMap.Point(px + 50, pz - 40),
                    new KingdomMap.Point(capital.x(), capital.z())));
            var trade = List.of(new KingdomMap.TradeRoute(road, home.name(), capital.name(), 0.45F));
            var rivals = new Spoken("citymustgrow.quest.rivals.title", "", List.of(new Spoken.Part(Spoken.Kind.TEXT, "Ana Reis", 0),
                    new Spoken.Part(Spoken.Kind.TEXT, "Rui Costa", 0)));
            var rumour = new Spoken("citymustgrow.quest.rumour.title", "", List.of(new Spoken.Part(Spoken.Kind.TEXT, "Rui Costa", 0)));
            var centre = new KingdomMap.Point(home.x(), home.z());
            var quarrel = new KingdomMap.QuestPin(5, "rivals", "rivals:a:b", rivals, home.name(), "Ana Reis", centre, List.of(
                    new KingdomMap.Target(false, "Eva Lopes", new KingdomMap.Point(px + 150, pz + 95), true),
                    new KingdomMap.Target(false, "Jorge Leite", new KingdomMap.Point(capital.x(), capital.z()), false)), 4);
            var talk = new KingdomMap.QuestPin(6, "rumour", "rumour:z", rumour, home.name(), "Rui Costa", centre, List.of(
                    new KingdomMap.Target(true, "Rui Costa", centre, false)), 2);
            var offered = new KingdomMap.QuestPin(0, "rumour", "rumour:y", rumour, hamlet.name(), "Marta Sousa",
                    new KingdomMap.Point(hamlet.x(), hamlet.z()), List.of(), 4);
            var party = new KingdomMap.Party("bandits", "Os do Monte", px - 60, pz - 60, "12");
            state.received(new KingdomMap(places, List.of(new KingdomMap.Realm("Vale Fundo", 0xB04A30)), List.of(road), trade,
                    real.players(), real.bed(), real.home(), List.of(quarrel, talk, offered), List.of(party)));
        });
    }
}
