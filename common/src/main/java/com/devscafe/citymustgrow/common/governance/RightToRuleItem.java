package com.devscafe.citymustgrow.common.governance;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

/**
 * The Right to Rule (decision direito-de-reinar §3): a royal charter, sealed with a bell. Used on
 * land far from every village, it founds the player's own village there, of which they are king for
 * good; then it is spent. Very dear: four emerald blocks, two diamond blocks, a gold block, a book
 * and quill and a bell.
 */
public final class RightToRuleItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "right_to_rule");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Item item;

    private RightToRuleItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new RightToRuleItem(new Item.Properties().setId(KEY).stacksTo(1).rarity(Rarity.EPIC).fireResistant());
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the Right to Rule is not registered yet");
        }
        return item;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide() || !(player instanceof ServerPlayer king)) {
            return InteractionResult.SUCCESS;
        }
        var founded = CityMustGrow.running().map(mod -> mod.governance().found(king)).orElse(false);
        if (founded && !king.getAbilities().instabuild) {
            king.getItemInHand(hand).shrink(1);
        }
        return founded ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
    }
}
