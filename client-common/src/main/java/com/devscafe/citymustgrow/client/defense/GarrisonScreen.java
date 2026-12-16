package com.devscafe.citymustgrow.client.defense;

import com.devscafe.citymustgrow.client.village.VillageNames;
import com.devscafe.citymustgrow.protocol.GarrisonPanel;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The garrison of a village, at its strategist's table (decision villagers-oficios-e-governacao §5):
 * how many defend it of how many it may field, how ready they are, each one with their weapon,
 * armor, health and what they were last told, and what threatens the village now and lately.
 * Read-only; clicking one near points them out in the world.
 */
public final class GarrisonScreen extends Screen {

    private static final int WIDTH = 340;
    private static final int HEIGHT = 230;
    private static final int ROW = 18;
    private static final int LIST_TOP = 78;
    /** Rows that fit in the list. */
    static final int ROWS = 6;
    private static final int PANEL = 0xD0101010;
    private static final int BORDER = 0xFF6B5A3A;
    private static final int TITLE = 0xFFFFD866;
    private static final int TEXT = 0xFFE0E0E0;
    private static final int MUTED = 0xFF909090;
    private static final int ALARM = 0xFFFF5555;
    private static final int GOOD = 0xFF77DD77;
    private static final int BAR_BACK = 0xFF3A1010;
    private static final int BAR = 0xFFCC3333;
    private static final int HOVER = 0x40FFFFFF;

    private final GarrisonPanel panel;
    private final IntConsumer pointOut;
    private int scroll;

    public GarrisonScreen(GarrisonPanel panel, IntConsumer pointOut) {
        super(Component.translatable("citymustgrow.garrison.title", panel.village()));
        this.panel = panel;
        this.pointOut = pointOut;
    }

    public GarrisonPanel panel() {
        return panel;
    }

