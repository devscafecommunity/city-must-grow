package com.devscafe.citymustgrow.common.forge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * Everything the forge registers, for both loaders: each calls {@link #blocks}, {@link #items} and
 * {@link #components} inside its own registration window with its own way of registering, builds
 * the block entity type over {@link #holdingBlocks} and binds it. Nothing else is loader code.
 */
public final class ForgeContent {

    public static final ResourceKey<Item> PART = item("weapon_part");
    public static final ResourceKey<Item> WORKPIECE = item("workpiece");
    public static final ResourceKey<Item> BLOOM = item("iron_bloom");
    public static final ResourceKey<Item> HAMMER = item("smiths_hammer");
    public static final ResourceKey<Item> TONGS = item("smiths_tongs");
    public static final Identifier PIECE_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "piece");
    public static final Identifier HEAT_ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "heat");
    public static final ResourceKey<BlockEntityType<?>> ENTITY_KEY = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "forge_station"));
    /** Uses of the hammer and of the tongs. */
    public static final int TOOL_USES = 384;

    private static final Map<ResourceKey<Item>, Item> ITEMS = new LinkedHashMap<>();
    private static DataComponentType<Piece> piece;
    private static DataComponentType<HeatMark> heat;
    private static BlockEntityType<StationBlockEntity> entityType;

    private ForgeContent() {
    }

    private static ResourceKey<Item> item(String path) {
        return ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, path));
    }

    /** Builds, hands over and binds every station block. */
    public static void blocks(BiConsumer<ResourceKey<Block>, Block> register) {
        for (var station : Station.values()) {
            var block = station.createBlock();
            register.accept(station.blockKey(), block);
            station.bind(block);
        }
    }

    /** Builds, hands over and binds the stations' items, the metal on its way and the tools; after {@link #blocks}. */
    public static void items(BiConsumer<ResourceKey<Item>, Item> register) {
        for (var station : Station.values()) {
            register.accept(station.itemKey(), station.createItem(station.block()));
        }
        add(register, PART, new MetalItem(new Item.Properties().setId(PART).stacksTo(1)));
        add(register, WORKPIECE, new MetalItem(new Item.Properties().setId(WORKPIECE).stacksTo(1)));
        add(register, BLOOM, new MetalItem(new Item.Properties().setId(BLOOM).stacksTo(1)));
        add(register, HAMMER, new Item(new Item.Properties().setId(HAMMER).durability(TOOL_USES)));
        add(register, TONGS, new Item(new Item.Properties().setId(TONGS).durability(TOOL_USES)));
    }

    private static void add(BiConsumer<ResourceKey<Item>, Item> register, ResourceKey<Item> key, Item made) {
        register.accept(key, made);
        ITEMS.put(key, made);
    }

    /** Builds, hands over and binds the two stack components. */
    public static void components(BiConsumer<Identifier, DataComponentType<?>> register) {
        piece = DataComponentType.<Piece>builder().persistent(Piece.CODEC)
                .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(Piece.CODEC)).build();
        heat = DataComponentType.<HeatMark>builder().persistent(HeatMark.CODEC)
                .networkSynchronized(ByteBufCodecs.fromCodecWithRegistries(HeatMark.CODEC)).build();
        register.accept(PIECE_ID, piece);
        register.accept(HEAT_ID, heat);
    }

    /** The stations that keep a block entity. */
    public static List<Block> holdingBlocks() {
        var blocks = new ArrayList<Block>();
        for (var station : Station.values()) {
            if (station.holds()) {
                blocks.add(station.block());
            }
        }
        return blocks;
    }

    public static void bind(BlockEntityType<StationBlockEntity> registered) {
        entityType = registered;
    }

    public static BlockEntityType<StationBlockEntity> entityType() {
        return Objects.requireNonNull(entityType, "the forge stations are not registered yet");
    }

    public static DataComponentType<Piece> piece() {
        return Objects.requireNonNull(piece, "the forge's components are not registered yet");
    }

    public static DataComponentType<HeatMark> heat() {
        return Objects.requireNonNull(heat, "the forge's components are not registered yet");
    }

    public static Item item(ResourceKey<Item> key) {
        return Objects.requireNonNull(ITEMS.get(key), () -> key.identifier() + " is not registered yet");
    }

    public static boolean bound() {
        return entityType != null && !ITEMS.isEmpty();
    }
}
