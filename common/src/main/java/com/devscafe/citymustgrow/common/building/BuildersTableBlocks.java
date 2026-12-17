package com.devscafe.citymustgrow.common.building;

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
 * The {@code citymustgrow:builders_table} block and its item: the builder's workshop is drawn around
 * one ({@link com.devscafe.citymustgrow.core.structure.Role#BUILDERS_TABLE}). Each loader builds them
 * inside its own registration window, registers them under the keys here and {@link #bind binds} the
 * block, as with the strategist's table.
 */
public final class BuildersTableBlocks {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "builders_table");
    public static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ID);
    public static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Block block;

    private BuildersTableBlocks() {
    }

    public static Block createBlock() {
        return new BuildersTableBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE).setId(BLOCK_KEY));
    }

    public static Item createItem(Block table) {
        return new BlockItem(table, new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix());
    }

    public static void bind(Block registered) {
        block = registered;
    }

    public static Block block() {
        return Objects.requireNonNull(block, "citymustgrow:builders_table is not registered yet");
    }

    /** Whether the block is bound (a loader that has not registered it yet has no table anywhere). */
    public static boolean bound() {
        return block != null;
    }
}
