package com.devscafe.citymustgrow.client.formation;

import com.devscafe.citymustgrow.protocol.FormationState;
import java.util.function.Supplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;

/**
 * The formations on the HUD (decision formacoes §4): the orders' menu open on the left, numbered as
 * the keys that pick each line; and, while the player commands anyone, a line per class of troops
 * in the bottom-right corner, above the hotbar, with how many men and their standing orders.
 */
public final class FormationHud {

    /** The HUD layer's id on both loaders. */
    public static final Identifier ID = Identifier.fromNamespaceAndPath("citymustgrow", "formations");

    private static final int MARGIN = 4;
    private static final int PADDING = 4;
    private static final int LINE = 11;
    private static final int BACKGROUND = 0xB0201810;
    private static final int TITLE = 0xFFE8C860;
    private static final int TEXT = 0xFFE8E0D0;
    private static final int KEY = 0xFFFFD070;
    private static final int HINT = 0xFFA09080;
    static final String SEPARATOR = " \u00b7 ";
    /** The hotbar, the hearts and the food take this much of the bottom. */
    private static final int ABOVE_HOTBAR = 50;

    private final OrderMenu menu;
    private final Supplier<FormationState> state;

    public FormationHud(OrderMenu menu, Supplier<FormationState> state) {
        this.menu = menu;
        this.state = state;
    }

    /** Loader HUD hook. */
    public void render(GuiGraphics graphics, DeltaTracker delta) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.options.hideGui || minecraft.getDebugOverlay().showDebugScreen()) {
            return;
        }
        if (menu.open()) {
            menu(graphics, minecraft.font);
        }
        standing(graphics, minecraft.font, state.get());
    }

    private void menu(GuiGraphics graphics, Font font) {
        var title = menu.title().stream().map(Component::translatable).toList();
        var entries = menu.entries();
        var hint = Component.translatable(menu.hint(), FormationKeys.MENU.getTranslatedKeyMessage());
        int width = Math.max(font.width(hint), Math.max(title.stream().mapToInt(font::width).max().orElse(0),
                entries.stream().mapToInt(entry -> font.width(entry.key() + "  ") + font.width(Component.translatable(entry.words())))
                        .max().orElse(0))) + 2 * PADDING;
        int lines = title.size() + entries.size() + 1;
        int height = lines * LINE + 2 * PADDING + 2;
        int top = (graphics.guiHeight() - height) / 2;
        graphics.fill(MARGIN, top, MARGIN + width, top + height, BACKGROUND);
        int y = top + PADDING;
        for (var line : title) {
            graphics.drawString(font, line, MARGIN + PADDING, y, TITLE);
            y += LINE;
        }
        y += 2;
        for (var entry : entries) {
            var number = entry.key() + "  ";
            graphics.drawString(font, number, MARGIN + PADDING, y, KEY);
            graphics.drawString(font, Component.translatable(entry.words()), MARGIN + PADDING + font.width(number), y, TEXT);
            y += LINE;
        }
        graphics.drawString(font, hint, MARGIN + PADDING, y, HINT);
    }

    private static void standing(GuiGraphics graphics, Font font, FormationState state) {
        var lines = state.lines().stream().map(FormationHud::line).toList();
        // Bottom right, above the hotbar, the hearts and the food: clear of the minimap and the toasts.
        int top = graphics.guiHeight() - ABOVE_HOTBAR - lines.size() * LINE;
        for (int i = 0; i < lines.size(); i++) {
            var line = lines.get(i);
            int width = font.width(line);
            int y = top + i * LINE;
            graphics.fill(graphics.guiWidth() - MARGIN - width - 2 * PADDING, y - 2, graphics.guiWidth() - MARGIN, y + LINE - 2, BACKGROUND);
            graphics.drawString(font, line, graphics.guiWidth() - MARGIN - PADDING - width, y, TEXT);
        }
    }

    /** "Infantry (4): Hold · Shield wall · Fire at will · Mounted". */
    static Component line(FormationState.Line line) {
        MutableComponent text = Component.translatable(FormationWords.PREFIX + "line", Component.translatable(FormationWords.group(line.group())),
                line.count());
        for (int i = 0; i < line.standing().size(); i++) {
            text.append(i == 0 ? " " : SEPARATOR).append(Component.translatable(FormationWords.standing(line.standing().get(i))));
        }
        return text;
    }
}
