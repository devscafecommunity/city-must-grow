package com.devscafe.citymustgrow.protocol;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.Item;

/**
 * Client to server: what the player typed in the search box of the village chest they have open.
 * Names are in the player's own language, which the server does not know, so the client sends the
 * items whose name matches and the server shows the goods among them. Only a wish: it changes what
 * is shown, never the stock.
 *
 * @param filtered false when the box is empty: everything is shown
 * @param items    the items that match, at most {@link #MAX_ITEMS}
 */
public record VillageChestSearch(boolean filtered, List<Item> items) implements CustomPacketPayload {

    /** The most items one search carries (a serverbound payload holds 32 KiB). */
    public static final int MAX_ITEMS = 8_192;
    /** The longest text the search box takes. */
    public static final int MAX_TEXT = 32;

    public static final VillageChestSearch EVERYTHING = new VillageChestSearch(false, List.of());

    public static final Type<VillageChestSearch> TYPE = new Type<>(ProtocolVersion.channel("village_chest_search"));

    public static final StreamCodec<RegistryFriendlyByteBuf, VillageChestSearch> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, VillageChestSearch::filtered,
            ByteBufCodecs.registry(Registries.ITEM).apply(ByteBufCodecs.list(MAX_ITEMS)), VillageChestSearch::items,
            VillageChestSearch::new);

    public VillageChestSearch {
        items = List.copyOf(items.size() > MAX_ITEMS ? items.subList(0, MAX_ITEMS) : items);
    }

    @Override
    public Type<VillageChestSearch> type() {
        return TYPE;
    }
}
