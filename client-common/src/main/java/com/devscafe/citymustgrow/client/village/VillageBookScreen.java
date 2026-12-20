package com.devscafe.citymustgrow.client.village;

import com.devscafe.citymustgrow.protocol.VillageBook;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.TreeView;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The village book, read at its board or lectern (or with the book key on its land): what a village is, has,
 * needs and fears, in nine tabs. The first are the village's progress (its level and what the next
 * asks, the needs that press, the tree of buildings, the works); the rest its day-to-day. Read-only:
 * the player consults it (no buttons that change the village), the village keeps deciding for
 * itself. It has a button for the village's census, and, opened at a board of a village with no
 * market of its own, one for the market there ({@link VillageBook#market}). Built with the UI kit
 * (docs/decisions/ui-kit.md); its tree is laid out as the game lays out its advancements.
 */
public final class VillageBookScreen extends KitScreen {

    private static final int ITEMS_PER_ROW = 9;
    private static final int SLOT = 22;

    /** The book's tabs, in order. */
    public enum Tab { OVERVIEW, NEEDS, TREE, WORKS, STORE, CHRONICLE, WORK, DEFENSE, NEIGHBOURS }

    private final VillageBook book;
    private final Runnable askMarket;
    private final Runnable askCensus;
    private final Runnable askQuests;
    private Tab tab = Tab.OVERVIEW;

    public VillageBookScreen(VillageBook book) {
        this(book, () -> { }, () -> { }, () -> { });
    }

    /**
     * {@code askMarket}: asks the server for the market at the board the book was opened at;
     * {@code askCensus}: for the census of the village, from there; {@code askQuests}: for what the
     * village offers to do, its board's missions (decision missoes).
     */
    public VillageBookScreen(VillageBook book, Runnable askMarket, Runnable askCensus, Runnable askQuests) {
        super(Component.literal(book.name()));
        this.book = book;
        this.askMarket = askMarket;
        this.askCensus = askCensus;
        this.askQuests = askQuests;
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

    /** Opens a tab (client tests). */
    public void show(Tab chosen) {
        tab = chosen;
        rebuild();
    }

    @Override
    protected int maxWidth() {
        return 360;
    }

    @Override
    protected int maxHeight() {
        return 250;
    }

    @Override
    protected Widget build(Ui ui) {
        var title = ui.framed(Frame.PLANK, ui.text(Component.translatable("citymustgrow.book.title", book.name(), book.day()),
                Tone.ON_WOOD).width(Sizing.fill())).width(Sizing.fill());
        var top = ui.row(title, ui.button(Component.translatable("citymustgrow.book.quests"), askQuests::run),
                ui.button(Component.translatable("citymustgrow.book.census"), this::askCensus)).width(Sizing.fill());
        if (book.market()) {
            top.add(ui.button(Component.translatable("citymustgrow.book.market"), this::askMarket));
        }
        var names = java.util.Arrays.stream(Tab.values())
                .map(each -> (Component) Component.translatable("citymustgrow.book.tab." + each.name().toLowerCase(Locale.ROOT)))
                .toList();
        var tabs = ui.tabs(names, () -> tab.ordinal(), chosen -> show(Tab.values()[chosen])).width(Sizing.fill());
        return ui.window(top, tabs, page(ui).grow(),
                ui.footer(ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    /** What the chosen tab shows. */
    private Widget page(Ui ui) {
        return switch (tab) {
            case OVERVIEW -> lines(ui, overview(book));
            case NEEDS -> lines(ui, needs(book));
            case TREE -> book.tree().isEmpty() ? lines(ui, List.of(muted("citymustgrow.book.tree.none")))
                    : ui.tree(treeColumns(book), treeEntries(book)).focus(reachedColumn(book));
            case WORKS -> lines(ui, works(book));
            case STORE -> store(ui);
            case CHRONICLE -> book.days().isEmpty() ? lines(ui, chronicle(book)) : prose(ui);
            case WORK -> lines(ui, work(book));
            case DEFENSE -> lines(ui, defense(book));
            case NEIGHBOURS -> lines(ui, neighbours(book));
        };
    }

    /** Lines on a scrolled sheet; one cut short shows the whole of it when hovered. */
    private static Widget lines(Ui ui, List<Line> lines) {
        return ui.list(() -> lines, ui.lineHeight() + 1, (line, index) -> {
            var text = ui.text(line.text(), line.tone()).width(Sizing.fill());
            return ui.listRow(text).tooltipLines(() -> ui.font().width(line.text()) > text.bounds().width()
                    ? List.of(line.text()) : List.of());
        });
    }

    /** The largest stocks as item icons with their amounts, nine a row; hovering one names it. */
    private Widget store(Ui ui) {
        var stock = book.stock().stream().filter(count -> VillageNames.item(count.id()) != Items.AIR).toList();
        if (stock.isEmpty()) {
            return lines(ui, List.of(muted("citymustgrow.book.store.empty")));
        }
        var rows = new ArrayList<List<VillageBook.Count>>();
        for (int i = 0; i < stock.size(); i += ITEMS_PER_ROW) {
            rows.add(stock.subList(i, Math.min(stock.size(), i + ITEMS_PER_ROW)));
        }
        return ui.list(() -> rows, SLOT, (row, index) -> {
            var line = ui.row();
            for (var count : row) {
                var stack = new ItemStack(VillageNames.item(count.id()));
                line.add(ui.item(stack).count(() -> abbreviate(count.amount()))
                        .tooltip(Component.translatable("citymustgrow.book.count", VillageNames.material(count.id()), count.amount()))
                        .size(SLOT, SLOT));
            }
            return ui.listRow(line);
        });
    }

    /** The tone each condition is told in (decision historia-das-vilas §4); one not listed is plain ink. */
    private static final java.util.Map<String, Tone> CONDITION_TONES = java.util.Map.of(
            "in_crisis", Tone.ALARM,
            "declining", Tone.ALARM,
            "diminished", Tone.ACCENT,
            "flourishing", Tone.GOOD);

    /** How the village fares, and, if it fell, the level it once stood at. */
    static Line condition(VillageBook book) {
        var condition = Component.translatable("citymustgrow.condition." + book.fortune().condition());
        var text = book.fallen()
                ? Component.translatable("citymustgrow.book.condition.fallen", condition, VillageNames.level(book.fortune().peak()))
                : Component.translatable("citymustgrow.book.condition", condition);
        return line(text, CONDITION_TONES.getOrDefault(book.fortune().condition(), Tone.INK));
    }

    /** The village at a glance, then what its next level asks: what is met, and how far the rest is. */
    static List<Line> overview(VillageBook book) {
        var lines = new ArrayList<Line>();
        lines.add(line(Component.translatable("citymustgrow.book.level", VillageNames.level(book.level()), book.level()), Tone.TITLE));
        if (book.fortune().known()) {
            lines.add(condition(book));
        }
        if (book.kingdom().exists()) {
            lines.add(line(book.kingdom().seat()
                    ? Component.translatable("citymustgrow.book.kingdom.seat", book.kingdom().villages())
                    : Component.translatable("citymustgrow.book.kingdom", book.kingdom().capital()), Tone.INK));
        }
        lines.add(line(Component.translatable("citymustgrow.book.prosperity", book.prosperity()), Tone.INK));
        lines.add(line(Component.translatable("citymustgrow.book.people", book.population(), book.homes()), Tone.INK));
        lines.add(line(Component.translatable("citymustgrow.book.treasury", book.treasury()), Tone.INK));
        lines.add(book.defense().alarm()
                ? line(Component.translatable("citymustgrow.hud.alarm", book.defense().threats()), Tone.ALARM)
                : line(Component.translatable("citymustgrow.book.guards", book.defense().guards()), Tone.INK));
        lines.add(book.building().isEmpty()
                ? muted("citymustgrow.book.building.none")
                : line(Component.translatable(book.demolishing() ? "citymustgrow.book.demolishing" : "citymustgrow.hud.building",
                        VillageNames.building(book.building()), book.progress()), Tone.INK));
        if (!book.canRise()) {
            lines.add(muted("citymustgrow.book.goals.top"));
            return lines;
        }
        lines.add(line(Component.translatable("citymustgrow.book.goals", VillageNames.level(book.level() + 1),
                book.level() + 1), Tone.TITLE));
        for (var goal : book.goals()) {
            var what = goal.counted()
                    ? Component.translatable("citymustgrow.book.goal.counted", VillageNames.metric(goal.metric()),
                            goal.have(), goal.want())
                    : Component.literal(goal.text());
            lines.add(line(Component.translatable(goal.met() ? "citymustgrow.book.goal.met" : "citymustgrow.book.goal.missing",
                    what), goal.met() ? Tone.GOOD : Tone.INK));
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
        lines.add(line(Component.translatable("citymustgrow.book.pressures"), Tone.TITLE));
        for (var pressure : book.pressures()) {
            var need = VillageNames.need(pressure.need());
            var works = Component.empty();
            for (int i = 0; i < pressure.works().size(); i++) {
                works.append(i == 0 ? "" : ", ").append(VillageNames.work(pressure.works().get(i)));
            }
            if (pressure.answered()) {
                lines.add(line(Component.translatable(
                        pressure.saving() ? "citymustgrow.book.pressure.saving" : "citymustgrow.book.pressure",
                        need, pressure.pressure(), VillageNames.building(pressure.answer())), Tone.INK));
                if (!pressure.works().isEmpty()) {
                    lines.add(line(Component.translatable("citymustgrow.book.pressure.also", works), Tone.INK));
                }
            } else if (!pressure.works().isEmpty()) {
                lines.add(line(Component.translatable("citymustgrow.book.pressure", need, pressure.pressure(), works), Tone.INK));
            } else {
                lines.add(line(Component.translatable("citymustgrow.book.pressure.unanswered", need, pressure.pressure()), Tone.MUTED));
            }
        }
        return lines;
    }

    /** The levels of the tree, each a column: its number over its name, greyed until it is reached. */
    static List<TreeView.Column> treeColumns(VillageBook book) {
        return levels(book).stream().map(level -> new TreeView.Column(
                Component.translatable("citymustgrow.book.tree.column", level), VillageNames.level(level),
                level <= book.level())).toList();
    }

    private static List<Integer> levels(VillageBook book) {
        return book.tree().stream().map(VillageBook.Branch::level).distinct().sorted().toList();
    }

    /** The column of the village's own level, to look at first. */
    static int reachedColumn(VillageBook book) {
        var levels = levels(book);
        int column = 0;
        for (int i = 0; i < levels.size(); i++) {
            if (levels.get(i) <= book.level()) {
                column = i;
            }
        }
        return column;
    }

    /**
     * Each building a node in its level's column, linked to the one it is improved from: done once
     * one stands (how many over its icon), open where the village has reached its level, locked
     * where it has not. Hovering it says what it is, how many stand, what it grows from and why it
     * cannot be built yet.
     */
    static List<TreeView.Entry> treeEntries(VillageBook book) {
        var levels = levels(book);
        var entries = new ArrayList<TreeView.Entry>();
        for (var branch : book.tree()) {
            var state = branch.standing() > 0 ? TreeView.State.DONE
                    : branch.level() <= book.level() ? TreeView.State.OPEN : TreeView.State.LOCKED;
            var name = VillageNames.building(branch.building());
            var tooltip = new ArrayList<Component>();
            tooltip.add(branch.standing() > 0 ? Component.translatable("citymustgrow.book.tree.standing", name, branch.standing())
                    : name);
            if (!branch.from().isEmpty()) {
                tooltip.add(Component.translatable("citymustgrow.book.tree.from", VillageNames.building(branch.from())));
            }
            tooltip.add(switch (state) {
                case DONE -> Component.translatable("citymustgrow.book.tree.state.done");
                case OPEN -> Component.translatable("citymustgrow.book.tree.state.open");
                case LOCKED -> Component.translatable("citymustgrow.book.tree.state.locked", VillageNames.level(branch.level()),
                        branch.level());
            });
            var building = branch.building();
            entries.add(new TreeView.Entry(building, levels.indexOf(branch.level()),
                    branch.from().isEmpty() ? Optional.empty() : Optional.of(branch.from()), () -> BuildingIcons.stack(building),
                    state, branch.standing() > 0 ? Optional.of(Integer.toString(branch.standing())) : Optional.empty(), tooltip));
        }
        return entries;
    }

    static List<Line> works(VillageBook book) {
        var lines = new ArrayList<Line>();
        lines.add(book.building().isEmpty()
                ? muted("citymustgrow.book.building.none")
                : line(Component.translatable(book.demolishing() ? "citymustgrow.book.demolishing" : "citymustgrow.hud.building",
                        VillageNames.building(book.building()), book.progress()), Tone.INK));
        lines.add(line(Component.translatable("citymustgrow.book.needs"), Tone.TITLE));
        if (book.needs().isEmpty()) {
            lines.add(muted("citymustgrow.book.needs.none"));
        }
        book.needs().forEach(need -> lines.add(line(Component.literal(" • ").append(VillageNames.building(need)), Tone.INK)));
        if (!book.wanted().isEmpty()) {
            lines.add(line(Component.translatable("citymustgrow.book.wanted"), Tone.TITLE));
            book.wanted().forEach(want -> lines.add(line(Component.literal(" • ").append(Component.translatable(
                    "citymustgrow.book.count", VillageNames.material(want.id()), want.amount())), Tone.INK)));
        }
        return lines;
    }

    /** Room the prose leaves on a sheet: the sheet's inset both sides, the row's padding and the scroll bar. */
    private static final int PROSE_MARGIN = 30;
    private int proseWidth = -1;
    private List<Line> proseRows = List.of();

    /** The chronicle told in prose, the latest page first, wrapped to the sheet's width (rewrapped if it changes). */
    private Widget prose(Ui ui) {
        var sheet = new java.util.concurrent.atomic.AtomicReference<com.devscafe.citymustgrow.ui.widget.ScrollList<Line>>();
        var list = ui.list(() -> {
            int width = sheet.get() == null || sheet.get().bounds().width() <= PROSE_MARGIN ? 0
                    : sheet.get().bounds().width() - PROSE_MARGIN;
            if (width != proseWidth) {
                proseWidth = width;
                proseRows = width == 0 ? List.of() : prose(book.days(), ChronicleProse.Words.game(), width, ui.font()::width);
            }
            return proseRows;
        }, ui.lineHeight() + 1, (line, index) -> ui.listRow(ui.text(line.text(), line.tone()).width(Sizing.fill())));
        sheet.set(list);
        return list;
    }

    /** The voice each page's words are inked in: an abandoned village's pages are faded. */
    private static final java.util.Map<String, Tone> PAGE_TONES = java.util.Map.of("abandoned", Tone.MUTED);

    /** The pages, latest first: each its heading, its words wrapped to {@code width}, and a blank line after. */
    static List<Line> prose(List<com.devscafe.citymustgrow.protocol.ChroniclePage> pages, ChronicleProse.Words words, int width,
                            java.util.function.ToIntFunction<String> measure) {
        var rows = new ArrayList<Line>();
        for (var page : pages.reversed()) {
            rows.add(line(Component.literal(ChronicleProse.heading(words, page)), Tone.TITLE));
            var ink = PAGE_TONES.getOrDefault(page.tone(), Tone.INK);
            ChronicleProse.wrap(ChronicleProse.text(words, page), width, measure)
                    .forEach(text -> rows.add(line(Component.literal(text), ink)));
            rows.add(line(Component.empty(), Tone.INK));
        }
        return List.copyOf(rows);
    }

    /** What happened to the village, latest first. */
    static List<Line> chronicle(VillageBook book) {
        if (book.chronicle().isEmpty()) {
            return List.of(muted("citymustgrow.book.chronicle.none"));
        }
        return book.chronicle().stream()
                .map(event -> line(Component.translatable("citymustgrow.book.event", event.day(),
                        VillageNames.event(event.key(), event.amount())), Tone.INK))
                .toList();
    }

    static List<Line> defense(VillageBook book) {
        var defense = book.defense();
        var lines = new ArrayList<Line>();
        lines.add(defense.alarm()
                ? line(Component.translatable("citymustgrow.hud.alarm", defense.threats()), Tone.ALARM)
                : line(Component.translatable("citymustgrow.book.calm"), Tone.GOOD));
        lines.add(line(Component.translatable("citymustgrow.book.guards", defense.guards()), Tone.INK));
        if (defense.borrowed() > 0) {
            lines.add(line(Component.translatable("citymustgrow.book.borrowed", defense.borrowed()), Tone.INK));
        }
        lines.add(line(Component.translatable("citymustgrow.book.threats", defense.threats()),
                defense.threats() > 0 ? Tone.ALARM : Tone.INK));
        lines.add(line(Component.translatable("citymustgrow.book.shelters", defense.shelters()), Tone.INK));
        lines.add(defense.townHall()
                ? line(Component.translatable("citymustgrow.book.town_hall.yes"), Tone.GOOD)
                : muted("citymustgrow.book.town_hall.no"));
        lines.add(line(Component.translatable("citymustgrow.book.caravans", book.caravans()), Tone.INK));
        var lately = defense.lately();
        if (lately.quiet()) {
            lines.add(line(Component.translatable("citymustgrow.book.lately.quiet"), Tone.GOOD));
        } else {
            lines.add(line(Component.translatable("citymustgrow.book.lately.hostiles", lately.hostilesSeen(),
                    lately.hostilesKilled()), Tone.INK));
            lines.add(line(Component.translatable("citymustgrow.book.lately.losses", lately.villagersKilled(),
                    lately.buildingsDamaged()), lately.villagersKilled() + lately.buildingsDamaged() > 0 ? Tone.ALARM : Tone.INK));
        }
        return lines;
    }

    /** Who works at what, how many of each. */
    static List<Line> work(VillageBook book) {
        return book.jobs().isEmpty() ? List.of(muted("citymustgrow.book.work.none"))
                : book.jobs().stream().map(job -> line(Component.translatable("citymustgrow.book.count",
                        VillageNames.job(job.id()), job.amount()), Tone.INK)).toList();
    }

    /** The villages near, how far, and whether a road joins them. */
    static List<Line> neighbours(VillageBook book) {
        return book.neighbours().isEmpty() ? List.of(muted("citymustgrow.book.neighbours.none"))
                : book.neighbours().stream().map(neighbour -> line(Component.translatable(
                        neighbour.road() ? "citymustgrow.book.neighbour.road" : "citymustgrow.book.neighbour",
                        neighbour.name(), neighbour.distance(), neighbour.affinity()), Tone.INK)).toList();
    }

    private static Line line(Component text, Tone tone) {
        return new Line(text, tone);
    }

    private static Line muted(String key) {
        return new Line(Component.translatable(key), Tone.MUTED);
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

    /** A line of a tab and the tone it is written in. */
    record Line(Component text, Tone tone) {
    }
}
