package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.content.ContentCodecs;
import com.devscafe.citymustgrow.common.content.ContentLoader;
import com.devscafe.citymustgrow.common.craft.LevelCrafting;
import com.devscafe.citymustgrow.common.profession.OwnProfession;
import com.devscafe.citymustgrow.common.profession.OwnTrades;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.craft.Chain;
import com.devscafe.citymustgrow.core.craft.CraftingContext;
import com.devscafe.citymustgrow.core.craft.Crafts;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * The mod's own trades (decision oficios-proprios) as the game sees them: registered professions
 * whose job sites the people take as they take vanilla's, with their own offers at every level and
 * their own clothes, and workshops whose craftsmen make the village's goods.
 */
final class OwnProfessionGameTests {

    private static final BlockPos CENTER = new BlockPos(4, 1, 2);

    private OwnProfessionGameTests() {
    }

    /** One of the people with no trade finds a baker's oven, takes the baker's trade and its first offers, and dresses for it. */
    static void aTownsfolkTakesTheBakersTradeAtItsOven(GameTestHelper helper) {
        var bed = new BlockPos(2, 1, 2);
        var oven = new BlockPos(6, 1, 2);
        helper.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        helper.setBlock(oven, OwnProfession.BAKER.block());
        var person = GameTestSupport.townsfolk(helper, new BlockPos(4, 1, 4));
        helper.succeedWhen(() -> {
            helper.assertTrue(person.jobSite().filter(helper.absolutePos(oven)::equals).isPresent()
                            && person.getVillagerData().profession().is(OwnProfession.BAKER.professionKey()),
                    "it took the oven and the baker's trade: " + person.jobSite() + ", " + person.getVillagerData());
            var offers = person.getOffers();
            helper.assertTrue(!offers.isEmpty() && offers.stream().allMatch(offer -> offer.getResult().is(Items.EMERALD)
                    || offer.getResult().is(Items.BREAD)), "with a novice baker's own offers: " + offers.stream()
                    .map(offer -> offer.getResult().toString()).toList());
            helper.assertTrue(person.outfit().equals("baker"), "dressed as a baker: " + person.outfit());
            person.discard();
            // Points of interest would stay for the tests of later batches.
            helper.setBlock(bed, Blocks.AIR);
            helper.setBlock(oven, Blocks.AIR);
        });
    }

    /** Every own trade, at every level, has two offers of its own (from its data file) and wears its own outfit. */
    static void everyOwnTradeSellsItsOwnOffersAtEveryLevel(GameTestHelper helper) {
        var level = helper.getLevel();
        var problems = new ArrayList<String>();
        for (var own : OwnProfession.values()) {
            helper.assertTrue(OwnTrades.has(own.id()), "the data packs give " + own.id() + " offers");
            for (int tradeLevel = OwnTrades.FIRST_LEVEL; tradeLevel <= OwnTrades.LAST_LEVEL; tradeLevel++) {
                var person = GameTestSupport.unplacedTownsfolk(level);
                GameTestSupport.trade(person, own.professionKey(), tradeLevel);
                var offers = person.getOffers();
                var shipped = OwnTrades.of(own.id(), tradeLevel).orElseThrow();
                var results = shipped.stream().map(offer -> offer.gives().id()).toList();
                if (offers.size() != 2 || !offers.stream().allMatch(offer -> results.contains(
                        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(offer.getResult().getItem())))) {
                    problems.add(own.path() + " at " + tradeLevel + ": " + offers.stream().map(offer -> offer.getResult().toString()).toList());
                }
                if (!person.outfit().equals(own.outfit())) {
                    problems.add(own.path() + " wears " + person.outfit());
                }
                person.discard();
            }
        }
        helper.assertTrue(problems.isEmpty(), "every trade's own offers and clothes: " + problems);
        helper.succeed();
    }

