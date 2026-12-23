package com.devscafe.citymustgrow.client.guide;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.GsonHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The guide books on the client (decision livros-guia): reads a book from the resources when it
 * is opened ({@code assets/<ns>/citymustgrow/guide/<id>.json}, so a resource pack adds or rewrites
 * books and a reload is seen at the next opening), opens its screen, and remembers the page each
 * book was left at in {@code config/citymustgrow-guides.json}.
 */
public final class GuideBooks {

    private static final Logger LOG = LoggerFactory.getLogger("citymustgrow");
    public static final String FOLDER = "citymustgrow/guide/";

    private GuideBooks() {
    }

    /** Where a book's file is: {@code man_at_forge} is the mod's, {@code ns:name} another pack's. */
    public static Identifier file(String book) {
        int colon = book.indexOf(':');
        String namespace = colon < 0 ? "citymustgrow" : book.substring(0, colon);
        String name = colon < 0 ? book : book.substring(colon + 1);
        return Identifier.fromNamespaceAndPath(namespace, FOLDER + name + ".json");
    }

    /** Reads a book from the resources; empty (and logged, with what is wrong) when it is not there or broken. */
    public static Optional<GuideBook> read(String book) {
        try {
            var resource = Minecraft.getInstance().getResourceManager().getResource(file(book));
            if (resource.isEmpty()) {
                LOG.warn("guide book {} is in no resource pack", book);
                return Optional.empty();
            }
            try (var reader = resource.get().openAsReader()) {
                var read = GuideBook.parse(book, GsonHelper.parse(reader));
                read.warnings().forEach(warning -> LOG.warn("guide book {}", warning));
                return Optional.of(read);
            }
        } catch (IOException | RuntimeException broken) {
            LOG.warn("guide book {} cannot be read: {}", book, broken.getMessage());
            return Optional.empty();
        }
    }

    /** Opens a book where it was left; one that cannot be read says so on the action bar. */
    public static void open(String book) {
        var minecraft = Minecraft.getInstance();
        var read = read(book);
        if (read.isEmpty()) {
            if (minecraft.player != null) {
                minecraft.player.displayClientMessage(Component.translatable("citymustgrow.guide_book.unreadable"), true);
            }
            return;
        }
        minecraft.setScreen(new GuideScreen(read.get(), leftAt(book)));
    }

    /** A key's words in the reader's language, as written (no formatting); the key itself when it has none. */
    public static String words(String key) {
        return Language.getInstance().getOrDefault(key, key);
    }

    // ---- the page each book was left at ---------------------------------------------------------

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("citymustgrow-guides.json");
    }

    private static JsonObject marks() {
        try {
            if (Files.isRegularFile(file())) {
                return GsonHelper.parse(Files.readString(file()));
            }
        } catch (IOException | RuntimeException unreadable) {
            // No marks: every book opens at its contents.
        }
        return new JsonObject();
    }

    /** The spread {@code book} was left at; the first when never opened. */
    public static int leftAt(String book) {
        var marks = marks();
        try {
            return marks.has(book) ? Math.max(0, marks.get(book).getAsInt()) : 0;
        } catch (RuntimeException notANumber) {
            return 0;
        }
    }

    public static void leave(String book, int spread) {
        var marks = marks();
        marks.addProperty(book, spread);
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), marks.toString());
        } catch (IOException ignored) {
            // Not kept this time; the book opens at its contents.
        }
    }
}
