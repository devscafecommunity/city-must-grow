package com.devscafe.citymustgrow.client.reading;

import com.devscafe.citymustgrow.protocol.BookQuote;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Ui;
import com.devscafe.citymustgrow.ui.widget.KitScreen;
import com.devscafe.citymustgrow.ui.widget.Widget;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * A book closed (decision livros §6): its title and author, its quote on a page of its own, and
 * what it taught (experience, and the perk it unlocked if the roll won); a book known already only
 * shows its quote again.
 */
public final class QuoteScreen extends KitScreen {

    private final BookQuote quote;

    public QuoteScreen(BookQuote quote) {
        super(Component.translatable(quote.again() ? "citymustgrow.reading.quote.again" : "citymustgrow.reading.quote.title"));
        this.quote = quote;
    }

    public BookQuote quote() {
        return quote;
    }

    @Override
    protected int maxWidth() {
        return 280;
    }

    @Override
    protected int maxHeight() {
        return 200;
    }

    @Override
    protected Widget build(Ui ui) {
        var page = ui.column(
                ui.heading(Component.translatable(quote.title())).centered().wrap().width(Sizing.fill()),
                ui.text(Component.translatable("citymustgrow.reading.lore.author", Component.translatable(quote.author()))
                        .withStyle(ChatFormatting.ITALIC), Tone.MUTED).centered().width(Sizing.fill()),
                ui.rule(),
                ui.text(Component.literal("\u00ab").append(Component.translatable(quote.quote())).append("\u00bb")
                        .withStyle(ChatFormatting.ITALIC), Tone.INK).wrap().centered().width(Sizing.fill()),
                ui.text(Component.literal("\u2014 ").append(Component.translatable(quote.author())), Tone.MUTED).centered()
                        .width(Sizing.fill())).gap(4).width(Sizing.fill());
        var gain = ui.column().gap(2).width(Sizing.fill());
        if (quote.again()) {
            gain.add(ui.text(Component.translatable("citymustgrow.reading.quote.known"), Tone.MUTED).wrap().width(Sizing.fill()));
        } else {
            gain.add(ui.text(Component.translatable("citymustgrow.reading.quote.gain", quote.xp(), ReadingPage.skill(quote.skill())),
                    Tone.GOOD));
        }
        if (quote.unlocked()) {
            gain.add(ui.text(Component.translatable("citymustgrow.reading.quote.unlocked",
                    Component.translatable("citymustgrow.sheet.perk." + quote.perk())), Tone.ACCENT).wrap().width(Sizing.fill()));
        }
        var footer = ui.footer(ui.spacer(), ui.button(Component.translatable("gui.done"), this::onClose).width(Sizing.fixed(64)));
        return ui.window(ui.framed(Frame.PLANK, ui.text(getTitle(), Tone.ON_WOOD)).width(Sizing.fill()),
                ui.framed(Frame.PAPER, page, gain).width(Sizing.fill()), footer);
    }
}
