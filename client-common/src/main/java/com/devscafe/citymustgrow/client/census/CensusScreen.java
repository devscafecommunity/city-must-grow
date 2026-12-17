package com.devscafe.citymustgrow.client.census;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.CensusPanel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The census of a village, asked from its book at the board (decision villagers-oficios-e-governacao
 * §5): its people one by one, filtered by job, by the hurt and by those with no bed of their own,
 * or by name. Only information: clicking a person whose body is near points them out in the world
 * ({@link com.devscafe.citymustgrow.client.village.Highlight}), without commanding them.
 */
public final class CensusScreen extends Screen {

    private static final int WIDTH = 340;
    private static final int HEIGHT = 230;
    private static final int ROW = 11;
    private static final int LIST_TOP = 66;
    /** Rows that fit in the list. */
    static final int ROWS = 13;
    private static final int PANEL = 0xD0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;
    private static final int ALARM = 0xFFFF7070;
    private static final int GOOD = 0xFF77DD77;
    private static final int HOVER = 0x40FFFFFF;
    /** The job filter's "everyone". */
    static final String ANY = "*";

    private final CensusPanel panel;
    private final IntConsumer pointOut;
    private final List<String> jobs;
    private String job = ANY;
    private boolean hurtOnly;
    private boolean homelessOnly;
    private String search = "";
    private int scroll;
    private Button jobButton;
    private Button hurtButton;
    private Button homelessButton;

    /** {@code pointOut}: points the entity of that id out in the world. */
    public CensusScreen(CensusPanel panel, IntConsumer pointOut) {
        super(Component.translatable("citymustgrow.census.title", panel.village()));
        this.panel = panel;
        this.pointOut = pointOut;
        this.jobs = jobs(panel);
    }

    /** The jobs in the village to filter by: everyone first, then each job by id, no job ("") last. */
    static List<String> jobs(CensusPanel panel) {
        var found = new ArrayList<String>();
        found.add(ANY);
        panel.people().stream().map(CensusPanel.Person::job).filter(job -> !job.isEmpty()).distinct().sorted().forEach(found::add);
        if (panel.people().stream().anyMatch(person -> person.job().isEmpty())) {
            found.add("");
        }
        return List.copyOf(found);
    }

    /** The people the filters let through, in the census's order (by name). */
    static List<CensusPanel.Person> shown(CensusPanel panel, String job, boolean hurtOnly, boolean homelessOnly, String search) {
        var needle = search.trim().toLowerCase(Locale.ROOT);
        return panel.people().stream()
                .filter(person -> job.equals(ANY) || person.job().equals(job))
                .filter(person -> !hurtOnly || person.hurt())
                .filter(person -> !homelessOnly || person.loaded() && !person.serving() && !person.home())
                .filter(person -> needle.isEmpty() || person.name().toLowerCase(Locale.ROOT).contains(needle))
                .toList();
    }

