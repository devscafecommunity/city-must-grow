package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.client.tavern.TavernScreen;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.sheet.Sheets;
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
import com.devscafe.citymustgrow.protocol.TavernView;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import org.lwjgl.glfw.GLFW;

/**
 * The tavern in the real client (decision tavernas-e-mercenarios §8): a town's tavern stands by
 * the player, its keeper is used and the server sends the tavern; a band is hired with the real
 * mouse and the tavern comes back with it gone and the retinue grown; the companions' tab shows a
 * companion's card, who is asked to join with the mouse too; the followers stand by the player in the
 * world. Screenshots in {@code fabric/build/run/clientGameTest/screenshots}, looked at by hand.
 */
final class TavernClientTests {

    private static final int TIMEOUT_TICKS = 200;

    private TavernClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("give @a minecraft:emerald 64");
        server.runCommand("give @a minecraft:emerald 64");
        server.runCommand("time set noon");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
        String village = server.computeOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var origin = player.blockPosition().offset(-30, -1, 20);
            var town = Village.found(new VillageId(new UUID(77, 77)), VillageSite.at(SettlementScanner.position(origin),
                    Landscape.PLAINS), "Pedra Alta", level.getSeed(), level.getGameTime());
            town.raiseLevel(VillageLevel.TOWN);
            var recipe = Structures.design(new Brief(TavernGenerator.TYPE, TavernGenerator.FLOORS, 3, 9, 13, 11, 15, Palettes.DEFAULT,
                    Long.MAX_VALUE, 11L)).orElseThrow();
            var lot = new Lot(TavernPlaces.TAVERN, SettlementScanner.position(origin), recipe.width(), recipe.depth());
            town.plan().add(lot);
            level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(town);
            level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE).finished(town.id(), lot, recipe.id(), 0);
            var xp = new EnumMap<Skill, Long>(Skill.class);
            xp.put(Skill.LEADERSHIP, XpCurve.threshold(8) * 100);
            xp.put(Skill.TRADE, XpCurve.threshold(6) * 100);
            xp.put(Skill.COMBAT, XpCurve.threshold(10) * 100);
            Sheets.data(level).put(player.getUUID(), new Sheet(xp, List.of(), Map.of()));
            var mod = CityMustGrow.running().orElseThrow();
            // The tavern raised whole, as the village's builders leave it.
            mod.runtime().flatMap(runtime -> runtime.dimension(level.dimension())).orElseThrow().raise(recipe.id(), origin);
            mod.taverns().keep(level);
            var spot = TavernPlaces.of(level, town.id()).orElseThrow().keeper();
            player.teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 2.5);
            var keeper = level.getEntitiesOfClass(Actor.class, new net.minecraft.world.phys.AABB(spot).inflate(4),
                    actor -> actor.persona().filter(Taverns.KEEPER::equals).isPresent()).getFirst();
            // As the player's use of the keeper does: the tavern is sent.
            mod.onEntityUse(player, InteractionHand.MAIN_HAND, keeper);
            return town.id().value().toString();
        });
        context.waitFor(client -> client.screen instanceof TavernScreen, TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        context.takeScreenshot("tavern_mercenaries");

        // Hire the first band the player may, with the real mouse.
        var before = context.computeOnClient(client -> ((TavernScreen) client.screen).tavern());
        var band = before.bands().stream().filter(shown -> shown.verdict() == TavernView.Verdict.OK).findFirst()
                .orElseThrow(() -> new AssertionError("a band the player may hire: " + before.bands()));
        // Pick its row with the mouse, then the button under its figure.
        clickRow(context, before.bands().indexOf(band));
        context.waitFor(client -> client.screen instanceof TavernScreen screen
                && screen.band().filter(band::equals).isPresent(), TIMEOUT_TICKS);
        clickButton(context, Component.translatable("citymustgrow.tavern.hire.price", band.price()).getString(), 0);
        context.waitFor(client -> client.screen instanceof TavernScreen screen && screen.tavern().retinue() == band.count(),
                TIMEOUT_TICKS);
        var after = context.computeOnClient(client -> ((TavernScreen) client.screen).tavern());
        if (after.bands().get(band.index()).verdict() != TavernView.Verdict.GONE || after.purse() != before.purse() - band.price()) {
            throw new AssertionError("the band hired is gone and paid for: " + after);
        }
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(5);
        context.takeScreenshot("tavern_band_hired");

        context.runOnClient(client -> ((TavernScreen) client.screen).show(TavernScreen.Tab.COMPANIONS));
        context.waitTicks(5);
        context.takeScreenshot("tavern_companion_card");
        var hero = context.computeOnClient(client -> ((TavernScreen) client.screen).hero());
        if (hero.isPresent() && hero.get().verdict() == TavernView.Verdict.OK) {
            clickButton(context, Component.translatable("citymustgrow.tavern.recruit").getString(), 0);
            context.waitFor(client -> client.screen instanceof TavernScreen screen
                    && screen.tavern().retinue() == band.count() + 1, TIMEOUT_TICKS);
            context.getInput().setCursorPos(0, 0);
            context.waitTicks(5);
            context.takeScreenshot("tavern_companion_joined");
        }
        context.runOnClient(client -> client.screen.onClose());
        context.waitTicks(40);
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 180 10");
        context.waitTicks(20);
        context.takeScreenshot("tavern_retinue_follows");

        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var mod = CityMustGrow.running().orElseThrow();
            Taverns.data(level).put(player.getUUID(), Retinue.NONE);
            mod.taverns().bodies().of(player.getUUID()).forEach(Actor::discard);
            var id = VillageId.parse(village);
            TavernPlaces.of(level, id).ifPresent(tavern -> level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE)
                    .forget(id, tavern.lot()));
            level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).remove(id);
            level.getEntitiesOfClass(Actor.class, player.getBoundingBox().inflate(64),
                    actor -> actor.persona().filter(Taverns.KEEPER::equals).isPresent()).forEach(Actor::discard);
        });
        server.runCommand("clear @a");
        context.waitTicks(5);
    }

    /** Clicks the row {@code index} of the open screen's first list. */
    private static void clickRow(ClientGameTestContext context, int index) {
        double[] at = context.computeOnClient(client -> {
            var list = ((KitScreen) client.screen).root().all().stream()
                    .filter(com.devscafe.citymustgrow.ui.widget.ScrollList.class::isInstance)
                    .map(node -> (com.devscafe.citymustgrow.ui.widget.ScrollList<?>) node).findFirst()
                    .orElseThrow(() -> new AssertionError("the bands should be a list"));
            var box = list.bounds();
            int row = list.rowHeight().getAsInt();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + 30) * scale, (box.y() + 4 + row * index + row / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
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
