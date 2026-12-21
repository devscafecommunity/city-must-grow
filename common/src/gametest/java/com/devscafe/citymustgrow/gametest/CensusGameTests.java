package com.devscafe.citymustgrow.gametest;

import static com.devscafe.citymustgrow.gametest.GameTestSupport.villages;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.actor.Persona;
import com.devscafe.citymustgrow.common.census.LevelCensus;
import com.devscafe.citymustgrow.common.census.Offices;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Inhabitant;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.EnumMap;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;

/**
 * The village's population is its people by name, and they are the villagers one meets: villagers
 * of the land are taken in and named, a child born in the simulation gets a baby villager by a bed,
 * and a villager gone for good is a death in the census.
 */
final class CensusGameTests {

    /** Only the villagers of this plot are the village's. */
    private static final int PLOT_RADIUS = 7;

    private CensusGameTests() {
    }

    static void theCensusNamesItsVillagersGivesTheBornABodyAndCountsTheDead(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        // Three beds: the two villagers and a child to come. A child gets a villager only by a bed no one takes.
        for (int z = 3; z <= 7; z += 2) {
            helper.setBlock(new BlockPos(12, 1, z), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        }
        // The beds are points of interest from the next server task on.
        helper.startSequence().thenIdle(2).thenExecute(() -> countAndName(helper)).thenSucceed();
    }

    private static void countAndName(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Censo", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var first = villager(helper, new BlockPos(5, 1, 4));
        var second = villager(helper, new BlockPos(6, 1, 4));
        var census = new LevelCensus(level, villages(helper), PLOT_RADIUS);

        census.reconcile(village);
        helper.assertTrue(village.population() == 2, "the two villagers of the land are its people, got "
                + village.population());
        for (var villager : new Actor[] {first, second}) {
            var person = village.census().byBody(villager.getUUID());
            helper.assertTrue(person.isPresent(), "every villager of the land is in the census");
            helper.assertTrue(villager.getCustomName() != null
                    && villager.getCustomName().getString().equals(person.get().fullName()),
                    "a villager wears its inhabitant's name, got " + villager.getCustomName());
            // Playtest 2026-12-19: a woman's name on a man's face. The face agrees with the name.
            var drawn = person.get().feminine() ? com.devscafe.citymustgrow.protocol.ActorView.Sex.WOMAN
                    : com.devscafe.citymustgrow.protocol.ActorView.Sex.MAN;
            helper.assertTrue(villager.sex() == drawn, person.get().given() + " should be drawn as " + drawn + ", not "
                    + villager.sex());
        }

        var couple = village.census().livingPeople();
        village.census().marry(couple.get(0).id(), couple.get(1).id());
        village.bear(1);
        for (int step = 0; step <= 2; step++) {
            census.reconcile(village);
        }
        var babies = level.getEntitiesOfClass(Actor.class, new AABB(helper.absolutePos(new BlockPos(8, 1, 5))).inflate(PLOT_RADIUS),
                Actor::child);
        helper.assertTrue(babies.size() == 1, "the child born in the simulation is a baby villager now, got " + babies.size());
        var child = village.census().byBody(babies.getFirst().getUUID()).orElseThrow();
        helper.assertTrue(child.parents().size() == 2 && babies.getFirst().getCustomName() != null,
                "the baby is named and has two parents: " + child);
        helper.assertTrue(village.population() == 3, "three people, got " + village.population());

        second.discard();
        for (int step = 0; step < 3; step++) {
            census.reconcile(village);
        }
        helper.assertTrue(village.population() == 2, "a villager gone for good is dead, got " + village.population());
        var dead = village.census().people().stream().filter(person -> person.state() == Inhabitant.State.DEAD).toList();
        helper.assertTrue(dead.size() == 1, "the dead is remembered (the child's parent), got " + dead);

        babies.getFirst().discard();
        first.discard();
        villages(helper).remove(village.id());
        // The beds would stay points of interest of the land the tests of later batches stand on.
        for (int z = 3; z <= 7; z += 2) {
            helper.setBlock(new BlockPos(12, 1, z), Blocks.AIR);
        }
    }

    /**
     * Decision §3–4: a villager who takes up an office with tools is an actor of it and still one of
     * the people (counted, same name, no longer a villager); discharged, it is a villager again with
     * its name and former trade, and its death as a guard would be a death in the census.
     */
    static void aVillagerEnlistedAsGuardStillCountsAndComesBackAVillager(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Alistamento", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var farmer = villager(helper, new BlockPos(5, 1, 4));
        farmer.setVillagerData(farmer.getVillagerData().withProfession(
                level.registryAccess(), VillagerProfession.FARMER));
        var other = villager(helper, new BlockPos(6, 1, 4));
        var census = new LevelCensus(level, villages(helper), PLOT_RADIUS);
        census.reconcile(village);
        helper.assertTrue(village.population() == 2, "two people, got " + village.population());

        var recruits = Offices.recruits(level, village);
        helper.assertTrue(recruits.size() == 2 && recruits.getFirst().body() == other,
                "both may enlist, the one with no trade first: " + recruits);
        var farmerPerson = village.census().byBody(farmer.getUUID()).orElseThrow();
        var persona = new Persona(ResourceId.parse("citymustgrow:guard"), "x", 0,
                new EnumMap<EquipmentSlot, net.minecraft.world.item.Item>(EquipmentSlot.class), 1f, 30, 2, true,
                Optional.empty());
        var guard = Offices.enlist(level, village, recruits.get(1), persona);
        census.reconcile(village);

        helper.assertTrue(guard == farmer && !farmer.townsfolk() && farmer.isAlive(),
                "the same body took up the office: it is the guard now");
        helper.assertTrue(village.population() == 2, "the guard still counts, got " + village.population());
        var serving = village.census().byBody(guard.getUUID()).orElseThrow();
        helper.assertTrue(serving.id().equals(farmerPerson.id()) && serving.serving()
                        && serving.trade().map(ResourceId::path).equals(Optional.of("farmer")),
                "the guard is the same inhabitant, serving, and remembers its trade: " + serving);
        helper.assertTrue(guard.getCustomName() != null && guard.getCustomName().getString().contains(farmerPerson.fullName()),
                "the guard wears its name, got " + guard.getCustomName());
        helper.assertTrue(Offices.recruits(level, village).size() == 1, "one serving is no recruit");

        var back = Offices.discharge(level, village, guard).orElseThrow();
        census.reconcile(village);
        helper.assertTrue(back == guard && back.townsfolk(), "the same body is one of the people again");
        var person = village.census().byBody(back.getUUID()).orElseThrow();
        helper.assertTrue(person.id().equals(farmerPerson.id()) && !person.serving(), "a villager again: " + person);
        helper.assertTrue(back.getVillagerData().profession().is(VillagerProfession.FARMER),
                "it goes back to its trade");
        helper.assertTrue(back.getCustomName() != null && back.getCustomName().getString().equals(farmerPerson.fullName()),
                "with its name");
        helper.assertTrue(village.population() == 2, "two people still, got " + village.population());

        back.discard();
        other.discard();
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * What a villager was is kept by the actor it becomes and given back when it leaves the office:
     * its trade, its level and the very offers it had. And a villager a player has traded with is
     * never asked to take up an office.
     */
    static void aVillagerComesBackFromItsOfficeWithItsTradesAndOneAPlayerTradedWithIsNeverAsked(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Oficio", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var librarian = villager(helper, new BlockPos(5, 1, 4));
        librarian.setVillagerData(librarian.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN)
                .withLevel(2));
        // A second librarian, one a player trades with: the village keeps its librarian, so the first may be asked.
        var keeper = villager(helper, new BlockPos(4, 1, 4));
        keeper.setVillagerData(keeper.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN));
        keeper.overrideXp(5);
        var offers = librarian.getOffers().copy();
        helper.assertTrue(!offers.isEmpty(), "a librarian has trades to keep");
        var traded = villager(helper, new BlockPos(6, 1, 4));
        traded.setVillagerData(traded.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.FARMER));
        traded.overrideXp(5);
        var census = new LevelCensus(level, villages(helper), PLOT_RADIUS);
        census.reconcile(village);

