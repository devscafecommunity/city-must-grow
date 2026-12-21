package com.devscafe.citymustgrow.common.cartography;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * The Cartographer's Hand (decision mao-do-cartografo): a brass compass on a gilded map board.
 * Used in a village the player governs, it opens the village's plan; held, it shows the zones and
 * lots on the ground. The server decides everything: the client only shows what it is sent.
 * Crafted from a compass, a map and gold.
 */
public final class CartographersHandItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "cartographers_hand");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Item item;
    /** What a use does on the server (opens the plan); the mod sets it. */
    private static volatile java.util.function.Consumer<ServerPlayer> useOnServer = player -> {
    };

    private CartographersHandItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new CartographersHandItem(new Item.Properties().setId(KEY).stacksTo(1));
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the cartographer's hand item is not registered yet");
        }
        return item;
    }

    /** Whether {@code stack} is the Hand (false before the item is registered). */
    public static boolean is(ItemStack stack) {
        return item != null && stack.is(item);
    }

    /** Whether {@code player} holds the Hand in either hand. */
    public static boolean holds(Player player) {
        return is(player.getMainHandItem()) || is(player.getOffhandItem());
    }

    /** The mod tells what a use of the Hand does on the server. */
    public static void usedWith(java.util.function.Consumer<ServerPlayer> use) {
        useOnServer = use;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer governor) {
            useOnServer.accept(governor);
        }
        return InteractionResult.SUCCESS;
    }
}
