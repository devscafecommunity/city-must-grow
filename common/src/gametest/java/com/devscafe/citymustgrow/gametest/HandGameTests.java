package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.LevelGrowth;
import com.devscafe.citymustgrow.common.building.TemplateBlueprints;
import com.devscafe.citymustgrow.common.building.WorksSavedData;
import com.devscafe.citymustgrow.common.cartography.CartographersHandItem;
import com.devscafe.citymustgrow.common.cartography.HandOrdersSavedData;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.ConstructionService.Outcome;
import com.devscafe.citymustgrow.core.app.Steering;
import com.devscafe.citymustgrow.core.cartography.OrderDesk;
import com.devscafe.citymustgrow.core.cartography.Orders;
import com.devscafe.citymustgrow.core.cartography.Pin;
import com.devscafe.citymustgrow.core.cartography.Road;
import com.devscafe.citymustgrow.core.cartography.Zone;
import com.devscafe.citymustgrow.core.cartography.ZoneKind;
import com.devscafe.citymustgrow.core.planning.LotPlanner;
import com.devscafe.citymustgrow.core.structure.HouseGenerator;
import com.devscafe.citymustgrow.core.village.Construction;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageLevel;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.HandAct;
import com.devscafe.citymustgrow.protocol.HandView;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;

/**
 * The Cartographer's Hand (decision mao-do-cartografo): only the village's governor may use it (for
 * now an operator in creative, until the governance port lands); its orders are ruled on the server
 * and kept; the village's growth obeys them (the pinned building first, no lot on land kept clear,
 * what is ordered down comes down first); the roads ordered are trodden into the ground. The tests
 * run in an environment of their own ({@code citymustgrow:hand}), so their villages see no other.
 */
final class HandGameTests {

    private static final BlockPos CENTER = new BlockPos(12, 1, 12);
    private static final int ROOF = 12;
    /** Small radius so the lots stay inside the 24x24 test area. */
    private static final LotPlanner.Settings SETTINGS = new LotPlanner.Settings(8, 3, 1, 2, 1);
    private static final ResourceId FARM = ResourceId.parse("citymustgrow:farm");
    private static final ResourceId STOREHOUSE = ResourceId.parse("citymustgrow:storehouse");
    private static final ResourceId HOUSE = ResourceId.parse("citymustgrow:house");
    private static final Position ELSEWHERE = new Position(10_000, 1, 10_000);

    private HandGameTests() {
    }

