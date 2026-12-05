package com.devscafe.citymustgrow.common.trade;

import com.devscafe.citymustgrow.core.trade.TradeRecord;
import com.devscafe.citymustgrow.core.village.VillageId;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The operators' record of every trade (R4.4): one tab-separated line per trade in a file that
 * rotates by size ({@code trades.log}, {@code trades.log.1} ... {@code trades.log.N}, the oldest
 * dropped). It is never read back by the game, so losing it never changes the simulation.
 */
public final class TradeAuditLog {

    /** Default size a file may reach before it rotates. */
    public static final long DEFAULT_MAX_BYTES = 1L << 20;
    /** Default number of rotated files kept. */
    public static final int DEFAULT_KEEP = 4;

    /** What {@link #read} keeps; an empty field matches everything. */
    public record Filter(Optional<String> trader, Optional<String> item, Optional<String> village) {
        public static final Filter ANY = new Filter(Optional.empty(), Optional.empty(), Optional.empty());
    }

    private final Path file;
    private final long maxBytes;
    private final int keep;

    public TradeAuditLog(Path file, long maxBytes, int keep) {
        if (maxBytes <= 0 || keep < 0) {
            throw new IllegalArgumentException("maxBytes must be positive and keep not negative");
        }
        this.file = file;
        this.maxBytes = maxBytes;
        this.keep = keep;
    }

    public TradeAuditLog(Path file) {
        this(file, DEFAULT_MAX_BYTES, DEFAULT_KEEP);
    }

    /** Appends one trade; an I/O failure is reported to the caller, which should only log it. */
    public synchronized void append(VillageId village, TradeRecord trade) {
        var line = "%d\t%s\t%s\t%s\t%d\t%s\t%d%n".formatted(trade.gameTime(), village.value(), trade.trader().value(),
                trade.side().name().toLowerCase(Locale.ROOT), trade.quantity(), trade.item(), trade.emeralds());
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            if (Files.exists(file) && Files.size(file) + line.length() > maxBytes) {
                rotate();
            }
            Files.writeString(file, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The latest matching lines, newest first, at most {@code limit}; reads the current file and the rotated ones. */
    public synchronized List<String> read(Filter filter, int limit) {
        var found = new ArrayList<String>();
        try {
            for (int index = 0; index <= keep && found.size() < limit; index++) {
                var path = index == 0 ? file : rotated(index);
                if (!Files.exists(path)) {
                    continue;
                }
                var lines = Files.readAllLines(path, StandardCharsets.UTF_8);
                for (int i = lines.size() - 1; i >= 0 && found.size() < limit; i--) {
                    if (matches(lines.get(i), filter)) {
                        found.add(lines.get(i));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return found;
    }

    private static boolean matches(String line, Filter filter) {
        var fields = line.split("\t");
        return fields.length == 7
                && filter.village().map(fields[1]::startsWith).orElse(true)
                && filter.trader().map(fields[2]::startsWith).orElse(true)
                && filter.item().map(item -> fields[5].equals(item) || fields[5].endsWith(":" + item)).orElse(true);
    }

    private void rotate() throws IOException {
        if (keep == 0) {
            Files.delete(file);
            return;
        }
        Files.deleteIfExists(rotated(keep));
        for (int index = keep - 1; index >= 1; index--) {
            if (Files.exists(rotated(index))) {
                Files.move(rotated(index), rotated(index + 1));
            }
        }
        Files.move(file, rotated(1));
    }

    private Path rotated(int index) {
        return file.resolveSibling(file.getFileName() + "." + index);
    }
}
