package com.devscafe.citymustgrow.common.storehouse;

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
 * The {@code citymustgrow:village_chest} block and its item. Each loader builds them inside its own
 * registration window, registers them under the keys here and {@link #bind binds} the block, as
 * with the contract. The block is as hard as a barrel and drops nothing: it holds nothing, and the
 * village builds its own again.
 */
public final class VillageChestBlocks {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "village_chest");
    public static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ID);
    public static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Block block;

    private VillageChestBlocks() {
    }

    public static Block createBlock() {
        return new VillageChestBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL).noLootTable().setId(BLOCK_KEY));
    }

    public static Item createItem(Block chest) {
        return new BlockItem(chest, new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix());
    }

    public static void bind(Block registered) {
        block = registered;
    }

    public static Block block() {
        return Objects.requireNonNull(block, "citymustgrow:village_chest is not registered yet");
    }
}
