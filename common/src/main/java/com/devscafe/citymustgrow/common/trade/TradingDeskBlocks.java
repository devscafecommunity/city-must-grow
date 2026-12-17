package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.google.common.collect.ImmutableSet;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;

/**
 * The trading desk ({@code citymustgrow:trading_desk}), the merchant's job site
 * ({@code citymustgrow:trading_desk} point of interest) and the merchant's profession
 * ({@code citymustgrow:merchant}): a village that built its market sets a desk there, and a villager
 * of it takes the job (decision villagers-oficios-e-governacao §5). Each loader builds them inside
 * its own registration window, registers them under the keys here and {@link #bind binds} the block.
 */
public final class TradingDeskBlocks {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "trading_desk");
    public static final ResourceKey<Block> BLOCK_KEY = ResourceKey.create(Registries.BLOCK, ID);
    public static final ResourceKey<Item> ITEM_KEY = ResourceKey.create(Registries.ITEM, ID);
    public static final ResourceKey<PoiType> POI_KEY = ResourceKey.create(Registries.POINT_OF_INTEREST_TYPE, ID);
    public static final Identifier MERCHANT = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "merchant");
    public static final ResourceKey<VillagerProfession> PROFESSION_KEY = ResourceKey.create(Registries.VILLAGER_PROFESSION, MERCHANT);

    private static Block block;

    private TradingDeskBlocks() {
    }

    public static Block createBlock() {
        return new TradingDeskBlock(BlockBehaviour.Properties.ofFullCopy(Blocks.CARTOGRAPHY_TABLE).noOcclusion().setId(BLOCK_KEY));
    }

    public static Item createItem(Block desk) {
        return new BlockItem(desk, new Item.Properties().setId(ITEM_KEY).useBlockDescriptionPrefix());
    }

    /** The job site: every state of the desk, one merchant to a desk, as a vanilla job site. */
    public static PoiType createPoi(Block desk) {
        return new PoiType(ImmutableSet.copyOf(desk.getStateDefinition().getPossibleStates()), 1, 1);
    }

    /** The merchant: works at the desk, wants nothing in particular. Villagers do not trade on their own: it has no trades. */
    public static VillagerProfession createProfession() {
        return new VillagerProfession(Component.translatable("entity.citymustgrow.villager.merchant"),
                holder -> holder.is(POI_KEY), holder -> holder.is(POI_KEY), ImmutableSet.of(), ImmutableSet.of(),
                SoundEvents.VILLAGER_WORK_CARTOGRAPHER);
    }

    public static void bind(Block registered) {
        block = registered;
    }

    public static Block block() {
        return Objects.requireNonNull(block, "citymustgrow:trading_desk is not registered yet");
    }

    /** Whether the block is bound (a loader that has not registered it yet has no desk anywhere). */
    public static boolean bound() {
        return block != null;
    }
}
