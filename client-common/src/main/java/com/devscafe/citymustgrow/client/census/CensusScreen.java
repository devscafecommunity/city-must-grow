package com.devscafe.citymustgrow.client.census;

import com.devscafe.citymustgrow.client.figure.Figures;
import com.devscafe.citymustgrow.client.figure.Picked;
import com.devscafe.citymustgrow.client.figure.Stages;
import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.CensusPanel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.ScrollList;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import net.minecraft.network.chat.Component;

/**
 * The census of a village, asked from its book at the board (decision villagers-oficios-e-governacao
 * §5): its people one by one, filtered by job, by the hurt and by those with no bed of their own,
 * or by name. Clicking a person puts them on the stage beside the list, whole and in 3D with what they
 * wear and ride (decision ui-kit §figuras); one whose body is near may be pointed out in the world from
 * there ({@link com.devscafe.citymustgrow.client.village.Highlight}), without commanding them. Only
 * information. Built with the UI kit (docs/decisions/ui-kit.md).
 */
public final class CensusScreen extends KitScreen {

    private static final int ROW = 13;
    /** A person's face in their row, pixels a side. */
    static final int FACE = 10;
    private static final int JOB = 72;
    private static final int DOING = 62;
    private static final int HEALTH = 30;
    /** The stage beside the list, pixels wide. */
    static final int STAGE = 100;
    /** The job filter's "everyone". */
    static final String ANY = "*";

    private final CensusPanel panel;
    private final IntConsumer pointOut;
    private final List<String> jobs;
    private String job = ANY;
    private boolean hurtOnly;
    private boolean homelessOnly;
    private String search = "";
    private ScrollList<CensusPanel.Person> list;
    /** Who is on the stage: known by their face's body (or census id) and name. */
    private final Picked<CensusPanel.Person> picked = new Picked<>(person -> List.of(person.face().who(), person.name()));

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

    /** Who is on the stage now, if anyone is shown. */
    public java.util.Optional<CensusPanel.Person> onStage() {
        return picked.in(shown());
    }

    /** Puts {@code person} on the stage, as a click on their row does. */
    public void pick(CensusPanel.Person person) {
        picked.pick(person);
    }

    @Override
    protected int maxWidth() {
        return 440;
    }

    @Override
    protected int maxHeight() {
        return 260;
    }

    @Override
    protected Widget build(Ui ui) {
        var summary = ui.framed(Frame.PAPER,
                ui.text(Component.translatable("citymustgrow.census.summary", panel.people().size(), panel.beds(),
                        panel.freeBeds(), panel.foodDays())).width(Sizing.fill()),
                ui.text(Component.translatable("citymustgrow.census.jobs", panel.jobSites(), panel.employed()),
                        panel.employed() < panel.jobSites() ? Tone.GOOD : Tone.INK).width(Sizing.fill()));
        var filters = ui.row(
                ui.button(this::jobLabel, () -> {
                    job = jobs.get((jobs.indexOf(job) + 1) % jobs.size());
                    list.scrollTo(0);
                }).width(Sizing.fixed(112)),
                ui.check(Component.translatable("citymustgrow.census.hurt"), () -> hurtOnly, on -> {
                    hurtOnly = on;
                    list.scrollTo(0);
                }),
                ui.check(Component.translatable("citymustgrow.census.homeless"), () -> homelessOnly, on -> {
                    homelessOnly = on;
                    list.scrollTo(0);
                }),
                ui.input(Component.translatable("citymustgrow.census.search"), search, text -> {
                    search = text;
                    list.scrollTo(0);
                }).width(Sizing.fill())).width(Sizing.fill());
        var header = ui.listHeader(ui.gap(FACE), ui.muted(Component.translatable("citymustgrow.census.column.name")).width(Sizing.fill()),
                ui.muted(Component.translatable("citymustgrow.census.column.job")).width(Sizing.fixed(JOB)),
                ui.muted(Component.translatable("citymustgrow.census.column.doing")).width(Sizing.fixed(DOING)),
                ui.muted(Component.translatable("citymustgrow.census.column.health")).width(Sizing.fixed(HEALTH)))
                .width(Sizing.fill());
        list = ui.list(this::shown, ROW, (person, index) -> row(ui, person))
                .selected(person -> picked.is(person, shown()))
                .onPick(picked::pick);
        // "Nobody" over the list while the filters let nobody through.
        var people = ui.stack(list.grow(), ui.text(() -> shown().isEmpty() ? Component.translatable("citymustgrow.census.nobody")
                : Component.empty(), Tone.MUTED).padding(6).width(Sizing.fill()).height(Sizing.fill())).grow();
        var left = ui.column(summary, filters, ui.column(header, people).grow()).gap(ui.theme().spacing().medium()).grow();
        var stage = Stages.of(ui, () -> onStage().flatMap(person -> Figures.of(person.entity(), person.face(), person.gear())),
                () -> onStage().map(person -> Component.literal(person.name())).orElse(Component.empty()),
                () -> onStage().map(CensusScreen::job).orElse(Component.empty()));
        stage.width(Sizing.fixed(STAGE));
        return ui.window(ui.header(title), ui.row(left, stage).alignAcross(com.devscafe.citymustgrow.ui.layout.Align.STRETCH).grow(),
                ui.footer(pointOut(ui), ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    /** The button that points the one on the stage out, when their body is near. */
    private Widget pointOut(Ui ui) {
        return ui.button(Component.translatable("citymustgrow.census.point_out.button"), () -> onStage()
                        .filter(CensusPanel.Person::loaded).ifPresent(this::pointOut))
                .enabled(() -> onStage().filter(CensusPanel.Person::loaded).isPresent())
                .tooltip(() -> onStage().filter(CensusPanel.Person::loaded).isPresent()
                        ? Component.translatable("citymustgrow.census.point_out") : Component.translatable("citymustgrow.census.away"));
    }

    private Widget row(Ui ui, CensusPanel.Person person) {
        var tone = person.loaded() ? Tone.INK : Tone.MUTED;
        var row = ui.listRow(face(ui, person.face(), FACE), ui.text(Component.literal(person.name()), tone).width(Sizing.fill()),
                ui.text(job(person), tone).width(Sizing.fixed(JOB)),
                ui.text(doing(person), person.loaded() && !person.home() && !person.serving() ? Tone.ALARM : tone)
                        .width(Sizing.fixed(DOING)),
                ui.text(Component.literal(person.loaded() ? person.health() + "%" : "\u2014"), person.hurt() ? Tone.ALARM : tone)
                        .width(Sizing.fixed(HEALTH)));
        return row;
    }

    /** Someone's face, as they look in the world; nothing for no face. */
    public static Widget face(Ui ui, com.devscafe.citymustgrow.protocol.Face face, int size) {
        var skin = face.shown() ? java.util.Optional.of(com.devscafe.citymustgrow.client.actor.PeopleSkins.of(face))
                : java.util.Optional.<net.minecraft.resources.Identifier>empty();
        return ui.portrait(() -> skin, size);
    }

    private Component jobLabel() {
        return Component.translatable("citymustgrow.census.job", job.equals(ANY) ? Component.translatable("citymustgrow.census.everyone")
                : job.isEmpty() ? Component.translatable("citymustgrow.census.no_job") : VillageNames.job(job));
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
}
