package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.core.reading.Book;
import com.devscafe.citymustgrow.core.reading.ReadingLog;
import com.devscafe.citymustgrow.protocol.ReadingView;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;

/** A player's reading as the sheet's reading tab shows it (decision livros §7). */
public final class ReadingViews {

    private ReadingViews() {
    }

    /**
     * The view of {@code log} with the books in force; {@code carried} is the book under way if the
     * player has it on them (its bookmark is then the truth), else it is away and the log's last sight is shown.
     */
    public static ReadingView of(boolean enabled, ReadingLog log, Map<String, Book> books, Optional<ItemStack> carried) {
        var current = log.current().flatMap(under -> Optional.ofNullable(books.get(under.book())).map(book -> {
            var mark = carried.flatMap(Readings::mark);
            int read = mark.map(found -> found.read()).orElse(under.read());
            var where = mark.isEmpty() ? ReadingView.Where.AWAY
                    : read >= under.total() ? ReadingView.Where.READY : ReadingView.Where.WITH_YOU;
            return new ReadingView.Current(book.title(), book.author(), book.skill().key(), read, under.total(), where);
        }));
        var read = log.finished().stream().map(books::get).filter(java.util.Objects::nonNull)
                .map(book -> new ReadingView.Read(book.title(), book.author(), book.quote(), book.skill().key())).toList();
        return new ReadingView(enabled, current, read, log.perks());
    }
}
