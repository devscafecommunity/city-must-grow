package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.structure.Emission;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * A building a generated village raised as it grew (docs/decisions/formula-das-vilas.md, step 3):
 * one of the steps of its dry run ({@link com.devscafe.citymustgrow.core.app.GrowthReplay}), on
 * its lot, from the blueprint and turn the run chose. Each chunk places the part of it that falls
 * in that chunk. What the village keeps of it (its lot, the blueprint it repairs it from, its turn)
 * and the level the village had reached are read back from it when the village is adopted.
 */
public final class GrownBuildingPiece extends StructurePiece {

    private final ResourceId building;
    private final ResourceId recipe;
    private final BlockPos origin;
    private final int rotation;
    private final int width;
    private final int depth;
    private final int villageLevel;

    GrownBuildingPiece(ResourceId building, ResourceId recipe, Lot lot, int rotation, int height, int villageLevel) {
        super(GeneratedVillages.buildingPiece(), 0, new BoundingBox(lot.origin().x(), lot.origin().y(), lot.origin().z(),
                lot.maxX(), lot.origin().y() + Math.max(1, height) - 1, lot.maxZ()));
        this.building = building;
        this.recipe = recipe;
        this.origin = new BlockPos(lot.origin().x(), lot.origin().y(), lot.origin().z());
        this.rotation = rotation;
        this.width = lot.width();
        this.depth = lot.depth();
        this.villageLevel = villageLevel;
    }

    GrownBuildingPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(GeneratedVillages.buildingPiece(), tag);
        this.building = ResourceId.parse(tag.getStringOr("building", ""));
        this.recipe = ResourceId.parse(tag.getStringOr("recipe", ""));
        this.origin = new BlockPos(tag.getIntOr("ox", 0), tag.getIntOr("oy", 0), tag.getIntOr("oz", 0));
        this.rotation = tag.getIntOr("rotation", 0);
        this.width = tag.getIntOr("width", 1);
        this.depth = tag.getIntOr("depth", 1);
        this.villageLevel = tag.getIntOr("village_level", 1);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("building", building.toString());
        tag.putString("recipe", recipe.toString());
        tag.putInt("ox", origin.getX());
        tag.putInt("oy", origin.getY());
        tag.putInt("oz", origin.getZ());
        tag.putInt("rotation", rotation);
        tag.putInt("width", width);
        tag.putInt("depth", depth);
        tag.putInt("village_level", villageLevel);
    }

    /** The building's lot, as the village knows it. */
    public Lot lot() {
        return new Lot(building, new Position(origin.getX(), origin.getY(), origin.getZ()), width, depth);
    }

    /** The blueprint it was built from. */
    public ResourceId recipe() {
        return recipe;
    }

    public int rotation() {
        return rotation;
    }

    /** The level the village had reached when its growth stopped. */
    public int villageLevel() {
        return villageLevel;
    }

    private Optional<Emission> emission() {
        return Structures.emit(recipe);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {
        emission().ifPresent(found -> BlueprintBlocks.place(level, chunk, found, lot(), rotation));
    }
}
