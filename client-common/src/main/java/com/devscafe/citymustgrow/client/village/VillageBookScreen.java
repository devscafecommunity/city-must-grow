package com.devscafe.citymustgrow.client.village;

import com.devscafe.citymustgrow.protocol.VillageBook;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The village book, read at its board or lectern (or with the book key on its land): what a village is, has,
 * needs and fears, in nine tabs over two rows. The first row is the village's progress (its level
 * and what the next asks, the needs that press, the tree of buildings, the works); the second is
 * its day-to-day. Read-only: the player consults it (no buttons that change the village), the
 * village keeps deciding for itself. It has a button for the village's census, and, opened at a
 * board of a village with no market of its own, one for the market there ({@link VillageBook#market}).
 */
public final class VillageBookScreen extends Screen {

    private static final int WIDTH = 320;
    private static final int HEIGHT = 222;
    private static final int TAB_HEIGHT = 18;
    private static final int BUTTON = 56;
    private static final int TAB_ROWS = 2;
    private static final int LINE = 11;
    /** Lines of text that fit under the tabs. */
    static final int MOST_LINES = 14;
    private static final int PANEL = 0xD0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;
    private static final int ALARM = 0xFFFF5555;
    private static final int GOOD = 0xFF77DD77;
    private static final int ITEMS_PER_ROW = 9;
    private static final int SLOT = 18;

    /** The first four are the top row. */
    enum Tab { OVERVIEW, NEEDS, TREE, WORKS, STORE, CHRONICLE, WORK, DEFENSE, NEIGHBOURS }

    private static final int TOP_ROW = 4;

    private final VillageBook book;
    private final Runnable askMarket;
    private final Runnable askCensus;
    private Tab tab = Tab.OVERVIEW;

    public VillageBookScreen(VillageBook book) {
        this(book, () -> { }, () -> { });
    }

    /**
     * {@code askMarket}: asks the server for the market at the board the book was opened at;
     * {@code askCensus}: for the census of the village, from there.
     */
    public VillageBookScreen(VillageBook book, Runnable askMarket, Runnable askCensus) {
        super(Component.literal(book.name()));
        this.book = book;
        this.askMarket = askMarket;
        this.askCensus = askCensus;
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        for (var each : Tab.values()) {
            boolean upper = each.ordinal() < TOP_ROW;
            int inRow = upper ? TOP_ROW : Tab.values().length - TOP_ROW;
            int column = upper ? each.ordinal() : each.ordinal() - TOP_ROW;
            int tabWidth = WIDTH / inRow;
            addRenderableWidget(Button.builder(Component.translatable("citymustgrow.book.tab." + each.name().toLowerCase(Locale.ROOT)),
                            button -> tab = each)
                    .bounds(left + column * tabWidth, top + 16 + (upper ? 0 : TAB_HEIGHT + 1), tabWidth - 1, TAB_HEIGHT)
                    .build());
        }
        if (book.market()) {
            addRenderableWidget(Button.builder(Component.translatable("citymustgrow.book.market"), button -> askMarket())
                    .bounds(left + WIDTH - BUTTON - 2, top + 2, BUTTON, 13)
                    .build());
        }
        addRenderableWidget(Button.builder(Component.translatable("citymustgrow.book.census"), button -> askCensus())
                .bounds(left + WIDTH - buttons() * (BUTTON + 2), top + 2, BUTTON, 13)
                .build());
    }

    /** How many buttons sit by the title. */
    private int buttons() {
        return book.market() ? 2 : 1;
    }

    /** Asks the server for the village's census (the Census button). */
    public void askCensus() {
        askCensus.run();
    }

    /** Whether the market can be asked for from here: the book was opened at a board of a village with no merchant. */
    public boolean marketHere() {
        return book.market();
    }

    /** Asks the server for the market at the board (the Market button). */
    public void askMarket() {
        if (book.market()) {
            askMarket.run();
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        graphics.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BORDER);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        var heading = font.split(Component.translatable("citymustgrow.book.title", book.name(), book.day()),
                WIDTH - 10 - buttons() * (BUTTON + 2));
        if (!heading.isEmpty()) {
            graphics.drawString(font, heading.get(0), left + 6, top + 5, TITLE);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = left + 8;
        int y = top + 16 + TAB_ROWS * (TAB_HEIGHT + 1) + 6;
        switch (tab) {
            case OVERVIEW -> lines(graphics, x, y, overview(book));
            case NEEDS -> lines(graphics, x, y, needs(book));
            case TREE -> lines(graphics, x, y, tree(book));
            case WORKS -> lines(graphics, x, y, works(book));
            case STORE -> store(graphics, x, y, mouseX, mouseY);
            case CHRONICLE -> lines(graphics, x, y, chronicle(book));
            case WORK -> lines(graphics, x, y, book.jobs().isEmpty()
                    ? List.of(muted("citymustgrow.book.work.none"))
                    : book.jobs().stream().map(job -> line(Component.translatable("citymustgrow.book.count",
                            VillageNames.job(job.id()), job.amount()), TEXT)).toList());
            case DEFENSE -> lines(graphics, x, y, defense(book));
            case NEIGHBOURS -> lines(graphics, x, y, book.neighbours().isEmpty()
                    ? List.of(muted("citymustgrow.book.neighbours.none"))
                    : book.neighbours().stream().map(neighbour -> line(Component.translatable(
                            neighbour.road() ? "citymustgrow.book.neighbour.road" : "citymustgrow.book.neighbour",
                            neighbour.name(), neighbour.distance(), neighbour.affinity()), TEXT)).toList());
        }
    }

    /** The village at a glance, then what its next level asks: what is met, and how far the rest is. */
    static List<Line> overview(VillageBook book) {
        var lines = new ArrayList<Line>();
        lines.add(line(Component.translatable("citymustgrow.book.level", VillageNames.level(book.level()), book.level()), TITLE));
        if (book.kingdom().exists()) {
            lines.add(line(book.kingdom().seat()
                    ? Component.translatable("citymustgrow.book.kingdom.seat", book.kingdom().villages())
                    : Component.translatable("citymustgrow.book.kingdom", book.kingdom().capital()), TEXT));
        }
        lines.add(line(Component.translatable("citymustgrow.book.prosperity", book.prosperity()), TEXT));
        lines.add(line(Component.translatable("citymustgrow.book.people", book.population(), book.homes()), TEXT));
        lines.add(line(Component.translatable("citymustgrow.book.treasury", book.treasury()), TEXT));
        lines.add(book.defense().alarm()
                ? line(Component.translatable("citymustgrow.hud.alarm", book.defense().threats()), ALARM)
                : line(Component.translatable("citymustgrow.book.guards", book.defense().guards()), TEXT));
        lines.add(book.building().isEmpty()
                ? muted("citymustgrow.book.building.none")
                : line(Component.translatable(book.demolishing() ? "citymustgrow.book.demolishing" : "citymustgrow.hud.building",
                        VillageNames.building(book.building()), book.progress()), TEXT));
        if (!book.canRise()) {
            lines.add(muted("citymustgrow.book.goals.top"));
            return lines;
        }
        lines.add(line(Component.translatable("citymustgrow.book.goals", VillageNames.level(book.level() + 1),
                book.level() + 1), TITLE));
        for (var goal : book.goals()) {
            var what = goal.counted()
                    ? Component.translatable("citymustgrow.book.goal.counted", VillageNames.metric(goal.metric()),
                            goal.have(), goal.want())
                    : Component.literal(goal.text());
            lines.add(line(Component.translatable(goal.met() ? "citymustgrow.book.goal.met" : "citymustgrow.book.goal.missing",
                    what), goal.met() ? GOOD : TEXT));
        }
        return lines;
    }

    /** The needs that press, the most pressing first, each with the building that answers it. */
    static List<Line> needs(VillageBook book) {
        var lines = new ArrayList<Line>();
        if (book.pressures().isEmpty()) {
            lines.add(muted("citymustgrow.book.pressures.none"));
            return lines;
        }
        lines.add(line(Component.translatable("citymustgrow.book.pressures"), TITLE));
        for (var pressure : book.pressures()) {
            var need = VillageNames.need(pressure.need());
            var works = Component.empty();
            for (int i = 0; i < pressure.works().size(); i++) {
                works.append(i == 0 ? "" : ", ").append(VillageNames.work(pressure.works().get(i)));
            }
            if (pressure.answered()) {
                lines.add(line(Component.translatable(
                        pressure.saving() ? "citymustgrow.book.pressure.saving" : "citymustgrow.book.pressure",
                        need, pressure.pressure(), VillageNames.building(pressure.answer())), TEXT));
                if (!pressure.works().isEmpty()) {
                    lines.add(line(Component.translatable("citymustgrow.book.pressure.also", works), TEXT));
                }
            } else if (!pressure.works().isEmpty()) {
                lines.add(line(Component.translatable("citymustgrow.book.pressure", need, pressure.pressure(), works), TEXT));
            } else {
                lines.add(line(Component.translatable("citymustgrow.book.pressure.unanswered", need, pressure.pressure()), MUTED));
            }
        }
        return lines;
    }

    /**
     * The buildings of each level, with how many stand and, for one improved from another where it
     * stands, which; the levels the village has not reached are greyed.
     */
    static List<Line> tree(VillageBook book) {
        var lines = new ArrayList<Line>();
        var levels = book.tree().stream().map(VillageBook.Branch::level).distinct().sorted().toList();
        for (int level : levels) {
            boolean open = level <= book.level();
            lines.add(line(Component.translatable(open ? "citymustgrow.book.tree.open" : "citymustgrow.book.tree.locked",
                    VillageNames.level(level), level), open ? TITLE : MUTED));
            var names = Component.literal("  ");
            boolean first = true;
            for (var branch : book.tree()) {
                if (branch.level() != level) {
                    continue;
                }
                if (!first) {
                    names.append(", ");
                }
                first = false;
                var name = branch.from().isEmpty() ? VillageNames.building(branch.building())
                        : Component.translatable("citymustgrow.book.tree.improved", VillageNames.building(branch.building()),
                                VillageNames.building(branch.from()));
                names.append(branch.standing() > 0
                        ? Component.translatable("citymustgrow.book.tree.standing", name, branch.standing())
                        : name);
            }
            lines.add(line(names, open ? TEXT : MUTED));
        }
        if (lines.isEmpty()) {
            lines.add(muted("citymustgrow.book.tree.none"));
        }
        return lines;
    }

    static List<Line> works(VillageBook book) {
        var lines = new ArrayList<Line>();
        lines.add(book.building().isEmpty()
                ? muted("citymustgrow.book.building.none")
                : line(Component.translatable(book.demolishing() ? "citymustgrow.book.demolishing" : "citymustgrow.hud.building",
                        VillageNames.building(book.building()), book.progress()), TEXT));
        lines.add(line(Component.translatable("citymustgrow.book.needs"), TITLE));
        if (book.needs().isEmpty()) {
            lines.add(muted("citymustgrow.book.needs.none"));
        }
        book.needs().forEach(need -> lines.add(line(Component.literal(" • ").append(VillageNames.building(need)), TEXT)));
        if (!book.wanted().isEmpty()) {
            lines.add(line(Component.translatable("citymustgrow.book.wanted"), TITLE));
            book.wanted().forEach(want -> lines.add(line(Component.literal(" • ").append(Component.translatable(
                    "citymustgrow.book.count", VillageNames.material(want.id()), want.amount())), TEXT)));
        }
        return lines;
    }

    /** What happened to the village, latest first. */
    static List<Line> chronicle(VillageBook book) {
        if (book.chronicle().isEmpty()) {
            return List.of(muted("citymustgrow.book.chronicle.none"));
        }
        return book.chronicle().stream()
                .map(event -> line(Component.translatable("citymustgrow.book.event", event.day(),
                        VillageNames.event(event.key(), event.amount())), TEXT))
                .toList();
    }

    static List<Line> defense(VillageBook book) {
        var defense = book.defense();
        var lines = new ArrayList<Line>();
        lines.add(defense.alarm()
                ? line(Component.translatable("citymustgrow.hud.alarm", defense.threats()), ALARM)
                : line(Component.translatable("citymustgrow.book.calm"), GOOD));
        lines.add(line(Component.translatable("citymustgrow.book.guards", defense.guards()), TEXT));
        if (defense.borrowed() > 0) {
            lines.add(line(Component.translatable("citymustgrow.book.borrowed", defense.borrowed()), TEXT));
        }
        lines.add(line(Component.translatable("citymustgrow.book.threats", defense.threats()),
                defense.threats() > 0 ? ALARM : TEXT));
        lines.add(line(Component.translatable("citymustgrow.book.shelters", defense.shelters()), TEXT));
        lines.add(defense.townHall()
                ? line(Component.translatable("citymustgrow.book.town_hall.yes"), GOOD)
                : muted("citymustgrow.book.town_hall.no"));
        lines.add(line(Component.translatable("citymustgrow.book.caravans", book.caravans()), TEXT));
        var lately = defense.lately();
        if (lately.quiet()) {
            lines.add(line(Component.translatable("citymustgrow.book.lately.quiet"), GOOD));
        } else {
            lines.add(line(Component.translatable("citymustgrow.book.lately.hostiles", lately.hostilesSeen(),
                    lately.hostilesKilled()), TEXT));
            lines.add(line(Component.translatable("citymustgrow.book.lately.losses", lately.villagersKilled(),
                    lately.buildingsDamaged()), lately.villagersKilled() + lately.buildingsDamaged() > 0 ? ALARM : TEXT));
        }
        return lines;
    }

    /** The largest stocks as item icons with their amounts; hovering shows the item's name. */
    private void store(GuiGraphics graphics, int x, int y, int mouseX, int mouseY) {
        if (book.stock().isEmpty()) {
            lines(graphics, x, y, List.of(muted("citymustgrow.book.store.empty")));
            return;
        }
        Component hovered = null;
        for (int i = 0; i < book.stock().size(); i++) {
            var count = book.stock().get(i);
            int slotX = x + (i % ITEMS_PER_ROW) * (SLOT + 12);
            int slotY = y + (i / ITEMS_PER_ROW) * (SLOT + 4);
            var item = VillageNames.item(count.id());
            if (item == Items.AIR) {
                continue;
            }
            var stack = new ItemStack(item);
            graphics.renderItem(stack, slotX, slotY);
            graphics.renderItemDecorations(font, stack, slotX, slotY, abbreviate(count.amount()));
            if (mouseX >= slotX && mouseX < slotX + 16 && mouseY >= slotY && mouseY < slotY + 16) {
                hovered = Component.translatable("citymustgrow.book.count", VillageNames.material(count.id()), count.amount());
            }
        }
        if (hovered != null) {
            graphics.setTooltipForNextFrame(font, hovered, mouseX, mouseY);
        }
    }

    /** As many lines as fit under the tabs; what is left out is the oldest or the least pressing. */
    private void lines(GuiGraphics graphics, int x, int y, List<Line> lines) {
        for (int i = 0; i < Math.min(lines.size(), MOST_LINES); i++) {
            graphics.drawString(font, lines.get(i).text(), x, y + i * LINE, lines.get(i).color());
        }
    }

    private static Line line(Component text, int color) {
        return new Line(text, color);
    }

    private static Line muted(String key) {
        return new Line(Component.translatable(key), MUTED);
    }

    /** 1234 → "1.2k", so stack counts fit under an icon. */
    public static String abbreviate(long amount) {
        if (amount < 1000) {
            return Long.toString(amount);
        }
        if (amount < 1_000_000) {
            return String.format(Locale.ROOT, "%.1fk", amount / 1000.0).replace(".0k", "k");
        }
        return String.format(Locale.ROOT, "%.1fM", amount / 1_000_000.0).replace(".0M", "M");
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    record Line(Component text, int color) {
    }
}
