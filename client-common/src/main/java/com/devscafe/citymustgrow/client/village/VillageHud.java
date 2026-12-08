package com.devscafe.citymustgrow.client.village;

import com.devscafe.citymustgrow.protocol.VillageStatus;
import java.util.ArrayList;
import java.util.function.Supplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * A small panel in the top-left corner while the player stands in a village: its name, people,
 * guards, alarm and what it is building, and the key that opens its book. Nothing to click: the
 * player watches the village, the village decides.
 */
public final class VillageHud {

    /** The HUD layer's id on both loaders. */
    public static final Identifier ID = Identifier.fromNamespaceAndPath("citymustgrow", "village_status");

    private static final int MARGIN = 4;
    private static final int PADDING = 3;
    private static final int LINE = 10;
    private static final int BACKGROUND = 0x90000000;
    private static final int NAME = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int ALARM = 0xFFFF5555;
    private static final int HINT = 0xFF909090;

    private final Supplier<VillageStatus> status;

    public VillageHud(Supplier<VillageStatus> status) {
        this.status = status;
    }

    /** Loader HUD hook. */
    public void render(GuiGraphics graphics, DeltaTracker delta) {
        var minecraft = Minecraft.getInstance();
        var current = status.get();
        if (!current.inside() || minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        var lines = new ArrayList<Line>();
        lines.add(new Line(Component.literal(current.name()), NAME));
        lines.add(new Line(Component.translatable("citymustgrow.hud.level",
                Component.translatableWithFallback("citymustgrow.level." + current.level(), "level " + current.level()),
                current.level()), TEXT));
        lines.add(new Line(Component.translatable("citymustgrow.hud.people", current.population(), current.homes(),
                current.guards()), TEXT));
        if (current.alarm() || current.threats() > 0) {
            lines.add(new Line(current.alarm()
                    ? Component.translatable("citymustgrow.hud.alarm", current.threats())
                    : Component.translatable("citymustgrow.hud.threats", current.threats()), ALARM));
        }
        if (current.constructing()) {
            lines.add(new Line(Component.translatable("citymustgrow.hud.building",
                    VillageNames.building(current.building()), current.progress()), TEXT));
        }
        lines.add(new Line(Component.translatable("citymustgrow.hud.book", VillageKeys.OPEN_BOOK.getTranslatedKeyMessage()),
                HINT));
        var font = minecraft.font;
        int width = lines.stream().mapToInt(line -> font.width(line.text())).max().orElse(0) + 2 * PADDING;
        int height = lines.size() * LINE + 2 * PADDING - 1;
        graphics.fill(MARGIN, MARGIN, MARGIN + width, MARGIN + height, BACKGROUND);
        for (int i = 0; i < lines.size(); i++) {
            graphics.drawString(font, lines.get(i).text(), MARGIN + PADDING, MARGIN + PADDING + i * LINE,
                    lines.get(i).color());
        }
    }

    private record Line(Component text, int color) {
    }
}
