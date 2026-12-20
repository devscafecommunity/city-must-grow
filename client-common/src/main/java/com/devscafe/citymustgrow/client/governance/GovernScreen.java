package com.devscafe.citymustgrow.client.governance;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.GovernAct;
import com.devscafe.citymustgrow.protocol.GovernPanel;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.Text;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;

/**
 * Governar (decision direito-de-reinar §7): a king's village as he governs it. On the left, how
 * content its people are and how they take it, what moves it each day (food, safety, taxes, wages,
 * the decree), the emeralds his taxes put in his purse and what his reign brought lately; on the
 * right, what he may do: set the tax, raise or dismiss a guard (and open the garrison panel), and
 * decree a feast, rationing or martial law. Each act goes to the server, which answers with the
 * panel as it now is ({@link #update}). Built with the UI kit (docs/decisions/ui-kit.md).
 */
public final class GovernScreen extends KitScreen {

    /** The actions' column: four tax buttons, or three of the others, side by side. */
    private static final int SIDE = 180;
    private static final int ROW = 11;
    private static final int THIRD = 53;
    private static final int QUARTER = 38;
    private static final int HALF = 60;
    /** A factor's column: its name over its value. */
    private static final int FACTOR = 37;
    /** The day column of the reign's lines, and the contentment's gauge. */
    private static final int DAY = 16;
    private static final int GAUGE = 40;

    private GovernPanel panel;
    private final Consumer<GovernAct> act;

    public GovernScreen(GovernPanel panel, Consumer<GovernAct> act) {
        super(Component.translatable(GovernWords.key("title"), panel.village()));
        this.panel = panel;
        this.act = act;
    }

    public GovernPanel panel() {
        return panel;
    }

    /** The server sent the panel again (after an act): shown as it now is. */
    public void update(GovernPanel next) {
        this.panel = next;
        rebuild();
    }

    @Override
    protected int maxWidth() {
        return 420;
    }

    @Override
    protected int maxHeight() {
        return 228;
    }

    @Override
    protected Widget build(Ui ui) {
        var body = ui.row(state(ui), actions(ui).width(Sizing.fixed(SIDE))).alignAcross(Align.STRETCH).grow();
        return ui.window(ui.header(title), body, ui.footer(ui.spacer(),
                ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    private static Tone tone(int contentment) {
        return contentment >= 40 ? Tone.GOOD : contentment >= 25 ? Tone.ACCENT : Tone.ALARM;
    }

    /** How the village takes its king's rule, what moves it, his purse, and what his reign brought lately. */
    private Widget state(Ui ui) {
        var p = panel;
        Box mood = ui.row(ui.text(Component.translatable(GovernWords.key("contentment"), p.contentment(), GovernWords.stage(p.stage())),
                        tone(p.contentment())).width(Sizing.fill()),
                ui.gauge(() -> p.contentment() / 100.0, () -> tone(p.contentment())).width(Sizing.fixed(GAUGE)));
        Text trend = ui.text(Component.translatable(GovernWords.key("trend"), GovernWords.signed(p.trend())),
                p.trend() >= 0 ? Tone.GOOD : Tone.ALARM);
        trend.tooltip(Component.translatable(GovernWords.key("factor.tip")));
        Box reign = ui.row(ui.muted(Component.translatable(GovernWords.key("king"), p.king(), p.reignDays())).width(Sizing.fill()),
                trend);
        Box factors = ui.row().gap(2);
        p.factors().forEach(factor -> factors.add(ui.column(ui.muted(GovernWords.factor(factor.factor())),
                ui.text(Component.literal(GovernWords.signed(factor.value())), factor.value() > 0 ? Tone.GOOD
                        : factor.value() < 0 ? Tone.ALARM : Tone.INK)).gap(0).width(Sizing.fixed(FACTOR))));
        var stock = ui.muted(Component.translatable(GovernWords.key("stock"), p.population(), p.foodDays()));
        Box purse = ui.row(ui.text(Component.translatable(GovernWords.key("purse"), p.purse(), p.emeralds())).width(Sizing.fill()),
                ui.button(Component.translatable(GovernWords.key("collect")), () -> act.accept(GovernAct.of(GovernAct.Action.COLLECT)))
                        .enabled(() -> panel.purse() > 0).width(Sizing.fixed(HALF)));
        var summary = ui.framed(Frame.PAPER, mood, reign, factors, stock, purse);
        Widget lately = p.lately().isEmpty()
                ? ui.framed(Frame.INSET, ui.muted(Component.translatable(GovernWords.key("lately.none")))).grow()
                : ui.list(() -> panel.lately(), ROW, (line, index) -> ui.listRow(ui.muted(Component.literal(Long.toString(line.day())))
                                .width(Sizing.fixed(DAY)), ui.text(VillageNames.event(line.key(), line.amount())).width(Sizing.fill())))
                        .grow();
        Box heading = ui.row(ui.muted(Component.translatable(GovernWords.key("lately"))).width(Sizing.fill()),
                p.young() ? ui.badge(Component.translatable(GovernWords.key("young")), Tone.GOOD) : ui.gap(1));
        return ui.column(summary, heading, lately)
                .gap(ui.theme().spacing().small()).width(Sizing.fill()).grow();
    }

    /** The tax, the garrison and the decrees. */
    private Box actions(Ui ui) {
        var taxes = ui.row();
        GovernWords.TAXES.forEach(tax -> taxes.add(ui.button(GovernWords.tax(tax), () -> act.accept(new GovernAct(GovernAct.Action.TAX, tax)))
                .enabled(() -> !panel.tax().equals(tax)).width(Sizing.fixed(QUARTER))));
        var garrison = ui.row(
                ui.button(Component.translatable(GovernWords.key("recruit")), () -> act.accept(GovernAct.of(GovernAct.Action.RECRUIT)))
                        .enabled(() -> panel.soldiers() < panel.cap()).width(Sizing.fixed(THIRD)),
                ui.button(Component.translatable(GovernWords.key("dismiss")), () -> act.accept(GovernAct.of(GovernAct.Action.DISMISS)))
                        .enabled(() -> panel.soldiers() > 0).width(Sizing.fixed(THIRD)),
                ui.button(Component.translatable(GovernWords.key("garrison.open")), () -> act.accept(GovernAct.of(GovernAct.Action.GARRISON)))
                        .width(Sizing.fixed(THIRD)));
        var decrees = ui.row();
        GovernWords.DECREES.forEach(decree -> {
            Button button = ui.button(GovernWords.decree(decree), () -> act.accept(new GovernAct(GovernAct.Action.DECREE, decree)))
                    .enabled(() -> panel.decree().isEmpty());
            button.tooltip(Component.translatable(GovernWords.key("decree.tip." + decree)));
            decrees.add(button.width(Sizing.fixed(THIRD)));
        });
        var inForce = panel.decree().isEmpty() ? Component.translatable(GovernWords.key("decree.none"))
                : Component.translatable(GovernWords.key("decree.active"), GovernWords.decree(panel.decree()), panel.decreeDays());
        return ui.column(
                ui.section(Component.translatable(GovernWords.key("tax")), taxes),
                ui.section(Component.translatable(GovernWords.key("garrison")),
                        ui.muted(Component.translatable(GovernWords.key("soldiers"), panel.soldiers(), panel.cap())), garrison),
                ui.section(Component.translatable(GovernWords.key("decrees")), decrees, ui.muted(inForce)))
                .gap(ui.theme().spacing().small());
    }
}
