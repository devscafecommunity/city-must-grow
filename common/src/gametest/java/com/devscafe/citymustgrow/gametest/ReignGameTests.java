package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.common.governance.Governance;
import com.devscafe.citymustgrow.common.governance.RightToRuleItem;
import com.devscafe.citymustgrow.common.governance.RoyalFounding;
import com.devscafe.citymustgrow.common.server.DimensionRuntime;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.governance.Decree;
import com.devscafe.citymustgrow.core.governance.GovernanceSettings;
import com.devscafe.citymustgrow.core.governance.Reign;
import com.devscafe.citymustgrow.core.governance.Reigning;
import com.devscafe.citymustgrow.core.governance.Tax;
import com.devscafe.citymustgrow.core.kernel.GameTime;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import com.devscafe.citymustgrow.protocol.GovernAct;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * The Right to Rule and the royal villages in the world (decision direito-de-reinar): the charter is
 * very dear and refused near a village; used on free land it founds a village with its hall, its ten
 * settlers and its stock, the player its king (the {@code Governors} port says so); the king's acts
 * reach the village; a famine lays the starved down and a revolt throws the king out.
 */
final class ReignGameTests {

    /** The height of {@code citymustgrow:defense_area}: its barrier ceiling. */
    private static final int ROOF = 8;
    private static final int SIZE = 47;

    private ReignGameTests() {
    }

    private static DimensionRuntime dimension(GameTestHelper helper) {
        return CityMustGrow.running().flatMap(CityMustGrow::runtime).flatMap(runtime -> runtime.dimension(helper.getLevel().dimension()))
                .orElseThrow();
    }

    private static Governance governance() {
        return CityMustGrow.running().orElseThrow().governance();
    }

