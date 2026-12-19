package com.devscafe.citymustgrow.ui.render;

import com.devscafe.citymustgrow.ui.layout.Rect;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * What the kit's widgets draw with: the theme's frames and tones, never a texture or a colour of
 * their own. {@link GuiCanvas} draws on the game's GUI; a test may record what is drawn.
 */
public interface Canvas {

    /** A frame of the theme over the box, its border kept and its middle tiled. */
    void frame(Frame frame, Rect box);

    /** A flat colour over the box (ARGB): a hover, a rule. */
    void fill(Rect box, int argb);

    /** A line of text in a tone of the theme, its top left at the point. */
    void text(FormattedCharSequence line, int x, int y, Tone tone);

    default void text(Component line, int x, int y, Tone tone) {
        text(line.getVisualOrderText(), x, y, tone);
    }

    void item(ItemStack stack, int x, int y);

    /** What is drawn next is cut to the box, until {@link #unclip}; clips nest. */
    void clip(Rect box);

    void unclip();

    /** Shown by the pointer once the screen is drawn. */
    default void tooltip(Component text, int x, int y) {
        tooltip(java.util.List.of(text), x, y);
    }

    /** Lines shown by the pointer once the screen is drawn. */
    void tooltip(java.util.List<Component> lines, int x, int y);

    /** An item with a word over its corner, as the inventory writes a stack's count. */
    void itemCount(ItemStack stack, int x, int y, String count);

    /** A straight line of a tone, one pixel wide, between two points on one axis (a link between nodes). */
    void line(int x0, int y0, int x1, int y1, int argb);

    /** The face of a player-shaped skin (its head, with the hat layer over it), {@code size} pixels a side. */
    void face(net.minecraft.resources.Identifier skin, int x, int y, int size);

    /** A colour fading into another from the box's top to its bottom (ARGB): light on a stage's floor. */
    void gradient(Rect box, int topArgb, int bottomArgb);

    /**
     * Someone whole, in 3D, in the box (a {@code Figure}): their body as the game draws it, {@code fit}
     * to the box, turned {@code yaw} degrees about its upright axis and looked down on from
     * {@code pitch} degrees, lit as the game lights an entity in a screen.
     */
    void figure(net.minecraft.client.renderer.entity.state.EntityRenderState state, Rect box,
                com.devscafe.citymustgrow.ui.layout.Stage.Fit fit, float yaw, float pitch);
}
