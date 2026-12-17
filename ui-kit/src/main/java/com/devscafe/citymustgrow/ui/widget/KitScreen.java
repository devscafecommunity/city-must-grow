package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Layout;
import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.render.GuiCanvas;
import com.devscafe.citymustgrow.ui.theme.Theme;
import com.devscafe.citymustgrow.ui.theme.Themes;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

/**
 * A screen built with the kit: it says what it shows ({@link #build}) and how big its window is at
 * most ({@link #maxWidth}, {@link #maxHeight}); the kit lays it out in the middle of the screen
 * (smaller where the screen is), draws it in the theme, and takes the pointer to the widget under
 * it. Built again when the screen is resized, or when the screen asks ({@link #rebuild}); what may
 * change while it is open is read by its widgets every frame.
 */
public abstract class KitScreen extends Screen {

    private final Theme theme;
    private Ui ui;
    private Widget root;

    protected KitScreen(Component title) {
        this(title, Themes.PARCHMENT);
    }

    protected KitScreen(Component title, Theme theme) {
        super(title);
        this.theme = theme;
    }

    /** The window: usually {@link Ui#window}. */
    protected abstract Widget build(Ui ui);

    protected int maxWidth() {
        return 320;
    }

    protected int maxHeight() {
        return 220;
    }

    /** How far the window keeps from the screen's edges. */
    protected int margin() {
        return 8;
    }

    protected final Ui ui() {
        return ui;
    }

    /** The window as built; empty before the screen was opened. */
    public final Widget root() {
        return root;
    }

    @Override
    protected void init() {
        ui = new Ui(theme, font, () -> minecraft.getSoundManager().play(
                SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F)));
        rebuild();
    }

    /** Builds the window again (the things it shows are not the same), and lays it out. */
    protected final void rebuild() {
        clearWidgets();
        root = build(ui);
        layout();
        for (var node : root.all()) {
            if (node instanceof TextField field) {
                addRenderableWidget(field.box());
            }
        }
    }

    /** The window's box: its least of the max and of the screen, in the middle. */
    public final Rect windowBox() {
        int w = Math.min(maxWidth(), width - margin() * 2);
        int h = Math.min(maxHeight(), height - margin() * 2);
        return new Rect(0, 0, width, height).centered(w, h);
    }

    private void layout() {
        Layout.solve(root, windowBox());
        for (var node : root.all()) {
            if (node instanceof TextField field) {
                field.place();
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean held = minecraft != null
                && org.lwjgl.glfw.GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), 0) == org.lwjgl.glfw.GLFW.GLFW_PRESS;
        var canvas = new GuiCanvas(graphics, font, theme);
        root.draw(canvas, new Widget.Pointer(mouseX, mouseY, held));
        // The game's own widgets (text boxes) over the window.
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, theme.dim());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        for (var node : Layout.path(root, event.x(), event.y()).reversed()) {
            if (node instanceof Widget widget && widget.click(event.x(), event.y(), event.button())) {
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        for (var node : root.all()) {
            if (node instanceof ScrollList<?> list && list.drag(event.y())) {
                return true;
            }
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        for (var node : root.all()) {
            if (node instanceof ScrollList<?> list) {
                list.release();
            }
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        for (var node : Layout.path(root, x, y).reversed()) {
            if (node instanceof Widget widget && widget.scroll(x, y, scrollY)) {
                return true;
            }
        }
        return super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
