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
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A village market: every good with the village's stock, what the player carries, today's price
 * and why, and a sell and a buy button. What the village asks for (its works, its food) comes
 * first, highlighted with how many it wants: selling it earns double reputation. A click sells or
 * buys one stack; with shift, everything the player carries or {@link MarketOrder#MAX_STACKS}
 * stacks. Tabs, a search box, a sort button and pages pick what is shown ({@link MarketBrowser},
 * R4.11); hovering a good explains its price: base price, stock, the stock the village aims at and
 * what its needs add to it (R4.8). The screen only asks: the server trades and answers with the
 * market as it now stands ({@link #update}).
 */
public final class MarketScreen extends Screen {

    static final int WIDTH = 360;
    static final int HEIGHT = 262;
    private static final int TABS_Y = 30;
    private static final int TAB_HEIGHT = 16;
    private static final int TOOLS_Y = 50;
    private static final int COLUMNS_Y = 70;
    private static final int HEADER = 82;
    private static final int ROW = 22;
    static final int VISIBLE_ROWS = 7;
    private static final int BUTTON_WIDTH = 44;
    private static final int BUTTON_HEIGHT = 16;
    private static final int SELL_X = 262;
    private static final int BUY_X = 310;
    private static final WidgetSprites BUTTON_SPRITES = new WidgetSprites(Identifier.withDefaultNamespace("widget/button"),
            Identifier.withDefaultNamespace("widget/button_disabled"), Identifier.withDefaultNamespace("widget/button_highlighted"));
    private static final int PANEL = 0xE0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int FEATURED = 0x30FFD866;
    private static final int BUILDING_ROW = 0x38FFD040;
    private static final int BUILDING = 0xFFFFD84A;
    private static final int FOOD_ROW = 0x3850D050;
    private static final int FOOD = 0xFF70E070;
    private static final int RARE_ROW = 0x3850A0FF;
    private static final int RARE = 0xFF7CB8FF;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;
    private static final int GOOD = 0xFF77DD77;
    private static final int BAD = 0xFFFF6666;
    private static final int WANTED = 0xFFFFC040;
    private static final int SCARCE = 0xFFFF9050;
    private static final int PLENTY = 0xFF80C0FF;

    private final Consumer<CustomPacketPayload> server;
    private final Map<Category, Button> tabs = new EnumMap<>(Category.class);
    private MarketOffer offer;
    private Category category = Category.ALL;
    private Sort sort = Sort.USUAL;
    private String search = "";
    private int page;
    private Button sortButton;
    private boolean closedByServer;

    public MarketScreen(MarketOffer offer, Consumer<CustomPacketPayload> server) {
        super(Component.literal(offer.village()));
        this.offer = offer;
        this.server = server;
    }

    /** The server's answer to an order: the market as it now stands. */
    public void update(MarketOffer latest) {
        offer = latest;
        page = Math.clamp(page, 0, pages() - 1);
    }

    @Override
    protected void init() {
        int left = left();
        int top = top();
        tabs.clear();
        int tabWidth = 46;
        for (var each : Category.values()) {
            var tab = addRenderableWidget(Button.builder(Component.empty(), button -> {
                        category = each;
                        page = 0;
                        refreshLabels();
                    })
                    .bounds(left + 4 + each.ordinal() * (tabWidth + 1), top + TABS_Y, tabWidth, TAB_HEIGHT)
                    .build());
            tabs.put(each, tab);
        }
        sortButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
                    sort = sort.next();
                    page = 0;
                    refreshLabels();
                })
                .bounds(left + WIDTH - 74, top + TABS_Y, 70, TAB_HEIGHT)
                .build());
        var searchBox = addRenderableWidget(new EditBox(font, left + 5, top + TOOLS_Y + 1, 160, 14,
                Component.translatable("citymustgrow.market.search")));
        searchBox.setHint(Component.translatable("citymustgrow.market.search").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setValue(search);
        searchBox.setResponder(text -> {
            search = text;
            page = 0;
        });
        addRenderableWidget(Button.builder(Component.literal("<"), button -> page = Math.max(0, page - 1))
                .bounds(left + WIDTH - 96, top + TOOLS_Y, 18, TAB_HEIGHT).build());
        addRenderableWidget(Button.builder(Component.literal(">"), button -> page = Math.min(pages() - 1, page + 1))
                .bounds(left + WIDTH - 22, top + TOOLS_Y, 18, TAB_HEIGHT).build());
        refreshLabels();
    }

    /** The chosen tab in yellow, the sort button saying how it sorts. */
    private void refreshLabels() {
        tabs.forEach((each, tab) -> {
            var label = Component.translatable("citymustgrow.market.tab." + each.name().toLowerCase(Locale.ROOT));
            tab.setMessage(each == category ? label.withStyle(ChatFormatting.YELLOW, ChatFormatting.UNDERLINE) : label);
        });
        if (sortButton != null) {
            sortButton.setMessage(Component.translatable("citymustgrow.market.sort." + sort.name().toLowerCase(Locale.ROOT)));
        }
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

    private List<Good> shown() {
        return MarketBrowser.page(visible(), page, VISIBLE_ROWS);
    }

    private int pages() {
        return MarketBrowser.pages(visible().size(), VISIBLE_ROWS);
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
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = left();
        int top = top();
        graphics.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BORDER);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.drawString(font, title(), left + 6, top + 6, TITLE);
        graphics.drawString(font, Component.translatable("citymustgrow.market.treasury", offer.treasury())
                .append("   ").append(Component.translatable("citymustgrow.market.purse", offer.purse()))
                .append("   ").append(Component.translatable("citymustgrow.market.reputation", percent(offer.bonus()))),
                left + 6, top + 18, TEXT);
        super.render(graphics, mouseX, mouseY, partialTick);
        var visible = visible();
        graphics.drawCenteredString(font, Component.translatable("citymustgrow.market.page", Math.min(page + 1, pages()), pages()),
                left + WIDTH - 50, top + TOOLS_Y + 4, TEXT);
        graphics.drawString(font, Component.translatable("citymustgrow.market.columns.good"), left + 26, top + COLUMNS_Y, MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.market.columns.stock"), left + 132, top + COLUMNS_Y, MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.market.columns.price"), left + 204, top + COLUMNS_Y, MUTED);
        if (visible.isEmpty()) {
            graphics.drawString(font, Component.translatable(offer.goods().isEmpty() ? "citymustgrow.market.empty"
                    : "citymustgrow.market.nothing_found"), left + 26, top + HEADER + 4, MUTED);
        }
        List<Component> tooltip = null;
        var shown = MarketBrowser.page(visible, page, VISIBLE_ROWS);
        for (int row = 0; row < shown.size(); row++) {
            var hovered = row(graphics, shown.get(row), left, top + HEADER + row * ROW, mouseX, mouseY);
            tooltip = hovered != null ? hovered : tooltip;
        }
        footer(graphics, left, top);
        if (tooltip != null) {
            graphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
        }
    }

    /** Draws one good; returns the tooltip lines of what the mouse is over in it, if anything. */
    private List<Component> row(GuiGraphics graphics, Good good, int left, int y, int mouseX, int mouseY) {
        var interest = good.interest();
        boolean asked = interest != Interest.NONE;
        if (asked || good.featured()) {
            graphics.fill(left + 2, y, left + WIDTH - 6, y + ROW - 1, asked ? rowTint(interest) : FEATURED);
        }
        var item = VillageNames.item(good.item());
        if (item != Items.AIR) {
            graphics.renderItem(new ItemStack(item), left + 6, y + 3);
        }
        var name = VillageNames.material(good.item());
        graphics.drawString(font, font.plainSubstrByWidth((good.featured() ? "★ " : "") + name.getString(), 104),
                left + 26, y + 2, good.featured() ? TITLE : TEXT);
        var mood = asked ? interestLabel(good) : mood(good.mood());
        if (mood != null) {
            graphics.drawString(font, font.plainSubstrByWidth(mood.getString(), 104), left + 26, y + 12,
                    asked ? interestColor(interest) : color(good.mood()));
        }
        graphics.drawString(font, Component.translatable("citymustgrow.market.stock", abbreviate(good.stock())),
                left + 132, y + 2, TEXT);
        graphics.drawString(font, Component.translatable("citymustgrow.market.held", abbreviate(good.held())),
                left + 132, y + 12, good.held() > 0 ? GOOD : MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.market.price", price(good.milliPrice())),
                left + 204, y + 7, TEXT);
        boolean canSell = good.held() > 0;
        boolean canBuy = good.buyLot() > 0;
        button(graphics, Component.translatable("citymustgrow.market.sell"), left + SELL_X, y + 3, canSell, mouseX, mouseY);
        button(graphics, Component.translatable("citymustgrow.market.buy"), left + BUY_X, y + 3, canBuy, mouseX, mouseY);
        if (inside(mouseX, mouseY, left + SELL_X, y + 3, BUTTON_WIDTH, BUTTON_HEIGHT)) {
            return canSell
                    ? List.of(Component.translatable("citymustgrow.market.sell.tip", good.lot(), name, good.sellValue()),
                            Component.translatable("citymustgrow.market.sell.all", good.held()))
                    : List.of(Component.translatable("citymustgrow.market.sell.none"));
        }
        if (inside(mouseX, mouseY, left + BUY_X, y + 3, BUTTON_WIDTH, BUTTON_HEIGHT)) {
            return canBuy
                    ? List.of(Component.translatable("citymustgrow.market.buy.tip", good.buyLot(), name, good.buyCost()),
                            Component.translatable("citymustgrow.market.buy.bulk", MarketOrder.MAX_STACKS))
                    : List.of(Component.translatable("citymustgrow.market.buy.none"));
        }
        if (inside(mouseX, mouseY, left + 2, y, SELL_X - 4, ROW)) {
            var lines = new ArrayList<Component>(why(good, name));
            if (asked) {
                lines.add(interestTip(good));
            }
            if (good.featured()) {
                lines.add(Component.translatable("citymustgrow.market.featured"));
            }
            return lines;
        }
        return null;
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

    private static int rowTint(Interest interest) {
        return switch (interest) {
            case BUILDING -> BUILDING_ROW;
            case FOOD -> FOOD_ROW;
            case RARE -> RARE_ROW;
            case NONE -> FEATURED;
        };
    }

    private static int interestColor(Interest interest) {
        return switch (interest) {
            case BUILDING -> BUILDING;
            case FOOD -> FOOD;
            case RARE -> RARE;
            case NONE -> TEXT;
        };
    }

    /** A sell or buy button, drawn with vanilla's button sprites (one per row, cheaper than a widget each). */
    private void button(GuiGraphics graphics, Component label, int x, int y, boolean enabled, int mouseX, int mouseY) {
        boolean hover = enabled && inside(mouseX, mouseY, x, y, BUTTON_WIDTH, BUTTON_HEIGHT);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, BUTTON_SPRITES.get(enabled, hover), x, y, BUTTON_WIDTH, BUTTON_HEIGHT);
        graphics.drawCenteredString(font, label, x + BUTTON_WIDTH / 2, y + 4, enabled ? TEXT : MUTED);
    }

    private void footer(GuiGraphics graphics, int left, int top) {
        var notice = offer.notice();
        if (notice.present()) {
            boolean done = notice.quantity() > 0;
            var text = done
                    ? Component.translatable(notice.key(), notice.quantity(), VillageNames.material(notice.item()), notice.emeralds())
                    : Component.translatable(notice.key());
            graphics.drawString(font, text, left + 6, top + HEIGHT - 24, done ? GOOD : BAD);
        }
        graphics.drawString(font, Component.translatable("citymustgrow.market.hint", MarketOrder.MAX_STACKS),
                left + 6, top + HEIGHT - 12, MUTED);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            int left = left();
            int top = top();
            var shown = shown();
            for (int row = 0; row < shown.size(); row++) {
                var good = shown.get(row);
                int y = top + HEADER + row * ROW + 3;
                if (inside(event.x(), event.y(), left + SELL_X, y, BUTTON_WIDTH, BUTTON_HEIGHT) && good.held() > 0) {
                    order(new MarketOrder(good.item(), true, event.hasShiftDown() ? 0 : 1));
                    return true;
                }
                if (inside(event.x(), event.y(), left + BUY_X, y, BUTTON_WIDTH, BUTTON_HEIGHT) && good.buyLot() > 0) {
                    order(new MarketOrder(good.item(), false, event.hasShiftDown() ? MarketOrder.MAX_STACKS : 1));
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        page = Math.clamp(page - (long) Math.signum(vertical), 0, pages() - 1);
        return true;
    }

    private void order(MarketOrder order) {
        if (minecraft != null) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        }
        server.accept(order);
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

    private int left() {
        return (width - WIDTH) / 2;
    }

    private int top() {
        return (height - HEIGHT) / 2;
    }

    private static boolean inside(double x, double y, int left, int top, int width, int height) {
        return x >= left && x < left + width && y >= top && y < top + height;
    }

    static Component mood(Mood mood) {
        return mood == Mood.USUAL ? null : Component.translatable("citymustgrow.market.mood." + mood.name().toLowerCase(Locale.ROOT));
    }

    private static int color(Mood mood) {
        return switch (mood) {
            case WANTED -> WANTED;
            case SCARCE -> SCARCE;
            case PLENTY -> PLENTY;
            case USUAL -> TEXT;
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
