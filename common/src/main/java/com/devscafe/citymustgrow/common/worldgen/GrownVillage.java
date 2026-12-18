package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.api.ResourceId;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.common.building.LevelItemGroups;
import com.devscafe.citymustgrow.common.content.WorldContent;
import com.devscafe.citymustgrow.common.world.SettlementScanner;
import com.devscafe.citymustgrow.core.app.GrowthProgram;
import com.devscafe.citymustgrow.core.app.GrowthReplay;
import com.devscafe.citymustgrow.core.building.Blueprint;
import com.devscafe.citymustgrow.core.structure.Emission;
import com.devscafe.citymustgrow.core.structure.Structures;
import com.devscafe.citymustgrow.core.village.Landscape;
import com.devscafe.citymustgrow.core.village.Plots;
import com.devscafe.citymustgrow.core.village.Village;
import com.devscafe.citymustgrow.core.village.VillageSite;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructurePiece;

/**
 * The village a generated one grew into before anyone found it (docs/decisions/formula-das-vilas.md,
 * step 3): its founding hall, then the steps of its dry run up to a level
 * ({@link GrowthReplay}), on the land the world's generator shapes there ({@link NoiseTerrain}),
 * as pieces of its structure: a building for every lot that stands at the end, and its footpaths.
 * A function of the world's seed, the hall and the content loaded, so the same village grows
 * wherever and whenever the chunk is generated.
 */
public final class GrownVillage {

    /** How far round the hall the land is read up front: a capital's reach, with room for its footpaths. */
    static final int REACH = 96;

    private GrownVillage() {
    }

    /**
     * The pieces of the village of {@code hall} grown to {@code level}, besides the hall; none when
     * the level is the hall's, no content is loaded, or the hall hangs no bell.
     */
    public static List<StructurePiece> pieces(FoundingHallPiece hall, Landscape landscape, int level, long seed,
                                              ChunkGenerator generator, RandomState random, LevelHeightAccessor height) {
        if (level <= 1) {
            return List.of();
        }
        var content = CityMustGrow.running().map(CityMustGrow::content);
        var bell = hall.bell();
        if (content.isEmpty() || bell.isEmpty()) {
            return List.of();
        }
        return pieces(grow(content.get(), hall, bell.get(), landscape, level, seed, generator, random, height));
    }

    /** The dry run of the village of {@code hall}, its bell at {@code bell}, up to {@code level}. */
    public static GrowthReplay.Result grow(WorldContent content, FoundingHallPiece hall, net.minecraft.core.BlockPos bell,
                                           Landscape landscape, int level, long seed, ChunkGenerator generator, RandomState random,
                                           LevelHeightAccessor height) {
        var center = SettlementScanner.position(bell);
        var terrain = new NoiseTerrain(generator, random, height, center.x(), center.z(), REACH);
        return GrowthReplay.replay(content(content), DESIGNS, VillageSite.at(center, landscape), seed, terrain,
                List.of(), GrowthReplay.Goal.level(level),
                new GrowthProgram.Built(hall.lot(), hall.recipe(), hall.rotation()));
    }

    /** The pieces of a grown village: a building for every lot standing at the end but its hall, and its footpaths. */
    static List<StructurePiece> pieces(GrowthReplay.Result grown) {
        var pieces = new ArrayList<StructurePiece>();
        var built = new java.util.TreeMap<String, GrowthReplay.Step>();
        for (var step : grown.steps()) {
            step.lot().ifPresent(lot -> {
                step.replaced().forEach(old -> built.remove(old.toString()));
                if (step.blueprint().isPresent()) {
                    built.put(lot.toString(), step);
                }
            });
        }
        var standing = grown.standing();
        for (var step : built.values()) {
            var lot = step.lot().orElseThrow();
            if (!standing.contains(lot) || Plots.isPlot(lot)) {
                continue;
            }
            var blueprint = Structures.emit(step.blueprint().orElseThrow()).map(Emission::blueprint);
            blueprint.ifPresent(found -> pieces.add(new GrownBuildingPiece(lot.building(), step.blueprint().get(), lot,
                    step.rotation(), found.height(), grown.village().level())));
        }
        if (!grown.ways().isEmpty()) {
            pieces.add(new VillageWayPiece(grown.ways()));
        }
        return pieces;
    }

    static GrowthReplay.Content content(WorldContent loaded) {
        return new GrowthReplay.Content(loaded.progression(), loaded.economy(), loaded.rules(), loaded.materials(),
                new LevelItemGroups(), loaded.founding());
    }

    /**
     * The blueprints a generated village grows from: what the structure generators draw. A building
     * only a template makes (the archer tower) is none: the village grows without it till it lives.
     */
    static final GrowthProgram.Designs DESIGNS = new GrowthProgram.Designs() {
        @Override
        public Optional<Blueprint> find(ResourceId blueprint) {
            return Structures.emit(blueprint).map(Emission::blueprint);
        }

        @Override
        public Optional<Blueprint> dressed(ResourceId template, Village village) {
            return find(template);
        }
    };
}
