package com.devscafe.citymustgrow.client.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * The player's own marks on the kingdom's map, per world and dimension, kept with the explored land
 * ({@code waypoints.json}).
 */
public final class Waypoints {

    /** A mark: its name, where it is, in which dimension, and its colour (RGB). */
    public record Waypoint(String name, int x, int z, String dimension, int color) {
    }

    /** Colours given to new marks in turn. */
    static final int[] COLOURS = {0xE04040, 0x40A0E0, 0xE0C040, 0x60C060, 0xC060C0, 0xE08030};

    private final List<Waypoint> all = new ArrayList<>();
    private Path file;

    public List<Waypoint> in(String dimension) {
        return all.stream().filter(mark -> mark.dimension().equals(dimension)).toList();
    }

    /** A new mark at ({@code x}, {@code z}), named in order ("Marcador 3"). */
    public Waypoint add(String name, int x, int z, String dimension) {
        var mark = new Waypoint(name, x, z, dimension, COLOURS[all.size() % COLOURS.length]);
        all.add(mark);
        save();
        return mark;
    }

    /** Takes away the mark nearest ({@code x}, {@code z}) within {@code reach} blocks, if any. */
    public Optional<Waypoint> removeNear(double x, double z, double reach, String dimension) {
        var nearest = in(dimension).stream()
                .filter(mark -> Math.hypot(mark.x() - x, mark.z() - z) <= reach)
                .min(Comparator.comparingDouble(mark -> Math.hypot(mark.x() - x, mark.z() - z)));
        nearest.ifPresent(mark -> {
            all.remove(mark);
            save();
        });
        return nearest;
    }

    public int count() {
        return all.size();
    }

    /** The marks of the world kept in {@code folder}. */
    public void open(Path folder) {
        all.clear();
        file = folder.resolve("waypoints.json");
        try {
            if (Files.isRegularFile(file)) {
                for (var element : GsonHelper.parseArray(Files.readString(file))) {
                    var mark = element.getAsJsonObject();
                    all.add(new Waypoint(mark.get("name").getAsString(), mark.get("x").getAsInt(), mark.get("z").getAsInt(),
                            mark.get("dimension").getAsString(), mark.get("color").getAsInt()));
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            // A broken file loses the marks, never the game.
        }
    }

    public void close() {
        all.clear();
        file = null;
    }

    private void save() {
        if (file == null) {
            return;
        }
        try {
            Files.createDirectories(file.getParent());
            var json = new JsonArray();
            for (var mark : all) {
                var entry = new JsonObject();
                entry.addProperty("name", mark.name());
                entry.addProperty("x", mark.x());
                entry.addProperty("z", mark.z());
                entry.addProperty("dimension", mark.dimension());
                entry.addProperty("color", mark.color());
                json.add(entry);
            }
            Files.writeString(file, json.toString());
        } catch (IOException ignored) {
            // Kept next time.
        }
    }
}
