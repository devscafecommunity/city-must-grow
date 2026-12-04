package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.core.trade.Deal;
import com.devscafe.citymustgrow.core.trade.Deal.Status;
import com.devscafe.citymustgrow.core.trade.Market;
import com.devscafe.citymustgrow.core.trade.TradeGood;
import com.devscafe.citymustgrow.core.village.Village;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The market as a vanilla 9x6 chest screen, so unmodded clients can use it.
 *
 * <p>Anti-dupe by construction: {@link #clicked} never runs vanilla slot logic, so no click type
 * (pickup, shift, drag, swap, throw, clone, double-click) can move a stack, in the display or in
 * the player's inventory, and the cursor stays empty. Clicks on goods are read as orders and
 * settled by the {@link com.devscafe.citymustgrow.core.app.MarketService}; the player's items
 * change only by the exact quantities of the resulting deal. Vanilla then re-sends every slot the
 * client predicted wrongly. The display container belongs to nobody, so closing the screen or
 * disconnecting has nothing to return or drop.
 */
final class MarketMenu extends ChestMenu {

    static final int BULK_STACKS = 10;

    /** A click as the client sends it. */
    private record Click(ClickType type, int button) {
    }

    /** What a click on a good asks for: buy or sell, and how many stacks (0 = everything held). */
    private record Order(boolean selling, int stacks) {
    }

    private static final Map<Click, Order> ORDERS = Map.of(
            new Click(ClickType.PICKUP, 0), new Order(true, 1),
            new Click(ClickType.QUICK_MOVE, 0), new Order(true, 0),
            new Click(ClickType.PICKUP, 1), new Order(false, 1),
            new Click(ClickType.QUICK_MOVE, 1), new Order(false, BULK_STACKS));

    private static final Map<Status, String> REFUSALS = new EnumMap<>(Map.of(
            Status.NOT_TRADED_HERE, "This village does not trade that",
            Status.NOTHING_OFFERED, "Nothing to trade: none in your inventory, or no room for more",
            Status.WAREHOUSE_BUSY, "The village warehouse is in use, try again in a moment",
            Status.VILLAGE_CANNOT_PAY, "The village cannot pay for that now",
            Status.OUT_OF_STOCK, "The village has none to spare",
            Status.CANNOT_AFFORD, "You cannot afford that",
            Status.UNTRUSTED, "You stole from this village: it will not buy from you until you buy from it again"));

    private final ServerPlayer player;
    private final MarketSession session;
    private final Predicate<Player> inReach;
    private final SimpleContainer display;
    private final PlayerPurse purse;
    private List<TradeGood> goods = List.of();
    private int page;

    private MarketMenu(int containerId, Inventory inventory, SimpleContainer display, ServerPlayer player,
                       MarketSession session, Predicate<Player> inReach) {
        super(MenuType.GENERIC_9x6, containerId, inventory, display, MarketView.ROWS);
        this.player = player;
        this.session = session;
        this.inReach = inReach;
        this.display = display;
        this.purse = new PlayerPurse(player);
        render();
    }

    static MarketMenu create(int containerId, Inventory inventory, ServerPlayer player, MarketSession session,
                             Predicate<Player> inReach) {
        return new MarketMenu(containerId, inventory, new SimpleContainer(MarketView.SIZE), player, session, inReach);
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player clicker) {
        if (slotId == MarketView.PREVIOUS || slotId == MarketView.NEXT) {
            turnPage(slotId == MarketView.NEXT ? 1 : -1);
            return;
        }
        var order = ORDERS.get(new Click(clickType, button));
        if (order != null && slotId >= 0 && slotId < MarketView.GOODS_PER_PAGE) {
            goodAt(slotId).ifPresent(good -> trade(good, order));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player clicker, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, Slot slot) {
        return false;
    }

    @Override
    public boolean canDragTo(Slot slot) {
        return false;
    }

    @Override
    public boolean stillValid(Player clicker) {
        return inReach.test(clicker) && session.village().isPresent();
    }

    private void turnPage(int step) {
        int pages = Math.max(1, (goods.size() + MarketView.GOODS_PER_PAGE - 1) / MarketView.GOODS_PER_PAGE);
        page = Math.clamp(page + step, 0, pages - 1);
        render();
    }

    private Optional<TradeGood> goodAt(int slot) {
        int index = page * MarketView.GOODS_PER_PAGE + slot;
        return index < goods.size() ? Optional.of(goods.get(index)) : Optional.empty();
    }

    private void trade(TradeGood good, Order order) {
        var village = session.village();
        var item = Goods.item(good.item());
        if (village.isEmpty() || item.isEmpty()) {
            return;
        }
        long stacks = (long) order.stacks() * item.get().getDefaultMaxStackSize();
        var deal = order.selling() ? sell(village.get(), item.get(), stacks) : buy(village.get(), item.get(), stacks);
        player.displayClientMessage(message(deal, item.get(), order.selling()), true);
        render();
    }

    private Deal sell(Village village, Item item, long stacks) {
        long held = purse.count(item);
        long offered = stacks == 0 ? held : Math.min(stacks, held);
        var deal = session.service().sell(village, session.trader(), Goods.id(item), offered);
        if (deal.done()) {
            purse.take(item, deal.quantity());
            purse.give(Items.EMERALD, deal.emeralds());
        }
        return deal;
    }

    private Deal buy(Village village, Item item, long stacks) {
        long wanted = Math.min(stacks, purse.room(item));
        var deal = session.service().buy(village, session.trader(), Goods.id(item), wanted, purse.count(Items.EMERALD));
        if (deal.done()) {
            purse.take(Items.EMERALD, deal.emeralds());
            purse.give(item, deal.quantity());
        }
        return deal;
    }

    private static Component message(Deal deal, Item item, boolean selling) {
        if (!deal.done()) {
            return Component.literal(REFUSALS.get(deal.status()));
        }
        return Component.literal((selling ? "Sold " : "Bought ") + deal.quantity() + " ")
                .append(new ItemStack(item).getHoverName())
                .append(" for " + deal.emeralds() + " emeralds");
    }

    /** Redraws the display from the village's current stock and prices. */
    private void render() {
        var village = session.village();
        if (village.isEmpty()) {
            return;
        }
        var market = session.service().market();
        goods = market.prices().goods().stream().filter(good -> Goods.item(good.item()).isPresent()).toList();
        int from = Math.min(page * MarketView.GOODS_PER_PAGE, goods.size());
        int to = Math.min(from + MarketView.GOODS_PER_PAGE, goods.size());
        var lines = goods.subList(from, to).stream()
                .map(good -> line(village.get(), good))
                .toList();
        long treasury = village.get().stockpile().amount(Market.CURRENCY);
        int bonus = session.service().bonusBasisPoints(village.get(), session.trader());
        var stacks = MarketView.render(lines, from > 0, to < goods.size(), treasury, bonus);
        for (int slot = 0; slot < stacks.size(); slot++) {
            display.setItem(slot, stacks.get(slot));
        }
    }

    private MarketView.Line line(Village village, TradeGood good) {
        var item = Goods.item(good.item()).orElseThrow();
        var quote = session.service().quote(village, session.trader(), good.item(), item.getDefaultMaxStackSize()).orElseThrow();
        return new MarketView.Line(item, quote);
    }
}
