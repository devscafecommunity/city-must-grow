package com.devscafe.citymustgrow.client.reading;

import com.devscafe.citymustgrow.protocol.ReadingView;

/**
 * The player's reading as the server last sent it (decision livros §7): the sheet's reading tab
 * and its perks tab read it. Sent before the sheet each time it is opened, and after each use of a book.
 */
public final class ReadingNotes {

    private static volatile ReadingView latest = ReadingView.NONE;

    private ReadingNotes() {
    }

    public static ReadingView latest() {
        return latest;
    }

    public static void update(ReadingView view) {
        latest = view;
    }

    /** Whether the perk {@code id} was learned from a book. */
    public static boolean learned(String id) {
        return latest.perks().contains(id);
    }
}
