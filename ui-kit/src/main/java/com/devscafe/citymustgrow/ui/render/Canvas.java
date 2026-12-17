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
    void tooltip(Component text, int x, int y);
}
