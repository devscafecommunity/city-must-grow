package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.client.tavern.TavernTalkScreen;
import com.devscafe.citymustgrow.client.tavern.TavernTalkWords;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.tavern.TavernFolk;
import com.devscafe.citymustgrow.common.tavern.TavernPlaces;
import com.devscafe.citymustgrow.common.tavern.Taverns;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.core.structure.Brief;
import com.devscafe.citymustgrow.core.structure.Palettes;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.structure.TavernGenerator;
import com.devscafe.citymustgrow.core.tavern.Retinue;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.TavernTalk;
import com.devscafe.citymustgrow.protocol.TavernView;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import org.lwjgl.glfw.GLFW;

/**
 * The living tavern in the real client (decision tavernas-e-mercenarios, «taberna viva»): a town's
 * tavern stands by the player on a day with a band's man, a companion and a traveller in; they are
 * there in body (the man standing, the companion at a table); the band's man is talked to and the
 * band hired with the real mouse; the companion is talked to about their story and asked to join;
 * the traveller and the keeper's goods are opened. Screenshots in
 * {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class TavernClientTests {

    private static final int TIMEOUT_TICKS = 200;

    private TavernClientTests() {
    }

    /** What the server set up: the tavern's village, and who is in today. */
    private record Setup(String village, String look, int band, String companion, String visitor) {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("give @a minecraft:emerald 64");
        server.runCommand("give @a minecraft:emerald 64");
        server.runCommand("time set noon");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
        Setup setup = server.computeOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var origin = player.blockPosition().offset(-30, -1, 20);
            var recipe = Structures.design(new Brief(TavernGenerator.TYPE, TavernGenerator.FLOORS, 3, 9, 13, 11, 15, Palettes.DEFAULT,
                    Long.MAX_VALUE, 11L)).orElseThrow();
            var lot = new Lot(TavernPlaces.TAVERN, SettlementScanner.position(origin), recipe.width(), recipe.depth());
            var mod = CityMustGrow.running().orElseThrow();
            // The tavern raised whole, as the village's builders leave it.
            mod.runtime().flatMap(runtime -> runtime.dimension(level.dimension())).orElseThrow().raise(recipe.id(), origin);
            var xp = new EnumMap<Skill, Long>(Skill.class);
            xp.put(Skill.LEADERSHIP, XpCurve.threshold(8) * 100);
            xp.put(Skill.TRADE, XpCurve.threshold(6) * 100);
            xp.put(Skill.COMBAT, XpCurve.threshold(10) * 100);
            Sheets.data(level).put(player.getUUID(), new Sheet(xp, List.of(), Map.of()));
            // Who is in goes by the day: the first of a row of villages whose day it is.
            for (int attempt = 0; attempt < 128; attempt++) {
                var town = Village.found(new VillageId(new UUID(77, attempt)), VillageSite.at(SettlementScanner.position(origin),
                        Landscape.PLAINS), "Pedra Alta", level.getSeed(), level.getGameTime());
                town.raiseLevel(VillageLevel.TOWN);
                town.plan().add(lot);
                level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(town);
                level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).finished(town.id(), lot, recipe.id(), 0);
                var tavern = TavernPlaces.of(level, town.id()).orElseThrow();
                var today = mod.taverns().today(level, tavern);
                if (today.bands().isEmpty() || today.companions().isEmpty() || today.visitors().isEmpty()) {
                    level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).forget(town.id(), lot);
                    level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).remove(town.id());
                    continue;
                }
                mod.taverns().keep(level);
                mod.taverns().keepFolk(level, tavern);
                // From the room's corner farthest from the bar, under the ceiling, looking at it: the
                // taproom and who is in it (a spectator's eye, so nothing stands in the way).
                var keeper = tavern.keeper();
                double ix = Math.abs(lot.origin().x() + 2.5 - keeper.getX()) > Math.abs(lot.maxX() - 1.5 - keeper.getX())
                        ? lot.origin().x() + 2.5 : lot.maxX() - 1.5;
                double iz = Math.abs(lot.origin().z() + 2.5 - keeper.getZ()) > Math.abs(lot.maxZ() - 1.5 - keeper.getZ())
                        ? lot.origin().z() + 2.5 : lot.maxZ() - 1.5;
                float yaw = (float) Math.toDegrees(Math.atan2(-(keeper.getX() + 0.5 - ix), keeper.getZ() + 0.5 - iz));
                String look = String.format(java.util.Locale.ROOT, "tp @a %.2f %.2f %.2f %.1f 30", ix, keeper.getY() + 0.9, iz, yaw);
                return new Setup(town.id().value().toString(), look, today.bands().getFirst(), today.companions().getFirst(),
                        today.visitors().getFirst().id().toString());
            }
            throw new AssertionError("no village has a band, a companion and a traveller in today");
        });
        server.runCommand("gamemode spectator @a");
        server.runCommand(setup.look());
        context.waitTicks(40);
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));
        context.waitTicks(2);
        context.takeScreenshot("tavern_interior");
        server.runCommand("gamemode survival @a");
        // Back on the floor, inside the tavern, to talk.
        server.runCommand("execute as @a at @s run tp @s ~ ~-0.9 ~");
        context.waitTicks(5);

        // The band's man: a plain talk, his terms, and the band hired with the real mouse.
        use(server, setup, TavernFolk.Kind.BAND, Integer.toString(setup.band()));
        context.waitFor(client -> client.screen instanceof TavernTalkScreen screen && screen.talk().subject() == TavernTalk.Subject.BAND,
                TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        context.takeScreenshot("tavern_band_talk");
        clickButton(context, Component.translatable(TavernTalkWords.Topic.TERMS.key()).getString(), 0);
        context.waitFor(client -> client.screen instanceof TavernTalkScreen screen && screen.topic() == TavernTalkWords.Topic.TERMS,
                TIMEOUT_TICKS);
        var before = context.computeOnClient(client -> ((TavernTalkScreen) client.screen).talk());
        var band = before.band().filter(shown -> shown.verdict() == TavernView.Verdict.OK)
                .orElseThrow(() -> new AssertionError("a band the player may hire: " + before.band()));
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(5);
        context.takeScreenshot("tavern_band_terms");
        clickButton(context, Component.translatable("citymustgrow.tavern.talk.act.band.price", band.price()).getString(), 0);
        context.waitFor(client -> client.screen instanceof TavernTalkScreen screen && screen.talk().tavern().retinue() == band.count(),
                TIMEOUT_TICKS);
        var after = context.computeOnClient(client -> ((TavernTalkScreen) client.screen).talk());
        if (after.band().map(TavernView.Band::verdict).orElse(TavernView.Verdict.OK) != TavernView.Verdict.GONE
                || after.tavern().purse() != before.tavern().purse() - band.price()) {
            throw new AssertionError("the band hired is gone and paid for: " + after);
        }
        context.runOnClient(client -> client.screen.onClose());

        // The companion at their table: who they are, their story, and the invitation.
        use(server, setup, TavernFolk.Kind.COMPANION, setup.companion());
        context.waitFor(client -> client.screen instanceof TavernTalkScreen screen
                && screen.talk().subject() == TavernTalk.Subject.COMPANION, TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        context.takeScreenshot("tavern_companion_talk");
        clickButton(context, Component.translatable(TavernTalkWords.Topic.STORY.key()).getString(), 0);
        context.waitFor(client -> client.screen instanceof TavernTalkScreen screen && screen.topic() == TavernTalkWords.Topic.STORY,
                TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(5);
        context.takeScreenshot("tavern_companion_story");
        var hero = context.computeOnClient(client -> ((TavernTalkScreen) client.screen).talk().hero());
        if (hero.isPresent() && hero.get().verdict() == TavernView.Verdict.OK) {
            clickButton(context, Component.translatable("citymustgrow.tavern.talk.act.companion.price", hero.get().price()).getString(), 0);
            context.waitFor(client -> client.screen instanceof TavernTalkScreen screen
                    && screen.talk().tavern().retinue() == band.count() + 1, TIMEOUT_TICKS);
        }
        context.runOnClient(client -> client.screen.onClose());

        // A traveller, and the keeper's goods.
        use(server, setup, TavernFolk.Kind.VISITOR, setup.visitor());
        context.waitFor(client -> client.screen instanceof TavernTalkScreen screen
                && screen.talk().id().equals(setup.visitor()), TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        context.takeScreenshot("tavern_visitor_talk");
        context.runOnClient(client -> client.screen.onClose());
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var keeper = level.getEntitiesOfClass(Actor.class, player.getBoundingBox().inflate(24),
                    actor -> actor.persona().filter(Taverns.KEEPER::equals).isPresent()).getFirst();
            // Up to the bar: one trades from within a few steps.
            player.teleportTo(keeper.getX(), keeper.getY(), keeper.getZ());
            CityMustGrow.running().orElseThrow().onEntityUse(player, InteractionHand.MAIN_HAND, keeper);
        });
        context.waitFor(client -> client.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>,
                TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        context.takeScreenshot("tavern_keeper_goods");
        context.runOnClient(client -> client.screen.onClose());
        context.waitTicks(40);
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ ~180 10");
        context.waitTicks(20);
        context.takeScreenshot("tavern_retinue_follows");

        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var mod = CityMustGrow.running().orElseThrow();
            Taverns.data(level).put(player.getUUID(), Retinue.NONE);
            mod.taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
            var id = VillageId.parse(setup.village());
            mod.taverns().folk().clear(id);
            TavernPlaces.of(level, id).ifPresent(tavern -> level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE)
                    .forget(id, tavern.lot()));
            level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).remove(id);
            level.getEntitiesOfClass(Actor.class, player.getBoundingBox().inflate(64),
                    actor -> actor.persona().filter(Taverns.KEEPER::equals).isPresent()).forEach(Actor::discard);
        });
        server.runCommand("clear @a");
        context.waitTicks(5);
    }

    /** As the player's use of {@code kind} {@code id} in the tavern does: the talk is sent. */
    private static void use(TestDedicatedServerContext server, Setup setup, TavernFolk.Kind kind, String id) {
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var mod = CityMustGrow.running().orElseThrow();
            var body = mod.taverns().folk().body(new TavernFolk.Who(VillageId.parse(setup.village()), kind, id))
                    .orElseThrow(() -> new AssertionError("no body for " + kind + " " + id));
            mod.onEntityUse(player, InteractionHand.MAIN_HAND, body);
        });
    }

    /** Clicks, as a player does, the {@code nth} button labelled {@code label} of the open kit screen. */
    private static void clickButton(ClientGameTestContext context, String label, int nth) {
        double[] at = context.computeOnClient(client -> {
            var button = ((KitScreen) client.screen).root().all().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(each -> each.label().getString().equals(label)).skip(nth).findFirst()
                    .orElseThrow(() -> new AssertionError("no button " + label + " #" + nth));
            var box = button.bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }
}