    /**
     * A survival player, a creative one and a survival operator are all refused, the plan and every
     * order; an operator in creative opens the plan of the village they stand in and its orders are
     * ruled and kept; once out of creative their orders are refused again, without a word.
     */
    static void onlyTheGovernorMayDrawAVillagesPlan(GameTestHelper helper) {
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        var dimension = mod.runtime().orElseThrow().dimension(level.dimension()).orElseThrow();
        var village = found(helper, "Plano do Governador");
        var center = village.site().center();
        var player = GameTestSupport.connectPlayer(helper, "Governador");
        var server = level.getServer();
        player.teleportTo(center.x() + 0.5, center.y(), center.z() + 0.5);
        var hands = mod.hands();
        var book = dimension.growth().governed();
        try {
            boolean standsIn = dimension.villageAt(player.blockPosition()).filter(found -> found.id().equals(village.id())).isPresent();
            boolean survivalRefused = hands.open(player).isEmpty()
                    && hands.act(player, HandAct.markZone(HandView.ZoneKind.KEEP_CLEAR, center.x() + 5, center.z() + 5,
                            center.x() + 12, center.z() + 12)).isEmpty();
            player.setGameMode(GameType.CREATIVE);
            boolean creativeRefused = hands.open(player).isEmpty();
            player.setGameMode(GameType.SURVIVAL);
            // The village's king governs it, in survival and without being an operator (decision direito-de-reinar).
            com.devscafe.citymustgrow.common.governance.Governance.data(level).put(com.devscafe.citymustgrow.core.governance.Reign.crowned(
                    village.id(), player.getUUID(), "Governador", village.day(), com.devscafe.citymustgrow.core.governance.GovernanceSettings.DEFAULT));
            boolean kingOpens = hands.open(player).isPresent();
            com.devscafe.citymustgrow.common.governance.Governance.data(level).end(village.id());
            boolean dethronedRefused = hands.open(player).isEmpty();
            // The test server gives its operators no level of their own: a gamemaster, as a real server gives them.
            server.getPlayerList().op(player.nameAndId(), Optional.of(net.minecraft.server.permissions.LevelBasedPermissionSet.GAMEMASTER),
                    Optional.empty());
            boolean opRefused = hands.open(player).isEmpty();
            player.setGameMode(GameType.CREATIVE);
            var opened = hands.open(player);
            var marked = hands.act(player, HandAct.markZone(HandView.ZoneKind.KEEP_CLEAR, center.x() + 5, center.z() + 5,
                    center.x() + 12, center.z() + 12));
            var over = hands.act(player, HandAct.markZone(HandView.ZoneKind.FARMLAND, center.x() + 10, center.z() + 10,
                    center.x() + 20, center.z() + 20));
            var far = hands.act(player, HandAct.markZone(HandView.ZoneKind.FARMLAND, center.x() + 500, center.z(),
                    center.x() + 510, center.z() + 10));
            var kept = book.of(village.id());
            var refreshed = hands.view(dimension, village, false, "");
            player.setGameMode(GameType.SURVIVAL);
            var demoted = hands.act(player, HandAct.clearZone(center.x() + 6, center.z() + 6));
            var still = book.of(village.id());

            helper.assertTrue(standsIn, "the player stands in the village: " + player.blockPosition());
            helper.assertTrue(survivalRefused, "a survival player neither opens the plan nor gives orders");
            helper.assertTrue(creativeRefused, "a creative player who is no operator does not open the plan");
            helper.assertTrue(kingOpens, "the village's king opens its plan");
            helper.assertTrue(dethronedRefused, "a king no longer is refused");
            helper.assertTrue(opRefused, "an operator out of creative does not open the plan");
            helper.assertTrue(opened.filter(view -> view.open() && view.inside() && view.village().equals(village.name())
                    && !view.edge().isEmpty()).isPresent(), "an operator in creative opens the plan of the village: " + opened);
            helper.assertTrue(marked.equals(Optional.of(OrderDesk.Verdict.DONE)) && over.equals(Optional.of(OrderDesk.Verdict.OVERLAPS))
                    && far.equals(Optional.of(OrderDesk.Verdict.OFF_LAND)), "orders are ruled: " + marked + ", " + over + ", " + far);
            helper.assertTrue(kept.zones().equals(java.util.List.of(new Zone(ZoneKind.KEEP_CLEAR, center.x() + 5, center.z() + 5,
                    center.x() + 12, center.z() + 12))), "the zone that stood is kept: " + kept);
            helper.assertTrue(refreshed.zones().size() == 1 && refreshed.zones().getFirst().kind() == HandView.ZoneKind.KEEP_CLEAR,
                    "the plan shows it: " + refreshed.zones());
            helper.assertTrue(demoted.isEmpty() && still.equals(kept), "out of creative their orders are refused: " + demoted + ", " + still);
            helper.succeed();
        } finally {
            server.getPlayerList().deop(player.nameAndId());
            server.getPlayerList().remove(player);
            book.put(village.id(), Orders.NONE);
            villages(helper).remove(village.id());
        }
    }

    /**
     * A settled village would build its storehouse; its governor pins another building its growth
     * allows, and that is what it tries first. Once it starts, the pin is done with.
     */
    static void aPinnedBuildingIsTriedBeforeTheVillagesOwnChoice(GameTestHelper helper) {
        prepareGround(helper);
        var village = settled(helper, "Obra Marcada");
        var book = new HandOrdersSavedData();
        var growth = growth(helper).governedBy(book);
        growth.countHomes(village);
        var pinnable = Steering.pinnable(growth.ranking(village));
        var other = pinnable.stream().filter(id -> !id.equals(STOREHOUSE) && !VillageLevel.isTownHall(id)).findFirst();
        if (other.isEmpty()) {
            villages(helper).remove(village.id());
            helper.fail("the village's growth allows more than its storehouse: " + pinnable);
            return;
        }
        book.put(village.id(), Orders.NONE.withPin(Optional.of(Pin.of(other.get()))));

        var attempts = growth.decide(village);

        var left = book.of(village.id());
        villages(helper).remove(village.id());
        helper.assertTrue(!attempts.isEmpty() && attempts.getFirst().building().equals(other.get()),
                "the pinned " + other.get() + " is tried first: " + attempts);
        helper.assertTrue(attempts.getFirst().outcome() != Outcome.STARTED || left.pin().isEmpty(),
                "a pinned building that started is done with: " + left);
        helper.succeed();
    }

