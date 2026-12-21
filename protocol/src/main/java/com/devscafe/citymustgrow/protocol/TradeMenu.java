package com.devscafe.citymustgrow.protocol;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.Merchant;

/**
 * A villager's trades as the vanilla merchant menu has them (its slots, offers and level), under a
 * menu type of the mod's own, so the client opens them in the kit's trade screen and not in the
 * vanilla one (decision missoes §1: the card has the trades). Everything else is vanilla: the
 * offers come with {@code ClientboundMerchantOffersPacket}, a pick is a
 * {@code ServerboundSelectTradePacket}. Part of the wire contract: changing it bumps
 * {@link ProtocolVersion}.
 */
public final class TradeMenu extends MerchantMenu {

    public static final ResourceKey<MenuType<?>> KEY = ResourceKey.create(Registries.MENU,
            Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "trade"));

    private static MenuType<TradeMenu> type;

    /** The client's side: a stand-in merchant, filled by the offers the server sends. */
    public TradeMenu(int containerId, Inventory inventory) {
        super(containerId, inventory);
    }

    /** The server's side, over {@code trader}. */
    public TradeMenu(int containerId, Inventory inventory, Merchant trader) {
        super(containerId, inventory, trader);
    }

    @Override
    public MenuType<?> getType() {
        return type();
    }

    /** Each loader builds the menu type from {@code TradeMenu::new}, registers it under {@link #KEY} and binds it here. */
    public static void bind(MenuType<TradeMenu> registered) {
        type = registered;
    }

    public static MenuType<TradeMenu> type() {
        return Objects.requireNonNull(type, "citymustgrow:trade menu is not registered yet");
    }
}
