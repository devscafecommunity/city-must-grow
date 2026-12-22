package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.openVillageChest;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.shiftClick;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.slotHolding;
import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.storehouse.VillageChestBlocks;
import com.devscafe.citymustgrow.common.trade.Goods;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Storage;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.VillageChestMenu;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

/**
 * The village chest: a block of its own, built from the village's own logs, that opens onto the
 * whole stock by pages (playtest: the vanilla chest was always full). What players take leaves the
 * stock and what they give joins it, at once and as far as the stock has room; their own
 * (customised) items stay theirs; a broken chest loses nothing.
 */
final class StorehouseGameTests {

    private static final BlockPos CENTER = new BlockPos(8, 1, 5);
    private static final ResourceId BREAD = ResourceId.parse("bread");
    private static final ResourceId OAK_LOG = ResourceId.parse("oak_log");
    private static final ResourceId COBBLESTONE = ResourceId.parse("cobblestone");
    private static final ResourceId BOW = ResourceId.parse("bow");
    private static final ResourceId DIAMOND_SWORD = ResourceId.parse("diamond_sword");
    /** Goods beyond one page. */
    private static final int MANY_GOODS = 60;

    private StorehouseGameTests() {
    }

    static void theVillageChestOpensOntoTheWholeStockByPages(GameTestHelper helper) {
        floor(helper);
        var village = foundVillage(helper);
        village.stockpile().deposit(OAK_LOG, 5);
        village.stockpile().deposit(BREAD, 10);
        village.stockpile().deposit(BOW, 64);
        BuiltInRegistries.ITEM.stream()
                .filter(item -> item != Items.AIR && item.getDefaultMaxStackSize() == 64)
                .map(Goods::id)
                .filter(good -> village.stockpile().amount(good) == 0)
                .limit(MANY_GOODS)
                .forEach(good -> village.stockpile().deposit(good, 3));
        var player = player(helper);
        long[] stone = new long[1];

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(village.storehouse().isPresent()
                        && helper.getLevel().getBlockState(chestPos(village)).is(VillageChestBlocks.block()),
                        "the village should have built its chest"))
                .thenExecute(() -> {
                    helper.assertTrue(village.stockpile().amount(OAK_LOG) == 3, "the chest cost two logs: " + found(helper, village));
                    var menu = openVillageChest(helper, player, village);
                    int goods = village.stockpile().snapshot().size();
                    helper.assertTrue(menu.goods() == goods && menu.pages() == 2 && menu.page() == 0,
                            goods + " goods take two pages, got " + menu.goods() + " on " + menu.pages());
                    helper.assertTrue(menu.capacity() == Storage.BASE, "the chest tells the capacity: " + menu.capacity());

                    // Sixty-four bows take one slot, not sixty-four: the slot shows one, the data says how many.
                    menu.search(Optional.of(List.of(Items.BOW, Items.BREAD)));
                    menu.broadcastChanges();
                    int bows = slotHolding(menu, Items.BOW, true);
                    helper.assertTrue(menu.goods() == 2 && menu.pages() == 1 && bows >= 0, "the search shows the bows and the bread");
                    helper.assertTrue(menu.slots.get(bows).getItem().getCount() == 1 && menu.amount(bows) == 64,
                            "one slot for all the bows, and how many there are: " + menu.amount(bows));

                    // Taking: a shift-click moves a stack to the player and out of the stock.
                    shiftClick(helper, menu, player, Items.BREAD, true);
                    helper.assertTrue(village.stockpile().amount(BREAD) == 0 && count(player, Items.BREAD) == 10,
                            "taken bread leaves the stock for the player");
                    helper.assertTrue(slotHolding(menu, Items.BREAD, true) < 0 && menu.goods() == 1, "and the page shows it gone");

                    // Giving: straight into the stock, whatever the page shows.
                    stone[0] = village.stockpile().amount(COBBLESTONE) + 5;
                    player.getInventory().add(new ItemStack(Items.COBBLESTONE, 5));
                    shiftClick(helper, menu, player, Items.COBBLESTONE, false);
                    helper.assertTrue(village.stockpile().amount(COBBLESTONE) == stone[0] && count(player, Items.COBBLESTONE) == 0,
                            "given stone joins the stock");

                    // A player's own item is not a village good.
                    var sword = new ItemStack(Items.DIAMOND_SWORD);
                    sword.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur"));
                    player.getInventory().add(sword);
                    shiftClick(helper, menu, player, Items.DIAMOND_SWORD, false);
                    helper.assertTrue(village.stockpile().amount(DIAMOND_SWORD) == 0 && count(player, Items.DIAMOND_SWORD) == 1,
                            "a player's own item stays with the player");

                    // The pages turn, and stop at the last.
                    menu.search(Optional.empty());
                    menu.clickMenuButton(player, VillageChestMenu.NEXT_PAGE);
                    menu.clickMenuButton(player, VillageChestMenu.NEXT_PAGE);
                    helper.assertTrue(menu.page() == 1 && menu.pages() == 2, "the second page is the last: " + menu.page());
                    long shown = menu.slots.stream().filter(menu::isStock).filter(slot -> slot.hasItem()).count();
                    helper.assertTrue(shown == menu.goods() - VillageChestMenu.SIZE, "the last page shows the rest: " + shown);
                    player.closeContainer();
                })
                .thenExecute(() -> helper.getLevel().destroyBlock(chestPos(village), true))
                .thenWaitUntil(() -> {
                    helper.assertTrue(village.stockpile().amount(BOW) == 64 && village.stockpile().amount(COBBLESTONE) == stone[0],
                            "a broken chest loses nothing: it held nothing");
                    helper.assertTrue(village.storehouse().isPresent()
                                    && helper.getLevel().getBlockState(chestPos(village)).is(VillageChestBlocks.block())
                                    && village.stockpile().amount(OAK_LOG) == 1,
                            "the village builds its chest again with two more logs: " + found(helper, village));
                })
                .thenExecute(() -> {
                    helper.getLevel().getServer().getPlayerList().remove(player);
                    villages(helper).remove(village.id());
                })
                .thenSucceed();
    }

    static void aFullStockTurnsGoodsAwayUntilAStorehouseMakesRoom(GameTestHelper helper) {
        floor(helper);
        var village = foundVillage(helper);
        var chestAt = helper.absolutePos(CENTER.east(2));
        helper.setBlock(CENTER.east(2), VillageChestBlocks.block());
        village.establishStorehouse(SettlementScanner.position(chestAt));
        village.stockpile().deposit(COBBLESTONE, Storage.BASE - 4);
        villages(helper).save(village);
        var player = player(helper);
        player.getInventory().add(new ItemStack(Items.COBBLESTONE, 10));

        var menu = openVillageChest(helper, player, village);
        shiftClick(helper, menu, player, Items.COBBLESTONE, false);
        helper.assertTrue(village.stockpile().amount(COBBLESTONE) == Storage.BASE && count(player, Items.COBBLESTONE) == 6,
                "the stock takes what it has room for and the rest stays with the player");
        shiftClick(helper, menu, player, Items.COBBLESTONE, false);
        helper.assertTrue(count(player, Items.COBBLESTONE) == 6, "a full stock takes no more");
        int stone = slotHolding(menu, Items.COBBLESTONE, true);
        helper.assertTrue(!menu.slots.get(stone).mayPlace(new ItemStack(Items.COBBLESTONE)), "nor does its slot");

        // A storehouse standing (not the one going up) gives room.
        village.plan().add(new Lot(Storage.STOREHOUSE, new Position(chestAt.getX() + 40, chestAt.getY(), chestAt.getZ()), 5, 5));
        shiftClick(helper, menu, player, Items.COBBLESTONE, false);
        helper.assertTrue(village.stockpile().amount(COBBLESTONE) == Storage.BASE + 6 && count(player, Items.COBBLESTONE) == 0,
                "with a storehouse the village has room again");
        menu.broadcastChanges();
        helper.assertTrue(menu.capacity() == Storage.BASE + Storage.PER_STOREHOUSE, "and the chest says so: " + menu.capacity());
        player.closeContainer();
        helper.getLevel().getServer().getPlayerList().remove(player);
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /** A world from before the village chest: the vanilla chest the village kept becomes one where it stands. */
    static void aVanillaChestAVillageKeptBecomesAVillageChest(GameTestHelper helper) {
        floor(helper);
        var village = foundVillage(helper);
        var chestAt = helper.absolutePos(CENTER.east(2));
        helper.setBlock(CENTER.east(2), Blocks.CHEST);
        var old = (ChestBlockEntity) helper.getLevel().getBlockEntity(chestAt);
        old.setItem(0, new ItemStack(Items.BREAD, 10)); // a copy of the stock, as the old chest showed it
        var sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur"));
        old.setItem(1, sword);                           // and something a player left there
        village.establishStorehouse(SettlementScanner.position(chestAt));
        village.stockpile().deposit(BREAD, 10);
        villages(helper).save(village);

        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(helper.getLevel().getBlockState(chestAt).is(VillageChestBlocks.block()),
                        "the old chest should become a village chest"))
                .thenExecute(() -> {
                    helper.assertTrue(village.storehouse().isPresent() && village.stockpile().amount(BREAD) == 10,
                            "the village keeps its chest and its stock, nothing twice");
                    var dropped = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(chestAt).inflate(3));
                    helper.assertTrue(dropped.stream().anyMatch(item -> item.getItem().is(Items.DIAMOND_SWORD)),
                            "what a player left in it drops out");
                    helper.assertTrue(dropped.stream().noneMatch(item -> item.getItem().is(Items.BREAD)),
                            "the copy of the stock does not");
                    dropped.forEach(ItemEntity::discard);
                    villages(helper).remove(village.id());
                })
                .thenSucceed();
    }

    /** No building a village raises asks for more of one good than a village with no storehouse has room for. */
    static void everyBuildingIsAffordableWithinTheBaseStorage(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var content = ContentLoader.load(server.getResourceManager(), 2, problem -> { });
        var blueprints = new TemplateBlueprints(server);
        for (var type : content.buildings()) {
            for (var landscape : Landscape.values()) {
                for (var template : type.templatesFor(landscape)) {
                    var loaded = blueprints.find(template);
                    if (loaded.isEmpty()) {
                        continue;
                    }
                    content.materials().costOf(loaded.get().blueprint().bill()).forEach((material, amount) ->
                            helper.assertTrue(amount <= Storage.BASE / 2, template + " asks for " + amount + " of " + material
                                    + ", too close to the " + Storage.BASE + " a village has room for"));
                }
            }
        }
        helper.succeed();
    }

    private static void floor(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.SMOOTH_STONE)); // not quarryable rock
    }

    private static Village foundVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.PLAINS),
                "Armazem Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        return village;
    }

    /** A connected player standing at the village center, within reach of its chest. */
    private static ServerPlayer player(GameTestHelper helper) {
        var player = GameTestSupport.connectPlayer(helper, "chest-tester");
        var at = helper.absolutePos(CENTER);
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        return player;
    }

    /** What a wait that ran out found: the logs left, the chest, and who else is in the book (a timeout says nothing by itself). */
    private static String found(GameTestHelper helper, Village village) {
        var others = villages(helper).all().stream().filter(other -> !other.id().equals(village.id())).map(Village::name).toList();
        return village.stockpile().amount(OAK_LOG) + " oak logs, " + village.storehouse().map(Object::toString).orElse("no chest")
                + ", other villages " + others;
    }

    private static BlockPos chestPos(Village village) {
        Position chest = village.storehouse().orElseThrow().chest();
        return new BlockPos(chest.x(), chest.y(), chest.z());
    }

    private static int count(ServerPlayer player, net.minecraft.world.item.Item item) {
        return player.getInventory().countItem(item);
    }
}
