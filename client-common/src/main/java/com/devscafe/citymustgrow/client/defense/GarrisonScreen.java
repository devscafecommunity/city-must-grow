package com.devscafe.citymustgrow.client.defense;

import com.devscafe.citymustgrow.client.figure.Figures;
import com.devscafe.citymustgrow.client.figure.Picked;
import com.devscafe.citymustgrow.client.figure.Stages;
import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.GarrisonBranch;
import com.devscafe.citymustgrow.protocol.GarrisonPanel;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.widget.ItemIcon;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The garrison of a village, at its strategist's table (decision villagers-oficios-e-governacao §5):
 * how many defend it of how many it may field, how ready they are, each one with their weapon,
 * armor, health and what they were last told, their troop's tier and experience and the branch they
 * are to be upgraded into (decision arvores-de-tropas), and what threatens the village now and lately.
 * The player may choose a soldier's branch. Clicking a soldier puts them on the stage beside the list,
 * whole and in 3D with their arms, armor and horse, and what they were last told (decision ui-kit
 * §figuras); one near may be pointed out in the world from there. Built with the UI kit
 * (docs/decisions/ui-kit.md).
 */
public final class GarrisonScreen extends KitScreen {

    private static final int ROW = 20;
    private static final int HEALTH = 36;
    private static final int BRANCH = 84;
    /** The stage beside the list, pixels wide. */
    static final int STAGE = 104;

    private final GarrisonPanel panel;
    private final IntConsumer pointOut;
    private final Consumer<GarrisonBranch> choose;
    private final Consumer<String> hire;
    /** Who is on the stage: known by their face's body and name. */
    private final Picked<GarrisonPanel.Guard> picked = new Picked<>(guard -> java.util.List.of(guard.face().who(), guard.name()));

    public GarrisonScreen(GarrisonPanel panel, IntConsumer pointOut) {
        this(panel, pointOut, choice -> { });
    }

    /** {@code choose} sends the branch the player chose for a soldier (decision arvores-de-tropas §4). */
    public GarrisonScreen(GarrisonPanel panel, IntConsumer pointOut, Consumer<GarrisonBranch> choose) {
        this(panel, pointOut, choose, archetype -> { });
    }

    /** {@code hire} sends the archetype the player pays emeralds to hire outright (decision muralhas-e-guardas). */
    public GarrisonScreen(GarrisonPanel panel, IntConsumer pointOut, Consumer<GarrisonBranch> choose, Consumer<String> hire) {
        super(Component.translatable("citymustgrow.garrison.title", panel.village()));
        this.panel = panel;
        this.pointOut = pointOut;
        this.choose = choose;
        this.hire = hire;
    }

    public GarrisonPanel panel() {
        return panel;
    }

    /** Who is on the stage now, if the garrison has anyone. */
    public java.util.Optional<GarrisonPanel.Guard> onStage() {
        return picked.in(panel.guards());
    }

    /** Puts {@code guard} on the stage, as a click on their row does. */
    public void pick(GarrisonPanel.Guard guard) {
        picked.pick(guard);
    }

    @Override
    protected int maxWidth() {
        return 440;
    }

    @Override
    protected int maxHeight() {
        return 250;
    }

