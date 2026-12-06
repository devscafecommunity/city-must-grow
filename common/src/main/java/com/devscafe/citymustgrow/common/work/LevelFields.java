package com.devscafe.citymustgrow.common.work;

import static com.devscafe.citymustgrow.common.work.WorldScan.itemId;
import static com.devscafe.citymustgrow.common.work.WorldScan.toBlockPos;

import com.devscafe.citymustgrow.api.ClaimArea;
import com.devscafe.citymustgrow.api.ClaimKind;
import com.devscafe.citymustgrow.api.Claims;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.village.Position;
import com.devscafe.citymustgrow.core.work.Fields;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * The crop fields of a {@link ServerLevel}: any vanilla or modded {@link CropBlock} at full age
 * on farmland, and sugar cane two or more blocks tall. Harvesting uses the block's own loot table
 * and replants the crop at age 0, which uses up one seed: for wheat and beetroot one seed of the
 * harvest stays in the field and the rest go home (R1.11), for carrots and potatoes one of the
 * harvested items is planted again. Sugar cane is cut above its lowest block, which grows back.
 * Bare farmland is sown only where it is hydrated. Respects {@code mob_griefing}, only touches the
 * village's own fields ({@link com.devscafe.citymustgrow.core.work.FarmZone}) and what claim checks allow.
 */
public final class LevelFields implements Fields {

    private final ServerLevel level;
    private final Predicate<Position> villageField;

    /** Fields of the village whose {@code villageField} says which crops are its own. */
    public LevelFields(ServerLevel level, Predicate<Position> villageField) {
        this.level = level;
        this.villageField = villageField;
    }

    @Override
    public Stream<Position> ripeCropsNear(Position around, int radius) {
        var center = toBlockPos(around);
        return WorldScan.columnsByDistance(level, center, radius)
                .flatMap(column -> WorldScan.lowestInColumn(column, this::isRipe).stream())
                .map(SettlementScanner::position)
                .filter(villageField)
                .filter(position -> claimsAllow(toBlockPos(position)));
    }

    @Override
    public Stream<Position> bareFarmlandNear(Position around, int radius) {
        var center = toBlockPos(around);
        return WorldScan.columnsByDistance(level, center, radius)
                .flatMap(column -> WorldScan.lowestInColumn(column, this::isBareHydratedFarmland).stream())
                .map(SettlementScanner::position)
                .filter(villageField)
                .filter(position -> claimsAllow(toBlockPos(position)));
    }

    private boolean claimsAllow(BlockPos pos) {
        return Claims.allowed(ClaimKind.HARVEST_CROP,
                ClaimArea.block(level.dimension().identifier().toString(), pos.getX(), pos.getY(), pos.getZ()));
    }

    private boolean mayWork(Position at) {
        return villageField.test(at) && claimsAllow(toBlockPos(at)) && level.getGameRules().get(GameRules.MOB_GRIEFING);
    }

    @Override
    public Map<ResourceId, Integer> harvest(Position crop) {
        var pos = toBlockPos(crop);
        if (!mayWork(crop)) {
            return Map.of();
        }
        if (isCaneToCut(pos)) {
            return cutCane(pos);
        }
        if (!isRipeCrop(pos)) {
            return Map.of();
        }
        var state = level.getBlockState(pos);
        var produce = new TreeMap<ResourceId, Integer>();
        Block.getDrops(state, level, pos, null)
                .forEach(stack -> produce.merge(itemId(stack.getItem()), stack.getCount(), Integer::sum));
        level.setBlockAndUpdate(pos, ((CropBlock) state.getBlock()).getStateForAge(0));
        keepSeedInField(produce, itemId(state.getBlock()));
        return produce;
    }

    @Override
    public boolean sow(Position farmland, ResourceId seed) {
        var pos = toBlockPos(farmland);
        if (!mayWork(farmland) || !isBareHydratedFarmland(pos)) {
            return false;
        }
        var key = Identifier.tryBuild(seed.namespace(), seed.path());
        if (key == null || !(BuiltInRegistries.ITEM.getValue(key) instanceof BlockItem item)
                || !(item.getBlock() instanceof CropBlock crop)) {
            return false;
        }
        level.setBlockAndUpdate(pos, crop.getStateForAge(0));
        return true;
    }

    /** Cane above the lowest block, top first so nothing drops: the lowest block grows again. */
    private Map<ResourceId, Integer> cutCane(BlockPos lowest) {
        var top = lowest;
        while (level.getBlockState(top.above()).is(Blocks.SUGAR_CANE)) {
            top = top.above();
        }
        int cut = 0;
        for (var pos = top; pos.getY() >= lowest.getY(); pos = pos.below()) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            cut++;
        }
        return Map.of(itemId(Blocks.SUGAR_CANE), cut);
    }

    /** One seed of the harvest is planted again; seeds beyond it go home with the crop. */
    private static void keepSeedInField(Map<ResourceId, Integer> produce, ResourceId seed) {
        produce.computeIfPresent(seed, (item, count) -> count > 1 ? count - 1 : null);
    }

    private boolean isRipe(BlockPos pos) {
        return isRipeCrop(pos) || isCaneToCut(pos);
    }

    private boolean isRipeCrop(BlockPos pos) {
        var state = level.getBlockState(pos);
        return state.getBlock() instanceof CropBlock crop && crop.isMaxAge(state)
                && level.getBlockState(pos.below()).is(Blocks.FARMLAND);
    }

    /** The second block of a sugar cane: the first one stays to grow back. */
    private boolean isCaneToCut(BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.SUGAR_CANE) && level.getBlockState(pos.below()).is(Blocks.SUGAR_CANE)
                && !level.getBlockState(pos.below(2)).is(Blocks.SUGAR_CANE);
    }

    /** Air over farmland watered to the full (moisture 7): a crop sown there grows. */
    private boolean isBareHydratedFarmland(BlockPos pos) {
        var below = level.getBlockState(pos.below());
        return level.getBlockState(pos).isAir() && below.is(Blocks.FARMLAND)
                && below.getValue(FarmBlock.MOISTURE) == FarmBlock.MAX_MOISTURE;
    }
}