    /** The charter is crafted from four emerald blocks, two diamond blocks, a gold block, a book and quill and a bell. */
    static void theRightToRuleIsCraftedDear(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var recipe = server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE, RightToRuleItem.ID));
        helper.assertTrue(recipe.isPresent(), "the Right to Rule has a recipe");
        var input = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.EMERALD_BLOCK), new ItemStack(Items.GOLD_BLOCK), new ItemStack(Items.EMERALD_BLOCK),
                new ItemStack(Items.DIAMOND_BLOCK), new ItemStack(Items.WRITABLE_BOOK), new ItemStack(Items.DIAMOND_BLOCK),
                new ItemStack(Items.EMERALD_BLOCK), new ItemStack(Items.BELL), new ItemStack(Items.EMERALD_BLOCK)));
        var crafted = server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, input, helper.getLevel());
        helper.assertTrue(crafted.isPresent() && crafted.get().value().assemble(input, helper.getLevel().registryAccess())
                .is(RightToRuleItem.get()), "emerald and diamond blocks, gold, a book and a bell make the charter");
        var cheaper = net.minecraft.world.item.crafting.CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.EMERALD), new ItemStack(Items.GOLD_INGOT), new ItemStack(Items.EMERALD),
                new ItemStack(Items.DIAMOND), new ItemStack(Items.WRITABLE_BOOK), new ItemStack(Items.DIAMOND),
                new ItemStack(Items.EMERALD), new ItemStack(Items.BELL), new ItemStack(Items.EMERALD)));
        helper.assertTrue(server.getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, cheaper,
                helper.getLevel()).isEmpty(), "single emeralds and diamonds do not make it: it takes their blocks");
        helper.succeed();
    }

    /** Near a village the charter is refused, and kept. */
    static void theRightToRuleIsRefusedNearAVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 1, 4));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Vizinha Teste", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var player = GameTestSupport.connectPlayer(helper, "charter-near");
        try {
            player.snapTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5, -90, 0);
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RightToRuleItem.get()));
            var used = player.getMainHandItem().use(level, player, InteractionHand.MAIN_HAND);
            helper.assertTrue(!used.consumesAction(), "the charter is refused near a village: " + used);
            helper.assertTrue(player.getMainHandItem().is(RightToRuleItem.get()), "and kept");
            helper.assertTrue(Governance.data(level).of(player.getUUID()).isEmpty(), "nobody is crowned");
        } finally {
            level.getServer().getPlayerList().remove(player);
            villages(helper).remove(village.id());
        }
        helper.succeed();
    }

    /**
     * On free land the Right to Rule founds a village ahead of the player: its level-1 hall with its
     * bell, its town hall from the start, at least ten settlers (counted and in the world), the
     * founding stock, a chronicle line; the player its king, as the governance port says.
     */
    static void theRightToRuleFoundsAVillageWithItsHallTenSettlersAndAKing(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos.betweenClosed(new BlockPos(0, ROOF, 0), new BlockPos(SIZE, ROOF, SIZE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.AIR));
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(SIZE, 0, SIZE))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var dimension = dimension(helper);
        var data = Governance.data(level);
        var player = GameTestSupport.connectPlayer(helper, "charter-king");
        Village founded = null;
        try {
            var stand = helper.absolutePos(new BlockPos(8, 1, 24));
            player.snapTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, -90, 0);
            var free = new GovernanceSettings(true, 5, 0, 1, 60, 3, 350, 2, 20, 3, 3, 200);
            var result = RoyalFounding.found(player, dimension, data, free, CityMustGrow.running().orElseThrow().content());
            helper.assertTrue(result.outcome() == RoyalFounding.Outcome.FOUNDED, "the realm should be founded: " + result.outcome());
            founded = result.village().orElseThrow();
            var village = founded;
            helper.assertTrue(villages(helper).find(village.id()).isPresent(), "the village is one of the world's");
            helper.assertTrue(village.population() >= 10, "ten settlers at least, not " + village.population());
            var center = village.site().center();
            helper.assertTrue(level.getBlockState(new BlockPos(center.x(), center.y(), center.z())).is(Blocks.BELL),
                    "its bell rings at its center");
            helper.assertTrue(center.x() > stand.getX() + 4, "the village stands ahead of the king, not on him: " + center);
            helper.assertTrue(TownHall.built(village).isPresent(), "its hall is its town hall from the start");
            var hall = TownHall.built(village).orElseThrow();
            var area = new AABB(hall.origin().x() - 2, hall.origin().y() - 2, hall.origin().z() - 2,
                    hall.origin().x() + hall.width() + 2, hall.origin().y() + 12, hall.origin().z() + hall.depth() + 2);
            var people = level.getEntitiesOfClass(Actor.class, area, Actor::townsfolk);
            helper.assertTrue(people.size() >= 10, "ten settlers in the world, by the hall's beds, not " + people.size());
            helper.assertTrue(village.stockpile().amount(com.devscafe.citymustgrow.api.ResourceId.parse("bread")) > 0,
                    "it has its founding stock: " + village.stockpile().snapshot());
            helper.assertTrue(village.life().chronicle().entries().stream().anyMatch(entry -> entry.key().equals(Reigning.FOUNDED)),
                    "its chronicle tells how it was founded");
            var governors = Governance.governors(level);
            helper.assertTrue(governors.governs(player.getUUID(), village.id()), "the player governs it, as the port says");
            helper.assertTrue(governors.ruler(village.id()).kind() == com.devscafe.citymustgrow.core.governance.Ruler.Kind.KING,
                    "as its king");
            helper.assertTrue(governance().governed(player).map(seat -> seat.village().id()).filter(village.id()::equals).isPresent(),
                    "and governs it from where he stands");
            var again = RoyalFounding.found(player, dimension, data, free, CityMustGrow.running().orElseThrow().content());
            helper.assertTrue(again.outcome() == RoyalFounding.Outcome.ALREADY_KING, "a second realm is refused: " + again.outcome());
        } finally {
            level.getServer().getPlayerList().remove(player);
            if (founded != null) {
                data.end(founded.id());
                villages(helper).remove(founded.id());
                // The hall's bell and beds would be found as a village by the next batch's scans: all of it goes.
                TownHall.built(founded).ifPresent(hall -> {
                    var box = new AABB(hall.origin().x() - 4, hall.origin().y() - 1, hall.origin().z() - 4,
                            hall.origin().x() + hall.width() + 4, hall.origin().y() + 20, hall.origin().z() + hall.depth() + 4);
                    level.getEntitiesOfClass(Actor.class, box).forEach(Entity::discard);
                    BlockPos.betweenClosed(hall.origin().x() - 1, hall.origin().y() + 1, hall.origin().z() - 1,
                            hall.origin().x() + hall.width(), hall.origin().y() + 20, hall.origin().z() + hall.depth())
                            .forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS));
                });
            }
        }
        helper.succeed();
    }

    /** A royal village of ten crowned long ago, its king standing at its center. */
    private record Court(Village village, ServerPlayer king, Reign reign) {
    }

    private static Court court(GameTestHelper helper, String name) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 1, 4));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(SettlementScanner.position(center), Landscape.PLAINS),
                "Corte " + name, level.getSeed(), level.getGameTime());
        village.growPopulation(10);
        villages(helper).save(village);
        var king = GameTestSupport.connectPlayer(helper, name);
        king.snapTo(center.getX() + 0.5, center.getY(), center.getZ() + 0.5, 0, 0);
        var reign = Reign.crowned(village.id(), king.getUUID(), name, village.day() - 100, GovernanceSettings.DEFAULT);
        Governance.data(level).put(reign);
        return new Court(village, king, reign);
    }

    private static void leave(GameTestHelper helper, Court court) {
        helper.getLevel().getServer().getPlayerList().remove(court.king());
        Governance.data(helper.getLevel()).end(court.village().id());
        villages(helper).remove(court.village().id());
    }

    /** The king's acts reach his village: the tax, his purse collected, a feast decreed; a stranger is not heard. */
    static void aKingsActsReachHisVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var court = court(helper, "acting-king");
        var stranger = GameTestSupport.connectPlayer(helper, "stranger");
        try {
            var village = court.village();
            var mod = CityMustGrow.running().orElseThrow();
            var opened = governance().onAct(court.king(), GovernAct.open());
            helper.assertTrue(opened.isPresent() && opened.get().village().equals(village.name()) && opened.get().population() == 10,
                    "the king opens his village's governance: " + opened);
            mod.onGovernAct(court.king(), new GovernAct(GovernAct.Action.TAX, "high"));
            helper.assertTrue(Governance.data(level).reign(village.id()).orElseThrow().tax() == Tax.HIGH, "the tax is set");
            Governance.data(level).put(Governance.data(level).reign(village.id()).orElseThrow().withContentment(50));
            var withPurse = Governance.data(level).reign(village.id()).orElseThrow();
            Governance.data(level).put(new Reign(withPurse.village(), withPurse.king(), withPurse.kingName(), withPurse.crownedDay(),
                    withPurse.contentment(), withPurse.stage(), withPurse.tax(), withPurse.decree(), withPurse.decreeUntil(), 70,
                    withPurse.lastDay(), 0, Reign.NEVER, 0, Reign.FREE));
            mod.onGovernAct(court.king(), GovernAct.of(GovernAct.Action.COLLECT));
            helper.assertTrue(court.king().getInventory().countItem(Items.EMERALD) == 70, "the purse's 70 emeralds are the king's now");
            helper.assertTrue(Governance.data(level).reign(village.id()).orElseThrow().purse() == 0, "and the purse is empty");
            village.stockpile().deposit(com.devscafe.citymustgrow.api.ResourceId.parse("bread"), 200);
            villages(helper).save(village);
            mod.onGovernAct(court.king(), new GovernAct(GovernAct.Action.DECREE, "feast"));
            helper.assertTrue(Governance.data(level).reign(village.id()).orElseThrow().decreeOn(village.day() + 1).filter(Decree.FEAST::equals)
                    .isPresent(), "a feast is decreed");
            helper.assertTrue(village.stockpile().amount(com.devscafe.citymustgrow.api.ResourceId.parse("bread")) < 200,
                    "and eaten from the stock");
            stranger.snapTo(court.king().getX(), court.king().getY(), court.king().getZ(), 0, 0);
            helper.assertTrue(governance().onAct(stranger, new GovernAct(GovernAct.Action.TAX, "none")).isEmpty(),
                    "a stranger governs nothing");
            helper.assertTrue(Governance.data(level).reign(village.id()).orElseThrow().tax() == Tax.HIGH, "the tax stays as the king set it");
        } finally {
            level.getServer().getPlayerList().remove(stranger);
            leave(helper, court);
        }
        helper.succeed();
    }

    /** A long famine starves one of the village: their body lies down in the world. */
    static void aFamineLaysTheStarvedDown(GameTestHelper helper) {
        var level = helper.getLevel();
        var court = court(helper, "hungry-king");
        Actor body = null;
        try {
            var village = court.village();
            var victim = village.census().livingPeople().stream().filter(person -> !person.inDefense())
                    .min(Comparator.comparing(Inhabitant::id)).orElseThrow();
            body = new Actor(ActorType.get(), level);
            var at = helper.absolutePos(new BlockPos(6, 1, 6));
            body.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            level.addFreshEntity(body);
            village.census().bind(victim.id(), body.getUUID());
            for (int i = 0; i < GovernanceSettings.DEFAULT.famineAfterDays(); i++) {
                village.life().hungryDay();
            }
            var reign = court.reign().withContentment(50);
            long day = village.day() + 1;
            village.markSimulatedUntil(day * GameTime.TICKS_PER_DAY);
            var after = governance().take(dimension(helper), village, reign, day);
            helper.assertTrue(after.isPresent(), "a famine does not throw the king out");
            helper.assertTrue(!body.isAlive(), "the starved one's body lies down in the world");
            helper.assertTrue(village.census().find(victim.id()).filter(Inhabitant::living).isEmpty(), "and the census counts them dead");
        } finally {
            if (body != null) {
                body.discard();
            }
            leave(helper, court);
        }
        helper.succeed();
    }

    /** Days in revolt throw the king out: the village is no longer his, and the port says so. */
    static void aRevoltThrowsTheKingOut(GameTestHelper helper) {
        var level = helper.getLevel();
        var court = court(helper, "fallen-king");
        try {
            var village = court.village();
            var data = Governance.data(level);
            var reign = court.reign().withContentment(0).withTax(Tax.HIGH);
            reign = new Reign(reign.village(), reign.king(), reign.kingName(), reign.crownedDay(), 0, reign.stage(), Tax.HIGH,
                    reign.decree(), reign.decreeUntil(), 0, village.day(), GovernanceSettings.DEFAULT.revoltDays() - 1, Reign.NEVER, 0,
                    Reign.FREE);
            data.put(reign);
            village.markSimulatedUntil((village.day() + 1) * GameTime.TICKS_PER_DAY);
            governance().live(dimension(helper), village, reign, data);
            helper.assertTrue(data.reign(village.id()).isEmpty(), "the reign is over");
            helper.assertTrue(!Governance.governors(level).governs(court.king().getUUID(), village.id()), "the king governs it no more");
            helper.assertTrue(village.life().chronicle().entries().stream().anyMatch(entry -> entry.key().equals("realm_revolt")),
                    "its chronicle tells the revolt");
        } finally {
            leave(helper, court);
        }
        helper.succeed();
    }
}