    @Override
    protected void init() {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                .bounds(left + WIDTH - 66, top + HEIGHT - 20, 60, 16).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        int x = left + 6;
        graphics.fill(left - 1, top - 1, left + WIDTH + 1, top + HEIGHT + 1, BORDER);
        graphics.fill(left, top, left + WIDTH, top + HEIGHT, PANEL);
        graphics.drawString(font, title, x, top + 6, TITLE);
        int readiness = panel.readiness();
        graphics.drawString(font, Component.translatable("citymustgrow.garrison.serving", panel.serving(), panel.cap(),
                panel.population(), readiness), x, top + 18, readiness >= 75 ? GOOD : readiness >= 40 ? TEXT : ALARM);
        graphics.drawString(font, panel.alarm() ? Component.translatable("citymustgrow.garrison.alarm")
                : Component.translatable("citymustgrow.garrison.calm"), x, top + 29, panel.alarm() ? ALARM : GOOD);
        graphics.drawString(font, clip(threats(), WIDTH - 12), x, top + 40, panel.threats().isEmpty() ? TEXT : ALARM);
        var lately = panel.lately();
        graphics.drawString(font, lately.quiet() ? Component.translatable("citymustgrow.book.lately.quiet")
                : Component.translatable("citymustgrow.garrison.lately", lately.hostilesSeen(), lately.hostilesKilled(),
                        lately.villagersKilled(), lately.buildingsDamaged()), x, top + 51, lately.quiet() ? MUTED : TEXT);
        graphics.drawString(font, Component.translatable("citymustgrow.garrison.golems", panel.golems()), x + 230, top + 29, TEXT);
        int y = top + LIST_TOP;
        graphics.drawString(font, Component.translatable("citymustgrow.census.column.name"), x + 20, y - 11, MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.garrison.column.order"), x + 190, y - 11, MUTED);
        graphics.drawString(font, Component.translatable("citymustgrow.census.column.health"), x + 270, y - 11, MUTED);
        if (panel.guards().isEmpty()) {
            graphics.drawString(font, Component.translatable("citymustgrow.garrison.none"), x, y + 4, MUTED);
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        for (int i = 0; i < Math.min(ROWS, panel.guards().size() - scroll); i++) {
            var guard = panel.guards().get(scroll + i);
            int rowY = y + i * ROW;
            if (guard.loaded() && mouseX >= x && mouseX < left + WIDTH - 6 && mouseY >= rowY && mouseY < rowY + ROW) {
                graphics.fill(x - 2, rowY, left + WIDTH - 4, rowY + ROW - 1, HOVER);
                graphics.setTooltipForNextFrame(font, Component.translatable("citymustgrow.census.point_out"), mouseX, mouseY);
            }
            var weapon = VillageNames.item(guard.weapon());
            if (weapon != Items.AIR) {
                graphics.renderItem(new ItemStack(weapon), x, rowY);
            }
            int color = guard.loaded() ? TEXT : MUTED;
            graphics.drawString(font, clip(Component.literal(guard.name()), 160), x + 20, rowY, color);
            var office = guard.lent() ? Component.translatable("citymustgrow.garrison.lent", VillageNames.job(guard.office()))
                    : VillageNames.job(guard.office());
            graphics.drawString(font, clip(guard.armor() > 0
                    ? Component.translatable("citymustgrow.garrison.office_armor", office, guard.armor()) : office, 160),
                    x + 20, rowY + 9, MUTED);
            graphics.drawString(font, clip(order(guard), 76), x + 190, rowY + 4, color);
            int barX = x + 270;
            int barWidth = 50;
            graphics.fill(barX, rowY + 5, barX + barWidth, rowY + 10, BAR_BACK);
            graphics.fill(barX, rowY + 5, barX + barWidth * Math.max(0, Math.min(100, guard.health())) / 100, rowY + 10, BAR);
        }
        if (panel.guards().size() > ROWS) {
            graphics.drawString(font, Component.translatable("citymustgrow.census.more", scroll + 1,
                    Math.min(panel.guards().size(), scroll + ROWS), panel.guards().size()), x, top + HEIGHT - 16, MUTED);
        }
    }

    /** The hostiles the village knows of now: "3 Zombie, 1 Skeleton", or none. */
    Component threats() {
        if (panel.threats().isEmpty()) {
            return Component.translatable("citymustgrow.garrison.threats.none");
        }
        var list = Component.empty();
        for (int i = 0; i < panel.threats().size(); i++) {
            var threat = panel.threats().get(i);
            list.append(i == 0 ? "" : ", ").append(Component.translatable("citymustgrow.garrison.threat", threat.amount(),
                    VillageNames.entity(threat.id())));
        }
        return Component.translatable("citymustgrow.garrison.threats", list);
    }

    /** What the guard was last told, or "away" when not near. */
    static Component order(GarrisonPanel.Guard guard) {
        if (!guard.loaded()) {
            return Component.translatable("citymustgrow.census.away");
        }
        return guard.order().isEmpty() ? Component.translatable("citymustgrow.garrison.order.none")
                : Component.translatableWithFallback("citymustgrow.garrison.order." + guard.order(), guard.order());
    }

    private FormattedCharSequence clip(Component text, int most) {
        var lines = font.split(text, most);
        return lines.isEmpty() ? FormattedCharSequence.EMPTY : lines.get(0);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int most = Math.max(0, panel.guards().size() - ROWS);
        scroll = (int) Math.max(0, Math.min(most, scroll - Math.signum(vertical)));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        int left = (width - WIDTH) / 2;
        int top = (height - HEIGHT) / 2;
        int row = (int) Math.floor((event.y() - (top + LIST_TOP)) / ROW);
        if (event.x() >= left + 4 && event.x() < left + WIDTH - 4 && row >= 0 && row < ROWS
                && scroll + row < panel.guards().size() && panel.guards().get(scroll + row).loaded()) {
            pointOut.accept(panel.guards().get(scroll + row).entity());
            onClose();
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        var player = minecraft == null ? null : minecraft.player;
        if (player != null && !panel.anchor().reaches(player.getX(), player.getY(), player.getZ())) {
            onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
