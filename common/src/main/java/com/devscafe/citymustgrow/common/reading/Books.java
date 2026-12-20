package com.devscafe.citymustgrow.common.reading;

import com.devscafe.citymustgrow.api.CityMustGrowApi;
import com.devscafe.citymustgrow.common.CityMustGrow;
import com.devscafe.citymustgrow.core.reading.Book;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;

/**
 * The skill books the data packs give (decision livros §2), loaded on server start and on
 * {@code /reload}: parsed off-thread, swapped on the server thread. The books in force are the
 * world's, looked up by every book in every inventory; a book gone from the data packs reads blank.
 */
// WAVE1-TAVERNA: the travelling bookseller's stock is the loot table citymustgrow:books/bookseller_stock
// (2-4 skill books weighted by rarity, each only its citymustgrow:book id: a book is dressed with its title,
// lore and cover the first time it is carried). Roll it for the seller's offers and price each book at
// Readings.VALUABLES.worth(stack) emeralds (the book's own "price"); never stock a book its buyer has read
// (Readings.of(level, player).read(id)). Until then books come from that loot table and the debug command.
public final class Books extends SimplePreparableReloadListener<Map<String, Book>> {

    public static final Identifier ID = Identifier.fromNamespaceAndPath(CityMustGrowApi.MOD_ID, "books");

    private static volatile Map<String, Book> loaded = Map.of();

    public static Map<String, Book> all() {
        return loaded;
    }

    public static Optional<Book> get(String id) {
        return Optional.ofNullable(loaded.get(id));
    }

    /** Puts these books in force (the reload). */
    public static void use(Map<String, Book> books) {
        loaded = Map.copyOf(new TreeMap<>(books));
    }

    /** Puts one more book in force, or another in place of one (GameTests). */
    public static void put(Book book) {
        var more = new TreeMap<>(loaded);
        more.put(book.id(), book);
        loaded = Map.copyOf(more);
    }

    @Override
    protected Map<String, Book> prepare(ResourceManager resources, ProfilerFiller profiler) {
        return BookFiles.load(resources, problem -> CityMustGrow.LOG.warn("{}", problem));
    }

    @Override
    protected void apply(Map<String, Book> books, ResourceManager resources, ProfilerFiller profiler) {
        use(books);
        CityMustGrow.LOG.info("City Must Grow books loaded: {}", books.size());
    }
}
