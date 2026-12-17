package com.devscafe.citymustgrow.client.market;

import com.devscafe.citymustgrow.client.market.MarketBrowser.Category;
import com.devscafe.citymustgrow.client.market.MarketBrowser.Sort;
import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.MarketClose;
import com.devscafe.citymustgrow.protocol.MarketOffer.Good;
import com.devscafe.citymustgrow.protocol.MarketOffer.Interest;
import com.devscafe.citymustgrow.protocol.MarketOffer.Mood;
import com.devscafe.citymustgrow.protocol.MarketOffer;
import com.devscafe.citymustgrow.protocol.MarketOrder;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.ScrollList;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/**
 * A village market: every good with the village's stock, what the player carries, today's price
 * and why, and a sell and a buy button. What the village asks for (its works, its food) is
 * flagged with how many it wants: selling it earns more reputation. A click sells or buys one
 * stack; with shift, everything the player carries or {@link MarketOrder#MAX_STACKS} stacks. Tabs,
 * a search box and a sort button pick what is listed ({@link MarketBrowser}, R4.11); hovering a
 * good explains its price: base price, stock, the stock the village aims at and what its needs add
 * to it (R4.8). The screen only asks: the server trades and answers with the market as it now
 * stands ({@link #update}). Built with the UI kit (docs/decisions/ui-kit.md).
 */
public final class MarketScreen extends KitScreen {

    private static final int ROW = 24;
    private static final int STOCK = 64;
    private static final int PRICE = 56;
    private static final int TRADE = 40;

    private final Consumer<CustomPacketPayload> server;
    private MarketOffer offer;
    private Category category = Category.ALL;
    private Sort sort = Sort.USUAL;
    private String search = "";
    private ScrollList<Good> list;
    private boolean closedByServer;

    public MarketScreen(MarketOffer offer, Consumer<CustomPacketPayload> server) {
        super(Component.literal(offer.village()));
        this.offer = offer;
        this.server = server;
    }

    /** The server's answer to an order: the market as it now stands. */
    public void update(MarketOffer latest) {
        offer = latest;
    }

    @Override
    protected int maxWidth() {
        return 380;
    }

    @Override
    protected int maxHeight() {
        return 270;
    }

