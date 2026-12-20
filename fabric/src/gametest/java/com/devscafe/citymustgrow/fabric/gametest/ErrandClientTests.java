package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.client.map.KingdomMapScreen;
import com.devscafe.citymustgrow.client.map.MapMarkers;
import com.devscafe.citymustgrow.client.quest.QuestScreen;
import com.devscafe.citymustgrow.client.village.VillageKeys;
import com.devscafe.citymustgrow.common.quest.Quests;
import com.devscafe.citymustgrow.fabric.CityMustGrowFabricClient;
import com.devscafe.citymustgrow.protocol.QuestView;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;

/**
 * The errands (decision missoes §11) as the server makes them, on the client: a village founded where
 * the player stands and a neighbour, five errands taken with the debug command (a bounty, a hunt,
 * food, a letter, a traveller's tale), three monsters killed by the player for the hunt; the journal
 * opened with its key, in English and Portuguese, shows them with the hunt's count; the kingdom's map
 * shows where each sends the player (the hideout, the spot of the tale, the neighbour).
 */
final class ErrandClientTests {

    private static final int TIMEOUT_TICKS = 600;
    private static final List<String> KINDS = List.of("hideout", "hunt", "famine", "tale");

    private ErrandClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("time set noon");
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var log = Quests.data(player.level()).log();
            log.active(player.getUUID()).forEach(quest -> log.abandon(player.getUUID(), quest.id(), Quests.today(player.level())));
        });
        server.runCommand("execute as @a at @s run citymustgrow debug found Vila das Tarefas");
        server.runCommand("execute as @a at @s positioned ~150 ~ ~90 run citymustgrow debug found Vila Vizinha");
        KINDS.forEach(kind -> server.runCommand("execute as @a at @s run citymustgrow debug quest errand " + kind + " force"));
        server.runCommand("execute as @a at @s run citymustgrow debug quest errand letter");
        for (int i = 0; i < 3; i++) {
            server.runCommand("execute as @a at @s run summon minecraft:zombie ~3 ~ ~3");
        }
        server.runCommand("execute as @e[type=minecraft:zombie] at @s run damage @s 1000 minecraft:player_attack by @p");
        server.runCommand("give @a citymustgrow:kingdom_map");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 20");
        var state = CityMustGrowFabricClient.client().maps().state();
        context.waitFor(client -> state.map().quests().stream().filter(pin -> !pin.offered()).count() >= 5, TIMEOUT_TICKS);

        context.waitFor(client -> client.screen == null, TIMEOUT_TICKS);
        quiet(context);
        context.getInput().pressKey(VillageKeys.JOURNAL);
        context.waitFor(client -> client.screen instanceof QuestScreen, TIMEOUT_TICKS);
        var quests = context.computeOnClient(client -> ((QuestScreen) client.screen).quests());
        int hunt = index(quests, "hunt");
        var count = quests.get(hunt).steps().getFirst().hint().args().getLast().amount();
        if (count != 3) {
            throw new AssertionError("the hunt's step should count the three monsters killed: " + quests.get(hunt).steps());
        }
        context.getInput().setCursorPos(0, 0);
        pickAndShoot(context, hunt, "errands_journal_hunt");
        pickAndShoot(context, index(quests, "hideout"), "errands_journal_hideout");
        pickAndShoot(context, index(quests, "famine"), "errands_journal_famine");
        language(context, "pt_pt");
        try {
            pickAndShoot(context, index(quests, "tale"), "errands_journal_tale_pt");
            pickAndShoot(context, hunt, "errands_journal_hunt_pt");
        } finally {
            language(context, "en_us");
        }

        var hideout = state.map().quests().stream().filter(pin -> pin.source().equals("hideout") && !pin.offered()).findFirst()
                .orElseThrow(() -> new AssertionError("the bounty should be on the map: " + state.map().quests()));
        var target = hideout.targets().getFirst();
        if (!target.isPlace() || !target.place().equals("hideout")) {
            throw new AssertionError("the bounty's map target should be the hideout: " + target);
        }
        context.setScreen(() -> null);
        context.runOnClient(client -> CityMustGrowFabricClient.client().maps().openAt(Optional.of(MapMarkers.questKey(hideout.id(),
                hideout.origin()))));
        context.waitFor(client -> client.screen instanceof KingdomMapScreen, TIMEOUT_TICKS);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.QUESTS));
        context.waitTicks(5);
        context.takeScreenshot("errands_on_the_map");
        var tale = state.map().quests().stream().filter(pin -> pin.source().equals("tale") && !pin.offered()).findFirst().orElseThrow();
        context.setScreen(() -> null);
        context.runOnClient(client -> CityMustGrowFabricClient.client().maps().openAt(Optional.of(MapMarkers.questKey(tale.id(),
                tale.origin()))));
        context.waitFor(client -> client.screen instanceof KingdomMapScreen, TIMEOUT_TICKS);
        context.runOnClient(client -> ((KingdomMapScreen) client.screen).show(KingdomMapScreen.Section.LEGEND));
        context.waitTicks(5);
        context.takeScreenshot("errands_on_the_map_legend");
        // The legend scrolled with the wheel to its end: the errands' seals.
        context.getInput().setCursorPos(680, 250);
        context.getInput().scroll(-30);
        context.waitTicks(3);
        context.getInput().setCursorPos(0, 0);
        context.takeScreenshot("errands_on_the_map_legend_end");
        context.setScreen(() -> null);
        quiet(context);
        context.waitTicks(3);
        context.takeScreenshot("errands_minimap");

        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var log = Quests.data(player.level()).log();
            log.active(player.getUUID()).forEach(quest -> log.abandon(player.getUUID(), quest.id(), Quests.today(player.level())));
        });
        server.runCommand("clear @a");
        context.waitTicks(5);
    }

    /** No toast nor chat line over the screenshots. */
    private static void quiet(ClientGameTestContext context) {
        context.runOnClient(client -> {
            client.getToastManager().clear();
            client.gui.getChat().clearMessages(false);
        });
    }

    private static int index(List<QuestView> quests, String kind) {
        return IntStream.range(0, quests.size()).filter(i -> quests.get(i).title().key().equals("citymustgrow.quest." + kind + ".title"))
                .findFirst().orElseThrow(() -> new AssertionError("no " + kind + " errand in the journal: " + quests.stream()
                        .map(quest -> quest.title().key()).toList()));
    }

    private static void pickAndShoot(ClientGameTestContext context, int index, String name) {
        context.runOnClient(client -> ((QuestScreen) client.screen).pick(index));
        context.waitTicks(3);
        context.takeScreenshot(name);
    }

    private static void language(ClientGameTestContext context, String locale) {
        boolean changed = context.computeOnClient(client -> {
            if (client.getLanguageManager().getSelected().equals(locale)) {
                return false;
            }
            client.getLanguageManager().setSelected(locale);
            client.options.languageCode = locale;
            client.reloadResourcePacks();
            return true;
        });
        if (changed) {
            context.waitTicks(5);
            context.waitFor(client -> client.getOverlay() == null, TIMEOUT_TICKS);
        }
    }
}
