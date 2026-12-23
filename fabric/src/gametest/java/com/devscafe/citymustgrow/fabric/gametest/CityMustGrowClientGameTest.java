package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.market.MarketScreen;
import com.devscafe.citymustgrow.client.village.VillageBookScreen;
import com.devscafe.citymustgrow.client.village.VillageKeys;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.ProtocolVersion;
import java.util.Map;
import java.util.Properties;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * A real client joins a real dedicated server, both running this build: the versioned handshake
 * must reach the client's session, and actors must render with their personas (screenshot in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand: guard, builder, settler),
 * a village the player stands in must show on the HUD, and its board open its book and its market.
 */
public final class CityMustGrowClientGameTest implements FabricClientGameTest {

    private static final int HANDSHAKE_TIMEOUT_TICKS = 200;
    private static final int STATUS_TIMEOUT_TICKS = 100;
    /**
     * The system property that runs one part alone after the handshake, for a short loop on what is
     * judged by eye ({@code ./gradlew :fabric:runClientGameTest -PclientOnly=items}); unset, all runs.
     */
    private static final String ONLY = "citymustgrow.client.only";
    /** The parts that stand on their own: they need the player and the flat world, nothing an earlier part left. */
    private static final Map<String, BiConsumer<ClientGameTestContext, TestDedicatedServerContext>> ALONE = Map.of(
            "items", ItemClientTests::run,
            "shields", ItemClientTests::shields,
            "weapons", ItemClientTests::weapons,
            "arms", ArmsClientTests::run);

    /** The part that needs a world of its own: {@code -PclientOnly=explore} runs it alone, with no flat world before it. */
    private static final String EXPLORE = "explore";

    @Override
    public void runTest(ClientGameTestContext context) {
        var only = System.getProperty(ONLY, "");
        if (!only.equals(EXPLORE)) {
            onTheFlatWorld(context);
        }
        if (only.isEmpty() || only.equals(EXPLORE)) {
            ExploreClientTests.run(context);
        }
    }

    private static void onTheFlatWorld(ClientGameTestContext context) {
        var properties = new Properties();
        properties.setProperty("level-type", "minecraft:flat");
        properties.setProperty("spawn-monsters", "false");
        try (var server = context.worldBuilder().createServer(properties);
             var connection = server.connect()) {
            connection.getClientWorld().waitForChunksRender();

            context.waitFor(client -> CityMustGrowFabricClient.client().session().connectedToCityMustGrow(),
                    HANDSHAKE_TIMEOUT_TICKS);
            int announced = CityMustGrowFabricClient.client().session().serverProtocol().orElseThrow();
            if (announced != ProtocolVersion.CURRENT) {
                throw new AssertionError("server announced protocol v" + announced + ", expected v" + ProtocolVersion.CURRENT);
            }

            server.runCommand("time set noon");
            server.runCommand("weather clear");
            server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
            // The village of this world is the stage of the screens: laid out as villages were before they had avenues,
            // whose bearings change with where the player happens to spawn (decision forma-das-vilas, section 3).
            server.runOnServer(minecraft -> {
                var file = com.devscafe.citymustgrow.common.CityMustGrow.running().orElseThrow().configFile();
                file.use(file.config().with(file.config().switches().without(com.devscafe.citymustgrow.core.app.Switches.System.AVENUES)));
            });
            var alone = ALONE.get(System.getProperty(ONLY, ""));
            if (alone != null) {
                alone.accept(context, server);
                return;
            }
            server.runCommand("execute as @a at @s positioned ~2 ~ ~4 run citymustgrow debug actor citymustgrow:guard");
            server.runCommand("execute as @a at @s positioned ~ ~ ~4 run citymustgrow debug actor citymustgrow:builder");
            server.runCommand("execute as @a at @s positioned ~-2 ~ ~4 run citymustgrow debug actor citymustgrow:settler");
            context.waitTicks(40);
            context.takeScreenshot("actors_guard_builder_settler");
            // Face the player for a look at heads, armor and held items.
            // Facing the camera (the top right corner is taken by toasts): guard left, settler right.
            server.runCommand("execute as @e[type=citymustgrow:actor] at @s run tp @s ~ ~ ~ facing entity @p eyes");
            context.waitTicks(20);
            context.takeScreenshot("actors_facing_the_player");

            villageHudAndSummary(context, server);
            marketAtTheBoard(context, server);
            villageChestAtHand(context, server);
            censusAtTheBoard(context, server);
            garrisonAtTheTable(context, server);
            hireAGuardAtTheTable(context);
            uiKitGallery(context);
            aLongListScrollsWithTheWheel(context);
            merchantAtItsDesk(context, server);
            talkOnTheCard(context);
            tradesInTheKit(context);
            missionsOnTheCardAndInTheJournal(context);
            characterSheetFromTheIdentityTag(context, server);
            wallsOfTheVillage(context, server);
            piecesOfItsOwn(context, server);
            aVillageOfTheWorld(context, server);
            PeopleInThreeD.run(context, server);
            KingdomMapClientTests.missionsOnTheKingdomsMap(context, server);
            TavernClientTests.run(context, server);
            ReadingClientTests.run(context, server);
            ArmsClientTests.run(context, server);
            BanditClientTests.run(context, server);
            ChronicleClientTests.run(context);
            VillagePlacesClientTests.run(context, server);
            ReignClientTests.run(context, server);
            HandClientTests.run(context, server);
            PartyClientTests.run(context, server);
            FormationClientTests.run(context, server);
            CommerceClientTests.run(context, server);
            ErrandClientTests.run(context, server);
            ItemClientTests.run(context, server);
            ItemClientTests.shields(context, server);
            ItemClientTests.weapons(context, server);
        }
    }

