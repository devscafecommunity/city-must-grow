package com.devscafe.citymustgrow.client.contract;

import com.devscafe.citymustgrow.protocol.ContractMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * The contract's own screen (R1.25), drawn with vanilla's chest background, slot and villager sprites:
 * the inputs on the left, the template in the middle with the trade arrow, the outputs on the right,
 * and under them why it is or is not trading, today's trades against its daily ceiling, the village's
 * stock, the lease and the XP bar. Everything comes from the menu's synced data: the screen decides
 * nothing.
 */
public final class ContractScreen extends AbstractContainerScreen<ContractMenu> {

    private static final Identifier BACKGROUND = Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final Identifier SLOT = Identifier.withDefaultNamespace("container/slot");
    private static final Identifier ARROW = Identifier.withDefaultNamespace("container/villager/trade_arrow");
    private static final Identifier ARROW_STOPPED = Identifier.withDefaultNamespace("container/villager/trade_arrow_out_of_stock");
    private static final Identifier XP_BACKGROUND = Identifier.withDefaultNamespace("container/villager/experience_bar_background");
    private static final Identifier XP_CURRENT = Identifier.withDefaultNamespace("container/villager/experience_bar_current");

    /** The chest background's rows: six, so the panel has room for the halves and the state under them. */
    private static final int ROWS = 6;
    private static final int TOP = ROWS * 18 + 17;
    private static final int PANEL = 0xFFC6C6C6;
    private static final int TEXT = 0xFF404040;
    private static final int GOOD = 0xFF2E6B2E;
    private static final int BAD = 0xFF8B1A1A;
    private static final int STATUS_Y = 93;
    private static final int NUMBERS_Y = 104;
    private static final int XP_X = 8;
    private static final int XP_Y = 117;
    private static final int XP_WIDTH = 102;
    private static final int XP_HEIGHT = 5;
    private static final int ARROW_X = ContractMenu.TEMPLATE_X + 3;
    private static final int ARROW_Y = 50;
    private static final int MODE_Y = 64;
    private static final int LEVEL_Y = 75;
    private static final int CENTER_X = ContractMenu.TEMPLATE_X + 8;

    public ContractScreen(ContractMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = 114 + ROWS * 18;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        var hint = hint(mouseX, mouseY);
        if (!hint.isEmpty()) {
            graphics.setComponentTooltipForNextFrame(font, hint, mouseX, mouseY);
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, left, top, 0.0F, 0.0F, imageWidth, TOP, 256, 256);
        graphics.blit(RenderPipelines.GUI_TEXTURED, BACKGROUND, left, top + TOP, 0.0F, 126.0F, imageWidth, 96, 256, 256);
        // The chest's grid of slots goes under a plain panel: only the contract's own slots are drawn.
        graphics.fill(left + 7, top + 17, left + imageWidth - 7, top + TOP, PANEL);
        for (int index = 0; index < ContractMenu.SIZE; index++) {
            var slot = menu.slots.get(index);
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, SLOT, left + slot.x - 1, top + slot.y - 1, 18, 18);
        }
        boolean trading = menu.pause() == ContractMenu.Pause.NONE;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, trading ? ARROW : ARROW_STOPPED, left + ARROW_X, top + ARROW_Y, 10, 9);
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, XP_BACKGROUND, left + XP_X, top + XP_Y, XP_WIDTH, XP_HEIGHT);
        int filled = xpFilled();
        if (filled > 0) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, XP_CURRENT, XP_WIDTH, XP_HEIGHT, 0, 0, left + XP_X, top + XP_Y, filled, XP_HEIGHT);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        centered(graphics, Component.translatable(menu.selling() ? "citymustgrow.contract.screen.selling"
                : "citymustgrow.contract.screen.buying"), MODE_Y, TEXT);
        centered(graphics, Component.translatable("citymustgrow.contract.screen.level", menu.get(ContractMenu.LEVEL)), LEVEL_Y, TEXT);
        var pause = menu.pause();
        var status = Component.translatable(pause.key(), menu.get(ContractMenu.TIER), menu.get(ContractMenu.CAP),
                menu.get(ContractMenu.RENT));
        graphics.drawString(font, font.plainSubstrByWidth(status.getString(), imageWidth - 16), 8, STATUS_Y,
                pause == ContractMenu.Pause.NONE ? GOOD : BAD, false);
        var numbers = Component.translatable("citymustgrow.contract.screen.today", menu.get(ContractMenu.TRADES),
                        menu.get(ContractMenu.DAILY))
                .append(" · ")
                .append(Component.translatable("citymustgrow.contract.screen.stock", menu.get(ContractMenu.STOCK)));
        graphics.drawString(font, numbers, 8, NUMBERS_Y, TEXT, false);
        var lease = lease();
        graphics.drawString(font, lease, imageWidth - 8 - font.width(lease), XP_Y - 2, TEXT, false);
    }

    private Component lease() {
        return Component.translatable("citymustgrow.contract.screen.lease", menu.get(ContractMenu.RENT),
                menu.get(ContractMenu.LEASE_DAYS));
    }

    private void centered(GuiGraphics graphics, Component text, int y, int color) {
        graphics.drawString(font, text, CENTER_X - font.width(text) / 2, y, color, false);
    }

    /** Pixels of the XP bar to fill: the XP earned within the current level. */
    private int xpFilled() {
        int from = menu.get(ContractMenu.XP_FROM);
        int to = menu.get(ContractMenu.XP_TO);
        if (to <= from) {
            return XP_WIDTH;
        }
        int within = Math.max(0, Math.min(to - from, menu.get(ContractMenu.XP) - from));
        return within * XP_WIDTH / (to - from);
    }

    /** The explanations under the mouse: the level, the XP bar, the lease. */
    private List<Component> hint(int mouseX, int mouseY) {
        var lines = new ArrayList<Component>();
        if (isHovering(CENTER_X - 26, LEVEL_Y - 1, 52, 10, mouseX, mouseY)) {
            lines.add(menu.get(ContractMenu.TIER) == 0
                    ? Component.translatable("citymustgrow.contract.screen.plain")
                    : Component.translatable("citymustgrow.contract.screen.level_tooltip", menu.get(ContractMenu.LEVEL),
                            menu.get(ContractMenu.CAP), menu.get(ContractMenu.TIER)));
        } else if (isHovering(XP_X, XP_Y - 1, XP_WIDTH, XP_HEIGHT + 2, mouseX, mouseY)) {
            lines.add(Component.translatable("citymustgrow.contract.screen.xp", menu.get(ContractMenu.XP), menu.get(ContractMenu.XP_TO)));
        } else {
            var lease = lease();
            int width = font.width(lease);
            if (isHovering(imageWidth - 8 - width, XP_Y - 3, width, 10, mouseX, mouseY)) {
                lines.add(Component.translatable("citymustgrow.contract.screen.lease_tooltip", menu.get(ContractMenu.RENT),
                        menu.get(ContractMenu.LEASE_DAYS)));
            }
        }
        return lines;
    }
}
