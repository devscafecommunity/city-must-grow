package com.devscafe.citymustgrow.common.sheet;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * The player's identity tag (decision ficha-do-jogador): a small iron plate with letters stamped
 * on it, hung on a string. Used, it opens the player's character sheet: the client asks the server
 * for it, the server sends it. Used sneaking, a king asks to govern the village he stands in
 * (decision direito-de-reinar). Crafted from a string and an iron ingot.
 */
public final class IdentityTagItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "identity_tag");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Item item;
    /** What a use does on the client (asks for the sheet); the client sets it, a server has none. */
    private static volatile Runnable openOnClient = () -> {
    };
    /** What a sneaking use does on the client: asks for the governance of the king's village (decision direito-de-reinar). */
    private static volatile Runnable governOnClient = () -> {
    };

    private IdentityTagItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new IdentityTagItem(new Item.Properties().setId(KEY).stacksTo(1));
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the identity tag item is not registered yet");
        }
        return item;
    }

    /** The client tells what a use of the tag does there. */
    public static void opensWith(Runnable open) {
        openOnClient = open;
    }

    /** The client tells what a sneaking use of the tag does there: the king asks to govern his village. */
    public static void governsWith(Runnable govern) {
        governOnClient = govern;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            (player.isShiftKeyDown() ? governOnClient : openOnClient).run();
        }
        return InteractionResult.SUCCESS;
    }
}
