package com.devscafe.citymustgrow.client.map;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;

/**
 * The land the player has seen, as Xaero's minimap keeps it: every loaded chunk around the player is
 * looked at now and then, each column's top block giving its map colour (shaded by the slope, water
 * by its depth), kept in {@link TerrainRegion}s and drawn from a texture per region. Kept on disk per
 * world and dimension ({@code citymustgrow/maps/<world>/<dimension>/r.X.Z.bin}) so the land stays
 * known between games. Dimensions with a roof (the Nether) are not drawn: only what lies on them.
 */
public final class ExploredTerrain {

    /** Chunks looked at per tick, at most. */
    static final int CHUNKS_PER_TICK = 6;
    /** A chunk is looked at again after this many ticks. */
    static final long LOOK_AGAIN = 200;
    /** Region textures sent to the screen per frame, at most. */
    static final int UPLOADS_PER_FRAME = 4;
    /** The explored land is written every this many ticks while playing. */
    static final long SAVE_EVERY = 2400;
    /** How deep water is looked through for its shade. */
    private static final int WATER_DEPTH = 12;

    private record Key(String dimension, int x, int z) {
    }

    private final Map<Key, TerrainRegion> regions = new HashMap<>();
    private final Map<Key, DynamicTexture> textures = new HashMap<>();
    private final Map<Key, Identifier> ids = new HashMap<>();
    private final Map<Long, Long> looked = new HashMap<>();
    private String lookedDimension = "";
    private Path folder;
    private long ticks;

    /** The folder of the world's explored land (the client knows which world it is in). */
    public void open(Path worldFolder) {
        close();
        folder = worldFolder;
    }

    /** Writes what is unsaved and forgets everything (leaving the world). */
    public void close() {
        save();
        var textureManager = Minecraft.getInstance().getTextureManager();
        ids.values().forEach(textureManager::release);
        textures.clear();
        ids.clear();
        regions.clear();
        looked.clear();
        folder = null;
    }