    /**
     * The village proposes where its pinned house would go, inside the zone its governor keeps for
     * houses; a proposal builds nothing and keeps nothing.
     */
    static void theVillageProposesWhereThePinnedHouseWouldGo(GameTestHelper helper) {
        prepareGround(helper);
        var village = settled(helper, "Lote Proposto");
        var center = village.site().center();
        var houses = new Zone(ZoneKind.RESIDENTIAL, center.x() - 11, center.z() - 11, center.x() + 11, center.z() - 4);
        var book = new HandOrdersSavedData();
        book.put(village.id(), Orders.NONE.withZones(list -> {
            list.add(houses);
            return list;
        }).withPin(Optional.of(Pin.of(HOUSE))));
        var growth = growth(helper).governedBy(book);

        var proposed = growth.propose(village, HOUSE);

        villages(helper).remove(village.id());
        helper.assertTrue(proposed.filter(lot -> houses.contains(lot.origin().x() + lot.width() / 2, lot.origin().z() + lot.depth() / 2))
                .isPresent(), "the pinned house would go in the zone for houses " + houses + ": " + proposed);
        helper.assertTrue(village.construction().isEmpty() && village.plan().lots().size() == 1, "a proposal builds nothing and keeps nothing");
        helper.succeed();
    }

    /** Land kept clear over the whole village leaves its storehouse no room; without the zone, the same village builds it. */
    static void landKeptClearLeavesTheVillageNoRoomThere(GameTestHelper helper) {
        prepareGround(helper);
        var village = settled(helper, "Terra Livre");
        var center = village.site().center();
        var book = new HandOrdersSavedData();
        book.put(village.id(), Orders.NONE.withZones(list -> {
            list.add(new Zone(ZoneKind.KEEP_CLEAR, center.x() - 60, center.z() - 60, center.x() + 60, center.z() + 60));
            return list;
        }));
        var growth = growth(helper).governedBy(book);
        growth.countHomes(village);

        var kept = growth.decide(village);
        boolean nothing = village.construction().isEmpty();
        var free = growth(helper).governedBy(new HandOrdersSavedData());
        free.countHomes(village);
        var freed = free.decide(village);
        var lot = village.construction().map(Construction::lot);
        villages(helper).remove(village.id());

        helper.assertTrue(nothing && kept.stream().anyMatch(attempt -> attempt.building().equals(STOREHOUSE)
                && attempt.outcome() == Outcome.NO_ROOM), "no lot goes on land kept clear: " + kept);
        helper.assertTrue(lot.isPresent() && freed.stream().anyMatch(attempt -> attempt.outcome() == Outcome.STARTED),
                "the same village with the land free builds: " + freed);
        helper.succeed();
    }

    /** A house the village built, ordered down by its governor, comes down before anything new is begun; the order is done with. */
    static void aBuildingOrderedDownComesDownFirst(GameTestHelper helper) {
        prepareGround(helper);
        var level = helper.getLevel();
        var village = settled(helper, "Abaixo Mandado");
        var house = ResourceId.parse("citymustgrow:generated/house/v" + HouseGenerator.VERSION + "/7x7/1f1b/oak/21aed04d8a0481bf");
        var blueprints = new TemplateBlueprints(level.getServer());
        var found = blueprints.find(house);
        var corner = helper.absolutePos(new BlockPos(2, 0, 2));
        var lot = new Lot(HOUSE, new Position(corner.getX(), corner.getY() + 1, corner.getZ()), 7, 7);
        village.plan().add(lot);
        var works = level.getDataStorage().computeIfAbsent(WorksSavedData.TYPE);
        works.finished(village.id(), lot, house, 0);
        village.updateHomes(village.population() + 2);
        var book = new HandOrdersSavedData();
        book.put(village.id(), Orders.NONE.withDemolitions(list -> {
            list.add(lot.origin());
            return list;
        }));
        var growth = growth(helper).governedBy(book);

        var attempts = growth.decide(village);

        var site = village.construction();
        var left = book.of(village.id());
        works.forget(village.id(), lot);
        villages(helper).remove(village.id());
        helper.assertTrue(found.isPresent(), "the house's blueprint is known: " + house);
        helper.assertTrue(site.filter(Construction::demolition).filter(work -> work.lot().equals(lot)).isPresent() && attempts.isEmpty(),
                "the house ordered down comes down before anything new: " + site.map(Construction::state) + ", " + attempts);
        helper.assertTrue(left.demolitions().isEmpty(), "the order is done with: " + left);
        helper.succeed();
    }