    /** The inn's baker at work there bakes the village's wheat into bread, by the shipped chain; one of no inn bakes nothing. */
    static void anInnsBakerAtWorkBakesTheVillagesBread(GameTestHelper helper) {
        var level = helper.getLevel();
        var specs = ContentLoader.scan(level.getServer().getResourceManager(), ContentLoader.CHAINS, ContentCodecs.CHAIN, problem -> { });
        var spec = specs.get(Identifier.parse("citymustgrow:inn_bread"));
        helper.assertTrue(spec != null, "the inn's bread is shipped");
        var bread = new Chain(ResourceId.parse("citymustgrow:inn_bread"), spec.job(), spec.minLevel(), new TreeMap<>(spec.inputs()),
                new TreeMap<>(spec.outputs()), spec.maturityDays(), spec.batchesPerWorker(), spec.workshop());
        var baker = OwnProfession.BAKER.id();
        helper.assertTrue(bread.job().equals(baker) && bread.workshop().filter(ResourceId.parse("citymustgrow:inn")::equals).isPresent(),
                "the inn's baker makes it: " + bread);

        var village = Village.found(new VillageId(UUID.nameUUIDFromBytes("inn-at-work".getBytes())),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(CENTER)), Landscape.PLAINS), "Forno", 1L, 0L);
        var recipe = com.devscafe.citymustgrow.core.structure.Structures.design(new com.devscafe.citymustgrow.core.structure.Brief(
                        "inn", 1, 1, 10, 10, 13, 13, com.devscafe.citymustgrow.core.structure.Palettes.DEFAULT, Long.MAX_VALUE, 3L))
                .orElseThrow(() -> helper.assertionException(net.minecraft.network.chat.Component.literal("no inn was designed")));
        var origin = helper.absolutePos(new BlockPos(1, 0, 1));
        var lot = new com.devscafe.citymustgrow.core.village.Lot(ResourceId.parse("citymustgrow:inn"),
                new com.devscafe.citymustgrow.core.village.Position(origin.getX(), origin.getY(), origin.getZ()),
                recipe.width(), recipe.depth());
        village.plan().add(lot);
        var works = level.getDataStorage().computeIfAbsent(com.devscafe.citymustgrow.common.building.WorksSavedData.TYPE);
        works.finished(village.id(), lot, recipe.id(), 0);
        var station = com.devscafe.citymustgrow.core.app.GeneratedPlaces.of(lot, recipe.id(), 0,
                com.devscafe.citymustgrow.core.structure.Anchor.Kind.WORKSTATION).getFirst().at();
        var stationPos = new BlockPos(station.x(), station.y(), station.z());

        var context = new CraftingContext();
        var crafting = new LevelCrafting(level, () -> new Crafts(List.of(bread)), context, (v, good) -> 0L);
        var profession = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION)
                .getOrThrow(OwnProfession.BAKER.professionKey());

        // A baker of another oven, standing by the inn's: no baker of the inn.
        var stranger = GameTestSupport.unplacedTownsfolk(level);
        stranger.setVillagerData(stranger.getVillagerData().withProfession(profession));
        stranger.snapTo(stationPos.getX() + 0.5, stationPos.getY(), stationPos.getZ() + 0.5);
        level.addFreshEntity(stranger);
        stranger.holdWorkstation(stationPos.offset(40, 0, 40));
        crafting.observe(village);
        helper.assertTrue(context.craftsmen(village.id(), baker) == 0, "a baker of no inn is not its baker");

        var inns = GameTestSupport.unplacedTownsfolk(level);
        inns.setVillagerData(inns.getVillagerData().withProfession(profession));
        inns.snapTo(stationPos.getX() + 0.5, stationPos.getY(), stationPos.getZ() + 0.5);
        level.addFreshEntity(inns);
        inns.holdWorkstation(stationPos);
        crafting.observe(village);
        helper.assertTrue(context.craftsmen(village.id(), baker) == 1, "the inn's baker worked there today: "
                + context.craftsmen(village.id(), baker));

        var wheat = ResourceId.parse("wheat");
        var loaf = ResourceId.parse("bread");
        village.stockpile().deposit(wheat, 6);
        var crafts = new com.devscafe.citymustgrow.core.sim.Crafting(new Crafts(List.of(bread)), context);
        // The wheat sits in stock its days first (the players' window to buy it), then is baked.
        for (long day = 0; day <= bread.maturityDays(); day++) {
            crafts.simulateDay(village, new com.devscafe.citymustgrow.core.sim.DayContext(day,
                    com.devscafe.citymustgrow.core.kernel.SimRandom.seeded(1)));
        }
        helper.assertTrue(village.stockpile().amount(loaf) == 2 && village.stockpile().amount(wheat) == 0,
                "six wheat, two loaves: " + village.stockpile().amount(loaf) + " bread, " + village.stockpile().amount(wheat) + " wheat");
        inns.discard();
        stranger.discard();
        works.forget(village.id(), lot);
        helper.succeed();
    }
}
