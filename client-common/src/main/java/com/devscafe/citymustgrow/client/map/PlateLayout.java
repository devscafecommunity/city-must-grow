package com.devscafe.citymustgrow.client.map;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Which name plates the map in hand shows: the most important first (a capital before a village, a
 * village before a mark), and none over another already placed, so the names never pile up into an
 * unreadable heap when the map is zoomed out (the way Mount &amp; Blade thins its labels).
 */
public final class PlateLayout {

    /** A plate wanted: its box on the screen and how much it matters (more first). */
    public record Plate(int x, int y, int width, int height, int weight, int index) {

        boolean overlaps(Plate other) {
            return x < other.x + other.width && other.x < x + width && y < other.y + other.height && other.y < y + height;
        }
    }

    private PlateLayout() {
    }

    /** The plates shown, the most important first; ties keep their order. */
    public static List<Plate> place(List<Plate> wanted) {
        var sorted = new ArrayList<>(wanted);
        sorted.sort(Comparator.comparingInt(Plate::weight).reversed().thenComparingInt(Plate::index));
        var placed = new ArrayList<Plate>();
        for (var plate : sorted) {
            if (placed.stream().noneMatch(plate::overlaps)) {
                placed.add(plate);
            }
        }
        return placed;
    }
}