    /** A road ordered across the grass is trodden into path by the village, a stretch each step, and leaves the orders once laid. */
    static void aRoadOrderedIsTroddenIntoTheGround(GameTestHelper helper) {
        prepareGround(helper);
        var level = helper.getLevel();
        var mod = CityMustGrow.running().orElseThrow();
        var dimension = mod.runtime().orElseThrow().dimension(level.dimension()).orElseThrow();
        var village = found(helper, "Estrada Mandada");
        var from = helper.absolutePos(new BlockPos(3, 0, 6));
        var to = helper.absolutePos(new BlockPos(20, 0, 6));
        var road = Road.between(new Position(from.getX(), from.getY(), from.getZ()), new Position(to.getX(), to.getY(), to.getZ()));
        var book = dimension.growth().governed();
        book.put(village.id(), Orders.NONE.withRoads(list -> {
            list.add(road);
            return list;
        }));

        mod.hands().layRoads(dimension);
        int afterOne = book.of(village.id()).roads().stream().mapToInt(Road::laid).sum();
        for (int i = 0; i < 20; i++) {
            mod.hands().layRoads(dimension);
        }
        var left = book.of(village.id());
        long paths = road.columns().stream()
                .filter(column -> level.getBlockState(new BlockPos(column.x(), column.y(), column.z())).is(Blocks.DIRT_PATH))
                .count();
        book.put(village.id(), Orders.NONE);
        villages(helper).remove(village.id());

        helper.assertTrue(afterOne > 0 && afterOne < road.columns().size(), "the village lays a stretch a step: " + afterOne);
        helper.assertTrue(left.roads().isEmpty(), "a road laid whole leaves the orders: " + left);
        helper.assertTrue(paths == road.columns().size(), "every column of the road is path now: " + paths + " of " + road.columns().size());
        helper.succeed();
    }

    /** The Hand is crafted from a compass and a map in a frame of gold. */
    static void theCartographersHandIsCraftedFromACompassAMapAndGold(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var recipe = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, CartographersHandItem.ID));
        helper.assertTrue(recipe.isPresent(), "the Hand has a recipe");
        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, java.util.List.of(
                gold(), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COMPASS), gold(),
                gold(), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.MAP), gold(),
                gold(), gold(), gold()));
        var crafted = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, helper.getLevel());
        var result = crafted.map(found -> found.value().assemble(input, helper.getLevel().registryAccess()))
                .orElse(net.minecraft.world.item.ItemStack.EMPTY);
        helper.assertTrue(CartographersHandItem.is(result), "gold round a compass over a map makes the Hand: " + result);
        helper.succeed();
    }

    private static net.minecraft.world.item.ItemStack gold() {
        return new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT);
    }

    // Fixtures, as the growth tests make them.

    private static void prepareGround(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(23, ROOF, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 1, 0), new BlockPos(23, 3, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(23, 0, 23))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
    }

    private static Village found(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8))),
                VillageSite.at(center, Landscape.PLAINS), name, level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        GameTestSupport.garrisoned(helper, village);
        return village;
    }

    /** A town fed and with a farm (elsewhere), short of beds, rich in materials: it would build its storehouse. */
    private static Village settled(GameTestHelper helper, String name) {
        var village = found(helper, name);
        village.raiseLevel(VillageLevel.TOWN);
        village.growPopulation(4);
        village.stockpile().deposit(ResourceId.parse("oak_log"), 400);
        village.stockpile().deposit(ResourceId.parse("cobblestone"), 400);
        village.stockpile().deposit(ResourceId.parse("coal"), 20);
        village.stockpile().deposit(ResourceId.parse("bread"), 40);
        village.plan().add(new Lot(FARM, ELSEWHERE, 1, 1));
        return village;
    }

    private static LevelGrowth growth(GameTestHelper helper) {
        var level = helper.getLevel();
        var content = shippedContent(helper);
        return new LevelGrowth(level, villages(helper), new TemplateBlueprints(level.getServer()), () -> content, new LotPlanner(SETTINGS));
    }

    private static WorldContent shippedContent(GameTestHelper helper) {
        return ContentLoader.load(helper.getLevel().getServer().getResourceManager(), 2, problem -> {
            throw helper.assertionException(Component.literal("shipped content problem: " + problem));
        });
    }
}
