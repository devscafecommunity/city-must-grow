package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundInteractPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * The village market, driven through real packets of a connected (fake) player: sneak-using a
 * villager opens it, clicks sell and buy in bulk against the village stock and treasury, and no
 * click of any kind can take a display item or create goods out of nothing.
 */
final class MarketGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final ResourceId IRON = ResourceId.parse("iron_ingot");
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId EMERALD = ResourceId.parse("emerald");
    private static final int TREASURY = 500;

    private MarketGameTests() {
    }

    static void playersTradeInBulkWithTheVillage(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Grande");
        fixture.village.stockpile().deposit(BREAD, 400);
        fixture.give(Items.IRON_INGOT, 640);
        var heirloom = new ItemStack(Items.IRON_INGOT);
        heirloom.set(DataComponents.CUSTOM_NAME, Component.literal("Grandpa's ingot"));
        fixture.player.getInventory().add(heirloom);

        fixture.use(false);
        helper.assertFalse(fixture.player.containerMenu instanceof ChestMenu, "plain use keeps vanilla behaviour, no market");
        fixture.openMarket();
        fixture.click(fixture.slotShowing(Items.IRON_INGOT), 0, ClickType.QUICK_MOVE); // shift-left: sell all

        long paid = fixture.count(Items.EMERALD);
        helper.assertTrue(fixture.count(Items.IRON_INGOT) == 1, "all 640 plain iron should be sold, the named one kept");
        helper.assertTrue(fixture.stock(IRON) == 640, "sold iron should join the stock, stock is " + fixture.stock(IRON));
        helper.assertTrue(paid > 0 && fixture.stock(EMERALD) == TREASURY - paid,
                "the player gets what the treasury paid: player " + paid + ", treasury " + fixture.stock(EMERALD));

        fixture.click(fixture.slotShowing(Items.BREAD), 1, ClickType.PICKUP); // right: buy a stack

        long spent = paid - fixture.count(Items.EMERALD);
        helper.assertTrue(fixture.count(Items.BREAD) == 64 && fixture.stock(BREAD) == 400 - 64,
                "a bought stack leaves the stock, player has " + fixture.count(Items.BREAD));
        helper.assertTrue(spent > 0 && fixture.stock(EMERALD) == TREASURY - paid + spent, "the price goes to the treasury");

        fixture.player.closeContainer();
        helper.assertTrue(fixture.displayItemsHeld() == 0, "no display item may reach the player's inventory");
        fixture.close();
        helper.succeed();
    }

    static void marketMenuNeverLeaksItems(GameTestHelper helper) {
        var fixture = Fixture.create(helper, "Feira Segura");
        fixture.village.stockpile().deposit(BREAD, 300);
        fixture.give(Items.IRON_INGOT, 100);
        fixture.give(Items.EMERALD, 50);
        long ironTotal = fixture.count(Items.IRON_INGOT) + fixture.stock(IRON);
        long breadTotal = fixture.count(Items.BREAD) + fixture.stock(BREAD);
        long emeraldTotal = fixture.count(Items.EMERALD) + fixture.stock(EMERALD);

        fixture.openMarket();
        var menu = fixture.player.containerMenu;
        for (var type : ClickType.values()) {
            for (int button : new int[] {0, 1, 2, 40}) {
                for (int slot : IntStream.concat(IntStream.range(0, menu.slots.size()), IntStream.of(-999, -1)).toArray()) {
                    fixture.click(slot, button, type);
                    helper.assertTrue(menu.getCarried().isEmpty(), type + " " + button + " on " + slot + " put an item on the cursor");
                }
            }
        }

        helper.assertTrue(fixture.count(Items.IRON_INGOT) + fixture.stock(IRON) == ironTotal, "iron must be conserved");
        helper.assertTrue(fixture.count(Items.BREAD) + fixture.stock(BREAD) == breadTotal, "bread must be conserved");
        helper.assertTrue(fixture.count(Items.EMERALD) + fixture.stock(EMERALD) == emeraldTotal, "emeralds must be conserved");
        helper.assertTrue(fixture.displayItemsHeld() == 0, "no display item may reach the player's inventory");
        fixture.close();
        helper.assertTrue(fixture.displayItemsHeld() == 0 && fixture.count(Items.EMERALD) + fixture.stock(EMERALD) == emeraldTotal,
                "disconnecting with the market open must not create items");
        helper.succeed();
    }

    /** A village with a treasury, a villager of it and a connected player standing next to them. */
    private record Fixture(GameTestHelper helper, Village village, Villager villager, ServerPlayer player) {

        static Fixture create(GameTestHelper helper, String name) {
            var level = helper.getLevel();
            BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                    .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE));
            var village = Village.found(new VillageId(UUID.randomUUID()),
                    VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), name,
                    level.getSeed(), level.getGameTime());
            village.stockpile().deposit(EMERALD, TREASURY);
            villages(helper).save(village);
            var villager = helper.spawn(EntityType.VILLAGER, CENTER.above().east(2));
            villager.setNoAi(true);
            var player = connectPlayer(helper);
            var at = helper.absolutePos(CENTER.above());
            player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
            return new Fixture(helper, village, villager, player);
        }

        /** A survival player on a fake connection, like {@code makeMockServerPlayerInLevel} (deprecated) does. */
        private static ServerPlayer connectPlayer(GameTestHelper helper) {
            var server = helper.getLevel().getServer();
            var cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.randomUUID(), "market-tester"), false);
            var player = new ServerPlayer(server, helper.getLevel(), cookie.gameProfile(), cookie.clientInformation());
            var connection = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(connection);
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
            player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
            player.setGameMode(GameType.SURVIVAL);
            return player;
        }

        /** Use on the villager, as the client sends it, sneaking or not. */
        void use(boolean sneaking) {
            player.connection.handleInteract(ServerboundInteractPacket.createInteractionPacket(villager, sneaking, InteractionHand.MAIN_HAND));
        }

        void openMarket() {
            use(true);
            if (!(player.containerMenu instanceof ChestMenu)) {
                throw helper.assertionException(Component.literal("sneak-using a villager should open the market, got "
                        + player.containerMenu.getClass().getSimpleName()));
            }
        }

        /** A click as a client sends it, claiming it emptied the clicked slot (as a cheating client might). */
        void click(int slot, int button, ClickType type) {
            AbstractContainerMenu menu = player.containerMenu;
            var claimed = new Int2ObjectOpenHashMap<HashedStack>();
            if (slot >= 0) {
                claimed.put(slot, HashedStack.EMPTY);
            }
            player.connection.handleContainerClick(new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(),
                    (short) slot, (byte) button, type, claimed, HashedStack.EMPTY));
        }

        int slotShowing(Item item) {
            var menu = player.containerMenu;
            return IntStream.range(0, 45).filter(slot -> menu.getSlot(slot).getItem().is(item)).findFirst()
                    .orElseThrow(() -> helper.assertionException(Component.literal("the market should show " + item)));
        }

        void give(Item item, int amount) {
            for (int left = amount; left > 0; left -= item.getDefaultMaxStackSize()) {
                player.getInventory().add(new ItemStack(item, Math.min(left, item.getDefaultMaxStackSize())));
            }
        }

        long count(Item item) {
            return items().stream().filter(stack -> stack.is(item)).mapToLong(ItemStack::getCount).sum();
        }

        long stock(ResourceId item) {
            return village.stockpile().amount(item);
        }

        /** Stacks with a lore (every display item has one) in the player's whole inventory. */
        long displayItemsHeld() {
            return items().stream().filter(stack -> !stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY).lines().isEmpty()).count();
        }

        private List<ItemStack> items() {
            var inventory = player.getInventory();
            return IntStream.range(0, inventory.getContainerSize()).mapToObj(inventory::getItem).toList();
        }

        void close() {
            helper.getLevel().getServer().getPlayerList().remove(player);
            villager.discard();
            villages(helper).remove(village.id());
        }
    }
}
