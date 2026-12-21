package com.devscafe.citymustgrow.fabric.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.client.market.MarketScreen;
import com.devscafe.citymustgrow.client.villager.TradeScreen;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.commerce.HorseDeeds;
import com.devscafe.citymustgrow.common.info.VillageBoardBlocks;
import com.devscafe.citymustgrow.common.persistence.VillagesSavedData;
import com.devscafe.citymustgrow.common.profession.OwnProfession;
import com.devscafe.citymustgrow.common.sheet.Sheets;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.progression.Sheet;
import com.devscafe.citymustgrow.core.progression.Skill;
import com.devscafe.citymustgrow.core.progression.XpCurve;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;

/**
 * The trades in the real client (decision comercios): a horse dealer's stall opened as a player's use
 * does, a rider's horses on deeds with their numbers in the tooltip; the market of a jungle village
 * with the goods it makes. Screenshots in {@code fabric/build/run/clientGameTest/screenshots}, looked
 * at by hand.
 */
final class CommerceClientTests {

    private static final int TIMEOUT_TICKS = 200;
    /** The vanilla merchant menu's result slot, from the window's corner (the kit's trade screen keeps it). */
    private static final int RESULT_X = 220;
    private static final int RESULT_Y = 37;
    private static final int WINDOW_HEIGHT = 166;

    private CommerceClientTests() {
    }

    static void run(ClientGameTestContext context, TestDedicatedServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runCommand("clear @a");
        server.runCommand("give @a minecraft:emerald 64");
        server.runCommand("give @a minecraft:emerald 64");
        server.runCommand("time set noon");
        server.runCommand("execute as @a at @s run tp @s ~ ~ ~ 0 0");
        context.waitTicks(5);
        context.runOnClient(client -> client.gui.getChat().clearMessages(false));

        // A horse dealer before a rider of twelve levels: six horses, the better grades among them.
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            Sheets.data(level).put(player.getUUID(), new Sheet(Map.of(Skill.RIDING, XpCurve.threshold(12) * 100), List.of(), Map.of()));
            var dealer = new Actor(ActorType.get(), level);
            dealer.applyPersona(Townsfolk.persona());
            dealer.setVillagerData(dealer.getVillagerData().withProfession(Townsfolk.profession(OwnProfession.HORSE_DEALER.professionKey())));
            dealer.snapTo(player.getX() + 2, player.getY(), player.getZ(), 90, 0);
            dealer.setNoAi(true);
            dealer.addTag("commerce_client_test");
            level.addFreshEntity(dealer);
            CityMustGrow.running().orElseThrow().onEntityUse(player, InteractionHand.MAIN_HAND, dealer);
        });
        context.waitFor(client -> client.screen instanceof TradeScreen, TIMEOUT_TICKS);
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        var deeds = context.computeOnClient(client -> ((TradeScreen) client.screen).getMenu().getOffers().stream()
                .filter(offer -> HorseDeeds.read(offer.getResult()).isPresent()).count());
        if (deeds < 4) {
            throw new AssertionError("a rider of twelve is shown more than three horses: " + deeds);
        }
        context.takeScreenshot("commerce_horse_dealer_stall");
        // The first horse picked: its deed in the result slot, its numbers in the tooltip.
        context.runOnClient(client -> ((TradeScreen) client.screen).choose(0));
        context.waitFor(client -> client.screen instanceof TradeScreen screen && !screen.getMenu().getSlot(2).getItem().isEmpty(),
                TIMEOUT_TICKS);
        double[] at = context.computeOnClient(client -> {
            var screen = client.screen;
            double left = (screen.width - 276) / 2.0;
            double top = (screen.height - WINDOW_HEIGHT) / 2.0;
            double scale = client.getWindow().getGuiScale();
            return new double[] {(left + RESULT_X + 8) * scale, (top + RESULT_Y + 8) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTicks(10);
        context.takeScreenshot("commerce_horse_deed_tooltip");
        context.runOnClient(client -> client.screen.onClose());
        context.waitTicks(5);

        // The market of a jungle village that has made its silk and indigo.
        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            var board = player.blockPosition().offset(1, 0, 1);
            var village = Village.found(new VillageId(new UUID(88, 1)), VillageSite.at(SettlementScanner.position(player.blockPosition()),
                    Landscape.JUNGLE), "Selva Alta", level.getSeed(), level.getGameTime());
            village.growPopulation(20);
            village.updateHomes(20);
            village.stockpile().deposit(ResourceId.parse("citymustgrow:silk"), 80);
            village.stockpile().deposit(ResourceId.parse("citymustgrow:indigo"), 70);
            village.stockpile().deposit(ResourceId.parse("emerald"), 300);
            level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).save(village);
            level.setBlockAndUpdate(board, VillageBoardBlocks.block().defaultBlockState());
            var mod = CityMustGrow.running().orElseThrow();
            mod.onBoardUse(player, board);
            if (!mod.onBoardMarket(player)) {
                throw new AssertionError("the board should open the jungle village's market");
            }
        });
        context.waitFor(client -> client.screen instanceof MarketScreen screen
                && screen.offer().goods().stream().anyMatch(good -> good.item().equals("citymustgrow:silk")), TIMEOUT_TICKS);
        // Sorted by stock, as a player clicks the sort button: the goods it made come first.
        for (var sort : List.of("usual", "name", "price")) {
            clickButton(context, Component.translatable("citymustgrow.market.sort." + sort).getString());
            context.waitTicks(3);
        }
        context.getInput().setCursorPos(0, 0);
        context.waitTicks(10);
        context.takeScreenshot("commerce_market_goods");
        context.runOnClient(client -> client.screen.onClose());

        server.runOnServer(minecraft -> {
            var player = minecraft.getPlayerList().getPlayers().getFirst();
            var level = player.level();
            level.getDataStorage().computeIfAbsent(VillagesSavedData.TYPE).remove(new VillageId(new UUID(88, 1)));
            level.setBlockAndUpdate(player.blockPosition().offset(1, 0, 1), Blocks.AIR.defaultBlockState());
            level.getEntitiesOfClass(Actor.class, player.getBoundingBox().inflate(16), actor -> actor.getTags().contains("commerce_client_test"))
                    .forEach(Actor::discard);
            Sheets.data(level).put(player.getUUID(), Sheet.NEW);
        });
        server.runCommand("clear @a");
        context.waitTicks(5);
    }

    /** Clicks, as a player does, the button labelled {@code label} of the open kit screen. */
    private static void clickButton(ClientGameTestContext context, String label) {
        double[] at = context.computeOnClient(client -> {
            var button = ((KitScreen) client.screen).root().all().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(each -> each.label().getString().equals(label)).findFirst()
                    .orElseThrow(() -> new AssertionError("no button " + label));
            var box = button.bounds();
            double scale = client.getWindow().getGuiScale();
            return new double[] {(box.x() + box.width() / 2.0) * scale, (box.y() + box.height() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }
}
