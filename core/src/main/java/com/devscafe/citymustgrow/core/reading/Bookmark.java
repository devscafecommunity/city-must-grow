package com.devscafe.citymustgrow.core.reading;

import java.util.Objects;
import java.util.UUID;

/**
 * The bookmark in a book being read (decision livros §4): whose it is, which reading of theirs
 * ({@code copy}, so two copies of one book are told apart), how far they are and how far the book goes.
 * It travels with the book: a book dropped, stored or stolen keeps it; only its reader goes on from it.
 */
public record Bookmark(UUID reader, long copy, int read, int total) {

    public Bookmark {
        Objects.requireNonNull(reader, "reader");
        read = Math.clamp(read, 0, Math.max(0, total));
    }

    public boolean of(UUID player) {
        return reader.equals(player);
    }

    /** {@code ticks} more of reading, up to the last page. */
    public Bookmark advance(int ticks) {
        return ticks <= 0 ? this : new Bookmark(reader, copy, (int) Math.min((long) read + ticks, total), total);
    }

    /** Every page read: the book waits to be closed. */
    public boolean ready() {
        return read >= total;
    }

    public double fraction() {
        return total <= 0 ? 1.0 : (double) read / total;
    }
}
