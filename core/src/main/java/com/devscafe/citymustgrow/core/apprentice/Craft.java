package com.devscafe.citymustgrow.core.apprentice;

import java.util.List;
import java.util.Objects;

/**
 * A craft's path: whose trade teaches it, the book the master hands over, and its chapters in
 * order. Its words are lang keys made from its id ({@link #key}).
 *
 * @param profession     the trade of the people who are its masters ({@code minecraft:weaponsmith})
 * @param book           the guide book handed over on being taken on; empty: none
 * @param minStanding    the standing with the master's village below which nobody is taken on
 * @param abandonDays    days after leaving a master before any master takes the player on
 * @param abandonStanding standing with the master's village that leaving costs
 */
public record Craft(String id, String profession, String book, List<Chapter> chapters, int minStanding, int abandonDays,
                    int abandonStanding) {

    public Craft {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(profession, "profession");
        Objects.requireNonNull(book, "book");
        chapters = List.copyOf(chapters);
        if (chapters.isEmpty()) {
            throw new IllegalArgumentException("a craft with no path: " + id);
        }
        var seen = new java.util.TreeSet<String>();
        for (var chapter : chapters) {
            if (!seen.add(chapter.id())) {
                throw new IllegalArgumentException("two chapters named " + chapter.id() + " in " + id);
            }
        }
        if (chapters.get(chapters.size() - 1).grants() != Rank.MASTER) {
            throw new IllegalArgumentException("the last chapter of " + id + " grants the profession");
        }
        int rank = Rank.APPRENTICE.ordinal();
        for (var chapter : chapters) {
            if (chapter.grants() != Rank.NONE) {
                if (chapter.grants().ordinal() <= rank) {
                    throw new IllegalArgumentException("ranks only rise along a path: " + chapter.id());
                }
                rank = chapter.grants().ordinal();
            }
        }
    }

    /** The lang key of one of its lines: {@code citymustgrow.apprentice.<id>.<rest>}. */
    public String key(String rest) {
        return "citymustgrow.apprentice." + id + "." + rest;
    }

    /** The rank someone doing the chapter {@code index} holds. */
    public Rank rankAt(int index) {
        var rank = Rank.APPRENTICE;
        for (int each = 0; each < Math.min(index, chapters.size()); each++) {
            if (chapters.get(each).grants() != Rank.NONE) {
                rank = chapters.get(each).grants();
            }
        }
        return rank;
    }

    /** The first chapter done at {@code rank}: where someone who left and came back begins again. */
    public int firstOf(Rank rank) {
        for (int index = 0; index < chapters.size(); index++) {
            if (rankAt(index) == rank) {
                return index;
            }
        }
        return 0;
    }
}
