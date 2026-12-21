package com.devscafe.citymustgrow.common.commerce;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * A horse deed (decision comercios §2): the paper a horse changes hands by. The horse dealer sells
 * written ones (a horse, its grade and its numbers on it, read before buying) and blank ones; used,
 * a written deed brings its horse, tamed, saddled and the user's; a blank one used on one's own horse
 * before a dealer takes the horse in, to be sold back ({@link HorseDeeds}).
 */
public final class HorseDeedItem extends Item {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "horse_deed");
    public static final ResourceKey<Item> KEY = ResourceKey.create(Registries.ITEM, ID);
    private static final int STACK = 16;

    private static Item item;

    private HorseDeedItem(Properties properties) {
        super(properties);
    }

    /** A new item, for the loader to register under {@link #KEY}. */
    public static Item create() {
        return new HorseDeedItem(new Item.Properties().setId(KEY).stacksTo(STACK));
    }

    /** The registered item; loaders bind it once registered. */
    public static void bind(Item registered) {
        item = registered;
    }

    public static Item get() {
        if (item == null) {
            throw new IllegalStateException("the horse deed item is not registered yet");
        }
        return item;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer owner) {
            return HorseDeeds.release(owner, hand);
        }
        return HorseDeeds.read(player.getItemInHand(hand)).isPresent() ? InteractionResult.SUCCESS : InteractionResult.PASS;
    }
}
