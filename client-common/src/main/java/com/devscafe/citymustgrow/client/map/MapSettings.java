package com.devscafe.citymustgrow.client.map;

import com.google.gson.JsonObject;
import net.minecraft.util.GsonHelper;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * What the player chose for the kingdom's map: whether the minimap shows, how big and how close,
 * whether it turns with them, and which layers are drawn. Kept in {@code config/citymustgrow-map.json}.
 */
public final class MapSettings {

    /** Minimap sides the player picks from. */
    public static final int[] SIZES = {96, 128, 176};

    public boolean minimap = true;
    public boolean rotate = false;
    public int size = 1;
    /** Pixels per block in the minimap. */
    public double minimapScale = 1.0;
    public boolean terrain = true;
    public boolean villages = true;
    public boolean realms = true;
    public boolean roads = true;
    public boolean trade = true;
    public boolean players = true;
    public boolean waypoints = true;
    public boolean bedAndDeath = true;
    public boolean route = true;
    public boolean coordinates = true;

    public int sizePixels() {
        return SIZES[Math.clamp(size, 0, SIZES.length - 1)];
    }

    /** Reads the settings in {@code file} over these; keeps these where there are none or they cannot be read. */
    public MapSettings read(Path file) {
        var settings = this;
        try {
            if (Files.isRegularFile(file)) {
                var json = GsonHelper.parse(Files.readString(file));
                settings.minimap = flag(json, "minimap", settings.minimap);
                settings.rotate = flag(json, "rotate", settings.rotate);
                settings.size = json.has("size") ? Math.clamp(json.get("size").getAsInt(), 0, SIZES.length - 1) : settings.size;
                settings.minimapScale = json.has("minimap_scale") ? Math.clamp(json.get("minimap_scale").getAsDouble(), 0.25, 4)
                        : settings.minimapScale;
                settings.terrain = flag(json, "terrain", settings.terrain);
                settings.villages = flag(json, "villages", settings.villages);
                settings.realms = flag(json, "realms", settings.realms);
                settings.roads = flag(json, "roads", settings.roads);
                settings.trade = flag(json, "trade", settings.trade);
                settings.players = flag(json, "players", settings.players);
                settings.waypoints = flag(json, "waypoints", settings.waypoints);
                settings.bedAndDeath = flag(json, "bed_and_death", settings.bedAndDeath);
                settings.route = flag(json, "route", settings.route);
                settings.coordinates = flag(json, "coordinates", settings.coordinates);
            }
        } catch (IOException | RuntimeException unreadable) {
            // Defaults: a broken settings file must never break the game.
        }
        return settings;
    }

    public void save(Path file) {
        var json = new JsonObject();
        json.addProperty("minimap", minimap);
        json.addProperty("rotate", rotate);
        json.addProperty("size", size);
        json.addProperty("minimap_scale", minimapScale);
        json.addProperty("terrain", terrain);
        json.addProperty("villages", villages);
        json.addProperty("realms", realms);
        json.addProperty("roads", roads);
        json.addProperty("trade", trade);
        json.addProperty("players", players);
        json.addProperty("waypoints", waypoints);
        json.addProperty("bed_and_death", bedAndDeath);
        json.addProperty("route", route);
        json.addProperty("coordinates", coordinates);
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