        helper.assertTrue(Offices.recruits(level, village).isEmpty(),
                "a villager a player traded with (experience, or above a novice) is never asked: " + Offices.recruits(level, village));
        // Nothing learned yet: a novice no one traded with may be asked.
        librarian.setVillagerData(librarian.getVillagerData().withLevel(1));
        var recruits = Offices.recruits(level, village);
        helper.assertTrue(recruits.size() == 1 && recruits.getFirst().body() == librarian, "only the novice: " + recruits);
        var persona = new Persona(ResourceId.parse("citymustgrow:guard"), "x", 0,
                new EnumMap<EquipmentSlot, net.minecraft.world.item.Item>(EquipmentSlot.class), 1f, 30, 2, true,
                Optional.empty());
        var guard = Offices.enlist(level, village, recruits.getFirst(), persona);
        var life = guard.formerLife().orElseThrow();
        // Saved with the actor: the life survives being written and read.
        var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var read = com.devscafe.citymustgrow.common.actor.VillagerLife.CODEC.encodeStart(ops, life)
                .flatMap(tag -> com.devscafe.citymustgrow.common.actor.VillagerLife.CODEC.parse(ops, tag)).result();
        helper.assertTrue(read.isPresent() && read.get().offers().size() == offers.size()
                        && read.get().data().profession().is(VillagerProfession.LIBRARIAN),
                "the life is saved and read whole: " + read);

