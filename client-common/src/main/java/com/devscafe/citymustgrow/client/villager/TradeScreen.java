package com.devscafe.citymustgrow.client.villager;

import com.devscafe.citymustgrow.protocol.TradeMenu;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.KitContainerScreen;
import com.devscafe.citymustgrow.ui.widget.ScrollList;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundSelectTradePacket;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;

/**
 * A villager's trades in the kit's theme (decision missoes §1), over the vanilla merchant menu: the
 * offers in a list on the left, a pick fills the payment slots as vanilla's does; on the right the
 * trader's name and level, the experience to the next level, the payment and result slots with the
 * arrow between them (crossed out when the trade is used up until the trader restocks), and the
 * inventory. The trading itself is vanilla's, on the server.
 */
public final class TradeScreen extends KitContainerScreen<TradeMenu> {

    /** The window, as the vanilla merchant menu lays out its slots. */
    static final int WIDTH = 276;
    static final int ROW = 20;
    private static final Rect OFFERS = new Rect(4, 4, 92, 158);
    private static final Rect TITLE = new Rect(100, 5, 172, 10);
    private static final Rect EXPERIENCE = new Rect(136, 17, 102, 7);
    private static final Rect ARROW = new Rect(184, 38, 32, 12);
    /** Where a row's first and second costs end, from the list's left, and its result begins, from its right. */
    private static final int COST_A_END = 22;
    private static final int COST_B_END = 40;
    private static final int RESULT_FROM_RIGHT = 32;

    private int chosen;
    private ScrollList<Integer> offers;

    public TradeScreen(TradeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = WIDTH;
        this.inventoryLabelX = 107;
    }

    @Override
    protected boolean writesTitle() {
        return false;
    }

    @Override
    protected List<Region> regions(Ui ui) {
        offers = ui.list(() -> IntStream.range(0, menu.getOffers().size()).boxed().toList(), ROW,
                (index, row) -> row(ui, index)).selected(index -> index == chosen).onPick(this::choose);
        offers.width(Sizing.fill()).grow();
        Box list = ui.column(ui.text(Component.translatable("merchant.trades"), Tone.TITLE).centered().width(Sizing.fill()), offers)
                .gap(2);
        var name = ui.text(this::heading, Tone.TITLE).centered();
        var experience = ui.gauge(this::experience, () -> Tone.GOOD)
                .tooltip(() -> Component.translatable("citymustgrow.trade.experience", menu.getTraderXp()));
        var arrow = ui.text(() -> Component.literal(chosenOffer().filter(MerchantOffer::isOutOfStock).isPresent() ? "✕" : "→"),
                Tone.INK).tone(() -> chosenOffer().filter(MerchantOffer::isOutOfStock).isPresent() ? Tone.ALARM : Tone.INK).centered();
        var regions = new java.util.ArrayList<Region>(List.of(new Region(OFFERS, list), new Region(TITLE, name),
                new Region(ARROW, arrow)));
        if (menu.showProgressBar() && menu.getTraderLevel() < 5) {
            regions.add(new Region(EXPERIENCE, experience));
        }
        return regions;
    }

    /** A row of the list: what the trader asks, the arrow and what they give. */
    private Widget row(Ui ui, int index) {
        var offer = menu.getOffers().get(index);
        var costA = ui.item(offer::getCostA).count(() -> count(offer.getCostA()));
        var costB = ui.item(offer::getCostB).count(() -> count(offer.getCostB()));
        var result = ui.item(offer::getResult).count(() -> count(offer.getResult()));
        var arrow = ui.text(Component.literal(offer.isOutOfStock() ? "✕" : "→"), offer.isOutOfStock() ? Tone.ALARM : Tone.INK);
        return ui.listRow(costA, costB, arrow.centered().width(Sizing.fill()), result).width(Sizing.fill());
    }

    private static String count(ItemStack stack) {
        return stack.getCount() > 1 ? Integer.toString(stack.getCount()) : null;
    }

    /** Picks the offer: vanilla's own steps (the payment moved into the slots, the server told). */
    public void choose(int index) {
        chosen = index;
        menu.setSelectionHint(index);
        menu.tryMoveItems(index);
        if (minecraft != null && minecraft.getConnection() != null) {
            minecraft.getConnection().send(new ServerboundSelectTradePacket(index));
        }
    }

    /** The offer picked, if the list still has it. */
    public Optional<MerchantOffer> chosenOffer() {
        var all = menu.getOffers();
        return chosen >= 0 && chosen < all.size() ? Optional.of(all.get(chosen)) : Optional.empty();
    }

    private Component heading() {
        int level = menu.getTraderLevel();
        return level > 0 && level <= 5 && menu.showProgressBar()
                ? Component.translatable("merchant.title", title, Component.translatable("merchant.level." + level)) : title;
    }

    /** How far the trader is on their way to the next level, 0 to 1 (vanilla's thresholds). */
    double experience() {
        return progress(menu.getTraderLevel(), menu.getTraderXp());
    }

    static double progress(int level, int xp) {
        if (!VillagerData.canLevelUp(level)) {
            return 1;
        }
        int from = VillagerData.getMinXpPerLevel(level);
        int to = VillagerData.getMaxXpPerLevel(level);
        return Math.clamp((xp - from) / (double) Math.max(1, to - from), 0, 1);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        hovered(mouseX, mouseY).ifPresent(stack -> graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY));
        if (chosenOffer().filter(MerchantOffer::isOutOfStock).isPresent() && menu.canRestock()
                && isHovering(ARROW.x(), ARROW.y(), ARROW.width(), ARROW.height(), mouseX, mouseY)) {
            graphics.setTooltipForNextFrame(font, Component.translatable("merchant.deprecated"), mouseX, mouseY);
        }
    }

    /** The item of the list's row under the pointer: the cost, the second cost or the result. */
    private Optional<ItemStack> hovered(double x, double y) {
        if (offers == null) {
            return Optional.empty();
        }
        var row = offers.rowAt(x, y);
        if (row.isEmpty() || row.getAsInt() >= menu.getOffers().size()) {
            return Optional.empty();
        }
        var offer = menu.getOffers().get(row.getAsInt());
        var box = offers.bounds();
        double along = x - box.x();
        var stack = along < COST_B_END ? (along < COST_A_END ? offer.getCostA() : offer.getCostB())
                : along > box.width() - RESULT_FROM_RIGHT ? offer.getResult() : ItemStack.EMPTY;
        return stack.isEmpty() ? Optional.empty() : Optional.of(stack);
    }
}
