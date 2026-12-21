package com.devscafe.citymustgrow.core.reading;

import com.devscafe.citymustgrow.core.progression.Skill;
import java.util.Objects;

/**
 * A skill book (decision livros §2): the skill it teaches and how much experience, the chance in a
 * hundred of unlocking the perk a pair had locked, how long it takes to read (game ticks, a day at
 * least: books are slow on purpose), its rarity and price, and its words (lang keys, or plain text
 * from a data pack that ships no language).
 *
 * @param perkChance chance in a hundred, rolled once when the book is finished
 */
public record Book(String id, Skill skill, int xp, int perkChance, int readingTicks, Rarity rarity, int price,
                   String title, String author, String quote) {

    /** A game day. */
    public static final int TICKS_PER_DAY = 24_000;
    /** The fewest days a book takes. */
    public static final double MIN_DAYS = 1.0;
    private static final int HUNDRED = 100;
    private static final String PREFIX = "citymustgrow.skillbook.";

    public Book {
        Objects.requireNonNull(skill, "skill");
        Objects.requireNonNull(rarity, "rarity");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(author, "author");
        Objects.requireNonNull(quote, "quote");
        require(id != null && !id.isBlank(), "a book needs an id");
        require(xp >= 0, "experience cannot be negative: " + xp);
        require(perkChance >= 0 && perkChance <= HUNDRED, "the perk chance is in a hundred: " + perkChance);
        require(readingTicks >= TICKS_PER_DAY, "a book takes a day at least: " + readingTicks + " ticks");
        require(price >= 0, "a price cannot be negative: " + price);
    }

    /** A book whose words are the lang lines of its id ({@code citymustgrow.skillbook.<id>.title|author|quote}). */
    public static Book of(String id, Skill skill, int xp, int perkChance, double days, Rarity rarity, int price) {
        return new Book(id, skill, xp, perkChance, ticks(days), rarity, price, words(id, "title"), words(id, "author"), words(id, "quote"));
    }

    /** {@code days} of the game in ticks. */
    public static int ticks(double days) {
        return (int) Math.round(days * TICKS_PER_DAY);
    }

    /** The lang key of a book's {@code part} by default. */
    public static String words(String id, String part) {
        return PREFIX + id + "." + part;
    }

    private static void require(boolean holds, String problem) {
        if (!holds) {
            throw new IllegalArgumentException(problem);
        }
    }
}
