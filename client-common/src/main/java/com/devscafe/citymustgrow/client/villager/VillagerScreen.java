package com.devscafe.citymustgrow.client.villager;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.VillagerAsk;
import com.devscafe.citymustgrow.protocol.VillagerCard;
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
 */
public final class VillagerScreen extends Screen {

    private static final int WIDTH = 220;
    private static final int HEIGHT = 150;
    private static final int LINE = 11;
    private static final int PANEL = 0xD0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;

    private final VillagerCard card;
    private final Consumer<CustomPacketPayload> server;

    public VillagerScreen(VillagerCard card, Consumer<CustomPacketPayload> server) {
        super(Component.literal(card.name()));
        this.card = card;
        this.server = server;
    }

    /** One line of the card and its colour. */
    record Line(Component text, int color) {
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        var requests = Button.builder(Component.translatable("citymustgrow.villager.requests"), button -> {
                    server.accept(new VillagerAsk(card.entity(), VillagerAsk.What.REQUESTS));
                })
                .bounds(left + 6, top + HEIGHT - 26, 100, 20)
                .build();
        requests.active = card.requests();
        addRenderableWidget(requests);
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
        int y = top + 6 + LINE + 4;
        for (var line : lines(card)) {
            graphics.drawString(font, line.text(), left + 8, y, line.color());
            y += LINE;
        }
        super.render(graphics, mouseX, mouseY, partialTick);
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
