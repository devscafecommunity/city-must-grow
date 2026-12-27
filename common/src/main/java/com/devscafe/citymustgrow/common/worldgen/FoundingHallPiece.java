package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.common.actor.Actor;
import com.devscafe.citymustgrow.common.actor.ActorType;
import com.devscafe.citymustgrow.common.actor.Townsfolk;
import com.devscafe.citymustgrow.common.actor.VillagerLife;
import net.minecraft.world.entity.npc.villager.VillagerType;

import com.devscafe.citymustgrow.common.building.LevelConstruction;
import com.devscafe.citymustgrow.common.building.TownHall;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.building.Facing;
import com.devscafe.citymustgrow.core.building.Orientation;
import com.devscafe.citymustgrow.core.building.Placement;
import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.core.structure.Anchor;
import com.devscafe.citymustgrow.core.structure.Emission;
import com.devscafe.citymustgrow.core.structure.FoundingHall;
import com.devscafe.citymustgrow.core.structure.StructurePlan;
import com.devscafe.citymustgrow.core.structure.StructureRecipe;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Lot;
import com.devscafe.citymustgrow.core.village.Position;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * The town hall a generated village is born with: the blocks of its recipe, turned and set where
 * the village was planned, each chunk placing the part of it that falls in that chunk. The ground
 * under its floor is filled down to the land; the bell hangs where {@link FoundingHall#bell} says;
 * and the village's first people ({@code founders}) stand by its beds, shared round when they are
 * more than the beds. What the village keeps of it
 * (its lot, the blueprint it repairs it from) is read back from this piece when the village is
 * adopted ({@link GeneratedHall}).
 */
public final class FoundingHallPiece extends StructurePiece {

    /** How far under the floor the ground is filled at most, where the land falls away. */
    private static final int FOUNDATION = BlueprintBlocks.FOUNDATION;

    private final ResourceId recipe;
    private final BlockPos origin;
    private final int rotation;
    private final int founders;
    /** How many of the chunks this hall spans have had their postProcess, this run (never saved: generation-only bookkeeping). */
    private int chunksPlaced;

    FoundingHallPiece(ResourceId recipe, BlockPos origin, int rotation, int width, int height, int depth, int founders) {
        super(GeneratedVillages.hallPiece(), 0, new BoundingBox(origin.getX(), origin.getY(), origin.getZ(),
                origin.getX() + width - 1, origin.getY() + height - 1, origin.getZ() + depth - 1));
        this.recipe = recipe;
        this.origin = origin;
        this.rotation = rotation;
        this.founders = founders;
    }

    /**
     * The hall of {@code recipe} with its lot's corner at {@code origin}, turned {@code rotation}
     * quarter turns, and the village's usual first people ({@link FoundingHall#FOUNDERS}).
     */
    public static FoundingHallPiece planned(ResourceId recipe, BlockPos origin, int rotation) {
        var blueprint = Structures.emit(recipe).orElseThrow(() -> new IllegalArgumentException("no hall for " + recipe))
                .blueprint();
        boolean turned = rotation % 2 == 1;
        return new FoundingHallPiece(recipe, origin, rotation, turned ? blueprint.depth() : blueprint.width(),
                blueprint.height(), turned ? blueprint.width() : blueprint.depth(), FoundingHall.FOUNDERS);
    }

    /** The box everything this piece places falls in: its own and the ground filled under it. */
    public BoundingBox reach() {
        var box = getBoundingBox();
        return new BoundingBox(box.minX(), box.minY() - FOUNDATION, box.minZ(), box.maxX(), box.maxY(), box.maxZ());
    }

    FoundingHallPiece(StructurePieceSerializationContext context, CompoundTag tag) {
        super(GeneratedVillages.hallPiece(), tag);
        this.recipe = ResourceId.parse(tag.getStringOr("recipe", ""));
        this.origin = new BlockPos(tag.getIntOr("ox", 0), tag.getIntOr("oy", 0), tag.getIntOr("oz", 0));
        this.rotation = tag.getIntOr("rotation", 0);
        // A hall generated before villages were born with more people than beds had one by each bed.
        this.founders = tag.getIntOr("founders", FoundingHall.BEDS);
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putString("recipe", recipe.toString());
        tag.putInt("ox", origin.getX());
        tag.putInt("oy", origin.getY());
        tag.putInt("oz", origin.getZ());
        tag.putInt("rotation", rotation);
        tag.putInt("founders", founders);
    }

    /** The people the village is born with. */
    public int founders() {
        return founders;
    }

    /** The blueprint the hall was built from. */
    public ResourceId recipe() {
        return recipe;
    }

    public int rotation() {
        return rotation;
    }

    /** The hall's lot: its footprint, at the ground it stands on. */
    public Lot lot() {
        var box = getBoundingBox();
        return new Lot(TownHall.ID, new Position(origin.getX(), origin.getY(), origin.getZ()), box.getXSpan(), box.getZSpan());
    }

    /** Where the hall's bell hangs, if it has one. */
    public Optional<BlockPos> bell() {
        return plan().flatMap(FoundingHall::bell).map(spot -> VillageStructure.at(this, spot.x(), spot.y(), spot.z()));
    }

    /** The side its door is on. */
    public Facing front() {
        return blueprint().front().rotated(rotation);
    }

    Blueprint blueprint() {
        return emission().blueprint();
    }

    private Emission emission() {
        return Structures.emit(recipe).orElseThrow(() -> new IllegalStateException("no hall for " + recipe));
    }

    private Optional<StructurePlan> plan() {
        return StructureRecipe.read(recipe).flatMap(read -> Structures.generate(read)
                instanceof com.devscafe.citymustgrow.core.structure.Outcome.Built built ? Optional.of(built.plan()) : Optional.empty());
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunk, ChunkPos chunkPos, BlockPos pivot) {
        BlueprintBlocks.place(level, chunk, emission(), lot(), rotation);
        plan().ifPresent(plan -> {
            bell().ifPresent(pos -> {
                if (chunk.isInside(pos) && !level.getBlockState(pos).is(Blocks.BELL)) {
                    level.setBlock(pos, Blocks.BELL.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            });
            var beds = plan.anchors(Anchor.Kind.BED).stream()
                    .map(bed -> VillageStructure.at(this, bed.x(), bed.y(), bed.z()))
                    .toList();
            for (int person = 0; person < founders && !beds.isEmpty(); person++) {
                founder(level, beds.get(person % beds.size()), chunk, random);
            }
        });
        if (++chunksPlaced >= chunksSpanned()) {
            detect(level);
        }
    }

    /** How many chunks this hall's footprint falls across (at least one, however small the hall). */
    private int chunksSpanned() {
        var box = getBoundingBox();
        return ((box.maxX() >> 4) - (box.minX() >> 4) + 1) * ((box.maxZ() >> 4) - (box.minZ() >> 4) + 1);
    }

    /**
     * A village is born with its town hall (decision geracao-de-vilas, playtest 2026-12-26): waiting
     * for a player to wander within {@link com.devscafe.citymustgrow.common.world.SettlementScanner
     * #SCAN_RADIUS} of the bell left a hall standing with nobody home as far as the mod's own systems
     * knew, whenever the site a world's isolation checks accepted fell far from where anyone ever
     * walked. The bell and the founders' beds already stood (or, split across a chunk border, are a
     * postProcess call away from doing so): the same detection a player's footsteps would have
     * triggered runs right here, at the hall's own bell, so the village the hall belongs to exists
     * the moment the hall does, not the moment someone finds it. {@link #chunksSpanned} gates it to
     * the last of this run's postProcess calls: a hall split across a chunk border would otherwise
     * found its village on whichever side's founders stood first (a village's population is only
     * ever set once, at founding), and entities placed moments ago during worldgen are not always
     * back from {@code getEntitiesOfClass} yet to be counted right.
     */
    private void detect(WorldGenLevel level) {
        if (!(level.getLevel() instanceof net.minecraft.server.level.ServerLevel serverLevel)) {
            return;
        }
        bell().ifPresent(pos -> com.devscafe.citymustgrow.common.CityMustGrow.running()
                .flatMap(com.devscafe.citymustgrow.common.CityMustGrow::runtime)
                .flatMap(runtime -> runtime.dimension(serverLevel.dimension()))
                .ifPresent(dimension -> dimension.detectAround(java.util.List.of(pos))));
    }

    /** One of the village's first people, by a bed of the hall, kept by the world like the game's own villagers. */
    static void founder(WorldGenLevel level, BlockPos bed, BoundingBox chunk, RandomSource random) {
        if (!chunk.isInside(bed)) {
            return;
        }
        // One of our people (decision vida-social-e-gente-propria §4), with the looks of the land's villagers.
        var villager = new Actor(ActorType.get(), level.getLevel());
        villager.snapTo(bed.getX() + 0.5, bed.getY() + 1, bed.getZ() + 0.5, random.nextFloat() * 360.0F, 0.0F);
        var life = Townsfolk.noTrade();
        villager.rememberLife(new VillagerLife(life.data().withType(
                Townsfolk.type(VillagerType.byBiome(level.getBiome(bed)))), 0, life.offers()));
        villager.applyPersona(Townsfolk.persona());
        level.addFreshEntityWithPassengers(villager);
    }
}
