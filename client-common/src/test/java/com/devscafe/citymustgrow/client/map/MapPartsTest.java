package com.devscafe.citymustgrow.client.map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.devscafe.citymustgrow.protocol.KingdomMap;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class MapPartsTest {

    @Test
    void theExploredLandIsKeptAndReadBack() throws IOException {
        var region = new TerrainRegion(-1, 2);
        region.see(-1, 2 * TerrainRegion.SIDE + 5, 0xFF336699, 70);
        region.see(-TerrainRegion.SIDE, 2 * TerrainRegion.SIDE, 0xFF112233, -12);
        assertTrue(region.unsaved());
        var out = new ByteArrayOutputStream();
        region.write(out);
        var read = TerrainRegion.read(-1, 2, new ByteArrayInputStream(out.toByteArray()));
        assertEquals(0xFF336699, read.colour(-1, 2 * TerrainRegion.SIDE + 5));
        assertEquals(70, read.height(-1, 2 * TerrainRegion.SIDE + 5));
        assertEquals(-12, read.height(-TerrainRegion.SIDE, 2 * TerrainRegion.SIDE));
        assertEquals(0, read.colour(0 - 2, 2 * TerrainRegion.SIDE), "unseen land stays unseen");
        assertEquals(-1, TerrainRegion.of(-1));
        assertEquals(0, TerrainRegion.of(255));
        assertEquals(1, TerrainRegion.of(256));
    }

    @Test
    void aFileOfAnotherKindLeavesTheLandUnseen() throws IOException {
        var out = new ByteArrayOutputStream();
        try (var gzip = new java.util.zip.GZIPOutputStream(out)) {
            gzip.write(new byte[] {1, 2, 3, 4, 5, 6, 7, 8});
        }
        var read = TerrainRegion.read(0, 0, new ByteArrayInputStream(out.toByteArray()));
        assertEquals(0, read.colour(3, 3));
    }

    @Test
    void linesAreClippedToTheBox() {
        assertArrayEquals(new double[] {0, 5, 10, 5}, MapPainter.clip(-10, 5, 20, 5, 0, 0, 10, 10), 1e-9);
        assertNull(MapPainter.clip(-10, -5, 20, -5, 0, 0, 10, 10), "a line above the box is not drawn");
        assertArrayEquals(new double[] {2, 2, 3, 3}, MapPainter.clip(2, 2, 3, 3, 0, 0, 10, 10), 1e-9);
    }

    @Test
    void aCaravanIsFoundAlongItsWayByHowFarItHasGone() {
        var way = List.of(new KingdomMap.Point(0, 0), new KingdomMap.Point(10, 0), new KingdomMap.Point(10, 10));
        assertArrayEquals(new double[] {0.5, 0.5}, MapPainter.along(way, 0).orElseThrow(), 1e-9);
        assertArrayEquals(new double[] {10.5, 0.5}, MapPainter.along(way, 0.5F).orElseThrow(), 1e-9);
        assertArrayEquals(new double[] {10.5, 5.5}, MapPainter.along(way, 0.75F).orElseThrow(), 1e-9);
        assertArrayEquals(new double[] {10.5, 10.5}, MapPainter.along(way, 1).orElseThrow(), 1e-9);
        assertTrue(MapPainter.along(List.of(), 0.5F).isEmpty());
    }
}
