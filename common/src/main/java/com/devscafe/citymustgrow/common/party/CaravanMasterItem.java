package com.devscafe.citymustgrow.common.party;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * The caravan master (decision mestre-da-caravana, «Mestre da caravana»): a roll of paper bound to
 * an iron sword, the muster of the player's party. Used, it opens the party screen: the client asks
 * the server for the party, the server sends it. Carried, it lets the player take beaten bandits
 * prisoner. Crafted from a paper and an iron sword.
 */
public final class CaravanMasterItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "caravan_master");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);

    private static Item item;
    /** What a use does on the client (asks for the party); the client sets it, a server has none. */
    private static volatile Runnable openOnClient = () -> {
    };

    private CaravanMasterItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new CaravanMasterItem(new Item.Properties().setId(KEY).stacksTo(1));
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the caravan master item is not registered yet");
        }
        return item;
    }

    /** Whether the item is registered (a plain unit test has none). */
    public static boolean registered() {
        return item != null;
    }

    /** The client tells what a use of the item does there. */
    public static void opensWith(Runnable open) {
        openOnClient = open;
    }

    /** Whether {@code player} carries a caravan master anywhere in their inventory. */
    public static boolean carried(Player player) {
        if (item == null) {
            return false;
        }
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(item)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) {
            openOnClient.run();
        }
        return InteractionResult.SUCCESS;
    }
}
