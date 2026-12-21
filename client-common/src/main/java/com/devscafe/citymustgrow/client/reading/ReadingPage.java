package com.devscafe.citymustgrow.client.reading;

import com.devscafe.citymustgrow.protocol.ReadingView;
import com.devscafe.citymustgrow.ui.layout.Align;
import com.devscafe.citymustgrow.ui.layout.Sizing;
import com.devscafe.citymustgrow.ui.theme.Frame;
import com.devscafe.citymustgrow.ui.theme.Tone;
import com.devscafe.citymustgrow.ui.widget.Box;
import com.devscafe.citymustgrow.ui.widget.Ui;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * The sheet's reading tab (decision livros §7): on the left the book under way (its title, author,
 * the skill it teaches, how far and where it is: with the player, away, or read to the end); on the
 * right the books read, each with its quote on hover, and the perks books unlocked.
 */
public final class ReadingPage {

    /** How each place of the book under way reads: its words and tone. */
    private record Look(String key, Tone tone) {
    }

    private static final Map<ReadingView.Where, Look> WHERE = Map.of(
            ReadingView.Where.WITH_YOU, new Look("citymustgrow.reading.where.with_you", Tone.GOOD),
            ReadingView.Where.AWAY, new Look("citymustgrow.reading.where.away", Tone.ALARM),
            ReadingView.Where.READY, new Look("citymustgrow.reading.where.ready", Tone.ACCENT));
    private static final double TICKS_PER_DAY = 24_000;

    private ReadingPage() {
    }

    /** The tab for {@code view}; {@code book} is the book under way as the player carries it (empty if not). */
    public static Box of(Ui ui, ReadingView view, Supplier<ItemStack> book) {
        return ui.row(current(ui, view, book).width(Sizing.fill(4)).height(Sizing.fill()),
                read(ui, view).width(Sizing.fill(5)).height(Sizing.fill())).gap(4).alignAcross(Align.STRETCH);
    }

    private static Box current(Ui ui, ReadingView view, Supplier<ItemStack> carried) {
        Box column = ui.column().gap(3).width(Sizing.fill());
        column.add(ui.text(Component.translatable("citymustgrow.reading.now"), Tone.MUTED));
        if (view.current().isEmpty()) {
            column.add(ui.text(Component.translatable("citymustgrow.reading.none"), Tone.INK).wrap().width(Sizing.fill()));
            return ui.framed(Frame.PAPER, column);
        }
        var book = view.current().get();
        var look = WHERE.get(book.where());
        Supplier<ItemStack> icon = () -> book.where() == ReadingView.Where.AWAY ? ItemStack.EMPTY : carried.get();
        Box title = ui.row(ui.item(icon), ui.heading(Component.translatable(book.title())).wrap().width(Sizing.fill())).gap(4)
                .width(Sizing.fill()).alignAcross(Align.CENTER);
        column.add(title);
        column.add(ui.text(Component.translatable("citymustgrow.reading.lore.author", Component.translatable(book.author()))
                .withStyle(ChatFormatting.ITALIC), Tone.INK).wrap().width(Sizing.fill()));
        column.add(ui.text(Component.translatable("citymustgrow.reading.teaches", skill(book.skill())), Tone.INK));
        column.add(ui.gauge(book::fraction, () -> book.where() == ReadingView.Where.AWAY ? Tone.ALARM : Tone.GOOD)
                .tooltip(Component.literal(Math.round(book.fraction() * 100) + "%")).width(Sizing.fill()));
        column.add(ui.text(Component.translatable("citymustgrow.reading.days", days(book.read()), days(book.total())), Tone.MUTED));
        column.add(ui.text(Component.translatable(look.key()), look.tone()).wrap().width(Sizing.fill()));
        return ui.framed(Frame.PAPER, column);
    }

    private static Box read(Ui ui, ReadingView view) {
        Box column = ui.column().gap(2).width(Sizing.fill());
        column.add(ui.listHeader(ui.text(Component.translatable("citymustgrow.reading.read", view.read().size()), Tone.MUTED)
                .width(Sizing.fill())));
        if (view.read().isEmpty()) {
            column.add(ui.text(Component.translatable("citymustgrow.reading.read.none"), Tone.MUTED));
        }
        view.read().forEach(book -> column.add(ui.row(
                ui.text(Component.translatable(book.title()), Tone.INK).tooltip(Component.literal("\u00ab")
                        .append(Component.translatable(book.quote())).append("\u00bb \u2014 ")
                        .append(Component.translatable(book.author()))).width(Sizing.fill()),
                ui.text(skill(book.skill()), Tone.MUTED)).gap(4).width(Sizing.fill())));
        column.add(ui.rule());
        column.add(ui.text(Component.translatable("citymustgrow.reading.perks"), Tone.MUTED));
        if (view.perks().isEmpty()) {
            column.add(ui.text(Component.translatable("citymustgrow.reading.perks.none"), Tone.MUTED).wrap().width(Sizing.fill()));
        }
        view.perks().forEach(perk -> column.add(ui.text(Component.literal("\u2714 ")
                .append(Component.translatable("citymustgrow.sheet.perk." + perk)), Tone.GOOD)));
        return ui.framed(Frame.PAPER, column);
    }

    /** {@code ticks} as days of the game, to a tenth. */
    public static String days(int ticks) {
        return String.format(Locale.ROOT, "%.1f", Math.max(0, ticks) / TICKS_PER_DAY);
    }

    static Component skill(String key) {
        return Component.translatable("citymustgrow.sheet.skill." + key.toLowerCase(Locale.ROOT));
    }
}
