package com.devscafe.citymustgrow.client.villager;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.QuestAct;
import com.devscafe.citymustgrow.protocol.QuestView;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.VillagerSays;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A villager's card, opened by any use on one of a village's people (decision
 * villagers-oficios-e-governacao §5, missoes §1): who they are and how they stand with the player
 * on top, what they said in the middle, and below, by tab, what the player may say or do: talk of a
 * topic, a gesture, or press and court. The footer holds what leaves the card: their trades (the
 * kit's trade screen), their requests, a gift. A button that cannot be used says why. Closes when
 * the player walks away.
 */
public final class VillagerScreen extends KitScreen {

    /** The answer is wrapped to at most this many lines. */
    private static final int SPEECH_LINES = 2;
    /** The stage the person stands on, at the card's left, pixels wide. */
    static final int STAGE = 116;
    /** The rows of buttons a tab's page has room for, so the window keeps its size from tab to tab. */
    static final int PAGE_ROWS = 2;

    /** The topics on the card, in order, and their buttons' words. */
    static final List<VillagerAsk.What> TOPICS = List.of(VillagerAsk.What.NEWS, VillagerAsk.What.RUMOURS,
            VillagerAsk.What.WORK, VillagerAsk.What.FAMILY, VillagerAsk.What.PEOPLE, VillagerAsk.What.VILLAGE, VillagerAsk.What.FAVOUR);
    /** The gestures on the card: something done for them rather than said. */
    static final List<VillagerAsk.What> GESTURES = List.of(VillagerAsk.What.COMPLIMENT, VillagerAsk.What.JOKE,
            VillagerAsk.What.TEASE, VillagerAsk.What.COMFORT);
    /** Pressing, courting: what may follow a refusal or a friendship. */
    static final List<VillagerAsk.What> DEEDS = List.of(VillagerAsk.What.PERSUADE, VillagerAsk.What.INTIMIDATE,
            VillagerAsk.What.COURT, VillagerAsk.What.PROPOSE, VillagerAsk.What.ELOPE);

    /**
     * The card's tabs: what each asks, how many a row, and whether its buttons are acts with a tip.
     * The missions' tab asks nothing of its own: it shows the missions about the person.
     */
    public enum Tab {
        TALK(TOPICS, 4, "citymustgrow.villager.topic."),
        GESTURES(VillagerScreen.GESTURES, 2, "citymustgrow.villager.act."),
        BOND(DEEDS, 3, "citymustgrow.villager.act."),
        QUESTS(List.of(), 1, "");

        final List<VillagerAsk.What> asks;
        final int perRow;
        final String prefix;

        Tab(List<VillagerAsk.What> asks, int perRow, String prefix) {
            this.asks = asks;
            this.perRow = perRow;
            this.prefix = prefix;
        }

        String key(VillagerAsk.What what) {
            return prefix + what.name().toLowerCase(Locale.ROOT);
        }

        /** Whether its buttons carry a tip ({@code <key>.tip}): the acts do, the topics speak for themselves. */
        boolean tips() {
            return this != TALK;
        }

        int rows() {
            return (asks.size() + perRow - 1) / perRow;
        }
    }

    private VillagerCard card;
    private final Consumer<CustomPacketPayload> server;
    /** The mission shown on the missions' tab, and the way to end it picked. */
    private int quest;
    private int choice;
    /** What they said last; none yet. */
    private Component speech;
    private int relation;
    private String band;
    private Tab tab = Tab.TALK;

    public VillagerScreen(VillagerCard card, Consumer<CustomPacketPayload> server) {
        super(Component.literal(card.name()));
        this.card = card;
        this.server = server;
        this.relation = card.relation();
        this.band = card.band();
    }

    /** The server's answer to what the player asked: shown if it is this card's person's. */
    public void said(VillagerSays says) {
        if (says.entity() != card.entity()) {
            return;
        }
        var language = net.minecraft.locale.Language.getInstance();
        speech = says.line().component(VillageNames::job, language.has(says.line().key()));
        relation = says.relation();
        band = says.band();
        rebuild();
    }

    /** What they said last, if anything (client tests). */
    public java.util.Optional<Component> speech() {
        return java.util.Optional.ofNullable(speech);
    }

    /**
     * The server sent the card again (after a mission was taken, asked about or settled): shown in
     * place if it is this person's, keeping the tab. Whether it was.
     */
    public boolean refresh(VillagerCard fresh) {
        if (fresh.entity() != card.entity()) {
            return false;
        }
        card = fresh;
        quest = Math.min(quest, Math.max(0, card.quests().size() - 1));
        choice = 0;
        rebuild();
        return true;
    }

    /** The tab shown (client tests). */
    public Tab tab() {
        return tab;
    }

    /** Shows {@code chosen}'s page. */
    public void show(Tab chosen) {
        tab = chosen;
        rebuild();
    }

    /** One line of the card and the tone it is written in. */
    record Line(Component text, Tone tone) {
    }

    @Override
    protected int maxWidth() {
        return 420;
    }

    @Override
    protected int maxHeight() {
        return 300;
    }

    @Override
    protected Widget build(Ui ui) {
        var title = ui.row(ui.text(Component.literal(card.name()), Tone.ON_WOOD).width(Sizing.fill())).gap(4).width(Sizing.fill());
        var standing = standing(band, relation);
        if (card.known()) {
            title.add(ui.badge(standing.text(), standing.tone()));
        }
        var top = ui.column(ui.framed(Frame.PLANK, title).width(Sizing.fill())).gap(1).width(Sizing.fill());
        if (card.known()) {
            top.add(ui.gauge(() -> (relation + 100) / 200.0, standing::tone).tooltip(standing.text()).width(Sizing.fill()));
        }
        // The card's lines in two columns, so the answer below keeps its room on a small screen.
        var lines = lines(card);
        int half = (lines.size() + 1) / 2;
        var left = ui.column().gap(1).width(Sizing.fill());
        var right = ui.column().gap(1).width(Sizing.fill());
        for (int i = 0; i < lines.size(); i++) {
            (i < half ? left : right).add(ui.text(lines.get(i).text(), lines.get(i).tone()).width(Sizing.fill()));
        }
        var about = ui.framed(Frame.PAPER, ui.row(left, right).width(Sizing.fill()));
        about.width(Sizing.fill());
        var said = ui.text(() -> speech != null ? speech : Component.translatable(card.known() ? "citymustgrow.villager.talk_hint"
                : "citymustgrow.villager.stranger"), Tone.INK).tone(() -> speech != null ? Tone.INK : Tone.MUTED)
                .wrap().maxLines(SPEECH_LINES).width(Sizing.fill());
        var window = ui.column(top, about, ui.framed(Frame.INSET, said).width(Sizing.fill())
                .height(Sizing.fixed(SPEECH_LINES * ui.lineHeight() + ui.theme().inside(Frame.INSET).vertical())))
                .gap(ui.theme().spacing().medium()).grow();
        if (card.known()) {
            var names = java.util.Arrays.stream(Tab.values())
                    .map(each -> (Component) Component.translatable("citymustgrow.villager.tab." + each.name().toLowerCase(Locale.ROOT),
                            card.quests().size()))
                    .toList();
            window.add(ui.tabs(names, () -> tab.ordinal(), chosen -> show(Tab.values()[chosen])).width(Sizing.fill()));
            window.add(tab == Tab.QUESTS ? quests(ui) : page(ui));
        }
        window.add(footer(ui));
        return ui.window(ui.row(stage(ui), window).alignAcross(com.devscafe.citymustgrow.ui.layout.Align.STRETCH).grow());
    }

    /**
     * The person whole, in 3D, at the card's left (decision ui-kit §figuras, after Mount &amp; Blade's
     * character screen): with what they wear and hold, on their horse if they ride; their trade or
     * office and village written over them.
     */
    private Widget stage(Ui ui) {
        var what = card.profession().isEmpty() ? Component.empty() : VillageNames.job(card.profession());
        return ui.column(com.devscafe.citymustgrow.client.figure.Stages.of(ui,
                        () -> com.devscafe.citymustgrow.client.figure.Figures.of(card.entity(), card.face(), card.gear()),
                        () -> what, () -> Component.literal(card.village())))
                .width(Sizing.fixed(STAGE)).height(Sizing.fill());
    }

    /** The chosen tab's buttons, a row at a time; as tall as the tallest tab. */
    private Widget page(Ui ui) {
        Box page = ui.column().gap(2).width(Sizing.fill()).height(Sizing.fixed(PAGE_ROWS * Button.HEIGHT + (PAGE_ROWS - 1) * 2));
        for (int row = 0; row < tab.asks.size(); row += tab.perRow) {
            Box buttons = ui.row().width(Sizing.fill());
            for (var what : tab.asks.subList(row, Math.min(tab.asks.size(), row + tab.perRow))) {
                String key = tab.key(what);
                Button button = ui.button(Component.translatable(key), () -> server.accept(new VillagerAsk(card.entity(), what)))
                        .width(Sizing.fill());
                if (tab.tips()) {
                    button.tooltip(Component.translatable(key + ".tip"));
                }
                buttons.add(button);
            }
            page.add(buttons);
        }
        return page;
    }

    /**
     * The missions about the person, one at a time: its title with arrows to the others, and below
     * what may be done with it here: take it (its pitch is said first), ask about it, or settle it by
     * the way picked.
     */
    private Widget quests(Ui ui) {
        Box page = ui.column().gap(2).width(Sizing.fill()).height(Sizing.fixed(PAGE_ROWS * Button.HEIGHT + (PAGE_ROWS - 1) * 2));
        if (card.quests().isEmpty()) {
            page.add(ui.text(Component.translatable("citymustgrow.villager.quests.none"), Tone.MUTED).wrap().width(Sizing.fill()));
            return page;
        }
        var shown = card.quests().get(quest);
        int count = card.quests().size();
        page.add(ui.row(ui.button(Component.literal("<"), () -> pick(quest - 1)).enabled(() -> count > 1),
                ui.text(words(shown.title()), shown.state() == QuestView.State.OFFERED ? Tone.ACCENT : Tone.INK).centered()
                        .width(Sizing.fill()),
                ui.button(Component.literal(">"), () -> pick(quest + 1)).enabled(() -> count > 1)).width(Sizing.fill()));
        page.add(actions(ui, shown));
        return page;
    }

    private Widget actions(Ui ui, QuestView shown) {
        if (shown.state() == QuestView.State.OFFERED) {
            return ui.row(ui.button(Component.translatable("citymustgrow.quest.hear"), () -> hear(shown)).width(Sizing.fill()),
                    ui.button(Component.translatable("citymustgrow.quest.accept"), () -> server.accept(new QuestAct(
                            QuestAct.Action.ACCEPT, card.entity(), 0, shown.origin()))).width(Sizing.fill())).width(Sizing.fill());
        }
        if (shown.asksHere()) {
            return ui.row(ui.button(Component.translatable("citymustgrow.quest.ask", words(shown.title())), () -> server.accept(
                    new QuestAct(QuestAct.Action.ASK, card.entity(), shown.id(), ""))).width(Sizing.fill())).width(Sizing.fill());
        }
        if (!shown.choices().isEmpty()) {
            var choices = shown.choices();
            Button decide = ui.button(Component.translatable("citymustgrow.quest.decide"), () -> server.accept(new QuestAct(
                    QuestAct.Action.CHOOSE, card.entity(), shown.id(), choices.get(Math.floorMod(choice, choices.size())).key())));
            return ui.row(ui.button(Component.literal("<"), () -> turn(-1)),
                    ui.text(() -> words(choices.get(Math.floorMod(choice, choices.size())).label()), Tone.INK).centered()
                            .width(Sizing.fill()),
                    ui.button(Component.literal(">"), () -> turn(1)), decide).width(Sizing.fill());
        }
        var next = shown.steps().stream().filter(step -> !step.done()).findFirst()
                .map(step -> words(step.hint())).orElse(Component.translatable("citymustgrow.quest.settle_with", shown.giver()));
        return ui.text(next, Tone.MUTED).centered().width(Sizing.fill());
    }

    /** Shows the mission at {@code index} on the missions' tab (client tests). */
    public void pickQuest(int index) {
        pick(index);
    }

    private void pick(int index) {
        quest = Math.floorMod(index, card.quests().size());
        choice = 0;
        rebuild();
    }

    private void turn(int by) {
        choice += by;
    }

    /** What the giver says of the mission, on the card before it is taken. */
    private void hear(QuestView shown) {
        speech = words(shown.pitch());
        rebuild();
    }

    private static Component words(com.devscafe.citymustgrow.protocol.Spoken line) {
        return line.component(VillageNames::job, net.minecraft.locale.Language.getInstance().has(line.key()));
    }

    /** What leaves the card: the trades, the requests and a gift; each says why when it cannot be used. */
    private Widget footer(Ui ui) {
        var trade = ui.button(Component.translatable("citymustgrow.villager.trades"),
                () -> server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.TRADE))).enabled(card::trades)
                .tooltip(Component.translatable(card.trades() ? "citymustgrow.villager.trades.tip" : "citymustgrow.villager.trades.none"));
        var requests = ui.button(Component.translatable("citymustgrow.villager.requests"),
                () -> server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.REQUESTS))).enabled(card::requests)
                .tooltip(Component.translatable(card.requests() ? "citymustgrow.villager.requests.tip"
                        : "citymustgrow.villager.requests.none"));
        var gift = ui.button(Component.translatable("citymustgrow.villager.gift"),
                () -> server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.GIFT))).enabled(card::known)
                .tooltip(Component.translatable("citymustgrow.villager.gift.tip"));
        return ui.footer(trade, requests, gift, ui.spacer(),
                ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(48)));
    }

    /** How they stand with the player, worded and toned by its band. */
    static Line standing(String band, int relation) {
        var tone = switch (band) {
            case "hostile", "wary" -> Tone.ALARM;
            case "friendly", "friend", "confidant" -> Tone.GOOD;
            default -> Tone.INK;
        };
        return new Line(Component.translatable("citymustgrow.villager.relation",
                Component.translatableWithFallback("citymustgrow.villager.band." + band, band), relation), tone);
    }

    /** What the card says, top to bottom. */
    static List<Line> lines(VillagerCard card) {
        var lines = new ArrayList<Line>();
        if (!card.village().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.of", card.village()), Tone.INK));
        }
        if (card.serving()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.serving", VillageNames.job(card.profession())), Tone.INK));
            if (!card.trade().isEmpty()) {
                lines.add(new Line(Component.translatable("citymustgrow.villager.trade", VillageNames.job(card.trade())), Tone.MUTED));
            }
        } else if (card.baby()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.child"), Tone.INK));
        } else if (card.profession().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.no_profession"), Tone.INK));
        } else {
            lines.add(new Line(Component.translatable("citymustgrow.villager.profession", VillageNames.job(card.profession()),
                    Component.translatable("merchant.level." + card.level())), Tone.INK));
        }
        if (!card.temper().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.temper", Component.translatableWithFallback(
                    "citymustgrow.villager.temper." + card.temper(), card.temper())), Tone.INK));
        }
        lines.add(new Line(Component.translatableWithFallback("citymustgrow.villager.activity." + card.activity(),
                card.activity()), Tone.INK));
        lines.add(new Line(Component.translatable(card.home() ? "citymustgrow.villager.home" : "citymustgrow.villager.homeless"),
                card.home() ? Tone.INK : Tone.MUTED));
        if (!card.spouse().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.spouse", card.spouse()), Tone.INK));
        }
        if (!card.parents().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.parents", String.join(", ", card.parents())), Tone.INK));
        }
        if (card.children() > 0) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.children", card.children()), Tone.INK));
        }
        return List.copyOf(lines);
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !card.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }
}