    @Override
    protected Widget build(Ui ui) {
        int readiness = panel.readiness();
        var lately = panel.lately();
        var summary = ui.framed(Frame.PAPER,
                ui.row(ui.text(Component.translatable("citymustgrow.garrison.serving", panel.serving(), panel.cap(),
                                panel.population(), readiness), readiness >= 75 ? Tone.GOOD : readiness >= 40 ? Tone.INK : Tone.ALARM)
                                .width(Sizing.fill()),
                        ui.gauge(() -> readiness / 100.0, () -> readiness >= 75 ? Tone.GOOD : readiness >= 40 ? Tone.ACCENT : Tone.ALARM)
                                .width(Sizing.fixed(60))),
                ui.row(ui.badge(panel.alarm() ? Component.translatable("citymustgrow.garrison.alarm")
                                : Component.translatable("citymustgrow.garrison.calm"), panel.alarm() ? Tone.ALARM : Tone.GOOD),
                        ui.spacer().height(Sizing.fixed(1)),
                        ui.text(Component.translatable("citymustgrow.garrison.golems", panel.golems()))),
                ui.text(threats(), panel.threats().isEmpty() ? Tone.INK : Tone.ALARM).width(Sizing.fill()),
                ui.text(lately.quiet() ? Component.translatable("citymustgrow.book.lately.quiet")
                        : Component.translatable("citymustgrow.garrison.lately", lately.hostilesSeen(), lately.hostilesKilled(),
                                lately.villagersKilled(), lately.buildingsDamaged()), lately.quiet() ? Tone.MUTED : Tone.INK)
                        .width(Sizing.fill()));
        var header = ui.listHeader(ui.gap(ItemIcon.SIZE), ui.gap(ItemIcon.SIZE),
                ui.muted(Component.translatable("citymustgrow.census.column.name")).width(Sizing.fill()),
                ui.muted(Component.translatable("citymustgrow.garrison.column.branch")).width(Sizing.fixed(BRANCH)),
                ui.muted(Component.translatable("citymustgrow.census.column.health")).width(Sizing.fixed(HEALTH)))
                .width(Sizing.fill());
        Widget guards = panel.guards().isEmpty()
                ? ui.framed(Frame.INSET, ui.muted(Component.translatable("citymustgrow.garrison.none"))).grow()
                : ui.list(panel::guards, ROW, (guard, index) -> row(ui, guard))
                        .selected(guard -> picked.is(guard, panel.guards()))
                        .onPick(picked::pick)
                        .grow();
        var left = ui.column(summary, hireRow(ui), ui.column(header, guards).grow()).gap(ui.theme().spacing().medium()).grow();
        return ui.window(ui.header(title), ui.row(left, stage(ui)).alignAcross(Align.STRETCH).grow(),
                ui.footer(pointOut(ui), ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    /**
     * The troops the player may hire outright for emeralds (decision muralhas-e-guardas): a button
     * per archetype, enabled only while the garrison has room and the player's own purse can pay.
     * Nothing shown when the village offers none (no table wired to it, an old server).
     */
    private Widget hireRow(Ui ui) {
        if (panel.recruits().isEmpty()) {
            return ui.gap(0);
        }
        return ui.row(panel.recruits().stream().map(recruit -> hireButton(ui, recruit)).toArray(Widget[]::new));
    }

    private Widget hireButton(Ui ui, GarrisonPanel.Recruit recruit) {
        var label = Component.translatable("citymustgrow.garrison.hire.button", VillageNames.job(recruit.archetype()), recruit.price());
        return ui.button(label, () -> hire.accept(recruit.archetype()))
                .enabled(() -> hasRoom() && canAfford(recruit.price()))
                .tooltip(Component.translatable("citymustgrow.garrison.hire.tooltip"));
    }

    private boolean hasRoom() {
        return panel.serving() < panel.cap();
    }

    /** Whether the player themself carries enough emeralds: their own purse, never the village's stock. */
    private boolean canAfford(long price) {
        return minecraft != null && minecraft.player != null
                && minecraft.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD) >= price;
    }

    /** The soldier picked, whole on the stage with their troop over them; what they were last told by the pointer. */
    private Widget stage(Ui ui) {
        Widget stage = Stages.of(ui, () -> onStage().flatMap(guard -> Figures.of(guard.entity(), guard.face(), guard.gear())),
                () -> onStage().map(guard -> Component.literal(guard.name())).orElse(Component.empty()),
                () -> onStage().map(GarrisonScreen::troop).orElse(Component.empty()),
                () -> onStage().map(guard -> java.util.List.<Component>of(
                        Component.translatable("citymustgrow.garrison.stage.order", order(guard)))).orElse(java.util.List.of()));
        return stage.width(Sizing.fixed(STAGE));
    }

    /** The button that points the soldier on the stage out, when they are near. */
    private Widget pointOut(Ui ui) {
        return ui.button(Component.translatable("citymustgrow.census.point_out.button"), () -> onStage()
                        .filter(GarrisonPanel.Guard::loaded).ifPresent(guard -> {
                            pointOut.accept(guard.entity());
                            onClose();
                        }))
                .enabled(() -> onStage().filter(GarrisonPanel.Guard::loaded).isPresent());
    }

    /** Their troop and its tier, or their office. */
    static Component troop(GarrisonPanel.Guard guard) {
        var office = VillageNames.job(guard.office());
        return guard.tier() > 0 ? Component.translatable("citymustgrow.garrison.stage.tier", office, guard.tier()) : office;
    }

    private Widget row(Ui ui, GarrisonPanel.Guard guard) {
        var weapon = VillageNames.item(guard.weapon());
        var office = guard.lent() ? Component.translatable("citymustgrow.garrison.lent", VillageNames.job(guard.office()))
                : VillageNames.job(guard.office());
        var tone = guard.loaded() ? Tone.INK : Tone.MUTED;
        var described = guard.armor() > 0 ? Component.translatable("citymustgrow.garrison.office_armor", office, guard.armor()) : office;
        var row = ui.listRow(com.devscafe.citymustgrow.client.census.CensusScreen.face(ui, guard.face(), ItemIcon.SIZE),
                ui.item(weapon == Items.AIR ? ItemStack.EMPTY : new ItemStack(weapon)),
                ui.column(ui.text(Component.literal(guard.name()), tone),
                        ui.muted(guard.tier() > 0 ? Component.translatable("citymustgrow.garrison.troop", described, guard.tier(),
                                experience(guard)) : described)).gap(0).width(Sizing.fill()),
                branch(ui, guard),
                ui.gauge(() -> Math.max(0, Math.min(100, guard.health())) / 100.0,
                        () -> guard.health() < 40 ? Tone.ALARM : Tone.GOOD).width(Sizing.fixed(HEALTH)));
        return row.tooltip(() -> order(guard));
    }

    /** "40/150 xp", "ready", or "top" at the top of their line. */
    static Component experience(GarrisonPanel.Guard guard) {
        if (guard.next() <= 0) {
            return Component.translatable("citymustgrow.garrison.xp.top");
        }
        return guard.ready() ? Component.translatable("citymustgrow.garrison.xp.ready")
                : Component.translatable("citymustgrow.garrison.xp", guard.xp(), guard.next());
    }

    /**
     * What the soldier becomes next: with several branches a button that goes round them and back to
     * the village's choice; with one, its name; at the top of their line, nothing.
     */
    private Widget branch(Ui ui, GarrisonPanel.Guard guard) {
        var branches = guard.branches();
        if (guard.lent() || branches.isEmpty()) {
            return ui.gap(BRANCH);
        }
        if (branches.size() == 1) {
            return ui.muted(VillageNames.job(branches.getFirst())).width(Sizing.fixed(BRANCH));
        }
        var label = guard.chosen().isEmpty() ? Component.translatable("citymustgrow.garrison.branch.auto")
                : VillageNames.job(guard.chosen());
        Widget button = ui.button(label, () -> choose.accept(new GarrisonBranch(guard.entity(), nextChoice(guard))))
                .width(Sizing.fixed(BRANCH));
        return button.tooltip(Component.translatable("citymustgrow.garrison.branch.tooltip"));
    }

    /** The choice after the soldier's current one: the village's, then each branch in turn, then the village's again. */
    static String nextChoice(GarrisonPanel.Guard guard) {
        int at = guard.branches().indexOf(guard.chosen());
        return at + 1 < guard.branches().size() ? guard.branches().get(at + 1) : "";
    }

    /** The hostiles the village knows of now: "3 Zombie, 1 Skeleton", or none. */
    Component threats() {
        if (panel.threats().isEmpty()) {
            return Component.translatable("citymustgrow.garrison.threats.none");
        }
        var list = Component.empty();
        for (int i = 0; i < panel.threats().size(); i++) {
            var threat = panel.threats().get(i);
            list.append(i == 0 ? "" : ", ").append(Component.translatable("citymustgrow.garrison.threat", threat.amount(),
                    VillageNames.entity(threat.id())));
        }
        return Component.translatable("citymustgrow.garrison.threats", list);
    }

    /** What the guard was last told, or "away" when not near. */
    static Component order(GarrisonPanel.Guard guard) {
        if (!guard.loaded()) {
            return Component.translatable("citymustgrow.census.away");
        }
        return guard.order().isEmpty() ? Component.translatable("citymustgrow.garrison.order.none")
                : Component.translatableWithFallback("citymustgrow.garrison.order." + guard.order(), guard.order());
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !panel.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }
}
