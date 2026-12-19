package com.devscafe.citymustgrow.ui.render;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.layout.Stage;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Theme;
import com.devscafe.citymustgrow.ui.theme.Tone;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A {@link Canvas} on the game's GUI, in a theme. */
public final class GuiCanvas implements Canvas {

    private final GuiGraphics graphics;
    private final Font font;
    private final Theme theme;

    /** The game's drawing surface, for a widget that draws what the kit does not (a map). */
    public GuiGraphics graphics() {
        return graphics;
    }

    public GuiCanvas(GuiGraphics graphics, Font font, Theme theme) {
        this.graphics = graphics;
        this.font = font;
        this.theme = theme;
    }

    @Override
    public void frame(Frame frame, Rect box) {
        if (box.width() > 0 && box.height() > 0) {
            graphics.blitSprite(RenderPipelines.GUI_TEXTURED, theme.sprite(frame), box.x(), box.y(), box.width(), box.height());
        }
    }

    @Override
    public void fill(Rect box, int argb) {
        graphics.fill(box.x(), box.y(), box.right(), box.bottom(), argb);
    }

    @Override
    public void text(FormattedCharSequence line, int x, int y, Tone tone) {
        graphics.drawString(font, line, x, y, theme.color(tone), theme.shadow(tone));
    }

    @Override
    public void item(ItemStack stack, int x, int y) {
        graphics.renderItem(stack, x, y);
    }

    @Override
    public void clip(Rect box) {
        graphics.enableScissor(box.x(), box.y(), box.right(), box.bottom());
    }

    @Override
    public void unclip() {
        graphics.disableScissor();
    }

    @Override
    public void tooltip(java.util.List<Component> lines, int x, int y) {
        graphics.setComponentTooltipForNextFrame(font, lines, x, y);
    }

    @Override
    public void itemCount(ItemStack stack, int x, int y, String count) {
        graphics.renderItem(stack, x, y);
        graphics.renderItemDecorations(font, stack, x, y, count);
    }

    @Override
    public void line(int x0, int y0, int x1, int y1, int argb) {
        graphics.fill(Math.min(x0, x1), Math.min(y0, y1), Math.max(x0, x1) + 1, Math.max(y0, y1) + 1, argb);
    }

    @Override
    public void face(net.minecraft.resources.Identifier skin, int x, int y, int size) {
        net.minecraft.client.gui.components.PlayerFaceRenderer.draw(graphics, skin, x, y, size, true, false, -1);
    }

    @Override
    public void gradient(Rect box, int topArgb, int bottomArgb) {
        graphics.fillGradient(box.x(), box.y(), box.right(), box.bottom(), topArgb, bottomArgb);
    }

    /**
     * As the inventory draws the player ({@code InventoryScreen.renderEntityInInventory}): the state
     * goes to the GUI's picture-in-picture entity renderer, drawn to a texture of the box's size
     * (clipped as the box is), upside down by the GUI's y axis, hence the half turn about z.
     */
    @Override
    public void figure(EntityRenderState state, Rect box, Stage.Fit fit, float yaw, float pitch) {
        var tilt = new Quaternionf().rotateX(pitch * Mth.DEG_TO_RAD);
        var rotation = new Quaternionf().rotateZ(Mth.PI).mul(tilt).rotateY(yaw * Mth.DEG_TO_RAD);
        graphics.submitEntityRenderState(state, fit.scale(), new Vector3f(0, fit.lift(), 0), rotation, tilt,
                box.x(), box.y(), box.right(), box.bottom());
    }
}
