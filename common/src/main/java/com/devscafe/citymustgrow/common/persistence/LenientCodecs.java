package com.devscafe.citymustgrow.common.persistence;

import com.devscafe.citymustgrow.common.CityMustGrow;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.NbtOps;

/**
 * Tolerant reading of saved lists: one entry that cannot be read (a field of a wrong type, a
 * value out of range, a file from a broken edit) never stops the world from loading nor takes the
 * other entries with it. The entry is logged and isolated: kept as it was, written back as it was
 * on the next save, so nothing is ever lost to a bad read. Whoever fixes the file (or the code)
 * gets it back.
 */
public final class LenientCodecs {

    /** The entries that were read, and the raw entries that could not be. */
    public record Kept<T>(List<T> valid, List<Dynamic<?>> isolated) {

        public Kept {
            valid = List.copyOf(valid);
            isolated = List.copyOf(isolated);
        }

        public static <T> Kept<T> of(List<T> valid) {
            return new Kept<>(valid, List.of());
        }
    }

    private LenientCodecs() {
    }

    /** A list read entry by entry; the unreadable ones are isolated and written back untouched. */
    public static <T> Codec<Kept<T>> keeping(Codec<T> element, String what) {
        return Codec.PASSTHROUGH.listOf().xmap(raw -> read(raw, element, what), kept -> write(kept, element));
    }

    /** A list read entry by entry; the unreadable ones are logged and skipped (state that rebuilds itself). */
    public static <T> Codec<List<T>> skipping(Codec<T> element, String what) {
        return keeping(element, what).xmap(Kept::valid, Kept::of);
    }

    private static <T> Kept<T> read(List<Dynamic<?>> raw, Codec<T> element, String what) {
        var valid = new ArrayList<T>();
        var isolated = new ArrayList<Dynamic<?>>();
        for (var entry : raw) {
            DataResult<T> parsed = element.parse(entry);
            if (parsed.result().isPresent()) {
                valid.add(parsed.result().get());
            } else {
                CityMustGrow.LOG.warn("A saved {} could not be read and is kept aside, untouched: {}", what,
                        parsed.error().map(DataResult.Error::message).orElse("unknown error"));
                isolated.add(entry);
            }
        }
        return new Kept<>(valid, isolated);
    }

    private static <T> List<Dynamic<?>> write(Kept<T> kept, Codec<T> element) {
        var out = new ArrayList<Dynamic<?>>();
        kept.valid().forEach(value -> out.add(new Dynamic<>(NbtOps.INSTANCE,
                element.encodeStart(NbtOps.INSTANCE, value).getOrThrow())));
        out.addAll(kept.isolated());
        return out;
    }
}