    /** Client tick: a few chunks around the player are looked at. */
    public void tick(Minecraft minecraft) {
        var level = minecraft.level;
        var player = minecraft.player;
        if (level == null || player == null || folder == null || level.dimensionType().hasCeiling()) {
            return;
        }
        String dimension = dimension(level);
        if (!dimension.equals(lookedDimension)) {
            looked.clear();
            lookedDimension = dimension;
        }
        if (++ticks % SAVE_EVERY == 0) {
            save();
        }
        int radius = Math.min(minecraft.options.getEffectiveRenderDistance(), 12);
        int cx = player.getBlockX() >> 4;
        int cz = player.getBlockZ() >> 4;
        int budget = CHUNKS_PER_TICK;
        long now = level.getGameTime();
        for (int ring = 0; ring <= radius && budget > 0; ring++) {
            for (int dx = -ring; dx <= ring && budget > 0; dx++) {
                for (int dz = -ring; dz <= ring && budget > 0; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) {
                        continue;
                    }
                    long key = ChunkPos.asLong(cx + dx, cz + dz);
                    Long last = looked.get(key);
                    if (last != null && now - last < LOOK_AGAIN) {
                        continue;
                    }
                    var chunk = level.getChunkSource().getChunk(cx + dx, cz + dz, ChunkStatus.FULL, false);
                    if (chunk instanceof LevelChunk loaded) {
                        see(level, dimension, loaded);
                        looked.put(key, now);
                        budget--;
                    }
                }
            }
        }
        if (looked.size() > 4096) {
            looked.clear();
        }
    }

    /** The texture of a region of {@code dimension}, if any of it was seen; uploaded if it changed (a few per frame). */
    public Identifier texture(String dimension, int regionX, int regionZ, int[] uploads) {
        var key = new Key(dimension, regionX, regionZ);
        var region = region(key, false);
        if (region == null) {
            return null;
        }
        var texture = textures.get(key);
        if (texture == null) {
            String name = "map/" + dimension.replace(':', '_') + "/" + regionX + "_" + regionZ;
            texture = new DynamicTexture(() -> "citymustgrow " + name, TerrainRegion.SIDE, TerrainRegion.SIDE, false);
            var id = Identifier.fromNamespaceAndPath("citymustgrow", name.replace('-', 'm'));
            Minecraft.getInstance().getTextureManager().register(id, texture);
            textures.put(key, texture);
            ids.put(key, id);
        }
        if (uploads[0] < UPLOADS_PER_FRAME && region.takeChanged()) {
            uploads[0]++;
            var pixels = texture.getPixels();
            if (pixels != null) {
                for (int z = 0; z < TerrainRegion.SIDE; z++) {
                    for (int x = 0; x < TerrainRegion.SIDE; x++) {
                        pixels.setPixel(x, z, region.colour(x, z));
                    }
                }
                texture.upload();
            }
        }
        return ids.get(key);
    }

    /** The colour seen at a world column of {@code dimension}; 0 if never seen. */
    public int colourAt(String dimension, int x, int z) {
        var region = region(new Key(dimension, TerrainRegion.of(x), TerrainRegion.of(z)), false);
        return region == null ? 0 : region.colour(x, z);
    }

    public static String dimension(ClientLevel level) {
        return level.dimension().identifier().toString();
    }

    private void see(ClientLevel level, String dimension, LevelChunk chunk) {
        var pos = new BlockPos.MutableBlockPos();
        int baseX = chunk.getPos().getMinBlockX();
        int baseZ = chunk.getPos().getMinBlockZ();
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int worldX = baseX + x;
                int worldZ = baseZ + z;
                int y = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                pos.set(worldX, y, worldZ);
                var state = chunk.getBlockState(pos);
                var colour = state.getMapColor(level, pos);
                for (int down = 0; colour == MapColor.NONE && down < 4 && y > level.getMinY(); down++) {
                    pos.move(0, -1, 0);
                    y--;
                    state = chunk.getBlockState(pos);
                    colour = state.getMapColor(level, pos);
                }
                if (colour == MapColor.NONE) {
                    continue;
                }
                var key = new Key(dimension, TerrainRegion.of(worldX), TerrainRegion.of(worldZ));
                var region = region(key, true);
                MapColor.Brightness brightness;
                if (state.getFluidState().is(FluidTags.WATER)) {
                    int depth = 0;
                    var below = pos.mutable();
                    while (depth < WATER_DEPTH && chunk.getBlockState(below.move(0, -1, 0)).getFluidState().is(FluidTags.WATER)) {
                        depth++;
                    }
                    brightness = depth > 7 ? MapColor.Brightness.LOW : depth > 2 ? MapColor.Brightness.NORMAL : MapColor.Brightness.HIGH;
                } else {
                    int northZ = worldZ - 1;
                    var northRegion = region(new Key(dimension, TerrainRegion.of(worldX), TerrainRegion.of(northZ)), false);
                    int north = northRegion != null && northRegion.colour(worldX, northZ) != 0 ? northRegion.height(worldX, northZ) : y;
                    brightness = y > north ? MapColor.Brightness.HIGH : y < north ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                }
                region.see(worldX, worldZ, colour.calculateARGBColor(brightness) | 0xFF000000, y);
            }
        }
    }

    private TerrainRegion region(Key key, boolean create) {
        var region = regions.get(key);
        if (region != null) {
            return region;
        }
        if (folder != null) {
            var file = file(key);
            if (Files.isRegularFile(file)) {
                try (var in = Files.newInputStream(file)) {
                    region = TerrainRegion.read(key.x(), key.z(), in);
                } catch (IOException unreadable) {
                    region = null;
                }
            }
        }
        if (region == null && create) {
            region = new TerrainRegion(key.x(), key.z());
        }
        if (region != null) {
            regions.put(key, region);
        }
        return region;
    }

    /** Writes every region seen since it was last written. */
    public void save() {
        if (folder == null) {
            return;
        }
        for (var entry : new ArrayList<>(regions.entrySet())) {
            if (!entry.getValue().unsaved()) {
                continue;
            }
            var file = file(entry.getKey());
            try {
                Files.createDirectories(file.getParent());
                try (var out = Files.newOutputStream(file)) {
                    entry.getValue().write(out);
                }
            } catch (IOException ignored) {
                // Kept next time.
            }
        }
    }

    private Path file(Key key) {
        return folder.resolve(key.dimension().replace(':', '_')).resolve("r." + key.x() + "." + key.z() + ".bin");
    }
}
