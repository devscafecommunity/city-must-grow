package com.devscafe.citymustgrow.common.contract;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The {@code citymustgrow:contract} block, its item and its block entity type (R1.17). Each loader
 * builds them inside its own registration window, registers them under the keys here and {@link #bind
 * binds} them, as with the actor. The block looks like a vanilla barrel and behaves like one.
 */
public final class ContractBlocks {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "contract");
    public static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ID);
    public static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, ID);
    public static final ResourceKey<BlockEntityType<?>> ENTITY_KEY = ResourceKey.create(Registries.BLOCK_ENTITY_TYPE, ID);

    private static Block block;
    private static BlockEntityType<ContractEntity> entityType;

    private ContractBlocks() {
    }

    public static Block createBlock() {
        return new ContractBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.BARREL).setId(BLOCK_KEY));
    }

    public static Item createItem(Block contract) {
        return new BlockItem(contract, new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix());
    }

    public static void bind(Block registeredBlock, BlockEntityType<ContractEntity> registeredEntityType) {
        block = registeredBlock;
        entityType = registeredEntityType;
    }

    public static Block block() {
        return Objects.requireNonNull(block, "citymustgrow:contract is not registered yet");
    }

    public static BlockEntityType<ContractEntity> entityType() {
        return Objects.requireNonNull(entityType, "citymustgrow:contract is not registered yet");
    }
}
