package com.devscafe.citymustgrow.client.party;

import com.devscafe.citymustgrow.client.census.CensusScreen;
import com.devscafe.citymustgrow.client.figure.Figures;
import com.devscafe.citymustgrow.client.figure.Picked;
import com.devscafe.citymustgrow.client.figure.Stages;
import com.devscafe.citymustgrow.protocol.PartyAct;
import com.devscafe.citymustgrow.protocol.PartyView;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.ItemIcon;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * The caravan master's screen (decision mestre-da-caravana), after Mount &amp; Blade's party screen:
 * the retinue in a list, the one picked whole on the stage in 3D, and their card beside it (what they
 * were told and the orders one may give, wage, experience; a companion's level, points and skills; a
 * mercenary's promotions). A second tab holds the prisoners in the caravan: release, ask to join,
 * ransom. A companion's gear opens in its own menu. Everything shown is what the server sent; every
 * order is asked of it ({@link PartyAct}) and the party comes back as it now is. Built with the UI kit.
 */
public final class PartyScreen extends KitScreen {

    /** The screen's tabs. */
    public enum Tab { PARTY, PRISONERS }

    private static final int PAGE = 152;
    private static final int ROW = 20;
    private static final int STAGE = 96;
    private static final int CARD = 150;
    private static final int GAUGE = 30;
    private static final int BUTTON = 64;
    private static final int SKILL_COLUMNS = 2;

    private PartyView view;
    private final Consumer<CustomPacketPayload> server;
    private Tab tab = Tab.PARTY;
    private int branch;
    private final Picked<PartyView.Member> member = new Picked<>(PartyView.Member::id);
    private final Picked<PartyView.Captive> captive = new Picked<>(PartyView.Captive::id);

    public PartyScreen(PartyView view, Consumer<CustomPacketPayload> server) {
        super(Component.translatable("citymustgrow.party.title"));
        this.view = view;
        this.server = server;
    }

    public PartyView view() {
        return view;
    }

    public Tab tab() {
        return tab;
    }

    /** The server sent the party again (after an order): shown in place, the same tab and the same one picked. */
    public void update(PartyView fresh) {
        view = fresh;
        rebuild();
    }

    /** Shows {@code shown} (client tests and the tabs). */
    public void show(Tab shown) {
        tab = shown;
        rebuild();
    }

    /** Picks the member {@code id}, as a click on their row does. */
    public void pick(String id) {
        view.member(id).ifPresent(member::pick);
        branch = 0;
        rebuild();
    }

    /** The member on the stage, if the party has anyone. */
    public Optional<PartyView.Member> picked() {
        return member.in(view.members());
    }

    /** The prisoner on the stage, if there are any. */
    public Optional<PartyView.Captive> pickedPrisoner() {
        return captive.in(view.prisoners());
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
                ui.badge(Component.translatable("citymustgrow.party.purse", view.purse()), Tone.ACCENT),
                ui.badge(Component.translatable("citymustgrow.party.size", view.members().size(), view.cap()),
                        view.members().size() < view.cap() ? Tone.GOOD : Tone.ALARM),
                ui.badge(Component.translatable("citymustgrow.party.daily", view.dailyWages()), Tone.ACCENT))
                .gap(4).width(Sizing.fill());
        var names = List.<Component>of(Component.translatable("citymustgrow.party.tab.party", view.members().size()),
                Component.translatable("citymustgrow.party.tab.prisoners", view.prisoners().size(), view.prisonerCap()));
        var page = tab == Tab.PARTY ? party(ui) : prisoners(ui);
        var footer = ui.footer();
        if (!view.enabled()) {
            footer.add(ui.text(Component.translatable("citymustgrow.party.off"), Tone.ALARM));
        }
        footer.add(ui.spacer(), ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(BUTTON)));
        return ui.window(ui.framed(Frame.PLANK, title).width(Sizing.fill()),
                ui.tabs(names, () -> tab.ordinal(), chosen -> show(Tab.values()[chosen])).width(Sizing.fill()),
                page.width(Sizing.fill()).height(Sizing.fixed(PAGE)), footer);
    }

    // ---- The party ----------------------------------------------------------------------------

    private Box party(Ui ui) {
        Widget list = view.members().isEmpty()
                ? ui.framed(Frame.INSET, ui.paragraph(Component.translatable("citymustgrow.party.none")).width(Sizing.fill())).grow()
                : ui.list(view::members, ROW, (shown, index) -> memberRow(ui, shown))
                        .selected(shown -> member.is(shown, view.members()))
                        .onPick(this::pickMember)
                        .grow();
        Widget stage = Stages.of(ui, () -> picked().flatMap(shown -> Figures.of(shown.entity(), shown.face(), shown.gear())),
                () -> picked().map(PartyWords::name).orElse(Component.empty()),
                () -> picked().map(shown -> PartyWords.stance(shown.stance())).orElse(Component.empty()));
        return ui.row(list, stage.width(Sizing.fixed(STAGE)), memberCard(ui).width(Sizing.fixed(CARD)).height(Sizing.fill()))
                .gap(4).alignAcross(Align.STRETCH);
    }

    private void pickMember(PartyView.Member shown) {
        member.pick(shown);
        branch = 0;
        rebuild();
    }

    private Widget memberRow(Ui ui, PartyView.Member shown) {
        var tone = shown.stance() == PartyView.Stance.STASHED ? Tone.MUTED : Tone.INK;
        double health = shown.maxHealth() > 0 ? (double) shown.health() / shown.maxHealth() : 0;
        return ui.listRow(CensusScreen.face(ui, shown.face(), ItemIcon.SIZE),
                ui.column(ui.text(PartyWords.name(shown), tone), ui.muted(PartyWords.what(shown))).gap(0).width(Sizing.fill()),
                ui.gauge(() -> health, () -> health < 0.4 ? Tone.ALARM : Tone.GOOD).width(Sizing.fixed(GAUGE)))
                .tooltip(() -> PartyWords.health(shown));
    }

    /** The card of the one picked: orders, wage and experience, and a companion's skills or a mercenary's promotions. */
    private Box memberCard(Ui ui) {
        Box card = ui.column().gap(3).width(Sizing.fill());
        var shown = picked();
        if (shown.isEmpty()) {
            return ui.framed(Frame.PAPER, card);
        }
        var who = shown.get();
        Box orders = ui.row().gap(2).width(Sizing.fill());
        for (var order : PartyWords.orders(who.stance())) {
            orders.add(ui.button(Component.translatable(order.key()), () -> server.accept(PartyAct.on(order.action(), who.id())))
                    .width(Sizing.fill()));
        }
        card.add(orders);
        card.add(ui.text(PartyWords.health(who), Tone.INK).width(Sizing.fill()));
        card.add(ui.text(PartyWords.wage(who), Tone.INK).width(Sizing.fill()));
        card.add(ui.text(PartyWords.experience(who), Tone.MUTED).width(Sizing.fill()));
        if (who.kind() == PartyView.Kind.COMPANION) {
            card.add(ui.text(Component.translatable("citymustgrow.party.points", who.points()), who.points() > 0 ? Tone.GOOD : Tone.MUTED)
                    .width(Sizing.fill()));
            card.add(skills(ui, who));
        } else {
            promotions(ui, who).forEach(card::add);
        }
        Box acts = ui.row().gap(2).width(Sizing.fill());
        Button gear = ui.button(Component.translatable("citymustgrow.party.gear"), () -> server.accept(PartyAct.on(PartyAct.Action.GEAR,
                who.id()))).enabled(() -> who.kind() == PartyView.Kind.COMPANION);
        acts.add(gear.width(Sizing.fill()));
        acts.add(ui.button(Component.translatable("citymustgrow.party.dismiss"), () -> server.accept(PartyAct.on(PartyAct.Action.DISMISS,
                who.id()))).width(Sizing.fill()));
        var page = ui.framed(Frame.PAPER, card).width(Sizing.fill());
        page.grow();
        return ui.column(page, acts).gap(2);
    }

    /** A companion's skills, two to a row, each with a "+" while a point may raise it. */
    private Box skills(Ui ui, PartyView.Member who) {
        Box grid = ui.column().gap(1).width(Sizing.fill());
        Box row = null;
        for (int i = 0; i < who.skills().size(); i++) {
            if (i % SKILL_COLUMNS == 0) {
                row = ui.row().gap(2).width(Sizing.fill());
                grid.add(row);
            }
            var skill = who.skills().get(i);
            Box cell = ui.row(ui.text(PartyWords.skill(skill), skill.raisable() ? Tone.INK : Tone.MUTED).width(Sizing.fill()))
                    .gap(1).width(Sizing.fill()).alignAcross(Align.CENTER);
            if (skill.raisable()) {
                cell.add(ui.button(Component.literal("+"), () -> server.accept(PartyAct.on(PartyAct.Action.SPEND, who.id(), skill.skill())))
                        .width(Sizing.fixed(12)));
            }
            row.add(cell);
        }
        return grid;
    }

    /**
     * A mercenary's promotions: the troop they would become (a button that goes round the branches of
     * their line, as many as five) and the button that promotes them to it, with why not in its tooltip.
     */
    private List<Widget> promotions(Ui ui, PartyView.Member who) {
        if (who.upgrades().isEmpty()) {
            return List.of(ui.muted(Component.translatable("citymustgrow.party.promote.none")).width(Sizing.fill()));
        }
        var upgrade = who.upgrades().get(Math.floorMod(branch, who.upgrades().size()));
        Button choose = ui.button(PartyWords.troop(upgrade.troop()), () -> {
            branch = Math.floorMod(branch + 1, who.upgrades().size());
            rebuild();
        }).enabled(() -> who.upgrades().size() > 1);
        Widget choosing = choose.tooltip(Component.translatable("citymustgrow.party.promote.branch", who.upgrades().size()));
        choosing.width(Sizing.fill());
        Button promote = ui.button(Component.translatable("citymustgrow.party.promote", upgrade.price()), () -> server.accept(
                PartyAct.on(PartyAct.Action.PROMOTE, who.id(), upgrade.troop())))
                .enabled(() -> upgrade.ready() && view.purse() >= upgrade.price());
        Widget promoting = promote.tooltip(PartyWords.upgradeTip(upgrade, view.purse()));
        promoting.width(Sizing.fill());
        return List.of(choosing, promoting);
    }

    /** Goes to the next troop a mercenary may become (client tests and the branch button). */
    public void nextBranch() {
        branch++;
        rebuild();
    }

    // ---- The prisoners ------------------------------------------------------------------------

    private Box prisoners(Ui ui) {
        Widget list = view.prisoners().isEmpty()
                ? ui.framed(Frame.INSET, ui.paragraph(Component.translatable("citymustgrow.party.prisoners.none")).width(Sizing.fill()))
                        .grow()
                : ui.list(view::prisoners, ROW, (shown, index) -> ui.listRow(CensusScreen.face(ui, shown.face(), ItemIcon.SIZE),
                                ui.column(ui.text(PartyWords.troop(shown.persona()), Tone.INK), ui.muted(PartyWords.captive(shown)))
                                        .gap(0).width(Sizing.fill())))
                        .selected(shown -> captive.is(shown, view.prisoners()))
                        .onPick(shown -> {
                            captive.pick(shown);
                            rebuild();
                        })
                        .grow();
        Widget stage = Stages.of(ui, () -> pickedPrisoner().flatMap(shown -> Figures.of(-1, shown.face(), shown.gear())),
                () -> pickedPrisoner().map(shown -> PartyWords.troop(shown.persona())).orElse(Component.empty()),
                () -> pickedPrisoner().map(shown -> Component.translatable("citymustgrow.party.prisoner.bound")).orElse(Component.empty()));
        return ui.row(list, stage.width(Sizing.fixed(STAGE)), prisonerCard(ui).width(Sizing.fixed(CARD)).height(Sizing.fill()))
                .gap(4).alignAcross(Align.STRETCH);
    }

    private Box prisonerCard(Ui ui) {
        Box card = ui.column().gap(3).width(Sizing.fill());
        var shown = pickedPrisoner();
        if (shown.isEmpty()) {
            card.add(ui.paragraph(Component.translatable("citymustgrow.party.prisoners.how")).width(Sizing.fill()));
            return ui.framed(Frame.PAPER, card);
        }
        var who = shown.get();
        card.add(ui.text(PartyWords.captive(who), Tone.INK).width(Sizing.fill()));
        Button recruit = ui.button(PartyWords.recruit(who), () -> server.accept(PartyAct.on(PartyAct.Action.RECRUIT, who.id())))
                .enabled(() -> !who.askedToday() && view.members().size() < view.cap());
        Widget asking = recruit.tooltip(Component.translatable("citymustgrow.party.prisoner.recruit.tip"));
        card.add(asking.width(Sizing.fill()));
        Button ransom = ui.button(PartyWords.ransom(who), () -> server.accept(PartyAct.on(PartyAct.Action.RANSOM, who.id())))
                .enabled(view::ransomHere);
        Widget selling = ransom.tooltip(Component.translatable(view.ransomHere() ? "citymustgrow.party.prisoner.ransom.tip"
                : "citymustgrow.party.prisoner.no_buyer"));
        card.add(selling.width(Sizing.fill()));
        card.add(ui.button(Component.translatable("citymustgrow.party.prisoner.release"),
                () -> server.accept(PartyAct.on(PartyAct.Action.RELEASE, who.id()))).width(Sizing.fill()));
        if (!view.ransomHere()) {
            card.add(ui.paragraph(Component.translatable("citymustgrow.party.prisoner.no_buyer")).width(Sizing.fill()));
        }
        return ui.framed(Frame.PAPER, card);
    }
}
