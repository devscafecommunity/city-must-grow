package com.devscafe.citymustgrow.common.defense;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The {@code citymustgrow:strategist_table} block and its item (decision
 * {@code villagers-oficios-e-governacao} §4). Each loader builds them inside its own registration
 * window, registers them under the keys here and {@link #bind binds} the block, as with the village
 * chest.
 */
public final class StrategistTableBlocks {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "strategist_table");
    public static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ID);
    public static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Block block;

    private StrategistTableBlocks() {
    }

    public static Block createBlock() {
        return new StrategistTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CARTOGRAPHY_TABLE).noOcclusion().setId(BLOCK_KEY));
    }

    public static Item createItem(Block table) {
        return new BlockItem(table, new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix());
    }

    public static void bind(Block registered) {
        block = registered;
    }

    public static Block block() {
        return Objects.requireNonNull(block, "citymustgrow:strategist_table is not registered yet");
    }

    /** Whether the block is bound (a loader that has not registered it yet has no table anywhere). */
    public static boolean bound() {
        return block != null;
    }
}
