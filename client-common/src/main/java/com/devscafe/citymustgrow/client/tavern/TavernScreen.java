package com.devscafe.citymustgrow.client.tavern;

import com.devscafe.citymustgrow.client.census.CensusScreen;
import com.devscafe.citymustgrow.client.figure.Figures;
import com.devscafe.citymustgrow.client.figure.Picked;
import com.devscafe.citymustgrow.client.figure.Stages;
import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.Gear;
import com.devscafe.citymustgrow.protocol.TavernAct;
import com.devscafe.citymustgrow.protocol.TavernView;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.ItemIcon;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Text;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A village's tavern, from its keeper (decision tavernas-e-mercenarios §8), after Mount &amp;
 * Blade's tavern: the mercenary bands for hire this week, each with its price, its men's wage and
 * one of them whole on the stage beside the list; and the companions sitting there, each a card with
 * their story, skills, ways, whom they like and cannot stand, what they ask, and the button to ask
 * them to join. What may not be had now says why. Everything shown is what the server sent; a hire is
 * asked of it ({@link TavernAct}) and the tavern comes back as it now is. Built with the UI kit.
 */
public final class TavernScreen extends KitScreen {

    /** The tavern's tabs, in order. */
    public enum Tab { MERCENARIES, COMPANIONS }

    private static final int PAGE = 150;
    private static final int ROW = 22;
    private static final int PRICE = 44;
    private static final int HIRE = 58;
    private static final int NAMES = 74;
    /** The stage beside the lists, pixels wide. */
    static final int STAGE = 100;

    private TavernView tavern;
    private final Consumer<CustomPacketPayload> server;
    private Tab tab = Tab.MERCENARIES;
    private final Picked<TavernView.Band> band = new Picked<>(TavernView.Band::index);
    private final Picked<TavernView.Hero> hero = new Picked<>(TavernView.Hero::id);

    public TavernScreen(TavernView tavern, Consumer<CustomPacketPayload> server) {
        super(Component.translatable("citymustgrow.tavern.title", tavern.village()));
        this.tavern = tavern;
        this.server = server;
    }

    /** The server sent the tavern again (after a hire): shown in place, the same tab and the same one picked. */
    public void update(TavernView fresh) {
        tavern = fresh;
        rebuild();
    }

    public TavernView tavern() {
        return tavern;
    }

    public Tab tab() {
        return tab;
    }

    /** Shows {@code shown} (client tests and the tabs). */
    public void show(Tab shown) {
        tab = shown;
        rebuild();
    }

    /** The band on the stage, if the tavern has any. */
    public Optional<TavernView.Band> band() {
        return band.in(tavern.bands());
    }

    /** The companion on the card, if any sits here. */
    public Optional<TavernView.Hero> hero() {
        return hero.in(tavern.companions());
    }

    /** Puts {@code picked} on the stage, as a click on their row does. */
    public void pick(TavernView.Band picked) {
        band.pick(picked);
    }

    @Override
    protected int maxWidth() {
        return 440;
    }

    @Override
    protected int maxHeight() {
        return 232;
    }

