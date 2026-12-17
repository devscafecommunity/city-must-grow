package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Layout;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.render.GuiCanvas;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Theme;
import com.devscafe.citymustgrow.ui.theme.Themes;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/**
 * A screen with slots (a chest, a trade) in the kit's theme: the window and a sunken square under
 * each of the menu's slots, wherever the menu put them, and the titles in the theme's ink. What
 * else it shows is a few {@link Region}s, each a widget laid out in its own box of the window, kept
 * clear of the slots by the screen; the pointer reaches them before the slots.
 */
public abstract class KitContainerScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {

    /** A widget in a box of the window, the box counted from the window's top left. */
    public record Region(Rect box, Widget widget) {
    }

    /**
     * How far the window's frame reaches out past the menu's own area: the game lays a container
     * out for a border of seven pixels, the kit's wooden frame is wider, so it is drawn round it
     * and the slots and titles stay on the parchment.
     */
    static final int OUTSET = 6;

    private final Theme theme;
    private Ui ui;
    private final List<Region> regions = new ArrayList<>();
    private Widget captured;

    protected KitContainerScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.theme = Themes.PARCHMENT;
    }

    /** The regions of the window, built anew whenever the screen is laid out. */
    protected abstract List<Region> regions(Ui ui);

    /** Whether the window's title is written at its usual place (a screen with a region for it says no). */
    protected boolean writesTitle() {
        return true;
    }

    protected final Ui ui() {
        return ui;
    }

    protected final Theme theme() {
        return theme;
    }

    @Override
    protected void init() {
        super.init();
        ui = new Ui(theme, font, () -> minecraft.getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)));
        rebuild();
    }

    /** Builds the regions again and lays them out. */
    protected final void rebuild() {
        regions.forEach(region -> region.widget().all().forEach(node -> {
            if (node instanceof TextField field) {
                removeWidget(field.box());
            }
        }));
        regions.clear();
        captured = null;
        regions.addAll(regions(ui));
        for (var region : regions) {
            var box = region.box();
            Layout.solve(region.widget(), new Rect(leftPos + box.x(), topPos + box.y(), box.width(), box.height()));
            for (var node : region.widget().all()) {
                if (node instanceof TextField field) {
                    field.place();
                    addRenderableWidget(field.box());
                }
            }
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        var canvas = new GuiCanvas(graphics, font, theme);
        canvas.frame(Frame.WINDOW, new Rect(leftPos - OUTSET, topPos - OUTSET, imageWidth + OUTSET * 2, imageHeight + OUTSET * 2));
        for (var slot : menu.slots) {
            if (slot.isActive()) {
                canvas.frame(Frame.SLOT, new Rect(leftPos + slot.x - 1, topPos + slot.y - 1, 18, 18));
            }
        }
        boolean held = minecraft != null
                && org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), 0) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        var pointer = new Widget.Pointer(mouseX, mouseY, held);
        regions.forEach(region -> region.widget().draw(canvas, pointer));
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        if (writesTitle()) {
            graphics.drawString(font, title, titleLabelX, titleLabelY, theme.color(Tone.TITLE), false);
        }
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, theme.color(Tone.MUTED), false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        ui.shift(event.hasShiftDown());
        for (var region : regions) {
            for (var node : Layout.path(region.widget(), event.x(), event.y()).reversed()) {
                if (node instanceof Widget widget && widget.click(event.x(), event.y(), event.button())) {
                    captured = widget;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (captured != null && captured.drag(event.x(), event.y(), dragX, dragY)) {
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (captured != null) {
            captured.release();
            captured = null;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (var region : regions) {
            for (var node : Layout.path(region.widget(), x, y).reversed()) {
                if (node instanceof Widget widget && widget.scroll(x, y, scrollY)) {
                    return true;
                }
            }
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }
}