    /**
     * Server to client and back: a village founded where the player stands shows on the HUD; the
     * summary key opens no book (a village is read at its board).
     */
    private static void villageHudAndSummary(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("execute as @a at @s run citymustgrow debug found Pedra Alta");
        context.waitFor(client -> CityMustGrowFabricClient.client().status().inside(), STATUS_TIMEOUT_TICKS);
        var status = CityMustGrowFabricClient.client().status();
        if (!status.name().equals("Pedra Alta")) {
            throw new AssertionError("the HUD should show the founded village, shows " + status);
        }
        context.takeScreenshot("village_hud");

        context.getInput().pressKey(VillageKeys.SUMMARY);
        context.waitTicks(20);
        if (context.computeOnClient(client -> client.screen) != null) {
            throw new AssertionError("the summary key opens no screen");
        }
        context.takeScreenshot("village_summary_in_chat");
    }

    /**
     * Through the real loader events and packets: using the village board opens the village book
     * with the market to be had there (the village has no merchant); asking for it opens the market.
     */
    private static void marketAtTheBoard(ClientGameTestContext context, TestDedicatedServerContext server) {
        // Facing south, looking 20° down: the block two ahead at the player's feet is under the crosshair.
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
        server.runCommand("execute as @a at @s run setblock ~ ~ ~2 citymustgrow:village_board[facing=north]");
        context.waitTicks(10);
        context.takeScreenshot("village_board_in_sight");
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof VillageBookScreen, STATUS_TIMEOUT_TICKS);
        context.takeScreenshot("village_book_at_the_board");
        context.runOnClient(client -> ((VillageBookScreen) client.screen).show(VillageBookScreen.Tab.TREE));
        context.waitTicks(2);
        context.takeScreenshot("village_book_tree");
        context.runOnClient(client -> ((VillageBookScreen) client.screen).show(VillageBookScreen.Tab.STORE));
        context.waitTicks(2);
        context.takeScreenshot("village_book_store");
        if (!context.computeOnClient(client -> ((VillageBookScreen) client.screen).marketHere())) {
            throw new AssertionError("a village with no merchant trades at its board");
        }
        context.runOnClient(client -> ((VillageBookScreen) client.screen).askMarket());
        context.waitFor(client -> client.screen instanceof MarketScreen, STATUS_TIMEOUT_TICKS);
        var offer = context.computeOnClient(client -> ((MarketScreen) client.screen).offer());
        if (!offer.stall().isEmpty() || offer.goods().isEmpty()) {
            throw new AssertionError("the board opens the whole village's market: " + offer);
        }
        context.takeScreenshot("market_at_the_board");
        if (context.computeOnClient(client -> list(client).maxScroll()) > 0) {
            int scrolled = scrollTheList(context);
            context.takeScreenshot("market_scrolled");
            if (scrolled <= 0) {
                throw new AssertionError("the market's goods should scroll down with the wheel, they are at " + scrolled);
            }
        }
        context.setScreen(() -> null);
    }

    /** The village chest, on the village's land: its screen in the UI kit's theme, the village's stock in its slots. */
    private static void villageChestAtHand(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
        server.runCommand("execute as @a at @s run setblock ~ ~ ~2 citymustgrow:village_chest");
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof com.devscafe.citymustgrow.client.storehouse.VillageChestScreen,
                STATUS_TIMEOUT_TICKS);
        context.waitTicks(5);
        context.takeScreenshot("village_chest_at_hand");
        context.setScreen(() -> null);
        server.runCommand("execute as @a at @s run setblock ~ ~ ~2 citymustgrow:village_board[facing=north]");
        context.waitTicks(5);
    }

    /** From the book at the board, the village's census. */
    private static void censusAtTheBoard(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof VillageBookScreen, STATUS_TIMEOUT_TICKS);
        context.runOnClient(client -> ((VillageBookScreen) client.screen).askCensus());
        context.waitFor(client -> client.screen instanceof com.devscafe.citymustgrow.client.census.CensusScreen,
                STATUS_TIMEOUT_TICKS);
        int people = context.computeOnClient(client ->
                ((com.devscafe.citymustgrow.client.census.CensusScreen) client.screen).shown().size());
        if (people == 0) {
            throw new AssertionError("the census of Pedra Alta should list its people");
        }
        context.takeScreenshot("census_at_the_board");
        context.setScreen(() -> null);
    }

    /** At a strategist's table, the village's garrison. */
    private static void garrisonAtTheTable(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("execute as @a at @s run setblock ~ ~ ~2 citymustgrow:strategist_table");
        context.waitTicks(10);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof com.devscafe.citymustgrow.client.defense.GarrisonScreen,
                STATUS_TIMEOUT_TICKS);
        var village = context.computeOnClient(client ->
                ((com.devscafe.citymustgrow.client.defense.GarrisonScreen) client.screen).panel().village());
        if (!village.equals("Pedra Alta")) {
            throw new AssertionError("the table shows the garrison of the village it stands in, got " + village);
        }
        context.takeScreenshot("garrison_at_the_table");
        context.setScreen(() -> null);
    }

    /**
     * The player pays emeralds to hire a guard outright (decision muralhas-e-guardas): the garrison
     * screen offers a button per troop it could hire, priced, enabled only while the player's own
     * purse can pay; clicking the cheapest sends the archetype chosen.
     */
    private static void hireAGuardAtTheTable(ClientGameTestContext context) {
        var hired = new java.util.concurrent.atomic.AtomicReference<String>();
        var recruits = java.util.List.of(
                new com.devscafe.citymustgrow.protocol.GarrisonPanel.Recruit("citymustgrow:guard",
                        com.devscafe.citymustgrow.core.defense.GuardRecruitment.emeraldPrice(
                                com.devscafe.citymustgrow.core.defense.GuardRecruitment.GUARD_PERSONA)),
                new com.devscafe.citymustgrow.protocol.GarrisonPanel.Recruit("citymustgrow:archer",
                        com.devscafe.citymustgrow.core.defense.GuardRecruitment.emeraldPrice(
                                com.devscafe.citymustgrow.core.defense.GuardRecruitment.ARCHER_PERSONA)),
                new com.devscafe.citymustgrow.protocol.GarrisonPanel.Recruit("citymustgrow:heavy_guard",
                        com.devscafe.citymustgrow.core.defense.GuardRecruitment.emeraldPrice(
                                com.devscafe.citymustgrow.core.defense.GuardRecruitment.HEAVY_PERSONA)));
        var panel = new com.devscafe.citymustgrow.protocol.GarrisonPanel("Muralhas", 4, 10, false, java.util.List.of(), 0,
                java.util.List.of(), new com.devscafe.citymustgrow.protocol.VillageBook.Lately(0, 0, 0, 0),
                new com.devscafe.citymustgrow.protocol.MarketOffer.Anchor(0, 0, 0, 1_000_000), recruits);
        context.runOnClient(client -> client.player.getInventory().add(
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD, 20)));
        context.setScreen(() -> new com.devscafe.citymustgrow.client.defense.GarrisonScreen(panel, entity -> { },
                choice -> { }, hired::set));
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot("garrison_hire_button");
        double[] click = context.computeOnClient(client -> {
            var price = com.devscafe.citymustgrow.core.defense.GuardRecruitment.emeraldPrice(
                    com.devscafe.citymustgrow.core.defense.GuardRecruitment.GUARD_PERSONA);
            var button = ((com.devscafe.citymustgrow.ui.widget.KitScreen) client.screen).root().all().stream()
                    .filter(com.devscafe.citymustgrow.ui.widget.Button.class::isInstance)
                    .map(com.devscafe.citymustgrow.ui.widget.Button.class::cast)
                    .filter(each -> each.label().getString().contains("(" + price + " "))
                    .findFirst().orElseThrow(() -> new AssertionError("the cheapest recruit should have a hire button"));
            var box = button.bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(click[0], click[1]);
        context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitTicks(3);
        context.takeScreenshot("garrison_hire_clicked");
        context.setScreen(() -> null);
        if (!"citymustgrow:guard".equals(hired.get())) {
            throw new AssertionError("clicking the cheapest recruit's button should send its archetype, got " + hired.get());
        }
    }

    /**
     * The book's long lists scroll with the mouse wheel, as a player scrolls them: the cursor on the
     * chronicle of a village with sixty entries, the wheel turned down, the list moves down.
     */
    private static void aLongListScrollsWithTheWheel(ClientGameTestContext context) {
        var events = java.util.stream.IntStream.range(0, 60)
                .mapToObj(i -> new com.devscafe.citymustgrow.protocol.VillageBook.Event(60 - i, "level_up", i % 6 + 1))
                .toList();
        var book = new com.devscafe.citymustgrow.protocol.VillageBook("Rolagem", 60, 3, 6, 50, 10, 10, 0, java.util.List.of(),
                java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(),
                java.util.List.of(), "", 0, new com.devscafe.citymustgrow.protocol.VillageBook.Defense(0, 0, false, 0, 0, true),
                java.util.List.of(), 0, events);
        context.setScreen(() -> new VillageBookScreen(book));
        context.waitTicks(2);
        context.runOnClient(client -> ((VillageBookScreen) client.screen).show(VillageBookScreen.Tab.CHRONICLE));
        context.waitTicks(2);
        int scrolled = scrollTheList(context);
        context.takeScreenshot("village_book_chronicle_scrolled");
        context.setScreen(() -> null);
        if (scrolled <= 0) {
            throw new AssertionError("the chronicle should scroll down with the wheel, it is at " + scrolled);
        }
    }

    /** The wheel turned down three notches with the cursor in the middle of the open screen's list; how far it scrolled. */
    private static int scrollTheList(ClientGameTestContext context) {
        double[] middle = context.computeOnClient(client -> {
            var box = list(client).bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(middle[0], middle[1]);
        context.getInput().scroll(-3);
        context.waitTicks(2);
        return context.computeOnClient(client -> list(client).scroll());
    }

    /** The scrolled list of the kit screen open on the client. */
    private static com.devscafe.citymustgrow.ui.widget.ScrollList<?> list(net.minecraft.client.Minecraft client) {
        return ((com.devscafe.citymustgrow.ui.widget.KitScreen) client.screen).root().all().stream()
                .filter(com.devscafe.citymustgrow.ui.widget.ScrollList.class::isInstance)
                .map(node -> (com.devscafe.citymustgrow.ui.widget.ScrollList<?>) node)
                .findFirst().orElseThrow(() -> new AssertionError("the screen should have a scrolled list"));
    }

    /** Every widget of the UI kit together (docs/decisions/ui-kit.md), for a look at the theme. */
    private static void uiKitGallery(ClientGameTestContext context) {
        context.setScreen(com.devscafe.citymustgrow.ui.gallery.GalleryScreen::new);
        context.waitTicks(5);
        context.takeScreenshot("ui_kit_gallery");
        context.setScreen(() -> new com.devscafe.citymustgrow.ui.gallery.GalleryScreen(1));
        context.waitTicks(5);
        context.takeScreenshot("ui_kit_gallery_showing");
        context.setScreen(() -> null);
    }

    /**
     * The village's wall, for a look: a town's palisade of logs with its stakes, then a city's
     * wall of stone bricks, weathered, its battlements hung on its outer side. Seen from above
     * the village, looking out at it, and from outside.
     */
    private static void wallsOfTheVillage(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("execute as @a at @s run setblock ~1 ~ ~3 minecraft:air");
        server.runCommand("kill @e[type=minecraft:villager]");
        server.runCommand("kill @e[type=citymustgrow:actor]");
        server.runCommand("gamemode spectator @a");
        context.runOnClient(client -> client.options.hideGui = true);
        server.runCommand("execute as @a at @s run citymustgrow debug village wall 3");
        server.runCommand("execute as @a at @s run tp @s ~ ~7 ~ 0 25");
        context.waitTicks(40);
        context.takeScreenshot("wall_palisade");
        server.runCommand("execute as @a at @s run citymustgrow debug village wall 5");
        context.waitTicks(40);
        context.takeScreenshot("wall_of_a_city_from_inside");
        server.runCommand("execute as @a at @s run tp @s ~-4 ~-3 ~38 160 8");
        context.waitTicks(40);
        context.takeScreenshot("wall_of_a_city_from_outside");
        server.runCommand("execute as @a at @s run tp @s ~-10 ~-1 ~-6 210 5");
        context.waitTicks(40);
        context.takeScreenshot("wall_of_a_city_battlements");
        context.runOnClient(client -> client.options.hideGui = false);
    }

    /**
     * The pieces a village raises of its own instead of the vanilla village's: a field watered by its
     * channel, the well under its roof and the market with its stalls, side by side, seen from above.
     */
    private static void piecesOfItsOwn(ClientGameTestContext context, TestDedicatedServerContext server) {
        context.runOnClient(client -> client.options.hideGui = true);
        server.runCommand("forceload add 96 96 144 120");
        for (var piece : new String[][] {{"102", "farm/v2/11x11/1f0b/oak"}, {"116", "well/v1/7x7/1f0b/oak_stone"},
                {"126", "market/v1/11x11/1f0b/oak_stone"}}) {
            server.runCommand("execute positioned " + piece[0] + " -60 100 run citymustgrow debug structure raise citymustgrow:generated/"
                    + piece[1] + "/0000000000000003");
        }
        server.runCommand("tp @a 120 -48 88 0 38");
        context.waitTicks(60);
        context.takeScreenshot("pieces_of_its_own");
        server.runCommand("tp @a 113 -54 97 20 30");
        context.waitTicks(40);
        context.takeScreenshot("pieces_of_its_own_close");
        context.runOnClient(client -> client.options.hideGui = false);
    }

    /**
     * A village the world generated (decision geracao-de-vilas): where the game puts a plains village
     * it puts ours, born with its town hall; the player goes there, the village is found at the
     * hall's bell and takes the hall as its own, with no plot set aside for another.
     */
    /** The corner of the chunk the generated village stands in, clear of the other steps. */
    private static final int VILLAGE_AT = 1024;

    private static void aVillageOfTheWorld(ClientGameTestContext context, TestDedicatedServerContext server) {
        // Test worlds generate no structures: the village is placed as the game would, by its vanilla
        // name, once the land there is loaded. On a flat world it centres on the chunk's middle.
        int x = VILLAGE_AT + 8;
        int z = VILLAGE_AT + 8;
        server.runCommand("tp @a " + (x - 14) + " -50 " + (z - 14) + " -45 30");
        context.waitTicks(40);
        server.runCommand("place structure minecraft:village_plains " + x + " -60 " + z);
        // Found at its bell, then the hall taken as its own (a pass a second): up to half a minute.
        var hall = "";
        for (int tries = 0; tries < 30 && hall.isEmpty(); tries++) {
            context.waitTicks(20);
            hall = server.computeOnServer(minecraft -> {
                var store = minecraft.overworld().getDataStorage()
                        .computeIfAbsent(com.devscafe.citymustgrow.common.persistence.VillagesSavedData.TYPE);
                return store.all().stream()
                        .filter(village -> Math.abs(village.site().center().x() - x) < 48
                                && Math.abs(village.site().center().z() - z) < 48)
                        .findFirst()
                        .flatMap(com.devscafe.citymustgrow.common.building.TownHall::built)
                        .map(Object::toString).orElse("");
            });
        }
        context.runOnClient(client -> client.options.hideGui = true);
        context.takeScreenshot("a_village_of_the_world");
        server.runCommand("tp @a " + (x + 1) + " -60 " + (z + 1) + " 135 20");
        context.waitTicks(40);
        context.takeScreenshot("a_village_of_the_world_inside");
        context.runOnClient(client -> client.options.hideGui = false);
        if (hall.isEmpty()) {
            var starts = server.computeOnServer(minecraft -> {
                var level = minecraft.overworld();
                var chunk = level.getChunk(x >> 4, z >> 4);
                var state = level.getChunkSource().getGeneratorState();
                return chunk.getAllStarts().keySet() + " sets=" + state.possibleStructureSets().stream()
                        .map(set -> set.unwrapKey().map(Object::toString).orElse("?")).toList()
                        + " villages=" + minecraft.overworld().getDataStorage()
                        .computeIfAbsent(com.devscafe.citymustgrow.common.persistence.VillagesSavedData.TYPE).all().size();
            });
            throw new AssertionError("the village at " + x + " " + z + " should be found and take its hall: " + starts);
        }
    }

    /** The merchant villager (its own profession and clothes) by its trading desk, for a look at both. */
    /**
     * A villager's card with the conversation (decision conversas-e-relacoes): how they stand with
     * the player, the topics, and an answer worded in the player's language. The card is the one the
     * server would send; the answer is put on it as the server's would be.
     */
    private static void talkOnTheCard(ClientGameTestContext context) {
        var card = new com.devscafe.citymustgrow.protocol.VillagerCard(-1, "Violante Reis", "Pedra Alta", "minecraft:farmer", 3,
                false, false, "", "Duarte Pereira", java.util.List.of("Ana Reis", "Rui Reis"), 2, "work", true, false,
                new com.devscafe.citymustgrow.protocol.MarketOffer.Anchor(0, 0, 0, 1_000_000), true, 17, "friendly", true, "cheerful", java.util.List.of(),
                new com.devscafe.citymustgrow.protocol.Face("farmer", new java.util.UUID(5, 9),
                        com.devscafe.citymustgrow.protocol.ActorView.Sex.WOMAN));
        var says = new com.devscafe.citymustgrow.protocol.VillagerSays(-1, new com.devscafe.citymustgrow.protocol.Spoken(
                "citymustgrow.talk.family.married_children.0", "", java.util.List.of(
                        new com.devscafe.citymustgrow.protocol.Spoken.Part(com.devscafe.citymustgrow.protocol.Spoken.Kind.TEXT,
                                "Duarte Pereira", 0),
                        new com.devscafe.citymustgrow.protocol.Spoken.Part(com.devscafe.citymustgrow.protocol.Spoken.Kind.NUMBER, "", 2))),
                18, "friendly");
        context.setScreen(() -> new com.devscafe.citymustgrow.client.villager.VillagerScreen(card, payload -> { }));
        context.waitTicks(5);
        context.runOnClient(client -> ((com.devscafe.citymustgrow.client.villager.VillagerScreen) client.screen).said(says));
        String said = context.computeOnClient(client -> ((com.devscafe.citymustgrow.client.villager.VillagerScreen) client.screen)
                .speech().map(net.minecraft.network.chat.Component::getString).orElse(""));
        if (!said.contains("Duarte Pereira") || !said.contains("2")) {
            throw new AssertionError("the card should show the answer, worded: " + said);
        }
        context.waitTicks(2);
        context.takeScreenshot("talk_on_the_card");
        for (var tab : com.devscafe.citymustgrow.client.villager.VillagerScreen.Tab.values()) {
            context.runOnClient(client -> ((com.devscafe.citymustgrow.client.villager.VillagerScreen) client.screen).show(tab));
            context.waitTicks(2);
            context.takeScreenshot("card_tab_" + tab.name().toLowerCase(java.util.Locale.ROOT));
        }
        context.setScreen(() -> null);
    }

    private static com.devscafe.citymustgrow.protocol.Spoken said(String key, String... names) {
        return new com.devscafe.citymustgrow.protocol.Spoken(key, "", java.util.Arrays.stream(names)
                .map(name -> new com.devscafe.citymustgrow.protocol.Spoken.Part(com.devscafe.citymustgrow.protocol.Spoken.Kind.TEXT,
                        name, 0)).toList());
    }

    /**
     * Missions (decision missoes): on a card, one offered and one to settle with the person; in the
     * journal, one being done, one done and one failed; on a village's board, what it offers. The
     * lists are the ones the server would send.
     */
    private static void missionsOnTheCardAndInTheJournal(ClientGameTestContext context) {
        var title = said("citymustgrow.quest.rivals.title", "Ana Reis", "Rui Costa");
        var pitch = said("citymustgrow.quest.rivals.pitch.0", "Rui Costa");
        var heard = new com.devscafe.citymustgrow.protocol.QuestView.Step(said("citymustgrow.quest.rivals.hint.rival", "Rui Costa"),
                true, true, false);
        var witness = new com.devscafe.citymustgrow.protocol.QuestView.Step(said("citymustgrow.quest.rivals.hint.witness", "Eva Lopes",
                "Rui Costa"), false, true, false);
        var offered = new com.devscafe.citymustgrow.protocol.QuestView(0, "rumour:x", said("citymustgrow.quest.rumour.title",
                "Ana Reis"), said("citymustgrow.quest.rumour.pitch.1"), "Pedra Alta", "Ana Reis", java.util.List.of(), java.util.List.of(),
                4, com.devscafe.citymustgrow.protocol.QuestView.State.OFFERED, com.devscafe.citymustgrow.protocol.QuestView.NOTHING);
        var ripe = new com.devscafe.citymustgrow.protocol.QuestView(3, "rivals:a:b", title, pitch, "Pedra Alta", "Ana Reis",
                java.util.List.of(heard, new com.devscafe.citymustgrow.protocol.QuestView.Step(witness.hint(), true, true, false)),
                java.util.List.of(new com.devscafe.citymustgrow.protocol.QuestView.Choice("side_giver",
                                said("citymustgrow.quest.rivals.choice.side", "Ana Reis")),
                        new com.devscafe.citymustgrow.protocol.QuestView.Choice("reconcile",
                                said("citymustgrow.quest.rivals.choice.reconcile", "Ana Reis", "Rui Costa"))),
                2, com.devscafe.citymustgrow.protocol.QuestView.State.ACTIVE, com.devscafe.citymustgrow.protocol.QuestView.NOTHING);
        var card = new com.devscafe.citymustgrow.protocol.VillagerCard(-1, "Ana Reis", "Pedra Alta", "minecraft:farmer", 2, false, false,
                "", "", java.util.List.of(), 0, "work", true, false,
                new com.devscafe.citymustgrow.protocol.MarketOffer.Anchor(0, 0, 0, 1_000_000), true, 12, "friendly", true, "chatty",
                java.util.List.of(offered, ripe), new com.devscafe.citymustgrow.protocol.Face("farmer", new java.util.UUID(5, 9),
                        com.devscafe.citymustgrow.protocol.ActorView.Sex.WOMAN));
        context.setScreen(() -> new com.devscafe.citymustgrow.client.villager.VillagerScreen(card, payload -> { }));
        context.waitTicks(3);
        context.runOnClient(client -> ((com.devscafe.citymustgrow.client.villager.VillagerScreen) client.screen)
                .show(com.devscafe.citymustgrow.client.villager.VillagerScreen.Tab.QUESTS));
        context.waitTicks(2);
        context.takeScreenshot("card_missions_offered");
        context.runOnClient(client -> ((com.devscafe.citymustgrow.client.villager.VillagerScreen) client.screen).pickQuest(1));
        context.waitTicks(2);
        context.takeScreenshot("card_missions_to_settle");

        var being = new com.devscafe.citymustgrow.protocol.QuestView(5, "rivals:c:d", title, pitch, "Pedra Alta", "Ana Reis",
                java.util.List.of(heard, witness), java.util.List.of(), 3, com.devscafe.citymustgrow.protocol.QuestView.State.ACTIVE,
                com.devscafe.citymustgrow.protocol.QuestView.NOTHING);
        var done = new com.devscafe.citymustgrow.protocol.QuestView(4, "rumour:y", said("citymustgrow.quest.rumour.title", "Rui Costa"),
                said("citymustgrow.quest.rumour.pitch.0"), "Vale do Sol", "Rui Costa", java.util.List.of(), java.util.List.of(), 0,
                com.devscafe.citymustgrow.protocol.QuestView.State.DONE, said("citymustgrow.quest.rumour.choice.accuse", "Eva Lopes"));
        var failed = new com.devscafe.citymustgrow.protocol.QuestView(2, "rivals:e:f", title, pitch, "Vale do Sol", "Ana Reis",
                java.util.List.of(), java.util.List.of(), 0, com.devscafe.citymustgrow.protocol.QuestView.State.FAILED,
                com.devscafe.citymustgrow.protocol.QuestView.NOTHING);
        var journal = new com.devscafe.citymustgrow.protocol.QuestList(com.devscafe.citymustgrow.protocol.QuestList.Kind.JOURNAL, "",
                java.util.List.of(being, done, failed));
        context.setScreen(() -> new com.devscafe.citymustgrow.client.quest.QuestScreen(journal, payload -> { }));
        context.waitTicks(3);
        context.takeScreenshot("journal_of_missions");
        context.runOnClient(client -> ((com.devscafe.citymustgrow.client.quest.QuestScreen) client.screen).pick(1));
        context.waitTicks(2);
        context.takeScreenshot("journal_mission_done");
        var board = new com.devscafe.citymustgrow.protocol.QuestList(com.devscafe.citymustgrow.protocol.QuestList.Kind.BOARD,
                "Pedra Alta", java.util.List.of(offered));
        context.setScreen(() -> new com.devscafe.citymustgrow.client.quest.QuestScreen(board, payload -> { }));
        context.waitTicks(3);
        context.takeScreenshot("board_missions");
        int shown = context.computeOnClient(client -> ((com.devscafe.citymustgrow.client.quest.QuestScreen) client.screen).quests().size());
        context.setScreen(() -> null);
        if (shown != 1) {
            throw new AssertionError("the board should show what the village offers: " + shown);
        }
    }

    /**
     * The identity tag (decision ficha-do-jogador): held and used as a player does, it asks the
     * server for the sheet, which opens on the character tab; a perk is picked and taken with a real
     * click on its button, and the server's answer shows it taken. Then the perks, missions and
     * statistics tabs, the missions' with a journal as the server would send it.
     */
    private static void characterSheetFromTheIdentityTag(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("item replace entity @a weapon.mainhand with citymustgrow:identity_tag");
        // Looking at the sky: a use on the table or board in front would open those instead.
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 -90");
        server.runOnServer(minecraft -> minecraft.getPlayerList().getPlayers().forEach(player -> {
            var xp = new java.util.EnumMap<com.devscafe.citymustgrow.core.progression.Skill, Long>(
                    com.devscafe.citymustgrow.core.progression.Skill.class);
            int[] levels = {6, 3, 2, 5, 4, 1, 7};
            var skills = com.devscafe.citymustgrow.core.progression.Skill.values();
            for (int i = 0; i < skills.length; i++) {
                xp.put(skills[i], (com.devscafe.citymustgrow.core.progression.XpCurve.threshold(levels[i]) + 120L * i) * 100);
            }
            var tallies = new java.util.EnumMap<com.devscafe.citymustgrow.core.progression.Practice, Long>(
                    com.devscafe.citymustgrow.core.progression.Practice.class);
            tallies.put(com.devscafe.citymustgrow.core.progression.Practice.MELEE_KILL, 41L);
            tallies.put(com.devscafe.citymustgrow.core.progression.Practice.RIDDEN_BLOCK, 2_310L);
            tallies.put(com.devscafe.citymustgrow.core.progression.Practice.TRADED_EMERALD, 388L);
            var sheet = new com.devscafe.citymustgrow.core.progression.Sheet(xp, java.util.List.of("strong_arm", "captain", "silver_tongue"),
                    tallies);
            com.devscafe.citymustgrow.common.sheet.Sheets.data(player.level()).put(player.getUUID(), sheet);
        }));
        context.waitTicks(5);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitFor(client -> client.screen instanceof com.devscafe.citymustgrow.client.sheet.SheetScreen, STATUS_TIMEOUT_TICKS);
        // The cursor out of the way, or a tooltip covers the page.
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(3);
        context.takeScreenshot("sheet_character");
        context.runOnClient(client -> {
            var screen = (com.devscafe.citymustgrow.client.sheet.SheetScreen) client.screen;
            screen.show(com.devscafe.citymustgrow.client.sheet.SheetScreen.Tab.PERKS);
            screen.pickSkill(0);
            screen.pickPerk("thick_skin");
        });
        context.waitTicks(2);
        context.takeScreenshot("sheet_perks_to_take");
        double[] take = context.computeOnClient(client -> {
            var button = ((com.devscafe.citymustgrow.ui.widget.KitScreen) client.screen).root().all().stream()
                    .filter(com.devscafe.citymustgrow.ui.widget.Button.class::isInstance)
                    .map(com.devscafe.citymustgrow.ui.widget.Button.class::cast)
                    .filter(each -> each.label().getString().equals(net.minecraft.network.chat.Component.translatable(
                            "citymustgrow.sheet.take").getString()))
                    .findFirst().orElseThrow(() -> new AssertionError("the open perk should have its take button"));
            var box = button.bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(take[0], take[1]);
        context.getInput().pressMouse(org.lwjgl.glfw.GLFW.GLFW_MOUSE_BUTTON_LEFT);
        context.waitFor(client -> client.screen instanceof com.devscafe.citymustgrow.client.sheet.SheetScreen screen
                && screen.picked().map(line -> line.state() == com.devscafe.citymustgrow.protocol.PlayerSheetView.State.TAKEN)
                .orElse(false), STATUS_TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(2);
        context.takeScreenshot("sheet_perk_taken");
        context.runOnClient(client -> {
            var screen = (com.devscafe.citymustgrow.client.sheet.SheetScreen) client.screen;
            screen.pickSkill(3);
            screen.pickPerk("warlord");
        });
        context.waitTicks(2);
        context.takeScreenshot("sheet_perks_leadership_locked");
        context.runOnClient(client -> ((com.devscafe.citymustgrow.client.sheet.SheetScreen) client.screen)
                .show(com.devscafe.citymustgrow.client.sheet.SheetScreen.Tab.STATS));
        context.waitTicks(2);
        context.takeScreenshot("sheet_statistics");
        var real = context.computeOnClient(client -> ((com.devscafe.citymustgrow.client.sheet.SheetScreen) client.screen).sheet());
        var title = said("citymustgrow.quest.rivals.title", "Ana Reis", "Rui Costa");
        var step = new com.devscafe.citymustgrow.protocol.QuestView.Step(said("citymustgrow.quest.rivals.hint.rival", "Rui Costa"),
                true, true, false);
        var being = new com.devscafe.citymustgrow.protocol.QuestView(5, "rivals:c:d", title,
                said("citymustgrow.quest.rivals.pitch.0", "Rui Costa"), "Pedra Alta", "Ana Reis", java.util.List.of(step),
                java.util.List.of(), 3, com.devscafe.citymustgrow.protocol.QuestView.State.ACTIVE,
                com.devscafe.citymustgrow.protocol.QuestView.NOTHING);
        var done = new com.devscafe.citymustgrow.protocol.QuestView(4, "rumour:y", said("citymustgrow.quest.rumour.title", "Rui Costa"),
                said("citymustgrow.quest.rumour.pitch.0"), "Vale do Sol", "Rui Costa", java.util.List.of(), java.util.List.of(), 0,
                com.devscafe.citymustgrow.protocol.QuestView.State.DONE, said("citymustgrow.quest.rumour.choice.accuse", "Eva Lopes"));
        var withQuests = new com.devscafe.citymustgrow.protocol.PlayerSheetView(real.name(), real.enabled(), real.mainLevel(),
                real.mainProgress(), real.points(), real.skills(), real.perks(), real.stats(), java.util.List.of(being, done));
        context.setScreen(() -> {
            var screen = new com.devscafe.citymustgrow.client.sheet.SheetScreen(withQuests, payload -> { });
            screen.show(com.devscafe.citymustgrow.client.sheet.SheetScreen.Tab.QUESTS);
            return screen;
        });
        context.waitTicks(3);
        context.takeScreenshot("sheet_missions");
        context.setScreen(() -> null);
        server.runCommand("item replace entity @a weapon.mainhand with air");
        if (real.perks().stream().noneMatch(line -> line.id().equals("thick_skin")
                && line.state() == com.devscafe.citymustgrow.protocol.PlayerSheetView.State.TAKEN)) {
            throw new AssertionError("the server should have taken Thick Skin");
        }
    }

    /**
     * A villager's trades in the kit (decision missoes §1): nine offers, one used up, a second cost
     * on some; a pick is the offer chosen. The menu is the client's own, filled as the server's
     * offers packet fills it.
     */
    private static void tradesInTheKit(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var menu = new com.devscafe.citymustgrow.protocol.TradeMenu(0, client.player.getInventory());
            var offers = new net.minecraft.world.item.trading.MerchantOffers();
            for (int i = 0; i < 9; i++) {
                offers.add(new net.minecraft.world.item.trading.MerchantOffer(
                        new net.minecraft.world.item.trading.ItemCost(net.minecraft.world.item.Items.EMERALD, i + 1),
                        i % 3 == 0 ? java.util.Optional.of(new net.minecraft.world.item.trading.ItemCost(
                                net.minecraft.world.item.Items.BOOK, 1)) : java.util.Optional.empty(),
                        new net.minecraft.world.item.ItemStack(i % 2 == 0 ? net.minecraft.world.item.Items.BREAD
                                : net.minecraft.world.item.Items.COD_BUCKET, i % 2 == 0 ? 6 : 1), 12, 2, 0.05F));
            }
            offers.get(2).setToOutOfStock();
            menu.setOffers(offers);
            menu.setMerchantLevel(2);
            menu.setXp(40);
            menu.setShowProgressBar(true);
            menu.setCanRestock(true);
            client.setScreen(new com.devscafe.citymustgrow.client.villager.TradeScreen(menu, client.player.getInventory(),
                    net.minecraft.network.chat.Component.literal("Henrique Rocha")));
        });
        context.waitTicks(3);
        context.runOnClient(client -> ((com.devscafe.citymustgrow.client.villager.TradeScreen) client.screen).choose(2));
        context.waitTicks(2);
        context.takeScreenshot("trades_in_the_kit");
        boolean usedUp = context.computeOnClient(client -> ((com.devscafe.citymustgrow.client.villager.TradeScreen) client.screen)
                .chosenOffer().map(net.minecraft.world.item.trading.MerchantOffer::isOutOfStock).orElse(false));
        context.setScreen(() -> null);
        if (!usedUp) {
            throw new AssertionError("the third offer, used up, should be the one chosen");
        }
    }

    private static void merchantAtItsDesk(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 25");
        server.runCommand("execute as @a at @s run setblock ~ ~ ~2 minecraft:air");
        server.runCommand("execute as @a at @s run setblock ~1 ~ ~3 citymustgrow:trading_desk");
        server.runCommand("execute as @a at @s run summon minecraft:villager ~-1 ~ ~3 "
                + "{NoAI:1b,Rotation:[180f,0f],VillagerData:{profession:\"citymustgrow:merchant\",level:2,type:\"minecraft:plains\"}}");
        context.waitTicks(20);
        context.takeScreenshot("merchant_at_its_desk");
    }
}
