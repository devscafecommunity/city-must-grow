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
 * The village book: what a village is, has, needs and fears, in six tabs. Read-only: the player
 * consults it (no buttons that change the village), the village keeps deciding for itself.
 */
public final class VillageBookScreen extends Screen {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 196;
    private static final int TAB_HEIGHT = 18;
    private static final int LINE = 11;
    private static final int PANEL = 0xD0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;
    private static final int ALARM = 0xFFFF5555;
    private static final int GOOD = 0xFF77DD77;
    private static final int ITEMS_PER_ROW = 9;
    private static final int SLOT = 18;

    enum Tab { OVERVIEW, WORK, STORE, WORKS, DEFENSE, NEIGHBOURS }

    private final VillageBook book;
    private Tab tab = Tab.OVERVIEW;

    public VillageBookScreen(VillageBook book) {
        super(Component.literal(book.name()));
        this.book = book;
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        int tabWidth = WIDTH / Tab.values().length;
        for (var each : Tab.values()) {
            addRenderableWidget(Button.builder(Component.translatable("citymustgrow.book.tab." + each.name().toLowerCase(Locale.ROOT)),
                            button -> tab = each)
                    .bounds(left + each.ordinal() * tabWidth, top + 16, tabWidth - 1, TAB_HEIGHT)
                    .build());
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        graphics.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BORDER);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.drawString(font, Component.translatable("citymustgrow.book.title", book.name(), book.day()),
                left + 6, top + 5, TITLE);
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = left + 8;
        int y = top + 16 + TAB_HEIGHT + 8;
        switch (tab) {
            case OVERVIEW -> overview(graphics, x, y);
            case WORK -> lines(graphics, x, y, book.jobs().isEmpty()
                    ? List.of(muted("citymustgrow.book.work.none"))
                    : book.jobs().stream().map(job -> line(Component.translatable("citymustgrow.book.count",
                            VillageNames.job(job.id()), job.amount()), TEXT)).toList());
            case STORE -> store(graphics, x, y, mouseX, mouseY);
            case WORKS -> works(graphics, x, y);
            case DEFENSE -> defense(graphics, x, y);
            case NEIGHBOURS -> lines(graphics, x, y, book.neighbours().isEmpty()
                    ? List.of(muted("citymustgrow.book.neighbours.none"))
                    : book.neighbours().stream().map(neighbour -> line(Component.translatable(
                            neighbour.road() ? "citymustgrow.book.neighbour.road" : "citymustgrow.book.neighbour",
                            neighbour.name(), neighbour.distance(), neighbour.affinity()), TEXT)).toList());
        }
    }

    private void overview(GuiGraphics graphics, int x, int y) {
        var lines = new ArrayList<Line>();
        lines.add(line(Component.translatable("citymustgrow.book.people", book.population(), book.homes()), TEXT));
        lines.add(line(Component.translatable("citymustgrow.book.treasury", book.treasury()), TEXT));
        lines.add(line(Component.translatable("citymustgrow.book.guards", book.defense().guards()), TEXT));
        lines.add(book.defense().alarm()
                ? line(Component.translatable("citymustgrow.hud.alarm", book.defense().threats()), ALARM)
                : line(Component.translatable("citymustgrow.book.calm"), GOOD));
        lines.add(book.building().isEmpty()
                ? muted("citymustgrow.book.building.none")
                : line(Component.translatable("citymustgrow.hud.building", VillageNames.building(book.building()),
                        book.progress()), TEXT));
        lines.add(line(Component.translatable("citymustgrow.book.caravans", book.caravans()), TEXT));
        lines(graphics, x, y, lines);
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

    private void works(GuiGraphics graphics, int x, int y) {
        var lines = new ArrayList<Line>();
        lines.add(book.building().isEmpty()
                ? muted("citymustgrow.book.building.none")
                : line(Component.translatable("citymustgrow.hud.building", VillageNames.building(book.building()),
                        book.progress()), TEXT));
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
        lines(graphics, x, y, lines);
    }

    private void defense(GuiGraphics graphics, int x, int y) {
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
        lines(graphics, x, y, lines);
    }

    private void lines(GuiGraphics graphics, int x, int y, List<Line> lines) {
        for (int i = 0; i < lines.size(); i++) {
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

    private record Line(Component text, int color) {
    }
}
