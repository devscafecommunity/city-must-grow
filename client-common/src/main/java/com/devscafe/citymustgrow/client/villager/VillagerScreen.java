package com.devscafe.citymustgrow.client.villager;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
import com.devscafe.citymustgrow.protocol.VillagerSays;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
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
public final class VillagerScreen extends Screen {

    private static final int WIDTH = 300;
    private static final int HEIGHT = 236;
    /** The answer is wrapped to at most this many lines. */
    private static final int SPEECH_LINES = 4;
    private static final int SPEECH = 0xFFF0E6C8;
    private static final int LINE = 11;
    private static final int PANEL = 0xD0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;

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
            VillagerAsk.What.WORK, VillagerAsk.What.FAMILY, VillagerAsk.What.VILLAGE, VillagerAsk.What.FAVOUR);

    /** The server's answer to what the player asked: shown if it is this card's person's. */
    public void said(VillagerSays says) {
        if (says.entity() != card.entity()) {
            return;
        }
        var language = net.minecraft.locale.Language.getInstance();
        speech = says.line().component(VillageNames::job, language.has(says.line().key()));
        relation = says.relation();
        band = says.band();
    }

    /** What they said last, if anything (client tests). */
    public java.util.Optional<Component> speech() {
        return java.util.Optional.ofNullable(speech);
    }

    /** One line of the card and its colour. */
    record Line(Component text, int color) {
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        int column = (WIDTH - 12 - 8) / 3;
        for (int i = 0; i < TOPICS.size(); i++) {
            var what = TOPICS.get(i);
            var topic = Button.builder(Component.translatable("citymustgrow.villager.topic." + what.name().toLowerCase(java.util.Locale.ROOT)),
                            button -> server.accept(new VillagerAsk(card.entity(), what)))
                    .bounds(left + 6 + (i % 3) * (column + 4), top + HEIGHT - 74 + (i / 3) * 22, column, 20)
                    .build();
            topic.active = card.known();
            addRenderableWidget(topic);
        }
        var requests = Button.builder(Component.translatable("citymustgrow.villager.requests"), button -> {
                    server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.REQUESTS));
                })
                .bounds(left + 6, top + HEIGHT - 26, 90, 20)
                .build();
        requests.active = card.requests();
        addRenderableWidget(requests);
        var gift = Button.builder(Component.translatable("citymustgrow.villager.gift"),
                        button -> server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.GIFT)))
                .bounds(left + 100, top + HEIGHT - 26, 130, 20)
                .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("citymustgrow.villager.gift.tip")))
                .build();
        gift.active = card.known();
        addRenderableWidget(gift);
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(left + WIDTH - 66, top + HEIGHT - 26, 60, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        graphics.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BORDER);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.drawString(font, card.name(), left + 6, top + 6, TITLE);
        if (card.known()) {
            var standing = standing(band, relation);
            graphics.drawString(font, standing.text(), left + WIDTH - 6 - font.width(standing.text()), top + 6, standing.color());
        }
        int y = top + 6 + LINE + 4;
        for (var line : lines(card)) {
            graphics.drawString(font, line.text(), left + 8, y, line.color());
            y += LINE;
        }
        int talk = top + HEIGHT - 80 - SPEECH_LINES * (LINE - 1);
        graphics.fill(left + 6, talk - 3, left + WIDTH - 6, top + HEIGHT - 78, 0x60000000);
        var said = speech != null ? speech : Component.translatable(card.known() ? "citymustgrow.villager.talk_hint"
                : "citymustgrow.villager.stranger");
        int row = talk;
        for (var wrapped : font.split(said, WIDTH - 20).stream().limit(SPEECH_LINES).toList()) {
            graphics.drawString(font, wrapped, left + 10, row, speech != null ? SPEECH : MUTED);
            row += LINE - 1;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    /** How they stand with the player, worded and coloured by its band. */
    static Line standing(String band, int relation) {
        int color = switch (band) {
            case "hostile" -> 0xFFE05050;
            case "wary" -> 0xFFE0A050;
            case "friendly" -> 0xFFA0E080;
            case "friend", "confidant" -> 0xFF60E060;
            default -> TEXT;
        };
        return new Line(Component.translatable("citymustgrow.villager.relation",
                Component.translatableWithFallback("citymustgrow.villager.band." + band, band), relation), color);
    }

    /** What the card says, top to bottom. */
    static List<Line> lines(VillagerCard card) {
        var lines = new ArrayList<Line>();
        if (!card.village().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.of", card.village()), TEXT));
        }
        if (card.serving()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.serving", VillageNames.job(card.profession())), TEXT));
            if (!card.trade().isEmpty()) {
                lines.add(new Line(Component.translatable("citymustgrow.villager.trade", VillageNames.job(card.trade())), MUTED));
            }
        } else if (card.baby()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.child"), TEXT));
        } else if (card.profession().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.no_profession"), TEXT));
        } else {
            lines.add(new Line(Component.translatable("citymustgrow.villager.profession", VillageNames.job(card.profession()),
                    Component.translatable("merchant.level." + card.level())), TEXT));
        }
        lines.add(new Line(Component.translatableWithFallback("citymustgrow.villager.activity." + card.activity(),
                card.activity()), TEXT));
        lines.add(new Line(Component.translatable(card.home() ? "citymustgrow.villager.home" : "citymustgrow.villager.homeless"),
                card.home() ? TEXT : MUTED));
        if (!card.spouse().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.spouse", card.spouse()), TEXT));
        }
        if (!card.parents().isEmpty()) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.parents", String.join(", ", card.parents())), TEXT));
        }
        if (card.children() > 0) {
            lines.add(new Line(Component.translatable("citymustgrow.villager.children", card.children()), TEXT));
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

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