    public List<CensusPanel.Person> shown() {
        return shown(panel, job, hurtOnly, homelessOnly, search);
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        jobButton = addRenderableWidget(Button.builder(jobLabel(), button -> {
                    job = jobs.get((jobs.indexOf(job) + 1) % jobs.size());
                    scroll = 0;
                    button.setMessage(jobLabel());
                })
                .bounds(left + 6, top + 40, 110, 16).build());
        hurtButton = addRenderableWidget(Button.builder(toggle("citymustgrow.census.hurt", hurtOnly), button -> {
                    hurtOnly = !hurtOnly;
                    scroll = 0;
                    button.setMessage(toggle("citymustgrow.census.hurt", hurtOnly));
                })
                .bounds(left + 118, top + 40, 64, 16).build());
        homelessButton = addRenderableWidget(Button.builder(toggle("citymustgrow.census.homeless", homelessOnly), button -> {
                    homelessOnly = !homelessOnly;
                    scroll = 0;
                    button.setMessage(toggle("citymustgrow.census.homeless", homelessOnly));
                })
                .bounds(left + 184, top + 40, 64, 16).build());
        var box = new EditBox(font, left + 252, top + 40, WIDTH - 258, 16, Component.translatable("citymustgrow.census.search"));
        box.setHint(Component.translatable("citymustgrow.census.search"));
        box.setValue(search);
        box.setResponder(text -> {
            search = text;
            scroll = 0;
        });
        addRenderableWidget(box);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(left + WIDTH - 66, top + HEIGHT - 20, 60, 16).build());
    }

    private Component jobLabel() {
        return Component.translatable("citymustgrow.census.job", job.equals(ANY) ? Component.translatable("citymustgrow.census.everyone")
                : job.isEmpty() ? Component.translatable("citymustgrow.census.no_job") : VillageNames.job(job));
    }

    private static Component toggle(String key, boolean on) {
        return Component.translatable(on ? "citymustgrow.census.on" : "citymustgrow.census.off", Component.translatable(key));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        graphics.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BORDER);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.drawString(font, title, left + 6, top + 6, TITLE);
        graphics.drawString(font, Component.translatable("citymustgrow.census.summary", panel.people().size(), panel.beds(),
                panel.freeBeds(), panel.foodDays()), left + 6, top + 17, TEXT);
        graphics.drawString(font, Component.translatable("citymustgrow.census.jobs", panel.jobSites(), panel.employed()),
                left + 6, top + 28, panel.employed() < panel.jobSites() ? GOOD : TEXT);
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = left + 6;
        int y = top + LIST_TOP;
        graphics.drawString(font, Component.translatable("citymustgrow.census.column.name"), x, y - 9, MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.census.column.job"), x + 110, y - 9, MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.census.column.doing"), x + 200, y - 9, MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.census.column.health"), x + 290, y - 9, MUTED);
        var shown = shown();
        if (shown.isEmpty()) {
            graphics.drawString(font, Component.translatable("citymustgrow.census.nobody"), x, y + 2, MUTED);
        }
        for (int i = 0; i < Math.min(ROWS, shown.size() - scroll); i++) {
            var person = shown.get(scroll + i);
            int rowY = y + i * ROW;
            if (person.loaded() && mouseX >= x && mouseX < left + WIDTH - 6 && mouseY >= rowY - 1 && mouseY < rowY + ROW - 1) {
                graphics.fill(x - 2, rowY - 1, left + WIDTH - 4, rowY + ROW - 1, HOVER);
                graphics.setTooltipForNextFrame(font, Component.translatable("citymustgrow.census.point_out"), mouseX, mouseY);
            }
            int color = person.loaded() ? TEXT : MUTED;
            graphics.drawString(font, clip(Component.literal(person.name()), 106), x, rowY, color);
            graphics.drawString(font, clip(job(person), 88), x + 110, rowY, color);
            graphics.drawString(font, clip(doing(person), 88), x + 200, rowY, person.loaded() && !person.home() && !person.serving()
                    ? ALARM : color);
            graphics.drawString(font, person.loaded() ? person.health() + "%" : "—", x + 290, rowY,
                    person.hurt() ? ALARM : color);
        }
        if (shown.size() > ROWS) {
            graphics.drawString(font, Component.translatable("citymustgrow.census.more", scroll + 1,
                    Math.min(shown.size(), scroll + ROWS), shown.size()), x, top + HEIGHT - 16, MUTED);
        }
    }

    /** The job, with its level, or child, or none. */
    static Component job(CensusPanel.Person person) {
        if (person.child()) {
            return Component.translatable("citymustgrow.census.child");
        }
        if (person.job().isEmpty()) {
            return Component.translatable("citymustgrow.census.no_job");
        }
        return person.level() > 0
                ? Component.translatable("citymustgrow.census.job_level", VillageNames.job(person.job()), person.level())
                : VillageNames.job(person.job());
    }

    /** What they are at, and whether they have a bed; "away" for one whose body is not near. */
    static Component doing(CensusPanel.Person person) {
        if (!person.loaded()) {
            return Component.translatable("citymustgrow.census.away");
        }
        var activity = Component.translatableWithFallback("citymustgrow.villager.activity." + person.activity(), person.activity());
        return person.home() || person.serving() ? activity
                : Component.translatable("citymustgrow.census.homeless_doing", activity);
    }

    private net.minecraft.util.FormattedCharSequence clip(Component text, int most) {
        var lines = font.split(text, most);
        return lines.isEmpty() ? net.minecraft.util.FormattedCharSequence.EMPTY : lines.get(0);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int most = Math.max(0, shown().size() - ROWS);
        scroll = (int) Math.max(0, Math.min(most, scroll - Math.signum(vertical)));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        int row = (int) Math.floor((event.y() - (top + LIST_TOP - 1)) / ROW);
        if (event.x() >= left + 4 && event.x() < left + WIDTH - 4 && row >= 0 && row < ROWS) {
            var shown = shown();
            if (scroll + row < shown.size() && shown.get(scroll + row).loaded()) {
                pointOut(shown.get(scroll + row));
                return true;
            }
        }
        return false;
    }

    /** Points the person out in the world and closes, so the player can look. */
    public void pointOut(CensusPanel.Person person) {
        pointOut.accept(person.entity());
        onClose();
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !panel.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
