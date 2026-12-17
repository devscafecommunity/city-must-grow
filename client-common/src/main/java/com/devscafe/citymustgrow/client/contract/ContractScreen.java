package com.devscafe.citymustgrow.client.contract;

import com.devscafe.citymustgrow.protocol.ContractMenu;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.KitContainerScreen;
import com.devscafe.citymustgrow.ui.widget.Ui;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

/**
 * The contract's own screen (R1.25), in the UI kit's theme (docs/decisions/ui-kit.md): the inputs
 * on the left, the template in the middle with the trade arrow, the outputs on the right, and under
 * them why it is or is not trading, today's trades against its daily ceiling, the village's stock,
 * the lease and the XP bar. Everything comes from the menu's synced data: the screen decides
 * nothing. Hovering the level, the XP bar or the lease explains it.
 */
public final class ContractScreen extends KitContainerScreen<ContractMenu> {

    private static final Identifier ARROW = Identifier.withDefaultNamespace("container/villager/trade_arrow");
    private static final Identifier ARROW_STOPPED = Identifier.withDefaultNamespace("container/villager/trade_arrow_out_of_stock");

    /** The rows the contract's half takes, as a chest of six: room for the halves and the state under them. */
    private static final int ROWS = 6;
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
    private static final int LINE = 10;

    public ContractScreen(ContractMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageHeight = 114 + ROWS * 18;
        this.inventoryLabelY = this.imageHeight - 94;
    }

    @Override
    protected List<Region> regions(Ui ui) {
        int width = imageWidth - 16;
        var level = ui.text(() -> Component.translatable("citymustgrow.contract.screen.level", menu.get(ContractMenu.LEVEL)),
                Tone.INK).centered();
        level.width(Sizing.fill());
        level.tooltip(() -> menu.get(ContractMenu.TIER) == 0
                ? Component.translatable("citymustgrow.contract.screen.plain")
                : Component.translatable("citymustgrow.contract.screen.level_tooltip", menu.get(ContractMenu.LEVEL),
                        menu.get(ContractMenu.CAP), menu.get(ContractMenu.TIER)));
        var xp = ui.gauge(this::xp, () -> Tone.GOOD);
        xp.tooltip(() -> Component.translatable("citymustgrow.contract.screen.xp", menu.get(ContractMenu.XP), menu.get(ContractMenu.XP_TO)));
        var lease = ui.text(this::lease, Tone.INK);
        lease.width(Sizing.fill());
        lease.tooltip(() -> Component.translatable("citymustgrow.contract.screen.lease_tooltip", menu.get(ContractMenu.RENT),
                menu.get(ContractMenu.LEASE_DAYS)));
        int leaseX = XP_X + XP_WIDTH + 6;
        return List.of(
                new Region(new Rect(CENTER_X - 40, MODE_Y, 80, LINE), ui.text(() -> Component.translatable(menu.selling()
                        ? "citymustgrow.contract.screen.selling" : "citymustgrow.contract.screen.buying"), Tone.TITLE).centered()),
                new Region(new Rect(CENTER_X - 30, LEVEL_Y - 1, 60, LINE), level),
                new Region(new Rect(8, STATUS_Y, width, LINE), ui.text(this::status, Tone.INK)
                        .tone(() -> menu.pause() == ContractMenu.Pause.NONE ? Tone.GOOD : Tone.ALARM)),
                new Region(new Rect(8, NUMBERS_Y, width, LINE), ui.text(this::numbers, Tone.INK)),
                new Region(new Rect(XP_X, XP_Y, XP_WIDTH, XP_HEIGHT), xp),
                new Region(new Rect(leaseX, XP_Y - 2, imageWidth - 8 - leaseX, LINE), lease));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        super.renderBg(graphics, partialTick, mouseX, mouseY);
        boolean trading = menu.pause() == ContractMenu.Pause.NONE;
        graphics.blitSprite(RenderPipelines.GUI_TEXTURED, trading ? ARROW : ARROW_STOPPED, leftPos + ARROW_X, topPos + ARROW_Y, 10, 9);
    }

    private Component status() {
        return Component.translatable(menu.pause().key(), menu.get(ContractMenu.TIER), menu.get(ContractMenu.CAP),
                menu.get(ContractMenu.RENT));
    }

    private Component numbers() {
        return Component.translatable("citymustgrow.contract.screen.today", menu.get(ContractMenu.TRADES), menu.get(ContractMenu.DAILY))
                .append(" · ")
                .append(Component.translatable("citymustgrow.contract.screen.stock", menu.get(ContractMenu.STOCK)));
    }

    private Component lease() {
        return Component.translatable("citymustgrow.contract.screen.lease", menu.get(ContractMenu.RENT),
                menu.get(ContractMenu.LEASE_DAYS));
    }

    /** How far through its level the XP is: the XP earned within the current level, of what the level takes. */
    private double xp() {
        int from = menu.get(ContractMenu.XP_FROM);
        int to = menu.get(ContractMenu.XP_TO);
        if (to <= from) {
            return 1.0;
        }
        int within = Math.max(0, Math.min(to - from, menu.get(ContractMenu.XP) - from));
        return within / (double) (to - from);
    }
}
