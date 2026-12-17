package com.devscafe.citymustgrow.ui.widget;

import com.devscafe.citymustgrow.ui.layout.Size;
import com.devscafe.citymustgrow.ui.render.Canvas;
import com.devscafe.citymustgrow.ui.theme.Tone;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;

/**
 * Text in a tone of the theme: one line, cut with an ellipsis where its box is too narrow, or
 * wrapped to its box's width ({@link #wrap}), as many lines as it takes or at most some. Its text
 * may change while the screen is open (a {@link Supplier}).
 */
public final class Text extends Widget {

    static final String ELLIPSIS = "\u2026";

    private final Supplier<Component> text;
    private Supplier<Tone> tone;
    private boolean wrap;
    private int maxLines = Integer.MAX_VALUE;
    private boolean centered;

    Text(Ui ui, Supplier<Component> text, Tone tone) {
        super(ui);
        this.text = text;
        this.tone = () -> tone;
    }

    /** Wraps to the box's width rather than cutting the line. */
    public Text wrap() {
        wrap = true;
        return this;
    }

    public Text maxLines(int most) {
        maxLines = Math.max(1, most);
        return this;
    }

    public Text centered() {
        centered = true;
        return this;
    }

    /** A tone that follows what the text says (red while something is wrong). */
    public Text tone(Supplier<Tone> follows) {
        tone = follows;
        return this;
    }

    public Component text() {
        return text.get();
    }

    @Override
    protected Size content(int maxWidth) {
        var line = text.get();
        if (!wrap) {
            return new Size(ui.font().width(line), ui.lineHeight());
        }
        var lines = lines(line, Math.max(1, maxWidth));
        int widest = lines.stream().mapToInt(ui.font()::width).max().orElse(0);
        return new Size(widest, lines.size() * ui.lineHeight());
    }

    private List<FormattedCharSequence> lines(Component line, int width) {
        var lines = ui.font().split(line, width);
        if (lines.size() <= maxLines) {
            return lines;
        }
        var kept = new java.util.ArrayList<>(lines.subList(0, maxLines - 1));
        kept.add(cut(lines.subList(maxLines - 1, lines.size()), width));
        return kept;
    }

    /** The lines from {@code rest} on as one, cut to the width with an ellipsis. */
    private FormattedCharSequence cut(List<FormattedCharSequence> rest, int width) {
        return ellipsize(FormattedCharSequence.composite(rest), width);
    }

    private FormattedCharSequence ellipsize(FormattedCharSequence line, int width) {
        var plain = new StringBuilder();
        line.accept((index, style, codePoint) -> {
            plain.appendCodePoint(codePoint);
            return true;
        });
        var kept = ui.font().plainSubstrByWidth(plain.toString(), Math.max(0, width - ui.font().width(ELLIPSIS)));
        return Language.getInstance().getVisualOrder(FormattedText.of(kept + ELLIPSIS));
    }

    @Override
    protected void drawSelf(Canvas canvas, Pointer pointer) {
        var box = bounds();
        var line = text.get();
        var lines = wrap ? lines(line, Math.max(1, box.width()))
                : List.of(ui.font().width(line) <= box.width() ? line.getVisualOrderText()
                        : ellipsize(line.getVisualOrderText(), box.width()));
        int y = box.y();
        for (var each : lines) {
            if (y + ui.lineHeight() > box.bottom() + 1) {
                break;
            }
            int x = centered ? box.x() + (box.width() - ui.font().width(each)) / 2 : box.x();
            canvas.text(each, x, y, tone.get());
            y += ui.lineHeight();
        }
    }
}
