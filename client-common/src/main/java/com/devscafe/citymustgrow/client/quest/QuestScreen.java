package com.devscafe.citymustgrow.client.quest;

import com.devscafe.citymustgrow.client.map.MapMarkers;
import com.devscafe.citymustgrow.protocol.QuestAct;
import com.devscafe.citymustgrow.protocol.QuestList;
import com.devscafe.citymustgrow.protocol.QuestView;
import com.devscafe.citymustgrow.protocol.Spoken;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.Widget;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * A list of missions (decision missoes §6): the village board's, what the village offers, taken
 * from here; or the player's journal, what they took, the people still to talk to, the days left and
 * how each ended, given up from here. The list on the left, the one picked on the right.
 */
public final class QuestScreen extends KitScreen {

    private QuestList list;
    private final Consumer<CustomPacketPayload> server;
    private final Consumer<String> showOnMap;
    private final BooleanSupplier hasMap;
    private int picked;

    public QuestScreen(QuestList list, Consumer<CustomPacketPayload> server) {
        this(list, server, key -> { }, () -> false);
    }

    /**
     * The list, and its missions shown on the kingdom's map by their key ({@code showOnMap}) while the
     * player carries one ({@code hasMap}).
     */
    public QuestScreen(QuestList list, Consumer<CustomPacketPayload> server, Consumer<String> showOnMap, BooleanSupplier hasMap) {
        super(Component.translatable(list.kind() == QuestList.Kind.BOARD ? "citymustgrow.quest.board" : "citymustgrow.quest.journal",
                list.title()));
        this.list = list;
        this.server = server;
        this.showOnMap = showOnMap;
        this.hasMap = hasMap;
    }

    public QuestList.Kind kind() {
        return list.kind();
    }

    /** The server sent the list again: shown in place, the same mission picked if it is still there. */
    public void update(QuestList fresh) {
        var before = chosen().map(quest -> key(quest));
        list = fresh;
        picked = before.flatMap(key -> java.util.stream.IntStream.range(0, list.quests().size())
                .filter(index -> key(list.quests().get(index)).equals(key)).boxed().findFirst()).orElse(0);
        rebuild();
    }

    private static String key(QuestView quest) {
        return quest.id() != 0 ? Long.toString(quest.id()) : quest.origin();
    }

    /** The mission picked, if the list has any (client tests). */
    public Optional<QuestView> chosen() {
        return picked < list.quests().size() ? Optional.of(list.quests().get(picked)) : Optional.empty();
    }

    /** Picks the mission at {@code index} (client tests). */
    public void pick(int index) {
        picked = index;
        rebuild();
    }

    @Override
    protected int maxWidth() {
        return 380;
    }

    @Override
    protected int maxHeight() {
        return 250;
    }

