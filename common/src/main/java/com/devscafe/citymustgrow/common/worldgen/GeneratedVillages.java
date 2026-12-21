package com.devscafe.citymustgrow.common.worldgen;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

/**
 * The structure type of the villages the world generates and the type of their pieces: each
 * loader registers them under these keys and binds what it registered.
 */
public final class GeneratedVillages {

    public static final ResourceKey<StructureType<?>> TYPE_KEY = ResourceKey.create(Registries.STRUCTURE_TYPE,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "village"));
    public static final ResourceKey<StructurePieceType> HALL_KEY = ResourceKey.create(Registries.STRUCTURE_PIECE,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "founding_hall"));

    public static final ResourceKey<StructurePieceType> BUILDING_KEY = ResourceKey.create(Registries.STRUCTURE_PIECE,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "grown_building"));
    public static final ResourceKey<StructurePieceType> WAY_KEY = ResourceKey.create(Registries.STRUCTURE_PIECE,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "village_way"));

    private static StructureType<?> type;
    private static StructurePieceType hall;
    private static StructurePieceType building;
    private static StructurePieceType way;

    private GeneratedVillages() {
    }

    public static StructureType<VillageStructure> createType() {
        return () -> VillageStructure.CODEC;
    }

    public static StructurePieceType createHallPiece() {
        return FoundingHallPiece::new;
    }

    public static StructurePieceType createBuildingPiece() {
        return GrownBuildingPiece::new;
    }

    public static StructurePieceType createWayPiece() {
        return VillageWayPiece::new;
    }

    public static void bindBuilding(StructurePieceType registered) {
        building = registered;
    }

    public static void bindWay(StructurePieceType registered) {
        way = registered;
    }

    public static void bind(StructureType<?> registered) {
        type = registered;
    }

    public static void bind(StructurePieceType registered) {
        hall = registered;
    }

    static StructureType<?> type() {
        return Objects.requireNonNull(type, "citymustgrow:village is not registered yet");
    }

    static StructurePieceType buildingPiece() {
        return Objects.requireNonNull(building, "citymustgrow:grown_building is not registered yet");
    }

    static StructurePieceType wayPiece() {
        return Objects.requireNonNull(way, "citymustgrow:village_way is not registered yet");
    }

    static StructurePieceType hallPiece() {
        return Objects.requireNonNull(hall, "citymustgrow:founding_hall is not registered yet");
    }
}
