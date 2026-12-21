package com.devscafe.citymustgrow.common.forge;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.VoxelShape;

/** The six stations of the forge, in the order a piece of metal visits them. */
public enum Station {
    /** Ore and charcoal in, blooms out; the bellows raise the heat. */
    BLOOMERY("bloomery", true, Block.box(1, 0, 1, 15, 16, 15)),
    /** Coals that heat a piece red. */
    FORGE("forge", true, Block.box(0, 0, 0, 16, 13, 16)),
    /** Where the hot piece is hammered into a part. */
    ANVIL("smiths_anvil", true, Block.box(2, 0, 0, 14, 13, 16)),
    /** Water that hardens a hot part. */
    QUENCH_TUB("quench_tub", false, Block.box(1, 0, 1, 15, 11, 15)),
    /** The stone that gives an edge. */
    GRINDSTONE("grinding_wheel", false, Block.box(2, 0, 2, 14, 15, 14)),
    /** Where parts become a weapon. */
    BENCH("armourers_bench", false, Block.box(0, 0, 0, 16, 16, 16));

    public static final Codec<Station> CODEC = Codec.STRING.comapFlatMap(name -> {
        for (var station : values()) {
            if (station.path.equals(name)) {
                return DataResult.success(station);
            }
        }
        return DataResult.error(() -> "no forge station named " + name);
    }, Station::path);

    private final String path;
    private final boolean holds;
    private final VoxelShape shape;
    private Block block;

    Station(String path, boolean holds, VoxelShape shape) {
        this.path = path;
        this.holds = holds;
        this.shape = shape;
    }

    public String path() {
        return path;
    }

    /** Whether it keeps something between uses (a block entity). */
    public boolean holds() {
        return holds;
    }

    public VoxelShape shape() {
        return shape;
    }

    public Identifier id() {
        return Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, path);
    }

    public ResourceKey<Block> blockKey() {
        return ResourceKey.create(Registries.BLOCK, id());
    }

    public ResourceKey<Item> itemKey() {
        return ResourceKey.create(Registries.ITEM, id());
    }

    public Block createBlock() {
        var like = this == BENCH || this == QUENCH_TUB ? Blocks.CRAFTING_TABLE : Blocks.SMOOTH_STONE;
        return new StationBlock(BlockBehaviour.Properties.ofFullCopy(like).noOcclusion()
                .lightLevel(state -> state.getValue(StationBlock.LIT) ? 13 : 0).setId(blockKey()), this);
    }

    public Item createItem(Block station) {
        return new BlockItem(station, new Item.Properties().setId(itemKey()).useBlockDescriptionPrefix());
    }

    public void bind(Block registered) {
        this.block = registered;
    }

    public Block block() {
        return Objects.requireNonNull(block, "citymustgrow:" + path + " is not registered yet");
    }
}
