package com.devscafe.citymustgrow.client.map;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.nio.file.Path;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.LevelResource;
import org.lwjgl.glfw.GLFW;

/**
 * The kingdom's map on the client (decision mapa-do-reino): its settings, the land explored, the
 * player's marks, the last word from the server and the march; the minimap and the map screen draw
 * from here. The world's explored land and marks are kept under
 * {@code citymustgrow/maps/<world>/} of the game folder (a single-player world by its folder, a
 * server by its address).
 */
public final class KingdomMaps {

    /** Opens the map, while carrying one (M by default). */
    public static final KeyMapping OPEN = new KeyMapping("key.citymustgrow.kingdom_map", GLFW.GLFW_KEY_M,
            KeyMapping.Category.MISC);

    private final MapSettings settings = new MapSettings();
    private boolean settingsRead;
    private final ExploredTerrain terrain = new ExploredTerrain();
    private final KingdomMapState state = new KingdomMapState();
    private final Waypoints waypoints = new Waypoints();
    private final MapPainter painter;
    private final MinimapHud hud;
    private String world = "";

    public KingdomMaps() {
        painter = new MapPainter(settings, terrain, state, waypoints);
        hud = new MinimapHud(this);
    }

    /** The item's id (the item itself is registered by the server side, which the client does not see). */
    public static final Identifier ITEM = Identifier.fromNamespaceAndPath("citymustgrow", "kingdom_map");

    /** Whether {@code player} carries a kingdom's map anywhere in their inventory. */
    public static boolean carries(Player player) {
        return player.getInventory().contains(stack -> !stack.isEmpty() && ITEM.equals(BuiltInRegistries.ITEM.getKey(stack.getItem())));
    }

    public MapSettings settings() {
        return settings;
    }

    public KingdomMapState state() {
        return state;
    }

    public Waypoints waypoints() {
        return waypoints;
    }

    public MapPainter painter() {
        return painter;
    }

    public MinimapHud hud() {
        return hud;
    }

    public void saveSettings() {
        settings.save(settingsFile());
    }

    public void received(KingdomMap map) {
        state.received(map);
    }

    /** Client tick: the world's folder (opened on joining), the land around, the march, the key. */
    public void tick(Minecraft minecraft) {
        if (!settingsRead) {
            settingsRead = true;
            settings.read(settingsFile());
        }
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        var current = worldName(minecraft);
        if (!current.equals(world)) {
            world = current;
            var folder = minecraft.gameDirectory.toPath().resolve("citymustgrow").resolve("maps").resolve(world);
            terrain.open(folder);
            waypoints.open(folder);
        }
        if (carries(minecraft.player)) {
            terrain.tick(minecraft);
            state.tick(minecraft.player.getX(), minecraft.player.getZ());
        }
        while (OPEN.consumeClick()) {
            if (minecraft.screen == null && carries(minecraft.player)) {
                open();
            }
        }
    }

    /**
     * Leaving the world: the land explored is written, the rest forgotten. On the render thread,
     * where the land's textures live (a disconnection is told on the network's thread).
     */
    public void leave() {
        var minecraft = Minecraft.getInstance();
        if (!minecraft.isSameThread()) {
            minecraft.execute(this::leave);
            return;
        }
        terrain.close();
        waypoints.close();
        state.clear();
        world = "";
    }

    /** Opens the map screen (the item used, or the key). */
    public void open() {
        openAt(java.util.Optional.empty());
    }

    /** Opens the map screen with {@code focus} (a marker's key: a mission's from the journal) picked and in the middle. */
    public void openAt(java.util.Optional<String> focus) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.level != null) {
            minecraft.setScreen(new KingdomMapScreen(this, focus));
        }
    }

    public String dimension() {
        var level = Minecraft.getInstance().level;
        return level == null ? "" : ExploredTerrain.dimension(level);
    }

    private static String worldName(Minecraft minecraft) {
        var server = minecraft.getSingleplayerServer();
        String name;
        if (server != null) {
            var root = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            name = "local_" + (root.getFileName() == null ? "world" : root.getFileName().toString());
        } else if (minecraft.getCurrentServer() != null) {
            name = "server_" + minecraft.getCurrentServer().ip;
        } else {
            name = "unknown";
        }
        return name.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static Path settingsFile() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("citymustgrow-map.json");
    }
}