    @Override
    protected Widget build(Ui ui) {
        var title = ui.framed(Frame.PLANK, ui.text(getTitle(), Tone.ON_WOOD).width(Sizing.fill())).width(Sizing.fill());
        Widget body;
        if (list.quests().isEmpty()) {
            body = ui.framed(Frame.PAPER, ui.text(Component.translatable(list.kind() == QuestList.Kind.BOARD
                    ? "citymustgrow.quest.board.none" : "citymustgrow.quest.journal.none"), Tone.MUTED).wrap().width(Sizing.fill()))
                    .width(Sizing.fill()).grow();
        } else {
            var quests = ui.list(list::quests, ui.lineHeight() + 3, (quest, index) -> ui.listRow(
                    ui.text(words(quest.title()), tone(quest)).width(Sizing.fill())).tooltip(words(quest.title())))
                    .selected(quest -> list.quests().indexOf(quest) == picked)
                    .onPick(quest -> pick(list.quests().indexOf(quest)));
            quests.width(Sizing.fill(2)).grow();
            body = ui.row(quests, details(ui, chosen().orElseThrow()).width(Sizing.fill(3)).height(Sizing.fill())).gap(4)
                    .width(Sizing.fill()).grow()
                    .alignAcross(Align.STRETCH);
        }
        var footer = ui.footer();
        chosen().ifPresent(quest -> footer.add(action(ui, quest), onMap(ui, quest)));
        footer.add(ui.spacer(), ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64)));
        return ui.window(title, body, footer);
    }

    /**
     * A mission's page: who asks and where, the days, what the giver said, the people to talk to,
     * how it ended. Also the identity tag's missions tab (decision ficha-do-jogador).
     */
    public static Box details(Ui ui, QuestView quest) {
        var lines = new ArrayList<Widget>();
        lines.add(ui.heading(words(quest.title())));
        lines.add(ui.text(Component.translatable("citymustgrow.quest.asked_by", quest.giver(), quest.village()), Tone.MUTED));
        lines.add(ui.text(days(quest), quest.state() == QuestView.State.ACTIVE && quest.days() >= 0 && quest.days() <= 1 ? Tone.ALARM : Tone.INK));
        lines.add(ui.text(words(quest.pitch()), Tone.INK).wrap().maxLines(3).width(Sizing.fill()));
        for (var step : quest.steps()) {
            lines.add(ui.text(Component.translatable(step.done() ? "citymustgrow.quest.step.done"
                            : step.required() ? "citymustgrow.quest.step.todo" : "citymustgrow.quest.step.maybe", words(step.hint())),
                    step.done() ? Tone.GOOD : step.required() ? Tone.INK : Tone.MUTED).wrap().maxLines(2).width(Sizing.fill()));
        }
        if (quest.state() == QuestView.State.ACTIVE && !quest.choices().isEmpty()) {
            lines.add(ui.text(Component.translatable("citymustgrow.quest.settle_with", quest.giver()), Tone.ACCENT).wrap()
                    .width(Sizing.fill()));
        }
        if (quest.state() == QuestView.State.DONE) {
            lines.add(ui.text(Component.translatable("citymustgrow.quest.ended", words(quest.outcome())), Tone.GOOD).wrap()
                    .width(Sizing.fill()));
        }
        Box column = ui.column().gap(2).width(Sizing.fill());
        lines.forEach(column::add);
        return ui.framed(Frame.PAPER, column);
    }

    private static Component days(QuestView quest) {
        return switch (quest.state()) {
            case OFFERED -> Component.translatable("citymustgrow.quest.days_given", quest.days());
            case ACTIVE -> quest.days() < 0 ? Component.translatable("citymustgrow.quest.no_hurry")
                    : Component.translatable("citymustgrow.quest.days_left", quest.days());
            case DONE -> Component.translatable("citymustgrow.quest.state.done");
            case FAILED -> Component.translatable("citymustgrow.quest.state.failed");
        };
    }

    /** Take it, at the board; give it up, in the journal. */
    private Widget action(Ui ui, QuestView quest) {
        if (list.kind() == QuestList.Kind.BOARD) {
            return ui.button(Component.translatable("citymustgrow.quest.accept"), () -> server.accept(new QuestAct(
                    QuestAct.Action.ACCEPT, QuestAct.BOARD_ENTITY, 0, quest.origin())));
        }
        return ui.button(Component.translatable("citymustgrow.quest.abandon"), () -> server.accept(new QuestAct(
                QuestAct.Action.ABANDON, QuestAct.BOARD_ENTITY, quest.id(), "")))
                .enabled(() -> quest.state() == QuestView.State.ACTIVE && quest.id() >= 0)
                .tooltip(Component.translatable(quest.id() < 0 ? "citymustgrow.quest.abandon.master" : "citymustgrow.quest.abandon.tip"));
    }

    /** Shows the mission on the kingdom's map: one being done or offered, while the player carries a map. */
    private Widget onMap(Ui ui, QuestView quest) {
        boolean placed = quest.state() == QuestView.State.ACTIVE || quest.state() == QuestView.State.OFFERED;
        return ui.button(Component.translatable("citymustgrow.quest.show_on_map"),
                        () -> showOnMap.accept(MapMarkers.questKey(quest.id(), quest.origin())))
                .enabled(() -> placed && hasMap.getAsBoolean())
                .tooltip(() -> Component.translatable(hasMap.getAsBoolean() ? "citymustgrow.quest.show_on_map.tip"
                        : "citymustgrow.quest.show_on_map.no_map"));
    }

    private static Tone tone(QuestView quest) {
        return switch (quest.state()) {
            case OFFERED, ACTIVE -> Tone.INK;
            case DONE -> Tone.GOOD;
            case FAILED -> Tone.MUTED;
        };
    }

    public static Component words(Spoken line) {
        return QuestWords.of(line);
    }

    /** The missions shown, in order (client tests). */
    public List<QuestView> quests() {
        return list.quests();
    }
}
