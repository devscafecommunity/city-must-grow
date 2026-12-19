package com.devscafe.citymustgrow.common.map;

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
 * The kingdom's map (decision mapa-do-reino), the mod's own item: carried anywhere in the inventory
 * it shows the minimap in the corner and the server keeps it told of the kingdoms around; used, it
 * opens the whole map. Crafted, or bought from cartographers. The mod's own map, so the game needs
 * no minimap mod.
 */
public final class KingdomMapItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "kingdom_map");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Item item;
    /** What a use does on the client (opens the map screen); the client sets it, a server has none. */
    private static volatile Runnable openOnClient = () -> {
    };

    private KingdomMapItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new KingdomMapItem(new Item.Properties().setId(KEY).stacksTo(1));
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the kingdom map item is not registered yet");
        }
        return item;
    }

    /** The client tells what a use of the map does there. */
    public static void opensWith(Runnable open) {
        openOnClient = open;
    }

    /** Whether {@code player} carries a kingdom's map anywhere in their inventory. */
    public static boolean carries(Player player) {
        return item != null && player.getInventory().contains(stack -> stack.is(item));
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            openOnClient.run();
        }
        return InteractionResult.SUCCESS;
    }
}