    @Override
    protected Widget build(Ui ui) {
        var purse = ui.framed(Frame.PAPER, ui.text(() -> Component.translatable("citymustgrow.market.treasury", offer.treasury())
                .append("   ").append(Component.translatable("citymustgrow.market.purse", offer.purse()))
                .append("   ").append(Component.translatable("citymustgrow.market.reputation", percent(offer.bonus()))),
                Tone.INK).width(Sizing.fill())).width(Sizing.fill());
        var names = Arrays.stream(Category.values())
                .map(each -> (Component) Component.translatable("citymustgrow.market.tab." + each.name().toLowerCase(Locale.ROOT)))
                .toList();
        var tabs = ui.tabs(names, () -> category.ordinal(), chosen -> {
            category = Category.values()[chosen];
            list.scrollTo(0);
        }).width(Sizing.fill());
        var tools = ui.row(ui.input(Component.translatable("citymustgrow.market.search"), search, text -> {
                    search = text;
                    list.scrollTo(0);
                }).width(Sizing.fill()),
                ui.button(() -> Component.translatable("citymustgrow.market.sort." + sort.name().toLowerCase(Locale.ROOT)), () -> {
                    sort = sort.next();
                    list.scrollTo(0);
                }).width(Sizing.fixed(96))).width(Sizing.fill());
        var header = ui.listHeader(ui.gap(ROW - ui.theme().spacing().small()).height(Sizing.fixed(1)),
                ui.muted(Component.translatable("citymustgrow.market.columns.good")).width(Sizing.fill()),
                ui.muted(Component.translatable("citymustgrow.market.columns.stock")).width(Sizing.fixed(STOCK)),
                ui.muted(Component.translatable("citymustgrow.market.columns.price")).width(Sizing.fixed(PRICE)),
                ui.gap(TRADE * 2 + ui.theme().spacing().small()).height(Sizing.fixed(1)));
        list = ui.list(this::visible, ROW, (good, index) -> row(ui, good));
        var goods = ui.stack(list.grow(), ui.text(() -> !visible().isEmpty() ? Component.empty()
                        : Component.translatable(offer.goods().isEmpty() ? "citymustgrow.market.empty" : "citymustgrow.market.nothing_found"),
                Tone.MUTED).padding(6).width(Sizing.fill()).height(Sizing.fill())).grow();
        var notice = ui.text(this::notice, Tone.INK).tone(() -> offer.notice().quantity() > 0 ? Tone.GOOD : Tone.ALARM)
                .width(Sizing.fill());
        return ui.window(ui.header(title()), purse, tabs, tools, ui.column(header, goods).grow().width(Sizing.fill()), notice,
                ui.footer(ui.muted(Component.translatable("citymustgrow.market.hint", MarketOrder.MAX_STACKS)).width(Sizing.fill()),
                        ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    /**
     * One good: its icon, its name and what the village thinks of it, the stock and what the player
     * holds, the price, and the sell and buy buttons. Hovering the good explains its price; hovering
     * a button says what it trades.
     */
    private Widget row(Ui ui, Good good) {
        var name = VillageNames.material(good.item());
        boolean asked = good.interest() != Interest.NONE;
        var mood = asked ? interestLabel(good) : mood(good.mood());
        var title = ui.text(Component.literal(good.featured() ? "\u2605 " : "").append(name), good.featured() ? Tone.TITLE : Tone.INK)
                .width(Sizing.fill());
        var about = ui.column(title).width(Sizing.fill());
        if (mood != null) {
            about.add(ui.text(mood, asked ? interestTone(good.interest()) : tone(good.mood())).width(Sizing.fill()));
        }
        var stock = ui.column(ui.text(Component.translatable("citymustgrow.market.stock", abbreviate(good.stock())), Tone.INK),
                ui.text(Component.translatable("citymustgrow.market.held", abbreviate(good.held())),
                        good.held() > 0 ? Tone.GOOD : Tone.MUTED)).width(Sizing.fixed(STOCK));
        var price = ui.text(Component.translatable("citymustgrow.market.price", price(good.milliPrice())), Tone.INK)
                .width(Sizing.fixed(PRICE));
        var cell = ui.row(ui.item(new ItemStack(VillageNames.item(good.item()))), about, stock, price);
        cell.width(Sizing.fill());
        cell.alignAcross(Align.CENTER);
        cell.tooltipLines(() -> {
            var lines = new ArrayList<Component>(why(good, name));
            if (asked) {
                lines.add(interestTip(good));
            }
            if (good.featured()) {
                lines.add(Component.translatable("citymustgrow.market.featured"));
            }
            return lines;
        });
        var sell = ui.button(Component.translatable("citymustgrow.market.sell"),
                        () -> server.accept(new MarketOrder(good.item(), true, ui.shiftHeld() ? 0 : 1)))
                .enabled(() -> good.held() > 0)
                .tooltipLines(() -> good.held() > 0
                        ? List.of(Component.translatable("citymustgrow.market.sell.tip", good.lot(), name, good.sellValue()),
                                Component.translatable("citymustgrow.market.sell.all", good.held()))
                        : List.of(Component.translatable("citymustgrow.market.sell.none"))).width(Sizing.fixed(TRADE));
        var buy = ui.button(Component.translatable("citymustgrow.market.buy"),
                        () -> server.accept(new MarketOrder(good.item(), false, ui.shiftHeld() ? MarketOrder.MAX_STACKS : 1)))
                .enabled(() -> good.buyLot() > 0)
                .tooltipLines(() -> good.buyLot() > 0
                        ? List.of(Component.translatable("citymustgrow.market.buy.tip", good.buyLot(), name, good.buyCost()),
                                Component.translatable("citymustgrow.market.buy.bulk", MarketOrder.MAX_STACKS))
                        : List.of(Component.translatable("citymustgrow.market.buy.none"))).width(Sizing.fixed(TRADE));
        var row = ui.listRow(cell, sell, buy);
        row.alignAcross(Align.CENTER);
        return row;
    }

    /** What came of the last order, if anything. */
    private Component notice() {
        var notice = offer.notice();
        if (!notice.present()) {
            return Component.empty();
        }
        return notice.quantity() > 0
                ? Component.translatable(notice.key(), notice.quantity(), VillageNames.material(notice.item()), notice.emeralds())
                : Component.translatable(notice.key());
    }

    /** The goods the tab, the search and the sort leave, in order. */
    private List<Good> visible() {
        return MarketBrowser.visible(offer.goods(), category, search, sort, MarketScreen::kind,
                good -> VillageNames.material(good.item()).getString());
    }

    /** What kind of item a good is, for the tabs: food, a block, gear (anything that wears out), or other. */
    static Category kind(Good good) {
        var item = VillageNames.item(good.item());
        var stack = new ItemStack(item);
        if (stack.has(DataComponents.FOOD)) {
            return Category.FOOD;
        }
        if (item instanceof BlockItem) {
            return Category.BLOCKS;
        }
        return stack.isDamageableItem() ? Category.GEAR : Category.OTHER;
    }

    /** The server closed the market (the player walked away, the village is gone). */
    public void closeByServer() {
        closedByServer = true;
        onClose();
    }

    public MarketOffer offer() {
        return offer;
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !offer.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }

    @Override
    public void removed() {
        if (!closedByServer) {
            server.accept(MarketClose.INSTANCE);
        }
    }

    @Override
    public Component getTitle() {
        return title();
    }

    private Component title() {
        if (offer.stall().isEmpty()) {
            return Component.translatable("citymustgrow.market.title", offer.village());
        }
        return Component.translatable("citymustgrow.market.stall", offer.village(), VillageNames.job(offer.stall()));
    }

    /**
     * Why the price is what it is (R4.8): the base price and today's, the stock against the stock the
     * village aims at, what its works and food add to that aim, and what that does to the price.
     */
    static List<Component> why(Good good, Component name) {
        var lines = new ArrayList<Component>();
        lines.add(name.copy().withStyle(ChatFormatting.WHITE));
        lines.add(Component.translatable("citymustgrow.market.why.price", price(good.milliBase()), price(good.milliPrice()))
                .withStyle(ChatFormatting.GRAY));
        if (good.target() > 0) {
            lines.add(Component.translatable("citymustgrow.market.why.stock", abbreviate(good.stock()), abbreviate(good.target()))
                    .withStyle(ChatFormatting.GRAY));
        }
        if (good.target() > good.usualTarget()) {
            lines.add(Component.translatable("citymustgrow.market.why.demand", abbreviate(good.target() - good.usualTarget()))
                    .withStyle(ChatFormatting.GOLD));
        }
        lines.add(Component.translatable("citymustgrow.market.why.mood." + good.mood().name().toLowerCase(Locale.ROOT))
                .withStyle(ChatFormatting.GRAY));
        return lines;
    }

    /** What the village asks for and how much reputation selling it earns: "Works: asks for 22 · rep ×2". */
    private static Component interestLabel(Good good) {
        var times = Reputation.times(good.standingPercent());
        return switch (good.interest()) {
            case BUILDING -> Component.translatable("citymustgrow.market.interest.building", abbreviate(good.wanted()), times);
            case FOOD -> good.wanted() > 0
                    ? Component.translatable("citymustgrow.market.interest.food.asked", abbreviate(good.wanted()), times)
                    : Component.translatable("citymustgrow.market.interest.food", times);
            case RARE -> Component.translatable("citymustgrow.market.interest.rare", times);
            case NONE -> Component.empty();
        };
    }

    private static Component interestTip(Good good) {
        var times = Reputation.times(good.standingPercent());
        return switch (good.interest()) {
            case BUILDING -> Component.translatable("citymustgrow.market.interest.building.tip", good.wanted(), times);
            case FOOD -> Component.translatable("citymustgrow.market.interest.food.tip", times);
            case RARE -> Component.translatable("citymustgrow.market.interest.rare.tip", times);
            case NONE -> Component.empty();
        };
    }

    private static Tone interestTone(Interest interest) {
        return switch (interest) {
            case BUILDING, RARE -> Tone.ACCENT;
            case FOOD -> Tone.GOOD;
            case NONE -> Tone.INK;
        };
    }

    static Component mood(Mood mood) {
        return mood == Mood.USUAL ? null : Component.translatable("citymustgrow.market.mood." + mood.name().toLowerCase(Locale.ROOT));
    }

    /** A mood's tone: dear goods in the accent, scarce ones in alarm, cheap ones in good. */
    static Tone tone(Mood mood) {
        return switch (mood) {
            case WANTED -> Tone.ACCENT;
            case SCARCE -> Tone.ALARM;
            case PLENTY -> Tone.GOOD;
            case USUAL -> Tone.INK;
        };
    }

    /** 170 thousandths → "0.17": prices per unit are often fractions of an emerald. */
    static String price(long milli) {
        var text = String.format(Locale.ROOT, "%.3f", milli / 1000.0);
        return text.contains(".") ? text.replaceAll("0+$", "").replaceAll("\\.$", "") : text;
    }

    /** Basis points → "+2.5%". */
    static String percent(int basisPoints) {
        return String.format(Locale.ROOT, "%+.1f%%", basisPoints / 100.0);
    }

    static String abbreviate(long amount) {
        if (amount < 10_000) {
            return Long.toString(amount);
        }
        if (amount < 1_000_000) {
            return String.format(Locale.ROOT, "%.1fk", amount / 1000.0).replace(".0k", "k");
        }
        return String.format(Locale.ROOT, "%.1fM", amount / 1_000_000.0).replace(".0M", "M");
    }
}
