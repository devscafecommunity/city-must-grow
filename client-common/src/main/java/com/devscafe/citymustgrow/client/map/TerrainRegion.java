package com.devscafe.citymustgrow.client.map;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * A square of explored land, {@link #SIDE} blocks a side: the colour each column was seen with (0
 * for unseen) and its height (for shading against the next one north). Read and written as a small
 * gzip file, the way the explored land is kept between games.
 */
public final class TerrainRegion {

    public static final int SIDE = 256;
    private static final int MAGIC = 0x434D4752; // "CMGR"
    private static final int VERSION = 1;

    private final int regionX;
    private final int regionZ;
    private final int[] colours = new int[SIDE * SIDE];
    private final short[] heights = new short[SIDE * SIDE];
    /** Changed since last drawn into its texture. */
    private boolean changed = true;
    /** Changed since last written. */
    private boolean unsaved;

    public TerrainRegion(int regionX, int regionZ) {
        this.regionX = regionX;
        this.regionZ = regionZ;
    }

    public int regionX() {
        return regionX;
    }

    public int regionZ() {
        return regionZ;
    }

    /** The region holding world column {@code block}. */
    public static int of(int block) {
        return Math.floorDiv(block, SIDE);
    }

    /** ARGB the column was seen with; 0 if never seen. */
    public int colour(int x, int z) {
        return colours[index(x, z)];
    }

    /** The height of the column, if seen. */
    public int height(int x, int z) {
        return heights[index(x, z)];
    }

    /** Sees the world column ({@code worldX}, {@code worldZ}) of this region. */
    public void see(int worldX, int worldZ, int argb, int height) {
        int i = index(worldX - regionX * SIDE, worldZ - regionZ * SIDE);
        if (colours[i] != argb || heights[i] != height) {
            colours[i] = argb;
            heights[i] = (short) height;
            changed = true;
            unsaved = true;
        }
    }

    public boolean takeChanged() {
        boolean was = changed;
        changed = false;
        return was;
    }

    public boolean unsaved() {
        return unsaved;
    }

    public void write(OutputStream out) throws IOException {
        try (var data = new DataOutputStream(new GZIPOutputStream(out))) {
            data.writeInt(MAGIC);
            data.writeInt(VERSION);
            for (int colour : colours) {
                data.writeInt(colour);
            }
            for (short height : heights) {
                data.writeShort(height);
            }
        }
        unsaved = false;
    }

    /** A region read back; a file of another kind or version leaves it unseen. */
    public static TerrainRegion read(int regionX, int regionZ, InputStream in) throws IOException {
        var region = new TerrainRegion(regionX, regionZ);
        try (var data = new DataInputStream(new GZIPInputStream(in))) {
            if (data.readInt() != MAGIC || data.readInt() != VERSION) {
                return region;
            }
            for (int i = 0; i < region.colours.length; i++) {
                region.colours[i] = data.readInt();
            }
            for (int i = 0; i < region.heights.length; i++) {
                region.heights[i] = data.readShort();
            }
        }
        return region;
    }

    private static int index(int x, int z) {
        return Math.floorMod(z, SIDE) * SIDE + Math.floorMod(x, SIDE);
    }
}