    @Override
    protected Widget build(Ui ui) {
        var title = ui.row(ui.text(getTitle(), Tone.ON_WOOD).width(Sizing.fill()),
                        ui.badge(Component.translatable("citymustgrow.tavern.purse", tavern.purse()), Tone.ACCENT),
                        ui.badge(Component.translatable("citymustgrow.tavern.retinue", tavern.retinue(), tavern.cap()),
                                tavern.retinue() < tavern.cap() ? Tone.GOOD : Tone.ALARM))
                .gap(4).width(Sizing.fill());
        var names = List.<Component>of(Component.translatable("citymustgrow.tavern.tab.mercenaries", tavern.bands().size()),
                Component.translatable("citymustgrow.tavern.tab.companions", tavern.companions().size()));
        var page = switch (tab) {
            case MERCENARIES -> mercenaries(ui);
            case COMPANIONS -> companions(ui);
        };
        var terms = ui.text(Component.translatable("citymustgrow.tavern.terms", tavern.hireDiscount(), tavern.wageDiscount(),
                tavern.dailyWages(), tavern.daysLeft()), Tone.MUTED);
        terms.width(Sizing.fill());
        return ui.window(ui.framed(Frame.PLANK, title).width(Sizing.fill()),
                ui.tabs(names, () -> tab.ordinal(), chosen -> show(Tab.values()[chosen])).width(Sizing.fill()),
                page.width(Sizing.fill()).height(Sizing.fixed(PAGE)),
                ui.footer(terms, ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
    }

    // ---- Mercenaries ----------------------------------------------------------------------------

    private Box mercenaries(Ui ui) {
        Widget list = tavern.bands().isEmpty()
                ? ui.framed(Frame.INSET, ui.muted(Component.translatable("citymustgrow.tavern.no_bands"))).grow()
                : ui.list(tavern::bands, ROW, (shown, index) -> bandRow(ui, shown))
                        .selected(shown -> band.is(shown, tavern.bands()))
                        .onPick(band::pick)
                        .grow();
        Widget stage = Stages.of(ui, () -> band().flatMap(shown -> Figures.of(-1, shown.face(), shown.gear())),
                () -> band().map(shown -> Component.translatable("citymustgrow.tavern.band", shown.count(),
                        VillageNames.job(shown.troop()))).orElse(Component.empty()),
                () -> band().map(shown -> Component.translatable("citymustgrow.tavern.tier", shown.tier())).orElse(Component.empty()));
        // As Mount & Blade's tavern: the band picked is hired from under its figure.
        Button hire = ui.button(() -> band().map(shown -> Component.translatable("citymustgrow.tavern.hire.price", shown.price()))
                        .orElse(Component.translatable("citymustgrow.tavern.hire")),
                () -> band().filter(shown -> shown.verdict() == TavernView.Verdict.OK)
                        .ifPresent(shown -> server.accept(TavernAct.hire(tavern.tavern(), shown.index()))))
                .enabled(() -> band().filter(shown -> shown.verdict() == TavernView.Verdict.OK).isPresent());
        Widget hiring = hire.width(Sizing.fill());
        hiring.tooltip(() -> band().filter(shown -> shown.verdict() != TavernView.Verdict.OK)
                .map(shown -> TavernWords.why(shown.verdict())).orElse(null));
        var side = ui.column(stage, hiring).gap(2).width(Sizing.fixed(STAGE)).height(Sizing.fill());
        return ui.row(list, side).gap(4).alignAcross(Align.STRETCH);
    }

    private Widget bandRow(Ui ui, TavernView.Band shown) {
        var weapon = weapon(shown.gear());
        var tone = shown.verdict() == TavernView.Verdict.GONE ? Tone.MUTED : Tone.INK;
        Text name = ui.text(Component.translatable("citymustgrow.tavern.band", shown.count(), VillageNames.job(shown.troop())), tone);
        Widget row = ui.listRow(CensusScreen.face(ui, shown.face(), ItemIcon.SIZE),
                ui.item(weapon == Items.AIR ? ItemStack.EMPTY : new ItemStack(weapon)),
                ui.column(name, ui.muted(Component.translatable("citymustgrow.tavern.band.wage", shown.tier(), shown.wage())))
                        .gap(0).width(Sizing.fill()),
                ui.text(shown.verdict() == TavernView.Verdict.GONE ? Component.translatable("citymustgrow.tavern.gone")
                                : Component.translatable("citymustgrow.tavern.price", shown.price()), affordable(shown.verdict()))
                        .width(Sizing.fixed(PRICE)));
        return shown.verdict() == TavernView.Verdict.OK ? row : row.tooltip(TavernWords.why(shown.verdict()));
    }

    // ---- Companions -----------------------------------------------------------------------------

    private Box companions(Ui ui) {
        if (tavern.companions().isEmpty()) {
            return ui.row(ui.framed(Frame.INSET, ui.paragraph(Component.translatable("citymustgrow.tavern.no_companions"))).grow());
        }
        var list = ui.list(tavern::companions, ui.lineHeight() + 6, (shown, index) -> ui.listRow(
                        ui.text(Component.literal(shown.name()), Tone.INK).width(Sizing.fill())))
                .selected(shown -> hero.is(shown, tavern.companions()))
                .onPick(hero::pick);
        list.width(Sizing.fixed(NAMES)).height(Sizing.fill());
        Widget stage = Stages.of(ui, () -> hero().flatMap(shown -> Figures.of(-1, shown.face(), shown.gear())),
                () -> hero().map(shown -> Component.literal(shown.name())).orElse(Component.empty()),
                () -> hero().map(shown -> VillageNames.job(shown.troop())).orElse(Component.empty()));
        // What they ask and the invitation sit under their figure, as the band's hire does.
        var shown = hero().orElseThrow();
        Widget terms = ui.column(ui.text(Component.translatable("citymustgrow.tavern.asks", shown.price(), shown.wage()),
                        affordable(shown.verdict())),
                ui.muted(Component.translatable("citymustgrow.tavern.asks.level", shown.minLevel()))).gap(0);
        Widget invite = hire(ui, Component.translatable("citymustgrow.tavern.recruit"), shown.verdict(),
                () -> server.accept(TavernAct.recruit(tavern.tavern(), shown.id()))).width(Sizing.fill());
        var side = ui.column(stage, terms, invite).gap(2).width(Sizing.fixed(STAGE)).height(Sizing.fill());
        return ui.row(list, card(ui).width(Sizing.fill()).height(Sizing.fill()), side).gap(4)
                .alignAcross(Align.STRETCH);
    }

    /** The companion picked: who they are, their story, what they are good at and like, and what they ask. */
    private Box card(Ui ui) {
        var shown = hero().orElseThrow();
        var id = shown.id();
        Box story = ui.column().gap(1).width(Sizing.fill());
        for (int line = 1; line <= shown.story(); line++) {
            story.add(ui.paragraph(Component.translatable("citymustgrow.companion." + id + ".story." + line)).width(Sizing.fill()));
        }
        return ui.framed(Frame.PAPER,
                ui.text(Component.translatable("citymustgrow.companion." + id + ".origin"), Tone.MUTED).width(Sizing.fill()),
                story,
                ui.rule(),
                ui.text(TavernWords.skills(shown.skills()), Tone.INK).width(Sizing.fill()),
                ui.paragraph(TavernWords.ways(shown)).width(Sizing.fill())).gap(2);
    }

    // ---- Both -----------------------------------------------------------------------------------

    /** The hire button: enabled only when the server said it may be had, and why not by the pointer. */
    private static Widget hire(Ui ui, Component label, TavernView.Verdict verdict, Runnable press) {
        Button button = ui.button(label, press).enabled(() -> verdict == TavernView.Verdict.OK);
        Widget shown = button.width(Sizing.fixed(HIRE));
        return verdict == TavernView.Verdict.OK ? shown : shown.tooltip(TavernWords.why(verdict));
    }

    private static Tone affordable(TavernView.Verdict verdict) {
        return verdict == TavernView.Verdict.PURSE ? Tone.ALARM : verdict == TavernView.Verdict.OK ? Tone.GOOD : Tone.MUTED;
    }

    private static net.minecraft.world.item.Item weapon(Gear gear) {
        return gear.worn().isEmpty() ? Items.AIR : VillageNames.item(gear.worn().getFirst());
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !tavern.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }
}
