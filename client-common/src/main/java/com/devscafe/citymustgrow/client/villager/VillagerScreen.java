package com.devscafe.citymustgrow.client.villager;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.VillagerSays;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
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
 * A villager's card, opened by a use on one of a village's people (decision
 * villagers-oficios-e-governacao §5): who they are, their family, what they are at, and what the
 * player may ask them (their requests, for one who makes things to order). Villagers do not trade
 * here: a village trades at its merchant or its board. Closes when the player walks away.
 *
 * <p>Someone the census knows can be talked with, by topic, and given what the player holds
 * (decision conversas-e-relacoes): their answer shows on the card, with how they stand with the
 * player.
 */
public final class VillagerScreen extends KitScreen {

    /** The answer is wrapped to at most this many lines. */
    private static final int SPEECH_LINES = 3;

    private final VillagerCard card;
    private final Consumer<CustomPacketPayload> server;
    /** What they said last; none yet. */
    private Component speech;
    private int relation;
    private String band;

    public VillagerScreen(VillagerCard card, Consumer<CustomPacketPayload> server) {
        super(Component.literal(card.name()));
        this.card = card;
        this.server = server;
        this.relation = card.relation();
        this.band = card.band();
    }

    /** The topics on the card, in order, and their buttons' words. */
    static final List<VillagerAsk.What> TOPICS = List.of(VillagerAsk.What.NEWS, VillagerAsk.What.RUMOURS,
            VillagerAsk.What.WORK, VillagerAsk.What.FAMILY, VillagerAsk.What.PEOPLE, VillagerAsk.What.VILLAGE, VillagerAsk.What.FAVOUR);
    /** The gestures on the card: something done for them rather than said. */
    static final List<VillagerAsk.What> GESTURES = List.of(VillagerAsk.What.COMPLIMENT, VillagerAsk.What.JOKE,
            VillagerAsk.What.TEASE, VillagerAsk.What.COMFORT);
    /** Pressing, courting: what may follow a refusal or a friendship. */
    static final List<VillagerAsk.What> DEEDS = List.of(VillagerAsk.What.PERSUADE, VillagerAsk.What.INTIMIDATE,
            VillagerAsk.What.COURT, VillagerAsk.What.PROPOSE, VillagerAsk.What.ELOPE);
    /** Topic buttons in a row. */
    static final int PER_ROW = 4;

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

    /** One line of the card and the tone it is written in. */
    record Line(Component text, Tone tone) {
    }

    @Override
    protected int maxWidth() {
        return 300;
    }

    @Override
    protected int maxHeight() {
        return 290;
    }

    @Override
    protected Widget build(Ui ui) {
        var title = ui.row(ui.text(Component.literal(card.name()), Tone.ON_WOOD).width(Sizing.fill())).width(Sizing.fill());
        if (card.known()) {
            var standing = standing(band, relation);
            title.add(ui.badge(standing.text(), standing.tone()));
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
        var topics = ui.column().width(Sizing.fill());
        for (int row = 0; row < TOPICS.size(); row += PER_ROW) {
            var buttons = ui.row().width(Sizing.fill());
            for (var what : TOPICS.subList(row, Math.min(TOPICS.size(), row + PER_ROW))) {
                buttons.add(ui.button(Component.translatable("citymustgrow.villager.topic." + what.name().toLowerCase(Locale.ROOT)),
                        () -> server.accept(new VillagerAsk(card.entity(), what))).enabled(card::known).width(Sizing.fill()));
            }
            topics.add(buttons);
        }
        var gestures = ui.row().width(Sizing.fill());
        for (var what : GESTURES) {
            String key = "citymustgrow.villager.act." + what.name().toLowerCase(Locale.ROOT);
            gestures.add(ui.button(Component.translatable(key), () -> server.accept(new VillagerAsk(card.entity(), what)))
                    .enabled(card::known).tooltip(Component.translatable(key + ".tip")).width(Sizing.fill()));
        }
        topics.add(gestures);
        var deeds = ui.row().width(Sizing.fill());
        for (var what : DEEDS) {
            String key = "citymustgrow.villager.act." + what.name().toLowerCase(Locale.ROOT);
            deeds.add(ui.button(Component.translatable(key), () -> server.accept(new VillagerAsk(card.entity(), what)))
                    .enabled(card::known).tooltip(Component.translatable(key + ".tip")).width(Sizing.fill()));
        }
        topics.add(deeds);
        return ui.window(ui.framed(Frame.PLANK, title).width(Sizing.fill()), about,
                ui.framed(Frame.INSET, said).width(Sizing.fill())
                        .height(Sizing.fixed(SPEECH_LINES * ui.lineHeight() + ui.theme().inside(Frame.INSET).vertical())),
                topics,
                ui.footer(ui.button(Component.translatable("citymustgrow.villager.requests"),
                                () -> server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.REQUESTS))).enabled(card::requests),
                        ui.button(Component.translatable("citymustgrow.villager.gift"),
                                () -> server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.GIFT))).enabled(card::known)
                                .tooltip(Component.translatable("citymustgrow.villager.gift.tip")),
                        ui.spacer(),
                        ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64))));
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
