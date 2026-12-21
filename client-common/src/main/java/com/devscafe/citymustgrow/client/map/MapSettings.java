package com.devscafe.citymustgrow.client.map;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;
import net.minecraft.util.GsonHelper;

/**
 * What the player chose for the kingdom's map: whether the minimap shows, how big and how close,
 * whether it turns with them, and which layers ({@link MapLayer}) are drawn. Kept in
 * {@code config/citymustgrow-map.json}, each layer by its key.
 */
public final class MapSettings {

    /** Minimap sides the player picks from. */
    public static final int[] SIZES = {96, 128, 176};

    public boolean minimap = true;
    public boolean rotate = false;
    public int size = 1;
    /** Pixels per block in the minimap. */
    public double minimapScale = 1.0;
    public boolean coordinates = true;
    private final Set<MapLayer> hidden = EnumSet.noneOf(MapLayer.class);

    public int sizePixels() {
        return SIZES[Math.clamp(size, 0, SIZES.length - 1)];
    }

    /** Whether {@code layer} is drawn. */
    public boolean shows(MapLayer layer) {
        return !hidden.contains(layer);
    }

    /** Draws {@code layer} or not. */
    public void show(MapLayer layer, boolean on) {
        if (on) {
            hidden.remove(layer);
        } else {
            hidden.add(layer);
        }
    }

    /** Reads the settings in {@code file} over these; keeps these where there are none or they cannot be read. */
    public MapSettings read(Path file) {
        try {
            if (Files.isRegularFile(file)) {
                var json = GsonHelper.parse(Files.readString(file));
                minimap = flag(json, "minimap", minimap);
                rotate = flag(json, "rotate", rotate);
                size = json.has("size") ? Math.clamp(json.get("size").getAsInt(), 0, SIZES.length - 1) : size;
                minimapScale = json.has("minimap_scale") ? Math.clamp(json.get("minimap_scale").getAsDouble(), 0.25, 4) : minimapScale;
                coordinates = flag(json, "coordinates", coordinates);
                for (var layer : MapLayer.values()) {
                    show(layer, flag(json, layer.key(), shows(layer)));
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            // Defaults: a broken settings file must never break the game.
        }
        return this;
    }

    public void save(Path file) {
        var json = new JsonObject();
        json.addProperty("minimap", minimap);
        json.addProperty("rotate", rotate);
        json.addProperty("size", size);
        json.addProperty("minimap_scale", minimapScale);
        json.addProperty("coordinates", coordinates);
        for (var layer : MapLayer.values()) {
            json.addProperty(layer.key(), shows(layer));
        }
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, json.toString());
        } catch (IOException ignored) {
            // Not kept this time; the map works on.
        }
    }

    private static boolean flag(JsonObject json, String name, boolean otherwise) {
        return json.has(name) ? json.get(name).getAsBoolean() : otherwise;
    }
}