        var back = Offices.discharge(level, village, guard).orElseThrow();
        helper.assertTrue(back.getVillagerData().profession().is(VillagerProfession.LIBRARIAN),
                "it goes back to its trade, got " + back.getVillagerData());
        var kept = back.getOffers();
        helper.assertTrue(kept.size() == offers.size(), "with the offers it had: " + kept.size() + " of " + offers.size());
        for (int i = 0; i < offers.size(); i++) {
            helper.assertTrue(net.minecraft.world.item.ItemStack.isSameItemSameComponents(kept.get(i).getResult(), offers.get(i).getResult()),
                    "offer " + i + " is the one it had: " + kept.get(i).getResult() + " for " + offers.get(i).getResult());
        }

        back.discard();
        traded.discard();
        keeper.discard();
        villages(helper).remove(village.id());
        helper.succeed();
    }

    /**
     * Marriages between villages (decision vida-social-e-gente-propria §8.7): a lonely villager of one
     * village marries one of a house of standing of a friendly neighbour and moves there, the same
     * person: the body at home goes, and the new village gives them one by a bed.
     */
    static void twoFriendlyVillagesMarryTheirLonelyAndTheOneWhoMovesGetsABodyThere(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        for (int z = 4; z <= 6; z += 2) {
            helper.setBlock(new BlockPos(14, 1, z), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        }
        helper.startSequence().thenIdle(2).thenExecute(() -> marryAcross(helper)).thenSucceed();
    }

    private static void marryAcross(GameTestHelper helper) {
        var level = helper.getLevel();
        var home = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(3, 1, 5))), Landscape.PLAINS),
                "Casa Velha", level.getSeed(), level.getGameTime());
        var away = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(12, 1, 5))), Landscape.PLAINS),
                "Casa Nova", level.getSeed(), level.getGameTime());
        long day = home.day();
        // The bride's village: a house of standing (her father serves as a guard) and her, in the world.
        var father = away.census().arrive(day);
        away.census().enlist(father.id(), ResourceId.parse("citymustgrow:guard"), Optional.empty());
        var bride = away.census().bornTo(java.util.List.of(father.id()), day - 5);
        var brideBody = villager(helper, new BlockPos(12, 1, 5));
        away.census().bind(bride.id(), brideBody.getUUID());
        // The groom's village: three wed to people from outside, and him, lonely, of no feuding house.
        for (int i = 0; i < 3; i++) {
            home.census().wedOutsider(home.census().arrive(day).id(), new com.devscafe.citymustgrow.core.village.InhabitantId(UUID.randomUUID()));
        }
        var groom = home.census().arrive(day);
        while (com.devscafe.citymustgrow.core.village.Matchmaking.feud(groom.family(), bride.family())) {
            home.census().wedOutsider(groom.id(), new com.devscafe.citymustgrow.core.village.InhabitantId(UUID.randomUUID()));
            groom = home.census().arrive(day);
        }
        var groomId = groom.id();
        var groomName = groom.fullName();
        var groomBody = villager(helper, new BlockPos(3, 1, 5));
        home.census().bind(groomId, groomBody.getUUID());
        villages(helper).save(home);
        villages(helper).save(away);
        int homeBefore = home.population();
        var census = new LevelCensus(level, villages(helper), 4);
        census.reconcile(home);
        census.reconcile(away);

        var network = new com.devscafe.citymustgrow.core.network.VillageNetwork();
        var link = com.devscafe.citymustgrow.core.network.Link.between(home.id(), away.id());
        var settings = com.devscafe.citymustgrow.core.network.NetworkSettings.defaults();
        network.adjustAffinity(link, 10, settings.maxAffinity());
        long due = day;
        while (!com.devscafe.citymustgrow.core.network.Intermarriage.due(link, due)) {
            due++;
        }
        var byId = new java.util.TreeMap<VillageId, Village>();
        byId.put(home.id(), home);
        byId.put(away.id(), away);
        var unions = com.devscafe.citymustgrow.core.network.Intermarriage.run(network, byId, settings, due);
        for (int step = 0; step <= 2; step++) {
            census.reconcile(home);
            census.reconcile(away);
        }
        var moved = away.census().find(groomId);
        var newBody = moved.flatMap(Inhabitant::body).map(level::getEntity);
        boolean embodied = newBody.filter(body -> body != null && body.isAlive() && body.getCustomName() != null
                && body.getCustomName().getString().equals(groomName)).isPresent();
        boolean oldBodyGone = groomBody.isRemoved();
        var left = home.census().find(groomId).map(Inhabitant::state);
        int homeAfter = home.population();
        int awayAfter = away.population();

        newBody.ifPresent(net.minecraft.world.entity.Entity::discard);
        groomBody.discard();
        brideBody.discard();
        villages(helper).remove(home.id());
        villages(helper).remove(away.id());
        for (int z = 4; z <= 6; z += 2) {
            helper.setBlock(new BlockPos(14, 1, z), Blocks.AIR);
        }

        helper.assertTrue(unions.size() == 1 && unions.getFirst().mover().equals(groomId) && unions.getFirst().to().equals(away.id()),
                "the lonely groom of the lesser house marries into the house of standing: " + unions);
        helper.assertTrue(left.isEmpty() || left.get() == Inhabitant.State.LEFT, "he is gone from his village: " + left);
        helper.assertTrue(homeAfter == homeBefore - 1 && awayAfter == 3, "one less at home, one more there: " + homeAfter + ", " + awayAfter);
        helper.assertTrue(moved.filter(person -> person.living() && person.spouse().filter(bride.id()::equals).isPresent()
                        && person.fullName().equals(groomName)).isPresent(),
                "the same person lives in her village, wed to her: " + moved);
        helper.assertTrue(oldBodyGone, "his body at home is gone");
        helper.assertTrue(embodied,
                "her village gives him a body by a bed, wearing his name: " + newBody);
        helper.assertTrue(home.census().weddings().stream().anyMatch(wedding -> wedding.of(groomId) && wedding.abroad().equals("Casa Nova"))
                        && away.census().weddingOf(groomId).filter(wedding -> wedding.abroad().equals("Casa Velha")).isPresent(),
                "both registers have the wedding: " + home.census().weddings() + " / " + away.census().weddings());
    }

    /**
     * A couple that runs off (§8.7) leaves: their bodies go while they are away, they still count, and
     * on their day they come back and are given bodies by the beds again.
     */
    static void aCoupleThatRunsOffLeavesTheWorldAndComesBackWithNewBodies(GameTestHelper helper) {
        BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(15, 0, 9))
                .forEach(pos -> helper.setBlock(pos.immutable(), Blocks.GRASS_BLOCK));
        for (int z = 3; z <= 7; z += 2) {
            helper.setBlock(new BlockPos(12, 1, z), Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        }
        helper.startSequence().thenIdle(2).thenExecute(() -> runOffAndBack(helper)).thenSucceed();
    }

    private static void runOffAndBack(GameTestHelper helper) {
        var level = helper.getLevel();
        var village = Village.found(new VillageId(UUID.randomUUID()),
                VillageSite.at(SettlementScanner.position(helper.absolutePos(new BlockPos(8, 1, 5))), Landscape.PLAINS),
                "Fuga", level.getSeed(), level.getGameTime());
        villages(helper).save(village);
        var bodies = new Actor[] {villager(helper, new BlockPos(5, 1, 4)), villager(helper, new BlockPos(6, 1, 4)),
                villager(helper, new BlockPos(7, 1, 4))};
        var census = new LevelCensus(level, villages(helper), PLOT_RADIUS);
        census.reconcile(village);
        var people = java.util.Arrays.stream(bodies).map(body -> village.census().byBody(body.getUUID()).orElseThrow()).toList();
        var wedding = village.census().elope(people.get(0).id(), people.get(1).id(), village.day(), 60);

        census.reconcile(village);
        boolean bodiesGone = bodies[0].isRemoved() && bodies[1].isRemoved() && !bodies[2].isRemoved();
        int whileAway = village.population();
        var awayStates = village.census().awayPeople().size();

        village.markSimulatedUntil(wedding.backOn() * com.devscafe.citymustgrow.core.kernel.GameTime.TICKS_PER_DAY);
        village.bear(0);
        for (int step = 0; step <= 2; step++) {
            census.reconcile(village);
        }
        var back = people.subList(0, 2).stream().map(person -> village.census().find(person.id()).orElseThrow()).toList();
        var newBodies = back.stream().map(person -> person.body().map(level::getEntity).orElse(null)).toList();
        boolean embodied = newBodies.stream().allMatch(body -> body != null && body.isAlive());
        boolean chronicled = village.life().chronicle().entries().stream()
                .anyMatch(entry -> entry.key().equals(Village.ELOPED_BACK));

        newBodies.stream().filter(java.util.Objects::nonNull).forEach(net.minecraft.world.entity.Entity::discard);
        java.util.Arrays.stream(bodies).forEach(net.minecraft.world.entity.Entity::discard);
        villages(helper).remove(village.id());
        for (int z = 3; z <= 7; z += 2) {
            helper.setBlock(new BlockPos(12, 1, z), Blocks.AIR);
        }

        helper.assertTrue(bodiesGone, "the two who ran off are gone from the world, the third stays");
        helper.assertTrue(whileAway == 3 && awayStates == 2, "away, they still count: population " + whileAway + ", away " + awayStates);
        helper.assertTrue(back.stream().allMatch(Inhabitant::living), "on their day they are back: " + back);
        helper.assertTrue(embodied && village.population() == 3,
                "back, each has a body again by a bed: " + newBodies + ", population " + village.population());
        helper.assertTrue(chronicled, "the chronicle tells they came back wed");
    }

    private static Actor villager(GameTestHelper helper, BlockPos at) {
        var villager = GameTestSupport.townsfolk(helper, at);
        villager.setNoAi(true);
        return villager;
    }
}
