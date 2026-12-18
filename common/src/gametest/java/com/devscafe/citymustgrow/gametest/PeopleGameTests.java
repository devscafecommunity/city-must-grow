package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.common.actor.Actor;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Our own people (decision vida-social-e-gente-propria §4, phase 3): a vanilla villager entering the
 * world becomes one of them, they hold a bed and take the trade of a workstation as villagers do, and
 * monsters hunt them.
 */
final class PeopleGameTests {

    private PeopleGameTests() {
    }

    /** The villager is replaced the next tick: same UUID, name, trade, level and experience. */
    static void aVillagerEnteringTheWorldBecomesOneOfThePeople(GameTestHelper helper) {
        var level = helper.getLevel();
        var villager = helper.spawn(EntityType.VILLAGER, new BlockPos(2, 1, 2));
        villager.setVillagerData(villager.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.LIBRARIAN)
                .withLevel(2));
        villager.setVillagerXp(12);
        villager.setCustomName(Component.literal("Ana Lima"));
        var id = villager.getUUID();
        helper.startSequence().thenIdle(2).thenExecute(() -> {
            var body = level.getEntity(id);
            helper.assertFalse(villager.isAlive(), "the villager is gone");
            helper.assertTrue(body instanceof Actor person && person.townsfolk(), "one of the people stands in its place: " + body);
            var person = (Actor) body;
            helper.assertTrue(person.getVillagerData().profession().is(VillagerProfession.LIBRARIAN)
                            && person.getVillagerData().level() == 2 && person.getVillagerXp() == 12,
                    "with its trade, level and experience: " + person.getVillagerData() + ", xp " + person.getVillagerXp());
            helper.assertTrue(person.getCustomName() != null && person.getCustomName().getString().equals("Ana Lima"),
                    "and its name: " + person.getCustomName());
            helper.assertTrue(!person.getOffers().isEmpty(), "a librarian has offers");
            person.discard();
        }).thenSucceed();
    }

    /** Near a bed and a lectern, one of the people holds the bed and becomes a librarian. */
    static void oneOfThePeopleHoldsABedAndTakesTheTradeOfAWorkstation(GameTestHelper helper) {
        var bed = new BlockPos(2, 1, 2);
        var lectern = new BlockPos(6, 1, 2);
        helper.setBlock(bed, Blocks.RED_BED.defaultBlockState().setValue(BedBlock.PART, BedPart.HEAD));
        helper.setBlock(lectern, Blocks.LECTERN);
        // The blocks are points of interest from the next server task on; the person looks every two seconds.
        var person = GameTestSupport.townsfolk(helper, new BlockPos(4, 1, 4));
        helper.succeedWhen(() -> {
            helper.assertTrue(person.home().filter(helper.absolutePos(bed)::equals).isPresent(),
                    "it holds the bed: " + person.home());
            helper.assertTrue(person.jobSite().filter(helper.absolutePos(lectern)::equals).isPresent()
                            && person.getVillagerData().profession().is(VillagerProfession.LIBRARIAN),
                    "it took the lectern and the librarian's trade: " + person.jobSite() + ", " + person.getVillagerData());
            helper.assertTrue(!person.getOffers().isEmpty(), "with a novice librarian's offers");
            person.discard();
            // Points of interest would stay for the tests of later batches.
            helper.setBlock(bed, Blocks.AIR);
            helper.setBlock(lectern, Blocks.AIR);
        });
    }

    /** A zombie that sees one of the people goes for them, as it went for villagers. */
    static void aZombieHuntsThePeople(GameTestHelper helper) {
        var person = GameTestSupport.townsfolk(helper, new BlockPos(2, 1, 2));
        person.setNoAi(true);
        var zombie = helper.spawn(EntityType.ZOMBIE, new BlockPos(7, 1, 2));
        helper.succeedWhen(() -> {
            helper.assertTrue(zombie.getTarget() == person, "the zombie goes for them, target " + zombie.getTarget());
            zombie.discard();
            person.discard();
        });
    }
}
