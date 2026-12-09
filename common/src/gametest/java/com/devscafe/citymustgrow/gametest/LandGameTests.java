package com.devscafe.citymustgrow.gametest;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.common.world.VillageLands;
import com.devscafe.citymustgrow.core.port.VillageRepository;
import com.devscafe.citymustgrow.core.village.Land;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageId;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

/**
 * Third playtest: a village's land used to be a circle round its bell, so a village by a river
 * filled it and stopped growing. The land now follows the village's shape ({@link Land}).
 */
final class LandGameTests {

    /** A corner of the 49-wide defense area: the far corner is past the old circle. */
    private static final BlockPos CENTER = new BlockPos(2, 1, 2);
    private static final BlockPos FAR_BED = new BlockPos(44, 1, 44);
    private static final BlockPos FAR_HOUSE = new BlockPos(38, 0, 38);

    private LandGameTests() {
    }

    /** A village known to this test alone: the other tests' villages take nothing from its land. */
    private record Alone(Village village) implements VillageRepository {

        @Override
        public Optional<Village> find(VillageId id) {
            return Optional.of(village).filter(found -> found.id().equals(id));
        }

        @Override
        public List<Village> all() {
            return List.of(village);
        }

        @Override
        public void save(Village saved) {
        }

        @Override
        public void remove(VillageId id) {
        }
    }

    static void aVillagesLandReachesRoundWhatItBuildsAndItsHomesCount(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = SettlementScanner.position(helper.absolutePos(CENTER));
        var village = Village.found(new VillageId(UUID.randomUUID()), VillageSite.at(center, Landscape.PLAINS),
                "Terreno Teste", level.getSeed(), level.getGameTime());
        var lands = new VillageLands(level, new Alone(village));
        var foot = helper.absolutePos(FAR_BED);
        var bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(foot, bed.setValue(BedBlock.PART, BedPart.FOOT));
        level.setBlockAndUpdate(foot.north(), bed.setValue(BedBlock.PART, BedPart.HEAD));
        var head = foot.north();

        var before = lands.of(village);
        int homesBefore = SettlementScanner.homesOn(level, before);
        helper.assertTrue(before.radius() == Land.HEART, "with nothing built the land is the heart, radius " + before.radius());
        helper.assertTrue(!before.contains(head.getX(), head.getZ()), "the far corner is past the heart");
        helper.assertTrue(lands.at(head).isEmpty(), "nobody stands in the village there yet");

        // The village builds a house out there: its land reaches round it.
        var corner = helper.absolutePos(FAR_HOUSE);
        village.plan().add(new Lot(ResourceId.parse("citymustgrow:house"),
                new Position(corner.getX(), corner.getY(), corner.getZ()), 5, 5));
        var after = lands.of(village);
        int homesAfter = SettlementScanner.homesOn(level, after);

        helper.assertTrue(after.contains(head.getX(), head.getZ()), "the land reaches the far house");
        helper.assertTrue(after.contains(corner.getX() + 4 + Land.REACH, corner.getZ()),
                "and as far past it as a building may go");
        helper.assertTrue(!after.contains(center.x() - Land.HEART - 1, center.z()),
                "but not the other way, where nothing was built");
        helper.assertTrue(homesAfter == homesBefore + 1,
                "the bed of the far house counts as a home: " + homesBefore + " -> " + homesAfter);
        helper.assertTrue(lands.at(head).filter(village::equals).isPresent(), "who stands by the far house is in the village");
        helper.assertTrue(!after.edge().isEmpty() && after.edge().stream().allMatch(column -> after.contains(column.x(), column.z())),
                "the edge shown to the player runs along the land");
        level.setBlockAndUpdate(head, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(foot, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }
}
