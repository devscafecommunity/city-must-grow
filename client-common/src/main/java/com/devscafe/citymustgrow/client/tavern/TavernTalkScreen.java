package com.devscafe.citymustgrow.client.tavern;

import com.devscafe.citymustgrow.client.figure.Figures;
import com.devscafe.citymustgrow.client.figure.Stages;
import com.devscafe.citymustgrow.protocol.TavernTalk;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Button;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A talk with someone in a tavern («taberna viva»), after Mount &amp; Blade's: them whole on the
 * stage, what they say beside them, the things one may ask under it ({@link TavernTalkWords}), and
 * the act (hire the band, ask the companion to join, ask the bard for a song, see the wares). A band's
 * man is plain; a companion has more to tell. What may not be had now says why. Everything shown is
 * what the server sent; the act is asked of it ({@code TavernAct}) and the talk comes back as it now
 * is. Built with the UI kit.
 */
public final class TavernTalkScreen extends KitScreen {

    /** The stage beside the talk, pixels wide. */
    static final int STAGE = 100;
    private static final int ACT = 96;

    private TavernTalk talk;
    private final Consumer<CustomPacketPayload> server;
    private TavernTalkWords.Topic topic;

    public TavernTalkScreen(TavernTalk talk, Consumer<CustomPacketPayload> server) {
        super(Component.translatable("citymustgrow.tavern.title", talk.tavern().village()));
        this.talk = talk;
        this.server = server;
        this.topic = TavernTalkWords.topics(talk).getFirst();
    }

    public TavernTalk talk() {
        return talk;
    }

    public TavernTalkWords.Topic topic() {
        return topic;
    }

    /** Asks about {@code asked}, as its button does. */
    public void ask(TavernTalkWords.Topic asked) {
        topic = asked;
        rebuild();
    }

    /** The server sent the talk again (after an act): shown in place, on the same topic. */
    public void update(TavernTalk fresh) {
        talk = fresh;
        if (!TavernTalkWords.topics(fresh).contains(topic)) {
            topic = TavernTalkWords.topics(fresh).getFirst();
        }
        rebuild();
    }

    /** Whether {@code other} is a talk with the same one. */
    public boolean with(TavernTalk other) {
        return talk.subject() == other.subject() && talk.id().equals(other.id()) && talk.tavern().tavern().equals(other.tavern().tavern());
    }

    @Override
    protected int maxWidth() {
        return 420;
    }

    @Override
    protected int maxHeight() {
        return 226;
    }

    @Override
    protected Widget build(Ui ui) {
        var view = talk.tavern();
        var title = ui.row(ui.text(getTitle(), Tone.ON_WOOD).width(Sizing.fill()),
                        ui.badge(Component.translatable("citymustgrow.tavern.purse", view.purse()), Tone.ACCENT),
                        ui.badge(Component.translatable("citymustgrow.tavern.retinue", view.retinue(), view.cap()),
                                view.retinue() < view.cap() ? Tone.GOOD : Tone.ALARM))
                .gap(4).width(Sizing.fill());
        Widget stage = Stages.of(ui, () -> Figures.of(-1, talk.face(), talk.gear()), () -> TavernTalkWords.name(talk),
                () -> TavernTalkWords.what(talk));
        var side = ui.column(stage).width(Sizing.fixed(STAGE)).height(Sizing.fill());
        var body = ui.row(side, words(ui).width(Sizing.fill()).height(Sizing.fill())).gap(4).alignAcross(Align.STRETCH);
        return ui.window(ui.framed(Frame.PLANK, title).width(Sizing.fill()), body.width(Sizing.fill()).height(Sizing.fixed(160)),
                ui.row(ui.text(Component.translatable("citymustgrow.tavern.talk.terms", view.hireDiscount(), view.wageDiscount(),
                        view.dailyWages()), Tone.MUTED).width(Sizing.fill()), ui.button(Component.translatable("gui.done"), this::onClose)
                        .width(Sizing.fixed(64))).gap(4).width(Sizing.fill()));
    }

    /** What they say, the topics under it and the act. */
    private Box words(Ui ui) {
        Box said = ui.column().gap(2).width(Sizing.fill());
        for (var line : TavernTalkWords.answer(talk, topic)) {
            said.add(ui.paragraph(line).width(Sizing.fill()));
        }
        var page = ui.framed(Frame.PAPER, said).width(Sizing.fill());
        page.grow();
        // The things one may ask, a row of their own (a companion has four), and the act under them.
        Box topics = ui.row().gap(2).width(Sizing.fill());
        // A traveller has one thing to say: no topics to pick.
        for (var asked : TavernTalkWords.topics(talk).size() > 1 ? TavernTalkWords.topics(talk) : List.<TavernTalkWords.Topic>of()) {
            Button button = ui.button(Component.translatable(asked.key()), () -> ask(asked)).enabled(() -> topic != asked);
            topics.add(button.width(Sizing.fill()));
        }
        var label = TavernTalkWords.price(talk)
                .<Component>map(price -> Component.translatable(TavernTalkWords.actKey(talk) + ".price", price))
                .orElse(Component.translatable(TavernTalkWords.actKey(talk)));
        Button act = ui.button(label, () -> TavernTalkWords.act(talk).ifPresent(server)).enabled(() -> TavernTalkWords.act(talk).isPresent());
        Widget acting = act.width(Sizing.fixed(ACT));
        TavernTalkWords.refused(talk).ifPresent(verdict -> acting.tooltip(TavernWords.why(verdict)));
        var under = ui.row(ui.muted(TavernTalkWords.status(talk)).width(Sizing.fill()), acting).gap(4).width(Sizing.fill());
        return TavernTalkWords.topics(talk).size() > 1 ? ui.column(page, topics, under).gap(3) : ui.column(page, under).gap(3);
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !talk.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }
}
